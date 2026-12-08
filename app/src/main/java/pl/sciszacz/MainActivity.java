package pl.sciszacz;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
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

    private static final int REQ_START = 10, REQ_MIC = 11, REQ_NOTIF = 12;
    private static final String TAB = "ui_tab";
    static final String AUTHOR = "SP5EOE";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private Typeface condensed, mono;
    private float density;

    // szkielet
    private FrameLayout frame;
    private ScrollView scroll;
    private final LinearLayout[] tabPages = new LinearLayout[3];
    private final TextView[] tabButtons = new TextView[3];
    private View onboarding;

    // zakładka główna
    private PowerButton power;
    private LevelMeter meter;
    private TextView statusText, readout, chipMic, chipPhones, chipMusic, pauseBtn, restoreBtn;
    private LinearLayout quickRow;

    // zaawansowane
    private TextView batteryBtn, updateInfo, updateBtn, updateBanner;
    private Updater.Release pendingRelease;
    private boolean installing;

    // pierwsze uruchomienie
    private final List<Runnable> onboardingRefresh = new ArrayList<>();

    private final Map<String, List<Runnable>> sliderSync = new HashMap<>();

    // ================================================================ cykl życia

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.get(this);
        Theme.load(this, prefs.getInt(Prefs.COLOR_MODE, Theme.MODE_AUTO));
        density = getResources().getDisplayMetrics().density;
        condensed = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);

        applySystemBars();
        frame = new FrameLayout(this);
        frame.setFitsSystemWindows(true);
        frame.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Theme.GRAD_TOP, Theme.BG, Theme.BG, Theme.BG}));

        LinearLayout shell = vbox();
        frame.addView(shell, new FrameLayout.LayoutParams(-1, -1));
        shell.addView(buildHeader());
        shell.addView(buildTabBar(), lp(-1, -2, 14, 8, 14, 0));

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        LinearLayout pages = vbox();
        pages.setPadding(dp(14), dp(4), dp(14), dp(28));
        scroll.addView(pages);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        for (int i = 0; i < 3; i++) {
            tabPages[i] = vbox();
            pages.addView(tabPages[i]);
        }

        buildMainTab();
        buildAdvancedTab();
        buildInfoTab();
        selectTab(prefs.getInt(TAB, 0));

        setContentView(frame);
        applyWindowFlags();

        if (!prefs.getBoolean(Prefs.WELCOME_SHOWN, false)) {
            showOnboarding();
        } else {
            long last = prefs.getLong("last_update_check", 0);
            if (System.currentTimeMillis() - last > 6 * 3600_000L) checkUpdates(false);
            if (prefs.getBoolean(Prefs.AUTO_RESUME, true) && prefs.getBoolean(Prefs.WAS_RUNNING, false)
                    && !ListenService.running && hasMic()) {
                startListening();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (batteryBtn != null) batteryBtn.setVisibility(batteryExempt() ? View.GONE : View.VISIBLE);
        for (Runnable r : onboardingRefresh) r.run();
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
    }

    // ================================================================ szkielet

    private View buildHeader() {
        LinearLayout h = hbox();
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(14), dp(12), dp(14), 0);
        h.addView(logo(40), new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout t = vbox();
        t.setPadding(dp(10), 0, 0, 0);
        TextView title = label("BREAKDOWN", 22, Theme.TEXT);
        title.setTypeface(condensed);
        title.setLetterSpacing(0.28f);
        if (!Theme.light) title.setShadowLayer(dp(10), 0, 0, 0x99E53935);
        t.addView(title);
        TextView by = label("by " + AUTHOR, 10, Theme.TEXT_FAINT);
        by.setTypeface(condensed);
        by.setLetterSpacing(0.2f);
        t.addView(by);
        h.addView(t, new LinearLayout.LayoutParams(0, -2, 1));

        updateBanner = label("", 10, Theme.TEXT);
        updateBanner.setTypeface(condensed);
        updateBanner.setLetterSpacing(0.12f);
        updateBanner.setPadding(dp(10), dp(7), dp(10), dp(7));
        updateBanner.setBackground(plate(true, 6));
        updateBanner.setVisibility(View.GONE);
        updateBanner.setOnClickListener(v -> startUpdate());
        h.addView(updateBanner);
        return h;
    }

    private View buildTabBar() {
        LinearLayout bar = hbox();
        bar.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 10));
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        String[] names = {"GŁÓWNE", "ZAAWANS.", "INFO"};
        int[] icons = {R.drawable.ic_tab_main, R.drawable.ic_tab_adv, R.drawable.ic_tab_info};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = label(names[i], 12, Theme.TEXT_DIM);
            t.setTypeface(condensed);
            t.setLetterSpacing(0.16f);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(42));
            t.setCompoundDrawablePadding(dp(6));
            setIcon(t, icons[i], Theme.TEXT_DIM, 16);
            t.setOnClickListener(v -> selectTab(idx));
            tabButtons[i] = t;
            bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return bar;
    }

    private void selectTab(int idx) {
        if (idx < 0 || idx > 2) idx = 0;
        prefs.edit().putInt(TAB, idx).apply();
        int[] icons = {R.drawable.ic_tab_main, R.drawable.ic_tab_adv, R.drawable.ic_tab_info};
        for (int i = 0; i < 3; i++) {
            boolean sel = i == idx;
            tabPages[i].setVisibility(sel ? View.VISIBLE : View.GONE);
            tabButtons[i].setTextColor(sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            tabButtons[i].setBackground(sel
                    ? new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 8) : null);
            setIcon(tabButtons[i], icons[i], sel ? Theme.ACCENT_HOT : Theme.TEXT_DIM, 16);
        }
        if (scroll != null) scroll.scrollTo(0, 0);
    }

    // ================================================================ zakładka GŁÓWNE

    private void buildMainTab() {
        LinearLayout page = tabPages[0];
        page.removeAllViews();
        sliderSync.clear();

        page.addView(buildProfileRow(), lp(-1, -2, 0, 12, 0, 0));

        power = new PowerButton(this);
        power.setOnClickListener(v -> onToggle());
        page.addView(power, lp(-1, -2, 0, 4, 0, 0));

        statusText = label("", 13, Theme.TEXT_DIM);
        statusText.setGravity(Gravity.CENTER);
        statusText.setTypeface(condensed);
        statusText.setLetterSpacing(0.12f);
        page.addView(statusText);

        quickRow = hbox();
        pauseBtn = button("WSTRZYMAJ", R.drawable.ic_pause, false);
        pauseBtn.setOnClickListener(v -> ListenService.requestToggle(this));
        restoreBtn = button("PRZYWRÓĆ MUZYKĘ", R.drawable.ic_restore, true);
        restoreBtn.setOnClickListener(v -> startService(new Intent(this, ListenService.class)
                .setAction(ListenService.ACTION_RESTORE)));
        quickRow.addView(pauseBtn, weighted(0, 5));
        quickRow.addView(restoreBtn, weighted(5, 0));
        page.addView(quickRow, lp(-1, -2, 0, 10, 0, 0));

        LinearLayout chips = hbox();
        chips.setGravity(Gravity.CENTER);
        chipMic = chip(); chipPhones = chip(); chipMusic = chip();
        chips.addView(chipMic); chips.addView(chipPhones); chips.addView(chipMusic);
        page.addView(chips, lp(-1, -2, 0, 10, 0, 0));

        LinearLayout mon = card(page, "MONITOR");
        meter = new LevelMeter(this);
        mon.addView(meter, lp(-1, -2, 0, 6, 0, 0));
        readout = label("", 10, Theme.TEXT_DIM);
        readout.setTypeface(Typeface.MONOSPACE);
        mon.addView(readout);

        LinearLayout set = card(page, "USTAWIENIA · " + Prefs.activeName(prefs));
        addSlider(set, "Czułość", null, Prefs.THRESH_X10, 30, 300, 5, true,
                v -> Math.round((300 - v) * 100f / 270f) + "%");
        addSlider(set, "Czas reakcji", "Mniej = szybciej, więcej = mniej fałszywych alarmów.",
                Prefs.MIN_VOICE_MS, 40, 800, 20, false, v -> v + " ms");
        LinearLayout duckBox = vbox();
        addModeSelector(set, duckBox);
        set.addView(duckBox);
        addSlider(duckBox, "Ścisz do", null, Prefs.DUCK_PERCENT, 0, 80, 1, false,
                v -> v == 0 ? "cisza" : v + "%");
        addSlider(set, "Powrót po ciszy", null, Prefs.HOLD_MS, 500, 15000, 250, false,
                v -> String.format(Locale.US, "%.1f s", v / 1000f));
        addSlider(set, "Płynny powrót głośności", null, Prefs.FADE_MS, 0, 10000, 250, false,
                v -> v == 0 ? "od razu" : String.format(Locale.US, "%.1f s", v / 1000f));
        TextView more = hint("Więcej ustawień (filtr hałasów, wibracja, ekran, mikrofon) — zakładka ZAAWANS.");
        more.setGravity(Gravity.CENTER);
        set.addView(more, lp(-1, -2, 0, 14, 0, 0));
    }

    /** Rząd profili + „+” do dodania nowego. Przytrzymaj profil, by go edytować. */
    private View buildProfileRow() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = hbox();
        int active = Prefs.profile(prefs);
        for (int id : Prefs.profiles(prefs)) {
            boolean sel = id == active;
            TextView t = label(Prefs.profileName(prefs, id), 13, sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            t.setTypeface(condensed);
            t.setLetterSpacing(0.18f);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(40));
            t.setMinWidth(dp(84));
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setBackground(sel ? new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, Theme.ACCENT, 8)
                    : plate(false, 8));
            t.setOnClickListener(v -> switchProfile(id));
            t.setOnLongClickListener(v -> { profileMenu(id); return true; });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
            l.setMargins(0, 0, dp(8), 0);
            row.addView(t, l);
        }
        TextView add = label("", 13, Theme.TEXT);
        add.setGravity(Gravity.CENTER);
        add.setMinHeight(dp(40));
        add.setMinWidth(dp(44));
        add.setPadding(dp(12), 0, dp(12), 0);
        add.setBackground(plate(false, 8));
        setIcon(add, R.drawable.ic_plus, Theme.ACCENT_HOT, 18);
        add.setContentDescription("Dodaj profil");
        add.setOnClickListener(v -> askNewProfile());
        row.addView(add);
        hs.addView(row);
        return hs;
    }

    private void switchProfile(int id) {
        if (Prefs.profile(prefs) == id) return;
        Prefs.setActive(prefs, id);
        rebuildProfileViews();
    }

    private void rebuildProfileViews() {
        int y = scroll.getScrollY();
        buildMainTab();
        buildAdvancedTab();
        refresh();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void askNewProfile() {
        EditText in = nameInput("");
        dialog().setTitle("Nowy profil")
                .setMessage("Nowy profil zacznie od obecnych ustawień („" + Prefs.activeName(prefs)
                        + "”). Potem dopasujesz go do siebie — zmiany zapisują się same.")
                .setView(wrap(in))
                .setPositiveButton("Utwórz", (d, w) -> {
                    String n = cleanName(in.getText().toString());
                    if (n.isEmpty()) n = "PROFIL " + (Prefs.profiles(prefs).size() + 1);
                    Prefs.createFromCurrent(prefs, n);
                    rebuildProfileViews();
                    toast("Utworzono profil " + n);
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private void profileMenu(int id) {
        dialog().setTitle("Profil " + Prefs.profileName(prefs, id))
                .setItems(new String[]{"Zmień nazwę", "Usuń profil"}, (d, which) -> {
                    if (which == 0) askRename(id);
                    else askDelete(id);
                })
                .show();
    }

    private void askRename(int id) {
        EditText in = nameInput(Prefs.profileName(prefs, id));
        dialog().setTitle("Zmień nazwę")
                .setView(wrap(in))
                .setPositiveButton("Zapisz", (d, w) -> {
                    String n = cleanName(in.getText().toString());
                    if (!n.isEmpty()) {
                        Prefs.rename(prefs, id, n);
                        rebuildProfileViews();
                    }
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private void askDelete(int id) {
        if (Prefs.profiles(prefs).size() <= 1) {
            toast("Musi zostać przynajmniej jeden profil");
            return;
        }
        dialog().setTitle("Usunąć profil " + Prefs.profileName(prefs, id) + "?")
                .setMessage("Jego ustawienia zostaną skasowane.")
                .setPositiveButton("Usuń", (d, w) -> {
                    Prefs.delete(prefs, id);
                    rebuildProfileViews();
                })
                .setNegativeButton("Anuluj", null)
                .show();
    }

    private EditText nameInput(String value) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        e.setHint("np. SPOKÓJ, SIŁOWNIA, NOC");
        e.setText(value);
        e.setSelection(value.length());
        return e;
    }

    private View wrap(View v) {
        FrameLayout f = new FrameLayout(this);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(v);
        return f;
    }

    private static String cleanName(String s) {
        return s.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** Tryb reakcji: ŚCISZ / PAUZA / STOP. */
    private void addModeSelector(LinearLayout parent, View duckBox) {
        parent.addView(label("Gdy ktoś mówi", 13, Theme.TEXT), lp(-1, -2, 0, 18, 0, 6));
        String[] names = {"ŚCISZ", "PAUZA", "STOP"};
        LinearLayout seg = hbox();
        seg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        TextView[] items = new TextView[3];
        Runnable paint = () -> {
            int m = mode();
            for (int i = 0; i < 3; i++) {
                boolean sel = i == m;
                items[i].setTextColor(sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
                items[i].setBackground(sel
                        ? new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6) : null);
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
            seg.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        parent.addView(seg);
        parent.addView(hint("Ścisz — muzyka cichnie i płynnie wraca.  Pauza — utwór staje i sam rusza "
                + "po ciszy.  Stop — pauza, play włączasz ręcznie."));
        paint.run();
    }

    private int mode() {
        if (!Prefs.getBool(prefs, Prefs.PAUSE_MODE)) return 0;
        return Prefs.getBool(prefs, Prefs.PAUSE_HOLD) ? 2 : 1;
    }

    // ================================================================ zakładka ZAAWANSOWANE

    private void buildAdvancedTab() {
        LinearLayout page = tabPages[1];
        page.removeAllViews();
        String prof = Prefs.activeName(prefs);

        // ---- profil
        LinearLayout pc = card(page, "PROFIL · " + prof);
        pc.addView(hint("Ustawienia zapisują się automatycznie w aktywnym profilu. Profile przełączasz "
                + "na zakładce GŁÓWNE; przytrzymaj nazwę profilu, by ją zmienić lub usunąć."));
        LinearLayout r1 = hbox();
        TextView save = button("ZAPISZ JAKO NOWY", R.drawable.ic_save, false);
        save.setOnClickListener(v -> askNewProfile());
        TextView ren = button("ZMIEŃ NAZWĘ", R.drawable.ic_edit, false);
        ren.setOnClickListener(v -> askRename(Prefs.profile(prefs)));
        r1.addView(save, weighted(0, 5));
        r1.addView(ren, weighted(5, 0));
        pc.addView(r1, lp(-1, -2, 0, 12, 0, 0));
        LinearLayout r2 = hbox();
        TextView reset = button("DOMYŚLNE", R.drawable.ic_target, false);
        reset.setOnClickListener(v -> dialog().setTitle("Przywrócić domyślne?")
                .setMessage("Ustawienia profilu " + prof + " wrócą do wartości fabrycznych.")
                .setPositiveButton("Przywróć", (d, w) -> {
                    Prefs.resetProfile(prefs);
                    rebuildProfileViews();
                })
                .setNegativeButton("Anuluj", null).show());
        TextView del = button("USUŃ", R.drawable.ic_trash, false);
        del.setOnClickListener(v -> askDelete(Prefs.profile(prefs)));
        r2.addView(reset, weighted(0, 5));
        r2.addView(del, weighted(5, 0));
        pc.addView(r2, lp(-1, -2, 0, 10, 0, 0));

        // ---- detekcja
        LinearLayout d = card(page, "DETEKCJA · " + prof);
        addSlider(d, "Próg nad tłem", "To samo co czułość, w decybelach. Mniej = czulej.",
                Prefs.THRESH_X10, 30, 300, 5, false, v -> String.format(Locale.US, "%.1f dB", v / 10f));
        addProfileSwitch(d, "Filtruj nagłe hałasy",
                "Uderzenia, kaszel, kichnięcia, upadające rzeczy — ignorowane.", Prefs.IMPULSE_FILTER);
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
        TextView calib = button("KALIBRUJ TŁO", R.drawable.ic_target, false);
        calib.setOnClickListener(v -> {
            if (!ListenService.running) { toast("Najpierw włącz nasłuch"); return; }
            ListenService.recalibrate = true;
            toast("Bądź cicho przez 2 sekundy…");
        });
        d.addView(calib, lp(-1, -2, 0, 16, 0, 0));

        // ---- reakcja
        LinearLayout re = card(page, "REAKCJA · " + prof);
        addSlider(re, "Płynne ściszanie", "Jak szybko muzyka cichnie (tryb Ścisz).",
                Prefs.DUCK_FADE_MS, 0, 3000, 100, false,
                v -> v == 0 ? "od razu" : String.format(Locale.US, "%.1f s", v / 1000f));
        addProfileSwitch(re, "Wibracja, gdy ktoś woła", "Telefon zawibruje, nawet gdy nic nie gra.",
                Prefs.VIBRATE);

        // ---- mikrofon
        LinearLayout mic = card(page, "MIKROFON");
        addMicChooser(mic);
        addCommonSwitch(mic, "Tylko z podłączonymi słuchawkami",
                "Bez słuchawek muzyka z głośnika ściszałaby samą siebie.", Prefs.HEADPHONES_ONLY, true);

        // ---- ekran i system
        LinearLayout sys = card(page, "EKRAN I SYSTEM");
        addCommonSwitch(sys, "Wybudzaj ekran, gdy ktoś mówi",
                "Ekran zaświeci się na chwilę — zobaczysz powiadomienie z przyciskami.",
                Prefs.WAKE_SCREEN, false);
        addCommonSwitch(sys, "Nie wygaszaj ekranu",
                "Gdy aplikacja jest otwarta, ekran nie gaśnie (zużywa baterię).", Prefs.KEEP_SCREEN_ON, false);
        addCommonSwitch(sys, "Pokazuj na ekranie blokady",
                "Aplikacja otwiera się nad blokadą — przyciski bez odblokowywania.", Prefs.SHOW_ON_LOCK, false);
        addCommonSwitch(sys, "Pamiętaj włączony nasłuch",
                "Po otwarciu aplikacji nasłuch wróci, jeśli był włączony.", Prefs.AUTO_RESUME, true);
        batteryBtn = button("PRACA W TLE BEZ OGRANICZEŃ", R.drawable.ic_battery, false);
        batteryBtn.setOnClickListener(v -> askBatteryExemption());
        batteryBtn.setVisibility(batteryExempt() ? View.GONE : View.VISIBLE);
        sys.addView(batteryBtn, lp(-1, -2, 0, 16, 0, 0));

        // ---- wygląd
        LinearLayout look = card(page, "WYGLĄD");
        look.addView(label("Schemat kolorów", 13, Theme.TEXT), lp(-1, -2, 0, 10, 0, 6));
        LinearLayout seg = hbox();
        seg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        int cm = prefs.getInt(Prefs.COLOR_MODE, Theme.MODE_AUTO);
        for (int i = 0; i < 4; i++) {
            final int m = i;
            boolean sel = i == cm;
            TextView t = label(Theme.MODE_NAMES[i], 12, sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            t.setTypeface(condensed);
            t.setLetterSpacing(0.12f);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(40));
            if (sel) t.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
            t.setOnClickListener(v -> {
                if (prefs.getInt(Prefs.COLOR_MODE, Theme.MODE_AUTO) == m) return;
                prefs.edit().putInt(Prefs.COLOR_MODE, m).apply();
                recreate();
            });
            seg.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        look.addView(seg);
        look.addView(hint("AUTO dopasowuje się do motywu telefonu (jasny/ciemny)."));

        // ---- aktualizacje
        LinearLayout upd = card(page, "AKTUALIZACJE");
        updateInfo = label("Zainstalowana wersja " + Updater.installedName(this), 12, Theme.TEXT_DIM);
        upd.addView(updateInfo, lp(-1, -2, 0, 6, 0, 0));
        updateBtn = button(pendingRelease != null ? "ZAINSTALUJ 1." + pendingRelease.versionCode
                : "SPRAWDŹ AKTUALIZACJE", R.drawable.ic_update, pendingRelease != null);
        updateBtn.setOnClickListener(v -> {
            if (pendingRelease != null) startUpdate();
            else checkUpdates(true);
        });
        upd.addView(updateBtn, lp(-1, -2, 0, 12, 0, 0));
    }

    // ================================================================ zakładka INFO

    private void buildInfoTab() {
        LinearLayout page = tabPages[2];
        page.removeAllViews();

        LinearLayout a = card(page, "O APLIKACJI");
        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(logo(64), new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout tt = vbox();
        tt.setPadding(dp(12), 0, 0, 0);
        TextView name = label("BREAKDOWN", 20, Theme.TEXT);
        name.setTypeface(condensed);
        name.setLetterSpacing(0.25f);
        tt.addView(name);
        tt.addView(label("Wersja " + Updater.installedName(this), 12, Theme.TEXT_DIM));
        tt.addView(label("Autor: " + AUTHOR, 12, Theme.ACCENT_HOT));
        top.addView(tt);
        a.addView(top, lp(-1, -2, 0, 10, 0, 6));
        a.addView(body(purposeText()));

        LinearLayout how = card(page, "JAK ZACZĄĆ");
        how.addView(body("1. Podłącz słuchawki i włącz muzykę.\n"
                + "2. Stuknij START na zakładce GŁÓWNE.\n"
                + "3. Poproś kogoś, by coś powiedział — MONITOR pokaże poziom, a muzyka ucichnie.\n"
                + "4. Reaguje na byle co? Zmniejsz czułość. Nie słyszy mowy? Zwiększ.\n"
                + "5. Zapisz ustawienia jako profil (np. PRACA, DOM, SPOKÓJ) i przełączaj jednym stuknięciem."));

        LinearLayout perm = card(page, "Z CZEGO KORZYSTA · PRYWATNOŚĆ");
        perm.addView(body(permissionsText()));
        TextView again = button("EKRAN POWITALNY I ZGODY", R.drawable.ic_tab_info, false);
        again.setOnClickListener(v -> showOnboarding());
        perm.addView(again, lp(-1, -2, 0, 14, 0, 0));

        LinearLayout lic = card(page, "LICENCJA");
        lic.addView(body(LICENSE_SHORT));
        TextView full = label(LICENSE_MIT, 10, Theme.TEXT_FAINT);
        full.setTypeface(Typeface.MONOSPACE);
        full.setVisibility(View.GONE);
        TextView showFull = button("PEŁNY TEKST LICENCJI MIT", R.drawable.ic_tab_info, false);
        showFull.setOnClickListener(v -> full.setVisibility(
                full.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        lic.addView(showFull, lp(-1, -2, 0, 12, 0, 8));
        lic.addView(full);
    }

    private static String purposeText() {
        return "Breakdown ścisza albo pauzuje muzykę w słuchawkach, gdy ktoś do Ciebie mówi — "
                + "w pracy, w domu (np. gdy woła dziecko), w drodze. Mikrofon telefonu (albo słuchawek "
                + "przewodowych) nasłuchuje otoczenia; gdy wykryje głos, muzyka cichnie, a po chwili "
                + "ciszy płynnie wraca. Działa w tle, także przy zgaszonym ekranie.";
    }

    private static String permissionsText() {
        return "• MIKROFON (wymagany) — do wykrywania głosu. Dźwięk jest analizowany na bieżąco wyłącznie "
                + "na telefonie: nic nie jest nagrywane, zapisywane ani wysyłane.\n"
                + "• POWIADOMIENIA — stałe powiadomienie „Breakdown nasłuchuje” z przyciskami "
                + "Wstrzymaj / Przywróć muzykę / Wyłącz, także na ekranie blokady. Android wymaga go "
                + "do pracy w tle z mikrofonem.\n"
                + "• PRACA W TLE BEZ OGRANICZEŃ (zalecane) — żeby system nie usypiał nasłuchu.\n"
                + "• STEROWANIE GŁOŚNOŚCIĄ I ODTWARZANIEM — ściszanie, pauza i wznawianie muzyki.\n"
                + "• WIBRACJA i WYBUDZANIE EKRANU — tylko jeśli je włączysz.\n"
                + "• INTERNET — wyłącznie do sprawdzania aktualizacji na GitHubie "
                + "(github.com/" + Updater.REPO + "). Żadnych reklam, analityki ani kont.\n"
                + "• INSTALOWANIE APLIKACJI — tylko do instalowania aktualizacji Breakdown; system "
                + "zapyta o zgodę przy pierwszej aktualizacji.\n"
                + "Zielona kropka w rogu ekranu oznacza, że mikrofon jest używany — to normalne.";
    }

    static final String LICENSE_SHORT = "Breakdown © 2026 " + AUTHOR + ". Licencja MIT: możesz używać, "
            + "kopiować, modyfikować i rozpowszechniać program, także komercyjnie, pod warunkiem "
            + "zachowania informacji o autorze i licencji. Program jest dostarczany „tak jak jest”, "
            + "bez żadnej gwarancji. Aplikacja nie używa bibliotek zewnętrznych — tylko Android SDK.\n"
            + "Kod źródłowy: github.com/" + Updater.REPO;

    static final String LICENSE_MIT = "MIT License\n\nCopyright (c) 2026 " + AUTHOR + "\n\n"
            + "Permission is hereby granted, free of charge, to any person obtaining a copy of this "
            + "software and associated documentation files (the \"Software\"), to deal in the Software "
            + "without restriction, including without limitation the rights to use, copy, modify, merge, "
            + "publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons "
            + "to whom the Software is furnished to do so, subject to the following conditions:\n\n"
            + "The above copyright notice and this permission notice shall be included in all copies or "
            + "substantial portions of the Software.\n\n"
            + "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, "
            + "INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR "
            + "PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE "
            + "FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR "
            + "OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER "
            + "DEALINGS IN THE SOFTWARE.";

    // ================================================================ pierwsze uruchomienie

    private void showOnboarding() {
        if (onboarding != null) frame.removeView(onboarding);
        onboardingRefresh.clear();

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Theme.BG);
        sv.setClickable(true);
        LinearLayout c = vbox();
        c.setPadding(dp(20), dp(24), dp(20), dp(28));
        sv.addView(c);

        LinearLayout head = vbox();
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.addView(logo(88), new LinearLayout.LayoutParams(dp(88), dp(88)));
        TextView t = label("BREAKDOWN", 28, Theme.TEXT);
        t.setTypeface(condensed);
        t.setLetterSpacing(0.3f);
        if (!Theme.light) t.setShadowLayer(dp(12), 0, 0, 0xAAE53935);
        head.addView(t, lp(-2, -2, 0, 10, 0, 0));
        TextView by = label("by " + AUTHOR, 11, Theme.ACCENT_HOT);
        by.setTypeface(condensed);
        by.setLetterSpacing(0.25f);
        head.addView(by);
        c.addView(head, lp(-1, -2, 0, 0, 0, 4));

        LinearLayout what = card(c, "DO CZEGO SŁUŻY");
        what.addView(body(purposeText()));

        LinearLayout perms = card(c, "ZGODY — USTAWMY TO RAZ");
        perms.addView(hint("Mikrofon jest analizowany tylko na telefonie — nic nie jest nagrywane "
                + "ani wysyłane. Szczegóły w zakładce INFO."));
        addPermRow(perms, "Mikrofon", "Wymagane — bez tego aplikacja nie usłyszy głosu.",
                this::hasMic, () -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC));
        if (Build.VERSION.SDK_INT >= 33) {
            addPermRow(perms, "Powiadomienia",
                    "Zalecane — przyciski Wstrzymaj / Wyłącz, także na ekranie blokady.",
                    this::hasNotif,
                    () -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF));
        }
        addPermRow(perms, "Praca w tle bez ograniczeń",
                "Zalecane — Samsung nie będzie usypiał nasłuchu.", this::batteryExempt, this::askBatteryExemption);
        perms.addView(hint("Aktualizacje: przy pierwszej aktualizacji system zapyta o zgodę na "
                + "instalowanie — wystarczy ją potwierdzić."), lp(-1, -2, 0, 12, 0, 0));

        LinearLayout lic = card(c, "LICENCJA");
        lic.addView(body(LICENSE_SHORT));

        TextView go = button("ZACZYNAMY", R.drawable.ic_power, true);
        go.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        go.setMinHeight(dp(54));
        go.setOnClickListener(v -> {
            prefs.edit().putBoolean(Prefs.WELCOME_SHOWN, true).apply();
            frame.removeView(onboarding);
            onboarding = null;
            onboardingRefresh.clear();
            selectTab(0);
            if (!hasMic()) toast("Bez zgody na mikrofon nasłuch nie ruszy — zezwolisz przy pierwszym START.");
        });
        c.addView(go, lp(-1, -2, 0, 22, 0, 0));

        onboarding = sv;
        frame.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        for (Runnable r : onboardingRefresh) r.run();
    }

    private interface Check { boolean ok(); }

    private void addPermRow(LinearLayout parent, String name, String desc, Check check, Runnable ask) {
        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout txt = vbox();
        txt.addView(label(name, 14, Theme.TEXT));
        txt.addView(hint(desc));
        row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = label("", 11, Theme.TEXT);
        b.setTypeface(condensed);
        b.setLetterSpacing(0.12f);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(40));
        b.setMinWidth(dp(96));
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setOnClickListener(v -> { if (!check.ok()) ask.run(); });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        bl.setMargins(dp(10), 0, 0, 0);
        row.addView(b, bl);
        parent.addView(row, lp(-1, -2, 0, 16, 0, 0));
        onboardingRefresh.add(() -> {
            boolean ok = check.ok();
            b.setText(ok ? "✓ GOTOWE" : "ZEZWÓL");
            b.setTextColor(ok ? Theme.OK : Theme.SEL_TEXT);
            b.setBackground(ok ? new Plate(density, Theme.CHIP_BG, Theme.CHIP_BG, Theme.OK_STROKE, 0, 6)
                    : plate(true, 6));
        });
    }

    private boolean hasMic() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasNotif() {
        return Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean batteryExempt() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    // ================================================================ kontrolki

    private interface Fmt { String of(int v); }

    /** Suwak z przyciskami −/+; invert = w prawo maleje zapisana wartość (np. czułość). */
    private void addSlider(LinearLayout parent, String name, String hint, String key,
                           int min, int max, int step, boolean invert, Fmt fmt) {
        LinearLayout head = hbox();
        head.setGravity(Gravity.BOTTOM);
        head.addView(label(name, 13, Theme.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        TextView val = label("", 13, Theme.ACCENT_HOT);
        val.setTypeface(mono);
        head.addView(val);
        parent.addView(head, lp(-1, -2, 0, 16, 0, 0));
        if (hint != null) parent.addView(hint(hint));

        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = stepBtn("−");
        SeekBar s = new SeekBar(this);
        s.setMax((max - min) / step);
        s.setProgressTintList(ColorStateList.valueOf(Theme.ACCENT));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(Theme.TRACK));
        s.setThumb(thumb());
        s.setSplitTrack(false);
        TextView plus = stepBtn("+");
        row.addView(minus);
        row.addView(s, new LinearLayout.LayoutParams(0, dp(40), 1));
        row.addView(plus);
        parent.addView(row, lp(-1, -2, 0, 4, 0, 0));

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
        final List<Runnable> g = group;

        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int v = invert ? max - p * step : min + p * step;
                val.setText(fmt.of(v));
                if (Prefs.getInt(prefs, key) != v) {
                    Prefs.putInt(prefs, key, v);
                    for (Runnable r : new ArrayList<>(g)) if (r != sync) r.run();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });
        minus.setOnClickListener(v -> s.setProgress(Math.max(0, s.getProgress() - 1)));
        plus.setOnClickListener(v -> s.setProgress(Math.min(s.getMax(), s.getProgress() + 1)));
    }

    private Drawable thumb() {
        GradientDrawable t = new GradientDrawable();
        t.setShape(GradientDrawable.RECTANGLE);
        t.setCornerRadius(dp(3));
        t.setColor(Theme.ACCENT_HOT);
        t.setStroke(dp(2), Theme.light ? 0xFFFFFFFF : 0xFF1A0607);
        t.setSize(dp(14), dp(24));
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

    private Switch makeSwitch(LinearLayout parent, String name, String hint) {
        Switch sw = new Switch(this);
        sw.setText(name);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sw.setTextColor(Theme.TEXT);
        sw.setMinHeight(dp(44));
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{Theme.ACCENT_HOT, Theme.TEXT_DIM}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{Theme.METER_FILL_MID, Theme.TRACK}));
        parent.addView(sw, lp(-1, -2, 0, 10, 0, 0));
        if (hint != null) parent.addView(hint(hint));
        return sw;
    }

    private void addMicChooser(LinearLayout parent) {
        parent.addView(label("Który mikrofon słucha", 13, Theme.TEXT), lp(-1, -2, 0, 10, 0, 2));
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
                new int[]{Theme.ACCENT_HOT, Theme.TEXT_FAINT}));
        return r;
    }

    // ================================================================ pomocnicze widoki

    private ImageView logo(int sizeDp) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.logo_mark);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        final float rad = dp(Math.max(6, sizeDp / 6));
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad);
            }
        });
        iv.setClipToOutline(true);
        iv.setContentDescription("Logo Breakdown");
        return iv;
    }

    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout c = vbox();
        c.setBackground(new Plate(density, Theme.CARD_TOP, Theme.CARD, Theme.CARD_STROKE,
                Theme.light ? 0 : 0x66E53935, 14));
        c.setPadding(dp(16), dp(14), dp(16), dp(18));
        LinearLayout head = hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        View mark = new View(this);
        mark.setBackgroundColor(Theme.ACCENT);
        head.addView(mark, new LinearLayout.LayoutParams(dp(3), dp(13)));
        TextView t = label(title, 12, Theme.TEXT);
        t.setTypeface(condensed);
        t.setLetterSpacing(0.22f);
        t.setPadding(dp(8), 0, 0, 0);
        head.addView(t);
        c.addView(head);
        parent.addView(c, lp(-1, -2, 0, 14, 0, 0));
        return c;
    }

    private TextView body(String s) {
        TextView t = label(s, 12, Theme.TEXT_DIM);
        t.setLineSpacing(0, 1.18f);
        t.setPadding(0, dp(8), 0, 0);
        return t;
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
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
        l.setMargins(dp(3), 0, dp(3), 0);
        t.setLayoutParams(l);
        return t;
    }

    private void setChip(TextView t, String text, boolean ok) {
        if (!text.contentEquals(t.getText())) t.setText(text);
        t.setTextColor(ok ? Theme.OK : Theme.TEXT_DIM);
        Object tag = t.getTag();
        if (!(tag instanceof Boolean) || (Boolean) tag != ok) {
            t.setTag(ok);
            t.setBackground(new Plate(density, Theme.CHIP_BG, Theme.CHIP_BG,
                    ok ? Theme.OK_STROKE : Theme.CARD_STROKE, 0, 5));
        }
    }

    private Plate plate(boolean accent, int cutDp) {
        return accent
                ? new Plate(density, Theme.SEL_BG, Theme.light ? Theme.SEL_BG : 0xFF240A0C,
                        Theme.ACCENT, Theme.ACCENT_HOT, cutDp)
                : new Plate(density, Theme.CTRL, Theme.light ? Theme.CTRL : Theme.BG,
                        Theme.CTRL_STROKE, 0, cutDp);
    }

    private TextView button(String text, int icon, boolean accent) {
        TextView b = label(text, 12, accent ? Theme.SEL_TEXT : Theme.TEXT);
        b.setTypeface(condensed);
        b.setLetterSpacing(0.16f);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(46));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(plate(accent, 10));
        b.setClickable(true);
        b.setCompoundDrawablePadding(dp(8));
        if (icon != 0) setIcon(b, icon, accent ? Theme.ACCENT_HOT : Theme.ACCENT, 18);
        return b;
    }

    private void setIcon(TextView t, int res, int color, int sizeDp) {
        Drawable d = getDrawable(res);
        if (d == null) return;
        d = d.mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(sizeDp), dp(sizeDp));
        t.setCompoundDrawablesRelative(d, null, null, null);
    }

    private TextView stepBtn(String s) {
        TextView b = label(s, 18, Theme.TEXT);
        b.setGravity(Gravity.CENTER);
        b.setBackground(plate(false, 6));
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

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private LinearLayout.LayoutParams weighted(int leftDp, int rightDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(leftDp), 0, dp(rightDp), 0);
        return p;
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, Theme.light
                ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ================================================================ okno

    @SuppressWarnings("deprecation")
    private void applySystemBars() {
        getWindow().setStatusBarColor(Theme.BG);
        getWindow().setNavigationBarColor(Theme.BG);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(Theme.light ? mask : 0, mask);
            }
        } else {
            int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(Theme.light ? f : 0);
        }
    }

    @SuppressWarnings("deprecation")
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

    // ================================================================ start / stop

    private void onToggle() {
        if (ListenService.running) {
            startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_STOP));
            return;
        }
        List<String> need = new ArrayList<>();
        if (!hasMic()) need.add(Manifest.permission.RECORD_AUDIO);
        if (!hasNotif()) need.add(Manifest.permission.POST_NOTIFICATIONS);
        if (need.isEmpty()) startListening();
        else requestPermissions(need.toArray(new String[0]), REQ_START);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        for (Runnable r : onboardingRefresh) r.run();
        if (code == REQ_START) {
            if (hasMic()) startListening();
            else toast("Bez dostępu do mikrofonu aplikacja nie zadziała");
        } else if (code == REQ_MIC && !hasMic()) {
            toast("Jeśli okno zgody się nie pojawia: Ustawienia → Aplikacje → Breakdown → Uprawnienia");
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
            updateBanner.setText("AKTUALIZACJA 1." + newer.versionCode);
            updateBanner.setVisibility(View.VISIBLE);
            updateBtn.setText("ZAINSTALUJ 1." + newer.versionCode);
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
                updateBanner.setText("POBIERANIE " + percent + "%");
                updateBtn.setText("POBIERANIE… " + percent + "%");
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

    private boolean lastPaused;

    private void refresh() {
        if (power == null) return;
        boolean on = ListenService.running;
        boolean paused = on && ListenService.listenPaused;
        boolean voice = on && !paused && ListenService.voiceNow;
        power.set(on, voice, paused);
        meter.set(on, ListenService.levelDb, ListenService.floorDb, ListenService.triggerDb, voice);

        String err = ListenService.error;
        String st;
        if (!on) st = err != null ? err : "Wyłączony";
        else if (ListenService.calibrating) st = "Kalibracja tła…";
        else st = ListenService.status;
        statusText.setText(st == null ? "" : st.toUpperCase(Locale.ROOT));
        statusText.setTextColor(on && ListenService.ducked ? Theme.ACCENT_HOT
                : (!on && err != null ? Theme.ACCENT : Theme.TEXT_DIM));

        quickRow.setVisibility(on ? View.VISIBLE : View.GONE);
        if (paused != lastPaused || pauseBtn.getTag() == null) {
            lastPaused = paused;
            pauseBtn.setTag(Boolean.TRUE);
            pauseBtn.setText(paused ? "WZNÓW" : "WSTRZYMAJ");
            setIcon(pauseBtn, paused ? R.drawable.ic_play : R.drawable.ic_pause, Theme.ACCENT, 18);
        }
        restoreBtn.setVisibility(on && ListenService.ducked && !paused ? View.VISIBLE : View.INVISIBLE);

        if (on) {
            boolean rejected = System.currentTimeMillis() - ListenService.lastRejectMs < 1200;
            readout.setText(String.format(Locale.US,
                    "poziom %5.1f  tło %5.1f  próg %5.1f dB  głos %.2f%s",
                    ListenService.levelDb, ListenService.floorDb, ListenService.triggerDb,
                    ListenService.voicing, rejected ? "\n✕ odfiltrowano hałas" : ""));
            setChip(chipMic, ListenService.usingHeadsetMic ? "MIC: SŁUCHAWKI" : "MIC: TELEFON", true);
            setChip(chipPhones, ListenService.headphonesOn ? "SŁUCHAWKI ✓" : "BRAK SŁUCHAWEK",
                    ListenService.headphonesOn);
            setChip(chipMusic, ListenService.musicOn ? "MUZYKA GRA" : "CISZA", ListenService.musicOn);
        } else {
            readout.setText("szara kreska = tło, czerwona = próg reakcji");
            setChip(chipMic, "MIC", false);
            setChip(chipPhones, "SŁUCHAWKI", false);
            setChip(chipMusic, "MUZYKA", false);
        }
    }
}
