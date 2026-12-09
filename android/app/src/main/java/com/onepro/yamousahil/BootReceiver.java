package com.onepro.yamousahil;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Reprogramme les alarmes apres un redemarrage du telephone ou une mise a jour de l'app.
 * Sans cela, Android oublie toutes les alarmes programmees.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (context == null || intent == null) return;
            String action = intent.getAction();
            boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action)
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                    || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                    || "com.htc.intent.action.QUICKBOOT_POWERON".equals(action)
                    || "android.intent.action.REBOOT".equals(action);
            if (!boot) return;
            NotificationHelper.ensureChannels(context);
            PrayerAlarmScheduler.rescheduleFromStore(context);
        } catch (Throwable ignored) {
        }
    }
}
