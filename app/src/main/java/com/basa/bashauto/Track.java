package com.basa.bashauto;

/** Jedna stavka u listi desno (MP3, radio stanica ili pjesma iz YMusic reda). */
public class Track {
    public final String id;     // URI za MP3/radio
    public final String title;
    public final String sub;
    public long qid = -1;       // ID u redu vanjske aplikacije

    public Track(String id, String title, String sub) {
        this.id = id;
        this.title = title == null ? "" : title;
        this.sub = sub == null ? "" : sub;
    }
}
