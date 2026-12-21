package com.keithburgun.scaryracers;

import android.app.Presentation;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.webkit.WebViewAssetLoader;

import com.getcapacitor.BridgeActivity;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;

public class MainActivity extends BridgeActivity {
    static MainActivity current;
    private Presentation companion;
    private DisplayManager displays;
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { updateCompanion(); }
        @Override public void onDisplayRemoved(int id) { updateCompanion(); }
        @Override public void onDisplayChanged(int id) { }
    };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(UpdaterPlugin.class);
        current = this;
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        goImmersive();
        displays = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        applyOrientation();
        // Which screen the game runs on: by default the second (top) screen, with the map and standings on the main one.
        // "Swap screens" in Options flips this and it is remembered.
        if (!getIntent().getBooleanExtra("srMoved", false)) {
            final Display want = wantedDisplay();
            Display mine = getWindowManager().getDefaultDisplay();
            if (want != null && mine != null && mine.getDisplayId() != want.getDisplayId()) {
                final int id = want.getDisplayId();
                getWindow().getDecorView().post(() -> relaunchOn(id));
            }
        }
    }

    private android.content.SharedPreferences prefs() { return getSharedPreferences("scary", MODE_PRIVATE); }

    /** The display the game should be on, or null if there is only one screen. */
    private Display wantedDisplay() {
        if (displays == null) return null;
        Display other = otherDisplay(Display.DEFAULT_DISPLAY);
        if (other == null) return null;
        boolean onMain = prefs().getBoolean("gameOnMain", false);
        return onMain ? displays.getDisplay(Display.DEFAULT_DISPLAY) : other;
    }

    /** Lock the game to its screen's own landscape direction rather than following the motion sensor,
     *  which on a two-screen device belongs to the main screen and can turn the other one upside down.
     *  "Flip game screen" in Options turns it 180 degrees if it still comes out wrong. */
    void applyOrientation() { lockOrientation(this, prefs().getBoolean("flip", false)); }

    static void lockOrientation(android.app.Activity act, boolean flip) {
        try {
            Display d = act.getWindowManager().getDefaultDisplay();
            int o;
            if (d == null || d.getDisplayId() == Display.DEFAULT_DISPLAY) {
                o = flip ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
            } else {
                android.graphics.Point sz = new android.graphics.Point();
                d.getRealSize(sz);
                int rot = d.getRotation();
                boolean sideways = rot == android.view.Surface.ROTATION_90 || rot == android.view.Surface.ROTATION_270;
                boolean naturalLandscape = sideways ? sz.y > sz.x : sz.x >= sz.y;
                if (flip) o = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE;
                else o = naturalLandscape ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_NOSENSOR : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
            }
            act.setRequestedOrientation(o);
        } catch (Exception e) { }
    }

    void flipScreen() {
        prefs().edit().putBoolean("flip", !prefs().getBoolean("flip", false)).apply();
        applyOrientation();
    }

    /** Move the game to the other screen (and the map/standings to this one), and remember the choice. */
    void swapScreens() {
        if (displays == null) return;
        Display mine = getWindowManager().getDefaultDisplay();
        boolean nowOnMain = mine == null || mine.getDisplayId() == Display.DEFAULT_DISPLAY;
        Display t = nowOnMain ? otherDisplay(Display.DEFAULT_DISPLAY) : displays.getDisplay(Display.DEFAULT_DISPLAY);
        if (t == null) return;
        prefs().edit().putBoolean("gameOnMain", !nowOnMain).putBoolean("flip", false).apply();
        relaunchOn(t.getDisplayId());
    }

    private void relaunchOn(int displayId) {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            if (companion != null) { companion.dismiss(); companion = null; }
            if (CompanionActivity.current != null) { CompanionActivity.current.finish(); companionActivityDisplay = -1; }
            android.app.ActivityOptions opts = android.app.ActivityOptions.makeBasic();
            opts.setLaunchDisplayId(displayId);
            android.content.Intent i = new android.content.Intent(this, MainActivity.class);
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
            i.putExtra("srMoved", true);
            startActivity(i, opts.toBundle());
            finish();
        } catch (Exception e) { }
    }

    @Override
    public void onResume() {
        super.onResume();
        goImmersive();
        if (displays != null) displays.registerDisplayListener(displayListener, null);
        updateCompanion();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (displays != null) displays.unregisterDisplayListener(displayListener);
    }

    @Override
    public void onDestroy() {
        if (companion != null) { companion.dismiss(); companion = null; }
        if (CompanionActivity.current != null) CompanionActivity.current.finish();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) goImmersive();
    }

    private void goImmersive() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        c.hide(WindowInsetsCompat.Type.systemBars());
        c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    // ---- controller: forwarded to the page as a standard-mapping gamepad (window.__npadSet) ----
    private final float[] padB = new float[17];
    private final float[] padA = new float[4];
    private float hatX = 0, hatY = 0;

    private static boolean fromPad(InputDevice d, int source) {
        return (source & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
            || (source & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            || (d != null && ((d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD));
    }

    private static int padIndex(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A: return 0;
            case KeyEvent.KEYCODE_BUTTON_B: return 1;
            case KeyEvent.KEYCODE_BUTTON_X: return 2;
            case KeyEvent.KEYCODE_BUTTON_Y: return 3;
            case KeyEvent.KEYCODE_BUTTON_L1: return 4;
            case KeyEvent.KEYCODE_BUTTON_R1: return 5;
            case KeyEvent.KEYCODE_BUTTON_L2: return 6;
            case KeyEvent.KEYCODE_BUTTON_R2: return 7;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return 8;
            case KeyEvent.KEYCODE_BUTTON_START: return 9;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return 10;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return 11;
            case KeyEvent.KEYCODE_DPAD_UP: return 12;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 13;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 14;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 15;
            case KeyEvent.KEYCODE_BUTTON_MODE: return 16;
            default: return -1;
        }
    }

    private void pushPad() {
        if (getBridge() == null || getBridge().getWebView() == null) return;
        StringBuilder sb = new StringBuilder("window.__npadSet&&window.__npadSet({b:[");
        for (int i = 0; i < 17; i++) { if (i > 0) sb.append(','); sb.append(padB[i]); }
        sb.append("],a:[");
        for (int i = 0; i < 4; i++) { if (i > 0) sb.append(','); sb.append(padA[i]); }
        sb.append("]})");
        final String js = sb.toString();
        getBridge().getWebView().post(() -> getBridge().getWebView().evaluateJavascript(js, null));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (handlePadKey(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    boolean handlePadKey(KeyEvent e) {
        int idx = padIndex(e.getKeyCode());
        if (idx >= 0 && fromPad(e.getDevice(), e.getSource())) {
            if (e.getAction() == KeyEvent.ACTION_DOWN || e.getAction() == KeyEvent.ACTION_UP) {
                padB[idx] = e.getAction() == KeyEvent.ACTION_DOWN ? 1f : 0f;
                pushPad();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (handlePadMotion(e)) return true;
        return super.dispatchGenericMotionEvent(e);
    }

    boolean handlePadMotion(MotionEvent e) {
        if (fromPad(e.getDevice(), e.getSource()) && e.getAction() == MotionEvent.ACTION_MOVE) {
            padA[0] = e.getAxisValue(MotionEvent.AXIS_X);
            padA[1] = e.getAxisValue(MotionEvent.AXIS_Y);
            padA[2] = e.getAxisValue(MotionEvent.AXIS_Z);
            padA[3] = e.getAxisValue(MotionEvent.AXIS_RZ);
            float lt = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE));
            float rt = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
            if (lt > 0.02f || padB[6] > 0) padB[6] = lt;
            if (rt > 0.02f || padB[7] > 0) padB[7] = rt;
            float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X), hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if (hx != hatX || hy != hatY) {
                hatX = hx; hatY = hy;
                padB[14] = hx < -0.5f ? 1f : 0f; padB[15] = hx > 0.5f ? 1f : 0f;
                padB[12] = hy < -0.5f ? 1f : 0f; padB[13] = hy > 0.5f ? 1f : 0f;
            }
            pushPad();
            return true;
        }
        return false;
    }

    /** Second screen (e.g. the AYN Thor's bottom display): show the companion page with the map, standings and physics panel. */
    static volatile boolean dualEnabled = true;
    private int companionActivityDisplay = -1;

    void setDual(boolean on) {
        dualEnabled = on;
        runOnUiThread(this::updateCompanion);
    }

    private Display pickSecondDisplay() {
        Display mine = getWindowManager().getDefaultDisplay();
        return otherDisplay(mine == null ? Display.DEFAULT_DISPLAY : mine.getDisplayId());
    }

    private Display otherDisplay(int myId) {
        if (displays == null) return null;
        Display best = null;
        for (Display d : displays.getDisplays()) {
            if (d.getDisplayId() == myId || !d.isValid()) continue;
            if ((d.getFlags() & Display.FLAG_PRIVATE) != 0) continue;
            boolean pres = (d.getFlags() & Display.FLAG_PRESENTATION) != 0;
            if (best == null || pres) best = d;
            if (pres) break;
        }
        return best;
    }

    private void updateCompanion() {
        if (displays == null) return;
        Display target = dualEnabled ? pickSecondDisplay() : null;
        if (companion != null && (target == null || companion.getDisplay().getDisplayId() != target.getDisplayId())) {
            companion.dismiss(); companion = null;
        }
        if (target == null) {
            if (CompanionActivity.current != null) { CompanionActivity.current.finish(); companionActivityDisplay = -1; }
            return;
        }
        if (companion != null) return;
        if (CompanionActivity.current != null && companionActivityDisplay == target.getDisplayId()) return;
        try {
            companion = new CompanionScreen(this, target);
            companion.show();
            return;
        } catch (Exception e) {
            companion = null;
        }
        // Some devices don't allow overlay presentations on their second screen: open a companion activity there instead.
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                android.app.ActivityOptions opts = android.app.ActivityOptions.makeBasic();
                opts.setLaunchDisplayId(target.getDisplayId());
                android.content.Intent i = new android.content.Intent(this, CompanionActivity.class);
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                startActivity(i, opts.toBundle());
                companionActivityDisplay = target.getDisplayId();
            } catch (Exception e) {
                companionActivityDisplay = -1;
            }
        }
    }

    /** The companion page in a WebView that shares the game's https://localhost origin. */
    static WebView makeCompanionView(final Context ctx) {
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
            .setDomain("localhost")
            .addPathHandler("/", new WebViewAssetLoader.PathHandler() {
                @Override
                public WebResourceResponse handle(@NonNull String path) {
                    if (path.isEmpty()) path = "index.html";
                    try {
                        InputStream in = ctx.getAssets().open("public/" + path);
                        String mime = URLConnection.guessContentTypeFromName(path);
                        if (path.endsWith(".js")) mime = "application/javascript";
                        else if (path.endsWith(".css")) mime = "text/css";
                        else if (path.endsWith(".woff2")) mime = "font/woff2";
                        else if (path.endsWith(".mp3")) mime = "audio/mpeg";
                        return new WebResourceResponse(mime == null ? "application/octet-stream" : mime, null, in);
                    } catch (IOException e) {
                        return null;
                    }
                }
            })
            .build();
        WebView wv = new WebView(ctx);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        wv.setBackgroundColor(0xFF0D0A18);
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }
        });
        wv.loadUrl("https://localhost/index.html#companion");
        return wv;
    }

    static class CompanionScreen extends Presentation {
        CompanionScreen(Context ctx, Display display) { super(ctx, display); }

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
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            WebView wv = makeCompanionView(getContext());
            setContentView(wv);
            wv.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }
}
