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
 * Przy każdym wykryciu powstaje nagranie (X s przed + Y s po); trzymamy kilka ostatnich.
 */
final class Replay {
    private static final int RATE = 16000;
    private static final int PRE = RATE * 10;            // pamięć: do 10 s wstecz
    static volatile int preSec = 6, postSec = 5, maxClips = 3;
    private static final short[] ring = new short[PRE];
    private static int ringPos;
    private static boolean ringFull;

    static final class Clip {
        short[] data;
        int len, postLeft;
        long time;
    }

    private static final List<Clip> clips = new ArrayList<>();   // najnowsze na końcu
    /** Zmienia się przy każdej zmianie listy — ekran przebudowuje wiersze tylko wtedy. */
    static volatile int version;
    static volatile boolean playing;

    private Replay() { }

    /** Wywoływane z pętli nasłuchu co 20 ms (16 kHz). */
    static synchronized void write(short[] buf, int n) {
        for (int i = 0; i < n; i++) {
            ring[ringPos++] = buf[i];
            if (ringPos >= PRE) { ringPos = 0; ringFull = true; }
        }
        Clip c = clips.isEmpty() ? null : clips.get(clips.size() - 1);
        if (c != null && c.postLeft > 0) {
            int k = Math.min(n, c.postLeft);
            System.arraycopy(buf, 0, c.data, c.len, k);
            c.len += k;
            c.postLeft -= k;
        }
    }

    /** Początek zdarzenia: skopiuj to, co było przed nim, i nagrywaj jeszcze chwilę. */
    static synchronized void mark() {
        if (playing) return;
        Clip last = clips.isEmpty() ? null : clips.get(clips.size() - 1);
        if (last != null && last.postLeft > 0) return;   // to samo zdarzenie wciąż się nagrywa
        int want = Math.max(1, Math.min(10, preSec)) * RATE;
        int have = Math.min(want, ringFull ? PRE : ringPos);
        int post = Math.max(1, Math.min(10, postSec)) * RATE;
        Clip c = new Clip();
        c.data = new short[have + post];
        int start = ((ringPos - have) % PRE + PRE) % PRE;
        for (int i = 0; i < have; i++) c.data[i] = ring[(start + i) % PRE];
        c.len = have;
        c.postLeft = post;
        c.time = System.currentTimeMillis();
        clips.add(c);
        while (clips.size() > Math.max(1, maxClips)) clips.remove(0);
        version++;
    }

    static synchronized boolean has() {
        return !clips.isEmpty();
    }

    /** Czasy nagrań (najnowsze pierwsze) i ich długości w sekundach. */
    static synchronized long[][] list() {
        long[][] out = new long[clips.size()][];
        for (int i = 0; i < clips.size(); i++) {
            Clip c = clips.get(clips.size() - 1 - i);
            out[i] = new long[]{c.time, (c.len + c.postLeft) / RATE};
        }
        return out;
    }

    static synchronized void delete(long time) {
        for (int i = 0; i < clips.size(); i++) {
            if (clips.get(i).time == time) { clips.remove(i); version++; return; }
        }
    }

    static synchronized void trim() {
        while (clips.size() > Math.max(1, maxClips)) { clips.remove(0); version++; }
    }

    static synchronized void clear() {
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
        play(ctx, t);
    }

    /** Odtwórz nagranie w słuchawkach; odtwarzacz muzyki na ten czas jest zatrzymany. */
    static void play(Context ctx, long time) {
        final short[] data;
        final int len;
        synchronized (Replay.class) {
            if (playing) return;
            Clip c = null;
            for (Clip x : clips) if (x.time == time) c = x;
            if (c == null) return;
            data = c.data;
            len = c.len;
            playing = true;
        }
        final AudioManager am = (AudioManager) ctx.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        new Thread(() -> {
            AudioTrack t = null;
            boolean paused = false;
            try {
                if (am != null && am.isMusicActive()) {          // muzyka cicho na czas powtórki
                    am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE));
                    am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE));
                    paused = true;
                    Thread.sleep(250);
                }
                // głośniej i czytelniej: normalizacja do ok. −3 dBFS
                int peak = 1;
                for (int i = 0; i < len; i++) peak = Math.max(peak, Math.abs(data[i]));
                float g = Math.min(12f, 23000f / peak);
                short[] out = new short[len];
                for (int i = 0; i < len; i++) out[i] = (short) Math.max(-32767, Math.min(32767, data[i] * g));
                t = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(Math.max(2, len * 2))
                        .build();
                t.write(out, 0, len);
                t.play();
                Thread.sleep(len * 1000L / RATE + 300);
            } catch (Exception ignored) {
            } finally {
                if (t != null) try { t.release(); } catch (Exception ignored) { }
                if (paused && am != null) {
                    am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY));
                    am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY));
                }
                playing = false;
            }
        }, "replay").start();
    }
}
