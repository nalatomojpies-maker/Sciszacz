package pl.sciszacz;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 10;
    private static final String ADV_OPEN = "ui_advanced_open";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private Typeface condensed, mono;

    private PowerButton power;
    private LevelMeter meter;
    private TextView statusText, readout, chipMic, chipPhones, chipMusic, batteryBtn;
    private TextView pauseBtn, restoreBtn;
    private LinearLayout quickRow;
    private final TextView[] profileTabs = new TextView[2];
    private LinearLayout basicHolder, advTuningHolder, advanced;
    private TextView advToggle;
    private TextView updateBanner, updateInfo, updateBtn;
    private Updater.Release pendingRelease;
    private boolean installing;
    private final Map<String, List<Runnable>> sliderSync = new HashMap<>();

    // ================================================================ ekran

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.get(this);
        condensed = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF22070A, 0xFF0E0A0B, Theme.BG, Theme.BG});
        scroll.setBackground(bg);
        LinearLayout root = vbox();
        root.setPadding(dp(18), dp(18), dp(18), dp(32));
        scroll.addView(root);

        // ---- nagłówek
        TextView title = label("BREAKDOWN", 32, Theme.TEXT);
        title.setTypeface(condensed);
        title.setLetterSpacing(0.32f);
        title.setShadowLayer(dp(12), 0, 0, 0xAAE53935);
        root.addView(title);
        View blood = new View(this);
        blood.setBackground(rounded(Theme.ACCENT, Theme.ACCENT, 2));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(56), dp(3));
        bl.setMargins(0, dp(4), 0, dp(6));
        root.addView(blood, bl);
        TextView sub = label("MUZYKA MILKNIE, GDY KTOŚ DO CIEBIE MÓWI", 10, Theme.TEXT_DIM);
        sub.setTypeface(condensed);
        sub.setLetterSpacing(0.14f);
        root.addView(sub);

        updateBanner = button("", true);
        updateBanner.setVisibility(View.GONE);
        updateBanner.setOnClickListener(v -> startUpdate());
        root.addView(updateBanner, margins(0, 14, 0, 0));

        // ---- profile
        LinearLayout tabs = hbox();
        tabs.setBackground(rounded(0xCC111114, Theme.CARD_STROKE, 14));
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < 2; i++) {
            final int prof = i;
            TextView t = label(Prefs.PROFILE_NAMES[i], 14, Theme.TEXT_DIM);
            t.setTypeface(condensed);
            t.setLetterSpacing(0.25f);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(44));
            t.setOnClickListener(v -> selectProfile(prof));
            profileTabs[i] = t;
            tabs.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        root.addView(tabs, margins(0, 16, 0, 0));

        // ---- przycisk + status
        power = new PowerButton(this);
        power.setOnClickListener(v -> onToggle());
        root.addView(power, margins(0, 10, 0, 0));

        statusText = label("", 14, Theme.TEXT);
        statusText.setGravity(Gravity.CENTER);
        statusText.setTypeface(condensed);
        statusText.setLetterSpacing(0.12f);
        root.addView(statusText);

        // ---- szybkie przyciski (widoczne, gdy nasłuch działa)
        quickRow = hbox();
        pauseBtn = button("WSTRZYMAJ", false);
        pauseBtn.setOnClickListener(v -> ListenService.requestToggle(this));
        restoreBtn = button("PRZYWRÓĆ MUZYKĘ", true);
        restoreBtn.setOnClickListener(v -> startService(new Intent(this, ListenService.class)
                .setAction(ListenService.ACTION_RESTORE)));
        LinearLayout.LayoutParams qa = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        qa.setMargins(0, 0, dp(5), 0);
        LinearLayout.LayoutParams qb = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        qb.setMargins(dp(5), 0, 0, 0);
        quickRow.addView(pauseBtn, qa);
        quickRow.addView(restoreBtn, qb);
        root.addView(quickRow, margins(0, 12, 0, 0));

        LinearLayout chips = hbox();
        chips.setGravity(Gravity.CENTER);
        chipMic = chip(); chipPhones = chip(); chipMusic = chip();
        chips.addView(chipMic); chips.addView(chipPhones); chips.addView(chipMusic);
        root.addView(chips, margins(0, 10, 0, 0));

        // ---- monitor
        LinearLayout mon = card(root, "MONITOR");
        meter = new LevelMeter(this);
        mon.addView(meter, margins(0, 6, 0, 0));
        readout = label("", 11, Theme.TEXT_DIM);
        readout.setTypeface(Typeface.MONOSPACE);
        mon.addView(readout, margins(0, 2, 0, 0));
        mon.addView(hint("Szara kreska to tło, czerwona to próg. Mowa ma ją przekraczać, cisza — nie."));
        TextView calib = button("KALIBRUJ TŁO", false);
        calib.setOnClickListener(v -> {
            if (!ListenService.running) { toast("Najpierw włącz nasłuch"); return; }
            ListenService.recalibrate = true;
            toast("Bądź cicho przez 2 sekundy…");
        });
        mon.addView(calib, margins(0, 12, 0, 0));

        // ---- ustawienia podstawowe (profilowe)
        basicHolder = vbox();
        root.addView(basicHolder);

        // ---- zaawansowane (zwijane)
        advToggle = button("", false);
        advToggle.setOnClickListener(v -> setAdvanced(advanced.getVisibility() != View.VISIBLE));
        root.addView(advToggle, margins(0, 16, 0, 0));

        advanced = vbox();
        root.addView(advanced);
        advTuningHolder = vbox();
        advanced.addView(advTuningHolder);

        LinearLayout sys = card(advanced, "MIKROFON I SYSTEM");
        addMicChooser(sys);
        addCommonSwitch(sys, "Tylko z podłączonymi słuchawkami",
                "Bez słuchawek muzyka z głośnika ściszałaby samą siebie.",
                Prefs.HEADPHONES_ONLY, true);
        addCommonSwitch(sys, "Wybudzaj ekran, gdy ktoś mówi",
                "Ekran zaświeci się na chwilę — zobaczysz powiadomienie z przyciskami.",
                Prefs.WAKE_SCREEN, false);
        addCommonSwitch(sys, "Nie wygaszaj ekranu",
                "Gdy aplikacja jest otwarta, ekran nie gaśnie i się nie blokuje (zużywa baterię).",
                Prefs.KEEP_SCREEN_ON, false);
        addCommonSwitch(sys, "Pokazuj na ekranie blokady",
                "Aplikacja otwiera się nad blokadą — przyciski bez odblokowywania telefonu.",
                Prefs.SHOW_ON_LOCK, false);
        addCommonSwitch(sys, "Pamiętaj włączony nasłuch",
                "Po otwarciu aplikacji nasłuch wróci, jeśli był włączony.",
                Prefs.AUTO_RESUME, true);
        batteryBtn = button("POZWÓL DZIAŁAĆ W TLE BEZ OGRANICZEŃ", false);
        batteryBtn.setOnClickListener(v -> askBatteryExemption());
        sys.addView(batteryBtn, margins(0, 14, 0, 0));

        LinearLayout upd = card(advanced, "AKTUALIZACJE");
        updateInfo = label("Zainstalowana wersja " + Updater.installedName(this), 12, Theme.TEXT_DIM);
        upd.addView(updateInfo, margins(0, 6, 0, 0));
        updateBtn = button("SPRAWDŹ AKTUALIZACJE", false);
        updateBtn.setOnClickListener(v -> {
            if (pendingRelease != null) startUpdate();
            else checkUpdates(true);
        });
        upd.addView(updateBtn, margins(0, 12, 0, 0));

        TextView foot = hint("Działa w tle — możesz zgasić ekran i używać innych aplikacji. "
                + "Dopóki w powiadomieniach widać „Breakdown nasłuchuje”, wszystko działa.");
        foot.setGravity(Gravity.CENTER);
        root.addView(foot, margins(8, 20, 8, 0));

        setContentView(scroll);
        applyWindowFlags();
        buildProfileSections();
        updateProfileTabs();
        setAdvanced(prefs.getBoolean(ADV_OPEN, false));

        long last = prefs.getLong("last_update_check", 0);
        if (System.currentTimeMillis() - last > 6 * 3600_000L) checkUpdates(false);

        if (prefs.getBoolean(Prefs.AUTO_RESUME, true) && prefs.getBoolean(Prefs.WAS_RUNNING, false)
                && !ListenService.running
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening();
        }
    }

    private String profName() {
        return Prefs.PROFILE_NAMES[Prefs.profile(prefs)];
    }

    /** Sekcje zależne od profilu: podstawowe i zaawansowana detekcja. */
    private void buildProfileSections() {
        basicHolder.removeAllViews();
        advTuningHolder.removeAllViews();
        sliderSync.clear();

        // ---- podstawowe
        LinearLayout b = card(basicHolder, "USTAWIENIA · " + profName());

        // Czułość = odwrócony próg: 3,0 dB (max czułość) .. 30,0 dB (min)
        addSlider(b, "Czułość", null, Prefs.THRESH_X10, 30, 300, 5, true,
                v -> Math.round((300 - v) * 100f / 270f) + "%");

        addSlider(b, "Czas reakcji", "Ile głosu musi usłyszeć, zanim zareaguje. Mniej = szybciej, "
                + "więcej = mniej fałszywych alarmów.",
                Prefs.MIN_VOICE_MS, 40, 800, 20, false, v -> v + " ms");

        LinearLayout duckBox = vbox();
        addModeSelector(b, duckBox);
        b.addView(duckBox);
        addSlider(duckBox, "Ścisz do", null, Prefs.DUCK_PERCENT, 0, 80, 1, false,
                v -> v == 0 ? "cisza" : v + "%");
        addSlider(duckBox, "Płynne ściszanie", "Jak szybko muzyka cichnie.",
                Prefs.DUCK_FADE_MS, 0, 3000, 100, false,
                v -> v == 0 ? "od razu" : String.format(Locale.US, "%.1f s", v / 1000f));
        duckBox.setVisibility(Prefs.getBool(prefs, Prefs.PAUSE_MODE) ? View.GONE : View.VISIBLE);

        addSlider(b, "Powrót po ciszy", null, Prefs.HOLD_MS, 500, 15000, 250, false,
                v -> String.format(Locale.US, "%.1f s", v / 1000f));
        addSlider(b, "Płynny powrót głośności", null, Prefs.FADE_MS, 0, 10000, 250, false,
                v -> v == 0 ? "od razu" : String.format(Locale.US, "%.1f s", v / 1000f));
        addProfileSwitch(b, "Filtruj nagłe hałasy",
                "Uderzenia, kaszel, kichnięcia, upadające rzeczy — ignorowane.", Prefs.IMPULSE_FILTER);
        addProfileSwitch(b, "Wibracja, gdy ktoś woła",
                "Telefon zawibruje, nawet gdy nic nie gra.", Prefs.VIBRATE);

        // ---- zaawansowana detekcja
        LinearLayout d = card(advTuningHolder, "DETEKCJA · " + profName());
        addSlider(d, "Próg nad tłem", "To samo co czułość, w decybelach. Mniej = czulej.",
                Prefs.THRESH_X10, 30, 300, 5, false, v -> String.format(Locale.US, "%.1f dB", v / 10f));
        addSlider(d, "Siła filtra hałasów", "Wyżej = mniej fałszywych alarmów, ale szept może umknąć.",
                Prefs.FILTER_STRENGTH, 1, 10, 1, false, v -> v + "/10");
        addSlider(d, "Bramka ciszy", "W cichym pokoju tło liczy się co najmniej od tej wartości.",
                Prefs.GATE_DB, -80, -30, 1, false, v -> v + " dB");
        addSlider(d, "Adaptacja do tła", "Jak szybko przyzwyczaja się do stałego hałasu.",
                Prefs.FLOOR_SPEED, 1, 10, 1, false, v -> v + "/10");
        addSlider(d, "Filtr — dolna granica", "Wycina buczenie, kroki, bas.",
                Prefs.LOW_CUT, 100, 800, 50, false, v -> v + " Hz");
        addSlider(d, "Filtr — górna granica", "Wyżej = lepiej słychać wysokie głosy (dzieci).",
                Prefs.HIGH_CUT, 2000, 6000, 100, false, v -> v + " Hz");

        TextView reset = button("PRZYWRÓĆ DOMYŚLNE · " + profName(), false);
        reset.setOnClickListener(v -> {
            Prefs.resetProfile(prefs);
            buildProfileSections();
            toast("Przywrócono ustawienia domyślne");
        });
        advTuningHolder.addView(reset, margins(0, 14, 0, 0));
    }

    /** Tryb reakcji: ŚCISZ / PAUZA / PAUZA NA STAŁE. */
    private void addModeSelector(LinearLayout parent, View duckBox) {
        parent.addView(label("Gdy ktoś mówi", 13, Theme.TEXT), margins(0, 18, 0, 6));
        String[] names = {"ŚCISZ", "PAUZA", "STOP"};
        LinearLayout seg = hbox();
        seg.setBackground(rounded(0xFF0F0F12, Theme.CARD_STROKE, 12));
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        TextView[] items = new TextView[3];
        Runnable paint = () -> {
            int m = mode();
            for (int i = 0; i < 3; i++) {
                boolean sel = i == m;
                items[i].setTextColor(sel ? 0xFFFFFFFF : Theme.TEXT_DIM);
                items[i].setBackground(sel ? rounded(0xFF3A1214, Theme.ACCENT, 10) : null);
            }
            duckBox.setVisibility(m == 0 ? View.VISIBLE : View.GONE);
        };
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = label(names[i], 13, Theme.TEXT_DIM);
            t.setTypeface(condensed);
            t.setLetterSpacing(0.18f);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(40));
            t.setOnClickListener(v -> {
                Prefs.putBool(prefs, Prefs.PAUSE_MODE, idx > 0);
                Prefs.putBool(prefs, Prefs.PAUSE_HOLD, idx == 2);
                paint.run();
            });
            items[i] = t;
            seg.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        parent.addView(seg);
        parent.addView(hint("Ścisz — muzyka cichnie i płynnie wraca.  Pauza — utwór staje i sam rusza po "
                + "ciszy.  Stop — pauza, a play włączasz ręcznie."));
        paint.run();
    }

    private int mode() {
        if (!Prefs.getBool(prefs, Prefs.PAUSE_MODE)) return 0;
        return Prefs.getBool(prefs, Prefs.PAUSE_HOLD) ? 2 : 1;
    }

    private void setAdvanced(boolean open) {
        advanced.setVisibility(open ? View.VISIBLE : View.GONE);
        advToggle.setText(open ? "ZAAWANSOWANE  ▴" : "ZAAWANSOWANE  ▾");
        prefs.edit().putBoolean(ADV_OPEN, open).apply();
    }

    private void selectProfile(int prof) {
        if (Prefs.profile(prefs) == prof) return;
        prefs.edit().putInt(Prefs.ACTIVE_PROFILE, prof).apply();
        updateProfileTabs();
        buildProfileSections();
    }

    private void updateProfileTabs() {
        int cur = Prefs.profile(prefs);
        for (int i = 0; i < 2; i++) {
            boolean sel = i == cur;
            profileTabs[i].setTextColor(sel ? 0xFFFFFFFF : Theme.TEXT_DIM);
            profileTabs[i].setBackground(sel ? rounded(0xFF3A1214, Theme.ACCENT, 11) : null);
        }
    }

    // ================================================================ kontrolki

    private interface Fmt { String of(int v); }

    /** Suwak z przyciskami −/+ do precyzyjnego ustawiania; invert = w prawo maleje wartość. */
    private void addSlider(LinearLayout parent, String name, String hint, String key,
                           int min, int max, int step, boolean invert, Fmt fmt) {
        LinearLayout head = hbox();
        head.setGravity(Gravity.BOTTOM);
        TextView n = label(name, 13, Theme.TEXT);
        head.addView(n, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView val = label("", 14, Theme.ACCENT_HOT);
        val.setTypeface(mono);
        head.addView(val);
        parent.addView(head, margins(0, 18, 0, 0));
        if (hint != null) parent.addView(hint(hint));

        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = stepBtn("−");
        SeekBar s = new SeekBar(this);
        s.setMax((max - min) / step);
        s.setProgressTintList(ColorStateList.valueOf(Theme.ACCENT));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF3A3A42));
        s.setThumb(thumb());
        s.setSplitTrack(false);
        s.setMinimumHeight(dp(40));
        TextView plus = stepBtn("+");
        row.addView(minus);
        row.addView(s, new LinearLayout.LayoutParams(0, dp(40), 1));
        row.addView(plus);
        parent.addView(row, margins(0, 4, 0, 0));

        int v0 = Math.max(min, Math.min(max, Prefs.getInt(prefs, key)));
        s.setProgress(invert ? (max - v0) / step : (v0 - min) / step);
        val.setText(fmt.of(v0));

        Runnable sync = () -> {
            int cur = Math.max(min, Math.min(max, Prefs.getInt(prefs, key)));
            int p = invert ? (max - cur) / step : (cur - min) / step;
            if (s.getProgress() != p) s.setProgress(p);
        };
        List<Runnable> group = sliderSync.get(key);
        if (group == null) { group = new ArrayList<>(); sliderSync.put(key, group); }
        group.add(sync);

        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int v = invert ? max - p * step : min + p * step;
                val.setText(fmt.of(v));
                if (Prefs.getInt(prefs, key) != v) {
                    Prefs.putInt(prefs, key, v);
                    for (Runnable r : sliderSync.get(key)) if (r != sync) r.run();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });
        minus.setOnClickListener(v -> s.setProgress(Math.max(0, s.getProgress() - 1)));
        plus.setOnClickListener(v -> s.setProgress(Math.min(s.getMax(), s.getProgress() + 1)));
    }

    private GradientDrawable thumb() {
        GradientDrawable t = new GradientDrawable();
        t.setShape(GradientDrawable.OVAL);
        t.setColor(Theme.ACCENT_HOT);
        t.setStroke(dp(3), 0xFF1A0607);
        t.setSize(dp(22), dp(22));
        return t;
    }

    private void addProfileSwitch(LinearLayout parent, String name, String hint, String key) {
        Switch sw = makeSwitch(parent, name, hint);
        sw.setChecked(Prefs.getBool(prefs, key));
        sw.setOnCheckedChangeListener((b, c) -> Prefs.putBool(prefs, key, c));
    }

    private void addCommonSwitch(LinearLayout parent, String name, String hint, String key, boolean def) {
        Switch sw = makeSwitch(parent, name, hint);
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setOnCheckedChangeListener((b, c) -> {
            prefs.edit().putBoolean(key, c).apply();
            applyWindowFlags();
        });
    }

    /** Ekran zawsze włączony / widoczność nad ekranem blokady. */
    private void applyWindowFlags() {
        if (prefs.getBoolean(Prefs.KEEP_SCREEN_ON, false)) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        boolean lock = prefs.getBoolean(Prefs.SHOW_ON_LOCK, false);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(lock);
        } else if (lock) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        }
    }

    private Switch makeSwitch(LinearLayout parent, String name, String hint) {
        Switch sw = new Switch(this);
        sw.setText(name);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sw.setTextColor(Theme.TEXT);
        sw.setMinHeight(dp(44));
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{Theme.ACCENT_HOT, 0xFF8A8F98}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{0xFF7A2020, 0xFF3A3A42}));
        parent.addView(sw, margins(0, 12, 0, 0));
        if (hint != null) parent.addView(hint(hint));
        return sw;
    }

    private void addMicChooser(LinearLayout parent) {
        parent.addView(label("Który mikrofon słucha", 13, Theme.TEXT), margins(0, 8, 0, 2));
        RadioGroup g = new RadioGroup(this);
        RadioButton phone = radio("Mikrofon telefonu");
        RadioButton headset = radio("Mikrofon słuchawek (przewodowe / USB-C)");
        g.addView(phone);
        g.addView(headset);
        boolean useHeadset = prefs.getInt(Prefs.MIC_SOURCE, Prefs.MIC_PHONE) == Prefs.MIC_HEADSET;
        g.check(useHeadset ? headset.getId() : phone.getId());
        g.setOnCheckedChangeListener((grp, id) -> prefs.edit().putInt(Prefs.MIC_SOURCE,
                id == headset.getId() ? Prefs.MIC_HEADSET : Prefs.MIC_PHONE).apply());
        parent.addView(g);
        parent.addView(hint("Mikrofon słuchawek Bluetooth nie jest obsługiwany (przełącza je w tryb "
                + "rozmowy i psuje dźwięk). Bez mikrofonu w słuchawkach używany jest mikrofon telefonu."));
    }

    private RadioButton radio(String text) {
        RadioButton r = new RadioButton(this);
        r.setId(View.generateViewId());
        r.setText(text);
        r.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        r.setTextColor(Theme.TEXT);
        r.setMinHeight(dp(44));
        r.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{Theme.ACCENT_HOT, 0xFF6E737C}));
        return r;
    }

    // ================================================================ pomocnicze widoki

    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout c = vbox();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1A1418, Theme.CARD});
        g.setCornerRadius(dp(18));
        g.setStroke(Math.max(1, dp(1)), Theme.CARD_STROKE);
        c.setBackground(g);
        c.setPadding(dp(16), dp(14), dp(16), dp(18));
        LinearLayout head = hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(this);
        dot.setBackground(rounded(Theme.ACCENT, Theme.ACCENT, 2));
        head.addView(dot, new LinearLayout.LayoutParams(dp(3), dp(14)));
        TextView t = label(title, 12, Theme.TEXT);
        t.setTypeface(condensed);
        t.setLetterSpacing(0.24f);
        t.setPadding(dp(8), 0, 0, 0);
        head.addView(t);
        c.addView(head);
        parent.addView(c, margins(0, 16, 0, 0));
        return c;
    }

    private TextView hint(String s) {
        TextView t = label(s, 11, Theme.TEXT_FAINT);
        t.setLineSpacing(0, 1.1f);
        t.setPadding(0, dp(2), 0, 0);
        return t;
    }

    private TextView chip() {
        TextView t = label("", 10, Theme.TEXT_DIM);
        t.setTypeface(condensed);
        t.setLetterSpacing(0.12f);
        t.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), 0, dp(3), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private void setChip(TextView t, String text, boolean ok) {
        t.setText(text);
        t.setTextColor(ok ? Theme.OK : Theme.TEXT_DIM);
        t.setBackground(rounded(0xCC111114, ok ? 0xFF24513A : Theme.CARD_STROKE, 20));
    }

    private TextView button(String text, boolean accent) {
        TextView b = label(text, 12, Theme.TEXT);
        b.setTypeface(condensed);
        b.setLetterSpacing(0.18f);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(46));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(accent ? rounded(0xFF3A1214, Theme.ACCENT, 12)
                : rounded(0xFF17171C, 0xFF34343C, 12));
        b.setClickable(true);
        return b;
    }

    private TextView stepBtn(String s) {
        TextView b = label(s, 18, Theme.TEXT);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(0xFF17171C, 0xFF34343C, 10));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(38)));
        b.setClickable(true);
        return b;
    }

    private TextView label(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout hbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }

    private LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ================================================================ start / stop

    private void onToggle() {
        if (ListenService.running) {
            startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_STOP));
            return;
        }
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (need.isEmpty()) startListening();
        else requestPermissions(need.toArray(new String[0]), REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_PERMS) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening();
        } else {
            toast("Bez dostępu do mikrofonu aplikacja nie zadziała");
        }
    }

    private void startListening() {
        ListenService.error = null;
        ListenService.status = "Uruchamianie";
        try {
            startForegroundService(new Intent(this, ListenService.class));
        } catch (RuntimeException e) {
            ListenService.error = "Nie udało się uruchomić nasłuchu";
        }
    }

    private void askBatteryExemption() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    // ================================================================ aktualizacje

    private void checkUpdates(boolean manual) {
        if (manual) updateBtn.setText("SPRAWDZAM…");
        Updater.check(this, (newer, error) -> {
            if (isFinishing()) return;
            if (error != null) {
                updateBtn.setText("SPRAWDŹ AKTUALIZACJE");
                if (manual) toast(error);
                return;
            }
            if (newer == null) {
                updateBtn.setText("SPRAWDŹ AKTUALIZACJE");
                updateInfo.setText("Wersja " + Updater.installedName(this) + " — masz najnowszą");
                return;
            }
            pendingRelease = newer;
            String txt = "NOWA WERSJA 1." + newer.versionCode + " — ZAINSTALUJ";
            updateBanner.setText(txt);
            updateBanner.setVisibility(View.VISIBLE);
            updateBtn.setText(txt);
            updateInfo.setText("Zainstalowana " + Updater.installedName(this)
                    + ", dostępna 1." + newer.versionCode);
        });
    }

    private void startUpdate() {
        if (pendingRelease == null || installing) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            toast("Zezwól aplikacji Breakdown na instalowanie aktualizacji i wróć");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        installing = true;
        Updater.install(this, pendingRelease, new Updater.ProgressCallback() {
            @Override public void progress(int percent) {
                String t = "POBIERANIE… " + percent + "%";
                updateBanner.setText(t);
                updateBtn.setText(t);
            }
            @Override public void done(String error) {
                installing = false;
                String t = error != null ? "SPRÓBUJ PONOWNIE" : "POTWIERDŹ INSTALACJĘ";
                if (error != null) toast(error);
                updateBanner.setText(t);
                updateBtn.setText(t);
            }
        });
    }

    // ================================================================ odświeżanie

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            ui.postDelayed(this, 60);
        }
    };

    private void refresh() {
        boolean on = ListenService.running;
        boolean voice = on && ListenService.voiceNow;
        power.set(on, voice);
        meter.set(on, ListenService.levelDb, ListenService.floorDb, ListenService.triggerDb, voice);

        String err = ListenService.error;
        String st;
        if (!on) st = err != null ? err : "Wyłączony";
        else if (ListenService.calibrating) st = "Kalibracja tła…";
        else st = ListenService.status;
        statusText.setText(st == null ? "" : st.toUpperCase(Locale.ROOT));
        statusText.setTextColor(ListenService.ducked && on ? Theme.ACCENT_HOT
                : (!on && err != null ? Theme.ACCENT : Theme.TEXT_DIM));

        quickRow.setVisibility(on ? View.VISIBLE : View.GONE);
        pauseBtn.setText(ListenService.listenPaused ? "WZNÓW NASŁUCH" : "WSTRZYMAJ");
        restoreBtn.setVisibility(on && ListenService.ducked && !ListenService.listenPaused
                ? View.VISIBLE : View.INVISIBLE);

        if (on) {
            boolean rejected = System.currentTimeMillis() - ListenService.lastRejectMs < 1200;
            readout.setText(String.format(Locale.US,
                    "poziom %6.1f dB  tło %6.1f  próg %6.1f\ngłos %4.2f%s",
                    ListenService.levelDb, ListenService.floorDb, ListenService.triggerDb,
                    ListenService.voicing, rejected ? "   ✕ odfiltrowano hałas" : ""));
            setChip(chipMic, ListenService.usingHeadsetMic ? "MIC: SŁUCHAWKI" : "MIC: TELEFON", true);
            setChip(chipPhones, ListenService.headphonesOn ? "SŁUCHAWKI ✓" : "BRAK SŁUCHAWEK",
                    ListenService.headphonesOn);
            setChip(chipMusic, ListenService.musicOn ? "MUZYKA GRA" : "CISZA", ListenService.musicOn);
        } else {
            readout.setText("włącz nasłuch, żeby zobaczyć poziomy");
            setChip(chipMic, "MIC", false);
            setChip(chipPhones, "SŁUCHAWKI", false);
            setChip(chipMusic, "MUZYKA", false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        PowerManager pm = getSystemService(PowerManager.class);
        boolean exempt = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        batteryBtn.setVisibility(exempt ? View.GONE : View.VISIBLE);
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
    }
}
