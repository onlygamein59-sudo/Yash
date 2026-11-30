package com.works7.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.RenderProcessGoneDetail;
import android.widget.Toast;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

public class MainActivity extends Activity {
    private static final int REQ_FILE = 7;
    private WebView web;
    private ValueCallback<Uri[]> chooser;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // keep the screen on so long video renders are not interrupted
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        // Android 6 to 9 need the storage permission to save into Movies / Pictures / Download.
        // Android 5 grants it at install, Android 10+ does not need it.
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 8);
        }

        web = new WebView(this);
        web.setBackgroundColor(0xFF0F1014);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowContentAccess(true);
        s.setSupportZoom(false);
        s.setAllowFileAccess(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        // Serves works7.html from the app itself: fully offline, secure https origin
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }

            // the WebView graphics process can be killed on low-memory phones: recover instead of crashing the app
            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                try { ViewGroup p = (ViewGroup) v.getParent(); if (p != null) p.removeView(v); v.destroy(); } catch (Throwable ignored) {}
                web = null;
                runOnUiThread(new Runnable() { @Override public void run() {
                    Toast.makeText(MainActivity.this, "Ran out of memory - restarting (your project was auto-saved)", Toast.LENGTH_LONG).show();
                    recreate();
                } });
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = cb;
                try {
                    startActivityForResult(p.createIntent(), REQ_FILE);
                } catch (Exception e) {
                    chooser = null;
                    return false;
                }
                return true;
            }
        });

        web.addJavascriptInterface(new W7Native(this), "W7Native");
        web.loadUrl("https://appassets.androidplatform.net/assets/works7.html");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_FILE) {
            if (chooser != null) {
                chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
                chooser = null;
            }
            return;
        }
        super.onActivityResult(req, res, data);
    }

    private long lastBack = 0;

    /** Back: first lets the app close sheets / go Home, then needs two presses to exit */
    @Override
    public void onBackPressed() {
        if (web == null) { finish(); return; }
        web.evaluateJavascript("(function(){try{return window.w7back?String(window.w7back()):'false'}catch(e){return 'false'}})()",
                new android.webkit.ValueCallback<String>() {
                    @Override public void onReceiveValue(String v) {
                        if (v != null && v.contains("true")) return;
                        long now = SystemClock.elapsedRealtime();
                        if (now - lastBack < 2000) { finish(); return; }
                        lastBack = now;
                        Toast.makeText(MainActivity.this, "Press back again to exit", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    @Override protected void onPause() {
        super.onPause();
        if (web != null) { web.evaluateJavascript("window.w7flush&&w7flush()", null); web.onPause(); }
    }
    @Override protected void onResume() { super.onResume(); if (web != null) web.onResume(); }

    /** phone is low on memory: let the app drop caches / lower particle quality */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= 10 && web != null) web.evaluateJavascript("window.w7lowMem&&w7lowMem(" + level + ")", null);
    }

    @Override
    protected void onDestroy() {
        if (web != null) { web.destroy(); }
        super.onDestroy();
    }
}
