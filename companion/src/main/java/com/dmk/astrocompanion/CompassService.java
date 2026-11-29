package com.dmk.astrocompanion;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.Log;

import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.NoDataComplicationData;
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService;
import androidx.wear.watchface.complications.datasource.ComplicationRequest;

/** The Trail face's overlay picture: daylight arc with the sun, and a compass with a needle toward the nearest fort. */
public class CompassService extends ComplicationDataSourceService {
    /** Full-face transparent overlay: the daylight arc with the sun on it, and the compass. */
    static android.graphics.drawable.Icon render(double headingDeg, double fortBearing, double frac, double goldFrac) {
        int n = 450;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        // daylight arc over the top: sunrise at the left, sunset at the right
        android.graphics.RectF box = new android.graphics.RectF(30, 30, 420, 420);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeWidth(3);
        pt.setColor(0xFF3C5A64);
        cv.drawArc(box, 180, 180, false, pt);
        if (!Double.isNaN(frac)) {
            pt.setColor(0xFFFFC864);
            cv.drawArc(box, 180, (float) (180 * frac), false, pt);
            double a = Math.toRadians(180 + 180 * frac);
            pt.setStyle(Paint.Style.FILL);
            pt.setColor(0xFFFFD666);
            cv.drawCircle((float) (225 + 195 * Math.cos(a)), (float) (225 + 195 * Math.sin(a)), 8, pt);
        }
        if (!Double.isNaN(goldFrac) && goldFrac > 0 && goldFrac < 1) {
            double g = Math.toRadians(180 + 180 * goldFrac);
            pt.setStyle(Paint.Style.STROKE);
            pt.setStrokeWidth(3);
            pt.setColor(0xFFFF783C);
            cv.drawLine((float) (225 + 186 * Math.cos(g)), (float) (225 + 186 * Math.sin(g)),
                    (float) (225 + 204 * Math.cos(g)), (float) (225 + 204 * Math.sin(g)), pt);
        }
        // compass at (225, 286), radius 31
        float cx = 225, cy = 286, r = 31;
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(2);
        pt.setColor(0xFF5A828C);
        cv.drawCircle(cx, cy, r, pt);
        double na = Math.toRadians(-headingDeg - 90);
        float nx = (float) (cx + (r - 7) * Math.cos(na)), ny = (float) (cy + (r - 7) * Math.sin(na));
        pt.setStyle(Paint.Style.FILL);
        pt.setColor(0xFFFF6E6E);
        cv.drawCircle(nx, ny, 5.5f, pt);
        pt.setColor(0xFFFFFFFF);
        pt.setTextSize(8);
        pt.setTextAlign(Paint.Align.CENTER);
        pt.setFakeBoldText(true);
        cv.drawText("N", nx, ny + 3f, pt);
        if (!Double.isNaN(fortBearing)) {
            double fa = Math.toRadians(fortBearing - headingDeg - 90);
            float fx = (float) (cx + 19 * Math.cos(fa)), fy = (float) (cy + 19 * Math.sin(fa));
            pt.setStyle(Paint.Style.STROKE);
            pt.setStrokeWidth(3);
            pt.setStrokeCap(Paint.Cap.ROUND);
            pt.setColor(0xFFFFD666);
            cv.drawLine(cx, cy, fx, fy, pt);
            pt.setStyle(Paint.Style.FILL);
            cv.drawCircle(fx, fy, 3.5f, pt);
        }
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
        byte[] data = out.toByteArray();
        return android.graphics.drawable.Icon.createWithData(data, 0, data.length);
    }

    static android.graphics.drawable.Icon render(SharedPreferences p, long now, double lat, double lon) {
        double head = Store.d(p, "headDeg", 0);
        double[] fv = Trail.fortVector(p, lat, lon);
        long[] t = Engine.sunTimes(p, now);
        double frac = Double.NaN, gold = Double.NaN;
        if (t[0] > 0 && t[1] > t[0]) {
            if (now >= t[0] && now <= t[1]) frac = (now - t[0]) / (double) (t[1] - t[0]);
            gold = (t[1] - 46 * 60_000L - t[0]) / (double) (t[1] - t[0]);
        }
        return render(head, fv == null ? Double.NaN : fv[0], frac, gold);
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
                data = TideGraphService.image(type, render(p, System.currentTimeMillis(), lat, lon), "Daylight and compass");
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
        return TideGraphService.image(type, render(40, 315, 0.5, 0.9), "Daylight and compass");
    }
}
