package pl.sciszacz;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Ustawienia zapisywane trwale. Ustawienia detekcji i reakcji są osobne
 * dla każdego profilu (Praca / Dom), reszta jest wspólna.
 */
final class Prefs {
    static final String FILE = "sciszacz";

    // Profile
    static final String ACTIVE_PROFILE = "active_profile";
    static final int PROFILE_WORK = 0;
    static final int PROFILE_HOME = 1;
    static final String[] PROFILE_NAMES = {"PRACA", "DOM"};

    // Klucze profilowe (zapisywane jako "p<nr>_<klucz>")
    static final String THRESH_X10 = "thresh_x10";       // próg nad tłem w 0,1 dB
    static final String MIN_VOICE_MS = "min_voice_ms";   // ile ms głosu, by zareagować
    static final String GATE_DB = "gate_db";             // minimalna głośność bezwzględna
    static final String FLOOR_SPEED = "floor_speed";     // 1..10 szybkość adaptacji tła
    static final String LOW_CUT = "low_cut";             // Hz
    static final String HIGH_CUT = "high_cut";           // Hz
    static final String DUCK_PERCENT = "duck_percent";
    static final String HOLD_MS = "hold_ms";
    static final String FADE_MS = "fade_ms";
    static final String DUCK_FADE_MS = "duck_fade_ms";   // czas ściszania
    static final String PAUSE_MODE = "pause_mode";
    static final String VIBRATE = "vibrate";
    static final String PAUSE_HOLD = "pause_hold";       // po pauzie nie wznawiaj
    static final String IMPULSE_FILTER = "impulse_filter"; // odrzucaj huki, kaszel itp.
    static final String FILTER_STRENGTH = "filter_strength"; // 1..10

    // Wspólne
    static final String MIC_SOURCE = "mic_source";
    static final String HEADPHONES_ONLY = "headphones_only";
    static final String AUTO_RESUME = "auto_resume";
    static final String WAS_RUNNING = "was_running";
    static final String WAKE_SCREEN = "wake_screen";       // wybudź ekran przy ściszeniu
    static final String KEEP_SCREEN_ON = "keep_screen_on"; // nie wygaszaj, gdy aplikacja otwarta
    static final String SHOW_ON_LOCK = "show_on_lock";     // pokazuj nad ekranem blokady

    static final int MIC_PHONE = 0;
    static final int MIC_HEADSET = 1;

    private static final String[] TUNING_KEYS = {
            THRESH_X10, MIN_VOICE_MS, GATE_DB, FLOOR_SPEED, LOW_CUT, HIGH_CUT,
            DUCK_PERCENT, HOLD_MS, FADE_MS, DUCK_FADE_MS, PAUSE_MODE, PAUSE_HOLD, VIBRATE,
            IMPULSE_FILTER, FILTER_STRENGTH};

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static int profile(SharedPreferences p) {
        return p.getInt(ACTIVE_PROFILE, PROFILE_WORK);
    }

    static String key(SharedPreferences p, String k) {
        return "p" + profile(p) + "_" + k;
    }

    /** Domyślne wartości: Praca = spokojniej, Dom = czulej, szersze pasmo (głos dziecka). */
    static int defInt(int profile, String k) {
        boolean home = profile == PROFILE_HOME;
        switch (k) {
            case THRESH_X10:   return home ? 110 : 140;
            case MIN_VOICE_MS: return home ? 120 : 180;
            case GATE_DB:      return home ? -68 : -62;
            case FLOOR_SPEED:  return 5;
            case LOW_CUT:      return home ? 250 : 300;
            case HIGH_CUT:     return home ? 4500 : 3400;
            case DUCK_PERCENT: return home ? 10 : 25;
            case HOLD_MS:      return home ? 6000 : 4000;
            case FADE_MS:      return 3000;
            case FILTER_STRENGTH: return home ? 4 : 6;
            default:           return 0;
        }
    }

    static boolean defBool(int profile, String k) {
        if (VIBRATE.equals(k)) return profile == PROFILE_HOME;
        if (IMPULSE_FILTER.equals(k)) return true;
        return false;
    }

    static int getInt(SharedPreferences p, String k) {
        return p.getInt(key(p, k), defInt(profile(p), k));
    }

    static boolean getBool(SharedPreferences p, String k) {
        return p.getBoolean(key(p, k), defBool(profile(p), k));
    }

    static void putInt(SharedPreferences p, String k, int v) {
        p.edit().putInt(key(p, k), v).apply();
    }

    static void putBool(SharedPreferences p, String k, boolean v) {
        p.edit().putBoolean(key(p, k), v).apply();
    }

    /** Przywraca domyślne ustawienia aktywnego profilu. */
    static void resetProfile(SharedPreferences p) {
        SharedPreferences.Editor e = p.edit();
        for (String k : TUNING_KEYS) e.remove(key(p, k));
        e.apply();
    }
}
