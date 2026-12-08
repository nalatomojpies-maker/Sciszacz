package pl.sciszacz;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.BatteryManager;

/**
 * Pomiar zużycia baterii bez żadnej pracy w tle: zapisuje poziom baterii tylko przy włączeniu
 * i wyłączeniu nasłuchu. Średnia i szacowany czas liczone są dopiero przy otwarciu zakładki INFO.
 */
final class BatteryStats {
    private static final String SEG_LEVEL = "bat_seg_level";
    private static final String SEG_TIME = "bat_seg_time";
    private static final String TOTAL_DROP = "bat_total_drop";   // suma spadków w %
    private static final String TOTAL_MS = "bat_total_ms";       // suma czasu pomiaru
    private static final long MIN_MS = 15 * 60_000L;

    static final class Result {
        int level;
        boolean charging;
        long measuredMs;
        float perHour = -1f;   // -1 = za mało danych
        long leftMs = -1;
    }

    private BatteryStats() {}

    private static BatteryManager bm(Context c) {
        return c.getSystemService(BatteryManager.class);
    }

    private static int level(Context c) {
        BatteryManager b = bm(c);
        return b == null ? -1 : b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    private static boolean charging(Context c) {
        BatteryManager b = bm(c);
        return b != null && b.isCharging();
    }

    /** Włączono nasłuch: zapamiętaj punkt startowy (tylko na baterii). */
    static void sessionStart(Context c) {
        SharedPreferences p = Prefs.get(c);
        int lv = level(c);
        if (lv < 0 || charging(c)) {
            p.edit().remove(SEG_LEVEL).remove(SEG_TIME).apply();
        } else {
            p.edit().putInt(SEG_LEVEL, lv).putLong(SEG_TIME, System.currentTimeMillis()).apply();
        }
    }

    /** Wyłączono nasłuch: dolicz odcinek do sumy (jeśli cały był na baterii). */
    static void sessionEnd(Context c) {
        SharedPreferences p = Prefs.get(c);
        if (!p.contains(SEG_LEVEL)) return;
        int start = p.getInt(SEG_LEVEL, -1);
        long t0 = p.getLong(SEG_TIME, 0);
        int lv = level(c);
        long dt = System.currentTimeMillis() - t0;
        SharedPreferences.Editor e = p.edit().remove(SEG_LEVEL).remove(SEG_TIME);
        if (lv >= 0 && !charging(c) && lv <= start && dt > 0 && dt < 3 * 24 * 3600_000L) {
            e.putFloat(TOTAL_DROP, p.getFloat(TOTAL_DROP, 0f) + (start - lv));
            e.putLong(TOTAL_MS, p.getLong(TOTAL_MS, 0) + dt);
        }
        e.apply();
    }

    static void reset(Context c) {
        Prefs.get(c).edit().remove(TOTAL_DROP).remove(TOTAL_MS).remove(SEG_LEVEL).remove(SEG_TIME).apply();
        if (ListenService.running) sessionStart(c);
    }

    /** Liczone na żądanie (zakładka INFO): sumy + bieżący odcinek, jeśli nasłuch trwa. */
    static Result read(Context c) {
        SharedPreferences p = Prefs.get(c);
        Result r = new Result();
        r.level = level(c);
        r.charging = charging(c);
        float drop = p.getFloat(TOTAL_DROP, 0f);
        long ms = p.getLong(TOTAL_MS, 0);
        if (ListenService.running && p.contains(SEG_LEVEL) && !r.charging) {
            int start = p.getInt(SEG_LEVEL, r.level);
            long dt = System.currentTimeMillis() - p.getLong(SEG_TIME, System.currentTimeMillis());
            if (r.level <= start && dt > 0) {
                drop += start - r.level;
                ms += dt;
            }
        }
        r.measuredMs = ms;
        if (ms >= MIN_MS && drop >= 1f) {
            r.perHour = drop / (ms / 3_600_000f);
            if (r.level > 0) r.leftMs = (long) (r.level / r.perHour * 3_600_000f);
        }
        return r;
    }
}
