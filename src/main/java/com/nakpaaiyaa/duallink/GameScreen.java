package com.nakpaaiyaa.duallink;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;

final class GameScreen extends FrameLayout {
    private final GameView game;
    private final ImageButton soundButton;

    GameScreen(Context context, int side, Runnable select, Runnable toggleMute) {
        super(context);
        game = new GameView(context, side);
        game.setOnClickListener(view -> select.run());
        addView(game, new LayoutParams(-1, -1));

        soundButton = new ImageButton(context);
        soundButton.setPadding(0, 0, 0, 0);
        soundButton.setScaleType(ImageView.ScaleType.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0x880e1011);
        soundButton.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66ffffff),
                new InsetDrawable(circle, dp(10)), null));
        soundButton.setOnClickListener(view -> toggleMute.run());
        addView(soundButton, new LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.RIGHT));
    }

    void display(long session) { game.display(session); }

    void setGameDescription(String description) { game.setContentDescription(description); }

    void setMuted(boolean muted, String actionDescription) {
        soundButton.setImageResource(muted ? R.drawable.ic_sound_off : R.drawable.ic_sound_on);
        soundButton.setContentDescription(actionDescription);
        soundButton.setTooltipText(actionDescription);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
