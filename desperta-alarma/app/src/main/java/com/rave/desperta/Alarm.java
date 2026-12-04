package com.rave.desperta;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

/** Una alarma configurada por el usuario. */
public class Alarm {
    public static final int CH_MATH = 0, CH_ORDER = 1, CH_MEMORY = 2, CH_RANDOM = 3;
    public static final int ALL_DAYS = 0x7F, WEEKDAYS = 0x1F, WEEKEND = 0x60;
    static final String[] DAY_SHORT = {"Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom"};
    static final String[] DAY_LETTER = {"L", "M", "M", "J", "V", "S", "D"};

    public int id;
    public int hour = 7, minute = 0;
    /** Bit 0 = lunes ... bit 6 = domingo. 0 = una sola vez. */
    public int days = 0;
    public int challenge = CH_MATH;
    /** 0 fácil, 1 media, 2 difícil */
    public int difficulty = 1;
    public int count = 2;
    public boolean enabled = true;
    public String label = "";

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("hour", hour);
        o.put("minute", minute);
        o.put("days", days);
        o.put("challenge", challenge);
        o.put("difficulty", difficulty);
        o.put("count", count);
        o.put("enabled", enabled);
        o.put("label", label);
        return o;
    }

    static Alarm fromJson(JSONObject o) {
        Alarm a = new Alarm();
        a.id = o.optInt("id");
        a.hour = o.optInt("hour", 7);
        a.minute = o.optInt("minute", 0);
        a.days = o.optInt("days", 0);
        a.challenge = o.optInt("challenge", CH_MATH);
        a.difficulty = o.optInt("difficulty", 1);
        a.count = Math.max(1, Math.min(5, o.optInt("count", 2)));
        a.enabled = o.optBoolean("enabled", true);
        a.label = o.optString("label", "");
        return a;
    }

    /** Índice 0 = lunes a partir de Calendar.DAY_OF_WEEK (domingo = 1). */
    static int dayIndex(int calendarDow) {
        return (calendarDow + 5) % 7;
    }

    boolean hasDay(int idx) {
        return (days & (1 << idx)) != 0;
    }

    /** Próximo momento (en ms) en que tiene que sonar, estrictamente después de now. */
    public long nextTrigger(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 1);
        if (days != 0) {
            for (int i = 0; i < 8 && !hasDay(dayIndex(c.get(Calendar.DAY_OF_WEEK))); i++) {
                c.add(Calendar.DAY_OF_MONTH, 1);
            }
        }
        return c.getTimeInMillis();
    }

    String timeText() {
        return String.format(Locale.getDefault(), "%02d:%02d", hour, minute);
    }

    String daysText() {
        if (days == 0) return "Una sola vez";
        if (days == ALL_DAYS) return "Todos los días";
        if (days == WEEKDAYS) return "Lunes a viernes";
        if (days == WEEKEND) return "Fines de semana";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if (hasDay(i)) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(DAY_SHORT[i]);
            }
        }
        return sb.toString();
    }

    static String challengeName(int c) {
        switch (c) {
            case CH_ORDER: return "🔢 Números en orden";
            case CH_MEMORY: return "🧠 Memoria";
            case CH_RANDOM: return "🎲 Aleatorio";
            default: return "🧮 Cuentas";
        }
    }

    static String difficultyName(int d) {
        return d == 0 ? "fácil" : d == 2 ? "difícil" : "media";
    }

    String summary() {
        return challengeName(challenge) + " · " + difficultyName(difficulty) + " · ×" + count;
    }

    /** "en 7 h 32 min" */
    static String inText(long millis) {
        long mins = Math.max(0, (millis + 59_999) / 60_000);
        long d = mins / (60 * 24), h = (mins / 60) % 24, m = mins % 60;
        StringBuilder sb = new StringBuilder("en ");
        if (d > 0) sb.append(d).append(d == 1 ? " día " : " días ");
        if (h > 0) sb.append(h).append(" h ");
        if (d == 0) sb.append(m).append(" min");
        return sb.toString().trim();
    }
}
