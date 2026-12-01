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
import android.widget.LinearLayout;

final class GameScreen extends FrameLayout {
    private final GameView game;
    private final ImageButton soundButton;
    private final ImageButton swapButton;

    GameScreen(Context context, int side, boolean nds, Runnable select, Runnable toggleMute, Runnable swapScreens) {
        super(context);
        setMotionEventSplittingEnabled(true);
        game = new GameView(context, side, nds);
        game.setOnClickListener(view -> select.run());
        addView(game, new LayoutParams(-1, -1));

        LinearLayout actions = new LinearLayout(context);
        swapButton = nds ? cornerButton(context, swapScreens) : null;
        if (swapButton != null) {
            swapButton.setImageResource(R.drawable.ic_swap_ds);
            actions.addView(swapButton, new LinearLayout.LayoutParams(dp(44), dp(44)));
        }
        soundButton = cornerButton(context, toggleMute);
        actions.addView(soundButton, new LinearLayout.LayoutParams(dp(44), dp(44)));
        addView(actions, new LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT));
    }

    private ImageButton cornerButton(Context context, Runnable onClick) {
        ImageButton button = new ImageButton(context);
        button.setPadding(0, 0, 0, 0);
        button.setScaleType(ImageView.ScaleType.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0x880e1011);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66ffffff),
                new InsetDrawable(circle, dp(8)), null));
        button.setOnClickListener(view -> onClick.run());
        return button;
    }

    void display(long session) { game.display(session); }

    void releaseStylus() { game.releaseStylus(); }

    void setFillAvailable(boolean value) { game.setFillAvailable(value); }

    void setTouchLarge(boolean value, String actionDescription) {
        if (swapButton == null) return;
        game.setTouchLarge(value);
        swapButton.setContentDescription(actionDescription);
        swapButton.setTooltipText(actionDescription);
    }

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
