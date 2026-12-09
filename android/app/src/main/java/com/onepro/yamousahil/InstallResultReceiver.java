package com.onepro.yamousahil;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

/**
 * Reçoit le resultat de la session d'installation (PackageInstaller).
 * C'est ici qu'on voit enfin ce que le systeme repond : succes, echec, ou
 * « confirmation demandee » (auquel cas on ouvre l'ecran d'installation).
 */
public class InstallResultReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, Integer.MIN_VALUE);
        String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        try {
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                // Le systeme demande la confirmation de l'utilisateur : on ouvre son ecran.
                Intent confirm = null;
                if (Build.VERSION.SDK_INT >= 33) {
                    confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
                } else {
                    Object o = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                    if (o instanceof Intent) confirm = (Intent) o;
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(confirm);
                    return;
                }
                toast(ctx, "لم يفتح مثبّت أندرويد. جرّب «تحميل عبر المتصفح».");
                return;
            }
            if (status == PackageInstaller.STATUS_SUCCESS) {
                toast(ctx, "تم تنصيب التحديث.");
                return;
            }
            String reason = (msg == null || msg.trim().isEmpty()) ? ("رمز " + status) : msg;
            toast(ctx, "تعذّر التنصيب: " + reason);
            notifyFailure(ctx, reason);
        } catch (Throwable t) {
            toast(ctx, "تعذّر إكمال التنصيب: " + t.getClass().getSimpleName());
        }
    }

    private void toast(Context ctx, String text) {
        try { Toast.makeText(ctx, text, Toast.LENGTH_LONG).show(); } catch (Throwable ignored) { }
    }

    private void notifyFailure(Context ctx, String reason) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            Intent open = new Intent(ctx, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = (Build.VERSION.SDK_INT >= 26)
                    ? new Notification.Builder(ctx, NotificationHelper.CHANNEL_REMINDER)
                    : new Notification.Builder(ctx);
            b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("تعذّر تنصيب تحديث يا مسهّل")
                    .setContentText(reason)
                    .setStyle(new Notification.BigTextStyle().bigText(reason))
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            nm.notify(4242, b.build());
        } catch (Throwable ignored) { }
    }
}
