package com.arus.monitor;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

public class PowerReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;

        SharedPreferences prefs = context.getSharedPreferences("arus_prefs", Context.MODE_PRIVATE);
        boolean enabled = prefs.getBoolean("enabled", true);

        if (Intent.ACTION_POWER_CONNECTED.equals(intent.getAction()) && enabled) {
            Intent serviceIntent = new Intent(context, ArusService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
        } else if (Intent.ACTION_POWER_DISCONNECTED.equals(intent.getAction())) {
            Intent serviceIntent = new Intent(context, ArusService.class);
            context.stopService(serviceIntent);
        }
    }
}
