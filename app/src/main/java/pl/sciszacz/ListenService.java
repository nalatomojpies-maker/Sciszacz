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
import android.os.SystemClock;
import android.view.KeyEvent;

/**
 * Usługa pierwszoplanowa: nasłuchuje mikrofonem telefonu i gdy wykryje głos,
 * ścisza (albo pauzuje) muzykę. Po kilku sekundach ciszy przywraca głośność.
 */
public class ListenService extends Service implements SharedPreferences.OnSharedPreferenceChangeListener {

    static final String ACTION_STOP = "pl.sciszacz.STOP";
    private static final String CHANNEL_ID = "listen";
    private static final int NOTIF_ID = 1;

    private static final int SAMPLE_RATE = 16000;
    private static final int FRAME = 320;            // 20 ms
    private static final int TRIGGER_FRAMES = 8;     // ~160 ms głosu, żeby zareagować
    private static final float MIN_FLOOR_DB = -65f;  // w cichym pokoju nie reaguj na drobiazgi

    // Stan widoczny dla ekranu aplikacji.
    static volatile boolean running = false;
    static volatile float levelDb = -90f;
    static volatile float floorDb = -90f;
    static volatile float thresholdDb = 16f;
    static volatile boolean ducked = false;
    static volatile String status = "";
    static volatile String error = null;
    static volatile String micLabel = "";

    // Ustawienia.
    private volatile int duckPercent = Prefs.DEF_DUCK_PERCENT;
    private volatile long holdMs = Prefs.DEF_HOLD_SECONDS * 1000L;
    private volatile boolean pauseMode = false;
    private volatile boolean headphonesOnly = true;
    private volatile int micSource = Prefs.MIC_PHONE;

    private AudioManager am;
    private Handler main;
    private Thread worker;
    private volatile boolean stopFlag;

    // Stan ściszenia (używany tylko w wątku głównym).
    private int savedVolume = -1;
    private int duckedVolume = -1;
    private boolean pausedByUs = false;

    @Override
    public void onCreate() {
        super.onCreate();
        am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        main = new Handler(Looper.getMainLooper());
        SharedPreferences p = Prefs.get(this);
        p.registerOnSharedPreferenceChangeListener(this);
        loadPrefs(p);
    }

    private void loadPrefs(SharedPreferences p) {
        thresholdDb = Prefs.thresholdDb(p.getInt(Prefs.SENSITIVITY, Prefs.DEF_SENSITIVITY));
        duckPercent = p.getInt(Prefs.DUCK_PERCENT, Prefs.DEF_DUCK_PERCENT);
        holdMs = p.getInt(Prefs.HOLD_SECONDS, Prefs.DEF_HOLD_SECONDS) * 1000L;
        pauseMode = p.getBoolean(Prefs.PAUSE_MODE, false);
        headphonesOnly = p.getBoolean(Prefs.HEADPHONES_ONLY, true);
        micSource = p.getInt(Prefs.MIC_SOURCE, Prefs.MIC_PHONE);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        loadPrefs(p);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification n = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (RuntimeException e) {
            error = "Nie udało się uruchomić nasłuchu: " + e.getMessage();
            stopSelf();
            return START_NOT_STICKY;
        }

        if (worker == null) {
            stopFlag = false;
            running = true;
            worker = new Thread(this::listenLoop, "sciszacz-mic");
            worker.start();
        }
        return START_NOT_STICKY;
    }

    private Notification buildNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Nasłuch", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Ściszacz nasłuchuje mikrofonem");
            nm.createNotificationChannel(ch);
        }

        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, ListenService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Ściszacz nasłuchuje")
                .setContentText("Ściszy muzykę, gdy ktoś do Ciebie mówi")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                        "Zatrzymaj", stop).build())
                .build();
    }

    // ---------------------------------------------------------------- nasłuch

    private void listenLoop() {
        int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec;
        try {
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minBuf, FRAME * 2 * 8));
        } catch (SecurityException e) {
            error = "Brak zgody na mikrofon";
            main.post(this::stopSelf);
            return;
        }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
            error = "Nie można otworzyć mikrofonu";
            rec.release();
            main.post(this::stopSelf);
            return;
        }

        int currentMicId = selectMic(rec, -1);

        Biquad hp = Biquad.highPass(SAMPLE_RATE, 300f);
        Biquad lp = Biquad.lowPass(SAMPLE_RATE, 3400f);

        short[] buf = new short[FRAME];
        float floor = 0f;
        int warmup = 0;
        int hits = 0;
        boolean voiceActive = false;
        long lastVoice = 0;
        int frameCount = 0;
        boolean headphones = true;

        try {
            rec.startRecording();
        } catch (IllegalStateException e) {
            error = "Mikrofon jest zajęty przez inną aplikację";
            rec.release();
            main.post(this::stopSelf);
            return;
        }
        status = "Nasłuchuję…";

        while (!stopFlag) {
            int n = rec.read(buf, 0, FRAME);
            if (n <= 0) {
                SystemClock.sleep(20);
                continue;
            }

            double sum = 0;
            for (int i = 0; i < n; i++) {
                double x = lp.process(hp.process(buf[i]));
                sum += x * x;
            }
            double rms = Math.sqrt(sum / n) / 32768.0;
            float db = (float) (20.0 * Math.log10(rms + 1e-9));
            levelDb = db;

            // Pierwsze pół sekundy: ustal poziom tła.
            if (warmup < 25) {
                floor = warmup == 0 ? db : floor + (db - floor) / (warmup + 1);
                warmup++;
                floorDb = floor;
                continue;
            }

            if ((frameCount++ % 100) == 0) {
                headphones = headphonesConnected();
                int newMicId = selectMic(rec, currentMicId);
                if (newMicId != currentMicId) {
                    currentMicId = newMicId;
                    warmup = 0; // inny mikrofon = inne tło, mierzymy od nowa
                    hits = 0;
                }
                if (!voiceActive) {
                    status = (!headphonesOnly || headphones)
                            ? "Nasłuchuję…"
                            : "Podłącz słuchawki — do tego czasu nie ściszam";
                }
            }

            float effFloor = Math.max(floor, MIN_FLOOR_DB);
            boolean loud = db > effFloor + thresholdDb;

            // Tło śledzimy powoli (szybciej w dół). W trakcie głośnych dźwięków bardzo
            // powoli, żeby stały hałas (np. odkurzacz) nie ściszał muzyki na zawsze.
            float rate;
            if (db < floor) rate = 0.05f;
            else if (!voiceActive && !loud) rate = 0.003f;
            else rate = 0.0008f;
            floor += (db - floor) * rate;
            floorDb = floor;

            hits = loud ? Math.min(hits + 1, TRIGGER_FRAMES * 3) : Math.max(hits - 1, 0);
            long now = SystemClock.elapsedRealtime();

            if (hits >= TRIGGER_FRAMES) {
                lastVoice = now;
                if (!voiceActive) {
                    boolean allowed = !headphonesOnly || headphones;
                    if (allowed && am.isMusicActive()) {
                        voiceActive = true;
                        main.post(this::duck);
                    }
                }
            } else if (loud && voiceActive) {
                lastVoice = now;
            }

            if (voiceActive && now - lastVoice > holdMs) {
                voiceActive = false;
                main.post(this::restore);
            }
        }

        try { rec.stop(); } catch (IllegalStateException ignored) { }
        rec.release();
    }

    /**
     * Wybiera mikrofon zgodnie z ustawieniem. Zwraca id wybranego urządzenia.
     * Mikrofon słuchawek: przewodowe (jack) i USB-C. Mikrofon słuchawek Bluetooth
     * pomijamy, bo jego użycie przełącza słuchawki w tryb rozmowy i psuje dźwięk muzyki.
     * Przejściówka USB-C bez mikrofonu potrafi "udawać" wejście audio, dlatego
     * w trybie "telefon" wymuszamy wbudowany mikrofon.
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
        AudioDeviceInfo chosen;
        if (micSource == Prefs.MIC_HEADSET && headset != null) {
            chosen = headset;
            micLabel = "Mikrofon: słuchawki";
        } else {
            chosen = builtin;
            micLabel = micSource == Prefs.MIC_HEADSET
                    ? "Mikrofon: telefon (w słuchawkach nie znaleziono mikrofonu)"
                    : "Mikrofon: telefon";
        }
        int id = chosen != null ? chosen.getId() : -1;
        if (id != currentId) {
            rec.setPreferredDevice(chosen);
        }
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

    // ---------------------------------------------------------------- ściszanie

    private void duck() {
        if (ducked) return;
        if (pauseMode) {
            if (am.isMusicActive()) {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
                pausedByUs = true;
            }
        } else {
            savedVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            duckedVolume = Math.round(savedVolume * duckPercent / 100f);
            if (duckedVolume < savedVolume) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, duckedVolume, 0);
            }
        }
        ducked = true;
        status = pauseMode ? "Ktoś mówi — muzyka wstrzymana" : "Ktoś mówi — muzyka ściszona";
    }

    private void restore() {
        if (!ducked) return;
        ducked = false;
        status = "Nasłuchuję…";
        if (pauseMode) {
            if (pausedByUs) {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
            }
            pausedByUs = false;
            return;
        }
        final int target = savedVolume;
        final int expected = duckedVolume;
        savedVolume = -1;
        duckedVolume = -1;
        if (target < 0) return;
        // Jeśli w międzyczasie sam zmieniłeś głośność, zostawiamy Twoje ustawienie.
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != expected) return;
        fadeUp(target);
    }

    /** Płynny powrót głośności, krok co 80 ms. */
    private void fadeUp(final int target) {
        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (ducked || cur >= target) return;
        am.setStreamVolume(AudioManager.STREAM_MUSIC, cur + 1, 0);
        main.postDelayed(() -> fadeUp(target), 80);
    }

    private void sendMediaKey(int code) {
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    // ---------------------------------------------------------------- koniec

    @Override
    public void onDestroy() {
        stopFlag = true;
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(this);
        if (worker != null) {
            try { worker.join(500); } catch (InterruptedException ignored) { }
            worker = null;
        }
        main.removeCallbacksAndMessages(null);
        restore();
        running = false;
        levelDb = -90f;
        status = "";
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /** Prosty filtr bikwadratowy (RBJ) do wycięcia pasma mowy 300–3400 Hz. */
    static final class Biquad {
        private final double b0, b1, b2, a1, a2;
        private double x1, x2, y1, y2;

        private Biquad(double b0, double b1, double b2, double a0, double a1, double a2) {
            this.b0 = b0 / a0;
            this.b1 = b1 / a0;
            this.b2 = b2 / a0;
            this.a1 = a1 / a0;
            this.a2 = a2 / a0;
        }

        static Biquad lowPass(int fs, float f0) {
            double w = 2 * Math.PI * f0 / fs, c = Math.cos(w), alpha = Math.sin(w) / (2 * 0.7071);
            return new Biquad((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha);
        }

        static Biquad highPass(int fs, float f0) {
            double w = 2 * Math.PI * f0 / fs, c = Math.cos(w), alpha = Math.sin(w) / (2 * 0.7071);
            return new Biquad((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha);
        }

        double process(double x) {
            double y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1; x1 = x;
            y2 = y1; y1 = y;
            return y;
        }
    }
}
