package com.basa.bashauto;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.MediaStore;

import androidx.core.content.ContextCompat;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.List;

/** Naš player: veza prema PlayerService + učitavanje MP3. */
public class Music {
    static MediaController ctrl;
    static ListenableFuture<MediaController> fut;
    static Runnable pending;
    static byte[] lastArt;

    static final Player.Listener L = new Player.Listener() {
        @Override
        public void onEvents(Player player, Player.Events events) { sync(); }
    };

    public static void connect(Context c) {
        if (ctrl != null || fut != null) return;
        Context app = c.getApplicationContext();
        SessionToken t = new SessionToken(app, new ComponentName(app, PlayerService.class));
        fut = new MediaController.Builder(app, t).buildAsync();
        fut.addListener(() -> {
            try {
                ctrl = fut.get();
                ctrl.addListener(L);
                sync();
                if (pending != null) { Runnable r = pending; pending = null; r.run(); }
            } catch (Exception e) {
                fut = null;
                ctrl = null;
            }
        }, ContextCompat.getMainExecutor(app));
    }

    static void whenReady(Context c, Runnable r) {
        State.runMain(() -> {
            if (ctrl != null) r.run();
            else { pending = r; connect(c); }
        });
    }

    static MediaItem item(Track t) {
        Uri u = Uri.parse(t.id);
        return new MediaItem.Builder()
                .setMediaId(t.id)
                .setUri(u)
                .setRequestMetadata(new MediaItem.RequestMetadata.Builder().setMediaUri(u).build())
                .setMediaMetadata(new MediaMetadata.Builder()
                        .setTitle(t.title)
                        .setArtist(t.sub)
                        .build())
                .build();
    }

    public static void playList(Context c, List<Track> list, int idx, State.Src src) {
        if (list == null || list.isEmpty()) return;
        final List<MediaItem> items = new ArrayList<>();
        for (Track t : list) items.add(item(t));
        final int start = Math.max(0, Math.min(idx, items.size() - 1));
        whenReady(c, () -> {
            External.pause();
            State s = State.I;
            s.ownSrc = src;
            s.playing = src;
            lastArt = null;
            s.own.art = null;
            ctrl.setMediaItems(items, start, 0);
            ctrl.prepare();
            ctrl.play();
            s.changed();
        });
    }

    public static boolean hasItems() { return ctrl != null && ctrl.getMediaItemCount() > 0; }

    public static void toggle(Context c) {
        whenReady(c, () -> {
            State s = State.I;
            if (ctrl.getMediaItemCount() == 0) {
                List<Track> l = s.tab == State.Src.YM ? s.mp3 : s.list(s.tab);
                State.Src src = s.tab == State.Src.YM ? State.Src.MP3 : s.tab;
                if (!l.isEmpty()) playList(c, l, 0, src);
                else s.toast("Lista je prazna");
                return;
            }
            if (ctrl.isPlaying()) ctrl.pause();
            else {
                External.pause();
                s.playing = s.ownSrc;
                if (ctrl.getPlaybackState() == Player.STATE_IDLE) ctrl.prepare();
                if (ctrl.getPlaybackState() == Player.STATE_ENDED) ctrl.seekToDefaultPosition(0);
                ctrl.play();
            }
        });
    }

    public static void pause() {
        if (ctrl != null && ctrl.isPlaying()) ctrl.pause();
    }

    public static void next(Context c) {
        whenReady(c, () -> { if (ctrl.hasNextMediaItem()) ctrl.seekToNextMediaItem(); });
    }

    public static void prev(Context c) {
        whenReady(c, () -> {
            if (State.I.ownSrc == State.Src.RADIO) {
                if (ctrl.hasPreviousMediaItem()) ctrl.seekToPreviousMediaItem();
            } else ctrl.seekToPrevious();
        });
    }

    public static void seek(float f) {
        if (ctrl == null) return;
        long d = ctrl.getDuration();
        if (d != C.TIME_UNSET && d > 0) ctrl.seekTo((long) (f * d));
    }

    static void sync() {
        if (ctrl == null) return;
        State s = State.I;
        State.Now n = s.own;
        MediaMetadata m = ctrl.getMediaMetadata();
        MediaItem it = ctrl.getCurrentMediaItem();
        String title = m.title != null ? m.title.toString() : null;
        if (title == null && it != null && it.mediaMetadata.title != null) title = it.mediaMetadata.title.toString();
        String artist = m.artist != null ? m.artist.toString()
                : m.station != null ? m.station.toString()
                : (it != null && it.mediaMetadata.artist != null) ? it.mediaMetadata.artist.toString() : "";
        n.title = title == null ? "" : title;
        n.artist = artist;
        if (m.artworkData != lastArt) {
            lastArt = m.artworkData;
            n.art = decode(lastArt);
        }
        n.connected = true;
        n.playing = ctrl.isPlaying();
        n.buffering = ctrl.getPlaybackState() == Player.STATE_BUFFERING;
        n.pos = ctrl.getCurrentPosition();
        long d = ctrl.getDuration();
        n.dur = (d == C.TIME_UNSET || s.ownSrc == State.Src.RADIO) ? 0 : d;
        n.posAt = SystemClock.elapsedRealtime();
        n.id = it != null ? it.mediaId : null;
        n.app = s.ownSrc == State.Src.RADIO ? "RADIO" : "MP3";
        if (n.playing && s.playing == State.Src.YM) s.playing = s.ownSrc;
        s.changed();
    }

    static Bitmap decode(byte[] b) {
        if (b == null || b.length == 0) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(b, 0, b.length, o);
            int sz = Math.max(o.outWidth, o.outHeight), smp = 1;
            while (sz / smp > 700) smp *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = smp;
            return BitmapFactory.decodeByteArray(b, 0, b.length, o);
        } catch (Throwable e) {
            return null;
        }
    }

    // --- MP3 s telefona ---
    public static boolean audioPerm(Context c) {
        String p = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        return ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED;
    }

    public static void loadMp3(Context c) {
        final Context app = c.getApplicationContext();
        if (!audioPerm(app)) {
            State.I.mp3Msg = "Daj dozvolu za muziku (⚙ na telefonu)";
            State.I.changed();
            return;
        }
        new Thread(() -> {
            List<Track> out = new ArrayList<>();
            String[] cols = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION};
            try (Cursor cur = app.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols,
                    MediaStore.Audio.Media.IS_MUSIC + " != 0 AND " + MediaStore.Audio.Media.DURATION + " > 20000",
                    null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")) {
                if (cur != null) {
                    while (cur.moveToNext()) {
                        long id = cur.getLong(0);
                        String t = cur.getString(1), a = cur.getString(2);
                        if (a == null || a.equals("<unknown>")) a = "Nepoznat izvođač";
                        long dur = cur.getLong(3) / 1000;
                        Uri u = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                        out.add(new Track(u.toString(), t, a + "  ·  " + (dur / 60) + ":" + String.format("%02d", dur % 60)));
                    }
                }
            } catch (Exception ignored) { }
            State.runMain(() -> {
                State.I.mp3 = out;
                State.I.mp3Msg = out.isEmpty() ? "Nema MP3 fajlova na telefonu" : "";
                State.I.changed();
            });
        }).start();
    }
}
