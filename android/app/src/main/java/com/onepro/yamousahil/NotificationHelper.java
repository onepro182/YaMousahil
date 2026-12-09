package com.onepro.yamousahil;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;

/**
 * Canaux de notification et affichage des alertes de priere.
 * Tout est defensif : aucune exception ne doit remonter (l'app doit rester stable).
 */
public final class NotificationHelper {

    public static final String CHANNEL_ADHAN = "ym_adhan_v1";
    public static final String CHANNEL_REMINDER = "ym_reminder_v1";

    private NotificationHelper() {
    }

    /** Cree les canaux si besoin. A appeler au demarrage et avant toute notification. */
    public static void ensureChannels(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            NotificationChannel adhan = new NotificationChannel(CHANNEL_ADHAN, "الأذان", NotificationManager.IMPORTANCE_HIGH);
            adhan.setDescription("أذان كل صلاة في وقتها — يعمل حتى لو كان التطبيق مغلقا");
            adhan.enableVibration(true);
            adhan.setVibrationPattern(new long[]{0, 500, 250, 500});
            adhan.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            adhan.setShowBadge(true);
            Uri sound = rawSound(ctx);
            if (sound != null) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .build();
                adhan.setSound(sound, attrs);
            }
            nm.createNotificationChannel(adhan);

            NotificationChannel reminder = new NotificationChannel(CHANNEL_REMINDER, "تذكير قبل الصلاة", NotificationManager.IMPORTANCE_DEFAULT);
            reminder.setDescription("تنبيه قبل موعد الصلاة بدقائق");
            reminder.enableVibration(true);
            reminder.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(reminder);
        } catch (Throwable ignored) {
        }
    }

    /** Affiche l'alerte d'une priere. type = "adhan" ou "reminder". */
    public static void show(Context ctx, String pkey, String name, String type) {
        try {
            ensureChannels(ctx);
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            boolean isAdhan = !"reminder".equals(type);
            String pname = (name == null) ? "" : name.trim();
            String title = isAdhan ? ("حان الآن موعد صلاة " + pname) : ("اقترب موعد صلاة " + pname);
            String text = isAdhan ? "حيّ على الصلاة — يا مسهّل" : "استعد للصلاة — يا مسهّل";

            Intent open = new Intent(ctx, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            open.putExtra("ym_route", "prayers");

            int code = Math.abs(((pkey == null ? "" : pkey) + "|" + type).hashCode()) % 100000;
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(ctx, code, open, flags);

            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                b = new Notification.Builder(ctx, isAdhan ? CHANNEL_ADHAN : CHANNEL_REMINDER);
            } else {
                b = new Notification.Builder(ctx);
                if (isAdhan) {
                    Uri sound = rawSound(ctx);
                    if (sound != null) b.setSound(sound);
                }
                b.setPriority(isAdhan ? Notification.PRIORITY_HIGH : Notification.PRIORITY_DEFAULT);
                b.setDefaults(Notification.DEFAULT_VIBRATE);
            }
            b.setSmallIcon(smallIcon(ctx))
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .setShowWhen(true)
                    .setWhen(System.currentTimeMillis())
                    .setCategory(isAdhan ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                    .setVisibility(Notification.VISIBILITY_PUBLIC);

            nm.notify(isAdhan ? 20000 + code : 30000 + code, b.build());
        } catch (Throwable ignored) {
        }
    }

    /** Son d'adhan emballe dans l'APK (res/raw/adhan.mp3) ; null si absent. */
    private static Uri rawSound(Context ctx) {
        try {
            int id = ctx.getResources().getIdentifier("adhan", "raw", ctx.getPackageName());
            if (id == 0) return null;
            return Uri.parse("android.resource://" + ctx.getPackageName() + "/" + id);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int smallIcon(Context ctx) {
        try {
            int id = ctx.getResources().getIdentifier("ic_stat_adhan", "drawable", ctx.getPackageName());
            if (id != 0) {
                Drawable d = ctx.getResources().getDrawable(id);
                if (d != null) return id;
            }
        } catch (Throwable ignored) {
        }
        try {
            int id = ctx.getResources().getIdentifier("icon", "drawable", ctx.getPackageName());
            if (id != 0) return id;
        } catch (Throwable ignored) {
        }
        return android.R.drawable.ic_lock_idle_alarm;
    }
}
