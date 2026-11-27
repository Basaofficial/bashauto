package com.basa.bashauto;

import android.content.Context;
import android.os.SystemClock;

/** Šta se desi kad se pritisne nešto na ekranu (telefon ili auto). */
public class Actions {
    public interface Phone {
        void openSettings();
        default void openDest() { }
        default void openUpdate() { }
    }

    static long tripTap;

    public static void handle(Context c, DashRenderer r, DashRenderer.Hit h, Phone phone) {
        if (h == null) return;
        State s = State.I;
        boolean ym = s.playing == State.Src.YM;
        switch (h.a) {
            case "play":
                if (ym) External.toggle(); else Music.toggle(c);
                break;
            case "next":
                if (ym) External.next(); else Music.next(c);
                break;
            case "prev":
                if (ym) External.prev(); else Music.prev(c);
                break;
            case "seek":
                if (ym) External.seek(h.fx); else Music.seek(h.fx);
                break;
            case "tab":
                s.tab = State.Src.values()[h.i];
                App.prefs(c).edit().putInt("tab", h.i).apply();
                if (s.tab == State.Src.RADIO && s.radio.isEmpty()) Radio.load(c, true);
                if (s.tab == State.Src.MP3 && s.mp3.isEmpty()) Music.loadMp3(c);
                r.reveal();
                s.changed();
                break;
            case "row":
                if (s.tab == State.Src.YM) {
                    if (h.i < s.ym.size()) External.playQueue(s.ym.get(h.i).qid);
                } else {
                    Music.playList(c, s.list(s.tab), h.i, s.tab);
                }
                break;
            case "up":
                r.scrollRows(-r.page());
                break;
            case "down":
                r.scrollRows(r.page());
                break;
            case "reveal":
                if (s.playing == State.Src.YM) s.tab = State.Src.YM;
                else s.tab = s.ownSrc;
                r.reveal();
                s.changed();
                break;
            case "trip":
                long now = SystemClock.elapsedRealtime();
                if (now - tripTap < 2500) {
                    Gps.I.resetTrip();
                    tripTap = 0;
                    s.toast("Trip vraćen na 0 km");
                } else {
                    tripTap = now;
                    s.toast("Pritisni još jednom za reset tripa");
                }
                break;
            case "dest":
                if (phone != null) phone.openDest();
                break;
            case "update":
                if (phone != null) phone.openUpdate();
                break;
            case "settings":
                if (phone != null) phone.openSettings();
                break;
        }
    }
}
