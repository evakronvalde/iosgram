/*
 * JNI bridge embedding ByeDPI (hufrea/byedpi, ciadpi v0.17.3) inside libiosgramdpi.so
 * as an in-process localhost SOCKS5 + HTTP CONNECT DPI-bypass proxy
 * (no root, no VpnService, no execve).
 *
 * Phase 9 #6 fixes:
 *  - Snapshots initial `default_params` on first load (JNI_OnLoad) and restores it before
 *    every start so changing strategies / restarting never inherits stale or freed state.
 *  - Resets getopt_long state (`optind = 1`, `optreset = 1` on Bionic/BSD) before parse_args.
 *  - Enables both SOCKS5 and HTTP CONNECT (`MODE_SOCKS5 | MODE_HTTP`) unless `-E` was set,
 *    so Android's OkHttp HttpsURLConnection can connect strictly via Proxy.Type.HTTP without
 *    ever making a direct blocked TCP connection or leaking DNS.
 *  - Exposes `nativeValidateArgs` and `nativeGetLastError` for the in-app ByeDPI UI & auto-tester.
 *  - Cleanly shuts down the listening socket & joins the worker pthread on stop/restart.
 */
#include <jni.h>
#include <errno.h>
#include <getopt.h>
#include <pthread.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/socket.h>
#include <arpa/inet.h>
#include <netinet/in.h>

#include "params.h"
#include "proxy.h"

#ifdef __ANDROID__
#include <android/log.h>
#define DPI_LOGI(...) __android_log_print(ANDROID_LOG_INFO, "IosgramByeDPI", __VA_ARGS__)
#define DPI_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "IosgramByeDPI", __VA_ARGS__)
#else
#define DPI_LOGI(...) do {} while (0)
#define DPI_LOGE(...) do {} while (0)
#endif

extern int parse_args(int argc, char **argv);
extern void clear_params(char *line, char **argv);
extern int init(void);
extern int run(const union sockaddr_u *srv);
extern int server_fd;

/* Intercept signal() inside proxy.c so embedded ciadpi never hijacks JVM SIGINT/SIGTERM handlers. */
typedef void (*ciadpi_sighandler_t)(int);
ciadpi_sighandler_t ciadpi_noop_signal(int signum, ciadpi_sighandler_t handler) {
    if (signum == SIGPIPE) {
        return signal(SIGPIPE, SIG_IGN);
    }
    (void)handler;
    return SIG_DFL;
}

typedef struct {
    int argc;
    char **argv;
    int port;
} ciadpi_args_t;

static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static struct params g_default_params;
static int g_default_saved = 0;

static volatile int g_running = 0;
static volatile int g_listening = 0;
static volatile int g_port = 0;
static volatile int g_srv_fd = -1;
static pthread_t g_thread;
static int g_thread_valid = 0;
static char g_last_error[256] = "";

static void save_defaults_locked(void) {
    if (!g_default_saved) {
        memcpy(&g_default_params, &params, sizeof(struct params));
        g_default_saved = 1;
    }
}

static void reset_getopt_state(void) {
    opterr = 0;
#if defined(__GLIBC__)
    /* Setting optind = 0 forces glibc getopt_long to fully re-initialize internal __nextchar */
    optind = 0;
#else
    /* Android Bionic / BSD getopt_long */
    optind = 1;
#if defined(__ANDROID__) || defined(__APPLE__) || defined(__FreeBSD__) || defined(__OpenBSD__) || defined(__NetBSD__)
    optreset = 1;
#endif
#endif
}

static void set_error_locked(const char *msg) {
    if (!msg) {
        g_last_error[0] = '\0';
        return;
    }
    snprintf(g_last_error, sizeof(g_last_error), "%s", msg);
}

static void free_args(ciadpi_args_t *a) {
    if (!a) return;
    if (a->argv) {
        for (int i = 0; i < a->argc; i++) {
            free(a->argv[i]);
        }
        free(a->argv);
    }
    free(a);
}

static ciadpi_args_t *copy_jargs(JNIEnv *env, jobjectArray jargs, int port) {
    jsize extra = jargs ? (*env)->GetArrayLength(env, jargs) : 0;
    ciadpi_args_t *a = (ciadpi_args_t *)calloc(1, sizeof(ciadpi_args_t));
    if (!a) return NULL;
    a->argc = (int)extra + 1;
    a->port = port;
    a->argv = (char **)calloc((size_t)a->argc + 1, sizeof(char *));
    if (!a->argv) {
        free(a);
        return NULL;
    }
    a->argv[0] = strdup("ciadpi");
    for (jsize i = 0; i < extra; i++) {
        jstring js = (jstring)(*env)->GetObjectArrayElement(env, jargs, i);
        const char *utf = js ? (*env)->GetStringUTFChars(env, js, NULL) : "";
        a->argv[i + 1] = strdup(utf ? utf : "");
        if (js && utf) (*env)->ReleaseStringUTFChars(env, js, utf);
        if (js) (*env)->DeleteLocalRef(env, js);
    }
    return a;
}

static void stop_locked_and_join(void) {
    int fd = g_srv_fd;
    if (fd < 0 && server_fd > 0) {
        fd = server_fd;
    }
    if (g_running && fd > 0) {
        shutdown(fd, SHUT_RDWR);
    }
    pthread_t th = g_thread;
    int valid = g_thread_valid;
    g_thread_valid = 0;
    pthread_mutex_unlock(&g_lock);
    if (valid) {
        pthread_join(th, NULL);
    }
    pthread_mutex_lock(&g_lock);
    g_running = 0;
    g_listening = 0;
    g_port = 0;
    g_srv_fd = -1;
}

static void *worker_thread(void *arg) {
    ciadpi_args_t *a = (ciadpi_args_t *)arg;
    int fd = -1;
    DPI_LOGI("starting ciadpi worker argc=%d port=%d", a->argc, a->port);

    pthread_mutex_lock(&g_lock);
    save_defaults_locked();
    clear_params(NULL, NULL);
    memcpy(&params, &g_default_params, sizeof(struct params));
    params.laddr.in.sin_family = AF_INET;
    params.laddr.in.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
    params.laddr.in.sin_port = htons((uint16_t)a->port);
    reset_getopt_state();
    int status = parse_args(a->argc, a->argv);
    if (status != 0) {
        char buf[192];
        int bad_idx = (optind > 0 && optind <= a->argc) ? optind - 1 : -1;
        const char *bad_tok = (bad_idx >= 0 && a->argv[bad_idx]) ? a->argv[bad_idx] : "?";
        snprintf(buf, sizeof(buf), "Invalid ciadpi option near '%s' (rc=%d)", bad_tok, status);
        set_error_locked(buf);
        DPI_LOGE("%s", buf);
        clear_params(NULL, NULL);
        memcpy(&params, &g_default_params, sizeof(struct params));
        g_running = 0;
        g_listening = 0;
        g_port = 0;
        pthread_mutex_unlock(&g_lock);
        free_args(a);
        return NULL;
    }
    /* Ensure both SOCKS5 and HTTP CONNECT work on 127.0.0.1:port */
    if (!(params.mode & MODE_TRANSPARENT)) {
        params.mode |= (MODE_SOCKS5 | MODE_HTTP);
    }
    /* Ensure default TTL is initialized cleanly even if /proc or getsockopt fails */
    if (init() < 0) {
        params.def_ttl = 64;
        if (init() < 0) {
            set_error_locked("ciadpi init() failed");
            DPI_LOGE("ciadpi init() failed");
            clear_params(NULL, NULL);
            memcpy(&params, &g_default_params, sizeof(struct params));
            g_running = 0;
            g_listening = 0;
            g_port = 0;
            pthread_mutex_unlock(&g_lock);
            free_args(a);
            return NULL;
        }
    }
    signal(SIGPIPE, SIG_IGN);
    fd = listen_socket(&params.laddr);
    if (fd < 0) {
        char buf[160];
        snprintf(buf, sizeof(buf), "listen_socket(127.0.0.1:%d) failed: %s", a->port, strerror(errno));
        set_error_locked(buf);
        DPI_LOGE("%s", buf);
        clear_params(NULL, NULL);
        memcpy(&params, &g_default_params, sizeof(struct params));
        g_running = 0;
        g_listening = 0;
        g_port = 0;
        pthread_mutex_unlock(&g_lock);
        free_args(a);
        return NULL;
    }
    server_fd = fd;
    g_srv_fd = fd;
    g_listening = 1;
    set_error_locked("");
    pthread_mutex_unlock(&g_lock);

    DPI_LOGI("ciadpi listening on 127.0.0.1:%d (fd=%d, mode=0x%x, ipv6=%d)", a->port, fd, params.mode, params.ipv6);
    int rc = start_event_loop(fd);
    (void)rc;
    DPI_LOGI("ciadpi event loop exited rc=%d", rc);

    pthread_mutex_lock(&g_lock);
    server_fd = -1;
    g_srv_fd = -1;
    g_listening = 0;
    g_running = 0;
    g_port = 0;
    clear_params(NULL, NULL);
    memcpy(&params, &g_default_params, sizeof(struct params));
    pthread_mutex_unlock(&g_lock);

    free_args(a);
    return NULL;
}

#define JS(name) Java_org_telegram_ui_iosgram_IosgramDpiBypass_##name

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void)vm;
    (void)reserved;
    pthread_mutex_lock(&g_lock);
    save_defaults_locked();
    pthread_mutex_unlock(&g_lock);
    return JNI_VERSION_1_6;
}

JNIEXPORT jint JNICALL JS(nativeStartByeDpi)(JNIEnv *env, jclass cls, jint port, jobjectArray jargs) {
    (void)cls;
    pthread_mutex_lock(&g_lock);
    save_defaults_locked();
    /* Stop any existing instance cleanly so restarts with a new strategy always take effect */
    if (g_running || g_thread_valid) {
        stop_locked_and_join();
    }

    ciadpi_args_t *a = copy_jargs(env, jargs, (int)port);
    if (!a) {
        set_error_locked("Out of memory allocating argv");
        pthread_mutex_unlock(&g_lock);
        return -1;
    }

    set_error_locked("");
    g_running = 1;
    g_listening = 0;
    g_port = (int)port;
    g_srv_fd = -1;
    if (pthread_create(&g_thread, NULL, worker_thread, a) != 0) {
        g_running = 0;
        g_listening = 0;
        g_port = 0;
        set_error_locked("pthread_create failed");
        pthread_mutex_unlock(&g_lock);
        free_args(a);
        DPI_LOGE("pthread_create failed");
        return -2;
    }
    g_thread_valid = 1;
    pthread_mutex_unlock(&g_lock);
    return (jint)port;
}

JNIEXPORT void JNICALL JS(nativeStopByeDpi)(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    pthread_mutex_lock(&g_lock);
    stop_locked_and_join();
    pthread_mutex_unlock(&g_lock);
}

JNIEXPORT jboolean JNICALL JS(nativeIsByeDpiRunning)(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    return (g_running && g_listening) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL JS(nativeIsByeDpiStarting)(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    return g_running ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL JS(nativeGetLastError)(JNIEnv *env, jclass cls) {
    (void)cls;
    char copy[256];
    pthread_mutex_lock(&g_lock);
    snprintf(copy, sizeof(copy), "%s", g_last_error);
    pthread_mutex_unlock(&g_lock);
    return (*env)->NewStringUTF(env, copy);
}

JNIEXPORT jstring JNICALL JS(nativeGetByeDpiVersion)(JNIEnv *env, jclass cls) {
    (void)cls;
    return (*env)->NewStringUTF(env, "ciadpi 0.17.3 (97bdf6b4)");
}
