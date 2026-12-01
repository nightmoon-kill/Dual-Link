package com.nakpaaiyaa.duallink;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;

final class ControllerArt extends Drawable {
    enum Shape { CROSS, DIRECTION, LEFT_SHOULDER, RIGHT_SHOULDER, FACE, PILL, SCREEN_STATUS }

    static final int DECK = 0xff1a1b1e;
    static final int KEY_TEXT = 0xff4b4d51;
    private static final int KEY_TOP = 0xfff4f4f4;
    private static final int KEY_SHADOW = 0xff9a9da2;
    private static final int KEY_PRESSED = 0xffc0db9d;

    private final Shape shape;
    private final int activeScreen;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path crossArm = new Path();
    private final RectF area = new RectF();
    private boolean pressed;
    private boolean focused;

    ControllerArt(Shape shape) { this(shape, -1); }

    ControllerArt(Shape shape, int activeScreen) {
        this.shape = shape;
        this.activeScreen = activeScreen;
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        canvas.save();
        canvas.translate(bounds.left, bounds.top);
        canvas.scale(bounds.width() / 100f, bounds.height() / 100f);
        switch (shape) {
            case CROSS: drawCross(canvas); break;
            case DIRECTION: drawDirection(canvas); break;
            case LEFT_SHOULDER: drawShoulder(canvas, false); break;
            case RIGHT_SHOULDER: drawShoulder(canvas, true); break;
            case FACE: drawFace(canvas); break;
            case PILL: drawPill(canvas); break;
            case SCREEN_STATUS: drawScreenStatus(canvas); break;
        }
        canvas.restore();
    }

    private int faceColor() { return pressed || focused ? KEY_PRESSED : KEY_TOP; }

    private void drawCross(Canvas canvas) {
        path.reset();
        area.set(32, 2, 68, 94);
        path.addRoundRect(area, 8, 8, Path.Direction.CW);
        crossArm.reset();
        area.set(2, 32, 98, 67);
        crossArm.addRoundRect(area, 8, 8, Path.Direction.CW);
        path.op(crossArm, Path.Op.UNION);
        drawRaisedPath(canvas, 4, KEY_TOP);
        paint.setColor(0xffc8cace);
        canvas.drawCircle(50, 49.5f, 10.5f, paint);
    }

    private void drawDirection(Canvas canvas) {
        if (!pressed && !focused) return;
        paint.setColor(KEY_PRESSED);
        canvas.drawRoundRect(12, 12, 88, 86, 14, 14, paint);
    }

    private void drawShoulder(Canvas canvas, boolean right) {
        if (right) {
            canvas.translate(100, 0);
            canvas.scale(-1, 1);
        }
        path.reset();
        path.moveTo(3, 27);
        path.quadTo(3, 12, 13, 12);
        path.lineTo(91, 12);
        path.quadTo(100, 12, 97, 33);
        path.quadTo(95, 49, 81, 55);
        path.lineTo(58, 66);
        path.quadTo(53, 69, 48, 82);
        path.quadTo(44, 89, 36, 89);
        path.lineTo(13, 89);
        path.quadTo(3, 89, 3, 75);
        path.close();
        drawRaisedPath(canvas, 8, faceColor());
    }

    private void drawRaisedPath(Canvas canvas, int depth, int top) {
        paint.setColor(KEY_SHADOW);
        canvas.save();
        canvas.translate(0, depth);
        canvas.drawPath(path, paint);
        canvas.restore();
        paint.setColor(top);
        canvas.drawPath(path, paint);
    }

    private void drawFace(Canvas canvas) {
        paint.setColor(KEY_SHADOW);
        canvas.drawCircle(50, 53, 44, paint);
        paint.setColor(faceColor());
        canvas.drawCircle(50, 47, 44, paint);
    }

    private void drawPill(Canvas canvas) {
        paint.setColor(KEY_SHADOW);
        canvas.drawRoundRect(4, 18, 96, 89, 25, 35, paint);
        paint.setColor(faceColor());
        canvas.drawRoundRect(4, 10, 96, 80, 25, 35, paint);
    }

    private void drawScreenStatus(Canvas canvas) {
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(32);
        for (int i = 0; i < 2; i++) {
            int left = i * 53;
            paint.setColor(i == activeScreen ? PixelTheme.LCD : 0xff65696e);
            canvas.drawRoundRect(left + 1, 18, left + 46, 70, 5, 6, paint);
            canvas.drawRect(left + 17, 72, left + 30, 80, paint);
            paint.setColor(i == activeScreen ? PixelTheme.LCD_INK : 0xff16191b);
            canvas.drawText(Integer.toString(i + 1), left + 23.5f, 56, paint);
        }
    }

    @Override public boolean isStateful() { return shape != Shape.CROSS && shape != Shape.SCREEN_STATUS; }

    @Override protected boolean onStateChange(int[] state) {
        boolean newPressed = false;
        boolean newFocused = false;
        for (int value : state) {
            newPressed |= value == android.R.attr.state_pressed;
            newFocused |= value == android.R.attr.state_focused;
        }
        if (pressed == newPressed && focused == newFocused) return false;
        pressed = newPressed;
        focused = newFocused;
        invalidateSelf();
        return true;
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
