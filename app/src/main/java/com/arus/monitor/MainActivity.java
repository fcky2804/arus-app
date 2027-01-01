package com.arus.monitor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Locale;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private BatteryManager batteryManager;
    private Handler handler;
    private Runnable uiUpdateRunnable;

    private TextView statusText;
    private TextView batteryPercentText;
    private TextView currentValue;
    private TextView wattValue;
    private TextView voltValue;
    private TextView chargerVoltText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("arus_prefs", MODE_PRIVATE);
        batteryManager = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
        handler = new Handler(Looper.getMainLooper());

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
        subtitle.setPadding(0, 8, 0, 48);
        root.addView(subtitle);

        // Panel Monitoring Real-time
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(36, 36, 36, 36);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.parseColor("#1A1C19"));
        cardBg.setCornerRadius(28f);
        card.setBackground(cardBg);

        // Baris Status + Persen Desimal
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(0, 0, 0, 28);

        statusText = new TextView(this);
        statusText.setText("Memeriksa status...");
        statusText.setTextColor(Color.parseColor("#9DA396"));
        statusText.setTextSize(12);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        statusText.setLayoutParams(statusParams);
        topRow.addView(statusText);

        batteryPercentText = new TextView(this);
        batteryPercentText.setText("--.--%");
        batteryPercentText.setTextColor(Color.parseColor("#D4E1C5"));
        batteryPercentText.setTextSize(14);
        batteryPercentText.setTypeface(null, Typeface.BOLD);
        topRow.addView(batteryPercentText);

        card.addView(topRow);

        // Baris 3 Metrik Utama
        LinearLayout metricsRow = new LinearLayout(this);
        metricsRow.setOrientation(LinearLayout.HORIZONTAL);
        metricsRow.setWeightSum(3f);

        currentValue = addMetricColumn(metricsRow, "ARUS", "mA");
        wattValue = addMetricColumn(metricsRow, "DAYA", "W");
        voltValue = addMetricColumn(metricsRow, "BATERAI", "V");

        card.addView(metricsRow);

        // Baris Tambahan: Charger Voltage (jika didukung kernel)
        chargerVoltText = new TextView(this);
        chargerVoltText.setText("");
        chargerVoltText.setTextColor(Color.parseColor("#8A9183"));
        chargerVoltText.setTextSize(11);
        chargerVoltText.setGravity(Gravity.CENTER);
        chargerVoltText.setPadding(0, 24, 0, 0);
        chargerVoltText.setVisibility(View.GONE);
        card.addView(chargerVoltText);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, 40);
        card.setLayoutParams(cardParams);
        root.addView(card);

        // Switch Utama
        Switch enableSwitch = new Switch(this);
        enableSwitch.setText("Aktifkan Notifikasi Otomatis");
        enableSwitch.setTextColor(Color.parseColor("#E6E8E2"));
        enableSwitch.setTextSize(16);
        enableSwitch.setChecked(prefs.getBoolean("enabled", true));
        enableSwitch.setPadding(0, 16, 0, 24);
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
        calLabel.setPadding(0, 24, 0, 12);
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
                updateLiveMetrics();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        root.addView(calSpinner);

        // Interval Update
        TextView intLabel = new TextView(this);
        intLabel.setText("Interval Pembaruan");
        intLabel.setTextColor(Color.parseColor("#9DA396"));
        intLabel.setTextSize(13);
        intLabel.setPadding(0, 40, 0, 12);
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
        btnParams.setMargins(0, 56, 0, 0);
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
        note.setPadding(0, 48, 0, 0);
        root.addView(note);

        setContentView(root);

        uiUpdateRunnable = new Runnable() {
            @Override
            public void run() {
                updateLiveMetrics();
                int intervalSec = prefs.getInt("interval_sec", 2);
                handler.postDelayed(this, intervalSec * 1000L);
            }
        };

        if (prefs.getBoolean("enabled", true) && isCharging()) {
            startArusService();
        }
    }

    private TextView addMetricColumn(LinearLayout parent, String labelText, String unitText) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        col.setLayoutParams(params);

        TextView label = new TextView(this);
        label.setText(labelText);
        label.setTextColor(Color.parseColor("#8A9183"));
        label.setTextSize(11);
        label.setGravity(Gravity.CENTER);
        col.addView(label);

        TextView value = new TextView(this);
        value.setText("-");
        value.setTextColor(Color.parseColor("#E6E8E2"));
        value.setTextSize(28);
        value.setTypeface(null, Typeface.BOLD);
        value.setGravity(Gravity.CENTER);
        value.setPadding(0, 10, 0, 4);
        col.addView(value);

        TextView unit = new TextView(this);
        unit.setText(unitText);
        unit.setTextColor(Color.parseColor("#D4E1C5"));
        unit.setTextSize(13);
        unit.setGravity(Gravity.CENTER);
        col.addView(unit);

        parent.addView(col);
        return value;
    }

    private void updateLiveMetrics() {
        boolean charging = isCharging();
        if (charging) {
            statusText.setText("●  Sedang Mengisi Daya");
            statusText.setTextColor(Color.parseColor("#A8D08D"));
        } else {
            statusText.setText("○  Tidak Mengisi Daya");
            statusText.setTextColor(Color.parseColor("#9DA396"));
        }

        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = registerReceiver(null, ifilter);

        // Persen Baterai 2 Desimal
        float percent = getDecimalBatteryPercent(batteryStatus);
        batteryPercentText.setText(String.format(Locale.US, "%.2f%%", percent));

        // Arus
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

        // Tegangan Baterai & Daya
        int voltageMv = batteryStatus != null ? batteryStatus.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 4000) : 4000;
        float voltageV = voltageMv / 1000f;
        float watt = (mA / 1000f) * voltageV;

        currentValue.setText(String.format(Locale.US, "%.0f", mA));
        wattValue.setText(String.format(Locale.US, "%.1f", watt));
        voltValue.setText(String.format(Locale.US, "%.2f", voltageV));

        // Coba baca Charger Voltage dari kernel (jika diizinkan non-root)
        Float chgVolt = readChargerVoltage();
        if (chgVolt != null && charging) {
            chargerVoltText.setText(String.format(Locale.US, "Tegangan Charger USB: %.3f V", chgVolt));
            chargerVoltText.setVisibility(View.VISIBLE);
        } else {
            chargerVoltText.setVisibility(View.GONE);
        }
    }

    private float getDecimalBatteryPercent(Intent batteryStatus) {
        long chargeCounter = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        long chargeFull = readSysLong("/sys/class/power_supply/battery/charge_full");
        if (chargeFull <= 0) {
            chargeFull = readSysLong("/sys/class/power_supply/battery/charge_full_design");
        }
        if (chargeCounter > 0 && chargeFull > 0) {
            float pct = (chargeCounter * 100f) / chargeFull;
            if (pct >= 0f && pct <= 100f) {
                return pct;
            }
        }
        if (batteryStatus != null) {
            int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (level >= 0 && scale > 0) {
                return (level * 100f) / scale;
            }
        }
        return 0f;
    }

    private Float readChargerVoltage() {
        String[] paths = {
            "/sys/class/power_supply/usb/voltage_now",
            "/sys/class/power_supply/charger/voltage_now",
            "/sys/class/power_supply/battery/charger_voltage"
        };
        for (String path : paths) {
            long val = readSysLong(path);
            if (val > 0) {
                if (val > 100000) return val / 1000000f; // µV → V
                if (val > 100) return val / 1000f;       // mV → V
                return (float) val;
            }
        }
        return null;
    }

    private long readSysLong(String path) {
        File file = new File(path);
        if (!file.exists() || !file.canRead()) return -1;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line = br.readLine();
            if (line != null) {
                return Long.parseLong(line.trim());
            }
        } catch (Exception ignored) {}
        return -1;
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(uiUpdateRunnable);
        handler.post(uiUpdateRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(uiUpdateRunnable);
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
