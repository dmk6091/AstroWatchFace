package com.dmk.astrocompanion;

import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * The Grid screen: nearest substation and power plant (OpenStreetMap) and the all-India grid frequency
 * range of the last full day (energymap.in, which republishes Grid-India data once a day).
 */
final class Grid {
    private static final String[] OVERPASS = {"https://overpass-api.de/api/interpreter?data=",
            "https://overpass.kumi.systems/api/interpreter?data=", "https://overpass.private.coffee/api/interpreter?data="};
    private static final long DAY = 86_400_000L;

    private Grid() {}

    // ------------------------------------------------------------ download

    static String refresh(SharedPreferences p, SharedPreferences.Editor e, double lat, double lon, long now) {
        String st = "";
        String key = String.format(Locale.US, "%.1f,%.1f", lat, lon);
        if (!key.equals(p.getString("gridKey", "")) || now - p.getLong("gridT", 0) > 7 * DAY) {
            try {
                String ss = nearest(lat, lon, "substation", 30000, true);
                String pl = nearest(lat, lon, "plant", 150000, false);
                e.putString("gridSS", ss).putString("gridPL", pl).putString("gridKey", key).putLong("gridT", now);
                st = "grid ok";
            } catch (Throwable t) {
                Log.w(Store.TAG, "grid osm: " + t);
                st = "grid failed (" + why(t) + ")";
            }
        } else st = "grid cached";
        return st;
    }

    /** "name|kV|km|kind" of the nearest feature of that power=* type, or "" when none. */
    private static String nearest(double lat, double lon, String power, int radius, boolean major) throws Exception {
        String q = String.format(Locale.US, "[out:json][timeout:25];(node[\"power\"=\"%1$s\"](around:%2$d,%3$.4f,%4$.4f);"
                + "way[\"power\"=\"%1$s\"](around:%2$d,%3$.4f,%4$.4f););out center tags 80;", power, radius, lat, lon);
        JSONArray els = new JSONObject(overpass(q)).getJSONArray("elements");
        String best = "", fallback = "";
        double bd = 1e9, fd = 1e9;
        for (int i = 0; i < els.length(); i++) {
            JSONObject o = els.getJSONObject(i);
            JSONObject tg = o.optJSONObject("tags");
            if (tg == null) continue;
            double la = o.optDouble("lat", Double.NaN), lo = o.optDouble("lon", Double.NaN);
            JSONObject c = o.optJSONObject("center");
            if (c != null) {
                la = c.optDouble("lat", la);
                lo = c.optDouble("lon", lo);
            }
            if (Double.isNaN(la) || Double.isNaN(lo)) continue;
            double km = Quakes.km(la, lo, lat, lon);
            String name = tg.optString("name:en", tg.optString("name", ""));
            double kv = maxKv(tg.optString("voltage", ""));
            String kind = power.equals("plant") ? tg.optString("plant:source", tg.optString("generator:source", "")) : "";
            String rec = name.replace('|', ' ') + "|" + (kv > 0 ? Math.round(kv) : 0) + "|" + Math.round(km) + "|" + kind;
            String sub = tg.optString("substation", "");
            boolean minor = sub.equals("minor_distribution") || sub.equals("distribution");
            boolean good = major ? (!minor && (kv >= 33 || (kv == 0 && !name.isEmpty()))) : !name.isEmpty();
            if (good && km < bd) {
                bd = km;
                best = rec;
            }
            if (km < fd) {
                fd = km;
                fallback = rec;
            }
        }
        return best.isEmpty() ? fallback : best;
    }

    /** Short reason for the status line, e.g. "HTTP 429" or "UnknownHostException". */
    static String why(Throwable t) {
        String m = String.valueOf(t.getMessage());
        java.util.regex.Matcher x = java.util.regex.Pattern.compile("HTTP \\d+").matcher(m);
        if (x.find()) return x.group();
        return t.getClass().getSimpleName();
    }

    /** Runs an Overpass query, trying the mirrors in turn. */
    private static final Object OVP_LOCK = new Object();

    /** Public Overpass servers queue and refuse often: one request at a time, a long read time, four mirrors, two rounds. */
    /** End of the whole place refresh's map time (0 = none): the three map queries together must not run for ages. */
    static volatile long budgetEnd = 0;
    /** Which mirror answered last and how fast (for the Diagnostics card). */
    static volatile String lastMirror = "";
    static volatile long lastMirrorT = 0;

    static String overpass(String q) throws Exception {
        String[] bases = {"https://overpass-api.de/api/interpreter?data=", "https://overpass.private.coffee/api/interpreter?data=",
                "https://overpass.kumi.systems/api/interpreter?data=", "https://maps.mail.ru/osm/tools/overpass/api/interpreter?data="};
        Exception last = new Exception("no overpass answer");
        int unknown = 0;
        long deadline = System.currentTimeMillis() + 150_000L;   // never spend more than 2.5 minutes on one query
        if (budgetEnd > 0) deadline = Math.min(deadline, budgetEnd);
        if (System.currentTimeMillis() >= deadline) throw new Exception("out of time (map lookups took too long)");
        synchronized (OVP_LOCK) {
            for (int round = 0; round < 2; round++) {
                if (System.currentTimeMillis() > deadline) break;
                if (round == 1) Thread.sleep(4000);
                for (String base : bases) {
                    if (System.currentTimeMillis() > deadline) break;
                    java.net.HttpURLConnection c = null;
                    long t0 = System.currentTimeMillis();
                    try {
                        c = (java.net.HttpURLConnection) new java.net.URL(base + URLEncoder.encode(q, "UTF-8")).openConnection();
                        c.setConnectTimeout(8000);
                        c.setReadTimeout(60000);
                        c.setRequestProperty("User-Agent", Net.UA);
                        if (c.getResponseCode() != 200) {
                            last = new Exception("HTTP " + c.getResponseCode());
                            continue;
                        }
                        StringBuilder sb = new StringBuilder();
                        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(), "UTF-8"))) {
                            String ln;
                            while ((ln = r.readLine()) != null) sb.append(ln);
                        }
                        // a busy server often answers 200 with an HTML/XML error page ("runtime error", "too busy"): that is not an answer, try the next mirror
                        String body = sb.toString();
                        if (body.trim().startsWith("{") && body.contains("\"elements\"")) {
                            // an overloaded server answers {"elements":[], "remark":"runtime error: ..."}: valid JSON but no answer
                            if (!body.contains("runtime error") && !body.contains("out of memory")) {
                                lastMirror = new java.net.URL(base).getHost() + " \u00b7 " + String.format(Locale.US, "%.1f s", (System.currentTimeMillis() - t0) / 1000.0);
                                lastMirrorT = System.currentTimeMillis();
                                return body;
                            }
                            last = new Exception("mirror " + new java.net.URL(base).getHost() + " ran out of time");
                            continue;
                        }
                        last = new Exception("mirror " + new java.net.URL(base).getHost() + " sent a non-JSON reply");
                    } catch (java.net.UnknownHostException ex) {
                        last = ex;
                        if (++unknown >= 2) throw ex;   // two mirrors in a row could not even be looked up: no usable internet, give up
                    } catch (Exception ex) {
                        last = ex;
                    } finally {
                        if (c != null) c.disconnect();
                    }
                }
            }
        }
        throw last;
    }

    private static double maxKv(String v) {
        double m = 0;
        for (String s : v.split("[;,]")) {
            try {
                m = Math.max(m, Double.parseDouble(s.trim()) / 1000.0);
            } catch (Exception ignored) {
            }
        }
        return m;
    }

    /** Looks for objects holding a frequency (45..55 Hz) and a timestamp, and returns "label|min|max" of the latest full day. */
    private static String frequency(String body, long now) throws Exception {
        List<double[]> pts = new ArrayList<>();   // {epochMs, hz}
        Object root = new org.json.JSONTokener(body).nextValue();
        collect(root, pts);
        if (pts.isEmpty()) return "";
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.US);
        day.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
        String today = day.format(new Date(now)), pick = "";
        for (double[] x : pts) {
            String d = day.format(new Date((long) x[0]));
            if (!d.equals(today) && d.compareTo(pick) > 0) pick = d;
        }
        if (pick.isEmpty()) return "";
        double lo = 99, hi = 0;
        int n = 0;
        for (double[] x : pts) {
            if (!day.format(new Date((long) x[0])).equals(pick)) continue;
            lo = Math.min(lo, x[1]);
            hi = Math.max(hi, x[1]);
            n++;
        }
        if (n < 4) return "";
        String yday = day.format(new Date(now - DAY));
        String label = pick.equals(yday) ? "YDAY" : new SimpleDateFormat("d MMM", Locale.US) {{
            setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
        }}.format(parseDay(pick)).toUpperCase(Locale.US);
        return label + "|" + String.format(Locale.US, "%.2f", lo) + "|" + String.format(Locale.US, "%.2f", hi);
    }

    private static Date parseDay(String s) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
            return f.parse(s);
        } catch (Exception e) {
            return new Date();
        }
    }

    private static void collect(Object o, List<double[]> out) {
        if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) collect(a.opt(i), out);
        } else if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            double hz = Double.NaN;
            long t = -1;
            java.util.Iterator<String> it = j.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object val = j.opt(k);
                String kl = k.toLowerCase(Locale.US);
                if (val instanceof Number && (kl.contains("freq") || kl.equals("hz") || kl.equals("value"))) {
                    double d = ((Number) val).doubleValue();
                    if (d > 45 && d < 55) hz = d;
                } else if (t < 0 && (kl.contains("time") || kl.contains("ts") || kl.contains("date") || kl.contains("block"))) {
                    t = parseTime(val);
                }
                if (val instanceof JSONArray || val instanceof JSONObject) collect(val, out);
            }
            if (!Double.isNaN(hz) && t > 0) out.add(new double[]{t, hz});
        }
    }

    private static long parseTime(Object v) {
        try {
            if (v instanceof Number) {
                long n = ((Number) v).longValue();
                return n < 100_000_000_000L ? n * 1000 : n;
            }
            String s = String.valueOf(v);
            if (s.length() < 16) return -1;
            s = s.replace("Z", "+0000").replaceAll("([+-]\\d\\d):(\\d\\d)$", "$1$2").replaceAll("\\.\\d+", "");
            if (!s.matches(".*[+-]\\d{4}$")) s += "+0530";
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US);
            return f.parse(s.replace(' ', 'T')).getTime();
        } catch (Throwable t) {
            return -1;
        }
    }

    // ------------------------------------------------------------ the screen

    static void values(SharedPreferences p, Map<String, String> v, long now) {
        String[] ss = p.getString("gridSS", "").split("\\|", -1), pl = p.getString("gridPL", "").split("\\|", -1);
        boolean haveSS = ss.length >= 4 && !ss[0].isEmpty() || ss.length >= 4 && !ss[2].isEmpty();
        if (!p.contains("gridKey") || (!haveSS && p.getString("gridPL", "").isEmpty())) {
            v.put("xh", "GRID: NO DATA");
            fill(p, v);
            return;
        }
        if (haveSS) {
            String nm = ss[0].isEmpty() ? "SUBSTATION" : ss[0].toUpperCase(Locale.US).replace(" SUBSTATION", "").replace(" SS", " SS");
            v.put("xh", cut(nm, 17));
            v.put("xl", (ss[1].equals("0") ? "" : ss[1] + "kV ") + ss[2] + "km");
        } else v.put("xh", "NO SUBSTATION NEAR");
        if (pl.length >= 4 && !pl[2].isEmpty()) {
            String nm = pl[0].isEmpty() ? kindWord(pl[3]) : pl[0].toUpperCase(Locale.US);
            String d = " " + pl[2] + "km";
            v.put("xa", cut(nm, 16 - d.length()) + d);
        } else v.put("xa", "NO PLANT WITHIN 150km");
        fill(p, v);
    }

    /** The frequency line is gone (its source stopped answering): keep the line blank. */
    private static void fill(SharedPreferences p, Map<String, String> v) {
        v.put("xb", "");
    }

    private static String kindWord(String k) {
        if (k.isEmpty()) return "POWER PLANT";
        return k.toUpperCase(Locale.US) + " PLANT";
    }

    private static String cut(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n);
    }
}
