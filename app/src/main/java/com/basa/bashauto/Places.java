package com.basa.bashauto;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Cilj: pretraga adresa, nedavna mjesta, pokretanje navigacije. */
public class Places {
    public static class Place {
        public final String name, addr;
        public final double lat, lng;

        public Place(String name, String addr, double lat, double lng) {
            this.name = name == null ? "" : name;
            this.addr = addr == null ? "" : addr;
            this.lat = lat;
            this.lng = lng;
        }

        public String km() {
            Location l = Gps.I.last();
            if (l == null) return "";
            float[] r = new float[1];
            Location.distanceBetween(l.getLatitude(), l.getLongitude(), lat, lng, r);
            return r[0] < 1000 ? Math.round(r[0]) + " m" : String.format(Locale.US, "%.0f km", r[0] / 1000f);
        }

        JSONObject json() {
            JSONObject o = new JSONObject();
            try { o.put("n", name); o.put("a", addr); o.put("la", lat); o.put("lo", lng); } catch (Exception ignored) { }
            return o;
        }
    }

    static final int MAX_RECENT = 12;

    public static List<Place> recents(Context c) {
        List<Place> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(App.prefs(c).getString("recents", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Place(o.optString("n"), o.optString("a"), o.optDouble("la"), o.optDouble("lo")));
            }
        } catch (Exception ignored) { }
        return out;
    }

    static void saveRecents(Context c, List<Place> l) {
        JSONArray a = new JSONArray();
        for (Place p : l) a.put(p.json());
        App.prefs(c).edit().putString("recents", a.toString()).apply();
    }

    public static void addRecent(Context c, Place p) {
        List<Place> l = recents(c);
        for (int i = l.size() - 1; i >= 0; i--) {
            Place q = l.get(i);
            if (q.name.equalsIgnoreCase(p.name) || (Math.abs(q.lat - p.lat) < 1e-4 && Math.abs(q.lng - p.lng) < 1e-4)) l.remove(i);
        }
        l.add(0, p);
        while (l.size() > MAX_RECENT) l.remove(l.size() - 1);
        saveRecents(c, l);
    }

    public static void removeRecent(Context c, int idx) {
        List<Place> l = recents(c);
        if (idx >= 0 && idx < l.size()) { l.remove(idx); saveRecents(c, l); }
    }

    /** Pokreni rutu u Google Maps (ili drugoj navigaciji ako Maps nije tu). */
    public static void go(Context c, Place p) {
        addRecent(c, p);
        State.I.navDest = p.name;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + p.lat + "," + p.lng + "&mode=d"));
        i.setPackage("com.google.android.apps.maps");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
        } catch (ActivityNotFoundException e) {
            Intent g = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + p.lat + "," + p.lng + "?q=" + p.lat + "," + p.lng
                    + "(" + Uri.encode(p.name) + ")"));
            g.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { c.startActivity(g); } catch (Exception ignored) { State.I.toast("Nema navigacione aplikacije"); }
        }
    }

    /** Traži adresu/mjesto. Rezultat stiže na glavnoj niti. */
    public static void search(Context ctx, String q, Consumer<List<Place>> done) {
        final Context c = ctx.getApplicationContext();
        final String query = q == null ? "" : q.trim();
        if (query.isEmpty()) { done.accept(new ArrayList<>()); return; }
        new Thread(() -> {
            List<Place> out = new ArrayList<>();
            try {
                if (Geocoder.isPresent()) {
                    @SuppressWarnings("deprecation")
                    List<Address> res = new Geocoder(c, Locale.getDefault()).getFromLocationName(query, 8);
                    if (res != null) for (Address a : res) {
                        if (!a.hasLatitude() || !a.hasLongitude()) continue;
                        String line = a.getMaxAddressLineIndex() >= 0 ? a.getAddressLine(0) : "";
                        String name = a.getFeatureName();
                        if (name == null || name.matches("\\d+[a-zA-Z]?")) name = line.contains(",") ? line.substring(0, line.indexOf(',')) : line;
                        out.add(new Place(name, line, a.getLatitude(), a.getLongitude()));
                    }
                }
            } catch (Exception ignored) { }
            if (out.isEmpty()) out.addAll(nominatim(query));
            final Location here = Gps.I.last();
            if (here != null) {
                Collections.sort(out, (a, b) -> Float.compare(dist(here, a), dist(here, b)));
            }
            State.runMain(() -> done.accept(out));
        }).start();
    }

    static float dist(Location l, Place p) {
        float[] r = new float[1];
        Location.distanceBetween(l.getLatitude(), l.getLongitude(), p.lat, p.lng, r);
        return r[0];
    }

    static List<Place> nominatim(String q) {
        List<Place> out = new ArrayList<>();
        HttpURLConnection con = null;
        try {
            String u = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&accept-language=bs,de,en&q="
                    + URLEncoder.encode(q, "UTF-8");
            con = (HttpURLConnection) new URL(u).openConnection();
            con.setConnectTimeout(6000);
            con.setReadTimeout(10000);
            con.setRequestProperty("User-Agent", "BashAuto/1.1 (github.com/Basaofficial/bashauto)");
            if (con.getResponseCode() != 200) return out;
            String js;
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                js = bo.toString("UTF-8");
            }
            JSONArray a = new JSONArray(js);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String full = o.optString("display_name", "");
                String name = o.optString("name", "");
                if (name.isEmpty()) name = full.contains(",") ? full.substring(0, full.indexOf(',')) : full;
                out.add(new Place(name, full, o.optDouble("lat"), o.optDouble("lon")));
            }
        } catch (Exception ignored) {
        } finally {
            if (con != null) con.disconnect();
        }
        return out;
    }
}
