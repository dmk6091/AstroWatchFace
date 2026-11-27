package com.dmk.astrocompanion;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.Random;

/**
 * The face's background: a vertical gradient that follows the sun (day, dusk, night). At night it is brightened
 * by the Moon: fuller and higher means a lighter sky and fainter stars.
 */
final class Bg {
    private static final int N = 450;
    // {top, bottom} colours
    private static final int[][] DAY = {{44, 74, 112}, {16, 26, 40}};
    private static final int[][] NIGHT_DARK = {{4, 6, 14}, {9, 13, 26}};
    private static final int[][] NIGHT_LIT = {{26, 38, 70}, {34, 46, 80}};
    private static final int[] DUSK_TOP = {52, 36, 82}, DUSK_GLOW = {150, 78, 60}, DUSK_BOT = {22, 16, 30};

    private Bg() {}

    private static double smooth(double a, double b, double x) {
        double t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    /** How strongly the Moon lights the night sky, 0 (new or below the horizon) to 1 (full and high). */
    static double moonGlow(long now, double lat, double lon) {
        double lit = Astro.moonLit(now);
        double up = smooth(-4, 20, Astro.moonAltitude(now, lat, lon));
        return Math.max(0, Math.min(1, lit * (0.25 + 0.75 * up)));
    }

    static Bitmap render(long now, double lat, double lon) {
        double h = Astro.sunAltitude(now, lat, lon);
        double wDay = smooth(-3, 8, h);
        double wNight = 1 - smooth(-14, -5, h);
        double wDusk = Math.max(0, 1 - wDay - wNight);
        double sum = wDay + wNight + wDusk;
        wDay /= sum;
        wNight /= sum;
        wDusk /= sum;
        double glow = moonGlow(now, lat, lon);
        Bitmap b = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint pt = new Paint();
        for (int y = 0; y < N; y++) {
            double t = y / (double) (N - 1);
            double[] c = new double[3];
            for (int i = 0; i < 3; i++) {
                double day = DAY[0][i] * (1 - t) + DAY[1][i] * t;
                double nTop = NIGHT_DARK[0][i] * (1 - glow) + NIGHT_LIT[0][i] * glow;
                double nBot = NIGHT_DARK[1][i] * (1 - glow) + NIGHT_LIT[1][i] * glow;
                double night = nTop * (1 - t) + nBot * t;
                double dusk = t < 0.55 ? DUSK_TOP[i] * (1 - t / 0.55) + DUSK_GLOW[i] * (t / 0.55)
                        : DUSK_GLOW[i] * (1 - (t - 0.55) / 0.45) + DUSK_BOT[i] * ((t - 0.55) / 0.45);
                c[i] = wDay * day + wDusk * dusk + wNight * night;
            }
            pt.setColor(0xFF000000 | ((int) c[0] << 16) | ((int) c[1] << 8) | (int) c[2]);
            cv.drawRect(0, y, N, y + 1, pt);
        }
        // stars: only when it is dark, fainter under a bright moon
        double vis = wNight * (1 - 0.7 * glow);
        if (vis > 0.05) {
            Random r = new Random(4);
            for (int i = 0; i < 90; i++) {
                int x = 20 + r.nextInt(N - 40), y = 20 + r.nextInt(N - 40), v = 90 + r.nextInt(110);
                int a = (int) (v * vis);
                pt.setColor(0xFF000000 | (a << 16) | (a << 8) | a);
                cv.drawRect(x, y, x + 1.5f, y + 1.5f, pt);
            }
        }
        return b;
    }
}
