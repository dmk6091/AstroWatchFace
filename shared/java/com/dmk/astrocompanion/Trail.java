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
        boolean place = !key.equals(p.getString("trKey", "")) || now - p.getLong("trT", 0) > 7 * DAY
                || (p.getString("trFort", "").isEmpty() && now - p.getLong("trFT", 0) > 3 * 3600_000L);
        if (place) {
            try {
                String fo = fort(lat, lon);
                e.putString("trFort", fo).putLong("trFT", now);
                st += fo.isEmpty() ? "fort none" : "fort ok";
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
                    + "&current=wind_gusts_10m,wind_speed_10m,wind_direction_10m,cloud_cover,visibility"
                    + "&hourly=precipitation,cape,lifted_index,soil_moisture_0_to_7cm,precipitation_probability&past_hours=24&forecast_hours=13"
                    + "&timeformat=unixtime", lat, lon);
            JSONObject j = new JSONObject(Net.get(url));
            JSONObject cu = j.getJSONObject("current");
            Store.putD(e, "trGust", cu.optDouble("wind_gusts_10m", Double.NaN));
            Store.putD(e, "trWind", cu.optDouble("wind_speed_10m", Double.NaN));
            Store.putD(e, "trWdir", cu.optDouble("wind_direction_10m", Double.NaN));
            Store.putD(e, "trCloud", cu.optDouble("cloud_cover", Double.NaN));
            Store.putD(e, "trVis", cu.optDouble("visibility", Double.NaN));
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
            // rain chance for the next 12 hours (rain ticks on the bezel) and the soil wetness now
            JSONArray pb = h.getJSONArray("precipitation_probability"), sm = h.getJSONArray("soil_moisture_0_to_7cm");
            StringBuilder ticks = new StringBuilder();
            double soil = Double.NaN;
            int k = 0;
            for (int i = 0; i < tt.length() && k < 12; i++) {
                long t = tt.getLong(i) * 1000;
                if (t < now - 3600_000L + 1) continue;
                if (Double.isNaN(soil) && !sm.isNull(i)) soil = sm.getDouble(i);
                ticks.append(k > 0 ? "," : "").append(pb.isNull(i) ? 0 : Math.round(pb.getDouble(i)));
                k++;
            }
            e.putString("trTicks", ticks.toString());
            Store.putD(e, "trSoil", soil);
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
    /** Nearest named fortification within 60 km from Wikidata (a second source for when the map server is slow). */
    private static String fortWikidata(double lat, double lon) throws Exception {
        String q = String.format(Locale.US, "SELECT ?itemLabel ?loc WHERE { SERVICE wikibase:around { ?item wdt:P625 ?loc . "
                + "bd:serviceParam wikibase:center \"Point(%.5f %.5f)\"^^geo:wktLiteral . bd:serviceParam wikibase:radius \"60\" . } "
                + "?item wdt:P31/wdt:P279* wd:Q57821 . SERVICE wikibase:label { bd:serviceParam wikibase:language \"en\" . } } LIMIT 60",
                lon, lat);
        String url = "https://query.wikidata.org/sparql?format=json&query=" + Geo.enc(q);
        JSONArray rows = new JSONObject(Net.get(url)).getJSONObject("results").getJSONArray("bindings");
        String best = "";
        double bd = 1e9;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject r = rows.getJSONObject(i);
            String name = r.getJSONObject("itemLabel").optString("value", "");
            if (name.isEmpty() || name.matches("Q\\d+")) continue;
            String w = r.getJSONObject("loc").optString("value", "");
            int o = w.indexOf('('), c = w.indexOf(')');
            if (o < 0 || c < o) continue;
            String[] xy = w.substring(o + 1, c).trim().split("\\s+");
            if (xy.length != 2) continue;
            double lo = Double.parseDouble(xy[0]), la = Double.parseDouble(xy[1]);
            double d = Quakes.km(la, lo, lat, lon);
            if (d < bd) {
                bd = d;
                best = name.replace('|', ' ') + "|0" + String.format(Locale.US, "|%.5f|%.5f|", la, lo) + "F";
            }
        }
        return best;
    }

    private static String fort(double lat, double lon) throws Exception {
        try {
            String w = fortWikidata(lat, lon);
            if (!w.isEmpty()) return w;
        } catch (Throwable t) {
            Log.w(Store.TAG, "trail fort (wikidata): " + t);
        }
        String q = String.format(Locale.US, "[out:json][timeout:25];("
                + "nw[\"historic\"~\"^(fort|castle)$\"](around:60000,%1$.4f,%2$.4f);"
                + "node[\"natural\"=\"peak\"][\"name\"](around:40000,%1$.4f,%2$.4f););out center tags 250;", lat, lon);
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
        double aqi = Store.d(p, "aqi", Double.NaN);
        StringBuilder m = new StringBuilder();
        if (!Double.isNaN(aqi)) m.append("AQI ").append(Math.round(aqi));
        double pm = Store.d(p, "pm25", Double.NaN);
        if (!Double.isNaN(pm)) m.append(m.length() > 0 ? " \u00b7 " : "").append("PM2.5 ").append(Math.round(pm));
        java.util.List<String> aq = new java.util.ArrayList<>();
        aq.add(m.toString());
        if (!Double.isNaN(aqi)) {   // the same air quality in words (no need to tell colours apart)
            String aqWord = aqi <= 50 ? "GOOD" : aqi <= 100 ? "MODERATE" : aqi <= 150 ? "SENSITIVE" : aqi <= 200 ? "UNHEALTHY"
                    : aqi <= 300 ? "VERY BAD" : "HAZARDOUS";
            aq.add("AQI " + Math.round(aqi) + " \u00b7 " + aqWord);
        }
        v.put("tl4r", m.length() == 0 ? "" : rot(aq, 20, 'R'));
        v.put("tpm", "");
        // cloud base (spread x 125 m above ground) and fog risk from the temperature / dew point spread
        double tdb = Store.d(p, "temp", Double.NaN), ddw = Store.d(p, "dew", Double.NaN);
        if (!Double.isNaN(tdb) && !Double.isNaN(ddw)) {
            double spread = Math.max(0, tdb - ddw);
            double cc = Store.d(p, "trCloud", Double.NaN);
            String fog = "FOG " + (spread < 1.5 ? "HIGH" : spread < 3.5 ? "MED" : "LOW");
            v.put("tfog", (!Double.isNaN(cc) && cc < 15 ? "CLEAR" : "BASE " + Math.round(spread * 125 / 5.0) * 5 + "m") + " \u00b7 " + fog);
        }
        v.put("tseis", Landmarks.seismic(lat, lon));
        // heat stress: wet-bulb (Stull) and a shade WBGT estimate from temperature and humidity
        double tc = Store.d(p, "temp", Double.NaN), rh = Store.d(p, "hum", Double.NaN), feels = Store.d(p, "feels", Double.NaN);
        if (!Double.isNaN(tc) && !Double.isNaN(rh)) {
            double wb = tc * Math.atan(0.151977 * Math.sqrt(rh + 8.313659)) + Math.atan(tc + rh) - Math.atan(rh - 1.676331)
                    + 0.00391838 * Math.pow(rh, 1.5) * Math.atan(0.023101 * rh) - 4.686035;
            double wbgt = 0.7 * wb + 0.3 * tc;
            String lvl = wbgt < 24 ? "LOW" : wbgt < 28 ? "MODERATE" : wbgt < 31 ? "HIGH" : "EXTREME";
            v.put("thr1", "HEAT RISK " + lvl);
            // comfort from the apparent temperature (it already counts humidity and wind)
            double ap = Double.isNaN(feels) ? tc : feels;
            String cf = ap < 10 ? "COLD" : ap < 18 ? "COOL" : ap < 27 ? "MILD" : ap < 32 ? "WARM" : "HOT";
            v.put("thr2", (Double.isNaN(feels) ? "" : "FEELS " + Math.round(feels) + "\u00b0 \u00b7 ") + cf);
        }
        double gust = Store.d(p, "trGust", Double.NaN);
        v.put("tgust", Double.isNaN(gust) ? "" : "GUST " + Math.round(gust));
        if (loc) {
            double sa = Astro.sunAzimuth(now, lat, lon), ma = Astro.moonAzimuth(now, lat, lon);
            v.put("tsun", "SUN " + Math.round(sa) % 360 + "° " + Astro.dir8(sa));
            v.put("tmoon", "MOON " + Math.round(ma) % 360 + "° " + Astro.dir8(ma) + " · " + Math.round(lit * 100) + "%");
        }
        if (!Double.isNaN(head)) {
            v.put("thead", Math.round(head) % 360 + "° " + Astro.dir8(head));
        }
        v.put("theat", heat(Store.d(p, "temp", Double.NaN), Store.d(p, "hum", Double.NaN)));
        place(p, v, now, lat, lon);
    }

    // ------------------------------------------------------------ the place facts (Geo) laid out for the face

    private static String pad(String s, int w, char mode) {
        if (s.length() > w) s = s.substring(0, w);
        int gap = w - s.length();
        StringBuilder b = new StringBuilder();
        int left = mode == 'R' ? gap : mode == 'C' ? gap / 2 : 0;
        for (int i = 0; i < left; i++) b.append(' ');
        b.append(s);
        while (b.length() < w) b.append(' ');
        return b.toString();
    }

    /** Three slots of width w, one shown at a time by the watch (every 8 s); empty ones repeat the others. */
    private static String rot(java.util.List<String> items, int w, char mode) {
        if (items.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 3; i++) b.append(pad(items.get(i % items.size()), w, mode));
        return b.toString();
    }

    private static String[] split(String s) {
        return s.isEmpty() ? new String[0] : s.split("\\|", -1);
    }

    private static String hm(long ms) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms));
    }

    private static long clock(String hhmm, long now) {
        try {
            String[] a = hhmm.split(":");
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.setTimeInMillis(now);
            c.set(java.util.Calendar.HOUR_OF_DAY, Integer.parseInt(a[0]));
            c.set(java.util.Calendar.MINUTE, Integer.parseInt(a[1]));
            c.set(java.util.Calendar.SECOND, 0);
            return c.getTimeInMillis();
        } catch (Exception e) {
            return -1;
        }
    }

    static String ecoShort(String eco) {
        String s = eco.toUpperCase(Locale.US).replace("NORTHERN", "N").replace("SOUTHERN", "S").replace("WESTERN", "W")
                .replace("EASTERN", "E").replace("CENTRAL", "C").replace("MOIST DECIDUOUS FORESTS", "FOREST")
                .replace("DRY DECIDUOUS FORESTS", "DRY FOREST").replace("FORESTS", "FOREST").replace("SAVANNAS", "SAVANNA");
        if (s.length() > 16) {
            int cut = s.lastIndexOf(' ', 16);
            s = cut > 5 ? s.substring(0, cut) : s.substring(0, 16);
        }
        return s;
    }

    /** Home: Ravet, Pimpri-Chinchwad. */
    static final double HOME_LAT = 18.645, HOME_LON = 73.760;

    private static void place(SharedPreferences p, Map<String, String> v, long now, double lat, double lon) {
        // top strip: place name only (coordinates only when no name is known yet)
        String name = p.getString("gPlace", "").toUpperCase(Locale.US);
        if (name.length() > 12) name = name.substring(0, 12).trim();
        String co = String.format(Locale.US, "%.2f°%s %.2f°%s", Math.abs(lat), lat >= 0 ? "N" : "S", Math.abs(lon), lon >= 0 ? "E" : "W");
        v.put("tloc", name.isEmpty() ? co : name);
        // line under the place name: nearest railway station and numbered highway ("AKURDI 3 km NE · NH48 2 km W")
        StringBuilder rl = new StringBuilder();
        for (String k : new String[]{"gRail", "gHwy"}) {
            String[] t = p.getString(k, "").split("\\|", -1);
            if (t.length < 3 || t[0].isEmpty()) continue;
            if (rl.length() > 0) rl.append(" \u00b7 ");
            rl.append(t[0]).append(' ').append(t[1]).append(" km ").append(t[2]);
        }
        v.put("trl", rl.toString());
        // centre of the face: how far and in which direction home (Ravet) is
        double homeKm = Quakes.km(HOME_LAT, HOME_LON, lat, lon);
        if (homeKm < 1) v.put("tdist", "AT HOME");
        else v.put("tdist", "HOME " + (homeKm < 10 ? String.format(Locale.US, "%.1f", homeKm) : String.valueOf(Math.round(homeKm))) + " km "
                + Astro.dir8(bearing(lat, lon, HOME_LAT, HOME_LON)));
        String[] rv = split(p.getString("gRiver", ""));
        java.util.List<String> a = new java.util.ArrayList<>(), b = new java.util.ArrayList<>(), c = new java.util.ArrayList<>();
        if (rv.length == 2) {
            String r = rv[0].toUpperCase(Locale.US).replaceAll("^RIVER |^RIVER$| RIVER$| NADI$| NALA$", "").trim();
            v.put("triver", "RIVER " + (r.length() > 10 ? r.substring(0, 10) : r));
            double km = Double.parseDouble(rv[1]);
            String kms = (km < 10 ? String.format(Locale.US, "%.1f", km) : String.valueOf(Math.round(km))) + " km";
            a.add((r.length() > 9 ? r.substring(0, 9) : r) + " " + kms);
        }
        String[] pk = split(p.getString("gPeak", ""));
        if (pk.length >= 3) {
            long pe = Long.parseLong(pk[1]);
            String suf = pe > 0 ? String.format(Locale.US, "%,d", pe) + "m" : pk[2] + "km"; // height from the terrain model; distance if unavailable
            String pn = pk[0].toUpperCase(Locale.US).replaceAll("^(MOUNT|MT\\.?) ", "");
            int room = 15 - suf.length();
            a.add((pn.length() > room ? pn.substring(0, Math.max(room, 3)) : pn) + " " + suf);
        }
        String[] sea = split(p.getString("gSea", ""));
        if (sea.length == 2) a.add("SEA " + sea[0] + " km " + Astro.dir8(Double.parseDouble(sea[1])));
        v.put("ra", rot(a, 16, 'C'));
        {   // height above sea level; the "ASL" label only where it fits (under 1000 m)
            String al = v.get("alt");
            try {
                int an = Integer.parseInt(al);
                v.put("talt", an < 1000 ? an + " m ASL" : an + " m");
            } catch (Exception ex) {
                v.put("talt", "");
            }
        }
        {   // distance travelled today (phone GPS); steps stay on their own line
            String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date(now));
            String km = today.equals(p.getString("dayKey", "")) ? p.getString("dayKm", "") : "";
            double dk = Double.NaN;
            try {
                dk = Double.parseDouble(km);
            } catch (Exception ignored) {
            }
            StringBuilder ts = new StringBuilder(Double.isNaN(dk) ? "TODAY \u2013 km" : "TODAY " + (dk < 10 ? String.format(Locale.US, "%.1f", dk) : String.valueOf(Math.round(dk))) + " km");
            if (today.equals(p.getString("dayKey", "")) && p.contains("dayStops")) {   // riding time, top speed and stops, from the phone's GPS
                int rm = p.getInt("dayRide", 0), top = p.getInt("dayTop", 0), st = p.getInt("dayStops", 0);
                ts.append(" \u00b7 ").append(rm >= 60 ? (rm / 60) + "h" + String.format(Locale.US, "%02d", rm % 60) + "m" : rm + "m");
                ts.append(" \u00b7 MAX ").append(top).append(" \u00b7 ").append(st).append(st == 1 ? " STOP" : " STOPS");
            }
            v.put("tstr", ts.toString());
        }

        // noon, golden hour and day length from the sunrise and sunset already on the face
        long sr = clock(v.get("srise") == null ? "" : v.get("srise"), now), ss = clock(v.get("sset") == null ? "" : v.get("sset"), now);
        if (sr > 0 && ss > sr) {
        }
        String dl = v.get("dlen");
        if (dl != null && dl.contains("m")) {
            String[] w = dl.split(" ");
            v.put("tdl1", "DAY " + w[0].replace("m", ""));
            if (w.length > 1) {
                try {
                    int sec = Integer.parseInt(w[1].replaceAll("[^0-9]", ""));
                    String sg = w[1].startsWith("+") ? "+" : "\u2212";
                    v.put("tdl2", "");
                } catch (Exception ignored) {
                }
            }
        }
        {   // the sky in words, from the weather code
            int wc = p.getInt("wcode", -1);
            boolean isDayNow = p.getBoolean("isDay", true);
            String sky = wc < 0 ? "" : wc == 0 ? (isDayNow ? "CLEAR SKY" : "CLEAR NIGHT") : wc == 1 ? "MOSTLY CLEAR" : wc == 2 ? "PART CLOUDY"
                    : wc == 3 ? "OVERCAST" : wc <= 48 ? "FOG" : wc <= 57 ? "DRIZZLE" : wc <= 67 ? "RAIN" : wc <= 77 ? "SNOW"
                    : wc <= 82 ? "SHOWERS" : wc <= 86 ? "SNOW SHOWERS" : "THUNDERSTORM";
            v.put("tsky", sky);
            double hiT = Store.d(p, "tHi", Double.NaN), loT = Store.d(p, "tLo", Double.NaN);
            v.put("thl", Double.isNaN(hiT) || Double.isNaN(loT) ? "" : "H " + Math.round(hiT) + "\u00b0 \u00b7 L " + Math.round(loT) + "\u00b0");
        }
        {   // the rock under you, as the status bar shows it: type, age, and the map's description of the unit
            String[] rx = p.getString("gRockX", "").split("\\|", -1);
            String type = rx.length > 0 && !rx[0].isEmpty() ? rx[0] : p.getString("gRock", "");
            String age = Geo.rockAge(p.getString("gRock", ""), lat, lon);
            if (age.isEmpty() && rx.length > 2) age = rx[2];
            StringBuilder rk = new StringBuilder();
            if (!type.isEmpty()) rk.append(cut(type.toUpperCase(Locale.US), 22));
            if (!age.isEmpty()) rk.append(rk.length() > 0 ? " \u00b7 " : "").append(age);
            String desc = rx.length > 1 && !rx[1].isEmpty() ? rx[1] : Geo.rockDesc(p.getString("gRock", ""), lat, lon);
            String era = rx.length > 3 ? rx[3] : "";
            if (!era.isEmpty() && !desc.isEmpty() && !desc.toUpperCase(Locale.US).contains("ZOIC") && !desc.toUpperCase(Locale.US).contains("PRECAMB"))
                desc = era + " " + desc;
            if (!desc.isEmpty()) {
                String dn = desc.toUpperCase(Locale.US);
                int room = 50 - rk.length() - 3;
                if (room >= 8) {
                    if (dn.length() > room) {   // cut between words, not in the middle of one
                        int sp = dn.lastIndexOf(' ', room);
                        dn = sp > 8 ? dn.substring(0, sp) : dn.substring(0, room);
                    }
                    rk.append(rk.length() > 0 ? " \u00b7 " : "").append(dn);
                }
            }
            v.put("trk", rk.toString());
        }
        String eco = p.getString("gEco", "");
        if (!eco.isEmpty()) {
            String es = ecoShort(eco);
            int cut = es.length() > 10 ? es.lastIndexOf(' ', 10) : -1;
            v.put("te1", cut > 0 ? es.substring(0, cut) : es);
            v.put("te2", cut > 0 ? es.substring(cut + 1) : "");
            {   // the full ecoregion name over up to three lines, broken between words
                String[] ln = {"", "", ""};
                int li = 0;
                for (String w : eco.toUpperCase(Locale.US).split("\\s+")) {
                    if (li < 3 && !ln[li].isEmpty() && ln[li].length() + 1 + w.length() > 21) li++;
                    if (li >= 3) break;
                    ln[li] = ln[li].isEmpty() ? w : ln[li] + " " + w;
                }
                v.put("tea", cut(ln[0], 22));
                v.put("teb", cut(ln[1], 22));
                v.put("tec", cut(ln[2], 22));
            }
        }
        String[] he = split(p.getString("gHer", ""));
        if (he.length >= 3) {
            String tail = " " + he[1] + " km" + (he.length > 3 && !he[3].isEmpty() ? " " + he[3] : "");
            if ("C".equals(he[2])) {   // a cave shows by its name (without the word Caves), cut to fit the 26 characters
                String nmx = he[0].toUpperCase(Locale.US).replaceAll("\\s+(CAVES?|CAVE TEMPLES?|ROCK SHELTERS?)$", "").trim();
                c.add(cut(nmx, Math.max(4, 26 - tail.length())) + tail);
            } else c.add("HERITAGE" + tail);
        }
        String[] sa = split(p.getString("gSan", ""));
        if (sa.length >= 2) {
            String tail = " " + sa[1] + " km" + (sa.length > 2 && !sa[2].isEmpty() ? " " + sa[2] : "");
            String nmx = sa[0].toUpperCase(Locale.US).replace("WILDLIFE SANCTUARY", "WS").replace("NATIONAL PARK", "NP")
                    .replace("BIRD SANCTUARY", "BIRD S.").replace("SANCTUARY", "SANCT.").trim();
            c.add(nmx.isEmpty() ? "SANCT." + tail : cut(nmx, Math.max(4, 26 - tail.length())) + tail);
        }
        v.put("rcw", rot(c, 26, 'R'));
        v.put("tclim", p.getString("gClim", ""));

        // geology line: rock, slope, soil wetness, landslide risk
        double slope = Store.d(p, "gSlope", Double.NaN), soil = Store.d(p, "trSoil", Double.NaN), rain = Store.d(p, "trRain", 0);
        StringBuilder g = new StringBuilder();
        String rock = p.getString("gRock", "").toUpperCase(Locale.US);
        if (!Double.isNaN(slope)) g.append(g.length() > 0 ? " · " : "").append("SLOPE ").append(Math.round(slope)).append("°");
        double wet = Double.isNaN(soil) ? Double.NaN : Math.min(100, soil / 0.45 * 100);
        if (!Double.isNaN(wet)) g.append(g.length() > 0 ? " · " : "").append("SOIL ").append(Math.round(wet)).append("%");
        if (!Double.isNaN(wet) && !Double.isNaN(slope)) {
            double risk = rain / 50 + wet / 100 + (Double.isNaN(slope) ? 0 : slope / 25);
            g.append(" · SLIDE ").append(risk < 0.9 ? "LOW" : risk < 1.5 ? "MED" : "HIGH");
        }
        v.put("tgeo", g.toString());

        // terrain class and local relief (highest minus lowest ground within ~20 km) from the terrain map
        double[] grid = Geo.grid(p);
        if (grid != null) {
            double mn = 1e9, mx = -1e9;
            for (double z : grid) {
                mn = Math.min(mn, z);
                mx = Math.max(mx, z);
            }
            double relief = mx - mn, ground = Store.d(p, "ground", (mx + mn) / 2);
            String[] sea5 = split(p.getString("gSea", ""));
            boolean coast = sea5.length == 2 && Double.parseDouble(sea5[0]) < 5;
            String cls = coast ? "COAST" : relief >= 1000 ? "MOUNTAINS" : relief >= 300 ? "HILLS" : relief >= 60 ? "ROLLING"
                    : ground >= 300 ? "PLATEAU" : "PLAINS";
            v.put("tterr", cls);
            v.put("trel", "REL " + Math.round(relief / 10.0) * 10 + " m");
            String clm = p.getString("gClim", "");
            // landform with its relief, then the climate name (the short Koppen code is dropped to keep the line short)
            String cn = clm.replaceAll("\\s+[A-Za-z]{2,3}$", "");
            v.put("tlc", cls + " " + Math.round(relief / 10.0) * 10 + "m" + (cn.isEmpty() ? "" : " \u00b7 " + cn));
        }

        double dec = Math.toDegrees(Astro.subsolar(now)[0]);
        v.put("tfoot", "SUN OVER " + Math.round(Math.abs(dec)) + "°" + (dec >= 0 ? "N" : "S"));

        double ws = Store.d(p, "trWind", Double.NaN), wd = Store.d(p, "trWdir", Double.NaN), cl = Store.d(p, "trCloud", Double.NaN),
                vis = Store.d(p, "trVis", Double.NaN);
        if (!Double.isNaN(ws)) v.put("twind", Math.round(ws) + " km/h" + (Double.isNaN(wd) ? "" : " " + Astro.dir8(wd)));
        if (!Double.isNaN(cl)) v.put("tcloud", "CLOUD " + Math.round(cl) + "%");
        if (!Double.isNaN(vis)) v.put("tvis", "VIS " + (vis >= 10_000 ? Math.round(vis / 1000.0) : String.format(Locale.US, "%.1f", vis / 1000.0)) + " km");
        String hum = v.get("hum");
        if (hum != null) v.put("thum", "HUM " + hum);
        String mr = v.get("mrise"), ms = v.get("mset");
        if (mr != null) v.put("tmr", "MR " + mr);
        if (ms != null) v.put("tms", "MS " + ms);
    }
}
