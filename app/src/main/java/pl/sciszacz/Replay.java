package pl.sciszacz;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/**
 * „Co przegapiłem?” — pamięć ostatnich sekund z mikrofonu (tylko w RAM, nigdy nie zapisywana).
 * Przy wykryciu dźwięku zapamiętuje kilka sekund przed i po (domyślnie 6 s i 5 s, do 10 s) —
 * można to odsłuchać jednym stuknięciem.
 */
final class Replay {
    private static final int RATE = 16000;
    static final int MAX_S = 10;
    private static final int RING = RATE * MAX_S;
    private static final short[] ring = new short[RING];
    private static volatile int pre = RATE * 6, post = RATE * 5;
    private static int ringPos;
    private static boolean ringFull;

    private static short[] clip;           // ostatnie zdarzenie
    private static int clipLen, postLeft;
    static volatile long clipTime;
    static volatile boolean playing;

    private Replay() { }

    /** Długość powtórki w sekundach (1..10 przed i po zdarzeniu). */
    static void setLengths(int preS, int postS) {
        pre = RATE * Math.max(1, Math.min(MAX_S, preS));
        post = RATE * Math.max(1, Math.min(MAX_S, postS));
    }

    /** Wywoływane z pętli nasłuchu co 20 ms (16 kHz). */
    static synchronized void write(short[] buf, int n) {
        for (int i = 0; i < n; i++) {
            ring[ringPos++] = buf[i];
            if (ringPos >= RING) { ringPos = 0; ringFull = true; }
        }
        if (postLeft > 0 && clip != null) {
            int k = Math.min(n, postLeft);
            System.arraycopy(buf, 0, clip, clipLen, k);
            clipLen += k;
            postLeft -= k;
        }
    }

    /** Początek zdarzenia: skopiuj to, co było przed nim, i nagrywaj jeszcze chwilę. */
    static synchronized void mark() {
        if (postLeft > 0 || playing) return;       // trwa już zapis tego zdarzenia
        int stored = ringFull ? RING : ringPos;
        int have = Math.min(stored, pre);
        int p = post;
        clip = new short[have + p];
        int start = ((ringPos - have) % RING + RING) % RING;   // ostatnie „have” próbek
        for (int i = 0; i < have; i++) clip[i] = ring[(start + i) % RING];
        clipLen = have;
        postLeft = p;
        clipTime = System.currentTimeMillis();
    }

    static synchronized boolean has() {
        return clip != null && clipLen > RATE;
    }

    static synchronized void clear() {
        clip = null;
        clipLen = 0;
        postLeft = 0;
        ringPos = 0;
        ringFull = false;
        java.util.Arrays.fill(ring, (short) 0);
    }

    /** Odtwórz zapamiętane zdarzenie w słuchawkach (w osobnym wątku). */
    static void play() {
        final short[] data;
        final int len;
        synchronized (Replay.class) {
            if (clip == null || playing) return;
            data = clip;
            len = clipLen;
            playing = true;
        }
        new Thread(() -> {
            AudioTrack t = null;
            try {
                // głośniej i czytelniej: normalizacja do −3 dBFS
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
                        .setBufferSizeInBytes(len * 2)
                        .build();
                t.write(out, 0, len);
                t.play();
                Thread.sleep(len * 1000L / RATE + 300);
            } catch (Exception ignored) {
            } finally {
                if (t != null) try { t.release(); } catch (Exception ignored) { }
                playing = false;
            }
        }, "replay").start();
    }
}
