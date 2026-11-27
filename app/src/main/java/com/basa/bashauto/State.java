package com.basa.bashauto;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Jedno mjesto za sve što ekran (telefon i auto) prikazuje. */
public class State {
    public static final State I = new State();

    public enum Src { MP3, RADIO, YM }

    /** Šta trenutno svira – naš player ili vanjska aplikacija (YMusic). */
    public static class Now {
        public String title = "", artist = "", id, app = "";
        public Bitmap art;
        public boolean playing, buffering, connected;
        public long pos, dur, posAt, qid = -1;

        public long position() {
            long p = playing ? pos + (SystemClock.elapsedRealtime() - posAt) : pos;
            if (dur > 0 && p > dur) p = dur;
            return Math.max(0, p);
        }
    }

    public Src tab = Src.MP3;       // lista desno
    public Src playing = Src.MP3;   // izvor u centru
    public final int[] scroll = new int[3];

    public List<Track> mp3 = new ArrayList<>();
    public List<Track> radio = new ArrayList<>();
    public List<Track> ym = new ArrayList<>();
    public String mp3Msg = "Učitavam MP3…", radioMsg = "Učitavam radio stanice…";

    public final Now own = new Now();
    public final Now ext = new Now();
    public Src ownSrc = Src.MP3;

    public boolean listenerOn;

    // navigacija (iz Google Maps / Waze obavijesti)
    public Bitmap navIcon;
    public String navTitle, navText, navSub, navKey, navApp;

    // GPS
    public boolean gpsOk;
    public float speed, bearing;
    public boolean hasBearing;
    public double trip;

    // radari
    public boolean radarOn = true;
    public float radarDist = -1;
    public int radarMax, radarTotal;
    public List<Radars.Cam> radarsNear = new ArrayList<>();

    // cilj
    public String navDest;

    public String updateVer;   // nova verzija na GitHubu

    public String toast;
    public long toastAt;

    public Now cur() { return playing == Src.YM ? ext : own; }

    public List<Track> list(Src s) {
        switch (s) {
            case RADIO: return radio;
            case YM: return ym;
            default: return mp3;
        }
    }

    public boolean navActive() { return navTitle != null || navText != null; }

    public void toast(String t) {
        toast = t;
        toastAt = SystemClock.elapsedRealtime();
        changed();
    }

    // --- obavještavanje ekrana ---
    private final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean posted;

    public void add(Runnable r) { listeners.addIfAbsent(r); }
    public void remove(Runnable r) { listeners.remove(r); }

    public void changed() {
        if (posted) return;
        posted = true;
        main.post(() -> {
            posted = false;
            for (Runnable r : listeners) {
                try { r.run(); } catch (Exception ignored) { }
            }
        });
    }

    public static void runMain(Runnable r) {
        if (Looper.myLooper() == Looper.getMainLooper()) r.run();
        else I.main.post(r);
    }
}
