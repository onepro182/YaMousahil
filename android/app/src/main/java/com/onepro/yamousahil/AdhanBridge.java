package com.onepro.yamousahil;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

/**
 * Pont expose a la page web sous le nom window.AndroidAdhan.
 * La page appelle deja : sync(payload), canNotify(), test(secondes), openAppSettings().
 * Toutes les methodes sont defensives et ne jettent jamais.
 */
public class AdhanBridge {

    private final Activity activity;
    private final WebView web;

    public AdhanBridge(Activity activity, WebView web) {
        this.activity = activity;
        this.web = web;
    }

    @JavascriptInterface
    public boolean canNotify() {
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                return activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
            }
            NotificationManager nm = (NotificationManager) activity.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm == null || nm.areNotificationsEnabled();
        } catch (Throwable t) {
            return false;
        }
    }

    @JavascriptInterface
    public boolean requestPermission() {
        try {
            if (canNotify()) return true;
            if (Build.VERSION.SDK_INT < 33) {
                openAppSettings();
                return false;
            }
            activity.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9101);
                    } catch (Throwable ignored) {
                    }
                }
            });
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    @JavascriptInterface
    public String sync(String payload) {
        try {
            return PrayerAlarmScheduler.sync(activity, payload);
        } catch (Throwable t) {
            return "error";
        }
    }

    @JavascriptInterface
    public String test(double seconds) {
        try {
            return PrayerAlarmScheduler.scheduleTest(activity, seconds);
        } catch (Throwable t) {
            return "error";
        }
    }

    @JavascriptInterface
    public boolean exactAlarmsAllowed() {
        return PrayerAlarmScheduler.canScheduleExact(activity);
    }

    @JavascriptInterface
    public String scheduled() {
        return PrayerAlarmScheduler.describe(activity);
    }

    /** Version installee de l'APK (ex. "2.4.1"). */
    @JavascriptInterface
    public String appVersion() {
        try {
            return BuildConfig.VERSION_NAME;
        } catch (Throwable t) {
            return "";
        }
    }

    @JavascriptInterface
    public int appBuild() {
        try {
            return BuildConfig.VERSION_CODE;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Telecharge et installe la mise a jour depuis l'application (aucun telechargement manuel). */
    @JavascriptInterface
    public void startUpdate(final String url) {
        try {
            activity.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Updater.start(activity, url);
                }
            });
        } catch (Throwable t) {
        }
    }

    /** Ouvre un lien dans le navigateur du telephone (telechargement de l'APK, liens externes). */
    @JavascriptInterface
    public boolean openUrl(String url) {
        try {
            if (url == null) return false;
            String u = url.trim();
            if (!u.startsWith("https://") && !u.startsWith("http://")) return false;
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @JavascriptInterface
    public void openExactAlarmSettings() {
        try {
            if (Build.VERSION.SDK_INT < 31) return;
            Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
            i.setData(Uri.parse("package:" + activity.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    @JavascriptInterface
    public void openAppSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + activity.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(i);
        } catch (Throwable ignored) {
        }
    }
}
