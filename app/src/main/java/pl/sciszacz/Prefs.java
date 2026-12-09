package pl.sciszacz;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * Ustawienia zapisywane trwale. Ustawienia detekcji i reakcji należą do profilu
 * (Praca, Dom, Spokój i własne), reszta jest wspólna.
 */
final class Prefs {
    static final String FILE = "sciszacz";

    // ---- profile
    static final String ACTIVE_PROFILE = "active_profile";
    static final String PROFILE_LIST = "profile_list";     // np. "0,1,2,5"
    static final String NEXT_PROFILE_ID = "next_profile_id";
    static final int PROFILE_WORK = 0, PROFILE_HOME = 1, PROFILE_CALM = 2;
    private static final int[] BUILTIN_NAMES = {R.string.prof_work, R.string.prof_home, R.string.prof_calm};

    // ---- klucze profilowe ("p<id>_<klucz>")
    static final String THRESH_X10 = "thresh_x10";
    static final String MIN_VOICE_MS = "min_voice_ms";
    static final String GATE_DB = "gate_db";
    static final String FLOOR_SPEED = "floor_speed";
    static final String LOW_CUT = "low_cut";
    static final String HIGH_CUT = "high_cut";
    static final String DUCK_PERCENT = "duck_percent";
    static final String HOLD_MS = "hold_ms";
    static final String FADE_MS = "fade_ms";
    static final String DUCK_FADE_MS = "duck_fade_ms";
    static final String PAUSE_MODE = "pause_mode";
    static final String PAUSE_HOLD = "pause_hold";
    static final String VIBRATE = "vibrate";
    static final String IMPULSE_FILTER = "impulse_filter";
    static final String FILTER_STRENGTH = "filter_strength";
    static final String PASSTHROUGH = "passthrough";      // słyszenie otoczenia
    static final String PASS_GAIN_DB = "pass_gain_db";    // 0..18 dB
    static final String ADAPTIVE = "adaptive";            // kalibracja adaptacyjna
    static final String ALARM_MODE = "alarm_mode";        // tryb ALARM
    static final String ALARM_FLASH = "alarm_flash";      // miganie latarką przy alarmie
    static final String ALARM_VIBRATE = "alarm_vibrate";  // wibracja przy alarmie
    static final String ALARM_BEEP = "alarm_beep";        // sygnał w słuchawkach
    static final String ALARM_RING = "alarm_ring";        // dzwonek alarmu telefonu
    static final String ALARM_FULLSCREEN = "alarm_fullscreen"; // pełnoekranowy monit

    static final String AMB_GAIN = "amb_gain";           // 0..30 dB
    static final String AMB_LOW = "amb_low";             // 50..600 Hz
    static final String AMB_HIGH = "amb_high";           // 2000..8000 Hz
    static final String AMB_LIMIT = "amb_limit";         // -30..-1 dBFS
    static final String AMB_GATE = "amb_gate";           // 0..10
    static final String AMB_REACT = "amb_react";         // OTOCZENIE po wykryciu: 0 nic, 1 wzmocnij, 2 alarm
    static final String AMB_BOOST = "amb_boost";         // dodatkowe wzmocnienie po wykryciu, dB
    static final String AMB_HOLD = "amb_hold";           // jak długo trzymać wzmocnienie po ciszy, ms
    static final String AMB_LATENCY = "amb_latency";     // wspólne: 0 najniższe opóźnienie, 1 standard, 2 jakość
    static final String ALARM_WAKE = "alarm_wake";       // alarm wybudza ekran
    static final String AMB_NR = "amb_nr";               // 0..10 redukcja szumu tła (uczy się)
    static final String AMB_LOWLAT = "amb_lowlat";       // wspólne: niskie opóźnienie odsłuchu
    static final String AMB_ALARM = "amb_alarm";         // alarm przy wykryciu dźwięku

    static final String SOUND_TYPES = "sound_types";     // PRO: rozpoznawanie rodzaju dźwięku
    static final String TYPE_SPEECH = "type_speech";
    static final String TYPE_CRY = "type_cry";
    static final String TYPE_TONE = "type_tone";         // dzwonki, alarmy, piszczące urządzenia
    static final String TYPE_KNOCK = "type_knock";       // stukanie, pukanie

    private static final String[] INT_KEYS = {THRESH_X10, MIN_VOICE_MS, GATE_DB, FLOOR_SPEED,
            LOW_CUT, HIGH_CUT, DUCK_PERCENT, HOLD_MS, FADE_MS, DUCK_FADE_MS, FILTER_STRENGTH, PASS_GAIN_DB,
            AMB_GAIN, AMB_LOW, AMB_HIGH, AMB_LIMIT, AMB_GATE, AMB_NR, AMB_REACT, AMB_BOOST, AMB_HOLD};
    private static final String[] BOOL_KEYS = {PAUSE_MODE, PAUSE_HOLD, VIBRATE, IMPULSE_FILTER, PASSTHROUGH, ADAPTIVE, ALARM_MODE, ALARM_FLASH, AMB_ALARM,
            ALARM_VIBRATE, ALARM_BEEP, ALARM_RING, ALARM_FULLSCREEN, ALARM_WAKE,
            SOUND_TYPES, TYPE_SPEECH, TYPE_CRY, TYPE_TONE, TYPE_KNOCK};

    // ---- wspólne
    static final String MIC_SOURCE = "mic_source";
    static final String HEADPHONES_ONLY = "headphones_only";
    static final String AUTO_RESUME = "auto_resume";
    static final String WAS_RUNNING = "was_running";
    static final String WAKE_SCREEN = "wake_screen";
    static final String KEEP_SCREEN_ON = "keep_screen_on";
    static final String SHOW_ON_LOCK = "show_on_lock";
    static final String COLOR_MODE = "color_mode";
    static final String WELCOME_SHOWN = "welcome_shown";
    static final String MONITOR_TEXT = "monitor_text";
    static final String TUTORIAL_SHOWN = "tutorial_shown";
    static final String SHOW_HELP = "show_help";
    static final String TEST_VIBRATE = "test_vibrate";   // wibracja przy trafieniu w trybie próby        // ikony „?” z dymkami
    static final String SLEEP_PAUSE = "sleep_pause";
    static final String AUTO_OFF_UNPLUGGED = "auto_off_unplugged";
    static final String PLUG_REMIND = "plug_remind";
    static final String AUTO_OFF_DELAY_S = "auto_off_delay_s";  // 10..300 s
    // tryb aplikacji i interfejs
    static final String APP_MODE = "app_mode";           // 0 multimedia, 1 otoczenie
    static final String UI_PRO = "ui_pro";
    static final String UI_LEVEL_CHOSEN = "ui_level_chosen";  // wybór ŁATWY/PRO przy pierwszym uruchomieniu               // false = ŁATWY, true = PRO
    static final String SHOW_PLAYER = "show_player";
    static final String HEAR_PROTECT = "hear_protect";   // ochrona słuchu
    static final String HEAR_LIMIT_MIN = "hear_limit_min";
    static final String REPLAY = "replay";               // „Co przegapiłem?” — pamięć ostatnich sekund
    static final String REPLAY_PRE = "replay_pre";       // sekundy przed dźwiękiem
    static final String REPLAY_POST = "replay_post";     // sekundy po dźwięku
    static final String REPLAY_FULL = "replay_full";     // nagrywaj całe zdarzenie do powrotu odtwarzania
    static final String REPLAY_COUNT = "replay_count";   // ile ostatnich nagrań trzymać (1–5)
    static final String SHAKE = "shake";                 // potrząśnij, by słuchać otoczenia
    static final String SIMPLE_ANIM = "simple_anim";     // proste animacje (skok zamiast płynnych przejść)
    static final String HAPTIC = "haptic";               // wibracja przy dotyku
    static final String SHOW_MODE_BAR = "show_mode_bar";       // pasek MULTIMEDIA / OTOCZENIE na ekranie głównym
    static final String SHOW_PROFILE_BAR = "show_profile_bar"; // pasek profili na ekranie głównym
    static final String SHOW_VOLUME = "show_volume";
    // wzmacnianie otoczenia

    static final int MIC_PHONE = 0;
    static final int MIC_HEADSET = 1;

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ================================================================ profile

    static List<Integer> profiles(SharedPreferences p) {
        List<Integer> out = new ArrayList<>();
        for (String s : p.getString(PROFILE_LIST, "0,1,2").split(",")) {
            try { out.add(Integer.parseInt(s.trim())); } catch (NumberFormatException ignored) { }
        }
        if (out.isEmpty()) out.add(PROFILE_WORK);
        return out;
    }

    static int profile(SharedPreferences p) {
        int id = p.getInt(ACTIVE_PROFILE, PROFILE_WORK);
        List<Integer> all = profiles(p);
        return all.contains(id) ? id : all.get(0);
    }

    static String profileName(Context c, int id) {
        String custom = get(c).getString("pname_" + id, null);
        if (custom != null) return custom;
        return id >= 0 && id < BUILTIN_NAMES.length
                ? Lang.s(c, BUILTIN_NAMES[id]) : Lang.s(c, R.string.prof_generic, id);
    }

    static String activeName(Context c) {
        return profileName(c, profile(get(c)));
    }

    static void setActive(SharedPreferences p, int id) {
        p.edit().putInt(ACTIVE_PROFILE, id).apply();
    }

    static void rename(SharedPreferences p, int id, String name) {
        p.edit().putString("pname_" + id, name).apply();
    }

    /** Tworzy nowy profil jako kopię bieżących ustawień i ustawia go jako aktywny. */
    static int createFromCurrent(SharedPreferences p, String name) {
        int src = profile(p);
        List<Integer> all = profiles(p);
        int id = Math.max(p.getInt(NEXT_PROFILE_ID, 3), maxId(all) + 1);
        SharedPreferences.Editor e = p.edit();
        for (String k : INT_KEYS) e.putInt("p" + id + "_" + k, getInt(p, src, k));
        for (String k : BOOL_KEYS) e.putBoolean("p" + id + "_" + k, getBool(p, src, k));
        all.add(id);
        e.putString(PROFILE_LIST, join(all));
        e.putInt(NEXT_PROFILE_ID, id + 1);
        e.putString("pname_" + id, name);
        e.putInt(ACTIVE_PROFILE, id);
        e.apply();
        return id;
    }

    /** Usuwa profil (ostatniego nie da się usunąć). */
    static boolean delete(SharedPreferences p, int id) {
        List<Integer> all = profiles(p);
        if (all.size() <= 1 || !all.contains(id)) return false;
        all.remove(Integer.valueOf(id));
        SharedPreferences.Editor e = p.edit();
        for (String k : INT_KEYS) e.remove("p" + id + "_" + k);
        for (String k : BOOL_KEYS) e.remove("p" + id + "_" + k);
        e.remove("pname_" + id);
        e.putString(PROFILE_LIST, join(all));
        if (p.getInt(ACTIVE_PROFILE, 0) == id) e.putInt(ACTIVE_PROFILE, all.get(0));
        e.apply();
        return true;
    }

    private static int maxId(List<Integer> l) {
        int m = 0;
        for (int i : l) m = Math.max(m, i);
        return m;
    }

    private static String join(List<Integer> l) {
        StringBuilder b = new StringBuilder();
        for (int i : l) {
            if (b.length() > 0) b.append(',');
            b.append(i);
        }
        return b.toString();
    }

    // ================================================================ wartości

    /** Domyślne: Praca = spokojniej, Dom = czulej (głos dziecka), Spokój = tylko wyraźna mowa. */
    static int defInt(int profile, String k) {
        boolean home = profile == PROFILE_HOME;
        boolean calm = profile == PROFILE_CALM;
        switch (k) {
            case THRESH_X10:      return home ? 84 : calm ? 192 : 111;     // ≈80% / 40% / 70% czułości
            case MIN_VOICE_MS:    return home ? 120 : calm ? 320 : 180;
            case GATE_DB:         return home ? -68 : calm ? -58 : -62;
            case FLOOR_SPEED:     return 5;
            case LOW_CUT:         return home ? 250 : 300;
            case HIGH_CUT:        return home ? 4500 : 3400;
            case DUCK_PERCENT:    return home ? 10 : calm ? 40 : 25;
            case HOLD_MS:         return home ? 6000 : calm ? 3000 : 4000;
            case FADE_MS:         return 3000;
            case DUCK_FADE_MS:    return calm ? 800 : 0;
            case FILTER_STRENGTH: return home ? 4 : calm ? 8 : 6;
            case PASS_GAIN_DB:    return 6;
            case AMB_GAIN:        return 16;      // = ŚREDNIE w trybie ŁATWYM
            case AMB_LOW:         return 150;
            case AMB_HIGH:        return 6000;
            case AMB_LIMIT:       return -6;
            case AMB_GATE:        return 3;
            case AMB_NR:          return 4;
            case AMB_REACT:       return 0;
            case AMB_BOOST:       return 10;
            case AMB_HOLD:        return 3000;
            case AUTO_OFF_DELAY_S: return 30;
            case AMB_LATENCY:     return 1;
            case HEAR_LIMIT_MIN:  return 60;
            case REPLAY_PRE:      return 6;
            case REPLAY_POST:     return 5;
            case REPLAY_COUNT:    return 3;
            default:              return 0;
        }
    }

    static boolean defBool(int profile, String k) {
        if (VIBRATE.equals(k)) return profile == PROFILE_HOME;
        if (IMPULSE_FILTER.equals(k)) return true;
        if (ADAPTIVE.equals(k)) return profile != PROFILE_CALM;   // SPOKÓJ: stała, niska czułość
        if (PAUSE_MODE.equals(k)) return profile == PROFILE_HOME;   // DOM: pauza, gdy ktoś woła
        if (ALARM_WAKE.equals(k)) return true;
        if (TYPE_SPEECH.equals(k) || TYPE_CRY.equals(k) || TYPE_TONE.equals(k)) return true;
        if (ALARM_FLASH.equals(k)) return true;
        if (ALARM_VIBRATE.equals(k) || ALARM_BEEP.equals(k)) return true;
        return false;
    }

    private static int getInt(SharedPreferences p, int prof, String k) {
        return p.getInt("p" + prof + "_" + k, defInt(prof, k));
    }

    private static boolean getBool(SharedPreferences p, int prof, String k) {
        return p.getBoolean("p" + prof + "_" + k, defBool(prof, k));
    }

    /** Klucze wspólne dla wszystkich profili (zapisywane bez prefiksu). */
    private static boolean common(String k) {
        return AUTO_OFF_DELAY_S.equals(k) || AMB_LATENCY.equals(k) || HEAR_LIMIT_MIN.equals(k)
                || REPLAY_PRE.equals(k) || REPLAY_POST.equals(k) || REPLAY_COUNT.equals(k);
    }

    static int getInt(SharedPreferences p, String k) {
        if (common(k)) return p.getInt(k, defInt(0, k));
        return getInt(p, profile(p), k);
    }

    static boolean getBool(SharedPreferences p, String k) {
        return getBool(p, profile(p), k);
    }

    static void putInt(SharedPreferences p, String k, int v) {
        if (common(k)) { p.edit().putInt(k, v).apply(); return; }
        p.edit().putInt("p" + profile(p) + "_" + k, v).apply();
    }

    static void putBool(SharedPreferences p, String k, boolean v) {
        p.edit().putBoolean("p" + profile(p) + "_" + k, v).apply();
    }

    /** Przywraca domyślne ustawienia aktywnego profilu. */
    static void resetProfile(SharedPreferences p) {
        int id = profile(p);
        SharedPreferences.Editor e = p.edit();
        for (String k : INT_KEYS) e.remove("p" + id + "_" + k);
        for (String k : BOOL_KEYS) e.remove("p" + id + "_" + k);
        e.apply();
    }
}
