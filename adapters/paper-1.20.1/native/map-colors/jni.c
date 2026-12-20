#include <jni.h>
#include <stdint.h>
#include <stdlib.h>

extern uint32_t meldrite_map_abi(void);
extern int32_t meldrite_map_available(void);
extern int32_t meldrite_map_has_avx2(void);
extern int32_t meldrite_map_convert(const uint32_t *, uint8_t *, size_t,
                                   const uint32_t *, size_t, uint32_t);
extern uint32_t meldrite_runtime_warmup(const char *const *, size_t, uint32_t);

JNIEXPORT jint JNICALL Java_dev_meldrite_paper_map_RustMapColors_nativeAbi(JNIEnv *env, jclass type) {
    (void)env;
    (void)type;
    return (jint)meldrite_map_abi();
}

JNIEXPORT jboolean JNICALL Java_dev_meldrite_paper_map_RustMapColors_nativeAvailable(JNIEnv *env, jclass type) {
    (void)env;
    (void)type;
    return meldrite_map_available() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_dev_meldrite_paper_map_RustMapColors_nativeHasAvx2(JNIEnv *env, jclass type) {
    (void)env;
    (void)type;
    return meldrite_map_has_avx2() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_dev_meldrite_paper_map_RustMapColors_nativeConvert(
        JNIEnv *env, jclass type, jintArray pixels, jintArray colors, jbyteArray output, jint lanes) {
    (void)type;
    if (!pixels || !colors || !output || lanes < 1 || lanes > 4) return JNI_FALSE;
    jsize n = (*env)->GetArrayLength(env, pixels);
    jsize p = (*env)->GetArrayLength(env, colors);
    if (n < 1 || n > 262144 || p < 4 || p > 256 || (*env)->GetArrayLength(env, output) != n) return JNI_FALSE;

    // Never hold a JNI critical section or pass Java handles to Rust workers.
    jint *src = malloc((size_t)n * sizeof(*src));
    jbyte *dst = malloc((size_t)n * sizeof(*dst));
    jint palette[256];
    jboolean success = JNI_FALSE;
    if (src && dst) {
        (*env)->GetIntArrayRegion(env, pixels, 0, n, src);
        if (!(*env)->ExceptionCheck(env)) {
            (*env)->GetIntArrayRegion(env, colors, 0, p, palette);
            if (!(*env)->ExceptionCheck(env) && meldrite_map_convert((const uint32_t *)src, (uint8_t *)dst,
                    (size_t)n, (const uint32_t *)palette, (size_t)p, (uint32_t)lanes)) {
                (*env)->SetByteArrayRegion(env, output, 0, n, dst);
                success = (*env)->ExceptionCheck(env) ? JNI_FALSE : JNI_TRUE;
            }
        }
    }
    free(src);
    free(dst);
    // JNI exceptions remain pending. False without an exception asks Java to use its normal path.
    return success;
}

JNIEXPORT jint JNICALL Java_dev_meldrite_bootstrap_NativeRuntimeOptions_nativeWarmup(
        JNIEnv *env, jclass type, jobjectArray values) {
    (void)type;
    if (!values) return 0;
    jsize count = (*env)->GetArrayLength(env, values);
    if (count <= 0 || count > 4096) return 0;
    const char **paths = calloc((size_t)count, sizeof(*paths));
    jstring *strings = calloc((size_t)count, sizeof(*strings));
    if (!paths || !strings) {
        free(paths);
        free(strings);
        return 0;
    }
    jsize acquired = 0;
    for (jsize index = 0; index < count; index++) {
        strings[index] = (jstring)(*env)->GetObjectArrayElement(env, values, index);
        if ((*env)->ExceptionCheck(env) || !strings[index]) continue;
        paths[index] = (*env)->GetStringUTFChars(env, strings[index], NULL);
        if ((*env)->ExceptionCheck(env) || !paths[index]) break;
        acquired++;
    }
    uint32_t warmed = 0;
    if (!(*env)->ExceptionCheck(env)) warmed = meldrite_runtime_warmup(paths, (size_t)count, 4);
    for (jsize index = 0; index < count; index++) {
        if (paths[index] && strings[index]) (*env)->ReleaseStringUTFChars(env, strings[index], paths[index]);
        if (strings[index]) (*env)->DeleteLocalRef(env, strings[index]);
    }
    (void)acquired;
    free(paths);
    free(strings);
    return (jint)warmed;
}
