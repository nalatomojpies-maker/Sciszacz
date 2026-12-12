package pl.sciszacz;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.KeyEvent;

/**
 * Usługa pierwszoplanowa: działa w tle (także przy wygaszonym ekranie),
 * nasłuchuje mikrofonem i gdy wykryje głos, ścisza (albo pauzuje) muzykę.
 */
public class ListenService extends Service implements SharedPreferences.OnSharedPreferenceChangeListener {

    static final String ACTION_STOP = "pl.sciszacz.STOP";
    static final String ACTION_STOP_RING = "pl.sciszacz.STOP_RING";
    static final String ACTION_REPLAY = "pl.sciszacz.REPLAY";
    static final String ACTION_TOGGLE = "pl.sciszacz.TOGGLE";   // wstrzymaj / wznów nasłuch
    static final String ACTION_RESTORE = "pl.sciszacz.RESTORE"; // przywróć muzykę teraz
    private static final String CHANNEL_ID = "listen";
    private static final int NOTIF_ID = 1;

    private static final int SAMPLE_RATE = 16000;
    private static final int FRAME = 320;           // 20 ms
    private static final int FRAME_MS = 20;

    // ---- stan widoczny dla ekranu aplikacji
    static volatile boolean running = false;
    static volatile float levelDb = -90f;
    static volatile float floorDb = -90f;
    static volatile float triggerDb = -50f;   // poziom, od którego reaguje
    static volatile boolean voiceNow = false; // głos wykryty teraz (nawet bez muzyki)
    static volatile boolean ducked = false;
    static volatile boolean headphonesOn = false;
    static volatile boolean musicOn = false;
    static volatile boolean usingHeadsetMic = false;
    static volatile boolean calibrating = false;
    static volatile int status = 0;        // R.string.* (0 = brak)
    static volatile int error = 0;         // R.string.* (0 = brak)
    static volatile boolean recalibrate = false;
    static volatile boolean listenPaused = false;  // nasłuch wstrzymany (usługa działa)
    static volatile boolean forceRestore = false;
    static volatile long restoreAtMs = 0;
    static volatile int calibrationSeq = 0;        // rośnie po każdej ręcznej kalibracji
    static volatile float calFloorDb, calThreshDb;          // elapsedRealtime powrotu dźwięku (0 = brak)
    static volatile float voicing = 0f;       // 0..1, jak bardzo dźwięk przypomina głos
    /** Rozpoznany rodzaj ostatniego dźwięku (0 brak, 1 mowa, 2 płacz, 3 dzwonek/alarm, 4 stukanie). */
    static volatile int soundType = 0;
    static final int T_SPEECH = 1, T_CRY = 2, T_TONE = 3, T_KNOCK = 4;
    static volatile long lastRejectMs = 0;    // kiedy ostatnio odrzucono hałas (wall clock)

    // ---- ustawienia
    private volatile float thresholdDb;
    private volatile int triggerFrames;
    private volatile float gateDb;
    private volatile float floorRise;
    private volatile int lowCut, highCut;
    private volatile int duckPercent;
    private volatile long holdMs;
    private volatile int fadeMs;
    private volatile int duckFadeMs;
    private volatile boolean pauseMode, pauseHold, vibrate, headphonesOnly;
    private volatile int micSource;
    private volatile boolean wakeScreen;
    private volatile boolean passEnabled;
    private volatile boolean sleepPause, autoOffUnplugged;
    private volatile boolean alarmMode, alarmFlash;
    // tryb OTOCZENIE
    private volatile boolean ambientMode, ambAlarm;
    private volatile int ambGainDb = 12, ambLow = 150, ambHigh = 6000, ambLimitDb = -6, ambGate = 3, ambNr = 5;
    /** Niskie opóźnienie: mikrofon i odsłuch w 48 kHz, porcje po 5 ms (mniej echa). */
    /** Poziom opóźnienia odsłuchu: 0 najniższe (2,5 ms porcje), 1 standard (5 ms), 2 jakość (10 ms). */
    private volatile int latLevel = 1;
    /** Telefon nie otworzył mikrofonu w 48 kHz / trybie na żywo — używaj bezpiecznych ustawień. */
    private boolean force16k, noPerfSource;
    private volatile int ambReact, ambBoostDb = 10, ambHoldMs = 3000;
    /** Dla ekranu: zmierzone opóźnienie odsłuchu (ms) i czy dźwięk idzie przez Bluetooth. */
    static volatile float passLatencyMs = 0f;
    static volatile boolean passBluetooth;
    private int ioRate = SAMPLE_RATE;
    private volatile int autoOffDelayS = 30;
    static volatile boolean ambientOn;                  // dla ekranu
    private long lastAlarmMs;
    private volatile int beepSamples;                    // ile próbek sygnału alarmowego zostało
    private int beepPhase;
    private static final String ALARM_CHANNEL = "alarm";
    static final int ALARM_NOTIF_ID = 2;
    private volatile boolean alarmVibrate = true, alarmBeep = true, alarmRing, alarmFullscreen;
    private static android.media.Ringtone ring;
    private static final android.os.Handler ringHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    /** Alarm trwa (wibracja i dźwięk powtarzają się), dopóki ktoś nie wyłączy monitu. */
    static volatile boolean alarmActive;
    private static final long ALARM_MAX_MS = 15 * 60_000L;   // bezpiecznik: najwyżej 15 min

    /** Wyłącza trwający alarm: dzwonek, powtarzane wibracje i sygnały. */
    static void stopRing() {
        alarmActive = false;
        ringHandler.removeCallbacksAndMessages(null);
        try { if (ring != null) ring.stop(); } catch (Exception ignored) { }
        ring = null;
    }

    private void startRing() {
        ringHandler.post(() -> {
            try {
                stopRing();
                android.net.Uri u = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM);
                if (u == null) u = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION);
                ring = android.media.RingtoneManager.getRingtone(this, u);
                if (ring == null) return;
                ring.setAudioAttributes(new android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                if (Build.VERSION.SDK_INT >= 28) ring.setLooping(true);
                ring.play();
            } catch (Exception ignored) { }
        });
    }

    /** Co kilka sekund: wibracja i sygnał w słuchawkach, aż do wyłączenia monitu. */
    private void scheduleAlarmRepeat(long startedAt) {
        ringHandler.postDelayed(() -> {
            if (!alarmActive || !running) return;
            if (SystemClock.elapsedRealtime() - startedAt > ALARM_MAX_MS) { stopRing(); return; }
            if (alarmVibrate && vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0, 500, 250, 500, 250, 800}, -1));
            }
            if (alarmBeep) beepSamples = SAMPLE_RATE * 2;
            if (alarmRing && Build.VERSION.SDK_INT < 28 && ring != null && !ring.isPlaying()) {
                try { ring.play(); } catch (Exception ignored) { }
            }
            scheduleAlarmRepeat(startedAt);
        }, 6_000);
    }
    private long unpluggedSince;
    private volatile int passGainDb;
    private volatile boolean adaptive;
    private volatile int adaptSpeed = 5;
    static volatile boolean adaptiveOn;
    static volatile float adaptBase = Float.NaN;
    // tryb snu
    static volatile int sleepMinutes = 0;               // wybrane minuty (0 = wył.)
    static volatile long sleepAtMs = 0;                 // elapsedRealtime wyłączenia (0 = brak)
    static volatile boolean sleepFading = false;
    // tryb próby
    static volatile boolean testMode = false;
    static volatile int testHits = 0;
    private boolean testActive;
    private long duckStartMs, lastRejectLog;        // górna granica tła (p90) dla ekranu                 // dla ekranu (oznaczenie w monitorze)
    private volatile boolean impulseFilter;
    private volatile boolean soundTypes, hearProtect, replayOn, shakeOn, replayHp;
    /** Potrząśnięcie: MULTIMEDIA — pauza i słyszysz otoczenie; OTOCZENIE — wycisz wzmacnianie. */
    static volatile boolean shakeHold;
    private boolean shakeWasPlaying;
    private android.hardware.SensorManager sensors;
    private long lastShakeMs, shakePeakMs;
    private int shakePeaks;
    private final android.hardware.SensorEventListener shakeListener = new android.hardware.SensorEventListener() {
        @Override public void onSensorChanged(android.hardware.SensorEvent e) {
            float x = e.values[0], y = e.values[1], z = e.values[2];
            double g = Math.sqrt(x * x + y * y + z * z) / 9.81;
            long now = SystemClock.elapsedRealtime();
            if (g > 2.3) {                                  // wyraźne szarpnięcie
                if (now - shakePeakMs > 120) {
                    shakePeaks = now - shakePeakMs < 700 ? shakePeaks + 1 : 1;
                    shakePeakMs = now;
                }
                if (shakePeaks >= 3 && now - lastShakeMs > 1500) {   // 3 szarpnięcia = potrząśnięcie
                    lastShakeMs = now;
                    shakePeaks = 0;
                    onShake();
                }
            }
        }
        @Override public void onAccuracyChanged(android.hardware.Sensor s, int a) { }
    };

    private void registerShake() {
        if (sensors == null) sensors = getSystemService(android.hardware.SensorManager.class);
        if (sensors == null) return;
        sensors.unregisterListener(shakeListener);
        if (shakeOn && running) {
            android.hardware.Sensor acc = sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER);
            if (acc != null) sensors.registerListener(shakeListener, acc, android.hardware.SensorManager.SENSOR_DELAY_GAME, main);
        } else if (shakeHold) {
            shakeHold = false;
        }
    }

    private void onShake() {
        shakeHold = !shakeHold;
        if (!ambientMode) {
            if (shakeHold) {
                shakeWasPlaying = am.isMusicActive();
                if (shakeWasPlaying) sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
            } else if (shakeWasPlaying) {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
                shakeWasPlaying = false;
            }
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(shakeHold ? VibrationEffect.createOneShot(80, 200)
                    : VibrationEffect.createWaveform(new long[]{0, 60, 90, 60}, -1));
        }
        status = shakeHold ? (ambientMode ? R.string.status_shake_mute : R.string.status_shake) : idleStatus();
        EventLog.add(this, 'K', shakeHold ? "1" : "0");
        updateNotification();
    }
    private volatile int hearLimitMin = 60;
    private final boolean[] typeOn = new boolean[5];
    // cechy bieżącego dźwięku: ton podstawowy i dźwięczność z ostatnich ramek
    private final float[] burstF0 = new float[16], burstV = new float[16];
    private int burstN, lastLag;
    private volatile float voicingMin;   // próg dźwięczności
    private volatile int impulseHoldFrames;

    private AudioManager am;
    private Vibrator vibrator;
    private Handler main;
    private Thread worker;
    private volatile boolean stopFlag;

    // ---- stan ściszenia (tylko wątek główny)
    private int savedVolume = -1;
    private int duckedVolume = -1;
    private boolean pausedByUs = false;

    @Override
    public void onCreate() {
        super.onCreate();
        am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        vibrator = getSystemService(Vibrator.class);
        main = new Handler(Looper.getMainLooper());
        SharedPreferences p = Prefs.get(this);
        p.registerOnSharedPreferenceChangeListener(this);
        loadPrefs(p);
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private void loadPrefs(SharedPreferences p) {
        // wartości zawsze w poprawnych zakresach (także po imporcie kopii czy zmianie wersji)
        thresholdDb = clamp(Prefs.getInt(p, Prefs.THRESH_X10), 30, 300) / 10f;
        triggerFrames = Math.max(1, clamp(Prefs.getInt(p, Prefs.MIN_VOICE_MS), 40, 800) / FRAME_MS);
        gateDb = Prefs.getInt(p, Prefs.GATE_DB);
        floorRise = 0.0006f * Prefs.getInt(p, Prefs.FLOOR_SPEED);
        lowCut = Prefs.getInt(p, Prefs.LOW_CUT);
        highCut = Prefs.getInt(p, Prefs.HIGH_CUT);
        duckPercent = clamp(Prefs.getInt(p, Prefs.DUCK_PERCENT), 0, 80);
        holdMs = clamp(Prefs.getInt(p, Prefs.HOLD_MS), 500, 15000);
        fadeMs = clamp(Prefs.getInt(p, Prefs.FADE_MS), 0, 10000);
        duckFadeMs = clamp(Prefs.getInt(p, Prefs.DUCK_FADE_MS), 0, 5000);
        pauseMode = Prefs.getBool(p, Prefs.PAUSE_MODE);
        alarmMode = false;   // ustawiane niżej: alarm istnieje tylko w trybie OTOCZENIE
        alarmFlash = Prefs.getBool(p, Prefs.ALARM_FLASH);
        alarmVibrate = Prefs.getBool(p, Prefs.ALARM_VIBRATE);
        alarmBeep = Prefs.getBool(p, Prefs.ALARM_BEEP);
        alarmRing = Prefs.getBool(p, Prefs.ALARM_RING);
        alarmFullscreen = BuildConfig.FULLSCREEN && Prefs.getBool(p, Prefs.ALARM_FULLSCREEN);
        ambientMode = p.getInt(Prefs.APP_MODE, 0) == 1;
        ambientOn = ambientMode;
        ambAlarm = false;
        ambGainDb = clamp(Prefs.getInt(p, Prefs.AMB_GAIN), 0, 40);
        ambLow = Prefs.getInt(p, Prefs.AMB_LOW);
        ambHigh = Prefs.getInt(p, Prefs.AMB_HIGH);
        ambLimitDb = clamp(Prefs.getInt(p, Prefs.AMB_LIMIT), -30, -1);
        ambGate = Prefs.getInt(p, Prefs.AMB_GATE);
        ambAlarm = Prefs.getInt(p, Prefs.AMB_REACT) == 2;
        alarmMode = ambientMode && ambAlarm;
        ambNr = Prefs.getInt(p, Prefs.AMB_NR);
        ambReact = Prefs.getInt(p, Prefs.AMB_REACT);
        ambBoostDb = clamp(Prefs.getInt(p, Prefs.AMB_BOOST), 0, 20);
        ambHoldMs = Prefs.getInt(p, Prefs.AMB_HOLD);
        latLevel = Math.max(0, Math.min(2, Prefs.getInt(p, Prefs.AMB_LATENCY)));
        autoOffDelayS = Prefs.getInt(p, Prefs.AUTO_OFF_DELAY_S);
        pauseHold = Prefs.getBool(p, Prefs.PAUSE_HOLD);
        vibrate = Prefs.getBool(p, Prefs.VIBRATE);
        headphonesOnly = p.getBoolean(Prefs.HEADPHONES_ONLY, true);
        micSource = p.getInt(Prefs.MIC_SOURCE, Prefs.MIC_PHONE);
        wakeScreen = p.getBoolean(Prefs.WAKE_SCREEN, false);
        sleepPause = p.getBoolean(Prefs.SLEEP_PAUSE, true);
        autoOffUnplugged = p.getBoolean(Prefs.AUTO_OFF_UNPLUGGED, true);
        passEnabled = Prefs.getBool(p, Prefs.PASSTHROUGH);
        passGainDb = Prefs.getInt(p, Prefs.PASS_GAIN_DB);
        adaptive = Prefs.getBool(p, Prefs.ADAPTIVE);
        adaptSpeed = Prefs.getInt(p, Prefs.FLOOR_SPEED);
        adaptiveOn = adaptive;
        impulseFilter = Prefs.getBool(p, Prefs.IMPULSE_FILTER);
        soundTypes = Prefs.getBool(p, Prefs.SOUND_TYPES);
        typeOn[T_SPEECH] = Prefs.getBool(p, Prefs.TYPE_SPEECH);
        typeOn[T_CRY] = Prefs.getBool(p, Prefs.TYPE_CRY);
        typeOn[T_TONE] = Prefs.getBool(p, Prefs.TYPE_TONE);
        typeOn[T_KNOCK] = Prefs.getBool(p, Prefs.TYPE_KNOCK);
        hearProtect = p.getBoolean(Prefs.HEAR_PROTECT, true);
        replayOn = BuildConfig.REPLAY && p.getBoolean(Prefs.REPLAY, false);
        Replay.preSec = Prefs.getInt(p, Prefs.REPLAY_PRE);
        Replay.postSec = Prefs.getInt(p, Prefs.REPLAY_POST);
        Replay.maxClips = Prefs.getInt(p, Prefs.REPLAY_COUNT);
        Replay.fullEvent = p.getBoolean(Prefs.REPLAY_FULL, false);
        Replay.holdSec = Math.max(1, Prefs.getInt(p, Prefs.HOLD_MS) / 1000);
        Replay.preSec = Math.min(Replay.preSec, Math.max(1, Replay.holdSec));
        Replay.trim();
        if (!replayOn) Replay.clear();
        boolean sh = p.getBoolean(Prefs.SHAKE, false);
        if (sh != shakeOn) { shakeOn = sh; if (main != null) main.post(this::registerShake); }
        hearLimitMin = Prefs.getInt(p, Prefs.HEAR_LIMIT_MIN);
        int fs = Prefs.getInt(p, Prefs.FILTER_STRENGTH);
        voicingMin = 0.25f + 0.05f * fs;          // 1 -> 0.30, 10 -> 0.75
        impulseHoldFrames = 2 + fs / 2;           // 40..140 ms ignorowania po huku
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        loadPrefs(p);
        if (key != null && (key.equals(Prefs.ACTIVE_PROFILE) || key.startsWith("pname_"))) {
            main.post(this::updateNotification);
            main.post(() -> BreakdownWidget.update(this));
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_REPLAY.equals(action)) {
            Replay.playLatest(this);
            return START_STICKY;
        }
        if (ACTION_STOP_RING.equals(action)) {
            stopRing();
            getSystemService(NotificationManager.class).cancel(ALARM_NOTIF_ID);
            if (!running) { stopSelf(); return START_NOT_STICKY; }
            return START_STICKY;
        }
        if (ACTION_STOP.equals(action)) {
            Prefs.get(this).edit().putBoolean(Prefs.WAS_RUNNING, false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (worker != null && ACTION_TOGGLE.equals(action)) {
            setPaused(!listenPaused);
            return START_STICKY;
        }
        if (worker != null && ACTION_RESTORE.equals(action)) {
            forceRestore = true;
            return START_STICKY;
        }
        listenPaused = false;

        try {
            Notification n = buildNotification();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (RuntimeException e) {
            error = R.string.err_fgs;
            stopSelf();
            return START_NOT_STICKY;
        }

        Prefs.get(this).edit().putBoolean(Prefs.WAS_RUNNING, true).apply();
        if (worker == null) {
            main.post(() -> BreakdownWidget.update(this));
            BatteryStats.sessionStart(this);   // jeden odczyt poziomu baterii, bez pracy w tle
            sleepAtMs = sleepMinutes > 0 ? SystemClock.elapsedRealtime() + sleepMinutes * 60_000L : 0;
            EventLog.add(this, 'S', null);
            getSystemService(NotificationManager.class).cancel(PlugReceiver.NOTIF_ID);
            unpluggedSince = 0;
            stopFlag = false;
            running = true;
            main.post(this::registerShake);
            worker = new Thread(this::listenLoop, "breakdown-mic");
            worker.start();
        }
        // Gdy system zabije usługę, spróbuje ją wskrzesić.
        return START_STICKY;
    }

    /** Wstrzymanie nasłuchu bez wyłączania usługi (wywoływane w wątku głównym). */
    static void requestToggle(Context c) {
        c.startService(new Intent(c, ListenService.class).setAction(ACTION_TOGGLE));
    }

    private void setPaused(boolean p) {
        listenPaused = p;
        if (p && ducked) forceRestore = true;
        status = p ? R.string.status_paused : idleStatus();
        updateNotification();
    }

    private void updateNotification() {
        if (!running) return;
        getSystemService(NotificationManager.class).notify(NOTIF_ID, buildNotification());
    }

    private PendingIntent svc(String action, int code) {
        return PendingIntent.getService(this, code,
                new Intent(this, ListenService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification.Action act(String title, PendingIntent pi) {
        return new Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_notif), title, pi).build();
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, Lang.s(this, R.string.notif_channel), NotificationManager.IMPORTANCE_LOW);
            ch.setDescription(Lang.s(this, R.string.notif_channel_desc));
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String prof = Prefs.activeName(this);
        String title, text;
        if (listenPaused) {
            title = Lang.s(this, R.string.notif_title_paused, prof);
            text = Lang.s(this, R.string.notif_text_paused);
        } else if (ducked) {
            title = Lang.s(this, R.string.notif_title_voice, prof);
            text = Lang.s(this, pauseMode ? R.string.notif_text_pausedmusic : R.string.notif_text_ducked);
        } else {
            title = Lang.s(this, ambientMode ? R.string.notif_title_ambient : R.string.notif_title_listen, prof);
            text = Lang.s(this, R.string.notif_text_listen);
        }
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif)
                .setColor(0xFFE53935) // kolor marki w powiadomieniu
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_SERVICE);
        if (replayOn && Replay.has()) b.addAction(act(Lang.s(this, R.string.act_replay), svc(ACTION_REPLAY, 9)));
        if (ducked && !listenPaused) b.addAction(act(Lang.s(this, R.string.act_restore), svc(ACTION_RESTORE, 3)));
        b.addAction(act(Lang.s(this, listenPaused ? R.string.act_resume : R.string.act_pause), svc(ACTION_TOGGLE, 2)));
        b.addAction(act(Lang.s(this, R.string.act_off), svc(ACTION_STOP, 1)));
        return b.build();
    }

    // ================================================================ nasłuch

    private void listenLoop() {
        // zmiana trybu opóźnienia = ponowne otwarcie mikrofonu z inną częstotliwością
        while (!stopFlag && listenLoopOnce()) { }
    }

    /** @return true, gdy trzeba otworzyć mikrofon ponownie (zmiana trybu opóźnienia). */
    private boolean listenLoopOnce() {
        final int lvl = latLevel;
        final boolean amb = ambientMode;
        final boolean lowLat = !force16k;
        final int rate = lowLat ? 48000 : SAMPLE_RATE;
        final int mul = rate / SAMPLE_RATE;
        final int chunk = lowLat ? rate * (lvl == 0 ? 25 : lvl == 1 ? 50 : 100) / 10000 : FRAME;   // 2,5 / 5 / 10 ms
        ioRate = rate;
        // OTOCZENIE: źródło „na żywo” (VOICE_PERFORMANCE) — najkrótsza ścieżka mikrofonu, bez obróbki systemu
        boolean perf = amb && !noPerfSource && Build.VERSION.SDK_INT >= 29;
        int source = perf ? MediaRecorder.AudioSource.VOICE_PERFORMANCE : MediaRecorder.AudioSource.VOICE_RECOGNITION;
        int minBuf = AudioRecord.getMinBufferSize(rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec;
        try {
            rec = new AudioRecord(source, rate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minBuf, FRAME * mul * 2 * 8));
        } catch (SecurityException e) {
            fail(R.string.err_no_mic_perm);
            return false;
        }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
            rec.release();
            if (perf) { noPerfSource = true; return true; }   // brak źródła „na żywo” — zwykłe źródło
            if (lowLat) { force16k = true; return true; }     // urządzenie nie umie 48 kHz — wróć do 16 kHz
            fail(R.string.err_mic_open);
            return false;
        }

        int currentMicId = selectMic(rec, Integer.MIN_VALUE);

        int fLow = lowCut, fHigh = highCut;
        Biquad hp = Biquad.highPass(SAMPLE_RATE, fLow);
        Biquad lp = Biquad.lowPass(SAMPLE_RATE, fHigh);

        short[] buf = new short[FRAME];
        short[] rbuf = new short[Math.max(chunk, FRAME)];
        Biquad dec1 = Biquad.lowPass(rate, 7000f), dec2 = Biquad.lowPass(rate, 7000f);   // przed decymacją 48→16 kHz
        int decPh = 0;
        long recRead = 0;
        android.media.AudioTimestamp recTs = new android.media.AudioTimestamp();
        boolean restart = false;
        double[] win = new double[FRAME * 2];     // 40 ms okno do wykrywania tonu
        float prevDb = -90f, prevDb2 = -90f;
        int impulseHold = 0;
        boolean wasLoud = false;
        boolean rejectedBurst = false;
        float floor = 0f;
        int warmup = 0, warmupLen = 25;
        int hits = 0;
        long suppressUntil = 0;
        boolean voiceActive = false;
        long lastVoice = 0;
        int frameCount = 0;
        boolean headphones = headphonesConnected();
        headphonesOn = headphones;

        try {
            rec.startRecording();
        } catch (IllegalStateException e) {
            rec.release();
            fail(R.string.err_mic_busy);
            return false;
        }
        status = idleStatus();

        while (!stopFlag) {
            if (latLevel != lvl || ambientMode != amb) { restart = true; break; }
            // odczyt w małych porcjach: odsłuch dostaje każdą porcję od razu, wykrywanie — pełną ramkę 20 ms (16 kHz)
            int got = 0;
            while (got < FRAME && !stopFlag) {
                int r = rec.read(rbuf, 0, Math.min(chunk, (FRAME - got) * mul));
                if (r <= 0) break;
                recRead += r;
                passthrough(rbuf, r);
                if (mul == 1) {
                    System.arraycopy(rbuf, 0, buf, got, r);
                    got += r;
                } else {
                    for (int i = 0; i < r; i++) {
                        double y = dec2.process(dec1.process(rbuf[i]));
                        if (++decPh >= mul) {
                            decPh = 0;
                            if (got < FRAME) buf[got++] = (short) Math.max(-32767, Math.min(32767, y));
                        }
                    }
                }
            }
            int n = got;
            // powtórki tylko przy podłączonych słuchawkach
            if (replayOn && n > 0 && headphonesOn) Replay.write(buf, n);
            else if (replayOn && !headphonesOn && replayHp) Replay.resetRing();
            replayHp = headphonesOn;
            if (n <= 0) {
                SystemClock.sleep(20);
                continue;
            }

            if (fLow != lowCut || fHigh != highCut) {
                fLow = lowCut;
                fHigh = highCut;
                hp = Biquad.highPass(SAMPLE_RATE, fLow);
                lp = Biquad.lowPass(SAMPLE_RATE, fHigh);
            }

            passthrough(buf, n);

            double sum = 0;
            System.arraycopy(win, FRAME, win, 0, FRAME);
            for (int i = 0; i < n; i++) {
                double x = lp.process(hp.process(buf[i]));
                win[FRAME + i] = x;
                sum += x * x;
            }
            float db = (float) (20.0 * Math.log10(Math.sqrt(sum / n) / 32768.0 + 1e-9));
            levelDb = db;

            if (recalibrate) {
                recalibrate = false;
                warmup = 0;
                adaptN = 0;
                adaptTrig = Float.NaN;
                warmupLen = 100; // 2 s
                calPeak = -200f;
            }
            if (warmup < warmupLen) {
                calibrating = warmupLen > 25;
                floor = warmup == 0 ? db : floor + (db - floor) / (warmup + 1);
                if (db > calPeak) calPeak = db;
                warmup++;
                floorDb = floor;
                hits = 0;
                voiceNow = false;
                if (warmup == warmupLen) {
                    if (calibrating) applyCalibration(floor, calPeak);
                    calibrating = false;
                    warmupLen = 25;
                }
                continue;
            }

            long now = SystemClock.elapsedRealtime();

            // Ręczne „Przywróć muzykę” lub wstrzymanie nasłuchu.
            if (forceRestore) {
                forceRestore = false;
                hits = 0;
                if (voiceActive) {
                    voiceActive = false;
                    restoreAtMs = 0;
                    main.post(this::restore);
                }
                suppressUntil = now + Math.max(holdMs, 3000);
            }
            if (listenPaused || now < suppressUntil) {
                voiceNow = false;
                hits = 0;
                frameCount++;
                continue;
            }

            if ((frameCount++ % 50) == 0) {
                headphones = headphonesConnected();
                passBluetooth = bluetoothOutput();
                hearTick();
                measureLatency(rec, recRead, recTs);
                // tryb snu i auto-wyłączenie — sprawdzane raz na sekundę w istniejącej pętli
                if (sleepAtMs > 0 && now >= sleepAtMs) {
                    sleepAtMs = 0;
                    main.post(this::sleepNow);
                }
                if (!headphones) {
                    if (unpluggedSince == 0) unpluggedSince = now;
                    else if (autoOffUnplugged && now - unpluggedSince > autoOffDelayS * 1000L) {
                        unpluggedSince = 0;
                        EventLog.add(this, 'U', null);
                        main.post(this::stopFromBackground);
                    }
                } else {
                    unpluggedSince = 0;
                }
                headphonesOn = headphones;
                musicOn = am.isMusicActive();
                int newMicId = selectMic(rec, currentMicId);
                if (newMicId != currentMicId) {
                    currentMicId = newMicId;
                    warmup = 0;
                adaptN = 0;
                adaptTrig = Float.NaN;
                    continue;
                }
                if (!voiceActive && !listenPaused) {
                    status = (!headphonesOnly || headphones) ? idleStatus() : R.string.status_plug;
                }
            }

            // ---- kalibracja adaptacyjna: statystyka tła z ostatnich 5 s bez mowy
            if (adaptive) {
                if (!voiceActive && now - lastVoice > 1500) {
                    adaptBuf[adaptIdx] = db;
                    adaptIdx = (adaptIdx + 1) % adaptBuf.length;
                    if (adaptN < adaptBuf.length) adaptN++;
                }
                if (adaptN >= 50 && (frameCount % 25) == 0) {
                    float[] tmp = java.util.Arrays.copyOf(adaptBuf, adaptN);
                    java.util.Arrays.sort(tmp);
                    float p50 = tmp[adaptN / 2];
                    float p90 = tmp[Math.min(adaptN - 1, Math.round(adaptN * 0.9f))];
                    float margin = Math.max(3f, thresholdDb * 0.6f);        // czułość = zapas nad tłem
                    float target = Math.max(p90, gateDb) + margin;
                    float a = 0.03f * adaptSpeed;                            // 1 → wolno, 10 → szybko
                    adaptTrig = Float.isNaN(adaptTrig) ? target : adaptTrig + (target - adaptTrig) * a;
                    adaptFloor = p50;
                    adaptBase = Math.max(p90, gateDb);
                }
            } else {
                adaptN = 0;
                adaptTrig = Float.NaN;
            }

            float trig = (adaptive && !Float.isNaN(adaptTrig)) ? adaptTrig
                    : Math.max(floor, gateDb) + thresholdDb;
            triggerDb = trig;
            boolean loud = db > trig;

            float fRate;
            if (db < floor) fRate = 0.05f;
            else if (!voiceActive && !loud) fRate = floorRise;
            else fRate = floorRise * 0.25f;
            floor += (db - floor) * fRate;
            floorDb = (adaptive && !Float.isNaN(adaptTrig)) ? adaptFloor : floor;

            // ---- filtr nagłych hałasów
            boolean counts = loud;
            boolean knock = false;
            if (loud) {
                float v = voicing(win);
                voicing = v;
                if (lastLag > 0) {
                    burstF0[burstN % 16] = SAMPLE_RATE / (float) lastLag;
                    burstV[burstN % 16] = v;
                    burstN++;
                }
                if (soundTypes && typeOn[T_KNOCK] && !wasLoud && db - Math.max(prevDb, prevDb2) > 18f) knock = true;
                if (impulseFilter) {
                    // Nagły skok głośności (huk, upadek): przez chwilę nic nie liczymy.
                    if (!wasLoud && db - Math.max(prevDb, prevDb2) > 18f) {
                        impulseHold = impulseHoldFrames;
                    }
                    if (impulseHold > 0) {
                        impulseHold--;
                        counts = false;
                    } else if (v < voicingMin) {
                        counts = false; // szum: kaszel, kichnięcie, szelest, stuk
                    }
                    if (!counts && !voiceActive) rejectedBurst = true;
                }
            } else {
                if (!voiceActive) burstN = 0;
                voicing = voicing * 0.8f;
                if (rejectedBurst && hits == 0) {
                    lastRejectMs = System.currentTimeMillis();
                    if (lastRejectMs - lastRejectLog > 10_000) {
                        lastRejectLog = lastRejectMs;
                        EventLog.add(this, 'R', null);
                    }
                    rejectedBurst = false;
                }
            }
            wasLoud = loud;
            prevDb2 = prevDb;
            prevDb = db;

            int frames = triggerFrames;
            // wyraźny głos (mocno ponad progiem i dźwięczny) liczy się podwójnie — szybsza reakcja
            boolean strong = counts && db > trig + 8f && voicing > 0.7f;
            hits = counts ? Math.min(hits + (strong ? 2 : 1), frames * 3)
                    : Math.max(hits - (loud ? 0 : 1), 0);
            if (counts) rejectedBurst = false;
            boolean voice = hits >= frames;
            if (knock && !voiceActive) {              // stukanie: pojedynczy nagły dźwięk wystarczy
                voice = true;
                soundType = T_KNOCK;
            } else if (voice && !voiceActive && soundTypes) {
                int ty = classify();
                soundType = ty;
                if (!typeOn[ty]) {                     // ten rodzaj dźwięku jest wyłączony — ignoruj
                    voice = false;
                    hits = 0;
                }
            } else if (voice && !voiceActive) {
                soundType = 0;
            }
            voiceNow = voice || (voiceActive && loud);

            if (replayOn && (voice || (loud && voiceActive))) Replay.heard();   // „po” liczone od końca dźwięku
            if (voice) {
                lastVoice = now;
                if (!voiceActive) {
                    boolean allowed = alarmMode || !headphonesOnly || headphones; // alarm działa też bez słuchawek
                    if (allowed) {
                        voiceActive = true;
                        main.post(this::duck);
                    }
                }
            } else if (loud && voiceActive) {
                lastVoice = now;
            }

            if (voiceActive && now - lastVoice > (ambientMode && ambReact == 1 ? ambHoldMs : holdMs)) {
                voiceActive = false;
                main.post(this::restore);
            }
            restoreAtMs = voiceActive ? lastVoice + (ambientMode && ambReact == 1 ? ambHoldMs : holdMs) : 0;
            passWanted = voiceActive;
        }

        releaseTrack();
        try { rec.stop(); } catch (IllegalStateException ignored) { }
        rec.release();
        return restart && !stopFlag;
    }

    private boolean bluetoothOutput() {
        boolean bt = false;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int t = d.getType();
            if (t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || t == AudioDeviceInfo.TYPE_WIRED_HEADSET
                    || t == AudioDeviceInfo.TYPE_USB_HEADSET || t == AudioDeviceInfo.TYPE_USB_DEVICE) return false;
            if (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == AudioDeviceInfo.TYPE_BLE_HEADSET) bt = true;
        }
        return bt;
    }

    /** Opóźnienie odsłuchu = wejście (mikrofon → aplikacja) + wyjście (aplikacja → słuchawki). */
    private void measureLatency(AudioRecord rec, long recRead, android.media.AudioTimestamp ts) {
        android.media.AudioTrack t = track;
        if (t == null || passGain < 0.01f) { passLatencyMs = 0f; return; }
        try {
            long now = System.nanoTime();
            float in = 0f, out;
            if (rec.getTimestamp(ts, android.media.AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS) {
                in = (now - ts.nanoTime) / 1e6f - (recRead - ts.framePosition) * 1000f / ioRate;
            }
            if (t.getTimestamp(ts)) {
                out = (trkWritten - ts.framePosition) * 1000f / ioRate - (now - ts.nanoTime) / 1e6f;
            } else {
                long head = t.getPlaybackHeadPosition() & 0xFFFFFFFFL;
                out = (trkWritten - head) * 1000f / ioRate;
            }
            float tot = Math.max(0f, in) + Math.max(0f, out);
            if (tot > 0f && tot < 2000f) passLatencyMs = passLatencyMs <= 0f ? tot : passLatencyMs * 0.7f + tot * 0.3f;
        } catch (Exception ignored) { }
    }

    /**
     * Dźwięczność: maksimum znormalizowanej autokorelacji dla okresów tonu 75–600 Hz.
     * Głos (samogłoski) daje wysokie wartości, szum i uderzenia — niskie.
     */
    private float voicing(double[] x) {
        int n = x.length;
        int minLag = SAMPLE_RATE / 600, maxLag = SAMPLE_RATE / 75;
        double best = 0;
        for (int lag = minLag; lag <= maxLag; lag++) {
            double xy = 0, xx = 0, yy = 0;
            for (int i = 0; i + lag < n; i++) {
                double a = x[i], b = x[i + lag];
                xy += a * b;
                xx += a * a;
                yy += b * b;
            }
            double den = Math.sqrt(xx * yy);
            if (den > 0) {
                double r = xy / den;
                if (r > best + 0.02) { best = r; lastLag = lag; }
            }
        }
        return (float) best;
    }

    /**
     * Prosty rozpoznawacz (bez sieci neuronowej): ton stały i bardzo dźwięczny = dzwonek/alarm,
     * wysoki ton podstawowy = płacz, reszta dźwięcznych = mowa.
     */
    private int classify() {
        int n = Math.min(burstN, 16);
        if (n < 3) return T_SPEECH;
        float mf = 0, mv = 0;
        for (int i = 0; i < n; i++) { mf += burstF0[i]; mv += burstV[i]; }
        mf /= n; mv /= n;
        float var = 0;
        for (int i = 0; i < n; i++) var += (burstF0[i] - mf) * (burstF0[i] - mf);
        float cv = (float) Math.sqrt(var / n) / Math.max(1f, mf);     // zmienność tonu
        if (mv > 0.88f && cv < 0.04f) return T_TONE;
        if (mf > 290f && mv > 0.55f) return T_CRY;
        return T_SPEECH;
    }

    // ---- ochrona słuchu: liczone co sekundę, tylko gdy coś gra głośno
    private int hearDay = -1, hearSec, hearSaveIn;
    private boolean hearWarned;

    private void hearTick() {
        if (!hearProtect) return;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int day = cal.get(java.util.Calendar.YEAR) * 1000 + cal.get(java.util.Calendar.DAY_OF_YEAR);
        SharedPreferences p = Prefs.get(this);
        if (day != hearDay) {
            hearDay = day;
            hearSec = p.getInt("hear_day", 0) == day ? p.getInt("hear_sec", 0) : 0;
            hearWarned = p.getInt("hear_warned", 0) == day;
        }
        int mx = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        int vol = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / mx;
        boolean loudMusic = headphonesOn && am.isMusicActive() && vol >= 70;
        boolean loudAmb = ambientMode && passGain > 0.01f && ambGainDb >= 20 && vol >= 50;
        if (!loudMusic && !loudAmb) return;
        hearSec++;
        hearLoudSec = hearSec;
        if (--hearSaveIn <= 0) {
            hearSaveIn = 30;
            p.edit().putInt("hear_day", day).putInt("hear_sec", hearSec).apply();
        }
        if (!hearWarned && hearSec >= hearLimitMin * 60) {
            hearWarned = true;
            p.edit().putInt("hear_warned", day).apply();
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.notify(5, new Notification.Builder(this, ALARM_CHANNEL)
                    .setSmallIcon(R.drawable.ic_notif)
                    .setContentTitle(Lang.s(this, R.string.hear_warn_title))
                    .setContentText(Lang.s(this, R.string.hear_warn_text, hearSec / 60))
                    .setStyle(new Notification.BigTextStyle().bigText(Lang.s(this, R.string.hear_warn_text, hearSec / 60)))
                    .setAutoCancel(true)
                    .build());
        }
    }

    static volatile int hearLoudSec;

    private float calPeak = -200f;

    private int idleStatus() {
        return ambientMode ? R.string.status_ambient : R.string.status_listening;
    }

    // ================================================================ tryb snu

    /** Tryb ALARM: pauza odtwarzania, wzmocniony dźwięk otoczenia + sygnał, wibracja, ekran, powiadomienie. */
    private void alarm() {
        ducked = true;
        status = R.string.status_alarm;
        if (am.isMusicActive()) {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
            pausedByUs = true;
        }
        long now = SystemClock.elapsedRealtime();
        if (alarmActive || now - lastAlarmMs < 10_000) {   // alarm już trwa — czeka na wyłączenie
            updateNotification();
            return;
        }
        lastAlarmMs = now;
        alarmActive = true;
        scheduleAlarmRepeat(now);
        if (alarmBeep) beepSamples = SAMPLE_RATE * 2;      // 2 s pisków w słuchawkach
        if (Prefs.getBool(Prefs.get(this), Prefs.ALARM_WAKE)) wakeUp();
        if (alarmFlash) blinkTorch(24);
        if (alarmRing) startRing();
        if (alarmVibrate && vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createWaveform(
                    new long[]{0, 400, 200, 400, 200, 400, 200, 800}, -1));
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(ALARM_CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(ALARM_CHANNEL,
                    Lang.s(this, R.string.notif_alarm_channel), NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription(Lang.s(this, R.string.notif_alarm_channel_desc));
            ch.enableVibration(true);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(this, 5,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent full = new Intent(this, AlarmActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent fullPi = PendingIntent.getActivity(this, 6, full,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (alarmFullscreen && MainActivity.visible) {
            try { startActivity(full); } catch (Exception ignored) { }   // aplikacja na wierzchu — pokaż od razu
        }
        Notification.Builder ab = new Notification.Builder(this, ALARM_CHANNEL);
        if (alarmFullscreen) ab.setFullScreenIntent(fullPi, true);
        nm.notify(ALARM_NOTIF_ID, ab
                .setSmallIcon(R.drawable.ic_notif)
                .setColor(0xFFE53935)
                .setContentTitle(Lang.s(this, R.string.notif_alarm_title))
                .setContentText(Lang.s(this, R.string.notif_alarm_text))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(alarmFullscreen ? fullPi : open)
                .setDeleteIntent(PendingIntent.getService(this, 7,
                        new Intent(this, ListenService.class).setAction(ACTION_STOP_RING), PendingIntent.FLAG_IMMUTABLE))
                .addAction(act(Lang.s(this, R.string.alarm_screen_ok), PendingIntent.getService(this, 8,
                        new Intent(this, ListenService.class).setAction(ACTION_STOP_RING), PendingIntent.FLAG_IMMUTABLE)))
                .setOngoing(true)
                .setAutoCancel(true)
                .build());
        updateNotification();
    }

    private String torchId;

    /** Miganie lampą błyskową (setTorchMode nie wymaga zgody na aparat). steps = liczba zmian stanu. */
    private void blinkTorch(int steps) {
        try {
            android.hardware.camera2.CameraManager cm = getSystemService(android.hardware.camera2.CameraManager.class);
            if (cm == null) return;
            if (torchId == null) {
                for (String id : cm.getCameraIdList()) {
                    Boolean f = cm.getCameraCharacteristics(id)
                            .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (Boolean.TRUE.equals(f)) { torchId = id; break; }
                }
            }
            if (torchId == null) return;
            final String id = torchId;
            for (int i = 0; i <= steps; i++) {
                final boolean on = i < steps && i % 2 == 0;
                main.postDelayed(() -> {
                    try { cm.setTorchMode(id, on); } catch (Exception ignored) { }
                }, i * 130L);
            }
        } catch (Exception ignored) {
            // aparat zajęty albo brak lampy — pomijamy
        }
    }

    private void stopFromBackground() {
        sleepMinutes = 0;
        sleepFading = false;
        Prefs.get(this).edit().putBoolean(Prefs.WAS_RUNNING, false).apply();
        stopSelf();
    }

    /** Koniec trybu snu: opcjonalnie płynne wyciszenie i pauza odtwarzania, potem wyłączenie. */
    private void sleepNow() {
        EventLog.add(this, 'Z', null);
        if (!sleepPause || !am.isMusicActive()) {
            stopFromBackground();
            return;
        }
        if (ducked) restore();
        sleepFading = true;
        final int start = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        final int steps = Math.max(1, start);
        final long stepMs = Math.max(150, 8000 / steps);
        sleepFadeStep(start, start, stepMs);
    }

    private void sleepFadeStep(int original, int cur, long stepMs) {
        if (cur <= 0) {
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
            main.postDelayed(() -> {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, original, 0); // głośność wraca na następny raz
                stopFromBackground();
            }, 600);
            return;
        }
        am.setStreamVolume(AudioManager.STREAM_MUSIC, cur - 1, 0);
        main.postDelayed(() -> sleepFadeStep(original, cur - 1, stepMs), stepMs);
    }

    // kalibracja adaptacyjna
    private final float[] adaptBuf = new float[250];   // 5 s ramek po 20 ms
    private int adaptN, adaptIdx;
    private float adaptTrig = Float.NaN, adaptFloor = -90f;

    // ================================================================ słyszenie otoczenia

    private volatile boolean passWanted;
    private volatile float passComp = 1f;
    private android.media.AudioTrack track;
    private float passGain = 0f;
    private final short[] passOut = new short[FRAME * 3];
    private Biquad passHp;
    private int passRate = -1, ambRate = -1, beepSub;
    private double beepPh;
    private long trkWritten;
    private boolean trackAmbient;
    private final NoiseReducer nr = new NoiseReducer();

    /**
     * Gdy wykryto mowę (i opcja jest włączona), podaje dźwięk z mikrofonu do słuchawek.
     * Osobny strumień „dostępności”, więc ściszenie muzyki go nie dotyczy. Płynne narastanie/wygaszanie.
     */
    // tor OTOCZENIA: filtry, bramka szumu, ogranicznik
    private Biquad ambHp, ambLp;
    private int ambHpF = -1, ambLpF = -1;
    private float gateEnv = 0f, gateGain = 1f, limGain = 1f;

    private void passthrough(short[] in, int n) {
        boolean phonesOk = headphonesOn;   // dźwięk otoczenia/sygnał tylko do słuchawek (głośnik = sprzężenie)
        boolean on;
        float target;
        if (ambientMode) {
            on = !listenPaused && phonesOk && !sleepFading && !shakeHold;
            float boost = ambReact == 1 && ducked ? ambBoostDb : 0;   // WZMOCNIJ: mocniej, gdy coś słychać
            target = on ? (float) Math.pow(10, (ambGainDb + boost) / 20.0) : 0f;
        } else {
            on = (passEnabled || alarmMode) && passWanted && !listenPaused && phonesOk;
            if (shakeHold && phonesOk && !listenPaused) on = true;     // potrząśnięcie: słyszysz otoczenie
            target = on
                    ? (float) Math.pow(10, (passGainDb + (alarmMode ? 6 : 0)) / 20.0)
                            * (ducked && !pauseMode && !alarmMode ? passComp : 1f) : 0f;
        }
        if (beepSamples > 0 && phonesOk) target = Math.max(target, 1f);
        if (target == 0f && passGain < 0.002f) {
            passGain = 0f;
            if (track != null) releaseTrack();      // nowa ścieżka przy kolejnym użyciu — bez zalegającego bufora
            return;
        }
        int rate = ioRate;
        if (track != null && (track.getSampleRate() != rate || trackAmbient != ambientMode)) releaseTrack();
        if (track == null) {
            trackAmbient = ambientMode;
            track = createTrack(rate);
            trkWritten = 0;
        }
        if (track == null) return;
        if (track.getPlayState() != android.media.AudioTrack.PLAYSTATE_PLAYING) track.play();
        if (passRate != rate) {
            passRate = rate;
            passHp = Biquad.highPass(rate, 120f);
        }

        if (ambientMode && (ambHpF != ambLow || ambLpF != ambHigh || ambHp == null || ambRate != rate)) {
            ambHpF = ambLow;
            ambLpF = ambHigh;
            ambRate = rate;
            ambHp = Biquad.highPass(rate, ambLow);
            ambLp = Biquad.lowPass(rate, Math.min(ambHigh, rate / 2 - 200));
        }
        if (ambientMode) nr.configure(rate, ambNr);
        float k = SAMPLE_RATE / (float) rate;          // stałe czasowe pisane dla 16 kHz
        // próg bramki: tło + 4 dB; tłumienie do 15 dB przy sile 10
        float gateThr = (float) (Math.pow(10, (Math.max(floorDb, -80f) + 4f) / 20.0) * 32768.0);
        float gateMin = (float) Math.pow(10, -ambGate * 1.5f / 20.0);
        float limit = (float) (Math.pow(10, ambLimitDb / 20.0) * 32767.0);

        float g = passGain;
        for (int i = 0; i < n; i++) {
            g += (target - g) * 0.0015f * k;           // ~40 ms narastania / wygaszania
            double x;
            if (ambientMode) {
                x = ambLp.process(ambHp.process(in[i]));
                x = nr.process(x);
                float ax = (float) Math.abs(x);
                gateEnv += (ax - gateEnv) * (ax > gateEnv ? 0.02f : 0.0008f) * k;
                float gTarget = gateEnv > gateThr ? 1f : gateMin;
                gateGain += (gTarget - gateGain) * (gTarget > gateGain ? 0.01f : 0.0005f) * k;
                x *= g * gateGain;
                double ay = Math.abs(x) * limGain;
                if (ay > limit) limGain = (float) (limit / Math.abs(x));   // natychmiastowe ograniczenie szczytu
                else limGain += (1f - limGain) * 0.0003f * k;                // powolny powrót
                x *= limGain;
                if (x > 30000) x = 30000 + (x - 30000) * 0.1;
                if (x < -30000) x = -30000 + (x + 30000) * 0.1;
            } else {
                x = passHp.process(in[i]) * g;
                if (x > 24000) x = 24000 + (x - 24000) * 0.2;  // miękki ogranicznik
                if (x < -24000) x = -24000 + (x + 24000) * 0.2;
            }
            if (beepSamples > 0) {             // sygnał alarmowy: 1 kHz, 150 ms dźwięku / 100 ms przerwy
                if (++beepSub >= rate / SAMPLE_RATE) { beepSub = 0; beepSamples--; }
                int pos = beepSamples % 4000;
                if (pos > 1600) {
                    beepPh += 2 * Math.PI * 1000.0 / rate;
                    if (beepPh > 2 * Math.PI) beepPh -= 2 * Math.PI;
                    x += Math.sin(beepPh) * 14000;
                }
            }
            passOut[i] = (short) Math.max(-32767, Math.min(32767, x));
        }
        passGain = g;
        // pilnowanie kolejki: gdy w buforze zalega za dużo, porcja jest pomijana (opóźnienie nie narasta)
        long head = track.getPlaybackHeadPosition() & 0xFFFFFFFFL;
        long queued = trkWritten - head;
        int lv = latLevel;
        long maxQ = (long) rate * (lv == 0 ? 20 : lv == 1 ? 40 : 90) / 1000;
        // dopóki ścieżka nie ruszyła (head == 0), system zbiera bufor startowy — nic nie pomijaj
        if (head > 0 && queued > maxQ + n) return;
        int w = track.write(passOut, 0, n, android.media.AudioTrack.WRITE_NON_BLOCKING);
        if (w > 0) trkWritten += w;
    }

    private android.media.AudioTrack createTrack(int rate) {
        try {
            int min = android.media.AudioTrack.getMinBufferSize(rate,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            android.media.AudioTrack t = new android.media.AudioTrack.Builder()
                    .setAudioAttributes(new android.media.AudioAttributes.Builder()
                            // OTOCZENIE: zwykły strumień multimediów — głośność ustawiasz suwakiem telefonu;
                            // MULTIMEDIA: strumień dostępności, żeby ściszanie muzyki go nie ściszało
                            .setUsage(trackAmbient ? android.media.AudioAttributes.USAGE_MEDIA
                                    : android.media.AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(Math.max(min, rate / 50 * 2 * 4))
                    .setTransferMode(android.media.AudioTrack.MODE_STREAM)
                    .setPerformanceMode(latLevel == 2 ? android.media.AudioTrack.PERFORMANCE_MODE_NONE
                            : android.media.AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build();
            // mniejszy bufor roboczy = szybszy start i krótsza kolejka (system i tak nie zejdzie poniżej swojego minimum)
            if (latLevel < 2) {
                try { t.setBufferSizeInFrames(rate * (latLevel == 0 ? 10 : 20) / 1000); } catch (Exception ignored) { }
            }
            return t;
        } catch (Exception e) {
            return null;
        }
    }

    private void releaseTrack() {
        if (track != null) {
            try { track.stop(); } catch (IllegalStateException ignored) { }
            track.release();
            track = null;
        }
    }

    /**
     * Wynik ręcznej kalibracji zapisuje do aktywnego profilu:
     * bramka ciszy = zmierzone tło, próg = wahania tła + zapas 6 dB (6–25 dB).
     */
    private void applyCalibration(float floor, float peak) {
        int gate = Math.max(-80, Math.min(-30, Math.round(floor)));
        float th = Math.max(6f, Math.min(25f, (peak - floor) + 6f));
        int thX10 = Math.round(th * 2f) * 5; // krok 0,5 dB
        SharedPreferences p = Prefs.get(this);
        Prefs.putInt(p, Prefs.GATE_DB, gate);
        Prefs.putInt(p, Prefs.THRESH_X10, thX10);
        calFloorDb = gate;
        calThreshDb = thX10 / 10f;
        calibrationSeq++;
    }

    private void fail(int msg) {
        error = msg;
        main.post(this::stopSelf);
    }

    /**
     * Mikrofon słuchawek: przewodowe i USB-C. Bluetooth pomijamy, bo jego użycie
     * przełącza słuchawki w tryb rozmowy i psuje muzykę. W trybie "telefon" wymuszamy
     * wbudowany mikrofon (przejściówka USB-C potrafi udawać wejście audio).
     */
    private int selectMic(AudioRecord rec, int currentId) {
        AudioDeviceInfo builtin = null, headset = null;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_BUILTIN_MIC:
                    if (builtin == null) builtin = d;
                    break;
                case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_USB_HEADSET:
                case AudioDeviceInfo.TYPE_USB_DEVICE:
                    if (headset == null) headset = d;
                    break;
                default:
                    break;
            }
        }
        AudioDeviceInfo chosen = (micSource == Prefs.MIC_HEADSET && headset != null) ? headset : builtin;
        usingHeadsetMic = chosen != null && chosen == headset;
        int id = chosen != null ? chosen.getId() : -1;
        if (id != currentId) rec.setPreferredDevice(chosen);
        return id;
    }

    private boolean headphonesConnected() {
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            switch (d.getType()) {
                case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                case AudioDeviceInfo.TYPE_USB_HEADSET:
                case AudioDeviceInfo.TYPE_USB_DEVICE:
                case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                case AudioDeviceInfo.TYPE_BLE_HEADSET:
                    return true;
                default:
                    break;
            }
        }
        return false;
    }

    // ================================================================ reakcja

    @SuppressWarnings("deprecation")
    private void wakeUp() {
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm == null || pm.isInteractive()) return;
        PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE, "breakdown:wake");
        wl.acquire(3000);
    }

    private void duck() {
        if (ducked || listenPaused || sleepFading) return;
        if (Replay.playing || shakeHold) return;       // powtórka / ręczne słuchanie otoczenia
        if (replayOn && headphonesOn) Replay.mark();
        if (soundTypes && soundType > 0) EventLog.add(this, 'C', String.valueOf(soundType));
        if (testMode) {
            ducked = true;
            testActive = true;
            testHits++;
            status = R.string.status_test_hit;
            if (Prefs.get(this).getBoolean(Prefs.TEST_VIBRATE, true) && vibrator != null && vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
            }
            EventLog.add(this, 'T', null);
            return;
        }
        duckStartMs = SystemClock.elapsedRealtime();
        if (ambientMode) {                     // otoczenie gra cały czas — po wykryciu: nic / mocniej / alarm
            if (ambReact == 2) {
                EventLog.add(this, 'A', null);
                alarm();
            } else {
                ducked = true;
                status = ambReact == 1 ? R.string.status_boost : R.string.status_voice;
                updateNotification();
            }
            return;
        }
        if (alarmMode) {
            EventLog.add(this, 'A', null);
            alarm();
            return;
        }
        if (wakeScreen) wakeUp();
        if (vibrate && vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0, 120, 80, 120}, -1));
        }
        if (!am.isMusicActive()) {
            // Nic nie gra — tylko wibracja, ale zaznaczamy stan, żeby nie wibrować w kółko.
            ducked = true;
            status = R.string.status_voice;
            updateNotification();
            return;
        }
        // Dźwięk w trakcie płynnego powrotu: zapamiętaj docelową (pierwotną) głośność,
        // a nie tę chwilową z połowy podgłaśniania.
        final int curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        final int origVol = fadeTarget >= 0 ? Math.max(fadeTarget, curVol) : curVol;
        fadeTarget = -1; // przerwij ewentualne narastanie
        if (pauseMode) {
            savedVolume = origVol;
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
            pausedByUs = true;
        } else {
            savedVolume = origVol;
            duckedVolume = Math.round(savedVolume * duckPercent / 100f);
            if (passEnabled && savedVolume > 0) {
                // otoczenie gra w strumieniu, który zwykle podąża za głośnością multimediów —
                // nie schodź do zera i wzmocnij otoczenie o tyle, o ile ściszono
                duckedVolume = Math.max(1, duckedVolume);
                passComp = Math.min(8f, savedVolume / (float) duckedVolume);
            } else {
                passComp = 1f;
            }
            if (curVol <= duckedVolume) {
                // jeszcze nie wróciła ponad poziom wyciszenia — zostaje, gdzie jest (bez skoku w górę)
                duckedVolume = curVol;
                if (passEnabled && savedVolume > 0) passComp = Math.min(8f, savedVolume / (float) Math.max(1, curVol));
            } else {
                int steps = curVol - duckedVolume;
                if (duckFadeMs <= 0 || steps <= 1) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, duckedVolume, 0);
                } else {
                    // pierwszy krok od razu, reszta stopniowo — od bieżącego poziomu
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, curVol - 1, 0);
                    fadeDown(duckedVolume, curVol - 2, Math.max(20, duckFadeMs / Math.max(1, steps)));
                }
            }
        }
        ducked = true;
        status = pauseMode ? R.string.status_voice_paused : R.string.status_voice_ducked;
        updateNotification();
    }

    private void restore() {
        if (!ducked) return;
        Replay.endEvent();                    // „całe zdarzenie” kończy się z powrotem odtwarzania
        if (testActive) {
            testActive = false;
            ducked = false;
            status = listenPaused ? R.string.status_paused : idleStatus();
            return;
        }
        if (duckStartMs > 0 && !alarmMode && !ambientMode) {
            String secs = String.format(java.util.Locale.US, "%.1f",
                    (SystemClock.elapsedRealtime() - duckStartMs) / 1000f);
            EventLog.add(this, pauseMode ? 'P' : 'D', secs);
        }
        duckStartMs = 0;
        ducked = false;
        status = listenPaused ? R.string.status_paused : idleStatus();
        updateNotification();
        if (pausedByUs) {
            pausedByUs = false;
            int target = savedVolume;
            savedVolume = -1;
            if (pauseHold) {
                status = R.string.status_hold;
                return;
            }
            if (fadeMs > 0 && target > 1) {
                // Wznów cicho i podnoś głośność stopniowo.
                am.setStreamVolume(AudioManager.STREAM_MUSIC, 1, 0);
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
                startFade(target);
            } else {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
            }
            return;
        }
        final int target = savedVolume;
        final int expected = duckedVolume;
        savedVolume = -1;
        duckedVolume = -1;
        if (target < 0) return;
        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        // Poza zakresem = sam zmieniłeś głośność, zostawiamy. W zakresie (np. w trakcie
        // płynnego ściszania) wracamy od bieżącego poziomu.
        if (cur < expected || cur > target) return;
        startFade(target);
    }

    private int fadeTarget = -1;

    private void fadeDown(int target, int next, int stepMs) {
        main.postDelayed(() -> {
            if (!ducked || next < target) return;
            am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0);
            if (next > target) fadeDown(target, next - 1, stepMs);
        }, stepMs);
    }

    /**
     * Płynny powrót głośności: krzywa „ease-in-out” (wolny start, szybciej w środku, łagodne dojście),
     * każdy krok systemowej głośności po kolei — bez przeskoków o kilka poziomów.
     */
    private void startFade(int target) {
        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (fadeMs <= 0 || target - cur <= 1) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
            return;
        }
        fadeTarget = target;
        fadeFrom = cur;
        fadeStart = SystemClock.uptimeMillis();
        scheduleFadeStep(target, cur + 1);
    }

    private int fadeFrom;
    private long fadeStart;

    /** Kiedy (ms od startu) ustawić poziom „level”, żeby głośność szła po krzywej sinusoidalnej. */
    private long fadeTimeFor(int target, int level) {
        float v = (level - fadeFrom) / (float) Math.max(1, target - fadeFrom);   // 0..1
        double t = Math.acos(1 - 2 * Math.min(1f, Math.max(0f, v))) / Math.PI;   // odwrotność 0.5−0.5·cos(πt)
        return Math.round(t * fadeMs);
    }

    private void scheduleFadeStep(int target, int next) {
        long at = fadeStart + Math.max(fadeTimeFor(target, next), 20);
        main.postAtTime(() -> fadeStep(target, next), at);
    }

    private void fadeStep(int target, int next) {
        if (ducked || fadeTarget != target) return;
        // Jeśli w trakcie sam zmieniłeś głośność (większa różnica niż 1 poziom), przerywamy narastanie.
        int now = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (Math.abs(now - (next - 1)) > 1) { fadeTarget = -1; return; }
        am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0);
        if (next < target) scheduleFadeStep(target, next + 1);
        else fadeTarget = -1;
    }

    private void sendMediaKey(int code) {
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    // ================================================================ koniec

    @Override
    public void onDestroy() {
        stopFlag = true;
        if (sensors != null) sensors.unregisterListener(shakeListener);
        shakeHold = false;
        Replay.clear();
        stopRing();
        getSystemService(NotificationManager.class).cancel(ALARM_NOTIF_ID);
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(this);
        if (worker != null) {
            try { worker.join(500); } catch (InterruptedException ignored) { }
            worker = null;
            BatteryStats.sessionEnd(this);
            EventLog.add(this, 'X', null);
        }
        main.removeCallbacksAndMessages(null);
        if (torchId != null) {
            try {
                getSystemService(android.hardware.camera2.CameraManager.class).setTorchMode(torchId, false);
            } catch (Exception ignored) { }
        }
        if (ducked && pausedByUs) {
            if (!pauseHold) sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
        } else if (ducked && savedVolume >= 0) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, savedVolume, 0);
        } else if (fadeTarget >= 0) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, fadeTarget, 0);
        }
        ducked = false;
        running = false;
        listenPaused = false;
        testMode = false;
        testHits = 0;
        BreakdownWidget.update(this);
        sleepAtMs = 0;
        sleepFading = false;
        voiceNow = false;
        levelDb = -90f;
        status = 0;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /**
     * Redukcja szumu tła bez opóźnienia: 6 pasm, w każdym aplikacja uczy się stałego szumu
     * (powoli rosnące minimum) i ścisza pasmo, gdy jest w nim tylko ten szum. Głos i nagłe dźwięki
     * wyraźnie wystają ponad szum, więc przechodzą bez zmian. Przy sile 0 sygnał jest nietknięty.
     */
    static final class NoiseReducer {
        private static final float[] CENTERS = {180f, 360f, 720f, 1400f, 2800f, 5500f};
        private final Biquad[] bp = new Biquad[CENTERS.length];
        private final float[] env = new float[CENTERS.length], noise = new float[CENTERS.length],
                gain = new float[CENTERS.length];
        private final float[] curMin = new float[CENTERS.length], prevMin = new float[CENTERS.length];
        private int blockPos, blockLen = 24000;
        private int rate = -1, strength = -1;
        private float minG, aAtk, aRel, aUp, aDown, gOpen, gClose;

        void configure(int fs, int str) {
            if (fs == rate && str == strength) return;
            boolean newRate = fs != rate;
            rate = fs;
            strength = str;
            minG = (float) Math.pow(10, -str * 2.0 / 20.0);        // siła 10 → do −20 dB
            aAtk = coef(0.004f); aRel = coef(0.06f);
            aUp = coef(0.8f); aDown = coef(0.2f);
            blockLen = (int) (fs * 1.5f);                    // szum: powoli w górę, szybko w dół
            gOpen = coef(0.005f); gClose = coef(0.12f);
            if (newRate) {
                for (int i = 0; i < CENTERS.length; i++) {
                    bp[i] = Biquad.bandPass(fs, Math.min(CENTERS[i], fs * 0.42f), 1.1f);
                    env[i] = 0f; noise[i] = 30f; gain[i] = 1f;
                    curMin[i] = Float.MAX_VALUE; prevMin[i] = Float.MAX_VALUE;
                }
            }
        }

        private float coef(float sec) {
            return (float) (1.0 - Math.exp(-1.0 / (sec * rate)));
        }

        double process(double x) {
            if (strength <= 0) return x;
            double out = x;
            if (++blockPos >= blockLen) {
                blockPos = 0;
                for (int i = 0; i < bp.length; i++) { prevMin[i] = curMin[i]; curMin[i] = Float.MAX_VALUE; }
            }
            for (int i = 0; i < bp.length; i++) {
                double b = bp[i].process(x);
                float a = (float) Math.abs(b);
                env[i] += (a - env[i]) * (a > env[i] ? aAtk : aRel);
                // szum = minimum obwiedni z ostatnich ~1,5–3 s (mowa ma przerwy, więc nie jest brana za szum)
                if (env[i] < curMin[i]) curMin[i] = env[i];
                float tgt = Math.min(curMin[i], prevMin[i]);
                noise[i] += (tgt - noise[i]) * (tgt < noise[i] ? aDown : aUp);
                float ratio = env[i] / (noise[i] + 1f);
                float gt = ratio >= 3f ? 1f : ratio <= 1.4f ? minG : minG + (1f - minG) * (ratio - 1.4f) / 1.6f;
                gain[i] += (gt - gain[i]) * (gt > gain[i] ? gOpen : gClose);
                out -= b * (1f - gain[i]);                   // odejmij stłumioną część pasma
            }
            return out;
        }
    }

    /** Filtr bikwadratowy (RBJ). */
    static final class Biquad {
        private final double b0, b1, b2, a1, a2;
        private double x1, x2, y1, y2;

        private Biquad(double b0, double b1, double b2, double a0, double a1, double a2) {
            this.b0 = b0 / a0; this.b1 = b1 / a0; this.b2 = b2 / a0;
            this.a1 = a1 / a0; this.a2 = a2 / a0;
        }

        static Biquad lowPass(int fs, float f0) {
            double w = 2 * Math.PI * f0 / fs, c = Math.cos(w), al = Math.sin(w) / (2 * 0.7071);
            return new Biquad((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al);
        }

        static Biquad highPass(int fs, float f0) {
            double w = 2 * Math.PI * f0 / fs, c = Math.cos(w), al = Math.sin(w) / (2 * 0.7071);
            return new Biquad((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al);
        }

        static Biquad bandPass(int fs, float f0, float q) {     // szczyt 0 dB
            double w = 2 * Math.PI * f0 / fs, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            return new Biquad(al, 0, -al, 1 + al, -2 * c, 1 - al);
        }

        double process(double x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1; x1 = x; y2 = y1; y1 = y;
            return y;
        }
    }
}
