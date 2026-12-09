package pl.sciszacz;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Dziennik zdarzeń: dopisuje linię tylko przy zdarzeniu; czytany wyłącznie przy wyświetlaniu. */
final class EventLog {
    private static final String FILE = "events.txt";
    private static final int KEEP = 1500;   // ~kilka tygodni — do statystyk

    static final class Event {
        long time;
        char type;   // S start, X stop, D ściszenie, P pauza, A alarm, R hałas, Z sen, U odłączone, T próba
        String arg;
    }

    private EventLog() {}

    static synchronized void add(Context c, char type, String arg) {
        File f = new File(c.getFilesDir(), FILE);
        try (FileOutputStream out = new FileOutputStream(f, true)) {
            String line = System.currentTimeMillis() + "|" + type + "|" + (arg == null ? "" : arg) + "\n";
            out.write(line.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
        if (f.length() > 60_000) trim(f);
    }

    private static void trim(File f) {
        try {
            List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            List<String> keep = lines.subList(Math.max(0, lines.size() - KEEP), lines.size());
            Files.write(f.toPath(), keep, StandardCharsets.UTF_8);
        } catch (Exception ignored) { }
    }

    /** Najnowsze najpierw. */
    static synchronized List<Event> read(Context c, int max) {
        List<Event> out = new ArrayList<>();
        File f = new File(c.getFilesDir(), FILE);
        if (!f.exists()) return out;
        try {
            for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                String[] p = line.split("\\|", 3);
                if (p.length < 2 || p[1].isEmpty()) continue;
                Event e = new Event();
                e.time = Long.parseLong(p[0]);
                e.type = p[1].charAt(0);
                e.arg = p.length > 2 ? p[2] : "";
                out.add(e);
            }
        } catch (Exception ignored) { }
        Collections.reverse(out);
        return out.size() > max ? out.subList(0, max) : out;
    }

    static synchronized void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        new File(c.getFilesDir(), FILE).delete();
    }
}
