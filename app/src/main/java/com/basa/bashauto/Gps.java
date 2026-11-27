package com.basa.bashauto;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;

import androidx.core.content.ContextCompat;

/** Brzina, smjer i pređeni kilometri. Radi dok je aplikacija otvorena na telefonu ili u autu. */
public class Gps implements LocationListener {
    public static final Gps I = new Gps();
    static final String[] DIRS = {"S", "SI", "I", "JI", "J", "JZ", "Z", "SZ"};

    private int refs;
    private boolean on;
    private Location last;
    private double savedTrip;
    private Context app;

    public static boolean perm(Context c) {
        return ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static void acquire(Context c) { I.refs++; I.start(c.getApplicationContext()); }

    public static void release(Context c) {
        I.refs = Math.max(0, I.refs - 1);
        if (I.refs == 0) I.stop(c.getApplicationContext());
    }

    public Location last() { return last; }

    public static String dir(float b) { return DIRS[(int) (((b % 360) + 360 + 22.5f) % 360 / 45f) % 8]; }

    public void retry(Context c) { if (refs > 0) start(c.getApplicationContext()); }

    private void start(Context c) {
        app = c;
        if (on) return;
        if (!perm(c)) { State.I.gpsOk = false; State.I.changed(); return; }
        try {
            LocationManager lm = c.getSystemService(LocationManager.class);
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this, Looper.getMainLooper());
            on = true;
            savedTrip = State.I.trip;
            try { ContextCompat.startForegroundService(c, new Intent(c, NavService.class)); } catch (Exception ignored) { }
        } catch (Exception ignored) { }
    }

    private void stop(Context c) {
        if (!on) return;
        try { c.getSystemService(LocationManager.class).removeUpdates(this); } catch (Exception ignored) { }
        on = false;
        save();
        try { c.stopService(new Intent(c, NavService.class)); } catch (Exception ignored) { }
    }

    public void resetTrip() {
        State.I.trip = 0;
        save();
        State.I.changed();
    }

    private void save() {
        if (app == null) return;
        savedTrip = State.I.trip;
        App.prefs(app).edit().putLong("trip", Double.doubleToLongBits(State.I.trip)).apply();
    }

    @Override
    public void onLocationChanged(Location loc) {
        State s = State.I;
        s.gpsOk = true;
        float sp = loc.hasSpeed() ? loc.getSpeed() * 3.6f : -1f;
        if (last != null) {
            float d = last.distanceTo(loc);
            long dt = loc.getTime() - last.getTime();
            if (sp < 0 && dt > 0) sp = d / (dt / 1000f) * 3.6f;
            if (loc.getAccuracy() < 30 && d > 2 && d < 1000) s.trip += d / 1000.0;
        }
        s.speed = sp < 2 ? 0 : sp;
        if (loc.hasBearing() && s.speed > 4) { s.bearing = loc.getBearing(); s.hasBearing = true; }
        last = loc;
        Radars.onLocation(loc);
        if (Math.abs(s.trip - savedTrip) >= 0.1) save();
        s.changed();
    }

    @Override public void onProviderEnabled(String provider) { }
    @Override public void onProviderDisabled(String provider) { State.I.gpsOk = false; State.I.changed(); }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
}
