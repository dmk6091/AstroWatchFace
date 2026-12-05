package com.dmk.astrocompanion;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** A plain-text report of what the watch app holds and how the latest refreshes went, for the phone's Diagnostics card. */
final class Diag {
    private Diag() {}

    static final int KEEP = 8;

    /** Adds one refresh result to the short history kept in prefs. */
    static void log(SharedPreferences p, long now, String st) {
        String line = new SimpleDateFormat("dd HH:mm", Locale.US).format(new Date(now)) + " " + st.replace('\n', ' ');
        String[] old = p.getString("statusLog", "").split("\n");
        StringBuilder sb = new StringBuilder(line);
        int n = 1;
        for (String o : old) {
            if (o.isEmpty() || n >= KEEP) continue;
            sb.append('\n').append(o);
            n++;
        }
        SharedPreferences.Editor e = p.edit().putString("statusLog", sb.toString());
        track(p, e, now, st);
        e.apply();
    }

    /** Per-source history: "ts source 1|0" lines of the last 24 h (at most 500), plus the DNS and map-server notes. */
    private static void track(SharedPreferences p, SharedPreferences.Editor e, long now, String st) {
        StringBuilder log = new StringBuilder();
        int depth = 0, from = 0;
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (int i = 0; i < st.length(); i++) {
            char ch = st.charAt(i);
            if (ch == '(') depth++;
            else if (ch == ')') depth = Math.max(0, depth - 1);
            else if (ch == ',' && depth == 0 && i + 1 < st.length() && st.charAt(i + 1) == ' ') {
                parts.add(st.substring(from, i));
                from = i + 2;
            }
        }
        parts.add(st.substring(from));
        for (String part : parts) {
            String low = part.toLowerCase(Locale.US).trim();
            if (low.contains("cached") || low.startsWith("fresh")) continue;
            String name;
            if (low.startsWith("alerts")) {
                int c = low.indexOf(": ");
                name = c > 0 ? low.substring(c + 2).split("[ :(]")[0] : "alerts";
            } else if (low.startsWith("wind grid")) name = "windgrid";
            else name = low.split("[ :(]")[0];
            boolean bad = low.contains("failed") || low.contains("offline list") || (low.startsWith("geo ") && low.contains("(") && !low.contains("built-in list"));
            log.append(now).append(' ').append(name).append(' ').append(bad ? 0 : 1).append('\n');
        }
        // wind, waves and the wind grid only name themselves when they fail: with weather ok and no failure named, they worked
        if (st.contains("weather ok")) {
            for (String nm : new String[]{"wind", "waves", "windgrid"}) {
                if (log.indexOf(" " + nm + " ") < 0) log.append(now).append(' ').append(nm).append(" 1\n");
            }
        }
        for (String o : p.getString("srcLog", "").split("\n")) {
            String[] x = o.split(" ");
            if (x.length != 3) continue;
            try {
                if (now - Long.parseLong(x[0]) < 24 * 3600_000L && log.length() < 20_000) log.append(o).append('\n');
            } catch (Exception ignored) {
            }
        }
        e.putString("srcLog", log.toString());
        boolean dnsBad = st.contains("weather failed") && st.contains("resolve host");
        if (dnsBad && p.getLong("dnsBad", 0) == 0) e.putLong("dnsBad", now);
        else if (!dnsBad && st.contains("weather ok")) e.putLong("dnsBad", 0);
        if (Grid.lastMirrorT > 0) e.putString("mapSrv", Grid.lastMirror + " \u00b7 " + hm(Grid.lastMirrorT));
    }

    private static String hm(long t) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(t));
    }

    /** "fetched 2 h ago", or "map failed, retry in ~N min" when the short retry marker is set (gT is then back-dated 7 days). */
    private static String fetched(SharedPreferences p, long now) {
        long gt = p.getLong("gT", 0), due = gt + 7 * 86_400_000L;
        if (gt > 0 && due > now && due - now <= 30 * 60_000L && now - gt >= 6 * 86_400_000L)
            return "map server failed last time, retry in ~" + Math.max(1, (due - now) / 60000) + " min";
        return "fetched " + age(gt, now);
    }

    private static String age(long t, long now) {
        if (t <= 0) return "never";
        long m = Math.max(0, (now - t) / 60000);
        return m < 90 ? m + " min ago" : m < 2880 ? (m / 60) + " h ago" : (m / 1440) + " days ago";
    }

    private static String v(SharedPreferences p, String k) {
        String s = p.getString(k, "");
        return s.isEmpty() ? "(empty)" : s;
    }

    static String report(Context c, SharedPreferences p, long now) {
        StringBuilder b = new StringBuilder();
        b.append("Location: ").append(String.format(Locale.US, "%.4f, %.4f", Store.d(p, "lat", 0), Store.d(p, "lon", 0)))
                .append(" · from the ").append(p.getLong("phoneLoc", 0) > 0 && now - p.getLong("phoneLoc", 0) < 3 * 3600_000L ? "phone" : "watch")
                .append(" · fix ").append(age(p.getLong("locTime", 0), now)).append('\n');
        b.append("Place data: key ").append(p.getString("gKey", "none")).append(" · version ").append(p.getInt("gVer", 0))
                .append(" (app wants ").append(Geo.VER).append(") · ").append(fetched(p, now)).append('\n');
        b.append("Place ").append(v(p, "gPlace")).append('\n');
        b.append("River ").append(v(p, "gRiver")).append('\n');
        b.append("Peak ").append(v(p, "gPeak")).append('\n');
        b.append("Pass ").append(p.getString("gPass", "").isEmpty() ? "(none from the map: built-in list in use)" : p.getString("gPass", "")).append('\n');
        b.append("Caves ").append(v(p, "gHer")).append('\n');
        b.append("Sanctuary ").append(v(p, "gSan")).append('\n');
        b.append("Rock ").append(p.getString("gRock", "").isEmpty() ? "(none)" : p.getString("gRock", "")).append(" · climate ").append(v(p, "gClim")).append('\n');
        b.append("Weather fetched ").append(age(p.getLong("wTime", 0), now)).append('\n');
        b.append("Connection: ").append(connection(c)).append(p.getLong("dnsBad", 0) > 0
                ? " · address lookups failing since " + hm(p.getLong("dnsBad", 0)) : " · address lookups ok").append('\n');
        if (p.getInt("pxN", 0) > 0 || !p.getString("pxErr", "").isEmpty()) {
            b.append("Downloads through the phone: ").append(p.getInt("pxN", 0)).append(" so far")
                    .append(p.getLong("pxT", 0) > 0 ? ", last " + hm(p.getLong("pxT", 0)) : "")
                    .append(p.getString("pxErr", "").isEmpty() ? "" : " · last problem " + p.getString("pxErr", "")).append('\n');
        }
        b.append("Each source (last ok · failures in 24 h):\n");
        String[] order = {"weather", "air", "tide", "wind", "waves", "windgrid", "iss", "quakes", "gdacs", "sachet", "storm", "pass", "geo", "kp"};
        String sl = p.getString("srcLog", "");
        for (String nm : order) {
            long lastOk = 0;
            int n = 0, f = 0;
            for (String o : sl.split("\n")) {
                String[] x = o.split(" ");
                if (x.length != 3 || !x[1].equals(nm)) continue;
                n++;
                if (x[2].equals("0")) f++;
                else try {
                    lastOk = Math.max(lastOk, Long.parseLong(x[0]));
                } catch (Exception ignored) {
                }
            }
            if (n > 0) b.append("  ").append(nm).append(": ").append(lastOk > 0 ? "ok " + hm(lastOk) : "never ok").append(" · failed ").append(f).append(" of ").append(n).append('\n');
        }
        if (p.getLong("bgT", 0) > 0) b.append("Face picture: drawn ").append(hm(p.getLong("bgT", 0))).append(" in ").append(p.getLong("bgMs", 0)).append(" ms\n");
        if (!p.getString("bgErr", "").isEmpty()) b.append("Face picture error: ").append(p.getString("bgErr", "")).append('\n');
        if (!p.getString("mapSrv", "").isEmpty()) b.append("Map server that answered last: ").append(p.getString("mapSrv", "")).append('\n');
        if (p.getLong("wkT", 0) > 0) b.append("Background job: last ran ").append(hm(p.getLong("wkT", 0))).append(", about every 15 min (Android decides)\n");
        b.append("Watch battery: ").append(battery(c)).append('\n');
        String lg = p.getString("statusLog", "");
        if (!lg.isEmpty()) b.append("Recent refreshes:\n").append(lg);
        return b.toString();
    }

    private static String connection(Context c) {
        try {
            android.net.ConnectivityManager cm = c.getSystemService(android.net.ConnectivityManager.class);
            android.net.Network n = cm.getActiveNetwork();
            android.net.NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            if (nc == null) return "no network";
            String t = nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi"
                    : nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_BLUETOOTH) ? "Bluetooth (through the phone)"
                    : nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) ? "mobile data" : "other";
            return t + (nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? " · internet reachable" : " · no internet detected");
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static String battery(Context c) {
        try {
            android.content.Intent bi = c.registerReceiver(null, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            int lv = bi == null ? -1 : bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
            int sc = bi == null ? 100 : bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
            boolean saver = c.getSystemService(android.os.PowerManager.class).isPowerSaveMode();
            return (lv < 0 ? "?" : Math.round(lv * 100f / Math.max(1, sc)) + "%") + " · battery saver " + (saver ? "ON (can delay refreshes)" : "off");
        } catch (Throwable t) {
            return "unknown";
        }
    }
}
