package pl.sciszacz;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Zapisuje ostatnią awarię do pliku, żeby pokazać ją przy następnym uruchomieniu. */
final class CrashLog {
    private static final String FILE = "last_crash.txt";
    private static boolean installed;

    private CrashLog() {}

    static synchronized void install(Context c) {
        if (installed) return;
        installed = true;
        final File f = new File(c.getFilesDir(), FILE);
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try (FileOutputStream out = new FileOutputStream(f)) {
                StringWriter sw = new StringWriter();
                sw.append("Breakdown ").append(Updater.installedName(c))
                        .append(" · Android ").append(String.valueOf(android.os.Build.VERSION.SDK_INT))
                        .append(" · ").append(android.os.Build.MODEL).append("\n\n");
                e.printStackTrace(new PrintWriter(sw));
                out.write(sw.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) {
            }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    /** Zwraca zapisaną awarię (i ją kasuje) albo null. */
    static String take(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (!f.exists()) return null;
        try {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            return s.isEmpty() ? null : s;
        } catch (Exception e) {
            return null;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }
}
