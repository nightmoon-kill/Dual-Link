package com.nakpaaiyaa.duallink;

import android.graphics.Rect;

final class DsLayout {
    static final int WIDTH = 256;
    static final int HEIGHT = 192;
    private static final int PANEL_WIDTH = 360, PANEL_HEIGHT = 240;

    final Rect bezel = new Rect();
    final Rect large = new Rect();
    final Rect small = new Rect();
    private boolean touchLarge;

    void setTouchLarge(boolean value) { touchLarge = value; }

    Rect stylus() { return touchLarge ? large : small; }

    void resize(int width, int height) {
        float fit = Math.min(width / (float) PANEL_WIDTH, height / (float) PANEL_HEIGHT);
        int x = (width - Math.round(PANEL_WIDTH * fit)) / 2;
        int y = (height - Math.round(PANEL_HEIGHT * fit)) / 2;
        set(bezel, x, y, fit, 0, 0, PANEL_WIDTH, PANEL_HEIGHT);
        set(large, x, y, fit, 5, 5, 261, 197);
        set(small, x, y, fit, 267, 168, 355, 234);
    }

    private void set(Rect rect, int x, int y, float scale, int left, int top, int right, int bottom) {
        rect.set(x + Math.round(left * scale), y + Math.round(top * scale),
                 x + Math.round(right * scale), y + Math.round(bottom * scale));
    }

    int touchX(float x) {
        Rect rect = stylus();
        return Math.max(0, Math.min(WIDTH - 1, (int) ((x - rect.left) * WIDTH / rect.width())));
    }

    int touchY(float y) {
        Rect rect = stylus();
        return Math.max(0, Math.min(HEIGHT - 1, (int) ((y - rect.top) * HEIGHT / rect.height())));
    }
}
