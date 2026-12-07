package pl.sciszacz;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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
    private static final float METER_MIN = -80f, METER_MAX = -10f;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    private Button toggle;
    private TextView statusText, levelText;
    private ProgressBar meter;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.get(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Ściszacz");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView intro = text("Mikrofon telefonu nasłuchuje. Gdy ktoś do Ciebie mówi, "
                + "muzyka w słuchawkach się ścisza, a po chwili ciszy wraca.", 15);
        intro.setPadding(0, dp(6), 0, dp(16));
        root.addView(intro);

        toggle = new Button(this);
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        toggle.setOnClickListener(v -> onToggle());
        root.addView(toggle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64)));

        statusText = text("", 16);
        statusText.setTypeface(Typeface.DEFAULT_BOLD);
        statusText.setPadding(0, dp(12), 0, dp(4));
        root.addView(statusText);

        meter = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        meter.setMax(1000);
        root.addView(meter, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(16)));

        levelText = text("", 13);
        levelText.setPadding(0, dp(4), 0, dp(20));
        root.addView(levelText);

        addMicChooser(root);

        addSlider(root, "Czułość", Prefs.SENSITIVITY, 1, 10, Prefs.DEF_SENSITIVITY,
                v -> v + " / 10  (próg " + Math.round(Prefs.thresholdDb(v)) + " dB nad tłem)");
        addSlider(root, "Ścisz do", Prefs.DUCK_PERCENT, 0, 80, Prefs.DEF_DUCK_PERCENT,
                v -> v == 0 ? "wycisz całkiem" : v + "% głośności");
        addSlider(root, "Wróć po ciszy", Prefs.HOLD_SECONDS, 1, 15, Prefs.DEF_HOLD_SECONDS,
                v -> v + " s");

        addSwitch(root, "Pauzuj zamiast ściszać", Prefs.PAUSE_MODE, false);
        addSwitch(root, "Działaj tylko z podłączonymi słuchawkami", Prefs.HEADPHONES_ONLY, true);

        TextView tips = text("Wskazówki:\n"
                + "• Pasek pokazuje, co słyszy mikrofon. Jeśli muzyka ścisza się bez powodu, "
                + "zmniejsz czułość; jeśli nie reaguje na mowę — zwiększ.\n"
                + "• Telefon nie może leżeć głęboko w kieszeni ani torbie — mikrofon musi słyszeć otoczenie.\n"
                + "• Aby Samsung nie wyłączał aplikacji: Ustawienia → Bateria → Limity użycia w tle → "
                + "Nigdy nieusypiane aplikacje → dodaj Ściszacz.\n"
                + "• Zielona kropka w rogu ekranu oznacza, że mikrofon jest używany — to normalne.", 13);
        tips.setPadding(0, dp(24), 0, 0);
        root.addView(tips);

        setContentView(scroll);
    }

    // ------------------------------------------------------------ widżety

    private interface Label { String of(int v); }

    private void addSlider(LinearLayout root, String name, String key, int min, int max, int def,
                           Label label) {
        TextView t = text("", 15);
        t.setPadding(0, dp(12), 0, 0);
        root.addView(t);
        SeekBar s = new SeekBar(this);
        s.setMax(max - min);
        int value = prefs.getInt(key, def);
        s.setProgress(value - min);
        t.setText(name + ": " + label.of(value));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int v = p + min;
                t.setText(name + ": " + label.of(v));
                prefs.edit().putInt(key, v).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });
        root.addView(s);
    }

    private void addMicChooser(LinearLayout root) {
        TextView t = text("Który mikrofon słucha", 15);
        t.setPadding(0, dp(4), 0, 0);
        root.addView(t);
        RadioGroup g = new RadioGroup(this);
        RadioButton phone = new RadioButton(this);
        phone.setId(View.generateViewId());
        phone.setText("Mikrofon telefonu");
        RadioButton headset = new RadioButton(this);
        headset.setId(View.generateViewId());
        headset.setText("Mikrofon słuchawek (przewodowe / USB-C)");
        g.addView(phone);
        g.addView(headset);
        boolean useHeadset = prefs.getInt(Prefs.MIC_SOURCE, Prefs.MIC_PHONE) == Prefs.MIC_HEADSET;
        g.check(useHeadset ? headset.getId() : phone.getId());
        g.setOnCheckedChangeListener((grp, id) -> prefs.edit().putInt(Prefs.MIC_SOURCE,
                id == headset.getId() ? Prefs.MIC_HEADSET : Prefs.MIC_PHONE).apply());
        root.addView(g);
        TextView note = text("Mikrofon słuchawek Bluetooth nie jest obsługiwany: jego użycie "
                + "przełącza słuchawki w tryb rozmowy i muzyka gra wtedy dużo gorzej. "
                + "Jeśli słuchawki nie mają mikrofonu, aplikacja sama użyje mikrofonu telefonu.", 12);
        root.addView(note);
    }

    private void addSwitch(LinearLayout root, String name, String key, boolean def) {
        Switch sw = new Switch(this);
        sw.setText(name);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setPadding(0, dp(14), 0, dp(6));
        sw.setOnCheckedChangeListener((b, checked) -> prefs.edit().putBoolean(key, checked).apply());
        root.addView(sw);
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setGravity(Gravity.START);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ------------------------------------------------------------ start / stop

    private void onToggle() {
        if (ListenService.running) {
            startService(new Intent(this, ListenService.class).setAction(ListenService.ACTION_STOP));
            ui.postDelayed(this::refresh, 300);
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
        if (need.isEmpty()) {
            startListening();
        } else {
            requestPermissions(need.toArray(new String[0]), REQ_PERMS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_PERMS) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening();
        } else {
            Toast.makeText(this, "Bez dostępu do mikrofonu aplikacja nie zadziała",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void startListening() {
        ListenService.error = null;
        ListenService.status = "Uruchamianie…";
        startForegroundService(new Intent(this, ListenService.class));
        ui.postDelayed(this::refresh, 300);
    }

    // ------------------------------------------------------------ odświeżanie

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            ui.postDelayed(this, 100);
        }
    };

    private void refresh() {
        boolean on = ListenService.running;
        toggle.setText(on ? "Zatrzymaj nasłuch" : "Włącz nasłuch");
        String s = ListenService.status;
        String err = ListenService.error;
        if (on) {
            statusText.setText(s == null || s.isEmpty() ? "Nasłuchuję…" : s);
        } else {
            statusText.setText(err != null ? err : "Wyłączony");
        }

        float lvl = ListenService.levelDb;
        float frac = (lvl - METER_MIN) / (METER_MAX - METER_MIN);
        meter.setProgress(on ? Math.round(Math.max(0f, Math.min(1f, frac)) * 1000) : 0);

        if (on) {
            float floor = Math.max(ListenService.floorDb, -65f);
            levelText.setText(String.format(Locale.US,
                    "Poziom: %.0f dB   tło: %.0f dB   reaguje od: %.0f dB\n%s",
                    lvl, floor, floor + ListenService.thresholdDb, ListenService.micLabel));
        } else {
            levelText.setText("");
        }
        statusText.setTextColor(ListenService.ducked ? 0xFFFF9800 : levelText.getCurrentTextColor());
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
    }
}
