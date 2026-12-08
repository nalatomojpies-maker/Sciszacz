package pl.sciszacz;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

/** Język aplikacji: systemowy (domyślnie) albo wybrany ręcznie. */
final class Lang {
    static final String KEY = "language";

    /** Kody języków; "" = język systemu. */
    static final String[] CODES = {"", "pl", "en", "de", "zh", "hi", "es", "ar", "fr", "bn", "pt", "ur", "id"};
    /** Nazwy w danym języku (pierwsza pozycja pochodzi z tłumaczeń: „Systemowy”). */
    static final String[] NAMES = {null, "Polski", "English", "Deutsch", "中文", "हिन्दी", "Español", "العربية",
            "Français", "বাংলা", "Português", "اردو", "Bahasa Indonesia"};

    private static String cachedCode;
    private static Context cachedCtx;

    private Lang() {}

    static String code(Context c) {
        return c.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE).getString(KEY, "");
    }

    static void set(Context c, String code) {
        c.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE).edit().putString(KEY, code).apply();
        cachedCode = null;
        cachedCtx = null;
    }

    /** Kontekst z wybranym językiem (do attachBaseContext). */
    static Context wrap(Context base) {
        String code = code(base);
        if (code.isEmpty()) return base;
        Locale l = Locale.forLanguageTag(code);
        Locale.setDefault(l);
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.setLocale(l);
        cfg.setLayoutDirection(l);
        return base.createConfigurationContext(cfg);
    }

    /** Kontekst do pobierania tekstów, aktualny nawet po zmianie języka (np. w usłudze). */
    static synchronized Context ctx(Context any) {
        Context app = any.getApplicationContext() != null ? any.getApplicationContext() : any;
        String code = code(app);
        if (cachedCtx == null || !code.equals(cachedCode)) {
            cachedCode = code;
            cachedCtx = wrap(app);
        }
        return cachedCtx;
    }

    static String s(Context any, int id, Object... args) {
        return args.length == 0 ? ctx(any).getString(id) : ctx(any).getString(id, args);
    }
}
