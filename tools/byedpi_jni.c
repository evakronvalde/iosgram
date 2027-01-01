/*
 * JNI bridge embedding ByeDPI (hufrea/byedpi, ciadpi 0.17.3+38, commit ba53229) inside
 * libiosgramdpi.so as an in-process localhost SOCKS5 + HTTP CONNECT DPI-bypass proxy
 * (no root, no VpnService, no execve).
 *
 * Parity with romanvht/ByeByeDPI (v1.7.5-v1.8.3):
 *  - Compiled with -DANDROID_APP so ciadpi LOG()/uniperror() write directly to Android logcat
 *    under tag "proxy".
 *  - Worker thread invokes upstream ciadpi_main(argc, argv) directly instead of reimplementing
 *    startup; dual SOCKS5 + HTTP CONNECT mode is enabled via standard "-i socks5://127.0.0.1
 *    -i http://127.0.0.1" arguments passed from Java.
 *  - Snapshots initial default_params once (JNI_OnLoad) and restores it before every start,
 *    resetting getopt_long state (optind = 1, optreset = 1 on Bionic/BSD) before ciadpi_main.
 *  - Cleanly shuts down server_fd and joins the worker pthread on stop/restart.
 *  - Exposes nativeValidateArgs (runs parse_args only while stopped so live params are never
 *    clobbered) and nativeGetLastError for diagnostics and the in-app ByeDPI screen.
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

extern int ciadpi_main(int argc, char **argv);
extern int parse_args(int argc, char **argv);
extern void clear_params(char *line, char **argv);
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
static volatile int g_port = 0;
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
    optind = 0;
#else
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

static void log_argv(const char *prefix, int argc, char **argv) {
    char buf[768];
    size_t pos = 0;
    buf[0] = '\0';
    for (int i = 0; i < argc && pos + 2 < sizeof(buf); i++) {
        const char *tok = argv[i] ? argv[i] : "";
        int n = snprintf(buf + pos, sizeof(buf) - pos, "%s%s", i == 0 ? "" : " ", tok);
        if (n < 0) break;
        if ((size_t)n >= sizeof(buf) - pos) {
            pos = sizeof(buf) - 1;
            break;
        }
        pos += (size_t)n;
    }
    DPI_LOGI("%s (%d): %s", prefix, argc, buf);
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
    int fd = server_fd;
    for (int i = 0; g_running && fd <= 0 && i < 60; i++) {
        pthread_mutex_unlock(&g_lock);
        usleep(5000);
        pthread_mutex_lock(&g_lock);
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
    g_port = 0;
    server_fd = -1;
}

static void *worker_thread(void *arg) {
    ciadpi_args_t *a = (ciadpi_args_t *)arg;
    log_argv("starting ciadpi_main", a->argc, a->argv);

    pthread_mutex_lock(&g_lock);
    save_defaults_locked();
    clear_params(NULL, NULL);
    memcpy(&params, &g_default_params, sizeof(struct params));
    server_fd = -1;
    reset_getopt_state();
    pthread_mutex_unlock(&g_lock);

    /* Ensure SIGPIPE never kills the host Android process; ciadpi_noop_signal blocks other overrides. */
    signal(SIGPIPE, SIG_IGN);
    int rc = ciadpi_main(a->argc, a->argv);
    DPI_LOGI("ciadpi_main exited rc=%d (port=%d)", rc, a->port);

    pthread_mutex_lock(&g_lock);
    if (rc != 0 && g_last_error[0] == '\0') {
        char buf[160];
        snprintf(buf, sizeof(buf), "ciadpi_main exited rc=%d (see logcat tag 'proxy')", rc);
        set_error_locked(buf);
        DPI_LOGE("%s", buf);
    }
    server_fd = -1;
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
    server_fd = -1;
    pthread_mutex_unlock(&g_lock);
    return JNI_VERSION_1_6;
}

JNIEXPORT jint JNICALL JS(nativeStartByeDpi)(JNIEnv *env, jclass cls, jint port, jobjectArray jargs) {
    (void)cls;
    pthread_mutex_lock(&g_lock);
    save_defaults_locked();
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
    server_fd = -1;
    g_running = 1;
    g_port = (int)port;
    if (pthread_create(&g_thread, NULL, worker_thread, a) != 0) {
        g_running = 0;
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
    return (g_running && server_fd > 0) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL JS(nativeIsByeDpiStarting)(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    return g_running ? JNI_TRUE : JNI_FALSE;
}

/*
 * Validates ciadpi arguments using parse_args() only when the engine is stopped,
 * because ciadpi stores options in a single global `params` struct read without locking
 * by the event loop. Returns 0 when valid (or skipped while running), else non-zero.
 */
JNIEXPORT jint JNICALL JS(nativeValidateArgs)(JNIEnv *env, jclass cls, jobjectArray jargs) {
    (void)cls;
    pthread_mutex_lock(&g_lock);
    save_defaults_locked();
    if (g_running) {
        pthread_mutex_unlock(&g_lock);
        return 0;
    }
    ciadpi_args_t *a = copy_jargs(env, jargs, 0);
    if (!a) {
        set_error_locked("Out of memory allocating argv");
        pthread_mutex_unlock(&g_lock);
        return -1;
    }
    clear_params(NULL, NULL);
    memcpy(&params, &g_default_params, sizeof(struct params));
    reset_getopt_state();
    int rc = parse_args(a->argc, a->argv);
    if (rc != 0) {
        char buf[192];
        int bad_idx = (optind > 0 && optind <= a->argc) ? optind - 1 : -1;
        const char *bad_tok = (bad_idx >= 0 && a->argv[bad_idx]) ? a->argv[bad_idx] : "?";
        snprintf(buf, sizeof(buf), "Invalid ciadpi option near '%s' (rc=%d)", bad_tok, rc);
        set_error_locked(buf);
        DPI_LOGE("%s", buf);
    } else {
        set_error_locked("");
    }
    clear_params(NULL, NULL);
    memcpy(&params, &g_default_params, sizeof(struct params));
    pthread_mutex_unlock(&g_lock);
    free_args(a);
    return (jint)rc;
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
    return (*env)->NewStringUTF(env, "ciadpi 0.17.3+38 (ba53229)");
}
