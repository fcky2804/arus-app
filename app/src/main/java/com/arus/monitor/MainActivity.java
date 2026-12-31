package com.arus.monitor;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

public class MainActivity extends Activity {
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("arus_prefs", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#111211"));
        root.setPadding(64, 96, 64, 64);

        TextView title = new TextView(this);
        title.setText("Arus");
        title.setTextColor(Color.parseColor("#E6E8E2"));
        title.setTextSize(32);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Pemantau arus & daya otomatis saat di-cas");
        subtitle.setTextColor(Color.parseColor("#9DA396"));
        subtitle.setTextSize(14);
        subtitle.setPadding(0, 8, 0, 64);
        root.addView(subtitle);

        // Switch Utama
        Switch enableSwitch = new Switch(this);
        enableSwitch.setText("Aktifkan Notifikasi Otomatis");
        enableSwitch.setTextColor(Color.parseColor("#E6E8E2"));
        enableSwitch.setTextSize(16);
        enableSwitch.setChecked(prefs.getBoolean("enabled", true));
        enableSwitch.setPadding(0, 32, 0, 32);
        enableSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("enabled", isChecked).apply();
            if (!isChecked) {
                stopService(new Intent(this, ArusService.class));
            } else if (isCharging()) {
                startArusService();
            }
        });
        root.addView(enableSwitch);

        // Kalibrasi Arus
        TextView calLabel = new TextView(this);
        calLabel.setText("Kalibrasi Sensor Arus");
        calLabel.setTextColor(Color.parseColor("#9DA396"));
        calLabel.setTextSize(13);
        calLabel.setPadding(0, 40, 0, 12);
        root.addView(calLabel);

        Spinner calSpinner = new Spinner(this);
        String[] calLabels = {"Otomatis (Disarankan)", "Bagi 1000 (µA → mA)", "Kali 2 (Dual-cell)", "Nilai Mentah"};
        String[] calValues = {"auto", "div1000", "mul2", "raw"};
        ArrayAdapter<String> calAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, calLabels);
        calSpinner.setAdapter(calAdapter);
        calSpinner.setBackgroundColor(Color.parseColor("#1D1F1C"));
        String currentCal = prefs.getString("calibration", "auto");
        for (int i = 0; i < calValues.length; i++) {
            if (calValues[i].equals(currentCal)) calSpinner.setSelection(i);
        }
        calSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                prefs.edit().putString("calibration", calValues[pos]).apply();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        root.addView(calSpinner);

        // Interval Update
        TextView intLabel = new TextView(this);
        intLabel.setText("Interval Pembaruan");
        intLabel.setTextColor(Color.parseColor("#9DA396"));
        intLabel.setTextSize(13);
        intLabel.setPadding(0, 48, 0, 12);
        root.addView(intLabel);

        Spinner intSpinner = new Spinner(this);
        String[] intLabels = {"2 detik", "5 detik", "10 detik"};
        int[] intValues = {2, 5, 10};
        ArrayAdapter<String> intAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, intLabels);
        intSpinner.setAdapter(intAdapter);
        intSpinner.setBackgroundColor(Color.parseColor("#1D1F1C"));
        int currentInt = prefs.getInt("interval_sec", 2);
        for (int i = 0; i < intValues.length; i++) {
            if (intValues[i] == currentInt) intSpinner.setSelection(i);
        }
        intSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                prefs.edit().putInt("interval_sec", intValues[pos]).apply();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        root.addView(intSpinner);

        // Tombol Optimasi Baterai
        Button batteryBtn = new Button(this);
        batteryBtn.setText("Izinkan Jalan di Latar Belakang");
        batteryBtn.setAllCaps(false);
        batteryBtn.setBackgroundColor(Color.parseColor("#2E3828"));
        batteryBtn.setTextColor(Color.parseColor("#D4E1C5"));
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnParams.setMargins(0, 64, 0, 0);
        batteryBtn.setLayoutParams(btnParams);
        batteryBtn.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });
        root.addView(batteryBtn);

        TextView note = new TextView(this);
        note.setText("Notifikasi hanya muncul saat charger dicolok dan otomatis hilang begitu dicabut.");
        note.setTextColor(Color.parseColor("#6E7468"));
        note.setTextSize(12);
        note.setGravity(Gravity.CENTER);
        note.setPadding(0, 64, 0, 0);
        root.addView(note);

        setContentView(root);

        if (prefs.getBoolean("enabled", true) && isCharging()) {
            startArusService();
        }
    }

    private boolean isCharging() {
        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = registerReceiver(null, ifilter);
        if (batteryStatus == null) return false;
        int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
               status == BatteryManager.BATTERY_STATUS_FULL;
    }

    private void startArusService() {
        Intent serviceIntent = new Intent(this, ArusService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
    }
}
