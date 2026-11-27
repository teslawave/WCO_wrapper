package com.wco_fun.wco_wrapper;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/**
 * Minimal in-app browser for TV. Supports fullscreen video and a remote-driven
 * pointer: arrow keys move the pointer, OK clicks, Back exits fullscreen / closes.
 */
public class PlayerActivity extends Activity {
    public static final String EXTRA_URL = "url";

    private FrameLayout root;
    private WebView web;
    private PointerView pointer;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private String startHost;

    private float px, py;
    private long lastMoveTime;
    private int moveStreak;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        web = new WebView(this);
        web.setFocusable(false);
        web.setFocusableInTouchMode(false);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pointer = new PointerView(this);
        pointer.setVisibility(WebLauncher.isTv(this) ? View.VISIBLE : View.GONE);
        root.addView(pointer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setUserAgentString("Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");

        String url = getIntent().getStringExtra(EXTRA_URL);
        startHost = url == null ? null : Uri.parse(url).getHost();

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // allow redirects, but block user-initiated jumps to other sites (ads)
                if (!request.isForMainFrame() || !request.hasGesture()) return false;
                String host = request.getUrl().getHost();
                return !sameSite(host, startHost);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customCallback = callback;
                web.setVisibility(View.GONE);
                root.addView(view, 0, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) return;
                root.removeView(customView);
                customView = null;
                web.setVisibility(View.VISIBLE);
                if (customCallback != null) customCallback.onCustomViewHidden();
                customCallback = null;
            }

            @Override
            public boolean onCreateWindow(WebView v, boolean dialog, boolean gesture, android.os.Message msg) {
                return false; // block popups
            }

            @Override
            public Bitmap getDefaultVideoPoster() {
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });

        if (url != null) web.loadUrl(url);
        root.post(new Runnable() {
            @Override
            public void run() {
                px = root.getWidth() / 2f;
                py = root.getHeight() / 2f;
                pointer.set(px, py);
            }
        });
    }

    private static boolean sameSite(String a, String b) {
        if (a == null || b == null) return false;
        return a.equals(b) || a.endsWith("." + b) || b.endsWith("." + a)
                || rootDomain(a).equals(rootDomain(b));
    }

    private static String rootDomain(String host) {
        String[] p = host.split("\\.");
        return p.length >= 2 ? p[p.length - 2] + "." + p[p.length - 1] : host;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        // fullscreen video: let the video view handle keys except Back
        if (customView != null) {
            if (code == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP) {
                web.getWebChromeClient().onHideCustomView();
                return true;
            }
            if (code == KeyEvent.KEYCODE_BACK) return true;
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                if (e.getAction() == KeyEvent.ACTION_UP) tap(root.getWidth() / 2f, root.getHeight() / 2f);
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (e.getAction() == KeyEvent.ACTION_DOWN) movePointer(code);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                if (e.getAction() == KeyEvent.ACTION_UP) tap(px, py);
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (e.getAction() == KeyEvent.ACTION_UP) tap(root.getWidth() / 2f, root.getHeight() / 2f);
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (e.getAction() == KeyEvent.ACTION_UP) {
                    if (web.canGoBack()) web.goBack(); else finish();
                }
                return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private void movePointer(int code) {
        long now = SystemClock.uptimeMillis();
        moveStreak = (now - lastMoveTime < 150) ? Math.min(moveStreak + 1, 12) : 0;
        lastMoveTime = now;
        float step = 20f + moveStreak * 10f;
        int w = root.getWidth(), h = root.getHeight();
        float edge = 40f;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:  px = Math.max(0, px - step); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: px = Math.min(w - 1, px + step); break;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (py <= edge) web.scrollBy(0, (int) -step); else py = Math.max(0, py - step);
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (py >= h - edge) web.scrollBy(0, (int) step); else py = Math.min(h - 1, py + step);
                break;
        }
        pointer.set(px, py);
    }

    private void tap(float x, float y) {
        long t = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0);
        web.dispatchTouchEvent(down);
        web.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        root.removeAllViews();
        web.destroy();
        super.onDestroy();
    }

    private static class PointerView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float x, y;

        PointerView(Context c) {
            super(c);
            setFocusable(false);
            setClickable(false);
            fill.setColor(0xAAFF6D00);
            ring.setColor(0xFFFFFFFF);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(4f);
        }

        void set(float nx, float ny) {
            x = nx;
            y = ny;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawCircle(x, y, 18f, fill);
            canvas.drawCircle(x, y, 18f, ring);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return false;
        }
    }
}
