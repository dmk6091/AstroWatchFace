package com.dmk.astrocompanion;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.util.Log;

import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Fetches weather + tide (every ~30 min) and builds the values for the face. */
final class Engine {
    static final String TAG = Store.TAG;

    private Engine() {}

    // ------------------------------------------------------------ location

    /** Pune, used until the watch reports a real position (marked as approximate). */
    static final double FALLBACK_LAT = Where.FALLBACK_LAT, FALLBACK_LON = Where.FALLBACK_LON;

    static void updateLocation(Context ctx) {
        Where.update(ctx);
    }

    // ------------------------------------------------------------ network

    /** Location, then all downloads (see Fetch). Returns a short status line. */
    static String refresh(Context ctx, boolean force) {
        SharedPreferences p = Store.p(ctx);
        double oLat = Store.d(p, "lat", 0), oLon = Store.d(p, "lon", 0);
        boolean had = Store.hasLocation(p);
        updateLocation(ctx);
        if (!Store.hasLocation(p)) return "no location yet: open Astro once and allow location";
        if (had) {
            float[] r = new float[1];
            android.location.Location.distanceBetween(oLat, oLon, Store.d(p, "lat", 0), Store.d(p, "lon", 0), r);
            if (r[0] > 3000) force = true; // moved more than 3 km: refresh everything now
        }
        long now = System.currentTimeMillis();
        if (!force && now - p.getLong("wTime", 0) < 25 * 60_000L) return "fresh";
        double lat = Store.d(p, "lat", 0), lon = Store.d(p, "lon", 0);
        final Context appCtx = ctx.getApplicationContext();
        Net.relay = (u, ms) -> PhoneProxy.get(appCtx, u, ms);   // when the watch has no connection of its own, the phone downloads for it
        Fetch.stage = () -> {   // show the quick data (weather, tide...) on the face while the slow map lookups still run
            pushUpdates(ctx);
            WatchLink.publish(ctx);
        };
        String st;
        try {
            st = Fetch.all(p, lat, lon, now);
        } finally {
            Fetch.stage = null;
        }
        p.edit().putString("status", new SimpleDateFormat("HH:mm", Locale.US).format(new Date(now)) + " " + st).apply();
        Diag.log(p, now, st);
        retryIfBlank(ctx, p);
        pushUpdates(ctx);
        WatchLink.publish(ctx);
        return st;
    }

    /** The place lookup failed (no place name): try again in 3 minutes, up to four times, so the face never stays blank for long. */
    private static void retryIfBlank(Context ctx, SharedPreferences p) {
        try {
            if (p.getString("gPlace", "").isEmpty() && Store.hasLocation(p)) {
                int n = p.getInt("geoRetry", 0);
                if (n < 4) {
                    p.edit().putInt("geoRetry", n + 1).apply();
                    androidx.work.WorkManager.getInstance(ctx.getApplicationContext()).enqueueUniqueWork("link_retry",
                            androidx.work.ExistingWorkPolicy.REPLACE, new androidx.work.OneTimeWorkRequest.Builder(LinkJob.class)
                                    .setInitialDelay(3, java.util.concurrent.TimeUnit.MINUTES)
                                    .setInputData(new androidx.work.Data.Builder().putString("job", LinkJob.REFRESH).build()).build());
                }
            } else {
                p.edit().putInt("geoRetry", 0).apply();
            }
        } catch (Throwable t) {
            Log.w(TAG, "retry: " + t);
        }
    }

    static void pushUpdates(Context ctx) {
        try {
            ComplicationDataSourceUpdateRequester.create(ctx, new ComponentName(ctx, DataService.class)).requestUpdateAll();
            ComplicationDataSourceUpdateRequester.create(ctx, new ComponentName(ctx, TideGraphService.class)).requestUpdateAll();
            ComplicationDataSourceUpdateRequester.create(ctx, new ComponentName(ctx, GlobeService.class)).requestUpdateAll();
        } catch (Throwable t) {
            Log.w(TAG, "update request: " + t);
        }
    }

    // ------------------------------------------------------------ values for the face

    private static String hm(long ms) {
        return ms <= 0 ? "--:--" : new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms));
    }

    private static long todayFrom(String csv, long day0, long day1) {
        if (csv == null || csv.isEmpty()) return -1;
        for (String s : csv.split(",")) {
            long ms = Long.parseLong(s.trim()) * 1000;
            if (ms >= day0 && ms < day1) return ms;
        }
        return -1;
    }

    /** Today's sunrise and sunset (epoch ms), -1 when unknown. */
    static long[] sunTimes(SharedPreferences p, long now) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long day0 = cal.getTimeInMillis(), day1 = day0 + 86_400_000L;
        return new long[]{todayFrom(p.getString("sunrise", ""), day0, day1), todayFrom(p.getString("sunset", ""), day0, day1)};
    }

    /** All values, read fresh (sensors) where they change by the minute. Blocks ~1-3 s. */
    static Map<String, String> values(Context ctx) {
        Map<String, String> v = new HashMap<>();
        SharedPreferences p = Store.p(ctx);
        long now = System.currentTimeMillis();
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long day0 = cal.getTimeInMillis(), day1 = day0 + 86_400_000L;
        boolean loc = Store.hasLocation(p);
        double lat = Store.d(p, "lat", 0), lon = Store.d(p, "lon", 0);

        // ISS: next pass you can see from here
        if (loc) {
            try {
                String iss = Iss.faceText(p, lat, lon, now);
                if (iss != null) v.put("iss", iss);
            } catch (Throwable t) {
                Log.w(TAG, "iss pass: " + t);
            }
        }

        // sun and moon
        if (loc) {
            long[] mt = Astro.moonTimes(day0, lat, lon);
            v.put("mrise", hm(mt[0]));
            v.put("mset", hm(mt[1]));
            double az = Astro.sunAzimuth(now, lat, lon);
            v.put("az", Math.round(az) + "° " + Astro.dir8(az));
            v.put("arcp", Astro.sunPhase(now, lat, lon));
        }
        long sr = todayFrom(p.getString("sunrise", ""), day0, day1);
        long ss = todayFrom(p.getString("sunset", ""), day0, day1);
        v.put("srise", hm(sr));
        v.put("sset", hm(ss));
        if (sr > 0 && ss > sr) {
            long min = (ss - sr) / 60_000;
            String dl = (min / 60) + "h" + String.format(Locale.US, "%02d", min % 60) + "m";
            if (loc) {
                double d0 = Astro.dayLength(now, lat), d1 = Astro.dayLength(now + 86_400_000L, lat);
                if (!Double.isNaN(d0) && !Double.isNaN(d1)) {
                    long ds = Math.round(d1 - d0);
                    dl += " " + (ds < 0 ? "\u2212" : "+") + Math.abs(ds) + "s/d";
                }
            }
            v.put("dlen", dl);
        }
        if (loc) {
            double dec = Math.toDegrees(Astro.subsolar(now)[0]);
            v.put("decl", "DEC " + (dec < 0 ? "\u2212" : "") + String.format(Locale.US, "%.1f", Math.abs(dec)) + "\u00B0");
        }
        double dew = Store.d(p, "dew", Double.NaN);
        if (!Double.isNaN(dew)) v.put("dew", Math.round(dew) + "°");
        double hum = Store.d(p, "hum", Double.NaN);
        if (!Double.isNaN(hum)) v.put("hum", Math.round(hum) + "%");
        double aqi = Store.d(p, "aqi", Double.NaN);
        if (!Double.isNaN(aqi)) v.put("aqi", Math.round(aqi) + " " + Topics.aqiWord(aqi));
        v.put("mage", String.format(Locale.US, "%.1f d", Astro.moonAge(now)));

        // pressure, elevation (today's max / min / climb), trend over ~3 h
        double hpa = Sensors.pressure(ctx);
        double msl = Store.d(p, "msl", Double.NaN);
        double alt = Double.NaN;
        if (!Double.isNaN(hpa)) {
            double p0 = Double.isNaN(msl) || now - p.getLong("wTime", 0) > 6 * 3600_000L ? 1013.25 : msl;
            alt = 44330.0 * (1 - Math.pow(hpa / p0, 0.1903));
            v.put("baro", String.valueOf(Math.round(hpa)));
            String trend = trend(p, now, hpa);
            if (trend != null) v.put("btrend", trend);
        } else {
            alt = Store.d(p, "ground", Double.NaN);
        }
        if (!Double.isNaN(alt)) {
            SharedPreferences.Editor e = p.edit();
            long dayKey = day0;
            double mx = Store.d(p, "eMax", alt), mn = Store.d(p, "eMin", alt), gain = Store.d(p, "eGain", 0);
            double last = Store.d(p, "eLast", alt), loss = Store.d(p, "eLoss", 0);
            // the pressure reference (sea-level pressure) changes when the weather data refreshes: that moves the
            // calculated height by tens of metres without anyone climbing, so rebase instead of counting it
            double refNow = Double.isNaN(hpa) ? Double.NaN : Math.round((Double.isNaN(msl) || now - p.getLong("wTime", 0) > 6 * 3600_000L ? 1013.25 : msl) * 10) / 10.0;
            boolean rebase = p.getInt("eVer", 0) != 2 || Math.abs(Store.d(p, "eRef", refNow) - refNow) > 0.05;
            if (p.getLong("eDay", 0) != dayKey || p.getInt("eVer", 0) != 2) {
                mx = alt;
                mn = alt;
                gain = 0;
                loss = 0;
                last = alt;
            }
            mx = Math.max(mx, alt);
            mn = Math.min(mn, alt);
            if (rebase) {
                last = alt;
            } else if (alt - last >= 3) {      // ignore barometer noise below 3 m
                gain += alt - last;
                last = alt;
            } else if (last - alt >= 3) {
                loss += last - alt;
                last = alt;
            }
            e.putLong("eDay", dayKey).putInt("eVer", 2);
            Store.putD(e, "eRef", Double.isNaN(refNow) ? Store.d(p, "eRef", 0) : refNow);
            Store.putD(e, "eMax", mx);
            Store.putD(e, "eMin", mn);
            Store.putD(e, "eGain", gain);
            Store.putD(e, "eLoss", loss);
            Store.putD(e, "eLast", last);
            e.apply();
            v.put("elev", String.valueOf(Math.round(alt)));
            v.put("tasc", "ASC +" + Math.round(gain) + " m");     // Trail face: climbed / descended today
            v.put("tdsc", "DESC -" + Math.round(loss) + " m");
            v.put("alt", String.valueOf(Math.round(alt)));
            v.put("gain", "+" + Math.round(gain));
            v.put("emax", String.valueOf(Math.round(mx)));
            v.put("emin", String.valueOf(Math.round(mn)));
        }

        // compass
        double head = Sensors.heading(ctx);
        if (!Double.isNaN(head)) {
            p.edit().putFloat("headDeg", (float) head).apply();
            v.put("head", Math.round(head) % 360 + "°");
            v.put("hdir", Astro.dir8(head));
        }

        // text along the bezel. Left: UV now, sea-level pressure (from the watch's barometer and the
        // ground height) and its change over ~3 h. Right: where the sun is, where the watch points.
        StringBuilder al = new StringBuilder();
        double uvNow = uvAt(p, now);
        al.append("UV ").append(Double.isNaN(uvNow) ? "--" : String.valueOf(Math.round(uvNow)));
        double ground = Store.d(p, "ground", Double.NaN);
        double sea = !Double.isNaN(hpa) && !Double.isNaN(ground) ? hpa / Math.pow(1 - ground / 44330.0, 5.255)
                : Store.d(p, "msl", Double.NaN);
        if (!Double.isNaN(sea)) {
            al.append(" · ").append(Math.round(sea)).append(" hPa");
            String tr = v.get("btrend");
            if (tr != null) al.append(" (").append(tr).append(')');
        }
        double kp = Store.d(p, "kp", Double.NaN);
        if (!Double.isNaN(kp)) {
            long k = Math.round(kp);
            al.append(" · Kp ").append(k);
            if (k >= 5) al.append(" G").append(k - 4).append(" STORM");
            else if (k == 4) al.append(" active");
        }
        double sw = Store.d(p, "sw", Double.NaN);
        if (!Double.isNaN(sw)) al.append(" · SW ").append(Math.round(sw));
        v.put("arcl", al.toString());
        if (!Double.isNaN(sea)) {
            String word = "";
            try {   // the 3-hour change as a word: a number with a minus sign is easy to misread
                if (v.get("btrend") != null) {
                    double dp = Double.parseDouble(v.get("btrend").replace('\u2212', '-').replaceAll("[^0-9.+-]", ""));
                    word = " \u00b7 " + (Math.abs(dp) < 1.0 ? "STEADY" : dp > 0 ? "RISING" : "FALLING");
                }
            } catch (Exception ignored) {
            }
            v.put("tpres", Math.round(sea) + " hPa" + word);
            v.put("tprs", Math.round(sea) + " hPa" + word);   // the old field only holds 14 characters
        }
        if (loc) {
            double saz = Astro.sunAzimuth(now, lat, lon);
            StringBuilder ar = new StringBuilder("SUN ").append(Math.round(saz) % 360).append('°').append(Astro.dir8(saz));
            if (!Double.isNaN(head) && p.getBoolean(Link.K_COMPASS, true))
                ar.append(" · FACING ").append(Math.round(head) % 360).append('°').append(Astro.dir8(head));
            v.put("arcr", ar.toString());
        }

        // bottom panel: which screen, and the quake / rain screens' text
        v.put("panel", String.valueOf(Panel.checkAuto(ctx, p, now)));
        Quakes.values(p, v, now, loc ? lat : FALLBACK_LAT, loc ? lon : FALLBACK_LON);
        Rain.values(p, v, now);
        int screen = 0;
        try {
            screen = Integer.parseInt(v.get("panel"));
            Topics.values(p, v, now, screen);
        } catch (Throwable t) {
            Log.w(TAG, "topics: " + t);
        }
        try {
            Alerts.values(p, v, now, loc ? lat : FALLBACK_LAT, loc ? lon : FALLBACK_LON, screen == Panel.ALERTS);
        } catch (Throwable t) {
            Log.w(TAG, "alerts: " + t);
        }
        // centre lines (where the clock hands used to be): sun countdown, biggest quake, ISS pass, deep-sky target
        {
            double la = loc ? lat : FALLBACK_LAT, lo = loc ? lon : FALLBACK_LON;
            String cd = Globe.countdown(ctx, now, la, lo);
            v.put("cdn", cd == null ? "" : cd.replace(" h ", "h ").replace(" m", "m"));
            String qm = v.get("qmag"), qp = v.get("qplace"), qa = v.get("qago");
            String cq = "";
            if (qm != null && !qm.isEmpty()) {
                String age = qa == null || qa.isEmpty() ? "" : " \u00B7 " + qa;
                int room = Math.max(4, 24 - qm.length() - 1 - age.length());
                String pl = qp == null ? "" : qp;
                cq = qm + " " + (pl.length() > room ? pl.substring(0, room).trim() : pl) + age;
            }
            v.put("cq", cq);
            String is = v.get("iss");
            v.put("ciss", is == null || is.isEmpty() ? "" : "ISS " + is.replace(" ", " \u00B7 "));
            String ds = loc ? Astro.deepSky(now, lat, lon) : "";
            v.put("cds", ds == null ? "" : (ds.length() > 24 ? ds.substring(0, 24) : ds));
        }
        try {
            Trail.values(p, v, now, loc ? lat : FALLBACK_LAT, loc ? lon : FALLBACK_LON, loc, head, Astro.moonLit(now));
        } catch (Throwable t) {
            Log.w(TAG, "trail: " + t);
        }
        if (screen == Panel.SKY) {
            // the ISS pass, the sun countdown and tonight's deep-sky target live on their own screen
            String iss = v.get("iss"), sun = Globe.countdown(ctx, now, loc ? lat : FALLBACK_LAT, loc ? lon : FALLBACK_LON);
            String dsky = loc ? Astro.deepSky(now, lat, lon) : "";
            v.put("xh", iss == null || iss.isEmpty() ? "ISS: NO PASS SOON" : "ISS " + iss);
            v.put("xl", "");
            v.put("xa", sun == null ? "" : sun);
            v.put("xb", dsky == null || dsky.isEmpty() ? "NO DEEP-SKY TARGET UP" : dsky);
        }

        if (screen == Panel.GRID) {
            try {
                Grid.values(p, v, now);
            } catch (Throwable t) {
                Log.w(TAG, "grid: " + t);
            }
        }

        // tide
        Tide.Series s = Tide.Series.load(p);
        int idx = p.getInt("tidePlace", -1);
        if (idx >= 0 && idx < Tide.NAMES.length) v.put("tplace", Tide.NAMES[idx].toUpperCase(Locale.US));
        if (s != null) {
            long ns = now / 1000;
            double h = s.at(ns), h2 = s.at(ns + 1800);
            if (!Double.isNaN(h)) {
                v.put("tnow", Tide.fmt(h));
                if (!Double.isNaN(h2)) v.put("tstate", h2 >= h ? "RISING" : "FALLING");
            }
            double[] hi = s.next(ns, true), lo = s.next(ns, false);
            if (hi != null) {
                v.put("hit", hm((long) (hi[0] * 1000)));
                v.put("hih", Tide.fmt(hi[1]));
            }
            if (lo != null) {
                v.put("lot", hm((long) (lo[0] * 1000)));
                v.put("loh", Tide.fmt(lo[1]));
            }
        }
        return v;
    }

    /** UV index now (between the hourly values), NaN when unknown. */
    private static double uvAt(SharedPreferences p, long now) {
        try {
            String[] t = p.getString("uvT", "").split(","), u = p.getString("uvV", "").split(",");
            long s = now / 1000;
            for (int i = 0; i + 1 < t.length && i + 1 < u.length; i++) {
                long a = Long.parseLong(t[i].trim()), b = Long.parseLong(t[i + 1].trim());
                if (s >= a && s <= b) {
                    double ua = Double.parseDouble(u[i]), ub = Double.parseDouble(u[i + 1]);
                    return ua + (ub - ua) * (s - a) / (double) (b - a);
                }
            }
        } catch (Exception ignored) {
        }
        return Double.NaN;
    }

    /** Pressure change over about 3 hours as "+1.2" / "-0.8", from samples kept every 10 min. */
    private static String trend(SharedPreferences p, long now, double hpa) {
        String hist = p.getString("pHist", "");
        StringBuilder keep = new StringBuilder();
        double old = Double.NaN;
        long lastT = 0;
        for (String part : hist.split(";")) {
            if (part.isEmpty()) continue;
            String[] kv = part.split(":");
            if (kv.length != 2) continue;
            long t = Long.parseLong(kv[0]);
            if (now - t > 4 * 3600_000L) continue;
            if (keep.length() > 0) keep.append(';');
            keep.append(part);
            lastT = Math.max(lastT, t);
            if (now - t >= 2.5 * 3600_000L && Double.isNaN(old)) old = Double.parseDouble(kv[1]);
        }
        if (now - lastT >= 10 * 60_000L) {
            if (keep.length() > 0) keep.append(';');
            keep.append(now).append(':').append(String.format(Locale.US, "%.1f", hpa));
        }
        p.edit().putString("pHist", keep.toString()).apply();
        if (Double.isNaN(old)) return null;
        double d = hpa - old;
        return (d >= 0 ? "+" : "") + String.format(Locale.US, "%.1f", d);
    }

    /** Fixed-width text the face cuts apart (see FieldSpec, generated with the face). */
    static String pack(Map<String, String> v) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < FieldSpec.NAMES.length; i++) {
            String s = v.get(FieldSpec.NAMES[i]);
            if (s == null) s = "--";
            int w = FieldSpec.WIDTHS[i];
            if (s.length() > w) s = s.substring(0, w);
            int pad = w - s.length();
            char a = FieldSpec.ALIGN.charAt(i);
            int left = a == 'R' ? pad : a == 'C' ? pad / 2 : 0;
            for (int k = 0; k < left; k++) out.append(' ');
            out.append(s);
            for (int k = 0; k < pad - left; k++) out.append(' ');
        }
        // which bottom-panel screen: told by the text's length (1, 2 or 3 extra marks), since the
        // face can compare numbers but not words
        int panel = 0;
        try {
            panel = Integer.parseInt(v.get("panel"));
        } catch (Exception ignored) {
        }
        for (int k = 0; k <= panel; k++) out.append('#');
        return out.toString();
    }
}
