package com.rave.desperta;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_RINGTONE = 10;
    private static final int REQ_NOTIF = 11;

    private final List<Alarm> alarms = new ArrayList<>();
    private Adapter adapter;
    private TextView next, empty;
    private ListView list;
    private LinearLayout warnings;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        next = findViewById(R.id.next);
        empty = findViewById(R.id.empty);
        list = findViewById(R.id.list);
        warnings = findViewById(R.id.warnings);
        adapter = new Adapter();
        list.setAdapter(adapter);

        findViewById(R.id.add).setOnClickListener(v ->
                startActivity(new Intent(this, EditAlarmActivity.class)));
        findViewById(R.id.sound).setOnClickListener(v -> pickRingtone());

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
        AlarmScheduler.rescheduleAll(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Si quedó una alarma sonando, volvemos al desafío.
        if (AlarmService.isRinging(this)) {
            startActivity(AlarmService.ringIntent(this));
        }
        refresh();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateNext();
            handler.postDelayed(this, 30_000);
        }
    };

    private void refresh() {
        alarms.clear();
        alarms.addAll(AlarmStore.all(this));
        adapter.notifyDataSetChanged();
        boolean none = alarms.isEmpty();
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        list.setVisibility(none ? View.GONE : View.VISIBLE);
        updateNext();
        updateSoundButton();
        buildWarnings();
    }

    private void updateNext() {
        Alarm a = AlarmScheduler.nextAlarm(this);
        if (a == null) {
            next.setText("Sin alarmas activas");
        } else {
            long t = a.nextTrigger(System.currentTimeMillis());
            next.setText("Próxima alarma " + Alarm.inText(t - System.currentTimeMillis())
                    + " (" + a.timeText() + ")");
        }
    }

    // ------------------------------------------------------------ permisos

    private void buildWarnings() {
        warnings.removeAllViews();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            addWarning("🔔 Permitir notificaciones (necesario para que la alarma aparezca)", () -> {
                if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
                } else {
                    openAppSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                }
            });
        }
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = getSystemService(AlarmManager.class);
            if (!am.canScheduleExactAlarms()) {
                addWarning("⏰ Permitir alarmas exactas", () ->
                        startSafe(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + getPackageName()))));
            }
        }
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (!nm.canUseFullScreenIntent()) {
                addWarning("📱 Permitir pantalla completa (para que el desafío aparezca con el celu bloqueado)", () ->
                        startSafe(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:" + getPackageName()))));
            }
        }
        if (!Settings.canDrawOverlays(this)) {
            addWarning("🪟 Permitir \"mostrar sobre otras apps\" (recomendado: abre el desafío solo y no te deja escapar)", () ->
                    startSafe(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName()))));
        }
        PowerManager pm = getSystemService(PowerManager.class);
        if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
            addWarning("🔋 Quitar optimización de batería (recomendado para que nunca falle)", () ->
                    startSafe(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName()))));
        }
    }

    private void addWarning(String text, Runnable action) {
        TextView tv = new TextView(this);
        tv.setText(text + "  ›");
        tv.setTextColor(getColor(R.color.text));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setBackground(getDrawable(R.drawable.warn_bg));
        int p = dp(12);
        tv.setPadding(p, p, p, p);
        tv.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        warnings.addView(tv, lp);
    }

    private void openAppSettings(String action) {
        Intent i = new Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        if (!startSafe(i)) {
            startSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private boolean startSafe(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
            }
            return false;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        buildWarnings();
    }

    // -------------------------------------------------------------- sonido

    private void pickRingtone() {
        Intent i = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Sonido de la alarma");
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        String cur = AlarmStore.ringtone(this);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                cur != null ? Uri.parse(cur) : Settings.System.DEFAULT_ALARM_ALERT_URI);
        try {
            startActivityForResult(i, REQ_RINGTONE);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo abrir el selector de sonidos", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_RINGTONE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            AlarmStore.setRingtone(this, uri == null ? null : uri.toString());
            updateSoundButton();
        }
    }

    private void updateSoundButton() {
        TextView b = findViewById(R.id.sound);
        String name = "Predeterminado";
        String cur = AlarmStore.ringtone(this);
        if (cur != null) {
            try {
                Ringtone r = RingtoneManager.getRingtone(this, Uri.parse(cur));
                if (r != null) name = r.getTitle(this);
            } catch (Exception ignored) {
            }
        }
        b.setText("🔔 " + name);
    }

    // --------------------------------------------------------------- lista

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return alarms.size();
        }

        @Override
        public Object getItem(int position) {
            return alarms.get(position);
        }

        @Override
        public long getItemId(int position) {
            return alarms.get(position).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView != null ? convertView
                    : LayoutInflater.from(MainActivity.this).inflate(R.layout.item_alarm, parent, false);
            Alarm a = alarms.get(position);
            TextView time = v.findViewById(R.id.time);
            TextView days = v.findViewById(R.id.days);
            TextView info = v.findViewById(R.id.info);
            Switch toggle = v.findViewById(R.id.toggle);

            time.setText(a.timeText());
            String d = a.daysText();
            if (a.label != null && !a.label.isEmpty()) d = a.label + " · " + d;
            days.setText(d);
            info.setText(a.summary());
            float alpha = a.enabled ? 1f : 0.45f;
            time.setAlpha(alpha);
            days.setAlpha(alpha);
            info.setAlpha(alpha);

            toggle.setOnCheckedChangeListener(null);
            toggle.setChecked(a.enabled);
            toggle.setOnCheckedChangeListener((btn, checked) -> {
                a.enabled = checked;
                AlarmStore.put(MainActivity.this, a);
                AlarmScheduler.schedule(MainActivity.this, a);
                if (checked) {
                    Toast.makeText(MainActivity.this, "Suena "
                            + Alarm.inText(a.nextTrigger(System.currentTimeMillis()) - System.currentTimeMillis()),
                            Toast.LENGTH_SHORT).show();
                }
                refresh();
            });

            View row = v.findViewById(R.id.row);
            row.setOnClickListener(x -> startActivity(new Intent(MainActivity.this, EditAlarmActivity.class)
                    .putExtra("id", a.id)));
            row.setOnLongClickListener(x -> {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("¿Eliminar la alarma de las " + a.timeText() + "?")
                        .setPositiveButton("Eliminar", (dlg, w) -> {
                            AlarmScheduler.cancel(MainActivity.this, a.id);
                            AlarmStore.delete(MainActivity.this, a.id);
                            refresh();
                        })
                        .setNegativeButton("Cancelar", null)
                        .show();
                return true;
            });
            return v;
        }
    }
}
