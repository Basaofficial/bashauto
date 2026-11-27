package com.basa.bashauto;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Provjera novih verzija na GitHubu (Basaofficial/bashauto) i instalacija preko PackageInstallera.
 * Načini: "auto" (sam preuzme i instalira), "ask" (pita), "off".
 *
 * Posebno za Android Auto: ako je aplikacija instalirana "kao s Play Storea" (adb -i com.android.vending),
 * samo-ažuriranje bi skinulo tu oznaku i Android Auto je više ne bi prikazivao. Tada se ne instalira
 * automatski, nego pita i objasni.
 */
public class Updater {
    public interface Ui { void onUpdate(String state, JSONObject info); }

    static final String API = "https://api.github.com/repos/Basaofficial/bashauto/releases/latest";
    static final String CH = "bash_update";
    static final int NOTIF = 50;

    public static volatile Ui ui;
    static volatile boolean busy;
    public static volatile JSONObject latest;   // {ver, code, tag, url, page, size, notes}
    static volatile File readyFile;

    static SharedPreferences prefs(Context c) { return App.prefs(c); }

    public static String mode(Context c) { return prefs(c).getString("upd", "auto"); }

    public static void setMode(Context c, String m) { prefs(c).edit().putString("upd", m).apply(); }

    public static int currentCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) { return 0; }
    }

    public static String currentName(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Exception e) { return "?"; }
    }

    /** Da li je instalirana s oznakom Play Storea (potrebno za Android Auto). */
    @SuppressWarnings("deprecation")
    public static boolean playMarked(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            String inst = Build.VERSION.SDK_INT >= 30
                    ? pm.getInstallSourceInfo(c.getPackageName()).getInstallingPackageName()
                    : pm.getInstallerPackageName(c.getPackageName());
            return "com.android.vending".equals(inst);
        } catch (Exception e) { return false; }
    }

    static boolean online(Context c) {
        try {
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            Network n = cm.getActiveNetwork();
            if (n == null) return false;
            NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) { return false; }
    }

    static void emit(String state, JSONObject extra) {
        Ui l = ui;
        if (l == null) return;
        State.runMain(() -> {
            try {
                JSONObject o = extra != null ? new JSONObject(extra.toString()) : new JSONObject();
                l.onUpdate(state, o);
            } catch (Exception ignored) { }
        });
    }

    static void emit(String state) { emit(state, latest); }

    public static void maybeCheck(Context c, long minGapMs) {
        long last = prefs(c).getLong("lastCheck", 0);
        if (System.currentTimeMillis() - last > minGapMs) checkAsync(c, false);
        else if (latest != null) offer(c.getApplicationContext(), false);
    }

    public static void checkAsync(Context c, boolean manual) {
        final Context app = c.getApplicationContext();
        new Thread(() -> check(app, manual), "update-check").start();
    }

    static void checkNow(Context c) { check(c.getApplicationContext(), false); }

    private static void check(Context c, boolean manual) {
        SharedPreferences p = prefs(c);
        if ("off".equals(mode(c)) && !manual) return;
        if (busy) return;
        if (!online(c)) { if (manual) emit("offline", null); return; }
        if (manual) emit("checking", null);
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(API).openConnection();
            con.setRequestProperty("Accept", "application/vnd.github+json");
            con.setRequestProperty("User-Agent", "BashAuto-Android");
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            if (con.getResponseCode() != 200) throw new Exception("HTTP " + con.getResponseCode());
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = con.getInputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            }
            JSONObject r = new JSONObject(bo.toString("UTF-8"));
            p.edit().putLong("lastCheck", System.currentTimeMillis()).apply();

            String tag = r.optString("tag_name", "v0");
            String digits = tag.replaceAll("[^0-9]", "");
            int code = digits.isEmpty() ? 0 : Integer.parseInt(digits);
            String url = null;
            long size = 0;
            JSONArray assets = r.optJSONArray("assets");
            if (assets != null) for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                if (a.optString("name").endsWith(".apk")) {
                    url = a.optString("browser_download_url");
                    size = a.optLong("size");
                    break;
                }
            }
            if (url == null || code <= currentCode(c)) {
                latest = null;
                State.I.updateVer = null;
                State.I.changed();
                if (manual) emit("none", null);
                return;
            }
            JSONObject l = new JSONObject();
            java.util.regex.Matcher vm = java.util.regex.Pattern.compile("(\\d+\\.\\d+\\.\\d+)").matcher(r.optString("name", ""));
            l.put("ver", vm.find() ? vm.group(1) : String.valueOf(code));
            l.put("code", code);
            l.put("tag", tag);
            l.put("url", url);
            l.put("page", r.optString("html_url", "https://github.com/Basaofficial/bashauto/releases/latest"));
            l.put("size", size);
            l.put("notes", r.optString("body", "").trim());
            latest = l;
            State.I.updateVer = l.optString("ver");
            State.I.changed();
            offer(c, manual);
        } catch (Exception e) {
            if (manual) {
                try { JSONObject x = new JSONObject(); x.put("msg", e.getMessage()); emit("error", x); } catch (Exception ignored) { }
            }
        }
    }

    /** Nova verzija postoji: automatski instaliraj ili ponudi. */
    static void offer(Context c, boolean manual) {
        if (latest == null || busy) return;
        boolean aa = playMarked(c);
        boolean auto = "auto".equals(mode(c)) && !manual && !aa;
        notifyNew(c, auto);
        if (auto) { downloadAndInstall(c); return; }
        long snooze = prefs(c).getLong("snoozeUntil", 0);
        if (!manual && System.currentTimeMillis() < snooze) return;
        try { latest.put("aa", aa); } catch (Exception ignored) { }
        emit("available");
    }

    public static void snooze(Context c) {
        prefs(c).edit().putLong("snoozeUntil", System.currentTimeMillis() + 12 * 3600_000L).apply();
    }

    static void notifyNew(Context c, boolean installing) {
        JSONObject l = latest;
        if (l == null || ui != null) return;
        int code = l.optInt("code");
        if (prefs(c).getInt("notifiedCode", 0) >= code) return;
        prefs(c).edit().putInt("notifiedCode", code).apply();
        notify(c, "🆕 #Bash Auto " + l.optString("ver"),
                installing ? "Nova verzija se instalira…" : "Nova verzija je spremna – dodirni", openApp(c));
    }

    public static void downloadAndInstall(Context c) {
        if (latest == null || busy) return;
        final Context app = c.getApplicationContext();
        final JSONObject l = latest;
        busy = true;
        new Thread(() -> {
            try {
                File f = new File(app.getCacheDir(), "update-" + l.optInt("code") + ".apk");
                long size = l.optLong("size");
                if (!f.exists() || f.length() != size) {
                    emit("downloading");
                    HttpURLConnection con = open(l.getString("url"));
                    int rc = con.getResponseCode();
                    int hops = 0;
                    while ((rc == 301 || rc == 302 || rc == 303 || rc == 307 || rc == 308) && hops++ < 5) {
                        String loc = con.getHeaderField("Location");
                        con.disconnect();
                        con = open(loc);
                        rc = con.getResponseCode();
                    }
                    if (rc != 200) throw new Exception("Preuzimanje: HTTP " + rc);
                    long total = size > 0 ? size : con.getContentLengthLong();
                    try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(f)) {
                        byte[] buf = new byte[16384];
                        long done = 0;
                        int n, lastPct = -1;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            done += n;
                            int pct = total > 0 ? (int) (done * 100 / total) : 0;
                            if (pct != lastPct && pct % 10 == 0) {
                                lastPct = pct;
                                JSONObject x = new JSONObject(l.toString());
                                x.put("pct", pct);
                                emit("progress", x);
                            }
                        }
                    }
                    if (size > 0 && f.length() != size) throw new Exception("APK nije kompletno preuzet");
                }
                readyFile = f;
                install(app, f);
            } catch (Exception e) {
                try { JSONObject x = new JSONObject(); x.put("msg", e.getMessage()); emit("error", x); } catch (Exception ignored) { }
            } finally {
                busy = false;
            }
        }, "update-dl").start();
    }

    static HttpURLConnection open(String u) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(u).openConnection();
        con.setInstanceFollowRedirects(true);
        con.setRequestProperty("User-Agent", "BashAuto-Android");
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        return con;
    }

    public static boolean canInstall(Context c) { return c.getPackageManager().canRequestPackageInstalls(); }

    static void install(Context c, File f) throws Exception {
        if (!canInstall(c)) {
            emit("perm");
            if (ui == null) notify(c, "⬆️ #Bash Auto ažuriranje", "Dozvoli instalaciju ažuriranja – dodirni ovdje.", openApp(c));
            return;
        }
        emit("installing");
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }
        int id = pi.createSession(params);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream out = s.openWrite("base.apk", 0, f.length()); InputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                s.fsync(out);
            }
            Intent i = new Intent(c, UpdateReceiver.class).setAction(UpdateReceiver.ACTION_STATUS);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent p = PendingIntent.getBroadcast(c, id, i, flags);
            s.commit(p.getIntentSender());
        }
    }

    public static void installReady(Context c) {
        File f = readyFile;
        if (f != null && f.exists()) {
            final Context app = c.getApplicationContext();
            new Thread(() -> {
                try { install(app, f); } catch (Exception e) {
                    try { JSONObject x = new JSONObject(); x.put("msg", e.getMessage()); emit("error", x); } catch (Exception ignored) { }
                }
            }).start();
        } else {
            downloadAndInstall(c);
        }
    }

    static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("openUpdate", true);
        return PendingIntent.getActivity(c, 77, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void notify(Context c, String title, String text, PendingIntent tap) {
        try {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CH, "Ažuriranja", NotificationManager.IMPORTANCE_DEFAULT));
            Notification n = new Notification.Builder(c, CH)
                    .setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setColor(0xFF00E676)
                    .setContentIntent(tap)
                    .build();
            nm.notify(NOTIF, n);
        } catch (Exception ignored) { }
    }
}
