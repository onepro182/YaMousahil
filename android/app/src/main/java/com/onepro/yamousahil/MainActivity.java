package com.onepro.yamousahil;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    private static final String HOME_URL = "https://yamousahil.pages.dev/";
    private static final String LOCAL_URL = "file:///android_asset/www/index.html";
    private WebView web;
    private boolean failedOver = false;
    private static final String BACK_JS = "(function(){try{if(document.body.classList.contains('live-fs')){document.body.classList.remove('live-fs');return true;}var home=document.getElementById('home-screen');var scr=document.querySelectorAll('[id$=-screen]');for(var i=0;i<scr.length;i++){var el=scr[i];if(el!==home&&window.getComputedStyle(el).display!=='none'){var b=el.querySelector('.back-btn');if(b){b.click();}else{el.style.display='none';if(home){home.style.display='flex';}}return true;}}}catch(e){}return false;})()";
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private FrameLayout fullscreenContainer;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.setStatusBarColor(Color.rgb(11, 31, 24));
        w.setNavigationBarColor(Color.rgb(11, 31, 24));
        FrameLayout root = new FrameLayout(this);
        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setVisibility(View.GONE);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        root.addView(fullscreenContainer, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        web.setBackgroundColor(Color.rgb(11, 31, 24));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setDatabaseEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        web.getSettings().setGeolocationEnabled(true);
        web.getSettings().setLoadWithOverviewMode(true);
        web.getSettings().setUseWideViewPort(true);
        // Pont natif : la page appelle window.AndroidAdhan pour programmer les alarmes de priere.
        try {
            NotificationHelper.ensureChannels(this);
        } catch (Throwable ignored) {
        }
        try {
            web.addJavascriptInterface(new AdhanBridge(this, web), "AndroidAdhan");
        } catch (Throwable ignored) {
        }
        java.util.ArrayList<String> wanted = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            wanted.add(Manifest.permission.ACCESS_FINE_LOCATION);
            wanted.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            wanted.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!wanted.isEmpty()) {
            try {
                requestPermissions(wanted.toArray(new String[0]), 1);
            } catch (Throwable ignored) {
            }
        }
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin, true, false);
            }
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) { callback.onCustomViewHidden(); return; }
                customView = view;
                customViewCallback = callback;
                fullscreenContainer.addView(view, new FrameLayout.LayoutParams(-1, -1));
                fullscreenContainer.setVisibility(View.VISIBLE);
                web.setVisibility(View.GONE);
                getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
                getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
            @Override
            public void onHideCustomView() {
                if (customView == null) return;
                fullscreenContainer.removeView(customView);
                fullscreenContainer.setVisibility(View.GONE);
                customView = null;
                web.setVisibility(View.VISIBLE);
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
                if (customViewCallback != null) { try { customViewCallback.onCustomViewHidden(); } catch (Exception ignored) {} customViewCallback = null; }
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
                if (request.isForMainFrame() && !failedOver) {
                    failedOver = true;
                    view.loadUrl(LOCAL_URL);
                }
            }
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript("try{window.__APK_BUILD__=" + BuildConfig.VERSION_CODE + ";}catch(e){}", null);
                // Les alarmes peuvent avoir ete perdues (force-stop, redemarrage) : on les rearme.
                try {
                    NotificationHelper.ensureChannels(MainActivity.this);
                    PrayerAlarmScheduler.rescheduleFromStore(MainActivity.this);
                } catch (Throwable ignored) {
                }
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                String s = u.toString();
                if (s.startsWith("https://yamousahil.pages.dev") || s.startsWith("file://") || s.startsWith("https://onepro182.github.io")) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                return true;
            }
        });
        web.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype, long contentLength) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
            }
        });
        web.loadUrl(HOME_URL);
        // Si l'autorisation d'installation a ete accordee mais que le processus a ete tue
        // pendant le passage par les reglages, on reprend le telechargement au demarrage.
        try {
            Updater.resumePending(this);
        } catch (Throwable ignored) {
        }
        checkForUpdate();
    }


    // ===== Memoire de «لاحقًا» : une version ecartee ne revient pas avant 3 jours =====
    private static final String UPD_PREFS = "ym_updates";
    private static final long DISMISS_DELAY_MS = 3L * 24L * 60L * 60L * 1000L;

    private SharedPreferences updPrefs() {
        return getSharedPreferences(UPD_PREFS, MODE_PRIVATE);
    }

    private boolean isDismissed(String version) {
        try {
            if (version == null || version.length() == 0) return false;
            SharedPreferences p = updPrefs();
            String v = p.getString("dismissed_version", "");
            long at = p.getLong("dismissed_at", 0L);
            if (!version.equals(v)) return false;
            return (System.currentTimeMillis() - at) < DISMISS_DELAY_MS;
        } catch (Throwable t) {
            return false;
        }
    }

    private void dismissVersion(String version) {
        try {
            updPrefs().edit()
                    .putString("dismissed_version", version == null ? "" : version)
                    .putLong("dismissed_at", System.currentTimeMillis())
                    .apply();
        } catch (Throwable t) {
        }
    }

    // ===== Native self-update check: fetch version.json from the live site, prompt if newer =====
    private void checkForUpdate() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    java.net.URL url = new java.net.URL(HOME_URL + "version.json?t=" + System.currentTimeMillis());
                    java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setUseCaches(false);
                    conn.setRequestProperty("Cache-Control", "no-cache");
                    java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(conn.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    String json = sb.toString();
                    final String version = pickString(json, "version");
                    final String apkUrl = pickString(json, "apkUrl");
                    final long minBuild = pickLong(json, "apkMinBuild");
                    boolean newer = minBuild > BuildConfig.VERSION_CODE || versionNewer(version, BuildConfig.VERSION_NAME);
                    if (!newer) return;
                    // «لاحقًا» doit tenir : on ne repropose pas la meme version avant DELAY_MS.
                    if (isDismissed(version)) return;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            new android.app.AlertDialog.Builder(MainActivity.this)
                                .setTitle("\u064A\u062A\u0648\u0641\u0631 \u062A\u062D\u062F\u064A\u062B \u062C\u062F\u064A\u062F")
                                .setMessage("\u0627\u0644\u0625\u0635\u062F\u0627\u0631 " + version + " \u0645\u062A\u0627\u062D \u0627\u0644\u0622\u0646")
                                .setPositiveButton("\u2B07 \u0627\u0644\u062A\u062D\u062F\u064A\u062B \u0627\u0644\u0622\u0646", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int which) {
                                        String u = (apkUrl != null && apkUrl.length() > 0) ? apkUrl : HOME_URL;
                                        Updater.start(MainActivity.this, u);
                                    }
                                })
                                .setNegativeButton("\u0644\u0627\u062D\u0642\u064B\u0627", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int which) {
                                        dismissVersion(version);
                                    }
                                })
                                .show();
                        }
                    });
                } catch (Exception ignored) { }
            }
        }).start();
    }

    private static String pickString(String json, String key) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
            return m.find() ? m.group(1) : "";
        } catch (Exception e) { return ""; }
    }

    private static long pickLong(String json, String key) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + key + "\"\\s*:\\s*(\\d+)").matcher(json);
            return m.find() ? Long.parseLong(m.group(1)) : 0;
        } catch (Exception e) { return 0; }
    }

    private static boolean versionNewer(String remote, String local) {
        try {
            String[] r = remote.split("\\."), l = local.split("\\.");
            for (int i = 0; i < Math.max(r.length, l.length); i++) {
                int rv = i < r.length ? Integer.parseInt(r[i].replaceAll("[^0-9]", "")) : 0;
                int lv = i < l.length ? Integer.parseInt(l[i].replaceAll("[^0-9]", "")) : 0;
                if (rv != lv) return rv > lv;
            }
        } catch (Exception ignored) { }
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // si l'utilisateur vient d'accorder "installer des applis inconnues", on reprend le telechargement
        try {
            Updater.onResume(this);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        try {
            NotificationHelper.ensureChannels(this);
            if (web != null) {
                web.evaluateJavascript("try{if(typeof scheduleBackgroundPrayers==='function')scheduleBackgroundPrayers();}catch(e){}", null);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        web.evaluateJavascript(BACK_JS, value -> {
            if ("true".equals(value)) return;
            if (customView != null) {
                if (customViewCallback != null) { try { customViewCallback.onCustomViewHidden(); } catch (Exception ignored) {} }
                fullscreenContainer.removeView(customView);
                fullscreenContainer.setVisibility(View.GONE);
                customView = null;
                customViewCallback = null;
                web.setVisibility(View.VISIBLE);
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
                return;
            }
            if (web.canGoBack()) web.goBack(); else MainActivity.super.onBackPressed();
        });
    }
}
