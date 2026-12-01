package com.dmk.astrocompanion;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.Calendar;
import java.util.Locale;

/**
 * A live copy of the Trail face: the watch's own backdrop picture and data text, laid out with the same
 * positions, sizes and colours the face uses (trail_layout.json, written by tools/trail.py).
 */
final class LiveFace extends View {
    private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface med, semi, cond;
    private JSONArray layout;
    private Bitmap bg;
    private String packed = "", temp = "--";
    private int battery = -1;

    LiveFace(Context c, Typeface med, Typeface semi, Typeface cond) {
        super(c);
        this.med = med;
        this.semi = semi;
        this.cond = cond;
        try (InputStream in = c.getAssets().open("trail_layout.json")) {
            byte[] b = new byte[in.available()];
            int n = 0, r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
            layout = new JSONArray(new String(b, 0, n, "UTF-8"));
        } catch (Throwable t) {
            layout = new JSONArray();
        }
    }

    void set(Bitmap bg, String packed, String temp, int battery) {
        this.bg = bg;
        this.packed = packed == null ? "" : packed;
        this.temp = temp == null ? "--" : temp;
        this.battery = battery;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        postInvalidateDelayed(1000);
    }

    private Typeface face(String name) {
        switch (name) {
            case "barlow_semibold":
                return semi;
            case "barlow_sc_semibold":
                return cond;
            default:
                return med;
        }
    }

    private void text(Canvas cv, String s, float x, float y, float size, int color, String font, String align) {
        pt.setTypeface(face(font));
        pt.setTextSize(size);
        pt.setColor(color);
        pt.setTextAlign("START".equals(align) ? Paint.Align.LEFT : "END".equals(align) ? Paint.Align.RIGHT : Paint.Align.CENTER);
        Paint.FontMetrics fm = pt.getFontMetrics();
        cv.drawText(s, x, y - (fm.ascent + fm.descent) / 2f, pt);
    }

    @Override
    protected void onDraw(Canvas cv) {
        int side = Math.min(getWidth(), getHeight());
        float k = side / 450f;
        cv.save();
        cv.translate((getWidth() - side) / 2f, (getHeight() - side) / 2f);
        cv.scale(k, k);
        Path clip = new Path();
        clip.addCircle(225, 225, 225, Path.Direction.CW);
        cv.clipPath(clip);
        cv.drawColor(Color.BLACK);
        if (bg != null) {
            cv.drawBitmap(bg, null, new android.graphics.RectF(0, 0, 450, 450), pt);
        }
        Calendar c = Calendar.getInstance();
        int sec = c.get(Calendar.SECOND);
        String[] dow = {"SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"};
        String[] mon = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};
        if (battery >= 0) text(cv, battery + "%", 225, 48, 11, 0xFF78DC82, "barlow_medium", "CENTER");
        text(cv, dow[c.get(Calendar.DAY_OF_WEEK) - 1] + "  " + c.get(Calendar.DAY_OF_MONTH) + " " + mon[c.get(Calendar.MONTH)],
                225, 63, 20, 0xFF96CDEB, "barlow_semibold", "CENTER");
        text(cv, String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)), 225, 128, 72,
                Color.WHITE, "barlow_semibold", "CENTER");
        text(cv, temp + "°", 56, 278, 38, Color.WHITE, "barlow_semibold", "START");
        if (packed.length() > 0) {
            for (int i = 0; i < layout.length(); i++) {
                JSONObject o = layout.optJSONObject(i);
                if (o == null) continue;
                int slot = o.optInt("slot", -1);
                if (slot >= 0 && (sec % 24) / 8 != slot) continue;
                int off = o.optInt("off"), w = o.optInt("w");
                if (off + w > packed.length()) continue;
                String v = packed.substring(off, off + w).trim();
                if (v.isEmpty()) continue;
                int col;
                try {
                    col = Color.parseColor(o.optString("color", "#FFFFFF"));
                } catch (Exception e) {
                    col = Color.WHITE;
                }
                text(cv, o.optString("tpl", "%s").replace("%s", v), (float) o.optDouble("x"), (float) o.optDouble("y"),
                        (float) o.optDouble("size", 12), col, o.optString("font"), o.optString("align"));
            }
        }
        cv.restore();
        postInvalidateDelayed(1000);
    }
}
