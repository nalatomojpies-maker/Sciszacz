package pl.sciszacz;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;

/** Eksport / import wszystkich ustawień do pliku JSON (przez systemowy wybór pliku — bez zgód). */
final class Backup {
    private static boolean skip(String k) {
        return k.equals(Prefs.WAS_RUNNING) || k.startsWith("bat_") || k.equals("last_update_check")
                || k.startsWith("ui_");
    }

    private Backup() {}

    static void export(Context c, Uri uri) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "Breakdown");
        root.put("version", Updater.installedName(c));
        JSONObject data = new JSONObject();
        for (Map.Entry<String, ?> e : Prefs.get(c).getAll().entrySet()) {
            if (skip(e.getKey())) continue;
            Object v = e.getValue();
            JSONObject item = new JSONObject();
            if (v instanceof Boolean) item.put("t", "b");
            else if (v instanceof Integer) item.put("t", "i");
            else if (v instanceof Long) item.put("t", "l");
            else if (v instanceof Float) item.put("t", "f");
            else if (v instanceof String) item.put("t", "s");
            else continue;
            item.put("v", v);
            data.put(e.getKey(), item);
        }
        root.put("settings", data);
        try (OutputStream out = c.getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new Exception("no stream");
            out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
        }
    }

    static void importFrom(Context c, Uri uri) throws Exception {
        String text;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new Exception("no stream");
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            text = b.toString("UTF-8");
        }
        JSONObject root = new JSONObject(text);
        if (!"Breakdown".equals(root.optString("app"))) throw new Exception("not a Breakdown file");
        JSONObject data = root.getJSONObject("settings");
        SharedPreferences.Editor e = Prefs.get(c).edit();
        Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            if (skip(k)) continue;
            JSONObject item = data.getJSONObject(k);
            switch (item.getString("t")) {
                case "b": e.putBoolean(k, item.getBoolean("v")); break;
                case "i": e.putInt(k, item.getInt("v")); break;
                case "l": e.putLong(k, item.getLong("v")); break;
                case "f": e.putFloat(k, (float) item.getDouble("v")); break;
                case "s": e.putString(k, item.getString("v")); break;
                default: break;
            }
        }
        e.apply();
    }
}
