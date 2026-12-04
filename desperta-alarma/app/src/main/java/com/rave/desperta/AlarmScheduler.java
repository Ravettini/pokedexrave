package com.rave.desperta;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Programa las alarmas en el sistema con AlarmManager.setAlarmClock (exactas y despiertan el celu). */
public final class AlarmScheduler {
    private AlarmScheduler() {}

    static final String ACTION_FIRE = "com.rave.desperta.FIRE";

    private static PendingIntent firePi(Context c, int id) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_FIRE).putExtra("id", id);
        return PendingIntent.getBroadcast(c, id, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    public static void schedule(Context c, Alarm a) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = firePi(c, a.id);
        if (!a.enabled) {
            am.cancel(pi);
            return;
        }
        long when = a.nextTrigger(System.currentTimeMillis());
        PendingIntent show = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        } else {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(when, show), pi);
        }
    }

    public static void cancel(Context c, int id) {
        c.getSystemService(AlarmManager.class).cancel(firePi(c, id));
    }

    public static void rescheduleAll(Context c) {
        for (Alarm a : AlarmStore.all(c)) schedule(c, a);
    }

    /** Devuelve la próxima alarma activa o null. */
    public static Alarm nextAlarm(Context c) {
        long now = System.currentTimeMillis();
        Alarm best = null;
        long bestT = Long.MAX_VALUE;
        for (Alarm a : AlarmStore.all(c)) {
            if (!a.enabled) continue;
            long t = a.nextTrigger(now);
            if (t < bestT) {
                bestT = t;
                best = a;
            }
        }
        return best;
    }
}
