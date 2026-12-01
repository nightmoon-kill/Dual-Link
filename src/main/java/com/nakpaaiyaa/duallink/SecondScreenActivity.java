package com.nakpaaiyaa.duallink;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

public final class SecondScreenActivity extends Activity {
    private MainActivity owner;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        owner = MainActivity.runningActivity;
        if (owner == null || !owner.acceptsSecondScreen(getDisplayId())) {
            finish();
            return;
        }
        MainActivity.hideBars(getWindow());
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        View content = owner.secondaryView(this);
        setContentView(content);
        owner.secondOpened(this, content);
    }

    void openDocument(Intent intent, int request) { startActivityForResult(intent, request); }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (owner != null) owner.receiveDocument(request, result, data);
    }

    private int getDisplayId() {
        return getWindowManager().getDefaultDisplay().getDisplayId();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        return (owner != null && event.getKeyCode() != KeyEvent.KEYCODE_BACK && owner.gameKey(event))
            || super.dispatchKeyEvent(event);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return (owner != null && owner.gameMotion(event)) || super.dispatchGenericMotionEvent(event);
    }

    @Override protected void onDestroy() {
        if (owner != null) owner.secondClosed(this);
        super.onDestroy();
    }
}
