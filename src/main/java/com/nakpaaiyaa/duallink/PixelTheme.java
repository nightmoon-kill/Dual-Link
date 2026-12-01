package com.nakpaaiyaa.duallink;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;

final class PixelTheme {
    static final int SHELL = 0xffe1ddcf;
    static final int PAPER = 0xfff3efe3;
    static final int INK = 0xff2c302b;
    static final int MUTED = 0xff55584d;
    static final int EDGE = 0xff615d53;
    static final int SHADOW = 0xffaca696;
    static final int BEZEL = 0xff383a41;
    static final int SCREEN = 0xff131817;
    static final int LCD = 0xffc6d49a;
    static final int LCD_INK = 0xff26391d;
    static final int LCD_DARK = 0xff8c9e68;
    static final int BERRY = 0xff8c325c;
    static final int WHITE = 0xfffff9ee;

    private PixelTheme() {}

    static Drawable panel(int fill, int edge, int shadow, int pixel) {
        return new PixelPanel(fill, edge, shadow, pixel);
    }

    static Drawable button(int fill, int pressed, int edge, int shadow, int pixel) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, panel(pressed, edge, edge, pixel));
        states.addState(new int[] {android.R.attr.state_focused}, panel(fill, BERRY, shadow, pixel));
        states.addState(new int[0], panel(fill, edge, shadow, pixel));
        return states;
    }

    private static final class PixelPanel extends Drawable {
        private final Paint paint = new Paint();
        private final int edge, shadow, fill, pixel;

        private PixelPanel(int fill, int edge, int shadow, int pixel) {
            this.fill = fill;
            this.edge = edge;
            this.shadow = shadow;
            this.pixel = pixel;
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int left = bounds.left, top = bounds.top, right = bounds.right, bottom = bounds.bottom;
            int p = Math.min(pixel, Math.min(bounds.width(), bounds.height()) / 8);
            stepped(canvas, left, top + p, right, bottom, p, shadow);
            stepped(canvas, left, top, right, bottom - p, p, edge);
            stepped(canvas, left + p, top + p, right - p, bottom - 2 * p, p, fill);
        }

        private void stepped(Canvas canvas, int left, int top, int right, int bottom, int p, int color) {
            paint.setColor(color);
            canvas.drawRect(left + p, top, right - p, bottom, paint);
            canvas.drawRect(left, top + p, right, bottom - p, paint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
