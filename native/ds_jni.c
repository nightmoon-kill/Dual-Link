#include <jni.h>
#include "ds_engine.h"

#define API(name) Java_com_nakpaaiyaa_duallink_DsEmulator_##name
#define SESSION ((DsSession*)(uintptr_t)handle)

JNIEXPORT jint JNICALL API(open)(JNIEnv* env, jclass type, jstring a, jstring b,
                                 jstring sa, jstring sb, jlongArray handleOut) {
    (void) type;
    jstring inputs[] = {a, b, sa, sb};
    const char* paths[4] = {0};
    DsSession* session = NULL;
    int error = 5;
    for (int i = 0; i < 4; ++i) {
        paths[i] = (*env)->GetStringUTFChars(env, inputs[i], NULL);
        if (!paths[i]) goto done;
    }
    session = ds_open(paths, paths + 2, &error);
done:
    for (int i = 0; i < 4; ++i) {
        if (paths[i]) (*env)->ReleaseStringUTFChars(env, inputs[i], paths[i]);
    }
    if (!session) return error;

    // Android can tag a native pointer's high byte. Its Java long may be negative.
    jlong handle = (jlong)(uintptr_t)session;
    (*env)->SetLongArrayRegion(env, handleOut, 0, 1, &handle);
    if ((*env)->ExceptionCheck(env)) {
        ds_close(session);
        return 5;
    }
    return 0;
}

JNIEXPORT void JNICALL API(close)(JNIEnv* env, jclass type, jlong handle) {
    ds_close(SESSION);
}

JNIEXPORT void JNICALL API(input)(JNIEnv* env, jclass type, jlong handle, jint side, jint keys) {
    ds_input(SESSION, side, keys);
}

JNIEXPORT void JNICALL API(pause)(JNIEnv* env, jclass type, jlong handle, jboolean paused) {
    ds_pause(SESSION, paused);
}

JNIEXPORT void JNICALL API(touch)(JNIEnv* env, jclass type, jlong handle, jint side, jint x, jint y) {
    ds_touch(SESSION, side, x, y);
}

JNIEXPORT jint JNICALL API(video)(JNIEnv* env, jclass type, jlong handle, jint side, jintArray pixels, jint previous) {
    if ((*env)->GetArrayLength(env, pixels) < 256 * 192 * 2) return previous;
    jint* out = (*env)->GetIntArrayElements(env, pixels, NULL);
    if (!out) return previous;
    int frame = ds_video(SESSION, side, (uint32_t*)out, (unsigned)previous);
    (*env)->ReleaseIntArrayElements(env, pixels, out, frame == previous ? JNI_ABORT : 0);
    return frame;
}

JNIEXPORT jint JNICALL API(audio)(JNIEnv* env, jclass type, jlong handle, jint side, jshortArray samples) {
    jshort* out = (*env)->GetShortArrayElements(env, samples, NULL);
    if (!out) return 0;
    int count = (int)ds_audio(SESSION, side, out, (*env)->GetArrayLength(env, samples));
    (*env)->ReleaseShortArrayElements(env, samples, out, count ? 0 : JNI_ABORT);
    return count;
}
