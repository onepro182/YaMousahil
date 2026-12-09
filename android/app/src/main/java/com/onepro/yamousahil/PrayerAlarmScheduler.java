package com.onepro.yamousahil;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Programme les alarmes exactes des prieres a partir du planning envoye par la page web
 * (window.AndroidAdhan.sync). Les alarmes sont des PendingIntent de diffusion : elles
 * reveillent l'appareil et affichent la notification meme si l'application est fermee.
 */
public final class PrayerAlarmScheduler {

    static final String PREFS = "ym_native_adhan";
    static final String K_PAYLOAD = "payload";
    static final String K_HASH = "payload_hash";
    static final String K_KEYS = "keys";
    static final String ACTION = "com.onepro.yamousahil.PRAYER_ALARM";
    private static final int MAX_ITEMS = 400;

    private PrayerAlarmScheduler() {
    }

    /** Applique un planning JSON. Renvoie un etat court ("ok:N", "same", "empty", "error"). */
    static synchronized String sync(Context ctx, String payload) {
        try {
            if (payload == null || payload.length() < 2) return "empty";
            String hash = hashOf(payload);
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (hash.equals(sp.getString(K_HASH, ""))) return "same";
            sp.edit().putString(K_PAYLOAD, payload).putString(K_HASH, hash).commit();
            int n = scheduleAll(ctx, payload);
            return "ok:" + n;
        } catch (Throwable t) {
            return "error";
        }
    }

    /** Reprogramme les alarmes depuis le dernier planning enregistre (demarrage, mise a jour). */
    static synchronized String rescheduleFromStore(Context ctx) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String payload = sp.getString(K_PAYLOAD, null);
            if (payload == null || payload.length() < 2) return "none";
            int n = scheduleAll(ctx, payload);
            return "ok:" + n;
        } catch (Throwable t) {
            return "error";
        }
    }

    static synchronized String describe(Context ctx) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String keys = sp.getString(K_KEYS, "");
            int n = 0;
            if (keys.length() > 0) {
                for (String k : keys.split("\n")) {
                    if (k.length() > 0) n++;
                }
            }
            return n + "|" + canScheduleExact(ctx) + "|" + hashOf(sp.getString(K_PAYLOAD, ""));
        } catch (Throwable t) {
            return "0|false|";
        }
    }

    static boolean canScheduleExact(Context ctx) {
        try {
            if (Build.VERSION.SDK_INT < 31) return true;
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            return am != null && am.canScheduleExactAlarms();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Alarme de test declenchee dans quelques secondes (bouton « اختبار إشعار الخلفية »). */
    static synchronized String scheduleTest(Context ctx, double seconds) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return "error";
            long at = System.currentTimeMillis() + (long) (Math.max(3.0, seconds) * 1000.0);
            String key = "test_" + at;
            PendingIntent pi = pendingIntent(ctx, codeFor(key), key, "isha", "العشاء", "adhan");
            fire(am, at, pi);
            try {
                SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                String keys = sp.getString(K_KEYS, "");
                if (keys.indexOf(key) < 0) {
                    keys = keys.length() == 0 ? key : (keys + "\n" + key);
                    sp.edit().putString(K_KEYS, keys).commit();
                }
            } catch (Throwable ignored) {
            }
            return "ok";
        } catch (Throwable t) {
            return "error";
        }
    }

    private static int scheduleAll(Context ctx, String payload) {
        cancelAll(ctx);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return 0;
        JSONArray items;
        try {
            items = new JSONObject(payload).optJSONArray("items");
        } catch (Throwable t) {
            return 0;
        }
        if (items == null) return 0;

        long now = System.currentTimeMillis();
        int count = 0;
        StringBuilder keys = new StringBuilder();
        for (int i = 0; i < items.length() && count < MAX_ITEMS; i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null) continue;
            long at = it.optLong("at", 0L);
            if (at <= now + 5000L) continue;
            String key = it.optString("key", "k" + i);
            String pkey = it.optString("pkey", "");
            String name = it.optString("name", "");
            String type = it.optString("type", "adhan");
            PendingIntent pi = pendingIntent(ctx, codeFor(key), key, pkey, name, type);
            if (fire(am, at, pi)) {
                count++;
                if (keys.length() > 0) keys.append('\n');
                keys.append(key);
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(K_KEYS, keys.toString()).commit();
        return count;
    }

    private static void cancelAll(Context ctx) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String raw = sp.getString(K_KEYS, "");
            if (raw.length() > 0) {
                for (String key : raw.split("\n")) {
                    if (key.length() == 0) continue;
                    PendingIntent pi = pendingIntent(ctx, codeFor(key), key, "", "", "adhan");
                    try {
                        am.cancel(pi);
                    } catch (Throwable ignored) {
                    }
                    try {
                        pi.cancel();
                    } catch (Throwable ignored) {
                    }
                }
            }
            sp.edit().putString(K_KEYS, "").commit();
        } catch (Throwable ignored) {
        }
    }

    private static boolean fire(AlarmManager am, long at, PendingIntent pi) {
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                else am.set(AlarmManager.RTC_WAKEUP, at, pi);
                return true;
            }
            if (Build.VERSION.SDK_INT >= 23) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setExact(AlarmManager.RTC_WAKEUP, at, pi);
            return true;
        } catch (SecurityException se) {
            try {
                am.set(AlarmManager.RTC_WAKEUP, at, pi);
                return true;
            } catch (Throwable t) {
                return false;
            }
        } catch (Throwable t) {
            return false;
        }
    }

    private static PendingIntent pendingIntent(Context ctx, int code, String key, String pkey, String name, String type) {
        Intent i = new Intent(ctx, PrayerAlarmReceiver.class);
        i.setAction(ACTION);
        i.setData(Uri.parse("ym://prayer/" + key));
        i.putExtra("key", key);
        i.putExtra("pkey", pkey);
        i.putExtra("name", name);
        i.putExtra("type", type);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(ctx, code, i, flags);
    }

    private static int codeFor(String key) {
        return Math.abs((key == null ? "" : key).hashCode()) % 1000000;
    }

    private static String hashOf(String s) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] d = md.digest((s == null ? "" : s).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Throwable t) {
            return String.valueOf(s == null ? 0 : s.hashCode());
        }
    }
}
