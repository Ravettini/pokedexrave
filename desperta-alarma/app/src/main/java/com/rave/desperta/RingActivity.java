package com.rave.desperta;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.TranslateAnimation;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Random;

/**
 * Pantalla que aparece cuando suena la alarma. Solo se apaga resolviendo los desafíos.
 * Botón atrás y botones de volumen bloqueados.
 */
public class RingActivity extends Activity {

    private final Random rnd = new Random();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Handler puzzleHandler = new Handler(Looper.getMainLooper());

    private TextView clock, progress, feedback;
    private FrameLayout area;

    private int challengeType, difficulty, total, done = 0;
    private boolean solved = false;
    private boolean transitioning = false;

    private int cAccent, cKey, cText, cDim, cOk, cBad;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        showOverLockScreen();
        setContentView(R.layout.activity_ring);

        cAccent = getColor(R.color.accent);
        cKey = getColor(R.color.key);
        cText = getColor(R.color.text);
        cDim = getColor(R.color.text_dim);
        cOk = getColor(R.color.ok);
        cBad = getColor(R.color.bad);

        clock = findViewById(R.id.clock);
        progress = findViewById(R.id.progress);
        feedback = findViewById(R.id.feedback);
        area = findViewById(R.id.area);

        if (!AlarmService.isRinging(this)) {
            finish();
            return;
        }

        int[] cfg = AlarmService.ringingConfig(this);
        challengeType = cfg[0];
        difficulty = cfg[1];
        total = Math.max(1, cfg[2]);
        String label = AlarmService.ringingLabel(this);
        TextView labelView = findViewById(R.id.label);
        labelView.setText(label == null || label.isEmpty() ? "⏰ ¡Arriba!" : "⏰ " + label);

        if (Build.VERSION.SDK_INT >= 33) {
            // Bloquea el gesto/botón atrás.
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, () -> nag());
        }

        uiHandler.post(clockTick);
        nextChallenge();
    }

    @SuppressWarnings("deprecation")
    private void showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            boolean is24 = DateFormat.is24HourFormat(RingActivity.this);
            clock.setText(DateFormat.format(is24 ? "HH:mm" : "h:mm", new Date()));
            uiHandler.postDelayed(this, 1000);
        }
    };

    // ------------------------------------------------------------------ flujo

    private void nextChallenge() {
        transitioning = false;
        puzzleHandler.removeCallbacksAndMessages(null);
        area.removeAllViews();
        progress.setText("Desafío " + (done + 1) + " de " + total);
        int t = challengeType == Alarm.CH_RANDOM ? rnd.nextInt(3) : challengeType;
        switch (t) {
            case Alarm.CH_ORDER: showOrder(); break;
            case Alarm.CH_MEMORY: showMemory(); break;
            default: showMath(); break;
        }
    }

    private void challengeDone() {
        if (transitioning || solved) return;
        transitioning = true;
        done++;
        if (done >= total) {
            solved = true;
            puzzleHandler.removeCallbacksAndMessages(null);
            AlarmService.stop(this);
            area.removeAllViews();
            progress.setText("");
            TextView ok = new TextView(this);
            ok.setText("☀️\n¡Buen día!\nAlarma apagada");
            ok.setTextSize(34);
            ok.setTextColor(cOk);
            ok.setGravity(Gravity.CENTER);
            ok.setTypeface(Typeface.DEFAULT_BOLD);
            area.addView(ok, new FrameLayout.LayoutParams(-1, -1));
            feedback.setText("");
            uiHandler.postDelayed(this::finishAndRemoveTask, 1600);
        } else {
            setFeedback("✓ ¡Bien! Va el siguiente…", cOk);
            puzzleHandler.postDelayed(this::nextChallenge, 700);
        }
    }

    private void setFeedback(String s, int color) {
        feedback.setText(s);
        feedback.setTextColor(color);
    }

    private void shake(View v) {
        TranslateAnimation a = new TranslateAnimation(-18, 18, 0, 0);
        a.setDuration(60);
        a.setRepeatCount(5);
        a.setRepeatMode(TranslateAnimation.REVERSE);
        v.startAnimation(a);
    }

    private void nag() {
        setFeedback("No hay escapatoria 😈 Resolvé el desafío", cAccent);
    }

    // ------------------------------------------------------------ helpers UI

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private Button keyButton(String text, float sizeSp) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(sizeSp);
        b.setTextColor(cText);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(getDrawable(R.drawable.key_bg));
        b.setStateListAnimator(null);
        b.setPadding(0, 0, 0, 0);
        return b;
    }

    private LinearLayout.LayoutParams weighted(int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
        lp.setMargins(margin, margin, margin, margin);
        return lp;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    private GradientDrawable tile(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(16));
        return g;
    }

    // ------------------------------------------------------------ matemática

    private static class Problem {
        String text;
        int answer;
    }

    private int r(int lo, int hi) {
        return lo + rnd.nextInt(hi - lo + 1);
    }

    private Problem makeProblem() {
        Problem p = new Problem();
        if (difficulty == 0) {
            if (rnd.nextBoolean()) {
                int a = r(8, 49), b = r(6, 39);
                p.text = a + " + " + b;
                p.answer = a + b;
            } else {
                int a = r(20, 60), b = r(5, a - 5);
                p.text = a + " − " + b;
                p.answer = a - b;
            }
        } else if (difficulty == 1) {
            int a = r(3, 12), b = r(4, 12);
            if (rnd.nextBoolean()) {
                int c = r(5, 60);
                p.text = a + " × " + b + " + " + c;
                p.answer = a * b + c;
            } else {
                int c = r(1, Math.max(1, a * b - 1));
                p.text = a + " × " + b + " − " + c;
                p.answer = a * b - c;
            }
        } else {
            switch (rnd.nextInt(3)) {
                case 0: {
                    int a = r(6, 15), b = r(6, 15), c = r(3, 12), d = r(3, 12);
                    p.text = a + " × " + b + " + " + c + " × " + d;
                    p.answer = a * b + c * d;
                    break;
                }
                case 1: {
                    int a = r(13, 49), b = r(3, 9);
                    int d = r(10, Math.max(11, a * b - 1));
                    p.text = a + " × " + b + " − " + d;
                    p.answer = a * b - d;
                    break;
                }
                default: {
                    int b = r(3, 9), q = r(12, 40), c = r(10, 99);
                    p.text = (b * q) + " ÷ " + b + " + " + c;
                    p.answer = q + c;
                    break;
                }
            }
        }
        return p;
    }

    private void showMath() {
        final Problem[] current = {makeProblem()};
        final StringBuilder input = new StringBuilder();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        TextView q = new TextView(this);
        q.setText(current[0].text + " = ?");
        q.setTextSize(36);
        q.setTextColor(cText);
        q.setTypeface(Typeface.DEFAULT_BOLD);
        q.setGravity(Gravity.CENTER);
        root.addView(q, new LinearLayout.LayoutParams(-1, -2));

        TextView display = new TextView(this);
        display.setTextSize(40);
        display.setTextColor(cAccent);
        display.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        display.setGravity(Gravity.CENTER);
        display.setBackground(getDrawable(R.drawable.display_bg));
        display.setText(" ");
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(76));
        dlp.setMargins(dp(4), dp(14), dp(4), dp(10));
        root.addView(display, dlp);

        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"⌫", "0", "✓"}};
        for (String[] rowKeys : keys) {
            LinearLayout rw = row();
            for (String k : rowKeys) {
                Button b = keyButton(k, 28);
                if (k.equals("✓")) {
                    b.setBackground(getDrawable(R.drawable.accent_btn));
                    b.setTextColor(Color.parseColor("#1A1200"));
                }
                b.setOnClickListener(v -> {
                    if (k.equals("⌫")) {
                        if (input.length() > 0) input.deleteCharAt(input.length() - 1);
                    } else if (k.equals("✓")) {
                        if (input.length() == 0 || transitioning) return;
                        int val;
                        try {
                            val = Integer.parseInt(input.toString());
                        } catch (NumberFormatException e) {
                            val = Integer.MIN_VALUE;
                        }
                        if (val == current[0].answer) {
                            display.setTextColor(cOk);
                            challengeDone();
                            return;
                        } else {
                            setFeedback("✗ " + input + " no es. Probá con esta otra", cBad);
                            shake(display);
                            current[0] = makeProblem();
                            q.setText(current[0].text + " = ?");
                            input.setLength(0);
                        }
                    } else if (input.length() < 7) {
                        input.append(k);
                    }
                    display.setText(input.length() == 0 ? " " : input.toString());
                });
                rw.addView(b, weighted(dp(5)));
            }
            pad.addView(rw, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
        root.addView(pad, new LinearLayout.LayoutParams(-1, 0, 1f));
        area.addView(root, new FrameLayout.LayoutParams(-1, -1));
        setFeedback("Resolvé la cuenta", cText);
    }

    // ------------------------------------------------------ números en orden

    private void showOrder() {
        final int n = difficulty == 0 ? 3 : difficulty == 1 ? 4 : 5;
        final int count = n * n;
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        area.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        final int[] next = {1};

        Runnable[] build = new Runnable[1];
        build[0] = () -> {
            grid.removeAllViews();
            next[0] = 1;
            List<Integer> nums = new ArrayList<>();
            for (int i = 1; i <= count; i++) nums.add(i);
            Collections.shuffle(nums, rnd);
            for (int rI = 0; rI < n; rI++) {
                LinearLayout rw = row();
                for (int cI = 0; cI < n; cI++) {
                    int value = nums.get(rI * n + cI);
                    Button b = keyButton(String.valueOf(value), n >= 5 ? 22 : 28);
                    b.setOnClickListener(v -> {
                        if (transitioning) return;
                        if (value == next[0]) {
                            b.setEnabled(false);
                            b.setBackground(tile(cOk));
                            b.setAlpha(0.35f);
                            next[0]++;
                            if (next[0] > count) {
                                challengeDone();
                            } else {
                                setFeedback("Ahora tocá el " + next[0], cText);
                            }
                        } else {
                            setFeedback("✗ Era el " + next[0] + ". ¡Se mezclan de nuevo!", cBad);
                            shake(grid);
                            puzzleHandler.postDelayed(build[0], 350);
                        }
                    });
                    rw.addView(b, weighted(dp(4)));
                }
                grid.addView(rw, new LinearLayout.LayoutParams(-1, 0, 1f));
            }
        };
        build[0].run();
        setFeedback("Tocá los números del 1 al " + count + " en orden", cText);
    }

    // -------------------------------------------------------------- memoria

    private void showMemory() {
        final int n = difficulty == 2 ? 4 : 3;
        final int seqLen = difficulty == 0 ? 4 : difficulty == 1 ? 5 : 6;
        final View[] tiles = new View[n * n];
        final int[] seq = new int[seqLen];
        final int[] pos = {0};
        final boolean[] accepting = {false};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int rI = 0; rI < n; rI++) {
            LinearLayout rw = row();
            for (int cI = 0; cI < n; cI++) {
                View t = new View(this);
                t.setBackground(tile(cKey));
                tiles[rI * n + cI] = t;
                rw.addView(t, weighted(dp(6)));
            }
            grid.addView(rw, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));
        area.addView(root, new FrameLayout.LayoutParams(-1, -1));

        Runnable[] play = new Runnable[1];
        play[0] = () -> {
            accepting[0] = false;
            pos[0] = 0;
            int last = -1;
            for (int i = 0; i < seqLen; i++) {
                int x;
                do {
                    x = rnd.nextInt(tiles.length);
                } while (x == last);
                seq[i] = x;
                last = x;
            }
            setFeedback("👀 Mirá la secuencia…", cAccent);
            long step = difficulty == 2 ? 600 : 750;
            long on = difficulty == 2 ? 380 : 480;
            for (int i = 0; i < seqLen; i++) {
                final int idx = seq[i];
                puzzleHandler.postDelayed(() -> tiles[idx].setBackground(tile(cAccent)), 600 + i * step);
                puzzleHandler.postDelayed(() -> tiles[idx].setBackground(tile(cKey)), 600 + i * step + on);
            }
            puzzleHandler.postDelayed(() -> {
                accepting[0] = true;
                setFeedback("Tu turno: repetí los " + seqLen + " pasos", cText);
            }, 600 + seqLen * step);
        };

        for (int i = 0; i < tiles.length; i++) {
            final int idx = i;
            tiles[i].setOnClickListener(v -> {
                if (!accepting[0]) return;
                if (seq[pos[0]] == idx) {
                    v.setBackground(tile(cOk));
                    puzzleHandler.postDelayed(() -> v.setBackground(tile(cKey)), 180);
                    pos[0]++;
                    if (pos[0] >= seqLen) {
                        accepting[0] = false;
                        challengeDone();
                    } else {
                        setFeedback("Bien… " + pos[0] + " de " + seqLen, cText);
                    }
                } else {
                    accepting[0] = false;
                    v.setBackground(tile(cBad));
                    shake(grid);
                    setFeedback("✗ Mal. Va una secuencia nueva…", cBad);
                    puzzleHandler.postDelayed(() -> v.setBackground(tile(cKey)), 400);
                    puzzleHandler.postDelayed(play[0], 1100);
                }
            });
        }
        play[0].run();
    }

    // ------------------------------------------------------- no se escapa

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        nag();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE || keyCode == KeyEvent.KEYCODE_BACK) {
            if (keyCode != KeyEvent.KEYCODE_BACK) nag();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        comeBackSoon();
    }

    @Override
    protected void onStop() {
        super.onStop();
        comeBackSoon();
    }

    /** Si el usuario se va a otra app sin resolver, volvemos a abrir el desafío. */
    private void comeBackSoon() {
        if (solved || !AlarmService.isRinging(this)) return;
        PowerManager pm = getSystemService(PowerManager.class);
        if (!pm.isInteractive()) return; // pantalla apagada: sigue sonando, al prenderla aparece
        KeyguardManager km = getSystemService(KeyguardManager.class);
        if (km.isKeyguardLocked()) return;
        if (!Settings.canDrawOverlays(this)) return;
        uiHandler.postDelayed(() -> {
            if (!solved && AlarmService.isRinging(this)) {
                try {
                    startActivity(new Intent(this, RingActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                } catch (Exception ignored) {
                }
            }
        }, 800);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (!AlarmService.isRinging(this) && !solved) finish();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        puzzleHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
