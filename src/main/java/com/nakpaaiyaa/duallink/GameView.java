package com.nakpaaiyaa.duallink;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

final class GameView extends View {
    private final Paint paint = new Paint();
    private final Rect destination = new Rect();
    private Bitmap bitmap;
    private int[] pixels;
    private int previous;
    private long handle;
    private final int side;

    GameView(Context context, int side) {
        super(context);
        this.side = side;
        setBackgroundColor(PixelTheme.SCREEN);
    }

    void display(long session) {
        int dimensions = Emulator.dimensions(session, side);
        int width = dimensions >>> 16;
        int height = dimensions & 0xffff;
        if (handle != session || bitmap == null) {
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            pixels = new int[width * height];
            handle = session;
            previous = -1;
        }
        int frame = Emulator.video(session, side, pixels, previous);
        if (frame != previous) {
            previous = frame;
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap == null) return;
        int width = getWidth();
        int height = getHeight();
        float scale = Math.min((float) width / bitmap.getWidth(), (float) height / bitmap.getHeight());
        if (scale >= 1) scale = (int) scale;
        int w = Math.round(bitmap.getWidth() * scale);
        int h = Math.round(bitmap.getHeight() * scale);
        int left = (width - w) / 2;
        int top = (height - h) / 2;
        destination.set(left, top, left + w, top + h);
        canvas.drawBitmap(bitmap, null, destination, paint);
    }
}
