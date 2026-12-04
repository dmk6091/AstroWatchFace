package com.dmk.astrocompanion;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.os.IBinder;

import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

/**
 * Instant refresh when you travel: a low-power location watch (balanced accuracy, wakes only after about 1 km of movement).
 * When you are 1.5 km or more from where the watch last heard from us, the new position goes to the watch at once and the
 * watch refetches everything. Needs a notification (Android's rule for background location).
 */
public class MoveService extends Service {
    static final String PREF = "moveOn";
    private static final String CH = "astro_move";
    private LocationCallback cb;

    static boolean enabled(Context c) {
        return Store.p(c).getBoolean(PREF, true);
    }

    static void start(Context c) {
        if (!enabled(c) || c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        try {
            c.startForegroundService(new Intent(c, MoveService.class));
        } catch (Throwable ignored) {
        }
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, MoveService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "Instant watch refresh", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, CH).setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("Astro: watch refreshes when you travel").setOngoing(true).build();
        try {
            startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } catch (Throwable t) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (cb == null) {
            cb = new LocationCallback() {
                @Override
                public void onLocationResult(LocationResult r) {
                    Location l = r.getLastLocation();
                    if (l != null) moved(getApplicationContext(), l);
                }
            };
            try {
                LocationRequest req = new LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 120_000L)
                        .setMinUpdateDistanceMeters(1000f).setMinUpdateIntervalMillis(60_000L).build();
                LocationServices.getFusedLocationProviderClient(this).requestLocationUpdates(req, cb, getMainLooper());
            } catch (Throwable t) {
                stopSelf();
            }
        }
        return START_STICKY;
    }

    private static void moved(Context c, Location l) {
        SharedPreferences p = Store.p(c);
        float[] d = new float[1];
        double oLa = Store.d(p, "mvLat", Double.NaN), oLo = Store.d(p, "mvLon", Double.NaN);
        boolean first = Double.isNaN(oLa) || Double.isNaN(oLo);
        if (!first) Location.distanceBetween(oLa, oLo, l.getLatitude(), l.getLongitude(), d);
        if (!first && d[0] < 1500f) return;
        SharedPreferences.Editor e = p.edit();
        Store.putD(e, "lat", l.getLatitude());
        Store.putD(e, "lon", l.getLongitude());
        Store.putD(e, "mvLat", l.getLatitude());
        Store.putD(e, "mvLon", l.getLongitude());
        e.putLong("locTime", System.currentTimeMillis()).putBoolean("locApprox", false).apply();
        new Thread(() -> LocWorker.push(c)).start();
    }

    @Override
    public void onDestroy() {
        if (cb != null) {
            try {
                LocationServices.getFusedLocationProviderClient(this).removeLocationUpdates(cb);
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
