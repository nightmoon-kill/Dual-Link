package com.nakpaaiyaa.duallink;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import android.view.MotionEvent;

final class GameView extends View {
    private final Paint paint = new Paint();
    private final Rect destination = new Rect();
    private Bitmap bitmap;
    private int[] pixels;
    private int previous;
    private long handle;
    private final int side;
    private final DsLayout ds;
    private final Rect topImage = new Rect(0, 0, DsLayout.WIDTH, DsLayout.HEIGHT);
    private final Rect bottomImage = new Rect(0, DsLayout.HEIGHT, DsLayout.WIDTH, DsLayout.HEIGHT * 2);
    private int stylusPointer = -1;
    private boolean touchLarge;
    private boolean fillAvailable;

    GameView(Context context, int side, boolean nds) {
        super(context);
        this.side = side;
        ds = nds ? new DsLayout() : null;
        setBackgroundColor(PixelTheme.SCREEN);
    }

    void display(long session) {
        int dimensions = ds == null ? Emulator.dimensions(session, side)
                : (DsLayout.WIDTH << 16) | (DsLayout.HEIGHT * 2);
        int width = dimensions >>> 16;
        int height = dimensions & 0xffff;
        if (handle != session || bitmap == null) {
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            pixels = new int[width * height];
            handle = session;
            previous = -1;
        }
        int frame = ds == null ? Emulator.video(session, side, pixels, previous)
                : DsEmulator.video(session, side, pixels, previous);
        if (frame != previous) {
            previous = frame;
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap == null) return;
        if (ds != null) {
            paint.setColor(PixelTheme.BEZEL);
            canvas.drawRect(ds.bezel, paint);
            paint.setColor(PixelTheme.LCD_DARK);
            canvas.drawRect(ds.small.left - 2, ds.small.top - 2, ds.small.right + 2, ds.small.bottom + 2, paint);
            canvas.drawBitmap(bitmap, touchLarge ? bottomImage : topImage, ds.large, paint);
            canvas.drawBitmap(bitmap, touchLarge ? topImage : bottomImage, ds.small, paint);
            return;
        }
        int width = getWidth();
        int height = getHeight();
        float scale = Math.min((float) width / bitmap.getWidth(), (float) height / bitmap.getHeight());
        if (!fillAvailable && scale >= 1) scale = (int) scale;
        int w = Math.round(bitmap.getWidth() * scale);
        int h = Math.round(bitmap.getHeight() * scale);
        int left = (width - w) / 2;
        int top = (height - h) / 2;
        destination.set(left, top, left + w, top + h);
        canvas.drawBitmap(bitmap, null, destination, paint);
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (ds != null) ds.resize(width, height);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (ds == null || handle == 0) return super.onTouchEvent(event);
        int action = event.getActionMasked();
        int index = event.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN && ds.stylus().contains((int) event.getX(), (int) event.getY())) {
            performClick();
            stylusPointer = event.getPointerId(0);
        } else if (stylusPointer < 0) {
            return super.onTouchEvent(event);
        }
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP
                || (action == MotionEvent.ACTION_POINTER_UP && event.getPointerId(index) == stylusPointer)) {
            releaseStylus();
        } else {
            int pointer = event.findPointerIndex(stylusPointer);
            if (pointer >= 0) DsEmulator.touch(handle, side, ds.touchX(event.getX(pointer)), ds.touchY(event.getY(pointer)));
        }
        return true;
    }

    void setTouchLarge(boolean value) {
        if (ds == null || touchLarge == value) return;
        releaseStylus();
        touchLarge = value;
        ds.setTouchLarge(value);
        invalidate();
    }

    void setFillAvailable(boolean value) {
        if (fillAvailable == value) return;
        fillAvailable = value;
        invalidate();
    }

    void releaseStylus() {
        if (stylusPointer < 0) return;
        stylusPointer = -1;
        DsEmulator.touch(handle, side, -1, -1);
    }

    @Override protected void onDetachedFromWindow() {
        releaseStylus();
        // A detached view may outlive its native session. display() rebinds it on attach.
        handle = 0;
        super.onDetachedFromWindow();
    }
}
