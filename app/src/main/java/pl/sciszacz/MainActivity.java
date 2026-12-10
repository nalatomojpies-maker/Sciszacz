package pl.sciszacz;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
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
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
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

    private static final int REQ_START = 10, REQ_MIC = 11, REQ_NOTIF = 12, REQ_EXPORT = 20, REQ_IMPORT = 21;
    private static final String TAB = "ui_tab";
    static final String AUTHOR = "SP5EOE";
    static final String SOURCE = "github.com/" + Updater.REPO;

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
    private PopupWindow helpPopup;

    // zakładka główna
    private PowerButton power;
    private Switch testSwitch;
    private LinearLayout replayBox;
    private int replayShown = -1;

    private final java.util.Map<Long, SeekBar> replayBars = new java.util.HashMap<>();

    /** Wiersze powtórek: [graj/pauza] [opis albo pasek postępu] [kosz]. Najnowsze na górze. */
    private void fillReplays() {
        replayBox.removeAllViews();
        replayBars.clear();
        long[][] list = Replay.list();
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("HH:mm", Locale.getDefault());
        for (int i = 0; i < list.length; i++) {
            final long time = list[i][0];
            boolean first = i == 0;
            boolean loaded = Replay.curTime == time;
            boolean rec = Replay.recording(time);
            int h = dp(first ? 35 : 31);             // o 1/3 niżej niż wcześniej
            LinearLayout row = hbox();
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(first ? new Plate(density, Theme.SEL_BG, Theme.blend(Theme.SEL_BG, Theme.BG, 0.4f),
                    Theme.ACCENT, 0, 8) : plate(false, 8));
            row.setPadding(dp(4), 0, dp(4), 0);

            ImageView pp = new ImageView(this);
            Drawable d = getDrawable(loaded && !Replay.paused ? R.drawable.ic_pause : R.drawable.ic_play);
            if (d != null) { d = d.mutate(); d.setTint(Theme.ACCENT_HOT); }
            pp.setImageDrawable(d);
            pp.setPadding(dp(7), dp(7), dp(7), dp(7));
            pp.setContentDescription(t(R.string.act_replay));
            pp.setOnClickListener(v -> Replay.toggle(this, time));
            if (rec) { pp.setAlpha(0.35f); pp.setEnabled(false); }   // jeszcze się nagrywa
            row.addView(pp, new LinearLayout.LayoutParams(h, h));

            // środek: opis nad paskiem postępu (pasek zawsze — można przewinąć przed i w trakcie odtwarzania)
            LinearLayout mid = vbox();
            String txt = rec ? "●  " + t(R.string.replay_recording)
                    : (first ? t(R.string.btn_replay_short) + "  ·  " : "")
                    + df.format(new java.util.Date(time)) + "  ·  " + Replay.lengthSec(time) + " s";
            TextView tx = label(txt, first ? 8 : 7, first ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            tx.setTypeface(condensed);
            tx.setLetterSpacing(0.08f);
            tx.setSingleLine(true);
            tx.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tx.setPadding(dp(16), 0, 0, 0);
            tx.setIncludeFontPadding(false);
            mid.addView(tx);
            if (!rec) {
                SeekBar sb = new SeekBar(this);
                sb.setMax(1000);
                sb.setProgress(Math.round((loaded ? Replay.progress() : Replay.startAt(time)) * 1000));
                sb.setProgressTintList(ColorStateList.valueOf(Theme.ACCENT));
                sb.setProgressBackgroundTintList(ColorStateList.valueOf(Theme.TRACK));
                sb.setThumb(thumb());
                sb.setSplitTrack(false);
                sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(SeekBar s2, int p, boolean user) { }
                    @Override public void onStartTrackingTouch(SeekBar s2) { }
                    @Override public void onStopTrackingTouch(SeekBar s2) {
                        Replay.seekTo(time, s2.getProgress() / 1000f);   // przewiń po puszczeniu palca
                    }
                });
                replayBars.put(time, sb);
                sb.setPadding(dp(16), 0, dp(16), 0);
                GradientDrawable st = (GradientDrawable) thumb();
                st.setSize(dp(8), dp(12));                // mniejszy suwak w niższym wierszu
                sb.setThumb(st);
                mid.addView(sb, new LinearLayout.LayoutParams(-1, dp(16)));
            }
            row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));

            ImageView del = new ImageView(this);
            Drawable dd = getDrawable(R.drawable.ic_trash);
            if (dd != null) { dd = dd.mutate(); dd.setTint(Theme.TEXT_DIM); }
            del.setImageDrawable(dd);
            del.setPadding(dp(7), dp(7), dp(7), dp(7));
            del.setContentDescription(t(R.string.cd_replay_delete));
            del.setOnClickListener(v -> Replay.delete(time));
            row.addView(del, new LinearLayout.LayoutParams(h, h));
            replayBox.addView(row, lp(-1, h, 0, first ? 6 : 4, 0, 0));
        }
    }
    private TextView ambLatency;
    private static final String KEEP_GONE = "keep_gone";

    private static void keepGone(View v, boolean gone) {
        v.setTag(gone ? KEEP_GONE : null);
        v.setVisibility(gone ? View.GONE : View.VISIBLE);
    }
    /** Czy ekran aplikacji jest na wierzchu (wtedy monit alarmu można otworzyć od razu). */
    static volatile boolean visible;
    private LevelMeter meter;
    private TextView statusText, readout, chipMic, chipPhones, chipMusic, pauseBtn, restoreBtn;
    private LinearLayout quickRow;

    // zaawansowane
    private TextView batteryBtn, updateInfo, updateBtn, updateBanner;
    private Updater.Release pendingRelease;
    private boolean installing;

    private final List<Runnable> onboardingRefresh = new ArrayList<>();
    private final Map<String, List<Runnable>> sliderSync = new HashMap<>();

    // ================================================================ cykl życia

    @Override
    protected void attachBaseContext(Context base) {
        CrashLog.install(base.getApplicationContext() != null ? base.getApplicationContext() : base);
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Raport poprzedniej awarii — zanim zbudujemy cokolwiek, co mogłoby znów się wywrócić.
        String crash = CrashLog.take(this);
        if (crash != null) {
            showCrashScreen(crash);
            return;
        }
        prefs = Prefs.get(this);
        Theme.load(this, prefs.getInt(Prefs.COLOR_MODE, Theme.MODE_AUTO));
        density = getResources().getDisplayMetrics().density;
        condensed = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);

        frame = new FrameLayout(this);
        frame.setFitsSystemWindows(true);
        frame.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Theme.GRAD_TOP, Theme.BG, Theme.BG, Theme.BG}));

        LinearLayout shell = vbox();
        frame.addView(shell, new FrameLayout.LayoutParams(-1, -1));
        updateBanner = button("", R.drawable.ic_update, true);
        updateBanner.setVisibility(View.GONE);
        updateBanner.setOnClickListener(v -> startUpdate());
        shell.addView(updateBanner, lp(-1, -2, 14, 10, 14, 0));
        shell.addView(buildTabBar(), lp(-1, -2, 14, 10, 14, 0));

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        LinearLayout pages = vbox();
        pages.setPadding(dp(14), dp(4), dp(14), dp(28));
        scroll.addView(pages);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        for (int i = 0; i < 3; i++) {
            tabPages[i] = vbox();
            if (smoothAnim()) {           // płynne przesuwanie kart przy zwijaniu/rozwijaniu
                android.animation.LayoutTransition lt = new android.animation.LayoutTransition();
                lt.disableTransitionType(android.animation.LayoutTransition.APPEARING);
                lt.disableTransitionType(android.animation.LayoutTransition.DISAPPEARING);
                lt.disableTransitionType(android.animation.LayoutTransition.CHANGE_APPEARING);
                lt.disableTransitionType(android.animation.LayoutTransition.CHANGE_DISAPPEARING);
                lt.enableTransitionType(android.animation.LayoutTransition.CHANGING);
                lt.setDuration(180);
                tabPages[i].setLayoutTransition(lt);
            }
            pages.addView(tabPages[i]);
        }

        buildMainTab();
        buildAdvancedTab();
        buildInfoTab();
        selectTab(prefs.getInt(TAB, 0));

        setContentView(frame);
        applySystemBars(); // dopiero po setContentView — wcześniej okno nie istnieje (Android 11+)
        applyWindowFlags();

        handleIntent(getIntent());

        if (!prefs.getBoolean(Prefs.WELCOME_SHOWN, false)) {
            showOnboarding();
        } else if (!prefs.getBoolean(Prefs.UI_LEVEL_CHOSEN, false) && state == null) {
            showLevelChooser();
        } else if (!prefs.getBoolean(Prefs.UI_PRO, false)
                && !prefs.getBoolean(Prefs.TUTORIAL_SHOWN, false) && state == null) {
            showTutorial(0);                  // samouczek tylko w trybie ŁATWYM
        } else {
            // przy każdym uruchomieniu sprawdź w tle, czy jest nowa wersja
            if (state == null) checkUpdates(false);
            if (prefs.getBoolean(Prefs.AUTO_RESUME, true) && prefs.getBoolean(Prefs.WAS_RUNNING, false)
                    && !ListenService.running && hasMic()) {
                startListening();
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (prefs != null) handleIntent(intent);
    }

    /** Widżet (START/STOP) i przypomnienie po podłączeniu słuchawek. */
    private void handleIntent(Intent intent) {
        if (intent == null) return;
        if (BreakdownWidget.ACTION_TOGGLE.equals(intent.getAction())) {
            intent.setAction(null);
            if (ListenService.running) {
                startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_STOP));
            } else if (hasMic()) {
                startListening();
            } else {
                onToggle();
                return;   // potrzebna zgoda — zostań w aplikacji
            }
            ui.postDelayed(() -> moveTaskToBack(true), 500);
        } else if (AmbientWidget.ACTION_TOGGLE_AMB.equals(intent.getAction())) {
            intent.setAction(null);
            boolean amb = prefs.getInt(Prefs.APP_MODE, 0) == 1;
            if (ListenService.running && amb) {
                startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_STOP));
            } else {
                prefs.edit().putInt(Prefs.APP_MODE, 1).apply();     // przełącz na OTOCZENIE
                rebuildProfileViews();
                if (!ListenService.running) {
                    if (!hasMic()) { onToggle(); return; }
                    startListening();
                }
                BreakdownWidget.update(this);
            }
            ui.postDelayed(() -> moveTaskToBack(true), 500);
        } else if (intent.getBooleanExtra(PlugReceiver.EXTRA_AUTOSTART, false)) {
            intent.removeExtra(PlugReceiver.EXTRA_AUTOSTART);
            getSystemService(android.app.NotificationManager.class).cancel(PlugReceiver.NOTIF_ID);
            if (!ListenService.running && hasMic()) startListening();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        if (ListenService.alarmActive) startActivity(new Intent(this, AlarmActivity.class));
        if (prefs == null) return;
        if (batteryBtn != null) ((View) batteryBtn.getParent()).setVisibility(batteryExempt() ? View.GONE : View.VISIBLE);
        for (Runnable r : onboardingRefresh) r.run();
        if (prefs.getInt(TAB, 0) == 2) refreshBattery();
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        visible = false;
        ui.removeCallbacks(tick);
        if (helpPopup != null) helpPopup.dismiss();
    }

    /** Tekst z zasobów; formatowanie tylko gdy są argumenty (inaczej „0%” wywraca aplikację). */
    private String t(int id, Object... args) {
        return args.length == 0 ? getString(id) : getString(id, args);
    }

    // ================================================================ szkielet

    private View buildTabBar() {
        LinearLayout bar = hbox();
        bar.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 10));
        bar.setPadding(dp(3), dp(3), dp(3), dp(3));
        int[] names = {R.string.tab_main, R.string.tab_adv, R.string.tab_info};
        int[] icons = {R.drawable.ic_tab_main, R.drawable.ic_tab_adv, R.drawable.ic_tab_info};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView tb = label(t(names[i]), 11, Theme.TEXT_DIM);
            tb.setTypeface(condensed);
            tb.setLetterSpacing(0.14f);
            tb.setGravity(Gravity.CENTER);
            tb.setSingleLine(true);
            fitText(tb, 8, 11);
            tb.setCompoundDrawablePadding(dp(6));
            setIcon(tb, icons[i], Theme.TEXT_DIM, 14);
            tb.setOnClickListener(v -> selectTab(idx));
            // ikona przy napisie, a całość na środku (zamiast ikony przy krawędzi przycisku)
            tb.addOnLayoutChangeListener((v, l, tp, r, b, ol, ot, or, ob) -> centerTabContent(tb));
            tabButtons[i] = tb;
            bar.addView(tb, new LinearLayout.LayoutParams(0, dp(34), 1));
        }
        return bar;
    }

    private void centerTabContent(TextView tb) {
        android.graphics.drawable.Drawable ic = tb.getCompoundDrawablesRelative()[0];
        int iw = ic != null ? ic.getBounds().width() + tb.getCompoundDrawablePadding() : 0;
        float tw = tb.getPaint().measureText(tb.getText().toString());
        int side = Math.max(dp(4), (int) ((tb.getWidth() - iw - tw) / 2f) - dp(1));
        if (Math.abs(tb.getPaddingStart() - side) > 1) {
            tb.post(() -> tb.setPaddingRelative(side, tb.getPaddingTop(), side, tb.getPaddingBottom()));
        }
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
            setIcon(tabButtons[i], icons[i], sel ? Theme.ACCENT_HOT : Theme.TEXT_DIM, 14);
        }
        if (scroll != null) scroll.scrollTo(0, 0);
        if (idx == 2) refreshBattery();
    }

    // ================================================================ zakładka GŁÓWNE

    private void buildMainTab() {
        LinearLayout page = tabPages[0];
        page.removeAllViews();
        sliderSync.clear();

        boolean pro = prefs.getBoolean(Prefs.UI_PRO, false);
        boolean ambient = prefs.getInt(Prefs.APP_MODE, 0) == 1;
        detectDeps.clear();
        sensFix = null;
        coachAppMode = null;
        if (prefs.getBoolean(Prefs.SHOW_MODE_BAR, true)) {
            coachAppMode = buildAppModeRow(ambient);
            page.addView(coachAppMode, lp(-1, -2, 0, 12, 0, 0));
        }
        coachProfiles = null;
        if (!ambient && prefs.getBoolean(Prefs.SHOW_PROFILE_BAR, true)) {                       // w OTOCZENIU profile i czułość są ukryte
            coachProfiles = buildProfileRow();
            page.addView(coachProfiles, lp(-1, -2, 0, 10, 0, 0));
        }

        // STAN — nad przyciskiem, jedna linia o stałej wysokości
        statusText = label("", 11, Theme.TEXT_DIM);
        statusText.setGravity(Gravity.CENTER);
        statusText.setTypeface(condensed);
        statusText.setLetterSpacing(0.12f);
        statusText.setSingleLine(true);
        statusText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        page.addView(statusText, new LinearLayout.LayoutParams(-1, dp(22)));
        ((LinearLayout.LayoutParams) statusText.getLayoutParams()).topMargin = dp(8);
        statusText.setGravity(Gravity.CENTER);

        power = new PowerButton(this);
        power.setOnClickListener(v -> onToggle());
        page.addView(power, lp(-1, -2, 0, 0, 0, 0));
        // „Co przegapiłem?” — lista ostatnich nagrań (najnowsze na górze), każde z koszem
        replayBox = vbox();
        page.addView(replayBox, lp(-1, -2, 0, 4, 0, 0));
        replayShown = -1;

        quickRow = hbox();
        prevBtn = iconBtn(R.drawable.ic_prev, t(R.string.cd_prev));
        TextView prev = prevBtn;
        prev.setOnClickListener(v -> mediaKey(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        pauseBtn = button(t(R.string.btn_music_pause), R.drawable.ic_pause, false);
        pauseBtn.setOnClickListener(v -> toggleMusic());
        nextBtn = iconBtn(R.drawable.ic_next, t(R.string.cd_next));
        TextView next = nextBtn;
        next.setOnClickListener(v -> mediaKey(android.view.KeyEvent.KEYCODE_MEDIA_NEXT));
        pauseBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        pauseBtn.addOnLayoutChangeListener((v, l, tp, r, b, ol, ot, or, ob) -> centerTabContent(pauseBtn));
        quickRow.addView(prev, new LinearLayout.LayoutParams(dp(76), dp(58)));
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(0, dp(58), 1);
        mid.setMarginStart(dp(8));
        mid.setMarginEnd(dp(8));
        quickRow.addView(pauseBtn, mid);
        quickRow.addView(next, new LinearLayout.LayoutParams(dp(76), dp(58)));
        // zwijany pasek odtwarzacza (całkiem wyłączysz go w Ustawieniach → Ekran główny)
        boolean showPlayer = !ambient && prefs.getBoolean(Prefs.SHOW_PLAYER, true);
        TextView playerHead = label("", 10, Theme.TEXT_FAINT);
        playerHead.setTypeface(condensed);
        playerHead.setLetterSpacing(0.2f);
        playerHead.setGravity(Gravity.CENTER);
        playerHead.setPadding(0, dp(6), 0, dp(2));
        page.addView(playerHead, new LinearLayout.LayoutParams(-1, -2));
        page.addView(quickRow, lp(-1, -2, 0, 4, 0, 0));
        Runnable applyPlayer = () -> {
            boolean open = prefs.getBoolean("ui_player_open", true);
            playerHead.setText((open ? "▴  " : "▾  ") + t(R.string.player_label));
            quickRow.setVisibility(showPlayer && open ? View.VISIBLE : View.GONE);
        };
        playerHead.setVisibility(showPlayer ? View.VISIBLE : View.GONE);
        playerHead.setOnClickListener(v -> {
            prefs.edit().putBoolean("ui_player_open", !prefs.getBoolean("ui_player_open", true)).apply();
            applyPlayer.run();
        });
        applyPlayer.run();
        View volRow = buildVolumeRow();
        page.addView(volRow, lp(-1, -2, 0, 8, 0, 0));
        volRow.setVisibility(prefs.getBoolean(Prefs.SHOW_VOLUME, true) ? View.VISIBLE : View.GONE);

        LinearLayout chips = hbox();
        chips.setGravity(Gravity.CENTER);
        chipMic = chip(); chipPhones = chip(); chipMusic = chip();
        chips.addView(chipMic); chips.addView(chipPhones); chips.addView(chipMusic);
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.addView(chips);
        LinearLayout chipWrap = hbox();
        chipWrap.setGravity(Gravity.CENTER);
        chipWrap.addView(chipScroll);
        page.addView(chipWrap, lp(-1, -2, 0, 10, 0, 0));

        meter = null;
        readout = null;
        monCard = null;
        volLowHint = null;
        ambLatency = null;
        volLowHint2 = null;
        ambLatency2 = null;

        // 1. CZUŁOŚĆ — z monitorem (ŁATWY: przyciski poziomów, PRO: suwaki)
        coachSens = null;
        coachCal = null;
        setCard = null;
        if (!ambient) buildSensitivityCard(page, pro);

        // 2. reakcja / opcje nasłuchu
        if (ambient && !pro) {
            buildListenOptionsEasy(page);
        } else {
            modeCard = card(page, t(R.string.s_mode).toUpperCase(Locale.getDefault()),
                    t(ambient ? R.string.h_mode_ambient : R.string.h_mode));
            modeCard.setPadding(dp(16), dp(12), dp(16), dp(14));
            cardIcon(modeCard, ambient ? R.drawable.ic_sc_alarm : R.drawable.ic_mode_media);
            View detail = addReactionSelector(modeCard, ambient, true);
            LinearLayout passExtra = vbox();
            if (!ambient) addPassthroughOption(modeCard, passExtra);
            if (!pro) addExpander(modeCard, "ui_react_open", false, open -> {
                keepGone(detail, !open);
                keepGone(passExtra, !open);
            });
            if (ambient) buildAmbientCard(page, true);
        }

        // 3. PRO: pełny monitor

        // 4. tryb snu — zawsze na końcu
        LinearLayout sleepCard = card(page, t(R.string.card_sleep), t(R.string.h_sleep));
        coachSleep = sleepCard;
        cardIcon(sleepCard, R.drawable.ic_sc_calm);
        sleepCard.setPadding(dp(16), dp(12), dp(16), dp(12));
        sleepCard.addView(hint(t(R.string.sleep_desc)), lp(-1, -2, 0, 4, 0, 0));
        sleepSeg = hbox();
        sleepSeg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        sleepSeg.setPadding(dp(2), dp(2), dp(2), dp(2));
        sleepCard.addView(sleepSeg, lp(-1, -2, 0, 8, 0, 0));
        sleepInfo = label("", 10, Theme.TEXT_FAINT);
        sleepInfo.setGravity(Gravity.CENTER);
        sleepInfo.setSingleLine(true);
        sleepCard.addView(sleepInfo, new LinearLayout.LayoutParams(-1, dp(16)));
        paintSleep();
        // tryb snu domyślnie zwinięty — rozwijasz strzałką
        if (!prefs.contains("ui_sleep_collapsed")) prefs.edit().putBoolean("ui_sleep_collapsed", true).apply();
        makeCollapsible(sleepCard, "ui_sleep_collapsed", null);

        applyMainSizes();
        applyDetectDeps();
    }

    private interface OnOpen { void set(boolean open); }

    /** Strzałka w nagłówku karty: rozwija / zwija część karty. Stan zapamiętany pod kluczem. */
    private void addExpander(LinearLayout card, String key, boolean def, OnOpen cb) {
        LinearLayout head = (LinearLayout) card.getChildAt(0);
        TextView chev = label("", 10, Theme.TEXT);
        chev.setGravity(Gravity.CENTER);
        chev.setBackground(plate(false, 4));
        chev.setContentDescription(t(R.string.cd_collapse));
        Drawable d = getDrawable(R.drawable.ic_chevron);
        if (d != null) {
            d = d.mutate();
            d.setTint(Theme.ACCENT);
            d.setBounds(0, 0, dp(16), dp(16));
            chev.setCompoundDrawablesRelative(d, null, null, null);
            chev.setPaddingRelative(dp(5), 0, 0, 0);
        }
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(28), dp(24));
        l.setMarginStart(dp(7));
        l.gravity = Gravity.CENTER_VERTICAL;
        head.addView(chev, l);
        Runnable apply = () -> {
            boolean open = prefs.getBoolean(key, def);
            chev.setRotation(open ? 0 : -90);
            cb.set(open);
            applyDetectDeps();
        };
        apply.run();
        chev.setOnClickListener(v -> {
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply();
            apply.run();
        });
        head.setOnClickListener(v -> chev.performClick());
    }

    // ---- poziomy czułości w trybie ŁATWYM: % czułości → próg (THRESH_X10)
    private static final int[] SENS_PCT = {40, 70, 90};
    private static int threshForPct(int pct) { return Math.round(300 - pct * 2.7f); }

    /** Karta CZUŁOŚĆ: monitor (stuknij = własny próg) + NISKA/ŚREDNIA/WYSOKA/AUTO albo suwaki. */
    private void buildSensitivityCard(LinearLayout page, boolean pro) {
        LinearLayout c = card(page, t(R.string.card_settings, Prefs.activeName(this)), t(R.string.h_card_detect));
        setCard = c;
        coachSens = c;
        cardIcon(c, R.drawable.ic_target);
        LinearLayout body = vbox();
        c.addView(body);
        detectDeps.add(body);

        if (pro) addProMonitor(c, body);
        if (!pro) {                       // ŁATWY: uproszczony monitor — podziałka bez dB
            meter = new LevelMeter(this);
            meter.setSimpleScale(t(R.string.scale_low), t(R.string.scale_mid), t(R.string.scale_high));
            meter.setClickable(true);
            meter.setOnTouchListener((v, e) -> {
                if (e.getAction() == android.view.MotionEvent.ACTION_UP) {
                    setThresholdFromMeter(e.getX());
                    if (sensPaint != null) sensPaint.run();
                }
                return true;
            });
            coachCal = meter;
            body.addView(meter, lp(-1, -2, 0, 8, 0, 0));
            TextView mh = hint(t(R.string.meter_tap_hint));
            mh.setGravity(Gravity.CENTER);
            body.addView(mh, lp(-1, -2, 0, 2, 0, 0));
        }

        LinearLayout sliders = vbox();
        View sens = addSlider(sliders, R.string.s_sensitivity, R.string.h_sensitivity, Prefs.THRESH_X10, 30, 300, 1, true,
                v -> String.format(Locale.US, "%d%% · %.1f dB", Math.round((300 - v) * 100f / 270f), v / 10f));
        makeExact(lastSliderVal, Prefs.THRESH_X10);
        Switch ad = addProfileSwitch(sliders, R.string.s_adaptive, R.string.h_adaptive, Prefs.ADAPTIVE);
        addSlider(sliders, R.string.s_reaction, R.string.h_reaction,
                Prefs.MIN_VOICE_MS, 40, 800, 20, false, v -> v + " ms");
        if (!pro) {                       // PRO ma ikonę kalibracji w nagłówku
            TextView calB = button(t(R.string.btn_calibrate), R.drawable.ic_target, false);
            calB.setOnClickListener(v -> {
                if (!ListenService.running) { toast(t(R.string.toast_start_first)); return; }
                ListenService.recalibrate = true;
                toast(t(R.string.toast_calibrating));
            });
            sliders.addView(withHelp(calB, t(R.string.h_calibrate)), lp(-1, -2, 0, 14, 0, 0));
        }

        if (pro) {
            body.addView(sliders);
            sensPaint = null;
            makeCollapsible(c, "ui_mon_collapsed", null);
            return;
        }

        // ŁATWY: cztery przyciski
        LinearLayout seg = hbox();
        seg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        seg.setPadding(dp(2), dp(2), dp(2), dp(2));
        int[] names = {R.string.sens_low, R.string.sens_mid, R.string.sens_high, R.string.sens_auto};
        TextView[] items = new TextView[4];
        sensPaint = () -> {
            boolean adapt = Prefs.getBool(prefs, Prefs.ADAPTIVE);
            int th = Prefs.getInt(prefs, Prefs.THRESH_X10);
            for (int i = 0; i < 4; i++) {
                boolean sel = i == 3 ? adapt : !adapt && th == threshForPct(SENS_PCT[i]);
                items[i].setTextColor(sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
                items[i].setBackground(sel ? new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6) : null);
            }
        };
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView b = label(t(names[i]), 11, Theme.TEXT_DIM);
            b.setTypeface(condensed);
            b.setLetterSpacing(0.14f);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            fitText(b, 7, 11);
            b.setOnClickListener(v -> {
                if (idx == 3) {
                    Prefs.putBool(prefs, Prefs.ADAPTIVE, true);
                    Prefs.putInt(prefs, Prefs.THRESH_X10, threshForPct(70));
                } else {
                    Prefs.putBool(prefs, Prefs.ADAPTIVE, false);
                    Prefs.putInt(prefs, Prefs.THRESH_X10, threshForPct(SENS_PCT[idx]));
                }
                List<Runnable> g = sliderSync.get(Prefs.THRESH_X10);
                if (g != null) for (Runnable r : new ArrayList<>(g)) r.run();
                ad.setChecked(Prefs.getBool(prefs, Prefs.ADAPTIVE));
                sensPaint.run();
            });
            items[i] = b;
            seg.addView(b, new LinearLayout.LayoutParams(0, dp(34), 1));
        }
        body.addView(seg, lp(-1, -2, 0, 10, 0, 0));
        body.addView(sliders);
        sensPaint.run();
        // po rozwinięciu: przyciski nieaktywne, widać suwaki
        sensFix = () -> {
            boolean amb = prefs.getInt(Prefs.APP_MODE, 0) == 1;
            boolean det = !amb || Prefs.getInt(prefs, Prefs.AMB_REACT) != 0;
            setActive(seg, det && !prefs.getBoolean("ui_sens_open", false));
        };
        addExpander(c, "ui_sens_open", false, open -> {
            keepGone(sliders, !open);
            if (!open) sensPaint.run();
        });
    }

    private Runnable sensPaint, sensFix;

    /** MULTIMEDIA: „Wzmocnij otoczenie” — gdy muzyka cichnie, słyszysz otoczenie w słuchawkach. */
    private void addPassthroughOption(LinearLayout card, LinearLayout extra) {
        Switch pass = addProfileSwitch(card, R.string.s_passthrough, R.string.h_passthrough, Prefs.PASSTHROUGH);
        card.addView(extra);
        View gain = addSlider(extra, R.string.s_pass_gain, R.string.h_pass_gain, Prefs.PASS_GAIN_DB, 0, 18, 1, false,
                v -> "+" + v + " dB");
        LinearLayout latBox = vbox();
        extra.addView(latBox);
        addLatencySelector(latBox);
        linkSwitch(pass, Prefs.PASSTHROUGH, gain);
        setActive(latBox, pass.isChecked());
        pass.setOnCheckedChangeListener((b, on) -> {
            Prefs.putBool(prefs, Prefs.PASSTHROUGH, on);
            setActive(gain, on);
            setActive(latBox, on);
        });
    }

    /** ŁATWY + OTOCZENIE: jedna karta „Opcje nasłuchu” z najlepszymi ustawieniami. */
    private void buildListenOptionsEasy(LinearLayout page) {
        LinearLayout outer = card(page, t(R.string.card_listen_opts), t(R.string.h_listen_opts));
        cardIcon(outer, R.drawable.ic_mode_ambient);
        modeCard = outer;
        LinearLayout c = vbox();                 // proste opcje
        outer.addView(c);
        c.addView(labelRow(t(R.string.s_amb_level), t(R.string.h_amb_level), null), lp(-1, -2, 0, 10, 0, 4));
        LinearLayout seg = hbox();
        seg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        seg.setPadding(dp(2), dp(2), dp(2), dp(2));
        int[] names = {R.string.amb_lvl_low, R.string.amb_lvl_mid, R.string.amb_lvl_high};
        // wzmocnienie dB, redukcja szumu, ogranicznik dB, wyciszanie przerw, dół Hz, góra Hz
        int[][] vals = {{8, 3, -10, 2, 150, 6000}, {16, 4, -6, 3, 150, 6000}, {26, 5, -3, 3, 200, 7000}};
        int cur = Prefs.getInt(prefs, Prefs.AMB_GAIN);
        int near = cur <= 11 ? 0 : cur <= 20 ? 1 : 2;      // najbliższy poziom
        for (int i = 0; i < 3; i++) {
            final int[] v = vals[i];
            boolean sel = i == near;
            TextView b = label(t(names[i]), 11, sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            b.setTypeface(condensed);
            b.setLetterSpacing(0.14f);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            fitText(b, 7, 11);
            if (sel) b.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
            b.setOnClickListener(x -> {
                Prefs.putInt(prefs, Prefs.AMB_GAIN, v[0]);
                Prefs.putInt(prefs, Prefs.AMB_NR, v[1]);
                Prefs.putInt(prefs, Prefs.AMB_LIMIT, v[2]);
                Prefs.putInt(prefs, Prefs.AMB_GATE, v[3]);
                Prefs.putInt(prefs, Prefs.AMB_LOW, v[4]);
                Prefs.putInt(prefs, Prefs.AMB_HIGH, v[5]);
                rebuildProfileViews();
            });
            seg.addView(b, new LinearLayout.LayoutParams(0, dp(34), 1));
        }
        c.addView(seg);
        volLowHint = label("", 10, Theme.ACCENT_HOT);
        c.addView(volLowHint, lp(-1, -2, 0, 4, 0, 0));

        Switch ll = makeSwitch(c, R.string.s_amb_lowlat, R.string.h_amb_lowlat);
        ll.setChecked(Prefs.getInt(prefs, Prefs.AMB_LATENCY) <= 1);
        ll.setOnCheckedChangeListener((b, on) -> Prefs.putInt(prefs, Prefs.AMB_LATENCY, on ? 1 : 2));
        ambLatency = label("", 10, Theme.TEXT_FAINT);
        ambLatency.setTypeface(mono);
        c.addView(ambLatency, lp(-1, -2, 0, 2, 0, 0));

        // alarm po wykryciu dźwięku
        Switch al = makeSwitch(c, R.string.s_amb_alarm, R.string.h_amb_alarm);
        al.setChecked(Prefs.getInt(prefs, Prefs.AMB_REACT) == 2);
        LinearLayout opts = vbox();
        opts.setPaddingRelative(dp(14), 0, 0, 0);
        c.addView(opts);
        addProfileSwitch(opts, R.string.s_alarm_vibrate, R.string.h_alarm_vibrate, Prefs.ALARM_VIBRATE);
        if (hasFlash()) addProfileSwitch(opts, R.string.s_alarm_flash, R.string.h_alarm_flash, Prefs.ALARM_FLASH);
        addProfileSwitch(opts, R.string.s_alarm_wake, R.string.h_alarm_wake, Prefs.ALARM_WAKE);
        keepGone(opts, !al.isChecked());
        al.setOnCheckedChangeListener((b, on) -> {
            Prefs.putInt(prefs, Prefs.AMB_REACT, on ? 2 : 0);
            keepGone(opts, !on);
            applyDetectDeps();
        });

        // po rozwinięciu: te same funkcje co w PRO (proste przyciski wyszarzone)
        LinearLayout adv = vbox();
        outer.addView(adv);
        TextView advH = label(t(R.string.s_mode).toUpperCase(Locale.getDefault()), 11, Theme.TEXT);
        advH.setTypeface(condensed);
        advH.setLetterSpacing(0.18f);
        adv.addView(advH, lp(-1, -2, 0, 18, 0, 0));
        addReactionSelector(adv, true, true);
        TextView advH2 = label(t(R.string.card_ambient), 11, Theme.TEXT);
        advH2.setTypeface(condensed);
        advH2.setLetterSpacing(0.18f);
        adv.addView(advH2, lp(-1, -2, 0, 22, 0, 0));
        fillAmbient(adv, true);
        addExpander(outer, "ui_listen_open", false, open -> {
            setActive(c, !open);
            keepGone(adv, !open);
        });
    }

    /** PRO: pełny monitor (z kalibracją i odczytami) na górze karty CZUŁOŚĆ. */
    private void addProMonitor(LinearLayout card, LinearLayout body) {
        LinearLayout head = (LinearLayout) card.getChildAt(0);
        TextView cal = label("", 10, Theme.TEXT);
        cal.setGravity(Gravity.CENTER);
        cal.setBackground(plate(false, 4));
        cal.setContentDescription(t(R.string.cd_calibrate));
        Drawable cd = getDrawable(R.drawable.ic_target);
        if (cd != null) {
            cd = cd.mutate();
            cd.setTint(Theme.ACCENT);
            cd.setBounds(0, 0, dp(15), dp(15));
            cal.setCompoundDrawablesRelative(cd, null, null, null);
            cal.setPaddingRelative(dp(6), 0, 0, 0);
        }
        cal.setOnClickListener(v -> {
            if (!ListenService.running) { toast(t(R.string.toast_start_first)); return; }
            ListenService.recalibrate = true;
            toast(t(R.string.toast_calibrating));
        });
        LinearLayout.LayoutParams calLp = new LinearLayout.LayoutParams(dp(28), dp(24));
        calLp.gravity = Gravity.CENTER_VERTICAL;
        head.addView(cal, head.getChildCount() - 1, calLp);
        meter = new LevelMeter(this);
        meter.setClickable(true);
        meter.setOnTouchListener((v, e) -> {
            if (e.getAction() == android.view.MotionEvent.ACTION_UP) setThresholdFromMeter(e.getX());
            return true;
        });
        body.addView(meter, lp(-1, -2, 0, 6, 0, 0));
        coachCal = meter;
        readout = label("", 9, Theme.TEXT_FAINT);
        readout.setTypeface(Typeface.MONOSPACE);
        readout.setMaxLines(2);
        readout.setIncludeFontPadding(false);
        readout.setLineSpacing(0, 1f);
        body.addView(readout, new LinearLayout.LayoutParams(-1, dp(26)));
        monCard = card;
    }

    private TextView volLowHint, volLowHint2, ambLatency2;

    /** Dwie duże płytki: MULTIMEDIA (ściszanie odtwarzania) i OTOCZENIE (wzmacnianie dźwięków wokół). */
    private View buildAppModeRow(boolean ambient) {
        LinearLayout row = hbox();
        int[] names = {R.string.app_mode_media, R.string.app_mode_ambient};
        int[] subs = {R.string.app_mode_media_sub, R.string.app_mode_ambient_sub};
        int[] icons = {R.drawable.ic_mode_media, R.drawable.ic_mode_ambient};
        for (int i = 0; i < 2; i++) {
            final int m = i;
            boolean sel = (i == 1) == ambient;
            LinearLayout tile = hbox();
            tile.setGravity(Gravity.CENTER_VERTICAL);
            tile.setPadding(dp(12), dp(8), dp(10), dp(8));
            tile.setBackground(sel ? new Plate(density, Theme.SEL_BG, Theme.blend(Theme.SEL_BG, Theme.BG, 0.4f),
                    Theme.ACCENT, Theme.ACCENT_HOT, 10) : plate(false, 10));
            ImageView ic = new ImageView(this);
            Drawable d = getDrawable(icons[i]);
            if (d != null) { d = d.mutate(); d.setTint(sel ? Theme.ACCENT_HOT : Theme.TEXT_DIM); }
            ic.setImageDrawable(d);
            tile.addView(ic, new LinearLayout.LayoutParams(dp(24), dp(24)));
            LinearLayout tx = vbox();
            tx.setPaddingRelative(dp(9), 0, 0, 0);
            TextView n = label(t(names[i]), 13, sel ? Theme.SEL_TEXT : Theme.TEXT);
            n.setTypeface(condensed);
            n.setLetterSpacing(0.14f);
            n.setSingleLine(true);
            tx.addView(n);
            TextView sb = label(t(subs[i]), 9, Theme.TEXT_FAINT);
            sb.setSingleLine(true);
            sb.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tx.addView(sb);
            tile.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
            tile.setClickable(true);
            tile.setOnClickListener(v -> {
                if ((m == 1) == (prefs.getInt(Prefs.APP_MODE, 0) == 1)) return;
                prefs.edit().putInt(Prefs.APP_MODE, m).apply();
                rebuildProfileViews();
                BreakdownWidget.update(this);
            });
            row.addView(tile, weighted(i == 0 ? 0 : 5, i == 0 ? 5 : 0));
            ((LinearLayout.LayoutParams) tile.getLayoutParams()).height = dp(54);
        }
        LinearLayout wrapRow = hbox();
        wrapRow.setGravity(Gravity.CENTER_VERTICAL);
        wrapRow.addView(row, new LinearLayout.LayoutParams(0, -2, 1));
        wrapRow.addView(helpIcon(t(R.string.h_app_mode)), helpLp());
        return wrapRow;
    }

    /** Karta trybu OTOCZENIE: barwa, wzmocnienie, ogranicznik, redukcja szumu, alarm. */
    private void buildAmbientCard(LinearLayout page, boolean pro) {
        LinearLayout ac = card(page, t(R.string.card_ambient), t(R.string.h_ambient));
        cardIcon(ac, R.drawable.ic_mode_ambient);
        fillAmbient(ac, pro);
    }

    /** Opóźnienie / jakość odsłuchu: krótsze porcje = mniej echa, dłuższe = stabilniej (mniej trzasków). */
    private void addLatencySelector(LinearLayout c) {
        c.addView(labelRow(t(R.string.s_amb_latency), t(R.string.h_amb_latency), null), lp(-1, -2, 0, 14, 0, 4));
        LinearLayout lseg = hbox();
        lseg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        lseg.setPadding(dp(2), dp(2), dp(2), dp(2));
        int[] ln = {R.string.lat_low, R.string.lat_std, R.string.lat_quality};
        int curLat = Prefs.getInt(prefs, Prefs.AMB_LATENCY);
        for (int i = 0; i < 3; i++) {
            final int lv = i;
            boolean sel = i == curLat;
            TextView b = label(t(ln[i]), 10, sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            b.setTypeface(condensed);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            fitText(b, 7, 10);
            if (sel) b.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
            b.setOnClickListener(x -> {
                Prefs.putInt(prefs, Prefs.AMB_LATENCY, lv);
                rebuildProfileViews();
            });
            lseg.addView(b, new LinearLayout.LayoutParams(0, dp(28), 1));
        }
        c.addView(lseg);
    }

    /** Pełne ustawienia wzmacniania otoczenia (PRO; w ŁATWYM po rozwinięciu „Opcji nasłuchu”). */
    private void fillAmbient(LinearLayout c, boolean pro) {
        // gotowe barwy
        c.addView(labelRow(t(R.string.s_amb_preset), t(R.string.h_amb_preset), null), lp(-1, -2, 0, 10, 0, 4));
        LinearLayout seg = hbox();
        seg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        seg.setPadding(dp(2), dp(2), dp(2), dp(2));
        int[] names = {R.string.amb_preset_speech, R.string.amb_preset_natural, R.string.amb_preset_detail};
        int[][] vals = {{300, 4000, 5}, {150, 6000, 3}, {200, 8000, 2}};   // dół Hz, góra Hz, redukcja szumu
        int curLow = Prefs.getInt(prefs, Prefs.AMB_LOW), curHigh = Prefs.getInt(prefs, Prefs.AMB_HIGH);
        for (int i = 0; i < 3; i++) {
            final int[] v = vals[i];
            boolean sel = curLow == v[0] && curHigh == v[1];
            TextView b = label(t(names[i]), 10, sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            b.setTypeface(condensed);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            fitText(b, 7, 10);
            if (sel) b.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
            b.setOnClickListener(x -> {
                Prefs.putInt(prefs, Prefs.AMB_LOW, v[0]);
                Prefs.putInt(prefs, Prefs.AMB_HIGH, v[1]);
                Prefs.putInt(prefs, Prefs.AMB_GATE, v[2]);
                rebuildProfileViews();
            });
            seg.addView(b, new LinearLayout.LayoutParams(0, dp(26), 1));
        }
        c.addView(seg);
        addSlider(c, R.string.s_amb_gain, R.string.h_amb_gain, Prefs.AMB_GAIN, 0, 40, 1, false, v -> "+" + v + " dB");
        addSlider(c, R.string.s_amb_nr, R.string.h_amb_nr, Prefs.AMB_NR, 0, 10, 1, false,
                v -> v == 0 ? t(R.string.sleep_off) : v + "/10");
        addLatencySelector(c);
        TextView vh = label("", 10, Theme.ACCENT_HOT);
        c.addView(vh, lp(-1, -2, 0, 4, 0, 0));
        if (volLowHint == null) volLowHint = vh; else volLowHint2 = vh;
        TextView al2 = label("", 10, Theme.TEXT_FAINT);
        al2.setTypeface(mono);
        c.addView(al2, lp(-1, -2, 0, 2, 0, 0));
        if (ambLatency == null) ambLatency = al2; else ambLatency2 = al2;
        addSlider(c, R.string.s_amb_limit, R.string.h_amb_limit, Prefs.AMB_LIMIT, -30, -1, 1, false, v -> v + " dB");
        if (pro) {
            addSlider(c, R.string.s_amb_gate, R.string.h_amb_gate, Prefs.AMB_GATE, 0, 10, 1, false, v -> v + "/10");
            addSlider(c, R.string.s_amb_low, R.string.h_amb_low, Prefs.AMB_LOW, 50, 600, 25, false, v -> v + " Hz");
            addSlider(c, R.string.s_amb_high, R.string.h_amb_high, Prefs.AMB_HIGH, 2000, 8000, 250, false, v -> v + " Hz");
        }
    }

    private boolean hasFlash() {
        return getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH);
    }

    /** Android 14+: monit pełnoekranowy wymaga osobnej zgody — otwórz ustawienia, jeśli jej brak. */
    private void ensureFullScreenAllowed() {
        if (Build.VERSION.SDK_INT < 34) return;
        android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class);
        if (nm == null || nm.canUseFullScreenIntent()) return;
        toast(t(R.string.toast_fullscreen_perm));
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
            } catch (Exception ignored) { }
        }
    }

    /** Stuknięcie w monitor: próg reakcji = poziom w miejscu stuknięcia. */
    private void setThresholdFromMeter(float x) {
        float db = meter.dbAt(x);
        float base = ListenService.running
                ? Math.max(ListenService.floorDb, Prefs.getInt(prefs, Prefs.GATE_DB))
                : Prefs.getInt(prefs, Prefs.GATE_DB);
        float diff = db - base;
        if (ListenService.running && ListenService.adaptiveOn && !Float.isNaN(ListenService.adaptBase)) {
            // tryb adaptacyjny: próg = górna granica tła + 0,6 × ustawienie
            diff = (db - ListenService.adaptBase) / 0.6f;
        }
        int th = Math.round(diff * 10f);          // krok 0,1 dB
        th = Math.max(30, Math.min(300, th));
        Prefs.putInt(prefs, Prefs.THRESH_X10, th);
        List<Runnable> g = sliderSync.get(Prefs.THRESH_X10);
        if (g != null) for (Runnable r : new ArrayList<>(g)) r.run();
        toast(t(R.string.toast_threshold, String.format(Locale.US, "%.1f", th / 10f)));
    }

    /** PAUZA / GRAJ — steruje odtwarzaczem muzyki. */
    private void toggleMusic() {
        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        if (am == null) return;
        mediaKey(am.isMusicActive() ? android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
                : android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
    }

    /** Wysyła klawisz multimedialny do aktywnego odtwarzacza (bez dodatkowych zgód). */
    private void mediaKey(int code) {
        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        if (am == null) return;
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
    }

    private TextView prevBtn, nextBtn;
    private LinearLayout sleepSeg;
    private TextView sleepInfo;
    private static final int[] SLEEP_OPTIONS = {0, 15, 30, 60, 90, 120};

    /** Wybór czasu trybu snu: WYŁ / 15 / 30 / 60 / 90 / 120 min. */
    private void paintSleep() {
        sleepSeg.removeAllViews();
        for (int m : SLEEP_OPTIONS) {
            boolean sel = ListenService.sleepMinutes == m;
            TextView c = label(m == 0 ? t(R.string.sleep_off) : String.valueOf(m), 10,
                    sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            c.setTypeface(condensed);
            c.setGravity(Gravity.CENTER);
            c.setSingleLine(true);
            if (sel) c.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
            c.setOnClickListener(v -> {
                ListenService.sleepMinutes = m;
                ListenService.sleepAtMs = (m > 0 && ListenService.running)
                        ? android.os.SystemClock.elapsedRealtime() + m * 60_000L : 0;
                if (m > 0) toast(t(R.string.toast_sleep_set, m));
                paintSleep();
            });
            sleepSeg.addView(c, new LinearLayout.LayoutParams(0, dp(24), 1));
        }
    }
    private LinearLayout monCard, setCard, modeCard;

    /** Strzałka w nagłówku karty: zwija/rozwija treść (i opcjonalnie dodatkowy widok). */
    private void makeCollapsible(LinearLayout card, String key, View extra) {
        LinearLayout head = (LinearLayout) card.getChildAt(0);
        TextView chev = label("", 10, Theme.TEXT);
        chev.setGravity(Gravity.CENTER);
        chev.setBackground(plate(false, 4));
        chev.setContentDescription(t(R.string.cd_collapse));
        Drawable d = getDrawable(R.drawable.ic_chevron);
        if (d != null) {
            d = d.mutate();
            d.setTint(Theme.ACCENT);
            d.setBounds(0, 0, dp(16), dp(16));
            chev.setCompoundDrawablesRelative(d, null, null, null);
            chev.setPaddingRelative(dp(5), 0, 0, 0);
        }
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(28), dp(24));
        l.setMarginStart(dp(7));
        l.gravity = Gravity.CENTER_VERTICAL;
        head.addView(chev, l);
        Runnable apply = () -> {
            boolean col = prefs.getBoolean(key, false);
            for (int i = 1; i < card.getChildCount(); i++) {
                View ch = card.getChildAt(i);   // elementy ukryte celowo (tag KEEP_GONE) zostają ukryte
                ch.setVisibility(col || KEEP_GONE.equals(ch.getTag()) ? View.GONE : View.VISIBLE);
            }
            if (extra != null) extra.setVisibility(col ? View.GONE : View.VISIBLE);
            chev.setRotation(col ? -90 : 0);
            card.setPadding(dp(16), dp(14), dp(16), col ? dp(12) : dp(18));
        };
        apply.run();
        chev.setOnClickListener(v -> {
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply();
            apply.run();
            applyMainSizes();
        });
        head.setOnClickListener(v -> chev.performClick());
    }

    /** Im więcej sekcji zwiniętych, tym większe START/STOP i sterowanie dźwiękiem. */
    private void applyMainSizes() {
        int n = 0;
        int[] powerH = {82, 118, 160};
        int[] mediaH = {58, 72, 92};
        int[] iconS = {26, 30, 38};
        int[] sideW = {76, 88, 104};
        power.setHeightDp(powerH[n]);
        for (TextView b : new TextView[]{prevBtn, nextBtn}) {
            LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) b.getLayoutParams();
            l.height = dp(mediaH[n]);
            l.width = dp(sideW[n]);
            b.setLayoutParams(l);
            Drawable d = b.getCompoundDrawablesRelative()[0];
            if (d != null) {
                d.setBounds(0, 0, dp(iconS[n]), dp(iconS[n]));
                b.setCompoundDrawablesRelative(d, null, null, null);
                b.setPaddingRelative((dp(sideW[n]) - dp(iconS[n])) / 2, 0, 0, 0);
            }
        }
        LinearLayout.LayoutParams pl = (LinearLayout.LayoutParams) pauseBtn.getLayoutParams();
        pl.height = dp(mediaH[n]);
        pauseBtn.setLayoutParams(pl);
        pauseBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14 + n * 2);
        pauseBtn.setTag(null); // odśwież ikonę w nowym rozmiarze
        playIconSize = 22 + n * 4;
        if (volBar != null) {
            LinearLayout.LayoutParams vl = (LinearLayout.LayoutParams) volBar.getLayoutParams();
            vl.height = dp(32 + n * 6);
            volBar.setLayoutParams(vl);
        }
    }

    private int playIconSize = 22;

    private SeekBar volBar;
    private TextView volVal;
    private boolean volTouching;

    /** Pasek głośności multimediów telefonu (STREAM_MUSIC). */
    private View buildVolumeRow() {
        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(4), dp(12), dp(4));
        row.setBackground(plate(false, 6));
        TextView ic = label("", 10, Theme.TEXT);
        setIcon(ic, R.drawable.ic_restore, Theme.ACCENT, 18);
        ic.setContentDescription(t(R.string.s_volume));
        row.addView(ic, new LinearLayout.LayoutParams(-2, -2));
        volBar = new SeekBar(this);
        int max = am != null ? am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC) : 15;
        volBar.setMax(max);
        volBar.setProgressTintList(ColorStateList.valueOf(Theme.ACCENT));
        volBar.setProgressBackgroundTintList(ColorStateList.valueOf(Theme.TRACK));
        volBar.setThumb(thumb());
        volBar.setSplitTrack(false);
        volBar.setContentDescription(t(R.string.s_volume));
        row.addView(volBar, new LinearLayout.LayoutParams(0, dp(32), 1));
        volVal = label("", 11, Theme.ACCENT_HOT);
        volVal.setTypeface(mono);
        volVal.setGravity(Gravity.END);
        row.addView(volVal, new LinearLayout.LayoutParams(dp(40), -2));
        if (am != null) volBar.setProgress(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC));
        volVal.setText(Math.round(volBar.getProgress() * 100f / Math.max(1, max)) + "%");
        volBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                volVal.setText(Math.round(p * 100f / Math.max(1, sb.getMax())) + "%");
                if (fromUser && am != null) am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, p, 0);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { volTouching = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) { volTouching = false; }
        });
        return row;
    }

    /** Kwadratowa płytka z samą ikoną. */
    private TextView iconBtn(int icon, String desc) {
        TextView b = label("", 12, Theme.TEXT);
        b.setGravity(Gravity.CENTER);
        b.setBackground(plate(false, 8));
        b.setClickable(true);
        b.setContentDescription(desc);
        Drawable d = getDrawable(icon);
        if (d != null) {
            d = d.mutate();
            d.setTint(Theme.ACCENT);
            d.setBounds(0, 0, dp(26), dp(26));
            b.setCompoundDrawablesRelative(d, null, null, null);
            b.setPaddingRelative(dp(25), 0, 0, 0);
        }
        return b;
    }

    /** Rząd profili + „+”. Przytrzymaj profil, by go edytować. */
    private View buildProfileRow() {
        final HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = hbox();
        int active = Prefs.profile(prefs);
        for (int id : Prefs.profiles(prefs)) {
            boolean sel = id == active;
            TextView p = label(Prefs.profileName(this, id), 13, sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            p.setTypeface(condensed);
            p.setLetterSpacing(0.16f);
            p.setGravity(Gravity.CENTER);
            p.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            p.setMinHeight(dp(30));
            p.setMinWidth(dp(56));
            p.setPadding(dp(10), 0, dp(10), 0);
            p.setBackground(sel ? new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, Theme.ACCENT, 8)
                    : plate(false, 8));
            p.setOnClickListener(v -> switchProfile(id));
            p.setOnLongClickListener(v -> { profileMenu(id); return true; });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
            l.setMarginEnd(dp(6));
            row.addView(p, l);
        }
        TextView add = label("", 13, Theme.TEXT);
        add.setGravity(Gravity.CENTER);
        add.setMinHeight(dp(30));
        add.setMinWidth(dp(36));
        add.setPadding(dp(12), 0, dp(12), 0);
        add.setBackground(plate(false, 8));
        setIcon(add, R.drawable.ic_plus, Theme.ACCENT_HOT, 15);
        add.setContentDescription(t(R.string.cd_add_profile));
        add.setOnClickListener(v -> askNewProfile());
        row.addView(add);
        hs.addView(row);
        LinearLayout wrapRow = hbox();
        wrapRow.setGravity(Gravity.CENTER_VERTICAL);
        wrapRow.addView(hs, new LinearLayout.LayoutParams(0, -2, 1));
        wrapRow.addView(helpIcon(t(R.string.h_buttons) + "\n" + t(R.string.h_collapse) + "\n" + t(R.string.h_default_profiles)), helpLp());
        return wrapRow;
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
        dialog().setTitle(t(R.string.dlg_new_title))
                .setMessage(t(R.string.dlg_new_msg, Prefs.activeName(this)))
                .setView(wrap(in))
                .setPositiveButton(t(R.string.btn_create), (d, w) -> {
                    String n = cleanName(in.getText().toString());
                    if (n.isEmpty()) n = t(R.string.prof_generic, Prefs.profiles(prefs).size() + 1);
                    Prefs.createFromCurrent(prefs, n);
                    rebuildProfileViews();
                    toast(t(R.string.toast_created, n));
                })
                .setNegativeButton(t(R.string.btn_cancel), null)
                .show();
    }

    private void profileMenu(int id) {
        dialog().setTitle(t(R.string.dlg_profile_title, Prefs.profileName(this, id)))
                .setItems(new String[]{t(R.string.menu_rename), t(R.string.menu_delete)}, (d, which) -> {
                    if (which == 0) askRename(id);
                    else askDelete(id);
                })
                .show();
    }

    private void askRename(int id) {
        EditText in = nameInput(Prefs.profileName(this, id));
        dialog().setTitle(t(R.string.dlg_rename_title))
                .setView(wrap(in))
                .setPositiveButton(t(R.string.btn_save), (d, w) -> {
                    String n = cleanName(in.getText().toString());
                    if (!n.isEmpty()) {
                        Prefs.rename(prefs, id, n);
                        rebuildProfileViews();
                    }
                })
                .setNegativeButton(t(R.string.btn_cancel), null)
                .show();
    }

    private void askDelete(int id) {
        if (Prefs.profiles(prefs).size() <= 1) {
            toast(t(R.string.toast_keep_one));
            return;
        }
        dialog().setTitle(t(R.string.dlg_delete_title, Prefs.profileName(this, id)))
                .setMessage(t(R.string.dlg_delete_msg))
                .setPositiveButton(t(R.string.btn_delete), (d, w) -> {
                    Prefs.delete(prefs, id);
                    rebuildProfileViews();
                })
                .setNegativeButton(t(R.string.btn_cancel), null)
                .show();
    }

    private EditText nameInput(String value) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        e.setHint(t(R.string.name_hint));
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
        return s.trim().replaceAll("\\s+", " ").toUpperCase(Locale.getDefault());
    }

    /** Tryb reakcji: ŚCISZ / PAUZA / STOP. */
    /**
     * „Po wykryciu dźwięku”: MULTIMEDIA — WYCISZ / PAUZA / STOP, OTOCZENIE — NIC / WZMOCNIJ / ALARM.
     * Pod wybraną opcją rozwijają się tylko jej ustawienia.
     */
    private View addReactionSelector(LinearLayout parent, boolean ambient, boolean pro) {
        int[] names = ambient
                ? new int[]{R.string.react_nothing, R.string.react_boost, R.string.react_alarm}
                : new int[]{R.string.mode_duck, R.string.mode_pause, R.string.mode_stop};
        LinearLayout seg = hbox();
        seg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        seg.setPadding(dp(2), dp(2), dp(2), dp(2));
        LinearLayout detail = vbox();
        TextView[] items = new TextView[3];
        Runnable[] paint = new Runnable[1];
        paint[0] = () -> {
            int m = ambient ? Prefs.getInt(prefs, Prefs.AMB_REACT) : Math.min(mode(), 2);
            for (int i = 0; i < 3; i++) {
                boolean sel = i == m;
                items[i].setTextColor(sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
                items[i].setBackground(sel
                        ? new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6) : null);
            }
            detail.removeAllViews();
            fillReactionDetail(detail, ambient, m, pro);
            applyDetectDeps();
        };
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView m = label(t(names[i]), 10, Theme.TEXT_DIM);
            m.setTypeface(condensed);
            m.setLetterSpacing(0.16f);
            m.setGravity(Gravity.CENTER);
            m.setSingleLine(true);
            fitText(m, 7, 10);
            m.setOnClickListener(v -> {
                if (ambient) {
                    Prefs.putInt(prefs, Prefs.AMB_REACT, idx);
                } else {
                    Prefs.putBool(prefs, Prefs.PAUSE_MODE, idx == 1 || idx == 2);
                    Prefs.putBool(prefs, Prefs.PAUSE_HOLD, idx == 2);
                    Prefs.putBool(prefs, Prefs.ALARM_MODE, false);
                }
                paint[0].run();
            });
            items[i] = m;
            seg.addView(m, new LinearLayout.LayoutParams(0, dp(30), 1));
        }
        parent.addView(seg, lp(-1, -2, 0, 10, 0, 0));
        parent.addView(detail);
        paint[0].run();
        return detail;
    }

    private void fillReactionDetail(LinearLayout d, boolean ambient, int m, boolean pro) {
        if (!ambient) {
            if (m == 0) addSlider(d, R.string.s_duck_to, R.string.h_duck_to, Prefs.DUCK_PERCENT, 0, 80, 1, false,
                    v -> v == 0 ? t(R.string.val_silence) : v + "%");
            addCommonSwitch(d, R.string.s_wake, R.string.h_wake, Prefs.WAKE_SCREEN, false);
            if (m == 2) {
                d.addView(hint(t(R.string.react_stop_hint)), lp(-1, -2, 0, 10, 0, 0));
                return;
            }
            holdBox = addSlider(d, R.string.s_hold, R.string.h_hold, Prefs.HOLD_MS, 500, 15000, 250, false,
                    v -> String.format(Locale.US, "%.1f s", v / 1000f));
            if (pro) fadeBox = addSlider(d, R.string.s_fade, R.string.h_fade, Prefs.FADE_MS, 0, 10000, 250, false,
                    v -> v == 0 ? t(R.string.val_instant) : String.format(Locale.US, "%.1f s", v / 1000f));
            return;
        }
        if (m == 0) {
            d.addView(hint(t(R.string.react_nothing_hint)), lp(-1, -2, 0, 10, 0, 0));
        } else if (m == 1) {
            addSlider(d, R.string.s_amb_boost, R.string.h_amb_boost, Prefs.AMB_BOOST, 2, 20, 1, false, v -> "+" + v + " dB");
            addSlider(d, R.string.s_amb_hold, R.string.h_amb_hold, Prefs.AMB_HOLD, 500, 15000, 250, false,
                    v -> String.format(Locale.US, "%.1f s", v / 1000f));
        } else {
            addProfileSwitch(d, R.string.s_alarm_vibrate, R.string.h_alarm_vibrate, Prefs.ALARM_VIBRATE);
            addProfileSwitch(d, R.string.s_alarm_beep, R.string.h_alarm_beep, Prefs.ALARM_BEEP);
            addProfileSwitch(d, R.string.s_alarm_ring, R.string.h_alarm_ring, Prefs.ALARM_RING);
            if (hasFlash()) addProfileSwitch(d, R.string.s_alarm_flash, R.string.h_alarm_flash, Prefs.ALARM_FLASH);
            addProfileSwitch(d, R.string.s_alarm_wake, R.string.h_alarm_wake, Prefs.ALARM_WAKE);
            Switch fs = addProfileSwitch(BuildConfig.FULLSCREEN ? d : vbox(), R.string.s_alarm_fullscreen, R.string.h_alarm_fullscreen, Prefs.ALARM_FULLSCREEN);
            fs.setOnCheckedChangeListener((b, on) -> {
                Prefs.putBool(prefs, Prefs.ALARM_FULLSCREEN, on);
                if (on) ensureFullScreenAllowed();
            });
        }
    }

    private int mode() {
        if (!Prefs.getBool(prefs, Prefs.PAUSE_MODE)) return 0;
        return Prefs.getBool(prefs, Prefs.PAUSE_HOLD) ? 2 : 1;
    }

    // ================================================================ zakładka ZAAWANSOWANE

    private void buildAdvancedTab() {
        LinearLayout page = tabPages[1];
        page.removeAllViews();
        String prof = Prefs.activeName(this);
        boolean pro = prefs.getBoolean(Prefs.UI_PRO, false);
        advDetectDeps.clear();
        mediaDeps.clear();
        LinearLayout proPage = page;          // karty PRO są też w ŁATWYM — pod „Zaawansowane”
        proCards.clear();
        tileMeta.clear();

        // ---- tryb pracy (pierwsza opcja)
        boolean modeInSettings = !prefs.getBoolean(Prefs.SHOW_MODE_BAR, true);
        topCards = modeInSettings ? 2 : 1;
        LinearLayout modeC = card(modeInSettings ? page : vbox(), t(R.string.card_app_mode), t(R.string.h_app_mode));
        LinearLayout mseg = hbox();
        mseg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        mseg.setPadding(dp(3), dp(3), dp(3), dp(3));
        int[] mn = {R.string.app_mode_media, R.string.app_mode_ambient};
        int curMode = prefs.getInt(Prefs.APP_MODE, 0);
        for (int i = 0; i < 2; i++) {
            final int m = i;
            boolean sel = i == curMode;
            TextView b = label(t(mn[i]), 12, sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            b.setTypeface(condensed);
            b.setLetterSpacing(0.16f);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            fitText(b, 8, 12);
            if (sel) b.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
            b.setOnClickListener(v -> {
                if (prefs.getInt(Prefs.APP_MODE, 0) == m) return;
                prefs.edit().putInt(Prefs.APP_MODE, m).apply();
                rebuildProfileViews();
                BreakdownWidget.update(this);
            });
            mseg.addView(b, new LinearLayout.LayoutParams(0, dp(34), 1));
        }
        modeC.addView(mseg, lp(-1, -2, 0, 10, 0, 0));

        // ---- poziom ustawień
        LinearLayout lvl = card(page, t(R.string.card_ui_level), t(R.string.h_ui_level));
        LinearLayout lseg = hbox();
        lseg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        lseg.setPadding(dp(3), dp(3), dp(3), dp(3));
        int[] ln = {R.string.ui_easy, R.string.ui_pro};
        for (int i = 0; i < 2; i++) {
            final boolean wantPro = i == 1;
            boolean sel = wantPro == pro;
            TextView b = label(t(ln[i]), 13, sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            b.setTypeface(condensed);
            b.setLetterSpacing(0.2f);
            b.setGravity(Gravity.CENTER);
            if (sel) b.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
            b.setOnClickListener(v -> {
                if (prefs.getBoolean(Prefs.UI_PRO, false) == wantPro) return;
                prefs.edit().putBoolean(Prefs.UI_PRO, wantPro).apply();
                rebuildProfileViews();
                if (!wantPro && !prefs.getBoolean(Prefs.TUTORIAL_SHOWN, false)) showTutorial(0);
            });
            lseg.addView(b, new LinearLayout.LayoutParams(0, dp(34), 1));
        }
        lvl.addView(lseg, lp(-1, -2, 0, 10, 0, 0));
        forceHelp = true;
        Switch helpSw = makeSwitch(lvl, R.string.s_show_help, R.string.h_show_help);
        forceHelp = false;
        // ikona „?” przy tej opcji zawsze widoczna — żeby było wiadomo, gdzie dymki włączyć z powrotem
        helpSw.setChecked(prefs.getBoolean(Prefs.SHOW_HELP, true));
        helpSw.setOnCheckedChangeListener((b, c) -> {
            prefs.edit().putBoolean(Prefs.SHOW_HELP, c).apply();
            rebuildProfileViews();
            buildInfoTab();
        });

        // ---- widok ekranu głównego
        LinearLayout view = card(page, t(R.string.card_view), null);
        meta(view, R.drawable.ic_tab_main, R.string.tile_view);
        addViewSwitch(view, R.string.s_show_mode_bar, R.string.h_show_mode_bar, Prefs.SHOW_MODE_BAR);
        addViewSwitch(view, R.string.s_show_profile_bar, R.string.h_show_profile_bar, Prefs.SHOW_PROFILE_BAR);
        addViewSwitch(view, R.string.s_show_player, R.string.h_show_player, Prefs.SHOW_PLAYER);
        addViewSwitch(view, R.string.s_show_volume, R.string.h_show_volume, Prefs.SHOW_VOLUME);
        addCommonSwitch(view, R.string.s_monitor_text, R.string.h_monitor_text, Prefs.MONITOR_TEXT, true);

        // ---- profil
        LinearLayout pc = card(page, t(R.string.card_profile, prof), t(R.string.h_profile));
        meta(pc, R.drawable.ic_sc_work, R.string.tile_profile);
        pc.addView(buildProfileRow(), lp(-1, -2, 0, 12, 0, 0));
        LinearLayout r1 = hbox();
        TextView save = button(t(R.string.btn_save_new), R.drawable.ic_save, false);
        save.setOnClickListener(v -> askNewProfile());
        TextView ren = button(t(R.string.btn_rename), R.drawable.ic_edit, false);
        ren.setOnClickListener(v -> askRename(Prefs.profile(prefs)));
        r1.addView(save, weighted(0, 5));
        r1.addView(ren, weighted(5, 0));
        pc.addView(r1, lp(-1, -2, 0, 12, 0, 0));
        LinearLayout r2 = hbox();
        TextView reset = button(t(R.string.btn_defaults), R.drawable.ic_target, false);
        reset.setOnClickListener(v -> dialog().setTitle(t(R.string.dlg_reset_title))
                .setMessage(t(R.string.dlg_reset_msg, prof))
                .setPositiveButton(t(R.string.btn_reset), (d, w) -> {
                    Prefs.resetProfile(prefs);
                    rebuildProfileViews();
                })
                .setNegativeButton(t(R.string.btn_cancel), null).show());
        TextView del = button(t(R.string.btn_delete_short), R.drawable.ic_trash, false);
        del.setOnClickListener(v -> askDelete(Prefs.profile(prefs)));
        r2.addView(reset, weighted(0, 5));
        r2.addView(del, weighted(5, 0));
        pc.addView(r2, lp(-1, -2, 0, 10, 0, 0));

        // ---- detekcja
        LinearLayout d = proCard(page, t(R.string.card_detect, prof), null);
        meta(d, R.drawable.ic_target, R.string.tile_detect);
        Switch adSw = addProfileSwitch(d, R.string.s_adaptive, R.string.h_adaptive, Prefs.ADAPTIVE);
        advDetectDeps.add((View) adSw.getParent());
        advDetectDeps.add(addSlider(d, R.string.s_thresh, R.string.h_thresh,
                Prefs.THRESH_X10, 30, 300, 1, false, v -> String.format(Locale.US, "%.1f dB", v / 10f)));
        makeExact(lastSliderVal, Prefs.THRESH_X10);
        Switch noiseSw = addProfileSwitch(d, R.string.s_noise, R.string.h_noise, Prefs.IMPULSE_FILTER);
        View noiseBox = addSlider(d, R.string.s_noise_strength, R.string.h_noise_strength,
                Prefs.FILTER_STRENGTH, 1, 10, 1, false, v -> v + "/10");
        linkSwitch(noiseSw, Prefs.IMPULSE_FILTER, noiseBox);
        advDetectDeps.add((View) noiseSw.getParent());
        if (noiseSw.isChecked()) advDetectDeps.add(noiseBox);
        addSlider(d, R.string.s_gate, R.string.h_gate,
                Prefs.GATE_DB, -80, -30, 1, false, v -> v + " dB");
        addSlider(d, R.string.s_adapt, R.string.h_adapt,
                Prefs.FLOOR_SPEED, 1, 10, 1, false, v -> v + "/10");
        advDetectDeps.add(addSlider(d, R.string.s_lowcut, R.string.h_lowcut,
                Prefs.LOW_CUT, 100, 800, 50, false, v -> v + " Hz"));
        advDetectDeps.add(addSlider(d, R.string.s_highcut, R.string.h_highcut,
                Prefs.HIGH_CUT, 2000, 6000, 100, false, v -> v + " Hz"));
        TextView calib = button(t(R.string.btn_calibrate), R.drawable.ic_target, false);
        calib.setOnClickListener(v -> {
            if (!ListenService.running) { toast(t(R.string.toast_start_first)); return; }
            ListenService.recalibrate = true;
            toast(t(R.string.toast_calibrating));
        });
        d.addView(withHelp(calib, t(R.string.h_calibrate)), lp(-1, -2, 0, 16, 0, 0));
        // rozpoznawanie rodzaju dźwięku (tylko PRO / Zaawansowane)
        Switch stSw = addProfileSwitch(d, R.string.s_sound_types, R.string.h_sound_types, Prefs.SOUND_TYPES);
        LinearLayout types = vbox();
        types.setPaddingRelative(dp(14), 0, 0, 0);
        d.addView(types);
        addProfileSwitch(types, R.string.s_type_speech, R.string.h_type_speech, Prefs.TYPE_SPEECH);
        addProfileSwitch(types, R.string.s_type_cry, R.string.h_type_cry, Prefs.TYPE_CRY);
        addProfileSwitch(types, R.string.s_type_tone, R.string.h_type_tone, Prefs.TYPE_TONE);
        addProfileSwitch(types, R.string.s_type_knock, R.string.h_type_knock, Prefs.TYPE_KNOCK);
        linkSwitch(stSw, Prefs.SOUND_TYPES, types);
        // tryb próby — do dostrajania czułości
        Switch testSw = makeSwitch(d, R.string.s_test_mode, R.string.h_test_mode);
        testSw.setChecked(ListenService.testMode);
        testSwitch = testSw;   // licznik trafień dopisywany do nazwy przełącznika
        Switch testVib = makeSwitch(d, R.string.s_test_vibrate, R.string.h_test_vibrate);
        testVib.setChecked(prefs.getBoolean(Prefs.TEST_VIBRATE, true));
        testVib.setOnCheckedChangeListener((b, c) -> prefs.edit().putBoolean(Prefs.TEST_VIBRATE, c).apply());
        View testVibRow = (View) testVib.getParent();
        keepGone(testVibRow, !ListenService.testMode);
        testSw.setOnCheckedChangeListener((b, c) -> {
            ListenService.testMode = c;
            ListenService.testHits = 0;
            keepGone(testVibRow, !c);
            if (c && !ListenService.running) toast(t(R.string.toast_test_start));
        });

        // ---- reakcja
        LinearLayout re = proCard(page, t(R.string.card_reaction, prof), t(R.string.h_card_reaction));
        meta(re, R.drawable.ic_sc_alarm, R.string.tile_reaction);
        duckFadeBox = addSlider(re, R.string.s_duck_fade, R.string.h_duck_fade,
                Prefs.DUCK_FADE_MS, 0, 3000, 100, false,
                v -> v == 0 ? t(R.string.val_instant) : String.format(Locale.US, "%.1f s", v / 1000f));
        addProfileSwitch(re, R.string.s_vibrate, R.string.h_vibrate, Prefs.VIBRATE);
        Switch passSw = addProfileSwitch(re, R.string.s_passthrough, R.string.h_passthrough, Prefs.PASSTHROUGH);
        View passBox = addSlider(re, R.string.s_pass_gain, R.string.h_pass_gain, Prefs.PASS_GAIN_DB, 0, 18, 1, false,
                v -> "+" + v + " dB");
        linkSwitch(passSw, Prefs.PASSTHROUGH, passBox);
        applyModeDeps();
        mediaDeps.add((View) passSw.getParent());
        if (passSw.isChecked()) mediaDeps.add(passBox);
        applyDetectDeps();

        // ---- mikrofon
        LinearLayout mic = proCard(page, t(R.string.card_mic), null);
        meta(mic, R.drawable.ic_sc_watch, R.string.tile_mic);
        addMicChooser(mic);
        addCommonSwitch(mic, R.string.s_phones_only, R.string.h_phones_only, Prefs.HEADPHONES_ONLY, true);

        // ---- wygląd i język
        LinearLayout look = card(page, t(R.string.card_look), null);
        meta(look, R.drawable.ic_edit, R.string.tile_look);
        lookCard = look;
        look.addView(labelRow(t(R.string.s_colors), t(R.string.h_colors), null), lp(-1, -2, 0, 10, 0, 6));
        look.addView(themeRow());


        look.addView(labelRow(t(R.string.s_language), t(R.string.h_language), null), lp(-1, -2, 0, 18, 0, 6));
        look.addView(languageRow());
        Switch sa = makeSwitch(look, R.string.s_simple_anim, R.string.h_simple_anim);
        sa.setChecked(prefs.getBoolean(Prefs.SIMPLE_ANIM, false));
        sa.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean(Prefs.SIMPLE_ANIM, on).apply();
            recreate();                       // przejścia ustawiane przy budowie ekranu
        });
        addCommonSwitch(look, R.string.s_haptic, R.string.h_haptic, Prefs.HAPTIC, true);

        // ---- ekran i system
        LinearLayout sys = card(page, t(R.string.card_system), null);
        meta(sys, R.drawable.ic_battery, R.string.tile_system);
        sysCard = sys;
        addCommonSwitch(sys, R.string.s_wake, R.string.h_wake, Prefs.WAKE_SCREEN, false);
        addCommonSwitch(sys, R.string.s_keep_on, R.string.h_keep_on, Prefs.KEEP_SCREEN_ON, false);
        addCommonSwitch(sys, R.string.s_lock, R.string.h_lock, Prefs.SHOW_ON_LOCK, false);
        addCommonSwitch(sys, R.string.s_remember, R.string.h_remember, Prefs.AUTO_RESUME, true);
        addCommonSwitch(sys, R.string.s_sleep_pause, R.string.h_sleep_pause, Prefs.SLEEP_PAUSE, true);
        Switch offSw = makeSwitch(sys, R.string.s_auto_off, R.string.h_auto_off);
        offSw.setChecked(prefs.getBoolean(Prefs.AUTO_OFF_UNPLUGGED, true));
        View offDelay = addSlider(sys, R.string.s_auto_off_delay, R.string.h_auto_off_delay, Prefs.AUTO_OFF_DELAY_S,
                10, 300, 10, false, v -> v < 60 ? v + " s" : String.format(Locale.US, "%d min %02d s", v / 60, v % 60));
        setActive(offDelay, offSw.isChecked());
        offSw.setOnCheckedChangeListener((b, c) -> {
            prefs.edit().putBoolean(Prefs.AUTO_OFF_UNPLUGGED, c).apply();
            setActive(offDelay, c);
        });
        Switch plugSw = makeSwitch(sys, R.string.s_plug_remind, R.string.h_plug_remind);
        plugSw.setChecked(prefs.getBoolean(Prefs.PLUG_REMIND, true));
        plugSw.setOnCheckedChangeListener((b, c) -> {
            prefs.edit().putBoolean(Prefs.PLUG_REMIND, c).apply();
            if (c && Build.VERSION.SDK_INT >= 31
                    && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 13);
            }
        });
        batteryBtn = button(t(R.string.btn_battery), R.drawable.ic_battery, false);
        batteryBtn.setOnClickListener(v -> askBatteryExemption());
        View batRow = withHelp(batteryBtn, t(R.string.h_battery));
        sys.addView(batRow, lp(-1, -2, 0, 16, 0, 0));
        batRow.setVisibility(batteryExempt() ? View.GONE : View.VISIBLE);

        // ---- kopia zapasowa
        LinearLayout snd = meta(card(page, t(R.string.card_sound), t(R.string.h_sound)), R.drawable.ic_mode_media, R.string.tile_sound);
        addLatencySelector(snd);
        snd.addView(hint(t(R.string.sound_note)), lp(-1, -2, 0, 10, 0, 0));
        addCommonSwitch(snd, R.string.s_shake, R.string.h_shake, Prefs.SHAKE, false);
        addSlider(snd, R.string.s_reaction, R.string.h_reaction,
                Prefs.MIN_VOICE_MS, 40, 800, 20, false, v -> v + " ms");

        LinearLayout rpc = meta(card(BuildConfig.REPLAY ? page : vbox(), t(R.string.card_replay), t(R.string.h_replay)), R.drawable.ic_restore, R.string.tile_replay);
        Switch rp = makeSwitch(rpc, R.string.s_replay, R.string.h_replay);
        rp.setChecked(prefs.getBoolean(Prefs.REPLAY, false));
        LinearLayout rpBox = vbox();
        rpc.addView(rpBox);
        // sekundy „przed” i „po” nie mogą przekroczyć „Powrotu po ciszy”
        int holdS = Math.max(2, Math.min(10, Prefs.getInt(prefs, Prefs.HOLD_MS) / 1000));
        rpBox.addView(hint(t(R.string.replay_hold_note, holdS)), lp(-1, -2, 0, 8, 0, 0));
        if (Prefs.getInt(prefs, Prefs.REPLAY_PRE) > holdS) Prefs.putInt(prefs, Prefs.REPLAY_PRE, holdS);
        addSlider(rpBox, R.string.s_replay_pre, R.string.h_replay_pre, Prefs.REPLAY_PRE, 2, holdS, 1, false, v -> v + " s");
        if (Prefs.getInt(prefs, Prefs.REPLAY_POST) > holdS) Prefs.putInt(prefs, Prefs.REPLAY_POST, holdS);
        View postS = addSlider(rpBox, R.string.s_replay_post, R.string.h_replay_post, Prefs.REPLAY_POST, 2, holdS, 1, false, v -> v + " s");
        Switch full = makeSwitch(rpBox, R.string.s_replay_full, R.string.h_replay_full);
        full.setChecked(prefs.getBoolean(Prefs.REPLAY_FULL, false));
        setActive(postS, !full.isChecked());
        full.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean(Prefs.REPLAY_FULL, on).apply();
            setActive(postS, !on);
        });
        addSlider(rpBox, R.string.s_replay_count, R.string.h_replay_count, Prefs.REPLAY_COUNT, 1, 5, 1, false, v -> String.valueOf(v));
        setActive(rpBox, rp.isChecked());
        rp.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean(Prefs.REPLAY, on).apply();
            setActive(rpBox, on);
        });

        LinearLayout hear = meta(card(page, t(R.string.card_hearing), t(R.string.h_hearing)), R.drawable.ic_sc_calm, R.string.tile_hearing);
        Switch hs = makeSwitch(hear, R.string.s_hear_protect, R.string.h_hear_protect);
        hs.setChecked(prefs.getBoolean(Prefs.HEAR_PROTECT, true));
        View hl = addSlider(hear, R.string.s_hear_limit, R.string.h_hear_limit, Prefs.HEAR_LIMIT_MIN, 15, 240, 15, false,
                v -> v < 60 ? v + " min" : String.format(Locale.US, "%d h %02d min", v / 60, v % 60));
        setActive(hl, hs.isChecked());
        hs.setOnCheckedChangeListener((b, on) -> {
            prefs.edit().putBoolean(Prefs.HEAR_PROTECT, on).apply();
            setActive(hl, on);
        });
        int hd = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) * 1000
                + java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR);
        int hsec = prefs.getInt("hear_day", 0) == hd ? Math.max(prefs.getInt("hear_sec", 0), ListenService.hearLoudSec) : 0;
        hear.addView(hint(t(R.string.hear_today, hsec / 60)), lp(-1, -2, 0, 10, 0, 0));

        LinearLayout bk = card(page, t(R.string.card_backup), t(R.string.h_backup));
        meta(bk, R.drawable.ic_save, R.string.tile_backup);
        bkCard = bk;
        LinearLayout br = hbox();
        TextView exp = button(t(R.string.btn_export), R.drawable.ic_save, false);
        exp.setOnClickListener(v -> exportBackup());
        TextView imp = button(t(R.string.btn_import), R.drawable.ic_update, false);
        imp.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*");
            try { startActivityForResult(i, REQ_IMPORT); } catch (Exception e) { toast(t(R.string.toast_backup_error)); }
        });
        br.addView(exp, weighted(0, 5));
        br.addView(imp, weighted(5, 0));
        bk.addView(br, lp(-1, -2, 0, 12, 0, 0));

        // ---- aktualizacje
        LinearLayout upd = card(page, t(R.string.card_updates), t(R.string.h_updates));
        meta(upd, R.drawable.ic_update, R.string.tile_updates);
        updCard = upd;
        updateInfo = label(t(R.string.upd_installed, Updater.installedName(this)), 12, Theme.TEXT_DIM);
        upd.addView(updateInfo, lp(-1, -2, 0, 6, 0, 0));
        updateBtn = button(pendingRelease != null ? t(R.string.btn_install, Updater.versionName(pendingRelease.versionCode))
                : t(R.string.btn_check_updates), R.drawable.ic_update, pendingRelease != null);
        updateBtn.setOnClickListener(v -> {
            if (pendingRelease != null) startUpdate();
            else checkUpdates(true);
        });
        upd.addView(updateBtn, lp(-1, -2, 0, 12, 0, 0));

        // starsze wersje — pobranie i instrukcja powrotu do poprzedniej
        TextView olderBtn = button(t(R.string.btn_older_versions), R.drawable.ic_restore, false);
        LinearLayout olderBox = vbox();
        olderBtn.setOnClickListener(v -> {
            olderBox.removeAllViews();
            olderBox.addView(hint(t(R.string.older_loading)), lp(-1, -2, 0, 8, 0, 0));
            Updater.listReleases((list, err) -> {
                olderBox.removeAllViews();
                if (err != null) { olderBox.addView(hint(t(R.string.older_error, err)), lp(-1, -2, 0, 8, 0, 0)); return; }
                olderBox.addView(hint(t(R.string.older_note)), lp(-1, -2, 0, 10, 0, 4));
                TextView bkBtn = button(t(R.string.btn_backup_first), R.drawable.ic_save, false);
                bkBtn.setOnClickListener(x -> exportBackup());
                olderBox.addView(bkBtn, lp(-1, -2, 0, 6, 0, 0));
                TextView un = button(t(R.string.btn_uninstall_settings), R.drawable.ic_trash, false);
                un.setOnClickListener(x -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (RuntimeException ignored) { }
                });
                olderBox.addView(un, lp(-1, -2, 0, 6, 0, 8));
                int mine = Updater.installedVersion(this);
                java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("d.MM HH:mm", Locale.getDefault());
                for (Updater.Old o : list) {
                    LinearLayout row = hbox();
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(12), dp(6), dp(6), dp(6));
                    row.setBackground(plate(false, 8));
                    String name = Updater.versionName(o.versionCode)
                            + (o.date > 0 ? "  ·  " + df.format(new java.util.Date(o.date)) : "")
                            + (o.versionCode == mine ? "  ·  " + t(R.string.older_installed) : "");
                    TextView n = label(name, 11, o.versionCode == mine ? Theme.ACCENT_HOT : Theme.TEXT);
                    n.setTypeface(condensed);
                    row.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
                    TextView dl = label(t(R.string.btn_download), 10, Theme.SEL_TEXT);
                    dl.setTypeface(condensed);
                    dl.setLetterSpacing(0.12f);
                    dl.setGravity(Gravity.CENTER);
                    dl.setPadding(dp(12), dp(6), dp(12), dp(6));
                    dl.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
                    final String url = o.apkUrl;
                    dl.setOnClickListener(x -> {
                        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
                        catch (RuntimeException ignored) { }
                    });
                    row.addView(dl);
                    olderBox.addView(row, lp(-1, -2, 0, 6, 0, 0));
                }
            });
        });
        upd.addView(olderBtn, lp(-1, -2, 0, 10, 0, 0));
        upd.addView(olderBox);

        arrangeSettingsGrid(page);
    }

    private void exportBackup() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, "breakdown-settings.json");
        try { startActivityForResult(i, REQ_EXPORT); } catch (Exception e) { toast(t(R.string.toast_backup_error)); }
    }

    private final List<View> proCards = new ArrayList<>();
    private View lookCard, sysCard, bkCard, updCard;
    private int topCards = 1;
    private TextView homeBottom;
    /** Ikona i podpis kafelka ustawień dla każdej karty. */
    private final java.util.Map<View, int[]> tileMeta = new java.util.HashMap<>();

    private LinearLayout meta(LinearLayout card, int icon, int sub) {
        tileMeta.put(card, new int[]{icon, sub});
        return card;
    }

    private LinearLayout proCard(LinearLayout parent, String title, String help) {
        LinearLayout c = card(parent, title, help);
        proCards.add(c);
        return c;
    }

    /** Która karta ustawień jest otwarta (−1 = siatka). Zostaje po przebudowie ekranu. */
    private int openSettingsCard = -1;
    private Runnable settingsBack;

    /**
     * Ustawienia jako siatka kafelków (2 w rzędzie) — stuknięcie otwiera jedną kartę, WSTECZ wraca.
     * Karta „Poziom ustawień” zostaje na górze. Krócej się przewija.
     */
    private void arrangeSettingsGrid(LinearLayout page) {
        List<LinearLayout> cards = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        for (int i = topCards; i < page.getChildCount(); i++) {  // na górze: [tryb], poziom ustawień
            View v = page.getChildAt(i);
            if (!(v instanceof LinearLayout)) continue;
            LinearLayout c = (LinearLayout) v;
            View h = c.getChildAt(0);
            String title = "";
            if (h instanceof LinearLayout) {
                for (int k = 0; k < ((LinearLayout) h).getChildCount(); k++) {
                    View x = ((LinearLayout) h).getChildAt(k);
                    if (x instanceof TextView && ((TextView) x).getText().length() > 1) {
                        title = ((TextView) x).getText().toString();
                        break;
                    }
                }
            }
            cards.add(c);
            titles.add(title);
        }
        for (LinearLayout c : cards) page.removeView(c);
        // kolejność: wygląd i język, ekran i system, reszta; karty PRO na końcu
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < cards.size(); i++) if (cards.get(i) == lookCard) order.add(i);
        for (int i = 0; i < cards.size(); i++) if (cards.get(i) == sysCard) order.add(i);
        for (int i = 0; i < cards.size(); i++)
            if (cards.get(i) != lookCard && cards.get(i) != sysCard && cards.get(i) != bkCard
                    && cards.get(i) != updCard && !proCards.contains(cards.get(i))) order.add(i);
        int basicCount = order.size();
        for (int i = 0; i < cards.size(); i++) if (proCards.contains(cards.get(i))) order.add(i);
        int tailStart = order.size();          // na końcu: kopia zapasowa, potem aktualizacje
        for (int i = 0; i < cards.size(); i++) if (cards.get(i) == bkCard) order.add(i);
        for (int i = 0; i < cards.size(); i++) if (cards.get(i) == updCard) order.add(i);
        List<LinearLayout> oc = new ArrayList<>();
        List<String> ot = new ArrayList<>();
        for (int i : order) { oc.add(cards.get(i)); ot.add(titles.get(i)); }
        cards.clear(); cards.addAll(oc);
        titles.clear(); titles.addAll(ot);
        boolean proUi = prefs.getBoolean(Prefs.UI_PRO, false);

        LinearLayout grid = vbox();
        page.addView(grid, lp(-1, -2, 0, 14, 0, 0));
        LinearLayout detail = vbox();
        page.addView(detail);

        Runnable[] showGrid = new Runnable[1];
        java.util.function.IntConsumer open = idx -> {
            openSettingsCard = idx;
            grid.setVisibility(View.GONE);
            if (homeBottom != null) homeBottom.setVisibility(View.GONE);
            detail.removeAllViews();
            TextView back = button("‹  " + t(R.string.btn_back_settings), 0, false);
            back.setOnClickListener(v -> showGrid[0].run());
            detail.addView(back, lp(-1, -2, 0, 14, 0, 0));
            LinearLayout c = cards.get(idx);
            if (c.getParent() != null) ((android.view.ViewGroup) c.getParent()).removeView(c);
            detail.addView(c, lp(-1, -2, 0, 6, 0, 0));

            scroll.scrollTo(0, 0);
        };
        showGrid[0] = () -> {
            openSettingsCard = -1;
            detail.removeAllViews();
            grid.setVisibility(View.VISIBLE);
            if (homeBottom != null) homeBottom.setVisibility(View.VISIBLE);
        };
        settingsBack = () -> { if (openSettingsCard >= 0) showGrid[0].run(); };

        LinearLayout row = null;
        LinearLayout target = grid;
        LinearLayout advBox = vbox();
        int pos = 0;
        for (int i = 0; i < cards.size(); i++) {
            if (i == basicCount && !proUi && basicCount < cards.size()) {
                // ŁATWY: opcje PRO pod „Zaawansowane”
                if (row != null && pos % 2 == 1) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
                boolean advOpen = prefs.getBoolean("ui_adv_open", false);
                TextView adv = label((advOpen ? "▴  " : "▾  ") + t(R.string.settings_advanced), 12, Theme.ACCENT_HOT);
                adv.setTypeface(condensed);
                adv.setLetterSpacing(0.15f);
                adv.setGravity(Gravity.CENTER);
                adv.setPadding(0, dp(14), 0, dp(6));
                advBox.setVisibility(advOpen ? View.VISIBLE : View.GONE);
                adv.setOnClickListener(v -> {
                    boolean o = advBox.getVisibility() != View.VISIBLE;
                    prefs.edit().putBoolean("ui_adv_open", o).apply();
                    advBox.setVisibility(o ? View.VISIBLE : View.GONE);
                    adv.setText((o ? "▴  " : "▾  ") + t(R.string.settings_advanced));
                });
                grid.addView(adv, new LinearLayout.LayoutParams(-1, -2));
                grid.addView(advBox);
                target = advBox;
                pos = 0;
            }
            if (i == tailStart && target != grid) {      // koniec sekcji „Zaawansowane” — wracamy do siatki
                if (row != null && pos % 2 == 1) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
                target = grid;
                pos = 0;
            }
            if (pos % 2 == 0) {
                row = hbox();
                target.addView(row, lp(-1, -2, 0, i == 0 ? 0 : 10, 0, 0));
            }
            pos++;
            final int idx = i;
            LinearLayout tile = vbox();
            tile.setPadding(dp(14), dp(12), dp(12), dp(12));
            tile.setBackground(plate(false, 12));
            tile.setMinimumHeight(dp(64));
            tile.setGravity(Gravity.CENTER_VERTICAL);
            int[] mt = tileMeta.get(cards.get(i));
            LinearLayout top = hbox();
            top.setGravity(Gravity.CENTER_VERTICAL);
            if (mt != null) {
                ImageView ic = new ImageView(this);
                Drawable dr = getDrawable(mt[0]);
                if (dr != null) { dr = dr.mutate(); dr.setTint(Theme.ACCENT_HOT); }
                ic.setImageDrawable(dr);
                top.addView(ic, new LinearLayout.LayoutParams(dp(18), dp(18)));
            }
            TextView go = label("›", 16, Theme.ACCENT_HOT);
            go.setGravity(Gravity.END);
            top.addView(go, new LinearLayout.LayoutParams(0, -2, 1));
            tile.addView(top);
            TextView tt = label(titles.get(i), 11, Theme.TEXT);
            tt.setTypeface(condensed);
            tt.setLetterSpacing(0.12f);
            tt.setSingleLine(true);
            tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tile.addView(tt, lp(-1, -2, 0, 6, 0, 0));
            if (mt != null) {
                TextView st = label(t(mt[1]), 9, Theme.TEXT_FAINT);
                st.setSingleLine(true);
                st.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tile.addView(st, lp(-1, -2, 0, 2, 0, 0));
            }
            tile.setClickable(true);
            tile.setOnClickListener(v -> open.accept(idx));
            // stała wysokość — kafelek sam w rzędzie nie może się „zapaść”
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, dp(84), 1);
            if (pos % 2 == 1) tl.setMarginEnd(dp(5)); else tl.setMarginStart(dp(5));
            row.addView(tile, tl);
        }
        if (pos % 2 == 1 && row != null) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        if (openSettingsCard >= 0 && openSettingsCard < cards.size()) open.accept(openSettingsCard);
        else showGrid[0].run();
        // powrót do ekranu głównego — tylko pod siatką (w otwartej karcie są przyciski „Wróć do ustawień”)
        homeBottom = button("‹  " + t(R.string.btn_back_main), R.drawable.ic_tab_main, false);
        homeBottom.setOnClickListener(v -> selectTab(0));
        page.addView(homeBottom, lp(-1, -2, 0, 18, 0, 0));
        homeBottom.setVisibility(openSettingsCard >= 0 ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onBackPressed() {
        if (levelView != null) return;        // najpierw wybierz tryb
        if (historyView != null) { closeHistory(); return; }
        if (tutorial != null) { closeTutorial(); return; }
        if (openSettingsCard >= 0 && settingsBack != null && prefs.getInt(TAB, 0) == 1) { settingsBack.run(); return; }
        if (prefs.getInt(TAB, 0) != 0) { selectTab(0); return; }   // z Ustawień / Info — najpierw ekran główny
        super.onBackPressed();
    }

    private String currentLanguageName() {
        String code = Lang.code(this);
        for (int i = 1; i < Lang.CODES.length; i++) {
            if (Lang.CODES[i].equals(code)) return Lang.NAMES[i];
        }
        return t(R.string.lang_system);
    }

    /** Przewijany rząd próbek motywów: kolor tła, karty i akcentu + nazwa. */
    private View themeRow() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = hbox();
        int cm = prefs.getInt(Prefs.COLOR_MODE, Theme.MODE_AUTO);
        for (int m : Theme.DISPLAY_ORDER) {
            final int mode = m;
            boolean sel = m == cm;
            int[] pv = Theme.preview(m);
            LinearLayout tile = vbox();
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(dp(5), dp(5), dp(5), dp(4));
            tile.setBackground(new Plate(density, sel ? Theme.SEL_BG : Theme.CTRL, sel ? Theme.SEL_BG : Theme.CTRL,
                    sel ? Theme.ACCENT : Theme.CTRL_STROKE, 0, 6));
            View sw = new View(this) {
                final android.graphics.Paint pp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(android.graphics.Canvas c) {
                    float w = getWidth(), h = getHeight(), r = dp(5);
                    pp.setColor(pv[0]);
                    c.drawRoundRect(0, 0, w, h, r, r, pp);
                    if (mode == Theme.MODE_AUTO) { // połowa jasna
                        int[] lt = Theme.preview(Theme.MODE_LIGHT);
                        pp.setColor(lt[0]);
                        c.drawRoundRect(w / 2, 0, w, h, r, r, pp);
                        c.drawRect(w / 2, 0, w / 2 + r, h, pp);
                    }
                    pp.setColor(pv[1]);
                    c.drawRoundRect(w * 0.18f, h * 0.22f, w * 0.82f, h * 0.62f, dp(3), dp(3), pp);
                    pp.setColor(pv[2]);
                    c.drawRect(w * 0.18f, h * 0.72f, w * 0.82f, h * 0.84f, pp);
                }
            };
            tile.addView(sw, new LinearLayout.LayoutParams(dp(46), dp(32)));
            TextView name = label(t(Theme.MODE_NAMES[m]), 9, sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            name.setTypeface(condensed);
            name.setLetterSpacing(0.08f);
            name.setSingleLine(true);
            name.setGravity(Gravity.CENTER);
            tile.addView(name, new LinearLayout.LayoutParams(dp(50), -2));
            tile.setClickable(true);
            tile.setOnClickListener(v -> {
                if (prefs.getInt(Prefs.COLOR_MODE, Theme.MODE_AUTO) == mode) return;
                prefs.edit().putInt(Prefs.COLOR_MODE, mode).apply();
                recreate();
            });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
            l.setMarginEnd(dp(6));
            row.addView(tile, l);
        }
        hs.addView(row);
        // przewiń do wybranego motywu
        hs.post(() -> {
            for (int i = 0; i < Theme.DISPLAY_ORDER.length; i++) {
                if (Theme.DISPLAY_ORDER[i] == cm) {
                    View v = row.getChildAt(i);
                    hs.scrollTo(Math.max(0, v.getLeft() - dp(40)), 0);
                }
            }
        });
        return hs;
    }

    /** Płytki z kodami języków: AUTO PL EN DE FR ES PT + pełna nazwa wybranego. */
    private View languageRow() {
        LinearLayout box = vbox();
        LinearLayout seg = hbox();
        seg.setBackground(new Plate(density, Theme.CTRL, Theme.CTRL, Theme.CARD_STROKE, 0, 8));
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        String cur = Lang.code(this);
        for (int i = 0; i < Lang.CODES.length; i++) {
            final String code = Lang.CODES[i];
            boolean sel = code.equals(cur) || (i == 0 && !java.util.Arrays.asList(Lang.CODES).contains(cur));
            TextView c = label(code.isEmpty() ? "AUTO" : code.toUpperCase(Locale.ROOT), 12,
                    sel ? Theme.SEL_TEXT : Theme.TEXT_DIM);
            c.setTypeface(condensed);
            c.setLetterSpacing(0.1f);
            c.setGravity(Gravity.CENTER);
            c.setSingleLine(true);
            fitText(c, 8, 12);
            if (sel) c.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
            c.setOnClickListener(v -> setLanguage(code));
            seg.addView(c, new LinearLayout.LayoutParams(0, dp(38), 1));
        }
        box.addView(seg);
        TextView name = label(currentLanguageName(), 11, Theme.TEXT_FAINT);
        name.setGravity(Gravity.CENTER);
        box.addView(name, lp(-1, -2, 0, 4, 0, 0));
        return box;
    }

    private void setLanguage(String code) {
        if (code.equals(Lang.code(this))) return;
        Lang.set(this, code);
        if (code.isEmpty()) java.util.Locale.setDefault(
                getApplicationContext().getResources().getConfiguration().getLocales().get(0));
        if (ListenService.running) startService(new Intent(this, ListenService.class));
        recreate();
    }

    private void chooseLanguage() {
        String[] items = Lang.NAMES.clone();
        items[0] = t(R.string.lang_system);
        String cur = Lang.code(this);
        int checked = 0;
        for (int i = 0; i < Lang.CODES.length; i++) if (Lang.CODES[i].equals(cur)) checked = i;
        dialog().setTitle(t(R.string.s_language))
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    d.dismiss();
                    if (!Lang.CODES[which].equals(cur)) {
                        Lang.set(this, Lang.CODES[which]);
                        if (Lang.CODES[which].isEmpty()) java.util.Locale.setDefault(
                                getApplicationContext().getResources().getConfiguration().getLocales().get(0));
                        if (ListenService.running) {
                            // odśwież teksty powiadomienia
                            startService(new Intent(this, ListenService.class));
                        }
                        recreate();
                    }
                })
                .setNegativeButton(t(R.string.btn_cancel), null)
                .show();
    }

    // ================================================================ zakładka INFO

    private void buildInfoTab() {
        LinearLayout page = tabPages[2];
        page.removeAllViews();

        LinearLayout a = card(page, t(R.string.card_about), null);
        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(logo(64), new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout tt = vbox();
        tt.setPadding(dp(12), 0, dp(12), 0);
        TextView name = label("BREAKDOWN", 20, Theme.TEXT);
        name.setTypeface(condensed);
        name.setLetterSpacing(0.25f);
        tt.addView(name);
        tt.addView(label(t(R.string.version_fmt, Updater.installedName(this)), 12, Theme.TEXT_DIM));
        tt.addView(label(t(R.string.author_fmt, AUTHOR), 12, Theme.ACCENT_HOT));
        top.addView(tt);
        a.addView(top, lp(-1, -2, 0, 10, 0, 6));
        a.addView(body(t(R.string.purpose)));

        addResponsibility(page);

        LinearLayout how = card(page, t(R.string.card_howto), null);
        how.addView(body(t(R.string.howto)));

        // ---- bateria: pomiar liczony dopiero przy otwarciu zakładki INFO
        LinearLayout bat = card(page, t(R.string.card_battery_stats), t(R.string.h_bat_stats));
        batBar = new View(this) {
            final android.graphics.Paint pp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas c) {
                float w = getWidth(), h = getHeight(), r = dp(5), tip = dp(6);
                pp.setStyle(android.graphics.Paint.Style.STROKE);
                pp.setStrokeWidth(dp(2));
                pp.setColor(Theme.TEXT_DIM);
                c.drawRoundRect(dp(1), dp(1), w - tip - dp(1), h - dp(1), r, r, pp);
                pp.setStyle(android.graphics.Paint.Style.FILL);
                c.drawRect(w - tip, h * 0.3f, w, h * 0.7f, pp);
                float f = Math.max(0, Math.min(100, batLevel)) / 100f;
                pp.setColor(batLevel <= 20 ? Theme.ACCENT : Theme.OK);
                c.drawRoundRect(dp(4), dp(4), dp(4) + (w - tip - dp(8)) * f, h - dp(4), dp(3), dp(3), pp);
            }
        };
        bat.addView(batBar, lp(-1, dp(30), 0, 10, 0, 0));
        batText = body("");
        bat.addView(batText);
        TextView batReset = button(t(R.string.btn_bat_reset), R.drawable.ic_trash, false);
        batReset.setOnClickListener(v -> { BatteryStats.reset(this); refreshBattery(); });
        bat.addView(batReset, lp(-1, -2, 0, 12, 0, 0));

        LinearLayout stc = card(page, t(R.string.card_stats), t(R.string.h_stats));
        statBars = new View(this) {
            final android.graphics.Paint bp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onMeasure(int w, int h) {
                setMeasuredDimension(MeasureSpec.getSize(w), dp(84));
            }
            @Override protected void onDraw(android.graphics.Canvas c) {
                int n = statDays.length;
                int max = 1;
                for (int v : statDays) max = Math.max(max, v);
                float w = getWidth(), h = getHeight(), lab = 14 * density, gap = 8 * density;
                float bw = (w - gap * (n - 1)) / n;
                bp.setTextSize(9 * density);
                bp.setTextAlign(android.graphics.Paint.Align.CENTER);
                for (int i = 0; i < n; i++) {
                    float x = i * (bw + gap);
                    float bh = (h - lab - 12 * density) * statDays[i] / max;
                    bp.setColor(Theme.CTRL);
                    c.drawRect(x, 12 * density, x + bw, h - lab, bp);
                    bp.setColor(i == n - 1 ? Theme.ACCENT_HOT : Theme.ACCENT);
                    c.drawRect(x, h - lab - bh, x + bw, h - lab, bp);
                    bp.setColor(Theme.TEXT_FAINT);
                    c.drawText(statLabels[i], x + bw / 2, h - 2 * density, bp);
                    if (statDays[i] > 0) {
                        bp.setColor(Theme.TEXT_DIM);
                        c.drawText(String.valueOf(statDays[i]), x + bw / 2, h - lab - bh - 3 * density, bp);
                    }
                }
            }
        };
        stc.addView(statBars, lp(-1, -2, 0, 10, 0, 0));
        statText = label("", 11, Theme.TEXT_DIM);
        statText.setLineSpacing(0, 1.2f);
        stc.addView(statText, lp(-1, -2, 0, 8, 0, 0));

        LinearLayout hist = card(page, t(R.string.card_history), t(R.string.h_history));
        histText = label("", 11, Theme.TEXT_DIM);
        histText.setTypeface(Typeface.MONOSPACE);
        histText.setLineSpacing(0, 1.2f);
        histText.setPadding(0, dp(8), 0, 0);
        hist.addView(histText);
        // pełna lista w osobnym oknie — tutaj tylko kilka ostatnich zdarzeń
        TextView histOpen = button(t(R.string.btn_history_open), R.drawable.ic_tab_info, false);
        histOpen.setOnClickListener(v -> showHistory());
        hist.addView(histOpen, lp(-1, -2, 0, 12, 0, 0));

        LinearLayout tips = card(page, t(R.string.card_battery_tips), null);
        tips.addView(body(t(R.string.battery_info)));
        tips.addView(body(t(R.string.battery_tips)));

        LinearLayout perm = card(page, t(R.string.card_privacy), null);
        perm.addView(body(t(R.string.privacy)));
        TextView again = button(t(R.string.btn_onboarding), R.drawable.ic_tab_info, false);
        again.setOnClickListener(v -> showOnboarding());
        perm.addView(again, lp(-1, -2, 0, 14, 0, 0));
        TextView tut = button(t(R.string.btn_tutorial), R.drawable.ic_target, false);
        tut.setOnClickListener(v -> showTutorial(0));
        perm.addView(tut, lp(-1, -2, 0, 10, 0, 0));

        LinearLayout lic = card(page, t(R.string.card_license), null);
        lic.addView(body(t(R.string.license_short, AUTHOR, SOURCE)));
        TextView full = label(LICENSE_MIT, 10, Theme.TEXT_FAINT);
        full.setTypeface(Typeface.MONOSPACE);
        full.setTextDirection(View.TEXT_DIRECTION_LTR);
        full.setVisibility(View.GONE);
        TextView showFull = button(t(R.string.btn_full_license), R.drawable.ic_tab_info, false);
        showFull.setOnClickListener(v -> full.setVisibility(
                full.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        lic.addView(showFull, lp(-1, -2, 0, 12, 0, 8));
        lic.addView(full);
    }

    // ================================================================ warunki otoczenia

    private LinearLayout envRow;
    private boolean pendingEnvSave;

    private void fillEnvRow() {
        envRow.removeAllViews();
        int gate = Prefs.getInt(prefs, Prefs.GATE_DB), th = Prefs.getInt(prefs, Prefs.THRESH_X10);
        for (Envs.Env e : Envs.list(prefs)) {
            boolean sel = e.gate == gate && e.thX10 == th;
            LinearLayout tile = vbox();
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(10), dp(5), dp(10), dp(5));
            tile.setBackground(sel ? new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, Theme.ACCENT, 6)
                    : plate(false, 6));
            TextView n = label(Envs.name(this, e), 11, sel ? Theme.SEL_TEXT : Theme.TEXT);
            n.setTypeface(condensed);
            n.setLetterSpacing(0.12f);
            n.setSingleLine(true);
            tile.addView(n);
            TextView v = label(String.format(Locale.US, "%d dB · +%.1f", e.gate, e.thX10 / 10f), 9, Theme.TEXT_FAINT);
            v.setTypeface(Typeface.MONOSPACE);
            tile.addView(v);
            tile.setClickable(true);
            tile.setOnClickListener(x -> {
                Envs.apply(prefs, e);
                for (List<Runnable> g : sliderSync.values()) for (Runnable r : new ArrayList<>(g)) r.run();
                fillEnvRow();
                toast(t(R.string.toast_env_applied, Envs.name(this, e)));
            });
            tile.setOnLongClickListener(x -> { envMenu(e); return true; });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, dp(44));
            l.setMarginEnd(dp(6));
            envRow.addView(tile, l);
        }
    }

    private void askEnvName(int gate, int thX10) {
        EditText in = nameInput("");
        in.setHint(t(R.string.env_hint));
        dialog().setTitle(t(R.string.dlg_env_name))
                .setMessage(String.format(Locale.US, "%d dB · +%.1f dB", gate, thX10 / 10f))
                .setView(wrap(in))
                .setPositiveButton(t(R.string.btn_save), (d, w) -> {
                    String n = cleanName(in.getText().toString());
                    if (n.isEmpty()) n = String.format(Locale.US, "%d dB", gate);
                    Envs.add(prefs, n, gate, thX10);
                    fillEnvRow();
                    toast(t(R.string.toast_env_saved, n));
                })
                .setNegativeButton(t(R.string.btn_cancel), null)
                .show();
    }

    private void envMenu(Envs.Env e) {
        dialog().setTitle(t(R.string.dlg_env_title, Envs.name(this, e)))
                .setItems(new String[]{t(R.string.menu_rename), t(R.string.btn_delete)}, (d, which) -> {
                    if (which == 0) {
                        EditText in = nameInput(Envs.name(this, e));
                        dialog().setTitle(t(R.string.dlg_rename_title)).setView(wrap(in))
                                .setPositiveButton(t(R.string.btn_save), (dd, w) -> {
                                    String n = cleanName(in.getText().toString());
                                    if (!n.isEmpty()) { Envs.rename(prefs, e.id, n); fillEnvRow(); }
                                })
                                .setNegativeButton(t(R.string.btn_cancel), null).show();
                    } else {
                        Envs.delete(prefs, e.id);
                        fillEnvRow();
                    }
                })
                .show();
    }

    private View batBar;
    private TextView batText;
    private int batLevel;

    private static String duration(long ms) {
        long min = Math.max(0, ms / 60_000L);
        return min >= 60 ? (min / 60) + " h " + String.format(Locale.US, "%02d", min % 60) + " min" : min + " min";
    }

    private TextView histText;

    private View statBars;
    private TextView statText;
    private final int[] statDays = new int[7];
    private final String[] statLabels = new String[7];

    /** Statystyki z historii — liczone tylko przy wejściu w INFO. */
    private void refreshStats() {
        if (statText == null) return;
        java.util.Arrays.fill(statDays, 0);
        int[] hours = new int[24];
        int[] types = new int[5];
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
        cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        long today0 = cal.getTimeInMillis();
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("EEE", Locale.getDefault());
        for (int i = 0; i < 7; i++) {
            statLabels[i] = df.format(new java.util.Date(today0 - (6 - i) * 86_400_000L));
        }
        int total = 0;
        for (EventLog.Event e : EventLog.read(this, 2000)) {
            if (e.type == 'C') {
                try { int ty = Integer.parseInt(e.arg); if (ty > 0 && ty < 5) types[ty]++; } catch (Exception ignored) { }
                continue;
            }
            if (e.type != 'D' && e.type != 'P' && e.type != 'A') continue;
            long dayIdx = e.time >= today0 ? 6 : 6 - ((today0 - e.time) / 86_400_000L + 1);
            if (dayIdx < 0) continue;
            statDays[(int) dayIdx]++;
            total++;
            cal.setTimeInMillis(e.time);
            hours[cal.get(java.util.Calendar.HOUR_OF_DAY)]++;
        }
        int peak = 0;
        for (int h = 1; h < 24; h++) if (hours[h] > hours[peak]) peak = h;
        StringBuilder b = new StringBuilder(t(R.string.stats_today, statDays[6]));
        b.append("\n").append(t(R.string.stats_week, total));
        if (total > 0) b.append("\n").append(t(R.string.stats_peak, String.format(Locale.US, "%02d:00–%02d:00", peak, (peak + 1) % 24)));
        if (types[1] + types[2] + types[3] + types[4] > 0) {
            b.append("\n").append(t(R.string.stats_types, types[1], types[2], types[3], types[4]));
        }
        int hd = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) * 1000
                + java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR);
        int hsec = prefs.getInt("hear_day", 0) == hd ? Math.max(prefs.getInt("hear_sec", 0), ListenService.hearLoudSec) : 0;
        if (prefs.getBoolean(Prefs.HEAR_PROTECT, true)) b.append("\n").append(t(R.string.hear_today, hsec / 60));
        statText.setText(b.toString());
        statBars.invalidate();
    }

    private void refreshHistory() {
        refreshStats();
        if (histText == null) return;
        histText.setText(formatEvents(3));
    }

    private View historyView, levelView;

    /** Pierwsze uruchomienie: ŁATWY czy PRO? Wybór jest zapamiętany, zmienisz go w USTAWIENIACH. */
    private void showLevelChooser() {
        if (levelView != null) frame.removeView(levelView);
        LinearLayout root = vbox();
        root.setBackgroundColor(Theme.BG);
        root.setClickable(true);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setPadding(dp(22), dp(24), dp(22), dp(24));
        TextView h = label(t(R.string.level_q_title), 20, Theme.TEXT);
        h.setTypeface(condensed);
        h.setLetterSpacing(0.12f);
        h.setGravity(Gravity.CENTER);
        root.addView(h);
        TextView sub = hint(t(R.string.level_q_sub));
        sub.setGravity(Gravity.CENTER);
        root.addView(sub, lp(-1, -2, 0, 8, 0, 18));
        int[][] opts = {{R.string.ui_easy, R.string.level_easy_desc}, {R.string.ui_pro, R.string.level_pro_desc}};
        for (int i = 0; i < 2; i++) {
            final boolean pro = i == 1;
            LinearLayout tile = vbox();
            tile.setPadding(dp(18), dp(18), dp(18), dp(18));
            tile.setBackground(pro ? plate(false, 12)
                    : new Plate(density, Theme.SEL_BG, Theme.blend(Theme.SEL_BG, Theme.BG, 0.4f), Theme.ACCENT, Theme.ACCENT_HOT, 12));
            TextView n = label(t(opts[i][0]), 22, pro ? Theme.TEXT : Theme.SEL_TEXT);
            n.setTypeface(condensed);
            n.setLetterSpacing(0.25f);
            tile.addView(n);
            TextView d = label(t(opts[i][1]), 12, Theme.TEXT_DIM);
            d.setLineSpacing(0, 1.2f);
            d.setPadding(0, dp(6), 0, 0);
            tile.addView(d);
            tile.setClickable(true);
            tile.setOnClickListener(v -> {
                prefs.edit().putBoolean(Prefs.UI_PRO, pro).putBoolean(Prefs.UI_LEVEL_CHOSEN, true).apply();
                frame.removeView(levelView);
                levelView = null;
                rebuildProfileViews();
                selectTab(0);
                if (!pro && !prefs.getBoolean(Prefs.TUTORIAL_SHOWN, false)) showTutorial(0);
            });
            root.addView(tile, lp(-1, -2, 0, i == 0 ? 0 : 12, 0, 0));
        }
        TextView note = hint(t(R.string.level_q_note));
        note.setGravity(Gravity.CENTER);
        root.addView(note, lp(-1, -2, 0, 18, 0, 0));
        levelView = root;
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Historia zdarzeń w osobnym oknie: przewijana lista, czyszczenie, WSTECZ. */
    private void showHistory() {
        if (historyView != null) frame.removeView(historyView);
        LinearLayout root = vbox();
        root.setBackgroundColor(Theme.BG);
        root.setClickable(true);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = label("‹  " + t(R.string.card_history), 14, Theme.ACCENT_HOT);
        back.setTypeface(condensed);
        back.setLetterSpacing(0.15f);
        back.setPadding(dp(4), dp(10), dp(12), dp(10));
        back.setOnClickListener(v -> closeHistory());
        top.addView(back, new LinearLayout.LayoutParams(0, -2, 1));
        TextView clear = label(t(R.string.btn_history_clear), 11, Theme.TEXT_DIM);
        clear.setTypeface(condensed);
        clear.setPadding(dp(12), dp(10), dp(4), dp(10));
        top.addView(clear);
        root.addView(top);
        ScrollView sv = new ScrollView(this);
        TextView list = label(formatEvents(500), 12, Theme.TEXT_DIM);
        list.setTypeface(Typeface.MONOSPACE);
        list.setLineSpacing(0, 1.3f);
        list.setPadding(dp(4), dp(8), dp(4), dp(24));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        clear.setOnClickListener(v -> {
            EventLog.clear(this);
            list.setText(formatEvents(500));
            refreshHistory();
        });
        historyView = root;
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));
    }

    private void closeHistory() {
        if (historyView != null) frame.removeView(historyView);
        historyView = null;
    }

    private String formatEvents(int max) {
        List<EventLog.Event> ev = EventLog.read(this, max);
        if (ev.isEmpty()) return t(R.string.history_empty);
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
        StringBuilder b = new StringBuilder();
        for (EventLog.Event e : ev) {
            String what;
            switch (e.type) {
                case 'S': what = t(R.string.ev_start); break;
                case 'X': what = t(R.string.ev_stop); break;
                case 'D': what = t(R.string.ev_duck, e.arg); break;
                case 'P': what = t(R.string.ev_pause, e.arg); break;
                case 'A': what = t(R.string.ev_alarm); break;
                case 'R': what = t(R.string.ev_reject); break;
                case 'Z': what = t(R.string.ev_sleep); break;
                case 'U': what = t(R.string.ev_unplug); break;
                case 'T': what = t(R.string.ev_test); break;
                case 'K': what = t("1".equals(e.arg) ? R.string.ev_shake_on : R.string.ev_shake_off); break;
                case 'C': {
                    int ty = 0;
                    try { ty = Integer.parseInt(e.arg); } catch (Exception ignored) { }
                    int[] names = {0, R.string.s_type_speech, R.string.s_type_cry, R.string.s_type_tone, R.string.s_type_knock};
                    if (ty <= 0 || ty > 4) continue;
                    what = t(R.string.ev_type, t(names[ty]));
                    break;
                }
                default: continue;
            }
            if (b.length() > 0) b.append('\n');
            b.append(df.format(new java.util.Date(e.time))).append("  ").append(what);
        }
        return b.toString();
    }

    /** Liczone tylko przy wejściu w zakładkę INFO — żadnych obliczeń w tle. */
    private void refreshBattery() {
        refreshHistory();
        if (batText == null) return;
        BatteryStats.Result r = BatteryStats.read(this);
        batLevel = r.level;
        batBar.invalidate();
        StringBuilder b = new StringBuilder(t(R.string.bat_now, r.level));
        if (r.charging) b.append(t(R.string.bat_charging));
        b.append("\n");
        if (r.perHour > 0) {
            b.append(t(R.string.bat_avg, String.format(Locale.US, "%.1f", r.perHour), duration(r.measuredMs)));
            if (!r.charging && r.leftMs > 0) b.append("\n").append(t(R.string.bat_left, duration(r.leftMs)));
        } else {
            b.append(t(R.string.bat_nodata));
        }
        batText.setText(b.toString());
    }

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
        TextView title = label("BREAKDOWN", 28, Theme.TEXT);
        title.setTypeface(condensed);
        title.setLetterSpacing(0.3f);
        if (!Theme.light) title.setShadowLayer(dp(12), 0, 0, Theme.accentAlpha(0xAA));
        head.addView(title, lp(-2, -2, 0, 10, 0, 0));
        TextView by = label(t(R.string.by_author, AUTHOR), 11, Theme.ACCENT_HOT);
        by.setTypeface(condensed);
        by.setLetterSpacing(0.25f);
        head.addView(by, new LinearLayout.LayoutParams(-2, -2));
        head.addView(languageRow(), lp(-1, -2, 0, 14, 0, 0));
        c.addView(head, lp(-1, -2, 0, 0, 0, 4));

        LinearLayout what = card(c, t(R.string.ob_what), null);
        what.addView(body(t(R.string.purpose)));
        addResponsibility(c);

        LinearLayout perms = card(c, t(R.string.ob_perms), null);
        perms.addView(hint(t(R.string.ob_perms_hint)));
        addPermRow(perms, t(R.string.perm_mic), t(R.string.perm_mic_desc),
                this::hasMic, () -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC));
        if (Build.VERSION.SDK_INT >= 33) {
            addPermRow(perms, t(R.string.perm_notif), t(R.string.perm_notif_desc), this::hasNotif,
                    () -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF));
        }
        addPermRow(perms, t(R.string.perm_battery), t(R.string.perm_battery_desc),
                this::batteryExempt, this::askBatteryExemption);
        perms.addView(hint(t(R.string.ob_update_hint)), lp(-1, -2, 0, 12, 0, 0));

        LinearLayout bat = card(c, t(R.string.card_battery), null);
        bat.addView(body(t(R.string.battery_info)));

        LinearLayout lic = card(c, t(R.string.card_license), null);
        lic.addView(body(t(R.string.license_short, AUTHOR, SOURCE)));

        TextView go = button(t(R.string.btn_start), R.drawable.ic_power, true);
        go.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        go.setMinHeight(dp(54));
        go.setOnClickListener(v -> {
            prefs.edit().putBoolean(Prefs.WELCOME_SHOWN, true).apply();
            frame.removeView(onboarding);
            onboarding = null;
            onboardingRefresh.clear();
            selectTab(0);
            if (!hasMic()) toast(t(R.string.toast_no_mic_later));
            showLevelChooser();
        });
        c.addView(go, lp(-1, -2, 0, 22, 0, 0));

        onboarding = sv;
        frame.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        for (Runnable r : onboardingRefresh) r.run();
    }

    // ================================================================ samouczek

    private View tutorial;
    private View coachAppMode, coachProfiles, coachSleep, coachCal, coachSens;

    /** Samouczek: przyciemniony ekran, podświetlony element i dymek ze strzałką. */
    private void showTutorial(int step) {
        startCoach(0);
    }

    private void startCoach(int step) {
        if (tutorial != null) frame.removeView(tutorial);
        tutorial = null;
        Object[][] steps = {
                {0, coachAppMode, R.string.co1_t, R.string.co1_b},
                {0, coachProfiles, R.string.co6_t, R.string.co6_b},
                {0, power, R.string.co2_t, R.string.co2_b},
                {0, coachSens, R.string.co4_t, R.string.co4_b},
                {0, coachCal, R.string.co5_t, R.string.co5_b},
                {0, modeCard, R.string.co3_t, R.string.co3_b},
                {0, coachSleep, R.string.co7_t, R.string.co7_b},
                {-1, tabButtons[1], R.string.co8_t, R.string.co8_b},
                {-1, tabButtons[2], R.string.co9_t, R.string.co9_b},
        };
        if (step >= steps.length) { showScenarios(); return; }
        Object[] st = steps[step];
        selectTab(0);
        View target = (View) st[1];
        if (target == null || !target.isShown()) { startCoach(step + 1); return; }
        if ((int) st[0] == 0) {
            // przewiń tak, by element był w górnej części ekranu
            int[] a2 = new int[2], s2 = new int[2];
            target.getLocationInWindow(a2);
            scroll.getLocationInWindow(s2);
            int y = scroll.getScrollY() + a2[1] - s2[1] - scroll.getHeight() / 4;
            scroll.scrollTo(0, Math.max(0, y));
        }
        Coach c = new Coach(target, t((int) st[2]), t((int) st[3]), step, steps.length);
        tutorial = c;
        frame.addView(c, new FrameLayout.LayoutParams(-1, -1));
    }

    private class Coach extends FrameLayout {
        final View target;
        final android.graphics.RectF hole = new android.graphics.RectF();
        final android.graphics.Paint dim = new android.graphics.Paint(), ring = new android.graphics.Paint(),
                arrow = new android.graphics.Paint();
        final LinearLayout bubble;
        final int step, total;

        Coach(View target, String title, String text, int step, int total) {
            super(MainActivity.this);
            this.target = target;
            this.step = step;
            this.total = total;
            setWillNotDraw(false);
            setClickable(true);
            setOnClickListener(v -> startCoach(step + 1));
            ring.setStyle(android.graphics.Paint.Style.STROKE);
            ring.setStrokeWidth(dp(2.5f));
            ring.setColor(Theme.ACCENT_HOT);
            ring.setAntiAlias(true);
            arrow.setColor(Theme.ACCENT);
            arrow.setAntiAlias(true);

            bubble = vbox();
            bubble.setPadding(dp(16), dp(12), dp(16), dp(12));
            bubble.setBackground(new Plate(density, Theme.CARD_TOP, Theme.CARD, Theme.ACCENT, Theme.ACCENT_HOT, 10));
            bubble.setClickable(true);
            LinearLayout top = hbox();
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView tt = label(title, 14, Theme.TEXT);
            tt.setTypeface(condensed);
            tt.setLetterSpacing(0.12f);
            top.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
            TextView cnt = label((step + 1) + "/" + total, 10, Theme.TEXT_FAINT);
            cnt.setTypeface(condensed);
            top.addView(cnt);
            bubble.addView(top);
            TextView tb = label(text, 12, Theme.TEXT_DIM);
            tb.setLineSpacing(0, 1.18f);
            tb.setPadding(0, dp(6), 0, 0);
            bubble.addView(tb);
            LinearLayout nav = hbox();
            nav.setGravity(Gravity.CENTER_VERTICAL);
            TextView skip = label(t(R.string.tut_skip), 11, Theme.TEXT_FAINT);
            skip.setTypeface(condensed);
            skip.setLetterSpacing(0.15f);
            skip.setPadding(0, dp(8), dp(12), dp(8));
            skip.setOnClickListener(v -> showScenarios());      // po pominięciu — przykładowe scenariusze
            nav.addView(skip, new LinearLayout.LayoutParams(0, -2, 1));
            if (step > 0) {
                TextView back = label(t(R.string.tut_back), 11, Theme.TEXT_DIM);
                back.setTypeface(condensed);
                back.setLetterSpacing(0.15f);
                back.setPadding(dp(12), dp(8), dp(12), dp(8));
                back.setOnClickListener(v -> startCoach(step - 1));
                nav.addView(back);
            }
            TextView next = label(t(R.string.tut_next), 12, Theme.SEL_TEXT);
            next.setTypeface(condensed);
            next.setLetterSpacing(0.15f);
            next.setPadding(dp(16), dp(8), dp(16), dp(8));
            next.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
            next.setOnClickListener(v -> startCoach(step + 1));
            nav.addView(next);
            bubble.addView(nav, lp(-1, -2, 0, 8, 0, 0));
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, -2);
            bl.leftMargin = bl.rightMargin = dp(16);
            addView(bubble, bl);
            bubble.setVisibility(INVISIBLE);
        }

        @Override protected void onLayout(boolean changed, int l, int t2, int r, int b) {
            super.onLayout(changed, l, t2, r, b);
            int[] me = new int[2], tg = new int[2];
            getLocationInWindow(me);
            target.getLocationInWindow(tg);
            float pad = dp(6);
            hole.set(tg[0] - me[0] - pad, tg[1] - me[1] - pad,
                    tg[0] - me[0] + target.getWidth() + pad, tg[1] - me[1] + target.getHeight() + pad);
            float gap = dp(16);
            float bh = bubble.getHeight();
            boolean below = hole.bottom + gap + bh < getHeight() - dp(16) || hole.centerY() < getHeight() / 2f;
            float y = below ? hole.bottom + gap : hole.top - gap - bh;
            bubble.setY(Math.max(dp(12), Math.min(y, getHeight() - bh - dp(12))));
            bubble.setVisibility(VISIBLE);
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float r = dp(10);
            android.graphics.Path p = new android.graphics.Path();
            p.setFillType(android.graphics.Path.FillType.EVEN_ODD);
            p.addRect(0, 0, getWidth(), getHeight(), android.graphics.Path.Direction.CW);
            p.addRoundRect(hole, r, r, android.graphics.Path.Direction.CW);
            dim.setColor(0xD0000000);
            c.drawPath(p, dim);
            c.drawRoundRect(hole, r, r, ring);
            // strzałka od dymka do elementu
            float by = bubble.getY();
            boolean below = by > hole.centerY();
            float cx = Math.max(dp(36), Math.min(hole.centerX(), getWidth() - dp(36)));
            android.graphics.Path a = new android.graphics.Path();
            if (below) {
                a.moveTo(cx, hole.bottom + dp(3));
                a.lineTo(cx - dp(11), by + 1);
                a.lineTo(cx + dp(11), by + 1);
            } else {
                float bb = by + bubble.getHeight();
                a.moveTo(cx, hole.top - dp(3));
                a.lineTo(cx - dp(11), bb - 1);
                a.lineTo(cx + dp(11), bb - 1);
            }
            a.close();
            c.drawPath(a, arrow);
        }
    }

    /** Strona scenariuszy na końcu samouczka. */
    private void showScenarios() {
        if (tutorial != null) frame.removeView(tutorial);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Theme.BG);
        sv.setClickable(true);
        LinearLayout c = vbox();
        c.setPadding(dp(20), dp(22), dp(20), dp(24));
        sv.addView(c);
        TextView tt = label(t(R.string.tut_sc_title), 17, Theme.TEXT);
        tt.setTypeface(condensed);
        tt.setLetterSpacing(0.15f);
        c.addView(tt);
        c.addView(hint(t(R.string.tut_sc_hint)), lp(-1, -2, 0, 4, 0, 6));
        addScenario(c, R.drawable.ic_sc_work, R.string.sc_work_t, R.string.sc_work_b, 0, Prefs.PROFILE_WORK, 0, false);
        addScenario(c, R.drawable.ic_sc_home, R.string.sc_home_t, R.string.sc_home_b, 0, Prefs.PROFILE_HOME, 1, false);
        addScenario(c, R.drawable.ic_mode_ambient, R.string.sc_amb_t, R.string.sc_amb_b, 1, -1, 0, false);
        addScenario(c, R.drawable.ic_sc_alarm, R.string.sc_alarm_t, R.string.sc_alarm_b, 1, Prefs.PROFILE_HOME, 2, false);
        addScenario(c, R.drawable.ic_sc_calm, R.string.sc_calm_t, R.string.sc_calm_b, 0, Prefs.PROFILE_CALM, 0, false);
        TextView warn = label(t(R.string.tut_responsible), 11, Theme.ACCENT_HOT);
        warn.setLineSpacing(0, 1.15f);
        c.addView(warn, lp(-1, -2, 0, 12, 0, 0));
        TextView done = button(t(R.string.tut_done), 0, true);
        done.setOnClickListener(v -> closeTutorial());
        c.addView(done, lp(-1, -2, 0, 20, 0, 0));
        tutorial = sv;
        frame.addView(sv, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Scenariusz: opis + przycisk, który ustawia tryb, profil i reakcję. */
    private void addScenario(LinearLayout parent, int icon, int title, int text,
                             int appMode, int profile, int reaction, boolean ambAlarm) {
        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(10), dp(10));
        row.setBackground(plate(false, 10));
        ImageView ic = new ImageView(this);
        Drawable d = getDrawable(icon);
        if (d != null) { d = d.mutate(); d.setTint(Theme.ACCENT_HOT); }
        ic.setImageDrawable(d);
        row.addView(ic, new LinearLayout.LayoutParams(dp(26), dp(26)));
        LinearLayout tx = vbox();
        tx.setPaddingRelative(dp(12), 0, dp(8), 0);
        TextView tt = label(t(title), 12, Theme.TEXT);
        tt.setTypeface(condensed);
        tt.setLetterSpacing(0.12f);
        tx.addView(tt);
        TextView tb = label(t(text), 11, Theme.TEXT_DIM);
        tb.setLineSpacing(0, 1.12f);
        tx.addView(tb);
        row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
        TextView use = label(t(R.string.tut_use), 10, Theme.SEL_TEXT);
        use.setTypeface(condensed);
        use.setLetterSpacing(0.15f);
        use.setGravity(Gravity.CENTER);
        use.setPadding(dp(10), dp(7), dp(10), dp(7));
        use.setBackground(new Plate(density, Theme.SEL_BG, Theme.SEL_BG, Theme.ACCENT, 0, 6));
        use.setOnClickListener(v -> {
            if (profile >= 0 && Prefs.profiles(prefs).contains(profile)) Prefs.setActive(prefs, profile);
            prefs.edit().putInt(Prefs.APP_MODE, appMode).apply();
            if (appMode == 1) {
                Prefs.putInt(prefs, Prefs.AMB_REACT, Math.max(0, reaction));   // 0 nic, 1 wzmocnij, 2 alarm
            } else if (reaction >= 0) {
                Prefs.putBool(prefs, Prefs.PAUSE_MODE, reaction == 1 || reaction == 2);
                Prefs.putBool(prefs, Prefs.PAUSE_HOLD, reaction == 2);
                Prefs.putBool(prefs, Prefs.ALARM_MODE, false);
            }
            rebuildProfileViews();
            toast(t(R.string.tut_applied, t(title)));
            closeTutorial();
        });
        row.addView(use);
        parent.addView(row, lp(-1, -2, 0, 8, 0, 0));
    }

    private void closeTutorial() {
        prefs.edit().putBoolean(Prefs.TUTORIAL_SHOWN, true).apply();
        if (tutorial != null) frame.removeView(tutorial);
        tutorial = null;
        selectTab(0);
    }

    /** Wyraźna karta o odpowiedzialności — czerwona obwódka, mocniejszy tekst. */
    private void addResponsibility(LinearLayout parent) {
        LinearLayout r = card(parent, t(R.string.card_responsibility), null);
        r.setBackground(new Plate(density, Theme.SEL_BG, Theme.CARD, Theme.ACCENT, Theme.ACCENT_HOT, 14));
        TextView tv = label(t(R.string.responsibility), 12, Theme.TEXT);
        tv.setLineSpacing(0, 1.2f);
        tv.setPadding(0, dp(8), 0, 0);
        r.addView(tv);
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
        b.setLetterSpacing(0.1f);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(40));
        b.setMinWidth(dp(96));
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setOnClickListener(v -> { if (!check.ok()) ask.run(); });
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        bl.setMarginStart(dp(10));
        row.addView(b, bl);
        parent.addView(row, lp(-1, -2, 0, 16, 0, 0));
        onboardingRefresh.add(() -> {
            boolean ok = check.ok();
            b.setText(t(ok ? R.string.perm_ok : R.string.perm_allow));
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

    // ================================================================ dymki pomocy

    /** Okrągły znak „?” — po stuknięciu pokazuje dymek z opisem. */
    private boolean forceHelp;

    private TextView helpIcon(String text) {
        TextView q = label("?", 11, Theme.ACCENT_HOT);
        if (!forceHelp && prefs != null && !prefs.getBoolean(Prefs.SHOW_HELP, true)) q.setVisibility(View.GONE);
        q.setTypeface(Typeface.DEFAULT_BOLD);
        q.setGravity(Gravity.CENTER);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Theme.light ? 0xFFFFFFFF : Theme.accentAlpha(0x22));
        ring.setStroke(Math.max(1, dp(1.5f)), Theme.ACCENT);
        q.setBackground(ring);
        q.setContentDescription(text);
        q.setOnClickListener(v -> showHelp(v, text));
        return q;
    }

    private LinearLayout.LayoutParams helpLp() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(19), dp(19));
        l.setMarginStart(dp(7));
        l.gravity = Gravity.CENTER_VERTICAL;
        return l;
    }

    private void showHelp(View anchor, String text) {
        if (helpPopup != null) helpPopup.dismiss();
        TextView tv = label(text, 12, Theme.TEXT);
        tv.setLineSpacing(0, 1.18f);
        tv.setPadding(dp(14), dp(12), dp(14), dp(12));
        tv.setBackground(new Plate(density, Theme.CARD_TOP, Theme.CARD, Theme.ACCENT, Theme.ACCENT_HOT, 8));
        int w = Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(320));
        PopupWindow p = new PopupWindow(tv, w, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        p.setOutsideTouchable(true);
        p.setBackgroundDrawable(new ColorDrawable(0));
        p.setElevation(dp(10));
        tv.setOnClickListener(v -> p.dismiss());
        helpPopup = p;
        p.showAsDropDown(anchor, 0, dp(6), Gravity.END);
    }

    /** Wiersz: etykieta + „?” (+ opcjonalnie wartość wyrównana do końca). */
    private LinearLayout labelRow(String name, String help, TextView value) {
        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = label(name, 12, Theme.TEXT);
        n.setMaxWidth(Math.round(getResources().getDisplayMetrics().widthPixels * 0.58f));
        row.addView(n, new LinearLayout.LayoutParams(-2, -2));
        if (help != null) row.addView(helpIcon(help), helpLp());
        View spacer = new View(this);
        row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        if (value != null) row.addView(value);
        return row;
    }

    /** Przycisk na całą szerokość z „?” obok. */
    private View withHelp(TextView button, String help) {
        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(helpIcon(help), helpLp());
        return row;
    }

    // ================================================================ kontrolki

    private interface Fmt { String of(int v); }

    /** Suwak z „?” i przyciskami −/+; invert = w prawo maleje zapisana wartość (czułość). */
    private LinearLayout addSlider(LinearLayout outer, int nameRes, int helpRes, String key,
                           int min, int max, int step, boolean invert, Fmt fmt) {
        LinearLayout parent = vbox();
        outer.addView(parent);
        TextView val = label("", 12, Theme.ACCENT_HOT);
        val.setTypeface(mono);
        lastSliderVal = val;
        parent.addView(labelRow(t(nameRes), t(helpRes), val), lp(-1, -2, 0, 12, 0, 0));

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
        row.addView(s, new LinearLayout.LayoutParams(0, dp(30), 1));
        row.addView(plus);
        parent.addView(row, lp(-1, -2, 0, 2, 0, 0));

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
        // −/+ działają „wizualnie”: minus zawsze w lewo, plus w prawo
        minus.setOnClickListener(v -> s.setProgress(Math.max(0, s.getProgress() - 1)));
        plus.setOnClickListener(v -> s.setProgress(Math.min(s.getMax(), s.getProgress() + 1)));
        autoRepeat(minus);
        autoRepeat(plus);
        return parent;
    }

    private TextView lastSliderVal;

    /** Przytrzymanie −/+ zmienia wartość seriami (coraz szybciej). */
    @SuppressWarnings("ClickableViewAccessibility")
    private void autoRepeat(View b) {
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final int[] n = {0};
        Runnable[] rep = new Runnable[1];
        rep[0] = () -> {
            if (!b.isPressed() || !b.isEnabled()) return;
            b.performClick();
            n[0]++;
            h.postDelayed(rep[0], n[0] < 8 ? 110 : 40);
        };
        b.setOnLongClickListener(v -> { n[0] = 0; h.post(rep[0]); return true; });
    }

    /** Stuknięcie w wartość progu: wpisanie dokładnej liczby dB (co 0,1). */
    private void makeExact(TextView val, String key) {
        val.setPadding(dp(8), dp(4), 0, dp(4));
        val.setPaintFlags(val.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        val.setOnClickListener(v -> {
            android.widget.EditText in = new android.widget.EditText(this);
            in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
            in.setText(String.format(Locale.US, "%.1f", Prefs.getInt(prefs, key) / 10f));
            in.setSelectAllOnFocus(true);
            in.setTextColor(Theme.TEXT);
            LinearLayout box = vbox();
            box.setPadding(dp(20), dp(8), dp(20), 0);
            box.addView(hint(t(R.string.exact_thresh_hint)));
            box.addView(in);
            new android.app.AlertDialog.Builder(this)
                    .setTitle(t(R.string.exact_thresh_title))
                    .setView(box)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        try {
                            float db = Float.parseFloat(in.getText().toString().replace(',', '.').trim());
                            int x = Math.max(30, Math.min(300, Math.round(db * 10f)));
                            Prefs.putInt(prefs, key, x);
                            List<Runnable> g = sliderSync.get(key);
                            if (g != null) for (Runnable r : new ArrayList<>(g)) r.run();
                        } catch (NumberFormatException e) {
                            toast(t(R.string.exact_thresh_hint));
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            in.requestFocus();
        });
    }

    /** Wyszarza i blokuje (albo odblokowuje) widok razem z zawartością. */
    private static void setActive(View v, boolean on) {
        if (v == null) return;
        v.setAlpha(on ? 1f : 0.35f);
        setEnabledDeep(v, on);
    }

    private static void setEnabledDeep(View v, boolean on) {
        v.setEnabled(on);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) setEnabledDeep(g.getChildAt(i), on);
        }
    }

    // zależności od trybu reakcji
    private View holdBox, fadeBox, duckFadeBox, alarmFlashBox;
    /** Suwaki wykrywania — w trybie OTOCZENIE bez alarmu nic nie robią, więc są wyszarzane. */
    private final java.util.List<View> detectDeps = new java.util.ArrayList<>();
    private final java.util.List<View> advDetectDeps = new java.util.ArrayList<>();
    /** Elementy tylko dla trybu MULTIMEDIA (w OTOCZENIU dźwięk i tak jest stale podawany). */
    private final java.util.List<View> mediaDeps = new java.util.ArrayList<>();

    private void applyDetectDeps() {
        boolean ambient = prefs.getInt(Prefs.APP_MODE, 0) == 1;
        boolean on = !ambient || Prefs.getInt(prefs, Prefs.AMB_REACT) != 0;
        for (View v : detectDeps) setActive(v, on);
        for (View v : advDetectDeps) setActive(v, on);
        for (View v : mediaDeps) setActive(v, !ambient);
        if (sensFix != null) sensFix.run();
    }

    private void applyModeDeps() {
        int m = mode();
        boolean ambient = prefs.getInt(Prefs.APP_MODE, 0) == 1;
        setActive(duckFadeBox, m == 0 && !ambient);   // płynne ściszanie — tylko ŚCISZ w MULTIMEDIACH
    }

    private Drawable thumb() {
        GradientDrawable th = new GradientDrawable();
        th.setShape(GradientDrawable.RECTANGLE);
        th.setCornerRadius(dp(3));
        th.setColor(Theme.ACCENT_HOT);
        th.setStroke(dp(2), Theme.light ? 0xFFFFFFFF : Theme.BG);
        th.setSize(dp(11), dp(18));
        return th;
    }

    private Switch addProfileSwitch(LinearLayout parent, int nameRes, int helpRes, String key) {
        Switch sw = makeSwitch(parent, nameRes, helpRes);
        sw.setChecked(Prefs.getBool(prefs, key));
        sw.setOnCheckedChangeListener((b, c) -> Prefs.putBool(prefs, key, c));
        return sw;
    }

    private void addViewSwitch(LinearLayout parent, int nameRes, int helpRes, String key) {
        Switch sw = makeSwitch(parent, nameRes, helpRes);
        sw.setChecked(prefs.getBoolean(key, true));
        sw.setOnCheckedChangeListener((b, c) -> {
            prefs.edit().putBoolean(key, c).apply();
            rebuildProfileViews();
        });
    }

    /** Przełącznik, od którego zależy suwak — wyłączenie wyszarza suwak. */
    private void linkSwitch(Switch sw, String key, View dependent) {
        setActive(dependent, sw.isChecked());
        sw.setOnCheckedChangeListener((b, c) -> {
            Prefs.putBool(prefs, key, c);
            setActive(dependent, c);
        });
    }

    private void addCommonSwitch(LinearLayout parent, int nameRes, int helpRes, String key, boolean def) {
        Switch sw = makeSwitch(parent, nameRes, helpRes);
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setOnCheckedChangeListener((b, c) -> {
            prefs.edit().putBoolean(key, c).apply();
            applyWindowFlags();
        });
    }

    private Switch makeSwitch(LinearLayout parent, int nameRes, int helpRes) {
        LinearLayout row = hbox();
        row.setGravity(Gravity.CENTER_VERTICAL);
        Switch sw = new Switch(this);
        sw.setText(t(nameRes));
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sw.setTextColor(Theme.TEXT);
        sw.setMinHeight(dp(38));
        int[][] st = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(st, new int[]{Theme.ACCENT_HOT, Theme.TEXT_DIM}));
        sw.setTrackTintList(new ColorStateList(st, new int[]{Theme.METER_FILL_MID, Theme.TRACK}));
        // „?” przed przełącznikiem, żeby nie był przyklejony do suwaka przełącznika
        TextView q = helpIcon(t(helpRes));
        LinearLayout.LayoutParams ql = helpLp();
        ql.setMarginStart(0);
        ql.setMarginEnd(dp(10));
        row.addView(q, ql);
        row.addView(sw, new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(row, lp(-1, -2, 0, 6, 0, 0));
        return sw;
    }

    private void addMicChooser(LinearLayout parent) {
        parent.addView(labelRow(t(R.string.s_mic_which), t(R.string.h_mic), null), lp(-1, -2, 0, 10, 0, 2));
        RadioGroup g = new RadioGroup(this);
        RadioButton phone = radio(t(R.string.mic_phone));
        RadioButton headset = radio(t(R.string.mic_headset));
        g.addView(phone);
        g.addView(headset);
        boolean useHeadset = prefs.getInt(Prefs.MIC_SOURCE, Prefs.MIC_PHONE) == Prefs.MIC_HEADSET;
        g.check(useHeadset ? headset.getId() : phone.getId());
        g.setOnCheckedChangeListener((grp, id) -> prefs.edit().putInt(Prefs.MIC_SOURCE,
                id == headset.getId() ? Prefs.MIC_HEADSET : Prefs.MIC_PHONE).apply());
        parent.addView(g);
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
        iv.setContentDescription("Breakdown");
        return iv;
    }

    /** Karta z nagłówkiem; help != null dodaje „?” w nagłówku. */
    private LinearLayout card(LinearLayout parent, String title, String help) {
        LinearLayout c = vbox();
        c.setBackground(new Plate(density, Theme.CARD_TOP, Theme.CARD, Theme.CARD_STROKE,
                Theme.light ? 0 : Theme.accentAlpha(0x66), 14));
        c.setPadding(dp(16), dp(14), dp(16), dp(18));
        LinearLayout head = hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setMinimumHeight(dp(28));
        View mark = new View(this);
        mark.setBackgroundColor(Theme.ACCENT);
        head.addView(mark, new LinearLayout.LayoutParams(dp(3), dp(13)));
        TextView tt = label(title, 12, Theme.TEXT);
        tt.setTypeface(condensed);
        tt.setLetterSpacing(0.2f);
        tt.setPaddingRelative(dp(8), 0, 0, 0);
        head.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        if (help != null) head.addView(helpIcon(help), helpLp());
        c.addView(head);
        if (smoothAnim()) {
            android.animation.LayoutTransition lt = new android.animation.LayoutTransition();
            lt.enableTransitionType(android.animation.LayoutTransition.CHANGING);
            lt.setDuration(180);
            c.setLayoutTransition(lt);
        }
        parent.addView(c, lp(-1, -2, 0, 14, 0, 0));
        return c;
    }

    private boolean smoothAnim() {
        boolean on = prefs == null || !prefs.getBoolean(Prefs.SIMPLE_ANIM, false);
        PowerButton.pulse = on;
        return on;
    }

    /** Wibracja przy dotyku: krótki „tik” przy stuknięciu w dowolny przycisk / przełącznik. */
    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            downX = e.getRawX();
            downY = e.getRawY();
        }
        float slop = 10 * density;
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP && prefs != null
                && prefs.getBoolean(Prefs.HAPTIC, true)
                && Math.abs(e.getRawX() - downX) < slop && Math.abs(e.getRawY() - downY) < slop) {
            View hit = findClickable(getWindow().getDecorView(), (int) e.getRawX(), (int) e.getRawY());
            if (hit != null) hit.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP,
                    android.view.HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
        }
        return super.dispatchTouchEvent(e);
    }

    private final int[] hitLoc = new int[2];
    private float downX, downY;

    private View findClickable(View v, int x, int y) {
        if (v.getVisibility() != View.VISIBLE) return null;
        v.getLocationOnScreen(hitLoc);
        if (x < hitLoc[0] || y < hitLoc[1] || x >= hitLoc[0] + v.getWidth() || y >= hitLoc[1] + v.getHeight()) return null;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View r = findClickable(g.getChildAt(i), x, y);
                if (r != null) return r;
            }
        }
        // przewijane kontenery same są „klikalne” — nie wibruj przy przewijaniu
        if (v.isClickable() && v.isEnabled() && !(v instanceof ScrollView) && !(v instanceof HorizontalScrollView)) return v;
        return null;
    }

    /** Ikona zamiast kreski w nagłówku karty. */
    private void cardIcon(LinearLayout card, int res) {
        LinearLayout head = (LinearLayout) card.getChildAt(0);
        ImageView ic = new ImageView(this);
        Drawable d = getDrawable(res);
        if (d != null) { d = d.mutate(); d.setTint(Theme.ACCENT); }
        ic.setImageDrawable(d);
        head.removeViewAt(0);
        head.addView(ic, 0, new LinearLayout.LayoutParams(dp(16), dp(16)));
    }

    private TextView body(String s) {
        TextView tv = label(s, 12, Theme.TEXT_DIM);
        tv.setLineSpacing(0, 1.18f);
        tv.setPadding(0, dp(8), 0, 0);
        return tv;
    }

    private TextView hint(String s) {
        TextView tv = label(s, 11, Theme.TEXT_FAINT);
        tv.setLineSpacing(0, 1.1f);
        tv.setPadding(0, dp(2), 0, 0);
        return tv;
    }

    private TextView chip() {
        TextView c = label("", 10, Theme.TEXT_DIM);
        c.setTypeface(condensed);
        c.setLetterSpacing(0.1f);
        c.setSingleLine(true);
        c.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
        l.setMargins(dp(3), 0, dp(3), 0);
        c.setLayoutParams(l);
        return c;
    }

    private void setChip(TextView c, String text, boolean ok) {
        if (!text.contentEquals(c.getText())) c.setText(text);
        c.setTextColor(ok ? Theme.OK : Theme.TEXT_DIM);
        Object tag = c.getTag();
        if (!(tag instanceof Boolean) || (Boolean) tag != ok) {
            c.setTag(ok);
            c.setBackground(new Plate(density, Theme.CHIP_BG, Theme.CHIP_BG,
                    ok ? Theme.OK_STROKE : Theme.CARD_STROKE, 0, 5));
        }
    }

    private Plate plate(boolean accent, int cutDp) {
        return accent
                ? new Plate(density, Theme.SEL_BG, Theme.light ? Theme.SEL_BG : Theme.blend(Theme.SEL_BG, Theme.BG, 0.5f),
                        Theme.ACCENT, Theme.ACCENT_HOT, cutDp)
                : new Plate(density, Theme.CTRL, Theme.light ? Theme.CTRL : Theme.BG,
                        Theme.CTRL_STROKE, 0, cutDp);
    }

    private TextView button(String text, int icon, boolean accent) {
        TextView b = label(text, 12, accent ? Theme.SEL_TEXT : Theme.TEXT);
        b.setTypeface(condensed);
        b.setLetterSpacing(0.14f);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(46));
        b.setMaxLines(2);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(plate(accent, 10));
        b.setClickable(true);
        b.setCompoundDrawablePadding(dp(8));
        if (icon != 0) setIcon(b, icon, accent ? Theme.ACCENT_HOT : Theme.ACCENT, 18);
        return b;
    }

    private void setIcon(TextView tv, int res, int color, int sizeDp) {
        Drawable d = getDrawable(res);
        if (d == null) return;
        d = d.mutate();
        d.setTint(color);
        d.setBounds(0, 0, dp(sizeDp), dp(sizeDp));
        tv.setCompoundDrawablesRelative(d, null, null, null);
    }

    /** Tekst sam się zmniejsza, gdy nie mieści się (długie tłumaczenia). */
    private void fitText(TextView tv, int minSp, int maxSp) {
        tv.setAutoSizeTextTypeUniformWithConfiguration(minSp, maxSp, 1, TypedValue.COMPLEX_UNIT_SP);
    }

    private TextView stepBtn(String s) {
        TextView b = label(s, 15, Theme.TEXT);
        b.setGravity(Gravity.CENTER);
        b.setBackground(plate(false, 5));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(32), dp(28)));
        b.setClickable(true);
        return b;
    }

    private TextView label(String s, int sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        return tv;
    }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout hbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        // bez wyrównania do linii tekstu — przyciski z samą ikoną nie „zjeżdżają” w dół i nie są ucinane
        l.setBaselineAligned(false);
        return l;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int top, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(top), dp(r), dp(b));
        return p;
    }

    private LinearLayout.LayoutParams weighted(int startDp, int endDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMarginStart(dp(startDp));
        p.setMarginEnd(dp(endDp));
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
            WindowInsetsController c = getWindow().getDecorView().getWindowInsetsController();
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
            else toast(t(R.string.toast_no_mic));
        } else if (code == REQ_MIC && !hasMic()) {
            toast(t(R.string.toast_perm_settings));
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (req == REQ_EXPORT) {
                Backup.export(this, data.getData());
                toast(t(R.string.toast_exported));
            } else if (req == REQ_IMPORT) {
                Backup.importFrom(this, data.getData());
                toast(t(R.string.toast_imported));
                recreate();
            }
        } catch (Exception e) {
            toast(t(R.string.toast_backup_error));
        }
    }

    private void startListening() {
        ListenService.error = 0;
        ListenService.status = R.string.status_starting;
        try {
            startForegroundService(new Intent(this, ListenService.class));
        } catch (RuntimeException e) {
            ListenService.error = R.string.err_start;
        }
    }

    /** Prosty ekran z raportem awarii — bez motywów i tłumaczeń, żeby sam nie mógł się wywrócić. */
    private void showCrashScreen(String text) {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF111114);
        root.setFitsSystemWindows(true);
        root.setPadding(Math.round(16 * d), Math.round(16 * d), Math.round(16 * d), Math.round(16 * d));
        TextView title = new TextView(this);
        title.setText("Breakdown — crash report");
        title.setTextColor(0xFFFF5A3C);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        root.addView(title);
        TextView info = new TextView(this);
        info.setText("Copy this report and send it to the author.");
        info.setTextColor(0xFFB0B4BC);
        root.addView(info);
        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFFE8E8EC);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        sv.addView(tv);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout row = new LinearLayout(this);
        android.widget.Button copy = new android.widget.Button(this);
        copy.setText("COPY");
        copy.setOnClickListener(v -> {
            android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
            if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Breakdown crash", text));
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        });
        android.widget.Button go = new android.widget.Button(this);
        go.setText("CONTINUE");
        go.setOnClickListener(v -> recreate());
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(go, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(row);
        setContentView(root);
    }

    private void askBatteryExemption() {
        if (!BuildConfig.SENSITIVE) {          // BreakdownX: bez prośby o wyjątek — tylko ustawienia baterii
            try { startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
            catch (RuntimeException ignored) { }
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    // ================================================================ aktualizacje

    private static boolean promptedThisSession;

    private void checkUpdates(boolean manual) {
        if (manual) updateBtn.setText(t(R.string.btn_checking));
        Updater.check(this, (newer, error) -> {
            if (isFinishing()) return;
            if (error != null) {
                updateBtn.setText(t(R.string.btn_check_updates));
                if (manual) toast(error);
                return;
            }
            if (newer == null) {
                updateBtn.setText(t(R.string.btn_check_updates));
                updateInfo.setText(t(R.string.upd_latest, Updater.installedName(this)));
                return;
            }
            pendingRelease = newer;
            String v = Updater.versionName(newer.versionCode);
            if (!manual && onboarding == null && !promptedThisSession) {
                promptedThisSession = true;
                dialog().setTitle(t(R.string.dlg_update_title))
                        .setMessage(t(R.string.dlg_update_msg, v, Updater.installedName(this)))
                        .setPositiveButton(t(R.string.btn_update_now), (d, w) -> startUpdate())
                        .setNegativeButton(t(R.string.btn_later), null)
                        .show();
            }
            updateBanner.setText(t(R.string.btn_install, v));
            updateBanner.setVisibility(View.VISIBLE);
            updateBtn.setText(t(R.string.btn_install, v));
            updateInfo.setText(t(R.string.upd_available, Updater.installedName(this), v));
        });
    }

    private void startUpdate() {
        if (pendingRelease == null || installing) return;
        if (!BuildConfig.SENSITIVE) {          // BreakdownX: pobranie przez przeglądarkę, instalujesz sam
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(pendingRelease.apkUrl)));
            } catch (RuntimeException ignored) { }
            return;
        }
        if (!getPackageManager().canRequestPackageInstalls()) {
            toast(t(R.string.toast_allow_install));
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        installing = true;
        Updater.install(this, pendingRelease, new Updater.ProgressCallback() {
            @Override public void progress(int percent) {
                String s = t(R.string.downloading, percent);
                updateBanner.setText(s);
                updateBtn.setText(s);
            }
            @Override public void done(String error) {
                installing = false;
                String s = t(error != null ? R.string.btn_retry : R.string.btn_confirm_install);
                if (error != null) toast(error);
                updateBanner.setText(s);
                updateBtn.setText(s);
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

    private int seenCalibration = ListenService.calibrationSeq;

    private void refresh() {
        if (power == null) return;
        for (TextView hintV : new TextView[]{volLowHint, volLowHint2}) {
            if (hintV == null || !hintV.isShown()) continue;
            android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
            int mx = Math.max(1, am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC));
            String vh = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) * 100 / mx < 35
                    ? t(R.string.amb_vol_low) : "";
            if (!vh.contentEquals(hintV.getText())) hintV.setText(vh);
        }
        if (ambLatency2 != null && ambLatency2.isShown()) {
            String lt2 = ListenService.running && ListenService.passLatencyMs > 0f
                    ? t(R.string.amb_latency, Math.round(ListenService.passLatencyMs)) : "";
            if (!lt2.contentEquals(ambLatency2.getText())) ambLatency2.setText(lt2);
        }
        if (ambLatency != null && ambLatency.isShown()) {
            String lt = "";
            if (ListenService.running && ListenService.passLatencyMs > 0f) {
                lt = t(R.string.amb_latency, Math.round(ListenService.passLatencyMs));
            }
            if (ListenService.running && ListenService.passBluetooth) lt = (lt.isEmpty() ? "" : lt + "\n") + t(R.string.amb_bt_warn);
            if (!lt.contentEquals(ambLatency.getText())) ambLatency.setText(lt);
        }
        if (replayBox != null) {
            boolean show = BuildConfig.REPLAY && ListenService.running && prefs.getBoolean(Prefs.REPLAY, false) && Replay.has();
            replayBox.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show && replayShown != Replay.version) {
                replayShown = Replay.version;
                fillReplays();
            }
            SeekBar rb = replayBars.get(Replay.curTime);
            if (rb != null && !rb.isPressed()) rb.setProgress(Math.round(Replay.progress() * 1000));
        }
        if (testSwitch != null) {
            String tc = t(R.string.s_test_mode);
            if (ListenService.testMode && ListenService.running) tc += "  ·  " + t(R.string.test_hits, ListenService.testHits);
            if (!tc.contentEquals(testSwitch.getText())) testSwitch.setText(tc);
        }
        if (ListenService.calibrationSeq != seenCalibration) {
            seenCalibration = ListenService.calibrationSeq;
            for (List<Runnable> g : sliderSync.values()) for (Runnable r : new ArrayList<>(g)) r.run();
            toast(t(R.string.toast_calibrated, String.format(Locale.US, "%.0f", ListenService.calFloorDb),
                    String.format(Locale.US, "%.1f", ListenService.calThreshDb)));
            if (envRow != null) fillEnvRow();
            if (pendingEnvSave) {
                pendingEnvSave = false;
                askEnvName(Math.round(ListenService.calFloorDb), Math.round(ListenService.calThreshDb * 10f));
            }
        }
        boolean on = ListenService.running;
        boolean paused = on && ListenService.listenPaused;
        boolean voice = on && !paused && ListenService.voiceNow;
        power.set(on, voice, paused);
        boolean monOpen = meter != null && meter.isShown();
        if (monOpen) {
            float trig = ListenService.triggerDb;
            if (!on) {                       // podgląd: typowe tło + próg z ustawień
                float fl = ListenService.calFloorDb > -89f && ListenService.calFloorDb < -25f ? ListenService.calFloorDb : -62f;
                trig = fl + Prefs.getInt(prefs, Prefs.THRESH_X10) / 10f;
            }
            meter.set(on, ListenService.levelDb, ListenService.floorDb, trig, voice);
        }

        int err = ListenService.error;
        int st;
        if (!on) st = err != 0 ? err : R.string.status_off;
        else if (ListenService.calibrating) st = R.string.status_calibrating;
        else st = ListenService.status != 0 ? ListenService.status : R.string.status_listening;
        String s;
        long left = ListenService.restoreAtMs - android.os.SystemClock.elapsedRealtime();
        if (on && ListenService.ducked && ListenService.restoreAtMs > 0
                && (st == R.string.status_voice_ducked
                    || (st == R.string.status_voice_paused && !Prefs.getBool(prefs, Prefs.PAUSE_HOLD)))) {
            String sec = String.format(Locale.US, "%.1f", Math.max(0, left) / 1000f);
            s = t(st == R.string.status_voice_ducked ? R.string.status_ducked_cd : R.string.status_paused_cd, sec);
        } else if (st == R.string.status_test_hit) {
            s = t(st, ListenService.testHits);
        } else {
            s = t(st);
        }
        if (on && ListenService.ducked && ListenService.soundType > 0 && Prefs.getBool(prefs, Prefs.SOUND_TYPES)) {
            int[] tn = {0, R.string.s_type_speech, R.string.s_type_cry, R.string.s_type_tone, R.string.s_type_knock};
            s = s + " · " + t(tn[ListenService.soundType]);
        }
        s = t(R.string.status_label, s).toUpperCase(Locale.getDefault());
        if (!s.contentEquals(statusText.getText())) statusText.setText(s);
        statusText.setTextColor(on && ListenService.ducked ? Theme.ACCENT_HOT
                : (!on && err != 0 ? Theme.ACCENT : Theme.TEXT_DIM));

        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        boolean playing = am != null && am.isMusicActive();
        if (playing != lastPaused || pauseBtn.getTag() == null) {
            lastPaused = playing;
            pauseBtn.setTag(Boolean.TRUE);
            pauseBtn.setText(t(playing ? R.string.btn_music_pause : R.string.btn_music_play));
            centerTabContent(pauseBtn);
            setIcon(pauseBtn, playing ? R.drawable.ic_pause : R.drawable.ic_play, Theme.ACCENT, playIconSize);
        }
        if (volBar != null && !volTouching && am != null) {
            int cur = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
            if (volBar.getProgress() != cur) volBar.setProgress(cur);
        }

        if (sleepInfo != null) {
            String si = "";
            if (ListenService.sleepFading) si = t(R.string.status_sleep_fading);
            else if (on && ListenService.sleepAtMs > 0) {
                long sleepLeft = ListenService.sleepAtMs - android.os.SystemClock.elapsedRealtime();
                si = t(R.string.sleep_left, duration(Math.max(0, sleepLeft) + 59_999));
            }
            if (!si.contentEquals(sleepInfo.getText())) {
                sleepInfo.setText(si);
                if (si.isEmpty() && ListenService.sleepMinutes == 0 && sleepSeg.getChildCount() > 0) paintSleep();
            }
        }

        boolean showText = readout != null && monOpen && prefs.getBoolean(Prefs.MONITOR_TEXT, true);
        if (readout != null) readout.setVisibility(showText ? View.VISIBLE : View.GONE);
        if (showText) {
            if (on) {
                boolean rejected = System.currentTimeMillis() - ListenService.lastRejectMs < 1200;
                String r = String.format(Locale.US, getString(R.string.readout),
                        ListenService.levelDb, ListenService.floorDb, ListenService.triggerDb, ListenService.voicing);
                String l2 = (ListenService.adaptiveOn ? "≈ " + t(R.string.adaptive_flag) : "")
                        + (rejected ? (ListenService.adaptiveOn ? "   " : "") + t(R.string.noise_rejected) : "");
                readout.setText(l2.isEmpty() ? r : r + "\n" + l2);
            } else {
                readout.setText(t(R.string.meter_legend));
            }
        }
        if (on) {
            setChip(chipMic, t(ListenService.usingHeadsetMic ? R.string.chip_mic_headset
                    : R.string.chip_mic_phone), true);
            setChip(chipPhones, t(ListenService.headphonesOn ? R.string.chip_phones_ok
                    : R.string.chip_no_phones), ListenService.headphonesOn);
            setChip(chipMusic, t(ListenService.musicOn ? R.string.chip_music_on
                    : R.string.chip_silence), ListenService.musicOn);
        } else {
            setChip(chipMic, t(R.string.chip_mic), false);
            setChip(chipPhones, t(R.string.chip_phones), false);
            setChip(chipMusic, t(R.string.chip_music), false);
        }
    }
}
