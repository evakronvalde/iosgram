/*
 * JNI bridge embedding ByeDPI (hufrea/byedpi, ciadpi) inside libiosgramdpi.so
 * as an in-process localhost SOCKS5 DPI-bypass proxy (no root, no VpnService, no execve).
 *
 * Exposes org.telegram.ui.iosgram.IosgramDpiBypass.{nativeStartByeDpi,nativeStopByeDpi,nativeIsByeDpiRunning}.
 */
#include <jni.h>
#include <pthread.h>
#include <signal.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/socket.h>
#ifdef __ANDROID__
#include <android/log.h>
#define DPI_LOGI(...) __android_log_print(ANDROID_LOG_INFO, "IosgramByeDPI", __VA_ARGS__)
#define DPI_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "IosgramByeDPI", __VA_ARGS__)
#else
#include <stdio.h>
#define DPI_LOGI(...) do {} while (0)
#define DPI_LOGE(...) do {} while (0)
#endif

extern int ciadpi_main(int argc, char **argv);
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
} ciadpi_args_t;

static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static volatile int g_running = 0;
static volatile int g_port = 0;
static pthread_t g_thread;
static int g_thread_valid = 0;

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

static void *worker_thread(void *arg) {
    ciadpi_args_t *a = (ciadpi_args_t *)arg;
    DPI_LOGI("starting ciadpi_main argc=%d port=%d", a->argc, g_port);
    int rc = ciadpi_main(a->argc, a->argv);
    (void)rc;
    DPI_LOGI("ciadpi_main exited rc=%d", rc);
    pthread_mutex_lock(&g_lock);
    g_running = 0;
    g_port = 0;
    pthread_mutex_unlock(&g_lock);
    free_args(a);
    return NULL;
}

#define JS(name) Java_org_telegram_ui_iosgram_IosgramDpiBypass_##name

JNIEXPORT jint JNICALL JS(nativeStartByeDpi)(JNIEnv *env, jclass cls, jint port, jobjectArray jargs) {
    (void)cls;
    pthread_mutex_lock(&g_lock);
    if (g_running) {
        int cur = g_port;
        pthread_mutex_unlock(&g_lock);
        return cur > 0 ? cur : (jint)port;
    }
    if (g_thread_valid) {
        pthread_t old = g_thread;
        g_thread_valid = 0;
        pthread_mutex_unlock(&g_lock);
        pthread_join(old, NULL);
        pthread_mutex_lock(&g_lock);
    }

    jsize extra = jargs ? (*env)->GetArrayLength(env, jargs) : 0;
    ciadpi_args_t *a = (ciadpi_args_t *)calloc(1, sizeof(ciadpi_args_t));
    if (!a) {
        pthread_mutex_unlock(&g_lock);
        return -1;
    }
    /* argv[0]="ciadpi", then extra args, NULL-terminated */
    a->argc = (int)extra + 1;
    a->argv = (char **)calloc((size_t)a->argc + 1, sizeof(char *));
    if (!a->argv) {
        free(a);
        pthread_mutex_unlock(&g_lock);
        return -1;
    }
    a->argv[0] = strdup("ciadpi");
    for (jsize i = 0; i < extra; i++) {
        jstring js = (jstring)(*env)->GetObjectArrayElement(env, jargs, i);
        const char *utf = js ? (*env)->GetStringUTFChars(env, js, NULL) : "";
        a->argv[i + 1] = strdup(utf ? utf : "");
        if (js && utf) (*env)->ReleaseStringUTFChars(env, js, utf);
        if (js) (*env)->DeleteLocalRef(env, js);
    }

    g_running = 1;
    g_port = (int)port;
    if (pthread_create(&g_thread, NULL, worker_thread, a) != 0) {
        g_running = 0;
        g_port = 0;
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
    if (g_running && server_fd > 0) {
        shutdown(server_fd, SHUT_RDWR);
    }
    pthread_t th = g_thread;
    int valid = g_thread_valid;
    g_thread_valid = 0;
    pthread_mutex_unlock(&g_lock);
    if (valid) {
        pthread_join(th, NULL);
    }
}

JNIEXPORT jboolean JNICALL JS(nativeIsByeDpiRunning)(JNIEnv *env, jclass cls) {
    (void)env;
    (void)cls;
    return g_running ? JNI_TRUE : JNI_FALSE;
}
