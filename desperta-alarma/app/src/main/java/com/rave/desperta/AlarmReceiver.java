package com.rave.desperta;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Lo dispara AlarmManager a la hora de la alarma. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!AlarmScheduler.ACTION_FIRE.equals(intent.getAction())) return;
        int id = intent.getIntExtra("id", -1);
        Intent svc = new Intent(context, AlarmService.class)
                .setAction(AlarmService.ACTION_RING)
                .putExtra("id", id);
        context.startForegroundService(svc);
    }
}
