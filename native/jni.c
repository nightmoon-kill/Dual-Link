#include <jni.h>
#include "engine.h"

#define API(name) Java_com_nakpaaiyaa_duallink_Emulator_##name
#define SESSION ((LinkSession*)(uintptr_t)handle)

JNIEXPORT jint JNICALL API(open)(JNIEnv* env, jclass type, jstring a, jstring b,
                                 jstring sa, jstring sb, jlongArray handleOut) {
    (void) type;
    jstring inputs[] = {a, b, sa, sb};
    const char* paths[4] = {0};
    LinkSession* session = NULL;
    int error = 5;
    for (int i = 0; i < 4; ++i) {
        paths[i] = (*env)->GetStringUTFChars(env, inputs[i], NULL);
        if (!paths[i]) goto done;
    }
    session = link_open(paths, paths + 2, &error);
done:
    for (int i = 0; i < 4; ++i) {
        if (paths[i]) (*env)->ReleaseStringUTFChars(env, inputs[i], paths[i]);
    }
    if (!session) return error;

    // Android can tag a native pointer's high byte. Its Java long may be negative.
    jlong handle = (jlong)(uintptr_t)session;
    (*env)->SetLongArrayRegion(env, handleOut, 0, 1, &handle);
    if ((*env)->ExceptionCheck(env)) {
        link_close(session);
        return 5;
    }
    return 0;
}

JNIEXPORT void JNICALL API(close)(JNIEnv* env, jclass type, jlong handle) {
    link_close(SESSION);
}

JNIEXPORT void JNICALL API(input)(JNIEnv* env, jclass type, jlong handle, jint side, jint keys) {
    link_input(SESSION, side, keys);
}

JNIEXPORT void JNICALL API(pause)(JNIEnv* env, jclass type, jlong handle, jboolean paused) {
    link_pause(SESSION, paused);
}

JNIEXPORT jint JNICALL API(dimensions)(JNIEnv* env, jclass type, jlong handle, jint side) {
    return link_dimensions(SESSION, side);
}

JNIEXPORT jint JNICALL API(video)(JNIEnv* env, jclass type, jlong handle, jint side, jintArray pixels, jint previous) {
    jint* out = (*env)->GetIntArrayElements(env, pixels, NULL);
    if (!out) return previous;
    int frame = link_video(SESSION, side, (uint32_t*)out, (unsigned)previous);
    (*env)->ReleaseIntArrayElements(env, pixels, out, frame == previous ? JNI_ABORT : 0);
    return frame;
}

JNIEXPORT jint JNICALL API(audio)(JNIEnv* env, jclass type, jlong handle, jint side, jshortArray samples) {
    jshort* out = (*env)->GetShortArrayElements(env, samples, NULL);
    if (!out) return 0;
    int count = (int)link_audio(SESSION, side, out, (*env)->GetArrayLength(env, samples));
    (*env)->ReleaseShortArrayElements(env, samples, out, count ? 0 : JNI_ABORT);
    return count;
}
