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

    private static void day(Bitmap b, Canvas cv, SharedPreferences p, double lat, double lon, Paint pt, long now) {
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
        // the sun itself, glowing at its real direction (centre = overhead, edge = horizon)
        if (sAlt > 0) {
            double r = (90 - sAlt) / 90.0 * 200.0;
            float sx = px(r, sAz), sy = py(r, sAz);
            pt.setStyle(Paint.Style.FILL);
            pt.setShader(new android.graphics.RadialGradient(sx, sy, 38,
                    new int[]{0xCCFFD878, 0x55FFD878, 0x00FFD878}, new float[]{0f, 0.45f, 1f}, android.graphics.Shader.TileMode.CLAMP));
            cv.drawCircle(sx, sy, 38, pt);
            pt.setShader(null);
            pt.setColor(0xFFFFECAA);
            cv.drawCircle(sx, sy, 7, pt);
        }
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
        pt.setStrokeWidth(1.6f);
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
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeCap(Paint.Cap.ROUND);
        // daylight on the 24 h dial (midnight at the top, noon at the bottom), r = 208
        RectF box = new RectF(N / 2f - 208, N / 2f - 208, N / 2f + 208, N / 2f + 208);
        pt.setStrokeWidth(4);
        if (sun[0] > 0 && sun[1] > sun[0]) {
            float a0 = (float) dial(sun[0]), a1 = (float) dial(sun[1]);
            float sweep = (a1 - a0 + 360) % 360;
            pt.setColor(0xFF46463C);
            cv.drawArc(box, a0 - 90, sweep, false, pt);
            if (now > sun[0]) {
                float done = (float) Math.min(sweep, (dial(now) - a0 + 360) % 360);
                pt.setColor(0xFFF5BE46);
                cv.drawArc(box, a0 - 90, done, false, pt);
            }
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(0xFFFF8C28);
            double g = dial(sun[1] - 46 * 60_000L);
            cv.drawCircle(px(208, g), py(208, g), 3, pt);
        } else {
            pt.setColor(0xFF46463C);
            cv.drawArc(box, 0, 360, false, pt);
        }
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(isDay ? 0xFFFFE678 : 0xFF6E82B4);
        double sd = dial(now);
        cv.drawCircle(px(208, sd), py(208, sd), 6, pt);
        // rain chance for the next 12 hours: ticks pointing inward from r = 196, one per hour (15 degrees)
        String[] tk = p.getString("trTicks", "").split(",");
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(3);
        pt.setColor(0xFF6EAAFF);
        for (int i = 0; i < tk.length && i < 12; i++) {
            int pr;
            try {
                pr = Integer.parseInt(tk[i].trim());
            } catch (Exception e) {
                continue;
            }
            if (pr < 10) continue;
            double a = sd + i * 15 + 7.5;
            double len = 2 + pr / 12.0;
            cv.drawLine(px(196, a), py(196, a), px(196 - len, a), py(196 - len, a), pt);
        }
        // north (red) and the fort's direction (gold), on the outer edge
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(0xFFFF4040);
        cv.drawCircle(px(214, -head), py(214, -head), 5.5f, pt);
        if (!Double.isNaN(fortBearing)) {
            pt.setColor(0xFFFFD25A);
            cv.drawCircle(px(214, fortBearing - head), py(214, fortBearing - head), 4.5f, pt);
        }
    }

    /** The newest backdrop picture, kept for the phone's live preview. */
    static volatile byte[] lastPng;

    static android.graphics.drawable.Icon render(SharedPreferences p, long now, double lat, double lon) {
        Bitmap b = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        long[] sun = Engine.sunTimes(p, now);
        boolean isDay = sun[0] <= 0 || sun[1] <= sun[0] || (now >= sun[0] && now <= sun[1]);
        if (isDay) day(b, cv, p, lat, lon, pt, now);
        else night(b, cv, now, lat, lon, pt);
        pills(cv, pt);
        double head = Store.d(p, "headDeg", 0);
        double[] fv = Trail.fortVector(p, lat, lon);
        rings(cv, pt, p, now, sun, isDay, head, fv == null ? Double.NaN : fv[0]);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        byte[] data = out.toByteArray();
        lastPng = data;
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
            return TideGraphService.image(type, render(p, System.currentTimeMillis(), Store.d(p, "lat", Engine.FALLBACK_LAT),
                    Store.d(p, "lon", Engine.FALLBACK_LON)), "Terrain, sky and bezel rings");
        } catch (Throwable t) {
            return null;
        }
    }
}
