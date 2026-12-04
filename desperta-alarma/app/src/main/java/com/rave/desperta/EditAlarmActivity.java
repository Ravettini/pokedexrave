package com.rave.desperta;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

public class EditAlarmActivity extends Activity {
    private Alarm alarm;
    private boolean isNew;
    private TimePicker picker;
    private EditText label;
    private RadioGroup challenge, difficulty, count;
    private final TextView[] dayViews = new TextView[7];
    private TextView daysHint;

    private static final int[] CHALLENGE_IDS = {R.id.chMath, R.id.chOrder, R.id.chMemory, R.id.chRandom};
    private static final int[] DIFF_IDS = {R.id.dEasy, R.id.dMed, R.id.dHard};
    private static final int[] COUNT_IDS = {R.id.c1, R.id.c2, R.id.c3, R.id.c4, R.id.c5};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);

        int id = getIntent().getIntExtra("id", 0);
        alarm = id != 0 ? AlarmStore.get(this, id) : null;
        isNew = alarm == null;
        if (isNew) alarm = new Alarm();

        ((TextView) findViewById(R.id.header)).setText(isNew ? "Nueva alarma" : "Editar alarma");
        picker = findViewById(R.id.picker);
        picker.setIs24HourView(DateFormat.is24HourFormat(this));
        picker.setHour(alarm.hour);
        picker.setMinute(alarm.minute);

        label = findViewById(R.id.label);
        label.setText(alarm.label);

        daysHint = findViewById(R.id.daysHint);
        buildDays();

        challenge = findViewById(R.id.challenge);
        difficulty = findViewById(R.id.difficulty);
        count = findViewById(R.id.count);
        challenge.check(CHALLENGE_IDS[clamp(alarm.challenge, 0, 3)]);
        difficulty.check(DIFF_IDS[clamp(alarm.difficulty, 0, 2)]);
        count.check(COUNT_IDS[clamp(alarm.count, 1, 5) - 1]);

        findViewById(R.id.save).setOnClickListener(v -> save());
        findViewById(R.id.test).setOnClickListener(v -> {
            readForm();
            AlarmService.startTest(this, alarm);
        });
        TextView delete = findViewById(R.id.delete);
        if (isNew) {
            delete.setVisibility(android.view.View.GONE);
        } else {
            delete.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("¿Eliminar esta alarma?")
                    .setPositiveButton("Eliminar", (d, w) -> {
                        AlarmScheduler.cancel(this, alarm.id);
                        AlarmStore.delete(this, alarm.id);
                        finish();
                    })
                    .setNegativeButton("Cancelar", null)
                    .show());
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void buildDays() {
        LinearLayout row = findViewById(R.id.days);
        for (int i = 0; i < 7; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(Alarm.DAY_LETTER[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(17);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setOnClickListener(v -> {
                alarm.days ^= (1 << idx);
                styleDays();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            row.addView(t, lp);
            dayViews[i] = t;
        }
        styleDays();
    }

    private void styleDays() {
        for (int i = 0; i < 7; i++) {
            boolean on = alarm.hasDay(i);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(on ? getColor(R.color.accent) : getColor(R.color.key));
            dayViews[i].setBackground(g);
            dayViews[i].setTextColor(on ? 0xFF1A1200 : getColor(R.color.text_dim));
        }
        daysHint.setText(alarm.days == 0
                ? "Sin días marcados: suena una sola vez"
                : "Se repite: " + alarm.daysText());
    }

    private static int indexOf(int[] ids, int id, int def) {
        for (int i = 0; i < ids.length; i++) if (ids[i] == id) return i;
        return def;
    }

    private void readForm() {
        alarm.hour = picker.getHour();
        alarm.minute = picker.getMinute();
        alarm.label = label.getText().toString().trim();
        alarm.challenge = indexOf(CHALLENGE_IDS, challenge.getCheckedRadioButtonId(), Alarm.CH_MATH);
        alarm.difficulty = indexOf(DIFF_IDS, difficulty.getCheckedRadioButtonId(), 1);
        alarm.count = indexOf(COUNT_IDS, count.getCheckedRadioButtonId(), 1) + 1;
    }

    private void save() {
        readForm();
        alarm.enabled = true;
        AlarmStore.put(this, alarm);
        AlarmScheduler.schedule(this, alarm);
        long in = alarm.nextTrigger(System.currentTimeMillis()) - System.currentTimeMillis();
        Toast.makeText(this, "⏰ La alarma va a sonar " + Alarm.inText(in), Toast.LENGTH_LONG).show();
        finish();
    }
}
