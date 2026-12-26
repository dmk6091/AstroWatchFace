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
    private android.database.ContentObserver faObs;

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
        Store.p(this).edit().putLong("mvAlive", System.currentTimeMillis()).apply();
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
        if (faObs == null) {   // Field Atlas publishes today's distance often: follow it at once, even when this service gets no GPS points
            faObs = new android.database.ContentObserver(new android.os.Handler(getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    final Context cx = getApplicationContext();
                    new Thread(() -> syncFa(cx)).start();
                }
            };
            try {
                getContentResolver().registerContentObserver(android.provider.Settings.Global.getUriFor("netspeed_daykm"), false, faObs);
            } catch (Throwable ignored) {
            }
        }
        new Thread(() -> syncFa(getApplicationContext())).start();
        if (cb != null) {   // started again (the 15-minute job does this): register afresh in case Android silently stopped the updates
            try {
                LocationServices.getFusedLocationProviderClient(this).removeLocationUpdates(cb);
            } catch (Throwable ignored) {
            }
            cb = null;
        }
        if (cb == null) {
            cb = new LocationCallback() {
                @Override
                public void onLocationResult(LocationResult r) {
                    // updates now arrive in batches (saves wake-ups): every point still counts towards today's distance
                    java.util.List<Location> ls = r.getLocations();
                    for (int i = 0; i < ls.size(); i++) moved(getApplicationContext(), ls.get(i));
                }
            };
            try {
                LocationRequest req = new LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 120_000L)
                        .setMinUpdateDistanceMeters(100f).setMinUpdateIntervalMillis(60_000L).setMaxUpdateDelayMillis(6 * 60_000L).build();
                LocationServices.getFusedLocationProviderClient(this).requestLocationUpdates(req, cb, getMainLooper());
            } catch (Throwable t) {
                stopSelf();
            }
        }
        return START_STICKY;
    }

    /** Adds the distance since the last point to today's total, plus riding time, top speed and stops; sent to the watch every ~0.5 km. */
    private static void tally(Context c, Location l) {
        SharedPreferences p = Store.p(c);
        String day = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(new java.util.Date());
        boolean same = p.getString("dyDay", "").equals(day);
        double km = same ? Store.d(p, "dyKm", 0) : 0;
        double rideS = same ? Store.d(p, "dyRide", 0) : 0, top = same ? Store.d(p, "dyTop", 0) : 0;
        int stops = same ? p.getInt("dyStops", 0) : 0;
        long tPrev = same ? p.getLong("dyT", 0) : 0, tNow = l.getTime() > 0 ? l.getTime() : System.currentTimeMillis();
        double pLa = Store.d(p, "dyLat", Double.NaN), pLo = Store.d(p, "dyLon", Double.NaN);
        if (!same) pLa = Double.NaN;   // first point of a new day: no segment from yesterday
        if (l.hasAccuracy() && l.getAccuracy() > 100f) return;       // a poor fix would add phantom distance
        double add = 0;
        if (!Double.isNaN(pLa) && !Double.isNaN(pLo)) {
            float[] d = new float[1];
            Location.distanceBetween(pLa, pLo, l.getLatitude(), l.getLongitude(), d);
            if (d[0] >= 40f && d[0] < 40_000f) {
                add = d[0] / 1000.0;   // ignore GPS jitter under 40 m and teleports
                double dt = tPrev > 0 ? (tNow - tPrev) / 1000.0 : 0;
                if (dt > 0) {
                    double v = l.hasSpeed() && l.getSpeed() > 0.5f ? l.getSpeed() : d[0] / dt;
                    double tMove = Math.min(dt, d[0] / Math.max(v, 2.0));
                    if (dt - tMove >= 180) stops++;                 // waited 3 min or more before this move
                    rideS += dt - tMove >= 180 ? tMove : Math.min(dt, 900);
                    double seg = Math.min(45.0, Math.max(l.hasSpeed() ? l.getSpeed() : 0, d[0] / dt));
                    if (seg > top) top = seg;
                }
            } else if (d[0] < 40f) return;                              // standing still: keep the old reference point
        }
        km += add;
        double faD = faKm(c, day);   // Field Atlas (the status bar module) publishes its own distance for today: use that, so both always match
        if (faD >= 0) km = faD;
        SharedPreferences.Editor e = p.edit();
        Store.putD(e, "dyKm", km);
        Store.putD(e, "dyLat", l.getLatitude());
        Store.putD(e, "dyLon", l.getLongitude());
        Store.putD(e, "dyRide", rideS);
        Store.putD(e, "dyTop", top);
        e.putInt("dyStops", stops).putLong("dyT", tNow);
        e.putString("dyDay", day);
        boolean send = Math.abs(km - Store.d(p, "dySent", -1)) >= 0.5 || !p.getString("dySentDay", "").equals(day) || stops != p.getInt("dySentStops", -1);
        if (send) {
            Store.putD(e, "dySent", km);
            e.putString("dySentDay", day).putLong("dySentT", System.currentTimeMillis()).putInt("dySentStops", stops);
        }
        e.apply();
        if (send) {
            final String payload = Link.K_DIST + "=" + String.format(java.util.Locale.US, "%.2f", km) + "," + day + ","
                    + Math.round(rideS / 60) + "," + Math.round(top * 3.6) + "," + stops;
            new Thread(() -> LocWorker.sendRaw(c, payload)).start();
        }
    }

    /** Field Atlas's distance for today ("km,day,epochMs"), or -1 when it is missing, for another day, or older than 30 minutes. */
    private static double faKm(Context c, String day) {
        try {
            String fa = android.provider.Settings.Global.getString(c.getContentResolver(), "netspeed_daykm");
            if (fa == null) return -1;
            String[] q = fa.split(",");
            if (q.length >= 3 && q[1].equals(day) && System.currentTimeMillis() - Long.parseLong(q[2]) < 30 * 60_000L) return Double.parseDouble(q[0]);
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /** Takes Field Atlas's distance as today's total and passes it on to the watch (at most every 5 minutes, or sooner after 0.3 km). */
    static synchronized void syncFa(Context c) {
        SharedPreferences p = Store.p(c);
        String day = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(new java.util.Date());
        double fa = faKm(c, day);
        if (fa < 0) return;
        boolean same = p.getString("dyDay", "").equals(day);
        if (same && Math.abs(fa - Store.d(p, "dyKm", 0)) < 0.05) return;
        double rideS = same ? Store.d(p, "dyRide", 0) : 0, top = same ? Store.d(p, "dyTop", 0) : 0;
        int stops = same ? p.getInt("dyStops", 0) : 0;
        long now = System.currentTimeMillis();
        boolean send = !p.getString("dySentDay", "").equals(day) || Math.abs(fa - Store.d(p, "dySent", -1)) >= 0.3 || now - p.getLong("dySentT", 0) >= 5 * 60_000L;
        SharedPreferences.Editor e = p.edit();
        Store.putD(e, "dyKm", fa);
        e.putString("dyDay", day);
        if (!same) {
            Store.putD(e, "dyRide", 0);
            Store.putD(e, "dyTop", 0);
            e.putInt("dyStops", 0);
        }
        if (send) {
            Store.putD(e, "dySent", fa);
            e.putString("dySentDay", day).putLong("dySentT", now).putInt("dySentStops", stops);
        }
        e.apply();
        if (send) {
            final String payload = Link.K_DIST + "=" + String.format(java.util.Locale.US, "%.2f", fa) + "," + day + ","
                    + Math.round(rideS / 60) + "," + Math.round(top * 3.6) + "," + stops;
            LocWorker.sendRaw(c, payload);
        }
    }

    private static void moved(Context c, Location l) {
        Store.p(c).edit().putLong("mvCbT", System.currentTimeMillis()).apply();
        tally(c, l);
        SharedPreferences p = Store.p(c);
        float[] d = new float[1];   // the 1.5 km "watch must refetch" rule below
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
        Store.p(this).edit().putLong("mvAlive", 0).apply();
        if (faObs != null) {
            try {
                getContentResolver().unregisterContentObserver(faObs);
            } catch (Throwable ignored) {
            }
        }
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
