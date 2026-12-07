package pl.sciszacz;

import android.content.Context;
import android.content.SharedPreferences;

/** Ustawienia aplikacji zapisywane w SharedPreferences. */
final class Prefs {
    static final String FILE = "sciszacz";

    static final String SENSITIVITY = "sensitivity";     // 1..10, wyżej = czulej
    static final String DUCK_PERCENT = "duck_percent";   // 0..80 % pierwotnej głośności
    static final String HOLD_SECONDS = "hold_seconds";   // 1..15 s ciszy przed powrotem
    static final String PAUSE_MODE = "pause_mode";       // pauza zamiast ściszania
    static final String HEADPHONES_ONLY = "headphones_only";
    static final String MIC_SOURCE = "mic_source";       // 0 = telefon, 1 = słuchawki

    static final int MIC_PHONE = 0;
    static final int MIC_HEADSET = 1;

    static final int DEF_SENSITIVITY = 6;
    static final int DEF_DUCK_PERCENT = 20;
    static final int DEF_HOLD_SECONDS = 4;

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** Ile dB ponad szum tła musi mieć dźwięk, żeby uznać go za głos. */
    static float thresholdDb(int sensitivity) {
        return 28f - 2f * sensitivity; // 1 -> 26 dB, 10 -> 8 dB
    }
}
