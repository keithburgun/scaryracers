package com.keithburgun.scaryracers;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebView;

/** Fallback for second screens that don't accept a Presentation: the companion page as its own activity. */
public class CompanionActivity extends Activity {
    static CompanionActivity current;
    private WebView wv;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MainActivity.lockOrientation(this, false);
        current = this;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        wv = MainActivity.makeCompanionView(this);
        setContentView(wv);
        wv.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    // If this screen has focus, keep controller input going to the game.
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        MainActivity m = MainActivity.current;
        if (m != null && m.handlePadKey(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        MainActivity m = MainActivity.current;
        if (m != null && m.handlePadMotion(e)) return true;
        return super.dispatchGenericMotionEvent(e);
    }

    @Override
    protected void onDestroy() {
        if (current == this) current = null;
        if (wv != null) wv.destroy();
        super.onDestroy();
    }
}
