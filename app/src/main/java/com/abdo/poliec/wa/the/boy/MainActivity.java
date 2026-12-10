package com.abdo.poliec.wa.the.boy;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    private static final String START_URL = "https://web.whatsapp.com/";
    private static final String WA_HOST = "web.whatsapp.com";

    /* Same desktop identity the شلة ذا بويز shell uses, so WhatsApp serves its
       own desktop build instead of its mobile one. */
    private static final String UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    /* Exactly what WhatsApp's page carries today. The wide rewrite is what makes
       the WebView lay the page out at desktop width instead of phone width. */
    private static final String VIEWPORT_MOBILE =
            "width=device-width,initial-scale=1,maximum-scale=2,shrink-to-fit=no";
    private static final String DESKTOP_VIEWPORT =
            "width=1920,maximum-scale=1,user-scalable=no,viewport-fit=cover";
    private static final Pattern VIEWPORT_TAG =
            Pattern.compile("<meta[^>]+name=[\"']viewport[\"'][^>]*>", Pattern.CASE_INSENSITIVE);

    /* WhatsApp does not always let the served HTML keep the wide viewport, and
       Android then falls back to its default 980px layout, which renders the
       page about twice as large as the شلة ذا بويز shell does. This rewrites the
       viewport meta in the live page as well, which forces the 1920 layout. */
    private static final String VIEWPORT_FIX_JS =
            "(function(){var c='width=1920,maximum-scale=1,user-scalable=no,viewport-fit=cover';"
            + "function fix(){try{var m=document.querySelector('meta[name=\"viewport\"]');"
            + "if(!m){m=document.createElement('meta');m.setAttribute('name','viewport');"
            + "(document.head||document.documentElement).appendChild(m);}"
            + "if(m.getAttribute('content')!==c){m.setAttribute('content',c);}}catch(e){}}"
            + "fix();setTimeout(fix,400);setTimeout(fix,1500);setTimeout(fix,4000);})()";

    /* Telegram's shell opens a person's profile as its own column on the left
       edge: the conversation keeps its width beside it instead of being covered.
       WhatsApp draws that panel as a drawer that floats over the conversation,
       so this pins the drawer to the left edge and reserves the same width on
       the conversation column. It only touches the element WhatsApp tags as
       drawer-right and the conversation container; if either is missing it
       does nothing. */
    private static final String PROFILE_LEFT_JS =
            "(function(){if(window.__wlLeft)return;window.__wlLeft=1;"
            + "var W=0,reserved=false;"
            + "function conv(){return document.querySelector('#main')"
            + "||document.querySelector('[data-testid=\"conversation-panel-wrapper\"]');}"
            + "function unpin(m){try{if(m){m.style.removeProperty('margin-left');}}catch(e){}}"
            + "function fix(){try{"
            + "var d=document.querySelector('[data-testid=\"drawer-right\"]');"
            + "var m=conv();"
            + "if(!d){if(reserved){unpin(m);reserved=false;}return;}"
            + "var r=d.getBoundingClientRect();"
            + "if(!(r.width>120&&r.height>100)){if(reserved){unpin(m);reserved=false;}return;}"
            + "if(!d.__wlCol){W=Math.round(r.width);d.__wlCol=1;}"
            + "var s=d.style;"
            + "s.setProperty('position','fixed','important');"
            + "s.setProperty('left','0','important');s.setProperty('right','auto','important');"
            + "s.setProperty('top','0','important');s.setProperty('bottom','0','important');"
            + "s.setProperty('height','100%','important');s.setProperty('width',W+'px','important');"
            + "s.setProperty('transform','none','important');"
            + "s.setProperty('z-index','300','important');"
            + "if(m&&W>0){m.style.setProperty('margin-left',W+'px','important');reserved=true;}"
            + "}catch(e){}}"
            + "var t=0;function soon(){clearTimeout(t);t=setTimeout(fix,60);}"
            + "new MutationObserver(soon).observe(document.documentElement,{childList:true,subtree:true});"
            + "fix();})()";

    private static final int REQ_FILE = 1001;

    private WebView web;
    private String injectJs = "";
    private long lastImeAt = 0L;
    private ValueCallback<Uri[]> fileCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        injectJs = readRaw(R.raw.inject);
        buildUi();
        setupWeb();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        web.postDelayed(new Runnable() {
            @Override
            public void run() {
                goImmersive();
            }
        }, 300);
    }

    @SuppressWarnings("deprecation")
    private void goImmersive() {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            goImmersive();
            if (web != null) {
                web.requestFocus();
            }
            nudgeIme();
        }
    }

    /* Keyboard apps that type through the input connection (auto-typers run as
       a keyboard) only reach the composer while the WebView holds a live input
       connection. Re-attaching it after every tap, resume and window focus is
       what makes their commits land. */
    private void nudgeIme() {
        if (web == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastImeAt < 400L) {
            return;
        }
        lastImeAt = now;
        try {
            InputMethodManager imm =
                    (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.restartInput(web);
            }
        } catch (Throwable ignored) {
        }
    }

    /* Auto-typers and external keyboards commit through the input connection.
       WhatsApp rebuilds its composer node while text arrives, which leaves the
       connection pointing at a node the page already threw away and the next
       characters are dropped. Every commit re-arms a short, throttled re-attach
       so the connection follows the live node without interrupting a burst. */
    private void afterEdit() {
        if (web == null) {
            return;
        }
        web.postDelayed(new Runnable() {
            @Override
            public void run() {
                nudgeIme();
            }
        }, 150L);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        boolean handled = super.dispatchTouchEvent(ev);
        if (ev.getActionMasked() == MotionEvent.ACTION_UP && web != null) {
            web.postDelayed(new Runnable() {
                @Override
                public void run() {
                    nudgeIme();
                }
            }, 120);
        }
        return handled;
    }

    /* The paired session lives in the WebView's cookie and storage jars on
       disk. Flush them whenever the app leaves the foreground so a kill or a
       restart never costs him the pairing. */
    @Override
    protected void onPause() {
        super.onPause();
        try {
            CookieManager.getInstance().flush();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            CookieManager.getInstance().flush();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        goImmersive();
        nudgeIme();
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    /* The composer connection has to be wrapped on the WebView itself, so the
       wrapper follows every connection the view creates. */
    private class ShellWebView extends WebView {
        ShellWebView(Context context) {
            super(context);
        }

        @Override
        public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
            InputConnection ic = super.onCreateInputConnection(outAttrs);
            if (ic == null) {
                return null;
            }
            outAttrs.imeOptions |= EditorInfo.IME_FLAG_NO_FULLSCREEN;
            return new InputConnectionWrapper(ic, false) {
                @Override
                public boolean commitText(CharSequence text, int newCursorPosition) {
                    boolean ok = super.commitText(text, newCursorPosition);
                    afterEdit();
                    return ok;
                }

                @Override
                public boolean setComposingText(CharSequence text, int newCursorPosition) {
                    boolean ok = super.setComposingText(text, newCursorPosition);
                    afterEdit();
                    return ok;
                }

                @Override
                public boolean finishComposingText() {
                    boolean ok = super.finishComposingText();
                    afterEdit();
                    return ok;
                }

                @Override
                public boolean deleteSurroundingText(int beforeLength, int afterLength) {
                    boolean ok = super.deleteSurroundingText(beforeLength, afterLength);
                    afterEdit();
                    return ok;
                }

                @Override
                public boolean sendKeyEvent(KeyEvent event) {
                    boolean ok = super.sendKeyEvent(event);
                    afterEdit();
                    return ok;
                }
            };
        }
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0A0A0E);
        web = new ShellWebView(this);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private void setupWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        s.setUserAgentString(UA);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setBackgroundColor(0xFF0A0A0E);
        web.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN && !v.hasFocus()) {
                    v.requestFocus();
                }
                return false;
            }
        });
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.requestFocus();

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest request) {
                try {
                    String url = request.getUrl().toString();
                    if (request.isForMainFrame() && url.startsWith("https://" + WA_HOST)) {
                        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                        c.setConnectTimeout(15000);
                        c.setReadTimeout(20000);
                        c.setRequestProperty("User-Agent", UA);
                        c.setRequestProperty("Accept-Encoding", "identity");
                        String ck = CookieManager.getInstance().getCookie(url);
                        if (ck != null && ck.length() > 0) {
                            c.setRequestProperty("Cookie", ck);
                        }
                        InputStream in = c.getInputStream();
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            bo.write(buf, 0, n);
                        }
                        in.close();
                        c.disconnect();
                        String html = new String(bo.toByteArray(), "UTF-8");
                        String patched = html;
                        if (patched.contains(VIEWPORT_MOBILE)) {
                            patched = patched.replace(VIEWPORT_MOBILE, DESKTOP_VIEWPORT);
                        } else {
                            Matcher m = VIEWPORT_TAG.matcher(patched);
                            if (m.find()) {
                                patched = m.replaceFirst(
                                        "<meta name=\"viewport\" content=\"" + DESKTOP_VIEWPORT + "\">");
                            }
                        }
                        if (!patched.equals(html)) {
                            return new WebResourceResponse("text/html", "utf-8",
                                    new ByteArrayInputStream(patched.getBytes("UTF-8")));
                        }
                    }
                } catch (Throwable ignored) {
                }
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                Uri u = request.getUrl();
                String host = u.getHost() == null ? "" : u.getHost();
                if (host.equals(WA_HOST) || host.endsWith(".whatsapp.com")
                        || host.endsWith(".whatsapp.net")) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Throwable ignored) {
                }
                return true;
            }

            @Override
            public void onPageCommitVisible(WebView v, String url) {
                v.evaluateJavascript(VIEWPORT_FIX_JS, null);
                v.evaluateJavascript(PROFILE_LEFT_JS, null);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(VIEWPORT_FIX_JS, null);
                v.evaluateJavascript(PROFILE_LEFT_JS, null);
                if (injectJs != null && injectJs.length() > 0) {
                    v.evaluateJavascript(injectJs, null);
                }
                v.requestFocus();
                nudgeIme();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        request.grant(request.getResources());
                    }
                });
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb,
                                             FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = cb;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE);
                    return true;
                } catch (Throwable t) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        web.loadUrl(START_URL);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (fileCallback != null) {
                fileCallback.onReceiveValue(
                        WebChromeClient.FileChooserParams.parseResult(resultCode, data));
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    /* The page owns sending: WhatsApp's composer sends on Enter. This only arms
       a single check for the case where the key never reached the page. */
    private void armFallbackViaJs() {
        if (web == null) {
            return;
        }
        web.evaluateJavascript(
                "(function(){try{return (window.__abdoEnterFallback"
                + "?window.__abdoEnterFallback('native'):'no-hook');}catch(err){return 'err:'+err;}})()",
                null);
    }

    private static boolean isSendKey(int code) {
        return code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER
                || code == KeyEvent.KEYCODE_DPAD_CENTER;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        /* Tab never reaches the WebView, so it cannot move DOM focus onto one
           of the page's buttons. Consumed here, before any navigation happens. */
        if (e.getKeyCode() == KeyEvent.KEYCODE_TAB) {
            return true;
        }
        if (isSendKey(e.getKeyCode()) && !e.isShiftPressed()
                && e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            if (web != null && !web.hasFocus()) {
                web.requestFocus();
            }
            armFallbackViaJs();
            /* Never swallow the key: the WebView still gets it, so WhatsApp's
               own Enter handling keeps its chance. The JS send checks for an
               empty composer, so it cannot double send. */
        }
        return super.dispatchKeyEvent(e);
    }

    private String readRaw(int id) {
        try {
            InputStream in = getResources().openRawResource(id);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            in.close();
            return new String(out.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            ((ViewGroup) web.getParent()).removeView(web);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
