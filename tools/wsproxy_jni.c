// #77 R18: JNI bridge org.telegram.ui.iosgram.IosgramWsProxy ↔ libtgwsproxy.so (tg-ws-proxy Go core, cgo exports)
#include <jni.h>
#include <stdlib.h>

extern int StartProxy(char *host, int port, char *dcIps, int verbose);
extern int StopProxy(void);
extern void SetPoolSize(int size);
extern char *GetStats(void);
extern char *GetProxyStatus(void);
extern void FreeString(char *p);
extern char *GenerateWireGuardKeyPair(void);
extern int ConfigureAWGWarp(char *configPath, int enabled, int preferred, int allowFallback);
extern int ResetAWGWarp(void);
extern char *RegisterConsumerWARPWithAWG(char *configPath, char *publicKey, long long timeoutMillis);
extern char *ProbeAWGWarpConfig(char *configPath, char *target, long long timeoutMillis);
extern char *ProbeAWGWarpBatch(char *pathsJson, char *target, char *confirmTarget, long long fastTimeoutMs, long long totalTimeoutMs, int requireReuse);
extern int ClearPromotedAWGWarp(void);
extern void SetWorkerSocks5(char *addr);
extern int ValidateAWGWarpConfig(char *configPath);
extern char *ValidateAWGWarpConfigDetail(char *configPath);
extern char *GetAWGWarpDiag(void);
// #78 S1: the MTProto frontend (as in the Regstar2 app on 127.0.0.1:1443) — the AWG/WARP route exists only there
extern int StartMtProtoProxy(char *host, int port, char *secret, char *runtimeConfig, int verbose);
extern int StopMtProtoProxy(void);
extern char *GetMtProtoProxyStatus(void);

static jstring take(JNIEnv *env, char *s) {
    if (!s) return NULL;
    jstring r = (*env)->NewStringUTF(env, s);
    FreeString(s);
    return r;
}

#define JS(name) Java_org_telegram_ui_iosgram_IosgramWsProxy_##name

JNIEXPORT jint JNICALL JS(nativeStart)(JNIEnv *env, jclass c, jstring host, jint port, jstring cfg, jint verbose) {
    const char *h = (*env)->GetStringUTFChars(env, host, 0);
    const char *k = (*env)->GetStringUTFChars(env, cfg, 0);
    int r = StartProxy((char *) h, port, (char *) k, verbose);
    (*env)->ReleaseStringUTFChars(env, host, h);
    (*env)->ReleaseStringUTFChars(env, cfg, k);
    return r;
}

JNIEXPORT jint JNICALL JS(nativeStop)(JNIEnv *env, jclass c) { return StopProxy(); }
JNIEXPORT void JNICALL JS(nativeSetPoolSize)(JNIEnv *env, jclass c, jint n) { SetPoolSize(n); }
JNIEXPORT jstring JNICALL JS(nativeStats)(JNIEnv *env, jclass c) { return take(env, GetStats()); }
JNIEXPORT jstring JNICALL JS(nativeStatus)(JNIEnv *env, jclass c) { return take(env, GetProxyStatus()); }
JNIEXPORT jstring JNICALL JS(nativeKeyPair)(JNIEnv *env, jclass c) { return take(env, GenerateWireGuardKeyPair()); }

JNIEXPORT jint JNICALL JS(nativeConfigureWarp)(JNIEnv *env, jclass c, jstring path, jint enabled, jint preferred, jint fallback) {
    const char *p = (*env)->GetStringUTFChars(env, path, 0);
    int r = ConfigureAWGWarp((char *) p, enabled, preferred, fallback);
    (*env)->ReleaseStringUTFChars(env, path, p);
    return r;
}

JNIEXPORT jint JNICALL JS(nativeResetWarp)(JNIEnv *env, jclass c) { return ResetAWGWarp(); }

JNIEXPORT jstring JNICALL JS(nativeRegisterWarp)(JNIEnv *env, jclass c, jstring path, jstring pub, jlong timeout) {
    const char *p = (*env)->GetStringUTFChars(env, path, 0);
    const char *k = (*env)->GetStringUTFChars(env, pub, 0);
    char *r = RegisterConsumerWARPWithAWG((char *) p, (char *) k, timeout);
    (*env)->ReleaseStringUTFChars(env, path, p);
    (*env)->ReleaseStringUTFChars(env, pub, k);
    return take(env, r);
}

JNIEXPORT jstring JNICALL JS(nativeProbeWarp)(JNIEnv *env, jclass c, jstring path, jstring target, jlong timeout) {
    const char *p = (*env)->GetStringUTFChars(env, path, 0);
    const char *t = (*env)->GetStringUTFChars(env, target, 0);
    char *r = ProbeAWGWarpConfig((char *) p, (char *) t, timeout);
    (*env)->ReleaseStringUTFChars(env, path, p);
    (*env)->ReleaseStringUTFChars(env, target, t);
    return take(env, r);
}

JNIEXPORT jint JNICALL JS(nativeValidateWarp)(JNIEnv *env, jclass c, jstring path) {
    const char *p = (*env)->GetStringUTFChars(env, path, 0);
    int r = ValidateAWGWarpConfig((char *) p);
    (*env)->ReleaseStringUTFChars(env, path, p);
    return r;
}

JNIEXPORT jstring JNICALL JS(nativeValidateWarpDetail)(JNIEnv *env, jclass c, jstring path) {
    const char *p = path ? (*env)->GetStringUTFChars(env, path, 0) : NULL;
    char *r = ValidateAWGWarpConfigDetail((char *) (p ? p : ""));
    if (p) (*env)->ReleaseStringUTFChars(env, path, p);
    return take(env, r);
}

JNIEXPORT jstring JNICALL JS(nativeProbeWarpBatch)(JNIEnv *env, jclass c, jstring pathsJson, jstring target, jstring confirmTarget, jlong fastTimeoutMs, jlong totalTimeoutMs, jint requireReuse) {
    const char *pj = pathsJson ? (*env)->GetStringUTFChars(env, pathsJson, 0) : NULL;
    const char *t = target ? (*env)->GetStringUTFChars(env, target, 0) : NULL;
    const char *ct = confirmTarget ? (*env)->GetStringUTFChars(env, confirmTarget, 0) : NULL;
    char *r = ProbeAWGWarpBatch((char *) (pj ? pj : ""), (char *) (t ? t : ""), (char *) (ct ? ct : ""), fastTimeoutMs, totalTimeoutMs, requireReuse);
    if (pj) (*env)->ReleaseStringUTFChars(env, pathsJson, pj);
    if (t) (*env)->ReleaseStringUTFChars(env, target, t);
    if (ct) (*env)->ReleaseStringUTFChars(env, confirmTarget, ct);
    return take(env, r);
}

JNIEXPORT jint JNICALL JS(nativeClearPromotedWarp)(JNIEnv *env, jclass c) { return ClearPromotedAWGWarp(); }
JNIEXPORT void JNICALL JS(nativeSetWorkerSocks5)(JNIEnv *env, jclass c, jstring addr) {
    const char *a = addr ? (*env)->GetStringUTFChars(env, addr, 0) : NULL;
    SetWorkerSocks5((char *) (a ? a : ""));
    if (addr && a) (*env)->ReleaseStringUTFChars(env, addr, a);
}
JNIEXPORT jstring JNICALL JS(nativeWarpDiag)(JNIEnv *env, jclass c) { return take(env, GetAWGWarpDiag()); }

JNIEXPORT jint JNICALL JS(nativeStartMt)(JNIEnv *env, jclass c, jstring host, jint port, jstring secret, jstring cfg, jint verbose) {
    const char *h = (*env)->GetStringUTFChars(env, host, 0);
    const char *s = (*env)->GetStringUTFChars(env, secret, 0);
    const char *k = (*env)->GetStringUTFChars(env, cfg, 0);
    int r = StartMtProtoProxy((char *) h, port, (char *) s, (char *) k, verbose);
    (*env)->ReleaseStringUTFChars(env, host, h);
    (*env)->ReleaseStringUTFChars(env, secret, s);
    (*env)->ReleaseStringUTFChars(env, cfg, k);
    return r;
}

JNIEXPORT jint JNICALL JS(nativeStopMt)(JNIEnv *env, jclass c) { return StopMtProtoProxy(); }
JNIEXPORT jstring JNICALL JS(nativeMtStatus)(JNIEnv *env, jclass c) { return take(env, GetMtProtoProxyStatus()); }
