package com.nakpaaiyaa.duallink;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

final class LinkGlyph extends View {
    private static final String[] PIXELS = {
        "........##.........##........",
        "........#...........#........",
        "..#######...........#######..",
        ".#ooooooo#.........#ooooooo#.",
        "#o#######o#.......#o#######o#",
        "#o#+++++#o#.......#o#+++++#o#",
        "#o#++#++#o####.####o#+++++#o#",
        "#o#+++++#o#..###..#o#++#++#o#",
        "#o#######o#.......#o#######o#",
        "#ooooooooo#.......#ooooooooo#",
        "#o#ooooo#o#.......#o#ooooo#o#",
        "####oooooo#.......####oooooo#",
        "#o#oooo###........#o#oooo###.",
        ".#######...........#######..."
    };
    private final Paint paint = new Paint();

    LinkGlyph(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        int columns = PIXELS[0].length();
        int rows = PIXELS.length;
        int unit = Math.min(getWidth() / columns, getHeight() / rows);
        int left = (getWidth() - columns * unit) / 2;
        int top = (getHeight() - rows * unit) / 2;
        for (int y = 0; y < rows; y++) {
            String row = PIXELS[y];
            for (int x = 0; x < row.length(); x++) {
                char pixel = row.charAt(x);
                if (pixel == '.') continue;
                paint.setColor(pixel == '#' ? PixelTheme.LCD_INK
                        : pixel == 'o' ? PixelTheme.LCD_DARK : PixelTheme.PAPER);
                int x0 = left + x * unit;
                int y0 = top + y * unit;
                canvas.drawRect(x0, y0, x0 + unit, y0 + unit, paint);
            }
        }
    }
}
