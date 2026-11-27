package com.basa.bashauto;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Kontrola vanjskog playera (YMusic, ili bilo koja druga muzička aplikacija). */
public class External {
    static MediaController mc;
    static Context app;
    static final Handler H = new Handler(Looper.getMainLooper());

    static final MediaController.Callback CB = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) { sync(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { sync(); }
        @Override public void onQueueChanged(List<MediaSession.QueueItem> queue) { sync(); }
        @Override public void onSessionDestroyed() { detach(); }
    };

    static void choose(Context c, List<MediaController> list) {
        app = c.getApplicationContext();
        MediaController best = null;
        int bestScore = -1;
        if (list != null) {
            for (MediaController m : list) {
                String pkg = m.getPackageName();
                if (pkg.equals(app.getPackageName())) continue;
                int sc = 0;
                if (pkg.toLowerCase(Locale.ROOT).contains("ymusic")) sc += 10;
                PlaybackState st = m.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) sc += 5;
                if (mc != null && mc.getSessionToken().equals(m.getSessionToken())) sc += 1;
                if (sc > bestScore) { bestScore = sc; best = m; }
            }
        }
        if (best == null) { detach(); return; }
        if (mc != null && mc.getSessionToken().equals(best.getSessionToken())) { sync(); return; }
        if (mc != null) mc.unregisterCallback(CB);
        mc = best;
        mc.registerCallback(CB, H);
        sync();
    }

    static void detach() {
        if (mc != null) { try { mc.unregisterCallback(CB); } catch (Exception ignored) { } }
        mc = null;
        State s = State.I;
        s.ext.connected = false;
        s.ext.playing = false;
        s.ym = new ArrayList<>();
        if (s.playing == State.Src.YM) s.playing = s.ownSrc;
        s.changed();
    }

    static String label(String pkg) {
        if (app == null) return pkg;
        try {
            PackageManager pm = app.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Exception e) { return pkg; }
    }

    static String str(MediaMetadata md, String... keys) {
        for (String k : keys) {
            CharSequence v = md.getText(k);
            if (v != null && v.length() > 0) return v.toString();
        }
        return "";
    }

    static void sync() {
        if (mc == null) return;
        State s = State.I;
        State.Now n = s.ext;
        MediaMetadata md = mc.getMetadata();
        PlaybackState st = mc.getPlaybackState();
        n.connected = true;
        n.app = label(mc.getPackageName());
        if (md != null) {
            n.title = str(md, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            n.artist = str(md, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                    MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
            Bitmap b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
            n.art = b;
            n.dur = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        } else {
            n.title = ""; n.artist = ""; n.art = null; n.dur = 0;
        }
        long now = SystemClock.elapsedRealtime();
        if (st != null) {
            n.playing = st.getState() == PlaybackState.STATE_PLAYING;
            n.buffering = st.getState() == PlaybackState.STATE_BUFFERING;
            long p = st.getPosition();
            if (n.playing && st.getLastPositionUpdateTime() > 0)
                p += (long) ((now - st.getLastPositionUpdateTime()) * st.getPlaybackSpeed());
            n.pos = p;
            n.qid = st.getActiveQueueItemId();
        } else {
            n.playing = false; n.buffering = false; n.pos = 0; n.qid = -1;
        }
        n.posAt = now;
        List<Track> q = new ArrayList<>();
        List<MediaSession.QueueItem> queue = mc.getQueue();
        if (queue != null) {
            for (MediaSession.QueueItem it : queue) {
                CharSequence t = it.getDescription().getTitle(), sub = it.getDescription().getSubtitle();
                Track tr = new Track("q" + it.getQueueId(), t == null ? "" : t.toString(), sub == null ? "" : sub.toString());
                tr.qid = it.getQueueId();
                q.add(tr);
            }
        }
        if (q.isEmpty() && !n.title.isEmpty()) {
            Track tr = new Track("now", n.title, n.artist);
            tr.qid = n.qid;
            q.add(tr);
        }
        s.ym = q;
        if (n.playing) {
            s.playing = State.Src.YM;
            Music.pause();
        }
        s.changed();
    }

    // --- kontrole ---
    public static boolean ready() { return mc != null; }

    public static void pause() {
        if (mc != null && State.I.ext.playing) mc.getTransportControls().pause();
    }

    public static void toggle() {
        if (mc == null) { State.I.toast("Pokreni YMusic na telefonu"); return; }
        State s = State.I;
        if (s.ext.playing) mc.getTransportControls().pause();
        else { Music.pause(); s.playing = State.Src.YM; mc.getTransportControls().play(); }
        s.changed();
    }

    public static void next() { if (mc != null) mc.getTransportControls().skipToNext(); }
    public static void prev() { if (mc != null) mc.getTransportControls().skipToPrevious(); }

    public static void seek(float f) {
        if (mc != null && State.I.ext.dur > 0) mc.getTransportControls().seekTo((long) (f * State.I.ext.dur));
    }

    public static void playQueue(long qid) {
        if (mc == null) return;
        Music.pause();
        State.I.playing = State.Src.YM;
        if (qid >= 0 && qid != State.I.ext.qid) mc.getTransportControls().skipToQueueItem(qid);
        mc.getTransportControls().play();
    }
}
