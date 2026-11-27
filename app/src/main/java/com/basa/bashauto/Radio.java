package com.basa.bashauto;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Ex-YU radio stanice iz besplatnog Radio Browser kataloga (radio-browser.info). */
public class Radio {
    static final String[] SERVERS = {"de1", "fi1", "at1", "nl1"};
    static final String[] COUNTRIES = {"BA", "RS", "HR", "ME"};
    static final long FRESH = 3L * 24 * 3600 * 1000;
    static boolean loading;

    public static void load(Context c, boolean force) {
        final Context app = c.getApplicationContext();
        final SharedPreferences p = App.prefs(app);
        State s = State.I;
        if (s.radio.isEmpty()) {
            List<Track> cached = parse(p.getString("radio", null));
            if (!cached.isEmpty()) { s.radio = cached; s.radioMsg = ""; s.changed(); }
        }
        boolean fresh = System.currentTimeMillis() - p.getLong("radio_at", 0) < FRESH;
        if (loading || (!force && fresh && !s.radio.isEmpty())) return;
        loading = true;
        if (s.radio.isEmpty()) { s.radioMsg = "Učitavam radio stanice…"; s.changed(); }
        new Thread(() -> {
            JSONArray all = new JSONArray();
            for (String cc : COUNTRIES) {
                String js = get("/json/stations/search?countrycode=" + cc
                        + "&hidebroken=true&order=clickcount&reverse=true&limit=" + (cc.equals("BA") ? 40 : 25));
                if (js == null) continue;
                try {
                    JSONArray a = new JSONArray(js);
                    for (int i = 0; i < a.length(); i++) all.put(a.getJSONObject(i));
                } catch (Exception ignored) { }
            }
            final String raw = all.toString();
            final List<Track> list = parse(raw);
            State.runMain(() -> {
                loading = false;
                if (!list.isEmpty()) {
                    State.I.radio = list;
                    State.I.radioMsg = "";
                    p.edit().putString("radio", raw).putLong("radio_at", System.currentTimeMillis()).apply();
                } else if (State.I.radio.isEmpty()) {
                    State.I.radioMsg = "Nema interneta – radio stanice nisu učitane";
                }
                State.I.changed();
            });
        }).start();
    }

    static List<Track> parse(String raw) {
        List<Track> out = new ArrayList<>();
        if (raw == null) return out;
        Set<String> seen = new HashSet<>();
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String name = o.optString("name", "").trim();
                String url = o.optString("url_resolved", "");
                if (url.isEmpty()) url = o.optString("url", "");
                if (name.isEmpty() || url.isEmpty()) continue;
                String key = name.toLowerCase(Locale.ROOT);
                if (!seen.add(key)) continue;
                String tags = o.optString("tags", "");
                String tag = tags.contains(",") ? tags.substring(0, tags.indexOf(',')) : tags;
                int br = o.optInt("bitrate", 0);
                StringBuilder sub = new StringBuilder(o.optString("countrycode", ""));
                if (!tag.isEmpty()) sub.append("  ·  ").append(tag);
                if (br > 0) sub.append("  ·  ").append(br).append("k");
                out.add(new Track(url, name, sub.toString()));
            }
        } catch (Exception ignored) { }
        return out;
    }

    static String get(String path) {
        for (String srv : SERVERS) {
            HttpURLConnection con = null;
            try {
                con = (HttpURLConnection) new URL("https://" + srv + ".api.radio-browser.info" + path).openConnection();
                con.setConnectTimeout(6000);
                con.setReadTimeout(10000);
                con.setRequestProperty("User-Agent", "BashAuto/1.0");
                if (con.getResponseCode() != 200) continue;
                try (InputStream in = con.getInputStream()) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    return bo.toString("UTF-8");
                }
            } catch (Exception ignored) {
            } finally {
                if (con != null) con.disconnect();
            }
        }
        return null;
    }
}
