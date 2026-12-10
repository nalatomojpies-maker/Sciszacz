package pl.sciszacz;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Sprawdza najnowsze wydanie na GitHubie i instaluje je przez PackageInstaller. */
final class Updater {
    static final String REPO = "nalatomojpies-maker/Sciszacz";
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    static final String RELEASES_PAGE = "https://github.com/" + REPO + "/releases/latest";

    static final class Release {
        int versionCode;
        String apkUrl;
        long size;
    }

    interface CheckCallback { void done(Release newer, String error); }

    /** Jedno wydanie z listy: numer, data, link do pliku tej wersji aplikacji (Breakdown / BreakdownX). */
    static final class Old {
        int versionCode;
        long date;
        String apkUrl;
    }

    interface ListCallback { void done(java.util.List<Old> list, String error); }

    /** Lista dostępnych wydań (najnowsze pierwsze) — tylko te, które mają plik tej wersji aplikacji. */
    static void listReleases(ListCallback cb) {
        new Thread(() -> {
            java.util.List<Old> out = new java.util.ArrayList<>();
            String err = null;
            HttpURLConnection con = null;
            try {
                con = (HttpURLConnection) new URL("https://api.github.com/repos/" + REPO + "/releases?per_page=30")
                        .openConnection();
                con.setConnectTimeout(8000);
                con.setReadTimeout(8000);
                con.setRequestProperty("Accept", "application/vnd.github+json");
                if (con.getResponseCode() != 200) throw new Exception("GitHub: " + con.getResponseCode());
                JSONArray arr = new JSONArray(readAll(con.getInputStream()));
                java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US);
                iso.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject j = arr.getJSONObject(i);
                    String tag = j.optString("tag_name", "");
                    String num = tag.replaceAll("[^0-9]", "");
                    if (num.isEmpty()) continue;
                    JSONArray assets = j.getJSONArray("assets");
                    for (int k = 0; k < assets.length(); k++) {
                        JSONObject a = assets.getJSONObject(k);
                        if (a.getString("name").equals(BuildConfig.APK_NAME)) {
                            Old o = new Old();
                            o.versionCode = Integer.parseInt(num);
                            o.apkUrl = a.getString("browser_download_url");
                            try { o.date = iso.parse(j.optString("published_at", "")).getTime(); } catch (Exception ignored) { }
                            out.add(o);
                        }
                    }
                }
            } catch (Exception e) {
                err = e.getMessage() != null ? e.getMessage() : e.toString();
            } finally {
                if (con != null) con.disconnect();
            }
            final String fe = err;
            MAIN.post(() -> cb.done(out, fe));
        }, "releases").start();
    }
    interface ProgressCallback { void progress(int percent); void done(String error); }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Updater() {}

    /** Nazwa wersji z numeru wydania: 58 = 0.70 BETA, każde kolejne +0.01. */
    static String versionName(int vc) {
        int n = 70 + vc - 58;
        return String.format(java.util.Locale.US, "%d.%02d BETA", n / 100, n % 100);
    }

    static int installedVersion(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return (int) pi.getLongVersionCode();
        } catch (Exception e) {
            return 0;
        }
    }

    static String installedName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** Wynik: newer == null i error == null oznacza „masz najnowszą”. */
    static void check(Context ctx, CheckCallback cb) {
        final Context c = ctx.getApplicationContext();
        new Thread(() -> {
            Release r = null;
            String err = null;
            HttpURLConnection con = null;
            try {
                con = (HttpURLConnection) new URL(API).openConnection();
                con.setConnectTimeout(8000);
                con.setReadTimeout(8000);
                con.setRequestProperty("Accept", "application/vnd.github+json");
                if (con.getResponseCode() != 200) throw new Exception("GitHub: " + con.getResponseCode());
                JSONObject j = new JSONObject(readAll(con.getInputStream()));
                String tag = j.optString("tag_name", "");
                int vc = Integer.parseInt(tag.replaceAll("[^0-9]", ""));
                JSONArray assets = j.getJSONArray("assets");
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (a.getString("name").equals(BuildConfig.APK_NAME)) {   // Breakdown.apk albo BreakdownX.apk
                        if (vc > installedVersion(c)) {
                            r = new Release();
                            r.versionCode = vc;
                            r.apkUrl = a.getString("browser_download_url");
                            r.size = a.optLong("size", 0);
                        }
                        break;
                    }
                }
                Prefs.get(c).edit().putLong("last_update_check", System.currentTimeMillis()).apply();
            } catch (Exception e) {
                err = Lang.s(c, R.string.err_update_check);
            } finally {
                if (con != null) con.disconnect();
            }
            final Release fr = r;
            final String fe = err;
            MAIN.post(() -> cb.done(fr, fe));
        }, "update-check").start();
    }

    /** Pobiera APK prosto do sesji instalatora i prosi użytkownika o potwierdzenie. */
    static void install(Context ctx, Release r, ProgressCallback cb) {
        final Context c = ctx.getApplicationContext();
        new Thread(() -> {
            String err = null;
            HttpURLConnection con = null;
            PackageInstaller.Session session = null;
            try {
                con = (HttpURLConnection) new URL(r.apkUrl).openConnection();
                con.setInstanceFollowRedirects(true);
                con.setConnectTimeout(10000);
                con.setReadTimeout(20000);
                if (con.getResponseCode() != 200) throw new Exception("HTTP " + con.getResponseCode());
                long total = con.getContentLengthLong() > 0 ? con.getContentLengthLong() : r.size;

                PackageInstaller pi = c.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(c.getPackageName());
                int id = pi.createSession(params);
                session = pi.openSession(id);

                try (InputStream in = con.getInputStream();
                     OutputStream out = session.openWrite("app.apk", 0, total > 0 ? total : -1)) {
                    byte[] buf = new byte[16384];
                    long done = 0;
                    int last = -1, n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            int p = (int) (done * 100 / total);
                            if (p != last) {
                                last = p;
                                final int fp = p;
                                MAIN.post(() -> cb.progress(fp));
                            }
                        }
                    }
                    session.fsync(out);
                }

                Intent i = new Intent(c, InstallReceiver.class);
                PendingIntent pend = PendingIntent.getBroadcast(c, 7, i,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                session.commit(pend.getIntentSender());
                session.close();
                session = null;
            } catch (Exception e) {
                err = Lang.s(c, R.string.err_download);
                if (session != null) session.abandon();
            } finally {
                if (con != null) con.disconnect();
            }
            final String fe = err;
            MAIN.post(() -> cb.done(fe));
        }, "update-install").start();
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }
}
