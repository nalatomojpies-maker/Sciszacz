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
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 10;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private Typeface condensed;

    private PowerButton power;
    private LevelMeter meter;
    private TextView statusText, readout, chipMic, chipPhones, chipMusic, batteryBtn;
    private final TextView[] profileTabs = new TextView[2];
    private LinearLayout tuning; // sekcje zależne od profilu
    private TextView updateBanner, updateInfo, updateBtn;
    private Updater.Release pendingRelease;
    private boolean installing;

    // ================================================================ budowa ekranu

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.get(this);
        condensed = Typeface.create("sans-serif-condensed", Typeface.BOLD);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(Theme.BG);
        LinearLayout root = vbox();
        root.setPadding(dp(16), dp(14), dp(16), dp(28));
        scroll.addView(root);

        // ---- nagłówek
        TextView title = label("BREAKDOWN", 26, Theme.TEXT);
        title.setTypeface(condensed);
        title.setLetterSpacing(0.25f);
        root.addView(title);
        TextView sub = label("MUZYKA SIĘ ŁAMIE, GDY KTOŚ DO CIEBIE MÓWI", 10, Theme.TEXT_DIM);
        sub.setLetterSpacing(0.12f);
        root.addView(sub);

        // ---- baner aktualizacji (ukryty, dopóki nie ma nowej wersji)
        updateBanner = button("");
        updateBanner.setBackground(rounded(0xFF3A1214, Theme.ACCENT, 10));
        updateBanner.setVisibility(View.GONE);
        updateBanner.setOnClickListener(v -> startUpdate());
        root.addView(updateBanner, margins(0, 12, 0, 0));

        // ---- profile
        LinearLayout tabs = hbox();
        tabs.setBackground(rounded(0xFF111114, Theme.CARD_STROKE, 12));
        tabs.setPadding(dp(3), dp(3), dp(3), dp(3));
        for (int i = 0; i < 2; i++) {
            final int prof = i;
            TextView t = label(Prefs.PROFILE_NAMES[i], 12, Theme.TEXT_DIM);
            t.setTypeface(condensed);
            t.setLetterSpacing(0.2f);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(8), 0, dp(8));
            t.setOnClickListener(v -> selectProfile(prof));
            profileTabs[i] = t;
            tabs.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        root.addView(tabs, margins(0, 14, 0, 0));

        // ---- przycisk i status
        power = new PowerButton(this);
        power.setOnClickListener(v -> onToggle());
        root.addView(power, margins(0, 8, 0, 0));

        statusText = label("", 13, Theme.TEXT);
        statusText.setGravity(Gravity.CENTER);
        statusText.setTypeface(condensed);
        statusText.setLetterSpacing(0.08f);
        root.addView(statusText);

        LinearLayout chips = hbox();
        chips.setGravity(Gravity.CENTER);
        chipMic = chip(); chipPhones = chip(); chipMusic = chip();
        chips.addView(chipMic); chips.addView(chipPhones); chips.addView(chipMusic);
        root.addView(chips, margins(0, 8, 0, 4));

        // ---- monitor
        LinearLayout mon = card(root, "MONITOR");
        meter = new LevelMeter(this);
        mon.addView(meter);
        readout = label("", 11, Theme.TEXT_DIM);
        readout.setTypeface(Typeface.MONOSPACE);
        mon.addView(readout, margins(0, 2, 0, 0));
        TextView legend = label("szara kreska = tło · czerwona = próg reakcji. "
                + "Mowa powinna przekraczać czerwoną, cisza i szum — nie.", 10, Theme.TEXT_FAINT);
        mon.addView(legend, margins(0, 4, 0, 0));
        TextView calib = button("KALIBRUJ TŁO (2 s ciszy)");
        calib.setOnClickListener(v -> {
            if (!ListenService.running) {
                toast("Najpierw włącz nasłuch");
                return;
            }
            ListenService.recalibrate = true;
            toast("Kalibracja… bądź cicho przez 2 sekundy");
        });
        mon.addView(calib, margins(0, 10, 0, 0));

        // ---- sekcje profilu
        tuning = vbox();
        root.addView(tuning);
        buildTuning();

        // ---- mikrofon i system (wspólne)
        LinearLayout sys = card(root, "MIKROFON I SYSTEM");
        addMicChooser(sys);
        addCommonSwitch(sys, "Działaj tylko z podłączonymi słuchawkami",
                "Bez słuchawek muzyka z głośnika ściszałaby samą siebie.",
                Prefs.HEADPHONES_ONLY, true);
        addCommonSwitch(sys, "Pamiętaj, że nasłuch był włączony",
                "Po otwarciu aplikacji nasłuch włączy się sam, jeśli był włączony.",
                Prefs.AUTO_RESUME, true);
        batteryBtn = button("POZWÓL DZIAŁAĆ W TLE BEZ OGRANICZEŃ");
        batteryBtn.setOnClickListener(v -> askBatteryExemption());
        sys.addView(batteryBtn, margins(0, 12, 0, 0));

        // ---- aktualizacje
        LinearLayout upd = card(root, "AKTUALIZACJE");
        updateInfo = label("Zainstalowana wersja " + Updater.installedName(this), 12, Theme.TEXT_DIM);
        upd.addView(updateInfo, margins(0, 4, 0, 0));
        updateBtn = button("SPRAWDŹ AKTUALIZACJE");
        updateBtn.setOnClickListener(v -> {
            if (pendingRelease != null) startUpdate();
            else checkUpdates(true);
        });
        upd.addView(updateBtn, margins(0, 10, 0, 0));

        // ---- stopka
        TextView tips = label("Działa w tle: możesz zgasić ekran i używać innych aplikacji. "
                + "Póki w powiadomieniach widać „Breakdown nasłuchuje”, wszystko działa. "
                + "Zielona kropka w rogu ekranu oznacza używany mikrofon — to normalne.",
                10, Theme.TEXT_FAINT);
        root.addView(tips, margins(2, 16, 2, 0));

        setContentView(scroll);
        updateProfileTabs();

        // Automatyczne sprawdzanie aktualizacji co najwyżej raz na 6 godzin.
        long last = prefs.getLong("last_update_check", 0);
        if (System.currentTimeMillis() - last > 6 * 3600_000L) checkUpdates(false);

        // Wznów nasłuch, jeśli był włączony.
        if (prefs.getBoolean(Prefs.AUTO_RESUME, true) && prefs.getBoolean(Prefs.WAS_RUNNING, false)
                && !ListenService.running
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening();
        }
    }

    private void buildTuning() {
        tuning.removeAllViews();

        LinearLayout det = card(tuning, "DETEKCJA · " + Prefs.PROFILE_NAMES[Prefs.profile(prefs)]);
        addSlider(det, "Próg nad tłem", "Mniej = czulej. Ile głośniejszy od tła musi być dźwięk.",
                Prefs.THRESH_X10, 30, 300, 5, v -> String.format(Locale.US, "%.1f dB", v / 10f));
        addSlider(det, "Minimalny czas głosu", "Krótsze dźwięki (stuknięcia, trzaski) są ignorowane.",
                Prefs.MIN_VOICE_MS, 40, 800, 20, v -> v + " ms");
        addSlider(det, "Bramka ciszy", "W bardzo cichym miejscu tło liczy się co najmniej od tej wartości.",
                Prefs.GATE_DB, -80, -30, 1, v -> v + " dB");
        addSlider(det, "Adaptacja do tła", "Jak szybko aplikacja przyzwyczaja się do stałego hałasu.",
                Prefs.FLOOR_SPEED, 1, 10, 1, v -> v + " / 10");
        addProfileSwitch(det, "Filtruj nagłe hałasy",
                "Ignoruje uderzenia, kaszel, kichnięcia, upadające przedmioty — reaguje tylko na głos.",
                Prefs.IMPULSE_FILTER);
        addSlider(det, "Siła filtra hałasów", "Wyżej = mniej fałszywych alarmów, ale cichszy "
                + "lub szepczący głos może zostać pominięty.",
                Prefs.FILTER_STRENGTH, 1, 10, 1, v -> v + " / 10");
        addSlider(det, "Filtr: dolna granica", "Wycina buczenie, kroki, bas z otoczenia.",
                Prefs.LOW_CUT, 100, 800, 50, v -> v + " Hz");
        addSlider(det, "Filtr: górna granica", "Wyżej = lepiej słyszy wysokie głosy, np. dzieci.",
                Prefs.HIGH_CUT, 2000, 6000, 100, v -> v + " Hz");

        LinearLayout re = card(tuning, "REAKCJA · " + Prefs.PROFILE_NAMES[Prefs.profile(prefs)]);
        addSlider(re, "Ścisz do", null, Prefs.DUCK_PERCENT, 0, 80, 1,
                v -> v == 0 ? "cisza" : v + " %");
        addSlider(re, "Powrót po ciszy", "Ile czasu bez głosu, zanim muzyka wróci.",
                Prefs.HOLD_MS, 500, 15000, 250, v -> String.format(Locale.US, "%.2f s", v / 1000f));
        addSlider(re, "Płynny powrót", "Przez ile sekund głośność narasta do poprzedniej (także po pauzie).",
                Prefs.FADE_MS, 0, 10000, 250, v -> v == 0 ? "od razu" : String.format(Locale.US, "%.1f s", v / 1000f));
        addProfileSwitch(re, "Pauzuj zamiast ściszać", "Zatrzymuje utwór i wznawia go po rozmowie.",
                Prefs.PAUSE_MODE);
        addProfileSwitch(re, "Pauza na stałe", "Działa z pauzą: po rozmowie muzyka nie wraca sama — "
                + "włączasz play ręcznie (głośność zostaje taka jak przed pauzą).", Prefs.PAUSE_HOLD);
        addProfileSwitch(re, "Wibracja, gdy ktoś woła", "Telefon zawibruje, nawet gdy nic nie gra.",
                Prefs.VIBRATE);

        TextView reset = button("PRZYWRÓĆ DOMYŚLNE DLA PROFILU " + Prefs.PROFILE_NAMES[Prefs.profile(prefs)]);
        reset.setOnClickListener(v -> {
            Prefs.resetProfile(prefs);
            buildTuning();
            toast("Przywrócono ustawienia domyślne");
        });
        tuning.addView(reset, margins(0, 12, 0, 0));
    }

    private void selectProfile(int prof) {
        if (Prefs.profile(prefs) == prof) return;
        prefs.edit().putInt(Prefs.ACTIVE_PROFILE, prof).apply();
        updateProfileTabs();
        buildTuning();
    }

    private void updateProfileTabs() {
        int cur = Prefs.profile(prefs);
        for (int i = 0; i < 2; i++) {
            boolean sel = i == cur;
            profileTabs[i].setTextColor(sel ? 0xFFFFFFFF : Theme.TEXT_DIM);
            profileTabs[i].setBackground(sel ? rounded(0xFF3A1214, Theme.ACCENT, 10) : null);
        }
    }

    // ================================================================ kontrolki

    private interface Fmt { String of(int v); }

    private void addSlider(LinearLayout parent, String name, String hint, String key,
                           int min, int max, int step, Fmt fmt) {
        LinearLayout head = hbox();
        TextView n = label(name, 13, Theme.TEXT);
        head.addView(n, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView val = label("", 13, Theme.ACCENT_HOT);
        val.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        head.addView(val);
        parent.addView(head, margins(0, 12, 0, 0));
        if (hint != null) parent.addView(label(hint, 10, Theme.TEXT_FAINT));

        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = stepBtn("−");
        SeekBar s = new SeekBar(this);
        s.setMax((max - min) / step);
        s.setProgressTintList(ColorStateList.valueOf(Theme.ACCENT));
        s.setThumbTintList(ColorStateList.valueOf(Theme.ACCENT_HOT));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF3A3A42));
        TextView plus = stepBtn("+");
        row.addView(minus);
        row.addView(s, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        row.addView(plus);
        parent.addView(row, margins(0, 2, 0, 0));

        int v0 = Math.max(min, Math.min(max, Prefs.getInt(prefs, key)));
        s.setProgress((v0 - min) / step);
        val.setText(fmt.of(v0));

        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int v = min + p * step;
                val.setText(fmt.of(v));
                Prefs.putInt(prefs, key, v);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });
        minus.setOnClickListener(v -> s.setProgress(Math.max(0, s.getProgress() - 1)));
        plus.setOnClickListener(v -> s.setProgress(Math.min(s.getMax(), s.getProgress() + 1)));
    }

    private void addProfileSwitch(LinearLayout parent, String name, String hint, String key) {
        Switch sw = makeSwitch(parent, name, hint);
        sw.setChecked(Prefs.getBool(prefs, key));
        sw.setOnCheckedChangeListener((b, c) -> Prefs.putBool(prefs, key, c));
    }

    private void addCommonSwitch(LinearLayout parent, String name, String hint, String key, boolean def) {
        Switch sw = makeSwitch(parent, name, hint);
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setOnCheckedChangeListener((b, c) -> prefs.edit().putBoolean(key, c).apply());
    }

    private Switch makeSwitch(LinearLayout parent, String name, String hint) {
        Switch sw = new Switch(this);
        sw.setText(name);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sw.setTextColor(Theme.TEXT);
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{Theme.ACCENT_HOT, 0xFF8A8F98}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{0xFF7A2020, 0xFF3A3A42}));
        parent.addView(sw, margins(0, 14, 0, 0));
        if (hint != null) parent.addView(label(hint, 10, Theme.TEXT_FAINT));
        return sw;
    }

    private void addMicChooser(LinearLayout parent) {
        parent.addView(label("Który mikrofon słucha", 13, Theme.TEXT), margins(0, 4, 0, 0));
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
        parent.addView(label("Mikrofon słuchawek Bluetooth nie jest obsługiwany — przełącza je w tryb "
                + "rozmowy i muzyka gra wtedy dużo gorzej. Gdy słuchawki nie mają mikrofonu, "
                + "aplikacja sama użyje mikrofonu telefonu.", 10, Theme.TEXT_FAINT));
    }

    private RadioButton radio(String text) {
        RadioButton r = new RadioButton(this);
        r.setId(View.generateViewId());
        r.setText(text);
        r.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        r.setTextColor(Theme.TEXT);
        r.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{Theme.ACCENT_HOT, 0xFF6E737C}));
        return r;
    }

    // ================================================================ pomocnicze widoki

    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout c = vbox();
        c.setBackground(rounded(Theme.CARD, Theme.CARD_STROKE, 16));
        c.setPadding(dp(14), dp(12), dp(14), dp(14));
        TextView t = label(title, 11, Theme.ACCENT);
        t.setTypeface(condensed);
        t.setLetterSpacing(0.22f);
        c.addView(t);
        parent.addView(c, margins(0, 14, 0, 0));
        return c;
    }

    private TextView chip() {
        TextView t = label("", 10, Theme.TEXT_DIM);
        t.setTypeface(condensed);
        t.setLetterSpacing(0.1f);
        t.setPadding(dp(9), dp(4), dp(9), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), 0, dp(3), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private void setChip(TextView t, String text, boolean ok) {
        t.setText(text);
        t.setTextColor(ok ? Theme.OK : Theme.TEXT_DIM);
        t.setBackground(rounded(0xFF111114, ok ? 0xFF24513A : Theme.CARD_STROKE, 20));
    }

    private TextView button(String text) {
        TextView b = label(text, 11, Theme.TEXT);
        b.setTypeface(condensed);
        b.setLetterSpacing(0.15f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(11), dp(12), dp(11));
        b.setBackground(rounded(0xFF1C1C22, 0xFF3A3A42, 10));
        b.setClickable(true);
        return b;
    }

    private TextView stepBtn(String s) {
        TextView b = label(s, 16, Theme.TEXT);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(0xFF1C1C22, 0xFF3A3A42, 8));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(30)));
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

    // ================================================================ aktualizacje

    private void checkUpdates(boolean manual) {
        if (manual) {
            updateBtn.setText("SPRAWDZAM…");
        }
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
            String txt = "NOWA WERSJA (" + newer.versionCode + ") — ZAINSTALUJ";
            updateBanner.setText(txt);
            updateBanner.setVisibility(View.VISIBLE);
            updateBtn.setText(txt);
            updateInfo.setText("Zainstalowana wersja " + Updater.installedName(this)
                    + ", dostępna kompilacja " + newer.versionCode);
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
                if (error != null) {
                    toast(error);
                    updateBanner.setText("SPRÓBUJ PONOWNIE");
                    updateBtn.setText("SPRÓBUJ PONOWNIE");
                } else {
                    updateBanner.setText("POTWIERDŹ INSTALACJĘ");
                    updateBtn.setText("POTWIERDŹ INSTALACJĘ");
                }
            }
        });
    }

    private void askBatteryExemption() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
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
                : (!on && err != null ? Theme.ACCENT : Theme.TEXT));

        if (on) {
            boolean rejected = System.currentTimeMillis() - ListenService.lastRejectMs < 1200;
            readout.setText(String.format(Locale.US,
                    "poziom %6.1f dB   tło %6.1f   próg %6.1f\ngłos (dźwięczność) %4.2f%s",
                    ListenService.levelDb, ListenService.floorDb, ListenService.triggerDb,
                    ListenService.voicing, rejected ? "   ✕ odfiltrowano hałas" : ""));
            setChip(chipMic, ListenService.usingHeadsetMic ? "MIC: SŁUCHAWKI" : "MIC: TELEFON", true);
            setChip(chipPhones, ListenService.headphonesOn ? "SŁUCHAWKI ✓" : "BRAK SŁUCHAWEK",
                    ListenService.headphonesOn);
            setChip(chipMusic, ListenService.musicOn ? "MUZYKA GRA" : "CISZA", ListenService.musicOn);
        } else {
            readout.setText("włącz nasłuch, aby zobaczyć poziomy");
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
