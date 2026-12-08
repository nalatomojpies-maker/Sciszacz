package pl.sciszacz;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Zapisane warunki otoczenia: bramka ciszy + próg czułości, z nazwą. */
final class Envs {
    private static final String KEY = "envs";       // linie "id:gate:thX10:nazwa"
    private static final String NEXT = "envs_next";

    static final class Env {
        int id, gate, thX10;
        String name;     // null = nazwa wbudowana
    }

    private Envs() {}

    static List<Env> list(SharedPreferences p) {
        List<Env> out = new ArrayList<>();
        String raw = p.getString(KEY, null);
        if (raw == null) raw = "0:-70:100:\n1:-58:140:\n2:-46:200:";
        for (String line : raw.split("\n")) {
            String[] f = line.split(":", 4);
            if (f.length < 3) continue;
            try {
                Env e = new Env();
                e.id = Integer.parseInt(f[0]);
                e.gate = Integer.parseInt(f[1]);
                e.thX10 = Integer.parseInt(f[2]);
                e.name = f.length > 3 && !f[3].isEmpty() ? f[3] : null;
                out.add(e);
            } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    private static void store(SharedPreferences p, List<Env> l) {
        StringBuilder b = new StringBuilder();
        for (Env e : l) {
            if (b.length() > 0) b.append('\n');
            b.append(e.id).append(':').append(e.gate).append(':').append(e.thX10).append(':')
                    .append(e.name == null ? "" : e.name.replace(":", " ").replace("\n", " "));
        }
        p.edit().putString(KEY, b.toString()).apply();
    }

    static String name(Context c, Env e) {
        if (e.name != null) return e.name;
        switch (e.id) {
            case 0: return Lang.s(c, R.string.env_quiet);
            case 1: return Lang.s(c, R.string.env_medium);
            case 2: return Lang.s(c, R.string.env_loud);
            default: return "#" + e.id;
        }
    }

    static void add(SharedPreferences p, String name, int gate, int thX10) {
        List<Env> l = list(p);
        int id = Math.max(3, p.getInt(NEXT, 3));
        for (Env e : l) id = Math.max(id, e.id + 1);
        Env e = new Env();
        e.id = id;
        e.name = name;
        e.gate = gate;
        e.thX10 = thX10;
        l.add(e);
        p.edit().putInt(NEXT, id + 1).apply();
        store(p, l);
    }

    static void rename(SharedPreferences p, int id, String name) {
        List<Env> l = list(p);
        for (Env e : l) if (e.id == id) e.name = name;
        store(p, l);
    }

    static void delete(SharedPreferences p, int id) {
        List<Env> l = list(p);
        List<Env> keep = new ArrayList<>();
        for (Env e : l) if (e.id != id) keep.add(e);
        store(p, keep);
    }

    /** Ustawia warunki w aktywnym profilu. */
    static void apply(SharedPreferences p, Env e) {
        Prefs.putInt(p, Prefs.GATE_DB, e.gate);
        Prefs.putInt(p, Prefs.THRESH_X10, e.thX10);
    }
}
