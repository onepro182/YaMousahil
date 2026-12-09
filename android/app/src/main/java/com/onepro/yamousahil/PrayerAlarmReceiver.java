package com.onepro.yamousahil;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Recoit l'alarme exacte d'une priere et affiche la notification (app fermee comprise). */
public class PrayerAlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            if (context == null || intent == null) return;
            String name = intent.getStringExtra("name");
            String type = intent.getStringExtra("type");
            String pkey = intent.getStringExtra("pkey");
            NotificationHelper.show(context, pkey, name, type);
        } catch (Throwable ignored) {
        }
    }
}
