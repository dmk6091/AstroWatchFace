package com.dmk.astrocompanion;

import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/** Data for the Trail face: nearest fort or peak, plants seen nearby, storm risk, 24 h rain, gusts, heat. */
final class Trail {
    private static final long DAY = 86_400_000L;

    private Trail() {}

    // ------------------------------------------------------------ download

    static String refresh(SharedPreferences p, SharedPreferences.Editor e, double lat, double lon, long now) {
        String st = "";
        String key = String.format(Locale.US, "%.1f,%.1f", lat, lon);
        boolean place = !key.equals(p.getString("trKey", "")) || now - p.getLong("trT", 0) > 7 * DAY;
        if (place) {
            try {
                e.putString("trFort", fort(lat, lon));
                st += "fort ok";
            } catch (Throwable t) {
                Log.w(Store.TAG, "trail fort: " + t);
                st += "fort failed";
            }
            try {
                e.putString("trFlora", flora(lat, lon, now));
                st += ", flora ok";
            } catch (Throwable t) {
                Log.w(Store.TAG, "trail flora: " + t);
                st += ", flora failed";
            }
            e.putString("trKey", key).putLong("trT", now);
        } else st = "trail cached";
        try {
            String url = String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                    + "&current=wind_gusts_10m&hourly=precipitation,cape,lifted_index&past_hours=24&forecast_hours=6"
                    + "&timeformat=unixtime", lat, lon);
            JSONObject j = new JSONObject(Net.get(url));
            Store.putD(e, "trGust", j.getJSONObject("current").optDouble("wind_gusts_10m", Double.NaN));
            JSONObject h = j.getJSONObject("hourly");
            JSONArray tt = h.getJSONArray("time"), pr = h.getJSONArray("precipitation"), cp = h.getJSONArray("cape"),
                    li = h.getJSONArray("lifted_index");
            double rain = 0, cape = 0, lif = 99;
            for (int i = 0; i < tt.length(); i++) {
                long t = tt.getLong(i) * 1000;
                if (t <= now && !pr.isNull(i)) rain += pr.getDouble(i);
                if (t >= now - 3600_000L) {
                    if (!cp.isNull(i)) cape = Math.max(cape, cp.getDouble(i));
                    if (!li.isNull(i)) lif = Math.min(lif, li.getDouble(i));
                }
            }
            Store.putD(e, "trRain", rain);
            Store.putD(e, "trCape", cape);
            Store.putD(e, "trLi", lif);
            st += ", storm ok";
        } catch (Throwable t) {
            Log.w(Store.TAG, "trail storm: " + t);
            st += ", storm failed";
        }
        return st;
    }

    /** "name|ele|lat|lon|kind" of the nearest named fort or peak, "" when none. */
    private static String fort(double lat, double lon) throws Exception {
        String q = String.format(Locale.US, "[out:json][timeout:25];("
                + "nw[\"historic\"~\"^(fort|castle)$\"](around:40000,%1$.4f,%2$.4f);"
                + "node[\"natural\"=\"peak\"][\"name\"](around:25000,%1$.4f,%2$.4f););out center tags 150;", lat, lon);
        JSONArray els = new JSONObject(Grid.overpass(q)).getJSONArray("elements");
        String best = "";
        double bs = 1e9;
        for (int i = 0; i < els.length(); i++) {
            JSONObject o = els.getJSONObject(i);
            JSONObject tg = o.optJSONObject("tags");
            if (tg == null) continue;
            String name = tg.optString("name:en", tg.optString("name", ""));
            if (name.isEmpty()) continue;
            double la = o.optDouble("lat", Double.NaN), lo = o.optDouble("lon", Double.NaN);
            JSONObject c = o.optJSONObject("center");
            if (c != null) {
                la = c.optDouble("lat", la);
                lo = c.optDouble("lon", lo);
            }
            if (Double.isNaN(la) || Double.isNaN(lo)) continue;
            boolean isFort = tg.has("historic");
            double score = Quakes.km(la, lo, lat, lon) * (isFort ? 1.0 : 1.6);
            if (score < bs) {
                bs = score;
                String ele = tg.optString("ele", "").replaceAll("[^0-9.]", "");
                best = name.replace('|', ' ') + "|" + (ele.isEmpty() ? 0 : Math.round(Double.parseDouble(ele)))
                        + String.format(Locale.US, "|%.5f|%.5f|", la, lo) + (isFort ? "F" : "P");
            }
        }
        return best;
    }

    /** Most-reported plants within 10 km in the last year (iNaturalist), common names, "A · B · C". */
    private static String flora(double lat, double lon, long now) throws Exception {
        String d1 = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(now - 365 * DAY));
        String url = String.format(Locale.US, "https://api.inaturalist.org/v1/observations/species_counts?lat=%.4f&lng=%.4f"
                + "&radius=10&iconic_taxa=Plantae&per_page=8&quality_grade=research&locale=en&d1=%s", lat, lon, d1);
        JSONArray res = new JSONObject(Net.get(url)).getJSONArray("results");
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (int i = 0; i < res.length() && n < 4; i++) {
            JSONObject t = res.getJSONObject(i).optJSONObject("taxon");
            if (t == null) continue;
            String nm = t.optString("preferred_common_name", "");
            if (nm.isEmpty()) nm = t.optString("name", "");
            if (nm.isEmpty() || nm.length() > 14) continue;
            if (b.length() > 0) b.append(" · ");
            b.append(nm.substring(0, 1).toUpperCase(Locale.US)).append(nm.substring(1));
            n++;
        }
        return b.toString();
    }

    // ------------------------------------------------------------ values for the face

    /** Initial bearing from a to b, degrees clockwise from north. */
    static double bearing(double la1, double lo1, double la2, double lo2) {
        double f1 = Math.toRadians(la1), f2 = Math.toRadians(la2), dl = Math.toRadians(lo2 - lo1);
        double y = Math.sin(dl) * Math.cos(f2), x = Math.cos(f1) * Math.sin(f2) - Math.sin(f1) * Math.cos(f2) * Math.cos(dl);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    /** {bearing, km} to the stored fort, or null. */
    static double[] fortVector(SharedPreferences p, double lat, double lon) {
        String[] f = p.getString("trFort", "").split("\\|", -1);
        if (f.length < 5 || f[0].isEmpty()) return null;
        try {
            double la = Double.parseDouble(f[2]), lo = Double.parseDouble(f[3]);
            return new double[]{bearing(lat, lon, la, lo), Quakes.km(la, lo, lat, lon)};
        } catch (Exception e) {
            return null;
        }
    }

    private static String cut(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n);
    }

    static String heat(double t, double rh) {
        if (Double.isNaN(t) || Double.isNaN(rh)) return "";
        double tf = t * 9 / 5 + 32;
        double hi = tf < 80 ? tf : -42.379 + 2.04901523 * tf + 10.14333127 * rh - 0.22475541 * tf * rh - 0.00683783 * tf * tf
                - 0.05481717 * rh * rh + 0.00122874 * tf * tf * rh + 0.00085282 * tf * rh * rh - 0.00000199 * tf * tf * rh * rh;
        double c = (hi - 32) * 5 / 9;
        return c < 27 ? "HEAT: OK" : c < 32 ? "HEAT: CAUTION" : c < 41 ? "HEAT: HIGH" : c < 54 ? "HEAT: DANGER" : "HEAT: EXTREME";
    }

    static void values(SharedPreferences p, Map<String, String> v, long now, double lat, double lon, boolean loc, double head,
                       double lit) {
        String[] f = p.getString("trFort", "").split("\\|", -1);
        double[] fv = fortVector(p, lat, lon);
        if (fv != null) {
            String ele = f[1].equals("0") ? "" : String.format(Locale.US, " · %,d m", Long.parseLong(f[1]));
            String km = fv[1] < 10 ? String.format(Locale.US, "%.1f", fv[1]) : String.valueOf(Math.round(fv[1]));
            v.put("tl1", cut(f[0].toUpperCase(Locale.US), 17) + " " + km + " km " + Astro.dir8(fv[0]) + ele);
        } else v.put("tl1", "NO FORT OR PEAK NEAR");
        double cape = Store.d(p, "trCape", Double.NaN), li = Store.d(p, "trLi", Double.NaN), rain = Store.d(p, "trRain", Double.NaN);
        String storm = Double.isNaN(cape) ? "STORM --" : cape < 500 ? "STORM LOW" : cape < 1500 ? "STORM MODERATE"
                : cape < 2500 || li > -4 ? "STORM HIGH" : "STORM SEVERE";
        v.put("tl2", storm + (Double.isNaN(rain) ? "" : " · RAIN 24h " + Math.round(rain) + " mm"));
        v.put("tl3", cut(p.getString("trFlora", ""), 34));
        double kp = Store.d(p, "kp", Double.NaN), aqi = Store.d(p, "aqi", Double.NaN);
        StringBuilder m = new StringBuilder();
        if (!Double.isNaN(kp)) m.append("Kp ").append(Math.round(kp));
        if (!Double.isNaN(aqi)) m.append(m.length() > 0 ? " · " : "").append("AQI ").append(Math.round(aqi));
        v.put("tl4", m.toString());
        double gust = Store.d(p, "trGust", Double.NaN);
        v.put("tgust", Double.isNaN(gust) ? "" : "GUST " + Math.round(gust) + " km/h");
        if (loc) {
            double sa = Astro.sunAzimuth(now, lat, lon), ma = Astro.moonAzimuth(now, lat, lon);
            v.put("tsun", "SUN " + Math.round(sa) % 360 + "° " + Astro.dir8(sa));
            v.put("tmoon", "MOON " + Math.round(ma) % 360 + "° " + Astro.dir8(ma) + " · " + Math.round(lit * 100) + "%");
        }
        if (!Double.isNaN(head)) {
            v.put("thead", Math.round(head) % 360 + "°");
            v.put("thlab", "FACING " + Astro.dir8(head) + " · " + new SimpleDateFormat("HH:mm", Locale.US).format(new Date(now)));
        }
        v.put("theat", heat(Store.d(p, "temp", Double.NaN), Store.d(p, "hum", Double.NaN)));
    }
}
