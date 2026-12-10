package pl.sciszacz;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * „Co przegapiłem?” — pamięć ostatnich sekund z mikrofonu (tylko w RAM, nigdy nie zapisywana).
 * Nagranie: X s przed dźwiękiem + cały dźwięk + Y s po jego końcu (Y ≤ „Powrót po ciszy”),
 * najpóźniej do powrotu odtwarzania. Trzymamy kilka ostatnich.
 */
final class Replay {
    private static final int RATE = 16000;
    private static final int PRE = RATE * 10;            // pamięć: do 10 s wstecz
    static volatile int preSec = 6, postSec = 5, maxClips = 3;
    /** Całe zdarzenie: nagrywaj ciągiem aż do powrotu odtwarzania (najwyżej 2 min). */
    static volatile boolean fullEvent;
    static volatile int holdSec = 10;                   // „Powrót po ciszy” — górna granica sekund „po”
    private static final int MAX_LEN = RATE * 120;     // najdłuższe nagranie: 2 min
    private static final short[] ring = new short[PRE];
    private static int ringPos;
    private static boolean ringFull;

    static final class Clip {
        short[] data;
        int len;
        boolean open;                       // wciąż się nagrywa
        int quietLeft;                      // ile próbek ciszy jeszcze dograć po ostatnim dźwięku
        long time;
        float startAt;                      // miejsce wybrane na pasku przed odtworzeniem (0..1)
    }

    private static final List<Clip> clips = new ArrayList<>();   // najnowsze na końcu
    /** Zmienia się przy każdej zmianie listy — ekran przebudowuje wiersze tylko wtedy. */
    static volatile int version;
    static volatile boolean playing;

    private Replay() { }

    /** Sekundy dogrywane po ostatnim wykrytym dźwięku — nigdy więcej niż „Powrót po ciszy”. */
    private static int afterSamples() {
        int hold = Math.max(1, holdSec);
        int sec = fullEvent ? hold : Math.max(1, Math.min(hold, postSec));
        return sec * RATE;
    }

    private static Clip openClip() {
        Clip c = clips.isEmpty() ? null : clips.get(clips.size() - 1);
        return c != null && c.open ? c : null;
    }

    private static void close(Clip c) {
        c.open = false;
        c.quietLeft = 0;
        c.data = java.util.Arrays.copyOf(c.data, c.len);
        version++;                                   // nagranie kompletne — ekran pokaże „graj”
    }

    /** Wywoływane z pętli nasłuchu co 20 ms (16 kHz). */
    static synchronized void write(short[] buf, int n) {
        for (int i = 0; i < n; i++) {
            ring[ringPos++] = buf[i];
            if (ringPos >= PRE) { ringPos = 0; ringFull = true; }
        }
        Clip c = openClip();
        if (c == null) return;
        if (c.len + n > c.data.length) {                 // bufor rośnie, póki trwa zdarzenie
            int cap = Math.min(MAX_LEN, Math.max(c.len + n, c.data.length * 2));
            if (c.len + n > cap) { close(c); return; }   // limit 2 min
            c.data = java.util.Arrays.copyOf(c.data, cap);
        }
        System.arraycopy(buf, 0, c.data, c.len, n);
        c.len += n;
        c.quietLeft -= n;
        if (c.quietLeft <= 0) close(c);                  // minęło X s bez dźwięku
    }

    /** Ramka z wykrytym dźwiękiem: odlicz sekundy „po” od nowa. */
    static synchronized void heard() {
        Clip c = openClip();
        if (c != null) c.quietLeft = afterSamples();
    }

    /** Początek zdarzenia: skopiuj X s sprzed dźwięku i nagrywaj, dopóki trwa. */
    static synchronized void mark() {
        if (playing) return;
        Clip open = openClip();
        if (open != null) { open.quietLeft = afterSamples(); return; }   // to samo zdarzenie
        int preMax = Math.min(10, Math.max(1, holdSec));
        int want = Math.max(1, Math.min(preMax, preSec)) * RATE;
        int have = Math.min(want, ringFull ? PRE : ringPos);
        Clip c = new Clip();
        c.data = new short[have + RATE * 10];
        int start = ((ringPos - have) % PRE + PRE) % PRE;
        for (int i = 0; i < have; i++) c.data[i] = ring[(start + i) % PRE];
        c.len = have;
        c.open = true;
        c.quietLeft = afterSamples();
        c.time = System.currentTimeMillis();
        clips.add(c);
        while (clips.size() > Math.max(1, maxClips)) clips.remove(0);
        version++;
    }

    /** Powrót odtwarzania: nagranie kończy się najpóźniej teraz. */
    static synchronized void endEvent() {
        Clip c = openClip();
        if (c != null) close(c);
    }

    static synchronized boolean has() {
        return !clips.isEmpty();
    }

    /** Czasy nagrań (najnowsze pierwsze) i ich długości w sekundach. */
    static synchronized long[][] list() {
        long[][] out = new long[clips.size()][];
        for (int i = 0; i < clips.size(); i++) {
            Clip c = clips.get(clips.size() - 1 - i);
            out[i] = new long[]{c.time, c.len / RATE};
        }
        return out;
    }

    static synchronized void delete(long time) {
        if (curTime == time) stop();
        for (int i = 0; i < clips.size(); i++) {
            if (clips.get(i).time == time) { clips.remove(i); version++; return; }
        }
    }

    static synchronized void trim() {
        while (clips.size() > Math.max(1, maxClips)) { clips.remove(0); version++; }
    }

    /** Słuchawki odłączone: zapomnij bufor (nie nagrywamy bez słuchawek). */
    static synchronized void resetRing() {
        ringPos = 0;
        ringFull = false;
        java.util.Arrays.fill(ring, (short) 0);
    }

    static synchronized void clear() {
        stop();
        clips.clear();
        ringPos = 0;
        ringFull = false;
        java.util.Arrays.fill(ring, (short) 0);
        version++;
    }

    static void playLatest(Context ctx) {
        long t;
        synchronized (Replay.class) {
            if (clips.isEmpty()) return;
            t = clips.get(clips.size() - 1).time;
        }
        toggle(ctx, t);
    }

    // ---- odtwarzanie z pauzą i przewijaniem
    private static AudioTrack cur;
    static volatile long curTime = -1;          // które nagranie jest załadowane
    static volatile boolean paused;
    private static int curLen;
    private static boolean musicPaused;
    private static AudioManager amRef;

    /** Graj / pauza / wznów dla danego nagrania. */
    static synchronized void toggle(Context ctx, long time) {
        if (cur != null && curTime == time) {
            try {
                if (paused) { cur.play(); paused = false; }
                else { cur.pause(); paused = true; }
            } catch (Exception ignored) { }
            version++;
            return;
        }
        stop();
        Clip c = null;
        for (Clip x : clips) if (x.time == time) c = x;
        if (c == null || c.open) return;   // jeszcze się nagrywa — odtwarzamy dopiero całość
        amRef = (AudioManager) ctx.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        if (amRef != null && amRef.isMusicActive()) {           // muzyka zatrzymana na czas powtórki
            media(KeyEvent.KEYCODE_MEDIA_PAUSE);
            musicPaused = true;
        }
        int len = c.len;
        int peak = 1;
        for (int i = 0; i < len; i++) peak = Math.max(peak, Math.abs(c.data[i]));
        // normalizacja + 30% głośniej; szczyty łagodnie zaokrąglane zamiast przesterowania
        float g = Math.min(16f, 23000f / peak) * 1.3f;
        short[] out = new short[Math.max(2, len)];
        for (int i = 0; i < len; i++) {
            float x = c.data[i] * g / 32767f;
            float y = Math.abs(x) < 0.7f ? x : Math.signum(x) * (0.7f + 0.3f * (float) Math.tanh((Math.abs(x) - 0.7f) / 0.3f));
            out[i] = (short) Math.round(y * 32767f);
        }
        curData = out;
        curLen = out.length;
        int from = c.startAt > 0f && c.startAt < 0.99f ? Math.round(c.startAt * out.length) : 0;
        c.startAt = 0f;
        if (!load(from, true)) { stop(); return; }
        curTime = time;
        paused = false;
        playing = true;
        version++;
        watch(cur);
    }

    /** Pilnuje końca nagrania (co 150 ms, tylko gdy coś gra). */
    private static void watch(final AudioTrack mine) {
        new Thread(() -> {
            while (true) {
                try { Thread.sleep(150); } catch (InterruptedException e) { return; }
                synchronized (Replay.class) {
                    if (cur != mine) return;
                    if (!paused && progress() >= 0.999f) { stop(); return; }
                }
            }
        }, "replay-watch").start();
    }

    private static short[] curData;
    private static int curOffset;               // od której próbki gra bieżąca ścieżka

    /**
     * (Prze)ładuj ścieżkę od danej próbki. Przewijanie = nowa krótka ścieżka od wybranego miejsca —
     * działa na każdym telefonie (zmiana pozycji w gotowej ścieżce bywa przez system ignorowana).
     */
    private static boolean load(int from, boolean play) {
        if (cur != null) {
            try { cur.stop(); } catch (Exception ignored) { }
            try { cur.release(); } catch (Exception ignored) { }
            cur = null;
        }
        from = Math.max(0, Math.min(curLen - 2, from));
        int n = curLen - from;
        try {
            cur = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(n * 2)
                    .build();
            cur.write(curData, from, n);
            curOffset = from;
            if (play) cur.play();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 0..1 — postęp załadowanego nagrania. */
    static synchronized float progress() {
        if (cur == null || curLen <= 0) return 0f;
        try {
            return Math.min(1f, (curOffset + (cur.getPlaybackHeadPosition() & 0xFFFFFFFFL)) / (float) curLen);
        } catch (Exception e) { return 0f; }
    }

    /** Czy nagranie jeszcze trwa (zbiera sekundy „po”). */
    static synchronized boolean recording(long time) {
        for (Clip x : clips) if (x.time == time) return x.open;
        return false;
    }

    static synchronized int lengthSec(long time) {
        for (Clip x : clips) if (x.time == time)
            return Math.round(x.len / (float) RATE);
        return 0;
    }

    /** Przewiń nagranie do miejsca (0..1) — także zanim zacznie grać. */
    static synchronized void seekTo(long time, float f) {
        if (cur != null && curTime == time) { seek(f); return; }
        for (Clip x : clips) if (x.time == time) x.startAt = f;
    }

    static synchronized float startAt(long time) {
        for (Clip x : clips) if (x.time == time) return x.startAt;
        return 0f;
    }

    /** Przewiń do miejsca (0..1). */
    static synchronized void seek(float f) {
        if (cur == null) return;
        final AudioTrack before = cur;
        if (!load(Math.round(f * curLen), !paused)) stop();
        if (before != cur) watch(cur);
    }

    static synchronized void stop() {
        if (cur != null) {
            try { cur.stop(); } catch (Exception ignored) { }
            try { cur.release(); } catch (Exception ignored) { }
        }
        cur = null;
        curData = null;
        curOffset = 0;
        if (curTime != -1) version++;
        curTime = -1;
        paused = false;
        playing = false;
        if (musicPaused) {
            musicPaused = false;
            media(KeyEvent.KEYCODE_MEDIA_PLAY);
        }
    }

    private static void media(int code) {
        if (amRef == null) return;
        amRef.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        amRef.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }
}
