package com.basa.bashauto;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.media.session.MediaSessionManager;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Čita (1) muzičke sesije drugih aplikacija – YMusic,
 * (2) obavijest navigacije Google Maps / Waze – strelica, metri, ulica.
 */
public class BashListener extends NotificationListenerService {
    static final Set<String> NAV = new HashSet<>(Arrays.asList("com.google.android.apps.maps", "com.waze"));

    private MediaSessionManager msm;
    private MediaSessionManager.OnActiveSessionsChangedListener sl;

    public static boolean enabled(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(c.getPackageName());
    }

    @Override
    public void onListenerConnected() {
        State.I.listenerOn = true;
        try {
            msm = getSystemService(MediaSessionManager.class);
            ComponentName cn = new ComponentName(this, BashListener.class);
            sl = list -> External.choose(this, list);
            msm.addOnActiveSessionsChangedListener(sl, cn);
            External.choose(this, msm.getActiveSessions(cn));
        } catch (Exception ignored) { }
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) for (StatusBarNotification sbn : all) onNotificationPosted(sbn);
        } catch (Exception ignored) { }
        State.I.changed();
    }

    @Override
    public void onListenerDisconnected() {
        State.I.listenerOn = false;
        try { if (msm != null && sl != null) msm.removeOnActiveSessionsChangedListener(sl); } catch (Exception ignored) { }
        State.I.changed();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || !NAV.contains(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        boolean nav = Notification.CATEGORY_NAVIGATION.equals(n.category)
                || (n.flags & Notification.FLAG_ONGOING_EVENT) != 0;
        if (!nav) return;
        Bundle x = n.extras;
        CharSequence t = x.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence tx = x.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence sub = x.getCharSequence(Notification.EXTRA_SUB_TEXT);
        if (t == null && tx == null) return;
        Bitmap ic = null;
        try {
            Icon li = n.getLargeIcon();
            if (li != null) ic = toBitmap(li.loadDrawable(this));
        } catch (Exception ignored) { }
        State s = State.I;
        s.navKey = sbn.getKey();
        s.navApp = sbn.getPackageName().contains("waze") ? "Waze" : "Google Maps";
        s.navTitle = t == null ? null : t.toString();
        s.navText = tx == null ? null : tx.toString();
        s.navSub = sub == null ? null : sub.toString();
        s.navIcon = ic;
        s.changed();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        State s = State.I;
        if (sbn != null && sbn.getKey().equals(s.navKey)) {
            s.navKey = null; s.navTitle = null; s.navText = null; s.navSub = null; s.navIcon = null;
            s.changed();
        }
    }

    static Bitmap toBitmap(Drawable d) {
        if (d == null) return null;
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null)
            return ((BitmapDrawable) d).getBitmap();
        int w = Math.max(1, d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : 128);
        int h = Math.max(1, d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : 128);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        return b;
    }
}
