package com.dmk.astrocompanion;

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
        p.edit().putString("statusLog", sb.toString()).apply();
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

    static String report(SharedPreferences p, long now) {
        StringBuilder b = new StringBuilder();
        b.append("Location: ").append(String.format(Locale.US, "%.4f, %.4f", Store.d(p, "lat", 0), Store.d(p, "lon", 0)))
                .append(" · from the ").append(p.getLong("phoneLoc", 0) > 0 && now - p.getLong("phoneLoc", 0) < 3 * 3600_000L ? "phone" : "watch")
                .append(" · fix ").append(age(p.getLong("locTime", 0), now)).append('\n');
        b.append("Place data: key ").append(p.getString("gKey", "none")).append(" · version ").append(p.getInt("gVer", 0))
                .append(" (app wants ").append(Geo.VER).append(") · ").append(fetched(p, now)).append('\n');
        b.append("Place ").append(v(p, "gPlace")).append('\n');
        b.append("River ").append(v(p, "gRiver")).append('\n');
        b.append("Peak ").append(v(p, "gPeak")).append('\n');
        b.append("Pass ").append(v(p, "gPass")).append('\n');
        b.append("Caves ").append(v(p, "gHer")).append('\n');
        b.append("Sanctuary ").append(v(p, "gSan")).append('\n');
        b.append("Rock ").append(p.getString("gRock", "").isEmpty() ? "(no map data here)" : p.getString("gRock", "")).append(" · climate ").append(v(p, "gClim")).append('\n');
        b.append("Weather fetched ").append(age(p.getLong("wTime", 0), now)).append('\n');
        String lg = p.getString("statusLog", "");
        if (!lg.isEmpty()) b.append("Recent refreshes:\n").append(lg);
        return b.toString();
    }
}
