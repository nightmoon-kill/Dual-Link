package com.nakpaaiyaa.duallink;

final class DsEmulator {
    static { System.loadLibrary("duallink_nds"); }

    static native int open(String a, String b, String saveA, String saveB, long[] handleOut);
    static native void close(long session);
    static native void pause(long session, boolean paused);
    static native void input(long session, int side, int keys);
    static native void touch(long session, int side, int x, int y);
    static native int video(long session, int side, int[] pixels, int previous);
    static native int audio(long session, int side, short[] pcm);
}
