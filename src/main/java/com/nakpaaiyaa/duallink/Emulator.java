package com.nakpaaiyaa.duallink;

final class Emulator {
    static { System.loadLibrary("duallink"); }

    static native int open(String a, String b, String saveA, String saveB, long[] handleOut);
    static native void close(long handle);
    static native void input(long handle, int side, int keys);
    static native void pause(long handle, boolean paused);
    static native int dimensions(long handle, int side);
    static native int video(long handle, int side, int[] pixels, int previous);
    static native int audio(long handle, int side, short[] pcm);
}
