package com.arus.monitor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.Locale;

public class ArusService extends Service {
    private static final String CHANNEL_ID = "arus_channel";
    private static final int NOTIF_ID = 101;

    private Handler handler;
    private Runnable updateRunnable;
    private BatteryManager batteryManager;
    private NotificationManager notificationManager;
    private SharedPreferences prefs;

    @Override
    public void onCreate() {
        super.onCreate();
        batteryManager = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
        notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        prefs = getSharedPreferences("arus_prefs", MODE_PRIVATE);
        createNotificationChannel();

        handler = new Handler(Looper.getMainLooper());
        updateRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isCharging()) {
                    stopSelf();
                    return;
                }
                String text = readCurrentAndWatt();
                notificationManager.notify(NOTIF_ID, buildNotification(text));

                int intervalSec = prefs.getInt("interval_sec", 2);
                handler.postDelayed(this, intervalSec * 1000L);
            }
        };
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIF_ID, buildNotification(readCurrentAndWatt()));
        handler.removeCallbacks(updateRunnable);
        handler.post(updateRunnable);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (handler != null) {
            handler.removeCallbacks(updateRunnable);
        }
        if (notificationManager != null) {
            notificationManager.cancel(NOTIF_ID);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private boolean isCharging() {
        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = registerReceiver(null, ifilter);
        if (batteryStatus == null) return false;
        int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
               status == BatteryManager.BATTERY_STATUS_FULL;
    }

    private String readCurrentAndWatt() {
        int rawCurrent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        float mA = Math.abs(rawCurrent);

        String calMode = prefs.getString("calibration", "auto");
        switch (calMode) {
            case "div1000":
                mA = mA / 1000f;
                break;
            case "mul2":
                mA = mA * 2f;
                break;
            case "raw":
                break;
            case "auto":
            default:
                if (mA > 15000f) {
                    mA = mA / 1000f;
                }
                break;
        }

        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = registerReceiver(null, ifilter);
        int voltageMv = batteryStatus != null ? batteryStatus.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 4000) : 4000;
        float voltageV = voltageMv / 1000f;
        float watt = (mA / 1000f) * voltageV;

        return String.format(Locale.US, "%.0f mA  •  %.1f W", mA, watt);
    }

    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }

        return builder
                .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentTitle(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(pendingIntent)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Arus Pengisian",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Menampilkan arus (mA) dan daya (W) saat mengisi daya");
            channel.setShowBadge(false);
            notificationManager.createNotificationChannel(channel);
        }
    }
}
