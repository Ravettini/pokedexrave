package com.rave.desperta;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

/** Guarda las alarmas en SharedPreferences como JSON. */
public final class AlarmStore {
    private AlarmStore() {}

    static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("desperta", Context.MODE_PRIVATE);
    }

    public static synchronized List<Alarm> all(Context c) {
        List<Alarm> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("alarms", "[]"));
            for (int i = 0; i < arr.length(); i++) list.add(Alarm.fromJson(arr.getJSONObject(i)));
        } catch (JSONException ignored) {
        }
        list.sort((a, b) -> (a.hour * 60 + a.minute) - (b.hour * 60 + b.minute));
        return list;
    }

    static synchronized void saveAll(Context c, List<Alarm> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Alarm a : list) arr.put(a.toJson());
        } catch (JSONException ignored) {
        }
        prefs(c).edit().putString("alarms", arr.toString()).commit();
    }

    public static synchronized Alarm get(Context c, int id) {
        for (Alarm a : all(c)) if (a.id == id) return a;
        return null;
    }

    public static synchronized void put(Context c, Alarm alarm) {
        if (alarm.id == 0) {
            int next = prefs(c).getInt("next_id", 1);
            alarm.id = next;
            prefs(c).edit().putInt("next_id", next + 1).commit();
        }
        List<Alarm> list = all(c);
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == alarm.id) {
                list.set(i, alarm);
                replaced = true;
            }
        }
        if (!replaced) list.add(alarm);
        saveAll(c, list);
    }

    public static synchronized void delete(Context c, int id) {
        List<Alarm> list = all(c);
        list.removeIf(a -> a.id == id);
        saveAll(c, list);
    }

    public static String ringtone(Context c) {
        return prefs(c).getString("ringtone", null);
    }

    public static void setRingtone(Context c, String uri) {
        prefs(c).edit().putString("ringtone", uri).apply();
    }
}
