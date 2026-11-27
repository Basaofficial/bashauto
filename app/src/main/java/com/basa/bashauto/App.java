package com.basa.bashauto;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;

public class App extends Application {
    public static final String CH = "bash_auto";

    public static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("bash", MODE_PRIVATE);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            NotificationChannel ch = new NotificationChannel(CH, "#Bash Auto", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        State.I.trip = Double.longBitsToDouble(prefs(this).getLong("trip", Double.doubleToLongBits(0)));
        State.I.radarOn = prefs(this).getBoolean("radar", true);
        int t = prefs(this).getInt("tab", 0);
        if (t >= 0 && t < 3) State.I.tab = State.Src.values()[t];
        UpdateJob.schedule(this);
        Music.loadMp3(this);
        Radio.load(this, false);
    }
}
