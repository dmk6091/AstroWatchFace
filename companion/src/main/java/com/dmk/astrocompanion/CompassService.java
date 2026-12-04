package com.dmk.astrocompanion;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Log;

import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.NoDataComplicationData;
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService;
import androidx.wear.watchface.complications.datasource.ComplicationRequest;

/**
 * The Trail face's whole backdrop as one picture: terrain contours with the nearby fort and peak by day, the real
 * stars and the moon at night, the two pills, and the rings on the bezel (daylight on a 24 h dial, rain chance for
 * the next 12 hours, north and the fort's direction). The watch draws the steps ring and all the text on top.
 */
public class CompassService extends ComplicationDataSourceService {
    private static final int N = 450;

    // brightest stars: right ascension (hours), declination (degrees), magnitude
    private static final double[][] STARS = {
            {6.752, -16.72, -1.46}, {6.399, -52.70, -0.74}, {14.261, 19.18, -0.05}, {18.616, 38.78, 0.03}, {5.278, 46.00, 0.08},
            {5.242, -8.20, 0.13}, {7.655, 5.22, 0.34}, {5.919, 7.41, 0.5}, {1.629, -57.24, 0.46}, {19.846, 8.87, 0.77},
            {4.599, 16.51, 0.85}, {16.490, -26.43, 1.06}, {13.420, -11.16, 0.97}, {7.755, 28.03, 1.14}, {22.961, -29.62, 1.16},
            {20.690, 45.28, 1.25}, {10.139, 11.97, 1.35}, {6.977, -28.97, 1.5}, {7.577, 31.89, 1.6}, {5.419, 6.35, 1.64},
            {5.603, -1.20, 1.7}, {5.679, -1.94, 1.77}, {5.438, 28.61, 1.65}, {11.062, 61.75, 1.8}, {3.405, 49.86, 1.8},
            {12.900, 55.96, 1.76}, {18.403, -34.38, 1.85}, {13.792, 49.31, 1.86}, {17.622, -42.99, 1.87}, {5.992, 44.95, 1.9},
            {16.811, -69.03, 1.92}, {2.530, 89.26, 2.0}, {2.119, 23.46, 2.0}, {0.726, -17.99, 2.04}, {13.399, 54.93, 2.2},
            {5.796, -9.67, 2.1}, {5.533, -0.30, 2.2}, {9.460, -8.66, 2.0}, {18.921, -26.30, 2.0}, {0.675, 56.54, 2.2},
            {12.519, -57.11, 1.6}, {12.443, -63.10, 0.8}, {12.795, -59.69, 1.3}, {17.560, -37.10, 1.6}, {0.140, 29.09, 2.06},
            {3.136, 40.96, 2.1}, {17.582, 12.56, 2.07}, {14.845, 74.16, 2.1}, {11.818, 14.57, 2.1}, {11.031, 56.38, 2.37},
            {15.578, 26.71, 2.2}, {8.159, -47.34, 1.8}, {9.220, -69.72, 1.7}, {16.005, -22.62, 2.3}, {20.428, -56.74, 1.9},
            {1.162, 35.62, 2.1}, {6.628, 16.40, 2.9}, {21.309, 62.59, 2.4}, {17.943, 51.49, 2.2}, {14.111, -36.37, 2.06}};

    // ------------------------------------------------------------ helpers

    /** Position on the 24 h dial (degrees from the top, clockwise) of a clock time in ms. */
    private static double dial(long ms) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        return (c.get(java.util.Calendar.HOUR_OF_DAY) + c.get(java.util.Calendar.MINUTE) / 60.0) / 24.0 * 360.0;
    }

    private static float px(double r, double deg) {
        return (float) (N / 2.0 + r * Math.sin(Math.toRadians(deg)));
    }

    private static float py(double r, double deg) {
        return (float) (N / 2.0 - r * Math.cos(Math.toRadians(deg)));
    }

    private static double[] starAltAz(long ms, double lat, double lon, double raH, double decDeg) {
        double jd = ms / 86_400_000.0 + 2440587.5;
        double gmst = (280.46061837 + 360.98564736629 * (jd - 2451545.0)) % 360;
        double ha = Math.toRadians(gmst + lon - raH * 15);
        double dec = Math.toRadians(decDeg), phi = Math.toRadians(lat);
        double alt = Math.asin(Math.sin(dec) * Math.sin(phi) + Math.cos(dec) * Math.cos(phi) * Math.cos(ha));
        double a = Math.atan2(Math.sin(ha), Math.cos(ha) * Math.sin(phi) - Math.tan(dec) * Math.cos(phi));
        double az = (Math.toDegrees(a) + 180 + 360) % 360;
        return new double[]{Math.toDegrees(alt), az};
    }

    // ------------------------------------------------------------ the backdrop

    private static void day(Bitmap b, Canvas cv, SharedPreferences p, double lat, double lon, Paint pt, long now, boolean dark) {
        // heights over the whole picture: the real terrain grid, or generic rolling hills until it arrives
        double[] elev = new double[N * N];
        double step = 1;
        double[] g = Geo.grid(p);
        boolean real = g != null;
        if (real) {
            double mn = 1e9, mx = -1e9;
            for (double z : g) {
                mn = Math.min(mn, z);
                mx = Math.max(mx, z);
            }
            step = Math.max(10, Math.round((mx - mn) / 14.0 / 5) * 5);
            int n = Geo.N;
            // the map covers +-SPAN degrees over 400 px (200 px each way)
            for (int y = 0; y < N; y++) {
                double fy = (y - 25) / 400.0 * (n - 1);
                fy = Math.max(0, Math.min(n - 1.001, fy));
                int y0 = (int) fy;
                double ty = fy - y0;
                for (int x = 0; x < N; x++) {
                    double fx = (x - 25) / 400.0 * (n - 1);
                    fx = Math.max(0, Math.min(n - 1.001, fx));
                    int x0 = (int) fx;
                    double tx = fx - x0;
                    double a = g[y0 * n + x0] * (1 - tx) + g[y0 * n + x0 + 1] * tx;
                    double c = g[(y0 + 1) * n + x0] * (1 - tx) + g[(y0 + 1) * n + x0 + 1] * tx;
                    elev[y * N + x] = a * (1 - ty) + c * ty;
                }
            }
        } else {
            for (int y = 0; y < N; y++) {
                for (int x = 0; x < N; x++) {
                    elev[y * N + x] = (Math.sin(x / 37.0 + 1.3) * Math.cos(y / 29.0) + 0.6 * Math.sin((x + y) / 23.0 + 2)
                            + 0.5 * Math.cos(x / 17.0 - y / 41.0)) * 4;
                }
            }
            step = 1;
        }
        // the sun: hill shading is lit from where it really is
        double sAz = Astro.sunAzimuth(now, lat, lon), sAlt = Astro.sunAltitude(now, lat, lon);
        double lAlt = Math.max(18, Math.min(60, sAlt));
        double az = Math.toRadians(sAz), al = Math.toRadians(lAlt);
        double lx = Math.sin(az) * Math.cos(al), ly = -Math.cos(az) * Math.cos(al), lz = Math.sin(al);
        // heights in metres vs 1 px ~ 55 m; generic hills are in "contour units"
        double scale = real ? 1.0 / 55.0 * 2.5 : 0.35;
        int[] px = new int[N * N];
        for (int y = 0; y < N; y++) {
            float t = y / (float) (N - 1);
            for (int x = 0; x < N; x++) {
                int xl = Math.max(0, x - 1), xr = Math.min(N - 1, x + 1), yu = Math.max(0, y - 1), yd = Math.min(N - 1, y + 1);
                double gx = (elev[y * N + xr] - elev[y * N + xl]) / (xr - xl) * scale;
                double gy = (elev[yd * N + x] - elev[yu * N + x]) / (yd - yu) * scale;
                double nl = Math.sqrt(gx * gx + gy * gy + 1);
                double sh = Math.max(0, Math.min(1, (-gx * lx - gy * ly + lz) / nl));
                double k = 0.78 + 0.32 * sh;
                int r = (int) Math.min(255, (14 + 44 * t) * k), gg = (int) Math.min(255, (52 + 76 * t) * k),
                        bb = (int) Math.min(255, (104 + 74 * t) * k);
                if (dark) {
                    r = r * 22 / 100;
                    gg = gg * 22 / 100;
                    bb = bb * 30 / 100;
                }
                px[y * N + x] = 0xFF000000 | (r << 16) | (gg << 8) | bb;
            }
        }
        // light contour lines over the shading
        for (int y = 0; y < N - 1; y++) {
            for (int x = 0; x < N - 1; x++) {
                int c;
                if (real) {
                    long k = (long) Math.floor(elev[y * N + x] / step);
                    long kr = (long) Math.floor(elev[y * N + x + 1] / step), kd = (long) Math.floor(elev[(y + 1) * N + x] / step);
                    if (k == kr && k == kd) continue;
                    c = Math.max(k, Math.max(kr, kd)) % 5 == 0 ? 0x38 : 0x22;
                } else {
                    if (Math.abs(elev[y * N + x] - Math.round(elev[y * N + x])) >= 0.06) continue;
                    c = 0x22;
                }
                int o = px[y * N + x];
                int r = ((o >> 16) & 255) + (255 - ((o >> 16) & 255)) * c / 255;
                int gg = ((o >> 8) & 255) + (255 - ((o >> 8) & 255)) * c / 255;
                int bb = (o & 255) + (255 - (o & 255)) * c / 255;
                px[y * N + x] = 0xFF000000 | (r << 16) | (gg << 8) | bb;
            }
        }
        b.setPixels(px, 0, N, 0, 0, N, N);
        // landmarks: the nearest fort and the highest peak, at their true bearing and distance (22 km = 200 px)
        pt.setTextSize(10);
        pt.setTextAlign(Paint.Align.LEFT);
        double[] fv = Trail.fortVector(p, lat, lon);
        String[] f = p.getString("trFort", "").split("\\|", -1);
        if (fv != null && fv[1] < 21) mark(cv, pt, fv[0], fv[1], f[0], 0xFFFFD666);
        String[] pk = p.getString("gPeak", "").split("\\|", -1);
        if (pk.length >= 5) {
            try {
                double la = Double.parseDouble(pk[3]), lo = Double.parseDouble(pk[4]);
                double d = Quakes.km(la, lo, lat, lon);
                if (d < 21) mark(cv, pt, Trail.bearing(lat, lon, la, lo), d, pk[0], 0xFFB8C4CC);
            } catch (Exception ignored) {
            }
        }
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(2);
        pt.setColor(0xFFFFFFFF);
        cv.drawCircle(N / 2f, N / 2f, 4, pt);
    }

    private static void mark(Canvas cv, Paint pt, double bearing, double km, String name, int color) {
        double r = km / 22.0 * 200.0;
        float x = px(r, bearing), y = py(r, bearing);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(2.2f);
        pt.setColor(color);
        android.graphics.Path tri = new android.graphics.Path();
        tri.moveTo(x, y - 6);
        tri.lineTo(x + 5, y + 4);
        tri.lineTo(x - 5, y + 4);
        tri.close();
        cv.drawPath(tri, pt);
        pt.setStyle(Paint.Style.FILL);
        String s = name.length() > 12 ? name.substring(0, 12) : name;
        cv.drawText(s, x + 8, y + 3, pt);
    }

    private static void night(Bitmap b, Canvas cv, long now, double lat, double lon, Paint pt) {
        int[] px = new int[N * N];
        for (int y = 0; y < N; y++) {
            float t = y / (float) (N - 1);
            int c = 0xFF000000 | ((int) (3 + 3 * t) << 16) | ((int) (6 + 6 * t) << 8) | (int) (16 + 12 * t);
            for (int x = 0; x < N; x++) px[y * N + x] = c;
        }
        b.setPixels(px, 0, N, 0, 0, N, N);
        pt.setStyle(Paint.Style.FILL);
        // the moon's glow under the stars
        double ma = Astro.moonAzimuth(now, lat, lon), mh = Astro.moonAltitude(now, lat, lon);
        float mx = 0, my = 0;
        boolean moon = mh > -3;
        if (moon) {
            double r = (90 - Math.max(0, mh)) / 90.0 * 205.0;
            mx = px(r, 360 - ma);
            my = py(r, 360 - ma);
            double lit = Astro.moonLit(now);
            int al = (int) (70 * (0.3 + 0.7 * lit));
            android.graphics.RadialGradient rg = new android.graphics.RadialGradient(mx, my, 70,
                    new int[]{(al << 24) | 0x9AA0B4, 0x00000000}, null, android.graphics.Shader.TileMode.CLAMP);
            pt.setShader(rg);
            cv.drawCircle(mx, my, 70, pt);
            pt.setShader(null);
        }
        // the real stars, looking up with north at the top (east is on the left)
        for (double[] s : STARS) {
            double[] aa = starAltAz(now, lat, lon, s[0], s[1]);
            if (aa[0] < 2) continue;
            double r = (90 - aa[0]) / 90.0 * 205.0;
            float x = px(r, 360 - aa[1]), y = py(r, 360 - aa[1]);
            float rad = (float) Math.max(0.8, 2.6 - 0.7 * s[2]);
            int v = (int) Math.max(110, Math.min(255, 255 - 50 * s[2]));
            pt.setColor(0xFF000000 | (v << 16) | (v << 8) | Math.min(255, v + 25));
            cv.drawCircle(x, y, rad, pt);
        }
        if (moon) {
            pt.setColor(0xFFEDE8CC);
            cv.drawCircle(mx, my, 7, pt);
        }
    }

    /** Curved text along the top rim: how far the Tropic of Cancer and the equator are. */
    private static void rimTop(Canvas cv, Paint pt, double lat) {
        double tc = (23.4366 - lat) * 111.195;      // km to the Tropic of Cancer (+ = it is to the north)
        double eq = lat * 111.195;                  // km to the equator (+ = it is to the south)
        String a = "TROPIC OF CANCER " + String.format(java.util.Locale.US, "%,d", Math.round(Math.abs(tc))) + " km " + (tc >= 0 ? "N" : "S");
        String b = "EQUATOR " + String.format(java.util.Locale.US, "%,d", Math.round(Math.abs(eq))) + " km " + (eq >= 0 ? "S" : "N");
        String txt = a + "  \u00b7  " + b;
        pt.setStyle(Paint.Style.FILL);
        pt.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        pt.setTextSize(11.5f);
        pt.setTextAlign(Paint.Align.LEFT);
        pt.setColor(0xFFFFE6A0);
        float r = 207f;
        float len = pt.measureText(txt);
        float sweep = (float) Math.toDegrees(len / r);
        android.graphics.Path path = new android.graphics.Path();
        path.addArc(new RectF(225 - r, 225 - r, 225 + r, 225 + r), -90 - sweep / 2, sweep);
        // thin dark outline first, so the terrain lines cannot swallow the letters, then the white text
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(2.6f);
        pt.setStrokeJoin(Paint.Join.ROUND);
        pt.setColor(0xE6040A18);
        cv.drawTextOnPath(txt, path, 0, 0, pt);
        pt.setStyle(Paint.Style.FILL);
        pt.setStrokeWidth(0f);
        pt.setColor(0xFFFFE6A0);
        cv.drawTextOnPath(txt, path, 0, 0, pt);
        pt.setTypeface(null);
    }

    /** Curved text on the lower left, lower right and bottom of the rim. The first candidate that fits is used. */
    private static void rimSides(Canvas cv, Paint pt, SharedPreferences p, double lat, double lon) {
        // left side, going up: nearest landmark (centred at 235 deg), then soil type right after it, then the hot spring right after that
        float s1 = arcText(cv, pt, Landmarks.site(lat, lon), 235f, true, 0xFFFFFFFF, 52f, 13f);
        float end = 235f + s1 / 2 + 2.5f;
        String soil = Landmarks.soil(lat, lon);
        if (!soil.isEmpty()) end += 2.5f + arcText(cv, pt, new String[]{soil}, 0f, true, 0xFFFFFFFF, 45f, 13f, 0f, end);
        float room = 312f - end;          // the Tropic / Equator text starts at about 315 deg
        if (room >= 14f) arcText(cv, pt, Landmarks.spring(lat, lon), 0f, true, 0xFFFFFFFF, Math.min(36f, room), 12f, 0f, end);
        arcText(cv, pt, Landmarks.passFor(p, lat, lon), 125f, true, 0xFFFFFFFF, 52f, 13f);
        // upper right: how far you can see, and how much oxygen the air holds at this height
        double alt = Store.d(p, "ground", Double.NaN);
        if (!Double.isNaN(alt) && alt > -400) {
            double h = Math.max(alt, 0);
            long hz = Math.round(3.57 * Math.sqrt(h));              // km to the sea-level horizon from eye height
            long o2 = Math.round(100 * Math.pow(1 - 2.25577e-5 * h, 5.25588));   // standard atmosphere: air pressure (and oxygen) vs sea level
            arcText(cv, pt, new String[]{"HORIZON " + hz + " km  \u00b7  OXYGEN " + o2 + "%", "HORIZON " + hz + " km \u00b7 OXYGEN " + o2 + "%",
                    "HORIZON " + hz + " km \u00b7 O2 " + o2 + "%"}, 66f, true, 0xFFFFFFFF, 50f, 13f);
        }
    }

    /** centre: degrees clockwise from the top. outward: tops of the letters point away from the centre (the bottom reads upright instead). */
    private static float arcText(Canvas cv, Paint pt, String[] cands, float centre, boolean outward, int color, float maxSweepDeg, float base) {
        return arcText(cv, pt, cands, centre, outward, color, maxSweepDeg, base, 0f, Float.NaN);
    }

    private static float arcText(Canvas cv, Paint pt, String[] cands, float centre, boolean outward, int color, float maxSweepDeg, float base, float rOver) {
        return arcText(cv, pt, cands, centre, outward, color, maxSweepDeg, base, rOver, Float.NaN);
    }

    /** startAt (degrees clockwise from the top, outward text only): when set, the text begins there instead of being centred. Returns the sweep used. */
    private static float arcText(Canvas cv, Paint pt, String[] cands, float centre, boolean outward, int color, float maxSweepDeg, float base, float rOver, float startAt) {
        if (cands == null || cands.length == 0) return 0f;
        pt.setStyle(Paint.Style.FILL);
        pt.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        pt.setTextAlign(Paint.Align.LEFT);
        pt.setColor(color);
        float r = rOver > 0 ? rOver : (outward ? 207f : 216f);
        String txt = cands[cands.length - 1];
        float size = base;
        for (String c : cands) {
            pt.setTextSize(base);
            if (Math.toDegrees(pt.measureText(c) / r) <= maxSweepDeg) { txt = c; break; }
        }
        pt.setTextSize(size);
        // the last candidate may still be too long: shrink it until it fits
        while (size > 10f && Math.toDegrees(pt.measureText(txt) / r) > maxSweepDeg) {
            size -= 0.5f;
            pt.setTextSize(size);
        }
        float sweep = (float) Math.toDegrees(pt.measureText(txt) / r);
        android.graphics.Path path = new android.graphics.Path();
        // canvas angles: 0 = east, clockwise; the top of the watch is -90
        float mid = (Float.isNaN(startAt) ? centre : startAt + sweep / 2) - 90f;
        if (outward) path.addArc(new RectF(225 - r, 225 - r, 225 + r, 225 + r), mid - sweep / 2, sweep);   // clockwise
        else path.addArc(new RectF(225 - r, 225 - r, 225 + r, 225 + r), mid + sweep / 2, -sweep);          // counter-clockwise: reads left to right
        pt.setStyle(Paint.Style.STROKE);   // thin dark outline first so terrain lines cannot swallow the letters
        pt.setStrokeWidth(2.6f);
        pt.setStrokeJoin(Paint.Join.ROUND);
        pt.setColor(0xE6040A18);
        cv.drawTextOnPath(txt, path, 0, 0, pt);
        pt.setStyle(Paint.Style.FILL);
        pt.setStrokeWidth(0f);
        pt.setColor(color);
        cv.drawTextOnPath(txt, path, 0, 0, pt);
        pt.setTypeface(null);
        return sweep;
    }

    /** Faint small text on the very edge: top = year and watch battery, bottom = air quality and heat risk. */
    static volatile android.content.Context appCtx;

    private static void edgeText(Canvas cv, Paint pt, SharedPreferences p, long now) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(now);
        int yearPct = Math.round(100f * c.get(java.util.Calendar.DAY_OF_YEAR) / c.getActualMaximum(java.util.Calendar.DAY_OF_YEAR));
        String top = "YEAR " + yearPct + "%";
        try {
            android.content.Intent bi = appCtx == null ? null : appCtx.registerReceiver(null, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int lv = bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1), sc = bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
                if (lv >= 0 && sc > 0) top += "  \u00b7  BATTERY " + Math.round(100f * lv / sc) + "%";
            }
        } catch (Exception ignored) {
        }
        arcText(cv, pt, new String[]{top}, 0f, true, 0xFFFFFFFF, 120f, 12f, 215.5f);
        StringBuilder b = new StringBuilder();
        double aqi = Store.d(p, "aqi", Double.NaN);
        if (!Double.isNaN(aqi)) {
            b.append("AIR ").append(Math.round(aqi)).append(' ').append(aqi <= 50 ? "GOOD" : aqi <= 100 ? "MODERATE" : aqi <= 150 ? "POOR" : aqi <= 200 ? "UNHEALTHY" : "VERY BAD");
        }
        double tc = Store.d(p, "temp", Double.NaN), rh = Store.d(p, "hum", Double.NaN);
        if (!Double.isNaN(tc) && !Double.isNaN(rh)) {   // same wet-bulb / WBGT estimate as the Trail text field
            double wb = tc * Math.atan(0.151977 * Math.sqrt(rh + 8.313659)) + Math.atan(tc + rh) - Math.atan(rh - 1.676331)
                    + 0.00391838 * Math.pow(rh, 1.5) * Math.atan(0.023101 * rh) - 4.686035;
            double wbgt = 0.7 * wb + 0.3 * tc;
            b.append(b.length() > 0 ? "  \u00b7  " : "").append("HEAT RISK ").append(wbgt < 24 ? "LOW" : wbgt < 28 ? "MODERATE" : wbgt < 31 ? "HIGH" : "EXTREME");
        }
        if (b.length() > 0) arcText(cv, pt, new String[]{b.toString()}, 180f, false, 0xFFFFFFFF, 120f, 12f, 224f);
    }

    /** The tide strip at the bottom: title, today's curve with a dot for now, next high and low times. */
    private static void tide(Canvas cv, Paint pt, SharedPreferences p, long now) {
        Tide.Series s = Tide.Series.load(p);
        if (s == null) return;
        long ns = now / 1000;
        double hNow = s.at(ns);
        if (Double.isNaN(hNow)) return;
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        long mid = c.getTimeInMillis() / 1000;
        final int steps = 160;
        double[] h = new double[steps + 1];
        double mn = 1e9, mx = -1e9;
        for (int i = 0; i <= steps; i++) {
            h[i] = s.at(mid + (long) (i / (double) steps * 86400));
            if (!Double.isNaN(h[i])) {
                mn = Math.min(mn, h[i]);
                mx = Math.max(mx, h[i]);
            }
        }
        if (mx - mn < 0.05) return;
        // panel
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(0xAA061428);
        cv.drawRoundRect(new RectF(137, 385, 313, 428), 14, 14, pt);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(1);
        pt.setColor(0x7850A0C8);
        cv.drawRoundRect(new RectF(137, 385, 313, 428), 14, 14, pt);
        // title
        pt.setStyle(Paint.Style.FILL);
        pt.setTextAlign(Paint.Align.CENTER);
        pt.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        pt.setTextSize(12f);
        pt.setColor(0xFF96D7FF);
        int idx = p.getInt("tidePlace", -1);
        String place = idx >= 0 && idx < Tide.NAMES.length ? Tide.NAMES[idx].toUpperCase(java.util.Locale.US) : "TIDE";
        double ahead = s.at(ns + 1800);
        String state = Double.isNaN(ahead) ? "" : ahead >= hNow ? " RISING" : " FALLING";
        cv.drawText("TIDE \u00b7 " + place + "  " + Tide.fmt(hNow) + " m" + state, 225, 398f, pt);
        // curve
        float x0 = 150, x1 = 300, yTop = 401, yBot = 416;
        android.graphics.Path line = new android.graphics.Path(), fill = new android.graphics.Path();
        float lastX = x0;
        boolean first = true;
        for (int i = 0; i <= steps; i++) {
            if (Double.isNaN(h[i])) continue;
            float x = x0 + (x1 - x0) * i / steps;
            float y = (float) (yBot - (h[i] - mn) / (mx - mn) * (yBot - yTop));
            if (first) {
                line.moveTo(x, y);
                fill.moveTo(x, yBot + 1);
                fill.lineTo(x, y);
                first = false;
            } else {
                line.lineTo(x, y);
                fill.lineTo(x, y);
            }
            lastX = x;
        }
        fill.lineTo(lastX, yBot + 1);
        fill.close();
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(0x6446A0E0);
        cv.drawPath(fill, pt);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(2.2f);
        pt.setColor(0xFF82CDFF);
        cv.drawPath(line, pt);
        float nx = x0 + (x1 - x0) * (float) ((ns - mid) / 86400.0);
        float ny = (float) (yBot - (hNow - mn) / (mx - mn) * (yBot - yTop));
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(0xFFFFE682);
        cv.drawCircle(nx, ny, 3.4f, pt);
        // next high and low, in the order they come
        double[] hi = s.next(ns, true), lo = s.next(ns, false);
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US);
        String a = hi == null ? "" : "H " + f.format(new java.util.Date((long) (hi[0] * 1000)));
        String b2 = lo == null ? "" : "L " + f.format(new java.util.Date((long) (lo[0] * 1000)));
        String txt = hi != null && lo != null && lo[0] < hi[0] ? b2 + "    " + a : a + "    " + b2;
        pt.setTextSize(10f);
        pt.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL));
        pt.setColor(0xFFBED7E6);
        cv.drawText(txt.trim(), 225, 425.5f, pt);
        pt.setTypeface(null);
    }

    private static void pills(Canvas cv, Paint pt) {
        for (int[] r : new int[][]{{88, 194, 362, 218}, {88, 226, 362, 250}}) {
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(0x990A181E);
            cv.drawRoundRect(new RectF(r[0], r[1], r[2], r[3]), 11, 11, pt);
            pt.setStyle(Paint.Style.STROKE);
            pt.setStrokeWidth(1);
            pt.setColor(0xFF284E54);
            cv.drawRoundRect(new RectF(r[0], r[1], r[2], r[3]), 11, 11, pt);
        }
        // the altitude triangle
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(0xFFBEC8D7);
        android.graphics.Path t = new android.graphics.Path();
        t.moveTo(322, 300);
        t.lineTo(334, 278);
        t.lineTo(346, 300);
        t.close();
        cv.drawPath(t, pt);
    }

    private static void rings(Canvas cv, Paint pt, SharedPreferences p, long now, long[] sun, boolean isDay, double head,
                              double fortBearing) {
        // (the 24 h daylight dial and the rain ticks were removed on request)
        // (the north and fort dots were removed on request: the rim is kept free for text)
    }

    /** The newest backdrop picture, kept for the phone's live preview. */
    static volatile byte[] lastPng;

    static android.graphics.drawable.Icon render(SharedPreferences p, long now, double lat, double lon) {
        long t0 = System.currentTimeMillis();
        Bitmap b = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        long[] sun = Engine.sunTimes(p, now);
        boolean isDay = sun[0] <= 0 || sun[1] <= sun[0] || (now >= sun[0] && now <= sun[1]);
        day(b, cv, p, lat, lon, pt, now, !isDay);
        tide(cv, pt, p, now);
        rimSides(cv, pt, p, lat, lon);
        edgeText(cv, pt, p, now);
        rimTop(cv, pt, lat);   // by night the same terrain, darker (no stars or moon)
        pills(cv, pt);
        double head = Store.d(p, "headDeg", 0);
        double[] fv = Trail.fortVector(p, lat, lon);
        rings(cv, pt, p, now, sun, isDay, head, fv == null ? Double.NaN : fv[0]);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        byte[] data = out.toByteArray();
        lastPng = data;
        p.edit().putLong("bgT", now).putLong("bgMs", System.currentTimeMillis() - t0).putString("bgErr", "").apply();
        return android.graphics.drawable.Icon.createWithData(data, 0, data.length);
    }

    @Override
    public void onComplicationRequest(ComplicationRequest request, ComplicationRequestListener listener) {
        ComplicationData data;
        try {
            ComplicationType type = request.getComplicationType();
            if (!TideGraphService.ours(type)) {
                data = new NoDataComplicationData();
            } else {
                SharedPreferences p = Store.p(this);
                double lat = Store.d(p, "lat", Engine.FALLBACK_LAT), lon = Store.d(p, "lon", Engine.FALLBACK_LON);
                appCtx = getApplicationContext();
                data = TideGraphService.image(type, render(p, System.currentTimeMillis(), lat, lon), "Terrain, sky and bezel rings");
                try {
                    byte[] png = lastPng;
                    if (png != null) {
                        java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "trailbg.png"));
                        fo.write(png);
                        fo.close();
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable t) {
            Log.w(Engine.TAG, "compass: " + t);
            try {
                Store.p(this).edit().putString("bgErr", System.currentTimeMillis() + " " + t.getClass().getSimpleName() + ": " + t.getMessage()).apply();
            } catch (Throwable ignored) {
            }
            data = new NoDataComplicationData();
        }
        try {
            listener.onComplicationData(data);
        } catch (Throwable t) {
            Log.w(Engine.TAG, "compass reply: " + t);
        }
    }

    @Override
    public ComplicationData getPreviewData(ComplicationType type) {
        if (!TideGraphService.ours(type)) return null;
        try {
            SharedPreferences p = Store.p(this);
            appCtx = getApplicationContext();
            return TideGraphService.image(type, render(p, System.currentTimeMillis(), Store.d(p, "lat", Engine.FALLBACK_LAT),
                    Store.d(p, "lon", Engine.FALLBACK_LON)), "Terrain, sky and bezel rings");
        } catch (Throwable t) {
            return null;
        }
    }
}
