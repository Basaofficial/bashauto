package com.basa.bashauto;

import android.location.Location;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Fiksni radari iz OpenStreetMap baze (highway=speed_camera), preko besplatnog Overpass API-ja.
 * Skida radare u krugu 25 km i osvježava kad se odvezeš dalje od 8 km.
 */
public class Radars {
    public static class Cam {
        public long id;
        public double lat, lon;
        public int max;
        public float dist, brg, rel;
        public boolean ahead;
    }

    static final String[] SERVERS = {
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter"
    };
    static final int RADIUS = 25000;
    public static final float SHOW = 2500f;   // prikaz na kompasu
    static final float WARN = 1500f;          // upozorenje u panelu
    static final float BEEP = 600f;           // zvučni signal

    static volatile List<Cam> cams = new ArrayList<>();
    static double fLat, fLon;
    static long fAt;
    static boolean loading, haveFetch;
    static final Set<Long> warned = new HashSet<>();
    static ToneGenerator tg;

    public static void onLocation(Location loc) {
        State s = State.I;
        if (!s.radarOn) { s.radarDist = -1; s.radarsNear = new ArrayList<>(); return; }
        long now = SystemClock.elapsedRealtime();
        float[] r = new float[1];
        boolean far = true;
        if (haveFetch) {
            Location.distanceBetween(fLat, fLon, loc.getLatitude(), loc.getLongitude(), r);
            far = r[0] > 8000;
        }
        if (far && !loading && (fAt == 0 || now - fAt > 60000)) fetch(loc.getLatitude(), loc.getLongitude());
        update(loc);
    }

    static void update(Location loc) {
        State s = State.I;
        float[] res = new float[2];
        Cam best = null;
        List<Cam> near = new ArrayList<>();
        for (Cam c : cams) {
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(), c.lat, c.lon, res);
            c.dist = res[0];
            c.brg = (res[1] + 360) % 360;
            float rel = c.brg - (s.hasBearing ? s.bearing : 0);
            while (rel > 180) rel -= 360;
            while (rel < -180) rel += 360;
            c.rel = rel;
            c.ahead = s.hasBearing && s.speed > 8 && Math.abs(rel) < 35;
            if (c.dist < SHOW) near.add(c);
            if (c.ahead && c.dist < WARN && (best == null || c.dist < best.dist)) best = c;
            if (c.dist > 3000) warned.remove(c.id);
        }
        s.radarsNear = near;
        s.radarTotal = cams.size();
        s.radarDist = best == null ? -1 : best.dist;
        s.radarMax = best == null ? 0 : best.max;
        if (best != null && best.dist < BEEP && warned.add(best.id)) beep();
    }

    static void beep() {
        try {
            if (tg == null) tg = new ToneGenerator(AudioManager.STREAM_MUSIC, 85);
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 400);
        } catch (Exception ignored) { }
    }

    public static void reset() {
        cams = new ArrayList<>();
        haveFetch = false;
        fAt = 0;
        warned.clear();
        State.I.radarsNear = new ArrayList<>();
        State.I.radarDist = -1;
        State.I.radarTotal = 0;
    }

    static void fetch(double lat, double lon) {
        loading = true;
        fAt = SystemClock.elapsedRealtime();
        new Thread(() -> {
            String q = "[out:json][timeout:25];("
                    + "node[\"highway\"=\"speed_camera\"](around:" + RADIUS + "," + lat + "," + lon + ");"
                    + ");out body;";
            List<Cam> out = null;
            for (String srv : SERVERS) {
                String js = post(srv, q);
                if (js == null) continue;
                try {
                    out = new ArrayList<>();
                    JSONArray el = new JSONObject(js).getJSONArray("elements");
                    for (int i = 0; i < el.length(); i++) {
                        JSONObject o = el.getJSONObject(i);
                        Cam c = new Cam();
                        c.id = o.optLong("id");
                        c.lat = o.optDouble("lat");
                        c.lon = o.optDouble("lon");
                        JSONObject tags = o.optJSONObject("tags");
                        c.max = tags == null ? 0 : num(tags.optString("maxspeed", ""));
                        out.add(c);
                    }
                    break;
                } catch (Exception e) {
                    out = null;
                }
            }
            final List<Cam> res = out;
            State.runMain(() -> {
                loading = false;
                if (res != null) {
                    cams = res;
                    fLat = lat;
                    fLon = lon;
                    haveFetch = true;
                    Location l = Gps.I.last();
                    if (l != null) update(l);
                    State.I.changed();
                }
            });
        }).start();
    }

    static int num(String s) {
        int n = 0, i = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i))) { n = n * 10 + (s.charAt(i) - '0'); i++; }
        return n;
    }

    static String post(String url, String q) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(30000);
            con.setDoOutput(true);
            con.setRequestMethod("POST");
            con.setRequestProperty("User-Agent", "BashAuto/1.1 (github.com/Basaofficial/bashauto)");
            con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (OutputStream os = con.getOutputStream()) {
                os.write(("data=" + URLEncoder.encode(q, "UTF-8")).getBytes("UTF-8"));
            }
            if (con.getResponseCode() != 200) return null;
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                return bo.toString("UTF-8");
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }
}
