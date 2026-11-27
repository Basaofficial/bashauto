package com.basa.bashauto;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Drži GPS živim dok je ekran telefona ugašen (vožnja s Android Auto). */
public class NavService extends Service {
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                    PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(this, App.CH)
                    .setSmallIcon(R.drawable.ic_launcher)
                    .setContentTitle("#Bash Auto")
                    .setContentText("GPS aktivan – brzina i kilometri")
                    .setContentIntent(pi)
                    .setOngoing(true)
                    .build();
            if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(7, n);
        } catch (Exception e) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
