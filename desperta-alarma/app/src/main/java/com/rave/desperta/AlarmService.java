package com.rave.desperta;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;

/**
 * Servicio en primer plano que hace sonar y vibrar la alarma hasta que
 * RingActivity avise que el desafío se resolvió.
 */
public class AlarmService extends Service {
    static final String ACTION_RING = "com.rave.desperta.RING";
    static final String ACTION_TEST = "com.rave.desperta.TEST";
    static final String ACTION_STOP = "com.rave.desperta.STOP";
    static final String CHANNEL = "alarma_sonando";
    static final int NOTIF_ID = 4242;

    private MediaPlayer player;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock;
    private int savedVolume = -1;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean ringing = false;

    // ---- Estado persistido (sobrevive si el sistema mata y reinicia el servicio) ----

    static boolean isRinging(Context c) {
        return AlarmStore.prefs(c).getBoolean("ringing", false);
    }

    static int[] ringingConfig(Context c) {
        SharedPreferences p = AlarmStore.prefs(c);
        return new int[]{p.getInt("r_challenge", Alarm.CH_MATH), p.getInt("r_difficulty", 1),
                p.getInt("r_count", 1)};
    }

    static String ringingLabel(Context c) {
        return AlarmStore.prefs(c).getString("r_label", "");
    }

    static void startTest(Context c, Alarm a) {
        Intent i = new Intent(c, AlarmService.class).setAction(ACTION_TEST)
                .putExtra("challenge", a.challenge)
                .putExtra("difficulty", a.difficulty)
                .putExtra("count", a.count)
                .putExtra("label", a.label);
        c.startForegroundService(i);
    }

    static void stop(Context c) {
        AlarmStore.prefs(c).edit().putBoolean("ringing", false).commit();
        c.startService(new Intent(c, AlarmService.class).setAction(ACTION_STOP));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;

        if (ACTION_STOP.equals(action)) {
            stopRinging();
            stopSelf();
            return START_NOT_STICKY;
        }

        SharedPreferences p = AlarmStore.prefs(this);
        if (ACTION_RING.equals(action)) {
            int id = intent.getIntExtra("id", -1);
            Alarm a = AlarmStore.get(this, id);
            if (a == null) {
                if (!ringing) stopSelf();
                return ringing ? START_STICKY : START_NOT_STICKY;
            }
            // Una sola vez -> se desactiva; repetitiva -> se programa la próxima.
            if (a.days == 0) {
                a.enabled = false;
                AlarmStore.put(this, a);
            }
            AlarmScheduler.schedule(this, a);
            if (!ringing) {
                p.edit().putBoolean("ringing", true)
                        .putInt("r_challenge", a.challenge)
                        .putInt("r_difficulty", a.difficulty)
                        .putInt("r_count", a.count)
                        .putString("r_label", a.label)
                        .commit();
            }
        } else if (ACTION_TEST.equals(action)) {
            if (!ringing) {
                p.edit().putBoolean("ringing", true)
                        .putInt("r_challenge", intent.getIntExtra("challenge", Alarm.CH_MATH))
                        .putInt("r_difficulty", intent.getIntExtra("difficulty", 1))
                        .putInt("r_count", intent.getIntExtra("count", 1))
                        .putString("r_label", intent.getStringExtra("label"))
                        .commit();
            }
        } else {
            // Reinicio del sistema (intent null): seguimos sonando si quedó pendiente.
            if (!isRinging(this)) {
                stopSelf();
                return START_NOT_STICKY;
            }
        }

        try {
            goForeground();
        } catch (Exception ignored) {
        }
        if (!ringing) {
            ringing = true;
            acquireWakeLock();
            startSound();
            startVibration();
            handler.post(volumeKeeper);
        }
        launchChallenge();
        return START_STICKY;
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Alarma sonando",
                NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setBypassDnd(true);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);

        PendingIntent full = PendingIntent.getActivity(this, 1, ringIntent(this),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String label = ringingLabel(this);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("⏰ ¡Despertate!" + (label == null || label.isEmpty() ? "" : " · " + label))
                .setContentText("Tocá acá y resolvé el desafío para apagarla")
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(full)
                .setFullScreenIntent(full, true)
                .build();
        n.flags |= Notification.FLAG_INSISTENT | Notification.FLAG_NO_CLEAR;

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    static Intent ringIntent(Context c) {
        return new Intent(c, RingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
    }

    private void launchChallenge() {
        // Funciona directo si la app está visible o tiene permiso "mostrar sobre otras apps";
        // si no, la notificación de pantalla completa abre el desafío.
        try {
            startActivity(ringIntent(this));
        } catch (Exception ignored) {
        }
    }

    private void acquireWakeLock() {
        PowerManager pm = getSystemService(PowerManager.class);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Desperta:ring");
        wakeLock.acquire(60 * 60 * 1000L);
    }

    private void startSound() {
        AudioManager am = getSystemService(AudioManager.class);
        try {
            savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM);
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0);
        } catch (Exception ignored) {
        }

        Uri uri = null;
        String saved = AlarmStore.ringtone(this);
        if (saved != null) uri = Uri.parse(saved);
        if (uri == null) uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM);
        if (uri == null) uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE);
        if (uri == null) uri = Settings.System.DEFAULT_ALARM_ALERT_URI;

        if (!playUri(uri)) {
            playUri(Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.beep_alarm));
        }
    }

    private boolean playUri(Uri uri) {
        try {
            releasePlayer();
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            player.setDataSource(this, uri);
            player.setLooping(true);
            player.prepare();
            player.start();
            return true;
        } catch (Exception e) {
            releasePlayer();
            return false;
        }
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            player.release();
            player = null;
        }
    }

    @SuppressWarnings("deprecation")
    private void startVibration() {
        vibrator = getSystemService(Vibrator.class);
        if (vibrator == null || !vibrator.hasVibrator()) return;
        VibrationEffect effect = VibrationEffect.createWaveform(new long[]{0, 900, 600}, 0);
        vibrator.vibrate(effect, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM).build());
    }

    /** Si alguien baja el volumen de la alarma, lo volvemos a subir. */
    private final Runnable volumeKeeper = new Runnable() {
        @Override
        public void run() {
            if (!ringing) return;
            try {
                AudioManager am = getSystemService(AudioManager.class);
                int max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
                if (am.getStreamVolume(AudioManager.STREAM_ALARM) < max) {
                    am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0);
                }
            } catch (Exception ignored) {
            }
            if (player != null && !player.isPlaying()) {
                try {
                    player.start();
                } catch (Exception ignored) {
                }
            }
            handler.postDelayed(this, 2000);
        }
    };

    private void stopRinging() {
        ringing = false;
        handler.removeCallbacksAndMessages(null);
        releasePlayer();
        if (vibrator != null) vibrator.cancel();
        if (savedVolume >= 0) {
            try {
                getSystemService(AudioManager.class)
                        .setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0);
            } catch (Exception ignored) {
            }
            savedVolume = -1;
        }
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        AlarmStore.prefs(this).edit().putBoolean("ringing", false).commit();
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    @Override
    public void onDestroy() {
        if (ringing) {
            // Nos están cerrando sin haber resuelto: dejamos todo limpio;
            // START_STICKY + el estado guardado hacen que vuelva a sonar.
            handler.removeCallbacksAndMessages(null);
            releasePlayer();
            if (vibrator != null) vibrator.cancel();
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
