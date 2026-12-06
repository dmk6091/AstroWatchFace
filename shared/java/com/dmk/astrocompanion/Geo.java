package com.dmk.astrocompanion;

import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.Calendar;
import java.util.Locale;

/**
 * Place facts for the Trail face: district and state, nearest river, highest peak, distance to the sea, ecoregion,
 * heritage site, nature reserve, climate type, rock type, slope and a small terrain grid. Everything is looked up
 * once per place (and again weekly) and kept in the preferences; each piece fails on its own.
 */
final class Geo {
    private static final long DAY = 86_400_000L;
    /** Bump to make every phone/watch look its place up again (e.g. after a fix to a lookup). */
    static final int VER = 16;
    /** Terrain grid: N x N elevations over +- SPAN degrees around the place. */
    static final int N = 10;
    static final double SPAN = 0.2;

    private Geo() {}

    // ------------------------------------------------------------ download

    static String refresh(SharedPreferences p, SharedPreferences.Editor e, double lat, double lon, long now) {
        String key = String.format(Locale.US, "%.2f,%.2f", lat, lon);
        if (key.equals(p.getString("gKey", "")) && now - p.getLong("gT", 0) < 7 * DAY && p.getInt("gVer", 0) == VER) {
            // the railway/highway lookup missed last time: try just that again every 20 minutes (the rest of the place is complete)
            if (p.getLong("gRoadT", 0) == 0 && now - p.getLong("gRoadTry", 0) > 20 * 60_000L) {
                Grid.budgetEnd = System.currentTimeMillis() + 60_000L;
                String res;
                try {
                    osmRoads(e, lat, lon);
                    e.putLong("gRoadT", now).putLong("gRoadTry", now);
                    res = "geo cached, railway/highway ok";
                } catch (Throwable t) {
                    Log.w(Store.TAG, "geo roads retry: " + t);
                    e.putLong("gRoadTry", now);
                    res = "geo cached, railway/highway retry failed (" + Grid.why(t) + ")";
                }
                Grid.budgetEnd = 0;
                e.apply();
                if (p.getLong("gRoadT", 0) > 0) savePlace(p, key, now);
                return res;
            }
            return "geo cached";
        }
        if (!key.equals(p.getString("gKey", "")) && restorePlace(p, e, key, now)) return "geo cached (saved place)";
        if (!key.equals(p.getString("gKey", ""))) {
            // a different place (a new data version only re-fetches: old values stay until new ones arrive): never keep the old place's name, river, rock... while the new ones load
            for (String k : new String[]{"gPlace", "gDist", "gPeak", "gRiver", "gHer", "gSan", "gEco", "gRock", "gRockX", "gClim",
                    "gElev", "gSlope", "gPass", "gRail", "gHwy", "gRoadT", "gRoadTry"}) e.remove(k);
        }
        Grid.budgetEnd = System.currentTimeMillis() + 75_000L;   // all map queries of this refresh share 75 s: every one has an offline fallback
        StringBuilder st = new StringBuilder();
        int ok = 0, bad = 0;
        java.util.List<String> fails = new java.util.ArrayList<>();
        boolean osm = true;
        try {
            place(e, lat, lon);
            ok++;
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo place: " + t);
            bad++;
            fails.add("place: " + Grid.why(t));
        }
        try {
            String eco = ecoregion(lat, lon);
            e.putString("gEco", eco);
            ok++;
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo eco: " + t);
            bad++;
            fails.add("ecoregion: " + Grid.why(t));
        }
        try {
            String rk = rock(e, lat, lon);
            e.putString("gRock", rk.isEmpty() ? rockOffline(lat, lon) : rk);   // the online map has gaps (none at Pune): coarse built-in table
            ok++;
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo rock: " + t);
            String ro = rockOffline(lat, lon);
            if (!ro.isEmpty()) {
                e.putString("gRock", ro);
                ok++;
            } else {
                bad++;
                fails.add("rock: " + Grid.why(t));
            }
        }
        try {
            e.putString("gClim", climate(lat, lon, now));
            ok++;
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo climate: " + t);
            bad++;
            fails.add("climate: " + Grid.why(t));
        }
        try {
            terrain(e, lat, lon);
            ok++;
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo terrain: " + t);
            bad++;
            fails.add("terrain: " + Grid.why(t));
        }
        e.apply();   // place name, ecoregion, rock, climate and terrain are on the face before the slow map lookups start
        Fetch.runStage();
        try {
            osmNature(e, lat, lon);
            ok++;
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo osm1: " + t);
            fails.add("map peak/river: " + Grid.why(t));
            try {
                // the map data is better than the Wikidata fallback: never replace values we already have
                if (p.getString("gPeak", "").isEmpty() || p.getString("gRiver", "").isEmpty()) wikiNature(e, lat, lon);
                ok++;
            } catch (Throwable t2) {
                Log.w(Store.TAG, "geo wiki1: " + t2);
                bad++;
            fails.add("peak/river: " + Grid.why(t2));
            }
            osm = false;
        }
        try {   // caves and heritage: a light query of its own
            osmCaves(e, lat, lon);
            ok++;
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo osm2: " + t);
            fails.add("map caves: " + Grid.why(t));
            if (p.getString("gHer", "").isEmpty() || !key.equals(p.getString("gKey", ""))) {
                String off = Sites.cave(lat, lon);
                if (off.isEmpty()) {
                    try {
                        wikiHeritage(e, lat, lon);
                    } catch (Throwable t2) {
                        Log.w(Store.TAG, "geo wiki2: " + t2);
                    }
                } else e.putString("gHer", off);
            }
            bad++;
            osm = false;
        }
        try {   // nearest railway station and numbered highway: light queries of their own, with their own time
            Grid.budgetEnd = System.currentTimeMillis() + 45_000L;
            osmRoads(e, lat, lon);
            e.putLong("gRoadT", now).putLong("gRoadTry", now);
            ok++;
        } catch (Throwable t) {
            e.putLong("gRoadTry", now);
            Log.w(Store.TAG, "geo osm4: " + t);
            fails.add("map railway/highway: " + Grid.why(t));
            bad++;
            osm = false;
        }
        Grid.budgetEnd = System.currentTimeMillis() + 45_000L;
        try {   // sanctuaries: separate, so a slow one cannot block the caves
            osmSanct(e, lat, lon);
            ok++;
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo osm3: " + t);
            fails.add("map sanctuary: " + Grid.why(t));
            if (p.getString("gSan", "").isEmpty() || !key.equals(p.getString("gKey", ""))) e.putString("gSan", Sites.sanctuary(lat, lon));
            bad++;
            osm = false;
        }
        e.apply();
        Fetch.runStage();
        Grid.budgetEnd = System.currentTimeMillis() + 30_000L;   // the pass gets its own 30 s
        try {
            osmPass(e, lat, lon);
            st.append("pass ok, ");
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo pass: " + t);
            st.append("pass: offline list (").append(Grid.why(t)).append("), ");
        }
        Grid.budgetEnd = 0;
        e.putString("gSea", sea(lat, lon));
        // remember the place only when most of it arrived, so a bad connection retries next time
        // the map server (Overpass) is the flaky part: when it failed, look again in 3 hours instead of waiting a week
        if (ok >= 5) e.putInt("gVer", VER).putString("gKey", key).putLong("gT", osm ? now : now - 7 * DAY + 180 * 60_000L);
        if (ok >= 5) {
            // the place data is complete; a slow map server only means a stored or built-in list answered for some parts
            st.append("geo ok");
            if (!fails.isEmpty()) {
                java.util.List<String> names = new java.util.ArrayList<>();
                for (String x : fails) names.add(x.replaceFirst("^map ", "").replaceFirst(":.*$", ""));
                st.append(" (map server slow: stored or built-in list used for ").append(String.join(", ", names)).append(")");
            }
        } else {
            st.append("geo ").append(ok).append("/").append(ok + bad);
            if (!fails.isEmpty()) st.append(" (").append(String.join("; ", fails)).append(")");
        }
        e.apply();
        if (ok >= 5) savePlace(p, key, now);
        return st.toString();
    }

    // ------------------------------------------------------------ saved places

    private static final String[] PLACE_KEYS = {"gPlace", "gDist", "gPeak", "gRiver", "gHer", "gSan", "gEco", "gRock", "gRockX", "gClim",
            "gElev", "gSlope", "gPass", "gSea", "gRail", "gHwy"};

    /** Remembers the complete place data of up to 16 places (home, work, usual delivery areas), newest first. */
    private static void savePlace(SharedPreferences p, String key, long now) {
        try {
            org.json.JSONArray old = new org.json.JSONArray(p.getString("gCache", "[]"));
            org.json.JSONArray out = new org.json.JSONArray();
            org.json.JSONObject me = new org.json.JSONObject().put("k", key).put("t", now);
            for (String k : PLACE_KEYS) {
                Object o = p.getAll().get(k);
                if (o != null) me.put(k, o instanceof Double || o instanceof Float ? ((Number) o).doubleValue() : o.toString());
            }
            out.put(me);
            for (int i = 0; i < old.length() && out.length() < 16; i++) {
                if (!key.equals(old.getJSONObject(i).optString("k"))) out.put(old.getJSONObject(i));
            }
            p.edit().putString("gCache", out.toString()).apply();
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo save place: " + t);
        }
    }

    /** A place seen in the last 7 days is restored at once instead of asking the slow map server again. */
    private static boolean restorePlace(SharedPreferences p, SharedPreferences.Editor e, String key, long now) {
        try {
            org.json.JSONArray a = new org.json.JSONArray(p.getString("gCache", "[]"));
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                if (!key.equals(o.optString("k")) || now - o.optLong("t", 0) > 7 * DAY || o.optLong("t", 0) > now) continue;
                for (String k : PLACE_KEYS) {
                    if (!o.has(k)) e.remove(k);
                    else if (o.get(k) instanceof Number && k.equals("gSlope")) Store.putD(e, k, o.getDouble(k));
                    else if (o.get(k) instanceof Number) Store.putD(e, k, o.getDouble(k));
                    else e.putString(k, o.getString(k));
                }
                if (o.has("gRail")) e.putLong("gRoadT", o.getLong("t")); else e.remove("gRoadT");
                e.remove("gRoadTry");
                e.putInt("gVer", VER).putString("gKey", key).putLong("gT", o.getLong("t")).apply();
                return true;
            }
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo restore place: " + t);
        }
        return false;
    }

    private static final String[][] STATES = {{"IN-MH", "MH"}, {"IN-GJ", "GJ"}, {"IN-KA", "KA"}, {"IN-GA", "GA"}, {"IN-KL", "KL"},
            {"IN-TN", "TN"}, {"IN-AP", "AP"}, {"IN-TG", "TG"}, {"IN-OR", "OD"}, {"IN-OD", "OD"}, {"IN-WB", "WB"}, {"IN-MP", "MP"},
            {"IN-RJ", "RJ"}, {"IN-UP", "UP"}, {"IN-BR", "BR"}, {"IN-JH", "JH"}, {"IN-CT", "CG"}, {"IN-HR", "HR"}, {"IN-PB", "PB"},
            {"IN-HP", "HP"}, {"IN-UT", "UK"}, {"IN-DL", "DL"}, {"IN-JK", "JK"}, {"IN-LA", "LA"}, {"IN-AS", "AS"}, {"IN-SK", "SK"},
            {"IN-MN", "MN"}, {"IN-ML", "ML"}, {"IN-MZ", "MZ"}, {"IN-NL", "NL"}, {"IN-TR", "TR"}, {"IN-AR", "AR"}};

    /** Place name, district and state from OpenStreetMap's reverse geocoder. */
    private static void place(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        String url = String.format(Locale.US, "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.5f&lon=%.5f"
                + "&zoom=14&accept-language=en", lat, lon);
        JSONObject a = new JSONObject(Net.get(url)).getJSONObject("address");
        String name = first(a, "suburb", "village", "town", "city_district", "neighbourhood", "city", "hamlet");
        String dist = first(a, "state_district", "county", "city");
        dist = dist.replaceAll("(?i)\\s+(district|division)$", "");
        String iso = a.optString("ISO3166-2-lvl4", "");
        String st = "";
        for (String[] s : STATES) if (s[0].equals(iso)) st = s[1];
        if (st.isEmpty()) st = iso.contains("-") ? iso.substring(iso.indexOf('-') + 1) : a.optString("country_code", "").toUpperCase(Locale.US);
        e.putString("gPlace", name).putString("gDist", dist + "|" + st);
    }

    private static String first(JSONObject a, String... keys) {
        for (String k : keys) {
            String s = a.optString(k, "");
            if (!s.isEmpty()) return s;
        }
        return "";
    }

    private static double[] center(JSONObject o) {
        double la = o.optDouble("lat", Double.NaN), lo = o.optDouble("lon", Double.NaN);
        JSONObject c = o.optJSONObject("center");
        if (c != null) {
            la = c.optDouble("lat", la);
            lo = c.optDouble("lon", lo);
        }
        return new double[]{la, lo};
    }

    private static String nm(JSONObject tg) {
        return tg.optString("name:en", tg.optString("name", "")).replace('|', ' ');
    }


    /** Wikidata rows (name, lat, lon, elevation) of a class within radius km. */
    private static java.util.List<double[]> wd(String cls, int km, double lat, double lon, java.util.List<String> names) throws Exception {
        String q = String.format(Locale.US, "SELECT ?itemLabel ?loc ?ele WHERE { SERVICE wikibase:around { ?item wdt:P625 ?loc . "
                + "bd:serviceParam wikibase:center \"Point(%.5f %.5f)\"^^geo:wktLiteral . bd:serviceParam wikibase:radius \"%d\" . } "
                + "?item wdt:P31/wdt:P279* wd:%s . OPTIONAL { ?item wdt:P2044 ?ele . } "
                + "SERVICE wikibase:label { bd:serviceParam wikibase:language \"en\" . } } LIMIT 150", lon, lat, km, cls);
        JSONArray rows = new JSONObject(Net.get("https://query.wikidata.org/sparql?format=json&query=" + Geo.enc(q)))
                .getJSONObject("results").getJSONArray("bindings");
        java.util.List<double[]> out = new java.util.ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject r = rows.getJSONObject(i);
            String name = r.getJSONObject("itemLabel").optString("value", "").replace('|', ' ');
            if (name.isEmpty() || name.matches("Q\\d+")) continue;
            String w = r.getJSONObject("loc").optString("value", "");
            int o = w.indexOf('('), c = w.indexOf(')');
            if (o < 0 || c < o) continue;
            String[] xy = w.substring(o + 1, c).trim().split("\\s+");
            if (xy.length != 2) continue;
            double la = Double.parseDouble(xy[1]), lo = Double.parseDouble(xy[0]);
            double ele = r.has("ele") ? Double.parseDouble(r.getJSONObject("ele").optString("value", "0")) : 0;
            out.add(new double[]{la, lo, ele, Quakes.km(la, lo, lat, lon)});
            names.add(name);
        }
        return out;
    }



    /** Nearest named mountain pass / ghat within 80 km from OpenStreetMap, stored as "NAME|km|lat|lon". */
    private static void osmPass(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        String q = String.format(Locale.US, "[out:json][timeout:40];(node[\"mountain_pass\"=\"yes\"][\"name\"](around:80000,%1$.4f,%2$.4f);"
                + "node[\"natural\"=\"saddle\"][\"name\"~\"Ghat|Ghaat|Pass|Gap| La$\",i](around:80000,%1$.4f,%2$.4f););out 150;", lat, lon);
        JSONArray els = new JSONObject(Grid.overpass(q)).getJSONArray("elements");
        String best = "";
        double bd = 1e9;
        for (int i = 0; i < els.length(); i++) {
            JSONObject o = els.getJSONObject(i);
            JSONObject tg = o.optJSONObject("tags");
            if (tg == null || !o.has("lat")) continue;
            String nm = tg.optString("name:en", tg.optString("name", "")).trim().toUpperCase(Locale.US);
            if (nm.isEmpty() || nm.length() > 26) continue;
            double d = Quakes.km(o.getDouble("lat"), o.getDouble("lon"), lat, lon);
            if (d < bd) {
                bd = d;
                best = nm + "|" + Math.round(d) + String.format(Locale.US, "|%.5f|%.5f", o.getDouble("lat"), o.getDouble("lon"));
            }
        }
        e.putString("gPass", best);
    }

    /** Replace a peak's (unreliable) tagged elevation with the terrain model's height at its position. */
    private static String peakDem(String peak) {
        String[] f = peak.split("\\|", -1);
        if (f.length < 5) return peak;
        try {
            String url = "https://api.open-meteo.com/v1/elevation?latitude=" + f[3] + "&longitude=" + f[4];
            double z = new JSONObject(Net.get(url)).getJSONArray("elevation").getDouble(0);
            f[1] = String.valueOf(Math.round(z));
            return String.join("|", f);
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo peak dem: " + t);
            f[1] = "0";
            return String.join("|", f);
        }
    }

    /** Fallback for river and peak when the map server is down. */
    private static void wikiNature(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        String river = "", peak = "";
        java.util.List<String> n = new java.util.ArrayList<>();
        java.util.List<double[]> r = wd("Q8502", 30, lat, lon, n);
        double pd = 1e9;
        for (int i = 0; i < r.size(); i++) {
            double[] v = r.get(i);
            if (v[3] >= pd) continue;
            pd = v[3];
            peak = n.get(i) + "|" + Math.round(v[2] >= 20 && v[2] <= 8900 ? v[2] : 0) + "|" + Math.round(v[3])
                    + String.format(Locale.US, "|%.5f|%.5f", v[0], v[1]);
        }
        try {
            n = new java.util.ArrayList<>();
            r = wd("Q4022", 20, lat, lon, n);
            double rd = 1e9;
            for (int i = 0; i < r.size(); i++) {
                if (r.get(i)[3] < rd) {
                    rd = r.get(i)[3];
                    river = n.get(i) + "|" + String.format(Locale.US, "%.1f", rd);
                }
            }
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo wiki river: " + t);
        }
        e.putString("gRiver", river).putString("gPeak", peakDem(peak));
    }

    /** Fallback for cave and sanctuary when the map server is down. */
    private static void wikiHeritage(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        String her = "", san = "";
        java.util.List<String> n = new java.util.ArrayList<>();
        java.util.List<double[]> r = wd("Q35509", 40, lat, lon, n);
        double hd = 1e9;
        for (int i = 0; i < r.size(); i++) {
            if (r.get(i)[3] < hd) {
                hd = r.get(i)[3];
                her = n.get(i) + "|" + Math.round(hd) + "|C|" + Astro.dir8(Trail.bearing(lat, lon, r.get(i)[0], r.get(i)[1]));
            }
        }
        try {
            n = new java.util.ArrayList<>();
            r = wd("Q473972", 60, lat, lon, n);
            double sd = 1e9;
            for (int i = 0; i < r.size(); i++) {
                if (r.get(i)[3] < sd) {
                    sd = r.get(i)[3];
                    san = n.get(i) + "|" + Math.round(sd) + "|" + Astro.dir8(Trail.bearing(lat, lon, r.get(i)[0], r.get(i)[1]));
                }
            }
        } catch (Throwable t) {
            Log.w(Store.TAG, "geo wiki san: " + t);
        }
        e.putString("gHer", her).putString("gSan", san);
    }

    /** Nearest named river and the highest named peak. */
    private static void osmNature(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        String q = String.format(Locale.US, "[out:json][timeout:25];("
                + "way[\"waterway\"~\"^(river|stream)$\"][\"name\"](around:15000,%1$.4f,%2$.4f);"
                + "node[\"natural\"=\"peak\"][\"name\"](around:30000,%1$.4f,%2$.4f););out center tags 250;", lat, lon);
        JSONArray els = new JSONObject(Grid.overpass(q)).getJSONArray("elements");
        String river = "";
        double rd = 1e9;
        java.util.List<double[]> pks = new java.util.ArrayList<>();
        java.util.List<String> pn = new java.util.ArrayList<>();
        for (int i = 0; i < els.length(); i++) {
            JSONObject o = els.getJSONObject(i);
            JSONObject tg = o.optJSONObject("tags");
            if (tg == null || nm(tg).isEmpty()) continue;
            double[] c = center(o);
            if (Double.isNaN(c[0]) || Double.isNaN(c[1])) continue;
            if (tg.has("waterway")) {
                double d = Quakes.km(c[0], c[1], lat, lon);
                // a river's centre point can be far from its bank: favour the big ones (rivers over streams)
                if ("stream".equals(tg.optString("waterway"))) d += 3;
                if (d < rd) {
                    rd = d;
                    river = nm(tg) + "|" + String.format(Locale.US, "%.1f", Math.max(0, rd - ("stream".equals(tg.optString("waterway")) ? 3 : 0)));
                }
            } else {
                double ele = 0;
                try {
                    ele = Double.parseDouble(tg.optString("ele", "0").replaceAll("[^0-9.]", ""));
                } catch (Exception ex) {
                    // no usable elevation: still a peak
                }
                pks.add(new double[]{ele, c[0], c[1], Quakes.km(c[0], c[1], lat, lon)});
                pn.add(nm(tg));
            }
        }
        // the nearest named peak (elevation shown only when it is believable)
        String peak = "";
        double pd = 1e9;
        for (int i = 0; i < pks.size(); i++) {
            double[] v = pks.get(i);
            if (v[3] >= pd) continue;
            pd = v[3];
            peak = pn.get(i) + "|" + Math.round(v[0] > 0 && v[0] <= 8900 ? v[0] : 0) + "|" + Math.round(v[3])
                    + String.format(Locale.US, "|%.5f|%.5f", v[1], v[2]);
        }
        e.putString("gRiver", river).putString("gPeak", peakDem(peak));
    }

    /** Nearest cave from the map; if none is mapped nearby, the Wikidata list, then the built-in list. Stray map tags
     *  (a mall tagged as a monument) are not trusted as heritage: only archaeological sites and ruins count. */
    private static void osmCaves(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        String q = String.format(Locale.US, "[out:json][timeout:25];("
                + "nwr[\"natural\"=\"cave_entrance\"][\"name\"](around:40000,%1$.4f,%2$.4f);"
                + "nwr[\"historic\"~\"^(archaeological_site|ruins)$\"][\"name\"](around:30000,%1$.4f,%2$.4f););out center tags 150;", lat, lon);
        JSONArray els = new JSONObject(Grid.overpass(q)).getJSONArray("elements");
        String cave = "", her = "";
        double cd = 1e9, hd = 1e9;
        for (int i = 0; i < els.length(); i++) {
            JSONObject o = els.getJSONObject(i);
            JSONObject tg = o.optJSONObject("tags");
            if (tg == null || nm(tg).isEmpty()) continue;
            double[] c = center(o);
            if (Double.isNaN(c[0]) || Double.isNaN(c[1])) continue;
            double d = Quakes.km(c[0], c[1], lat, lon);
            if ("cave_entrance".equals(tg.optString("natural"))) {
                if (d < cd) {
                    cd = d;
                    cave = nm(tg) + "|" + Math.round(d) + "|C|" + Astro.dir8(Trail.bearing(lat, lon, c[0], c[1]));
                }
            } else if (d < hd) {
                hd = d;
                her = nm(tg) + "|" + Math.round(d) + "|H|" + Astro.dir8(Trail.bearing(lat, lon, c[0], c[1]));
            }
        }
        if (cave.isEmpty()) {
            try {
                cave = wikiCave(lat, lon);
            } catch (Throwable t) {
                Log.w(Store.TAG, "geo wiki cave: " + t);
            }
        }
        if (cave.isEmpty()) cave = Sites.cave(lat, lon);
        e.putString("gHer", cave.isEmpty() ? her : cave);   // a cave always beats a ruin
    }

    private static String wikiCave(double lat, double lon) throws Exception {
        java.util.List<String> n = new java.util.ArrayList<>();
        java.util.List<double[]> r = wd("Q35509", 40, lat, lon, n);
        double hd = 1e9;
        String her = "";
        for (int i = 0; i < r.size(); i++) {
            if (r.get(i)[3] < hd) {
                hd = r.get(i)[3];
                her = n.get(i) + "|" + Math.round(hd) + "|C|" + Astro.dir8(Trail.bearing(lat, lon, r.get(i)[0], r.get(i)[1]));
            }
        }
        return her;
    }

    /** Nearest railway station (15 km) and numbered highway (12 km): stored as "NAME|km|DIR". */
    private static void osmRoads(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        String rail = "", hwyN = "", hwyS = "";   // national highway / expressway first, a state highway only when there is none
        double rd = 1e9, hdN = 1e9, hdS = 1e9;
        // 1) stations: plain points, a very light query
        String q1 = String.format(Locale.US, "[out:json][timeout:20];node[\"railway\"~\"^(station|halt)$\"][\"name\"](around:15000,%1$.4f,%2$.4f);out 80;", lat, lon);
        JSONArray st = new JSONObject(Grid.overpass(q1)).getJSONArray("elements");
        for (int i = 0; i < st.length(); i++) {
            JSONObject o = st.getJSONObject(i);
            JSONObject tg = o.optJSONObject("tags");
            if (tg == null || nm(tg).isEmpty()) continue;
            double la = o.optDouble("lat", Double.NaN), lo = o.optDouble("lon", Double.NaN);
            if (Double.isNaN(la) || Double.isNaN(lo)) continue;
            double d = Quakes.km(la, lo, lat, lon);
            if (d < rd) {
                rd = d;
                String n = nm(tg).toUpperCase(Locale.US).replaceAll("(?i)\\s+(RAILWAY STATION|RAILWAY|STATION|JUNCTION|JN\\.?|ROAD)$", "").trim();
                if (n.length() > 12) {
                    int cut = n.lastIndexOf(' ', 12);
                    n = cut > 4 ? n.substring(0, cut) : n.substring(0, 12);
                }
                rail = n + "|" + dist(d) + "|" + Astro.dir8(Trail.bearing(lat, lon, la, lo));
            }
        }
        e.putString("gRail", rail);   // kept even when the highway query below fails
        // 2) numbered highways: lines with their points
        String q2 = String.format(Locale.US, "[out:json][timeout:25];way[\"highway\"~\"^(motorway|trunk|primary|secondary)$\"]"
                + "[\"ref\"~\"^(NH|SH|MSH|MH ?SH|E)[ -]?[0-9]\"](around:10000,%1$.4f,%2$.4f);out tags geom 200;", lat, lon);
        JSONArray ws = new JSONObject(Grid.overpass(q2)).getJSONArray("elements");
        for (int i = 0; i < ws.length(); i++) {
            JSONObject o = ws.getJSONObject(i);
            JSONObject tg = o.optJSONObject("tags");
            if (tg == null) continue;
            String ref = refOf(tg.optString("ref", ""));
            JSONArray g = o.optJSONArray("geometry");
            if (ref.isEmpty() || g == null) continue;
            boolean nat = ref.startsWith("NH") || ref.startsWith("E");
            for (int k = 0; k < g.length(); k++) {
                JSONObject pt = g.optJSONObject(k);
                if (pt == null) continue;
                double d = Quakes.km(pt.optDouble("lat"), pt.optDouble("lon"), lat, lon);
                String val = ref + "|" + dist(d) + "|" + Astro.dir8(Trail.bearing(lat, lon, pt.optDouble("lat"), pt.optDouble("lon")));
                if (nat && d < hdN) {
                    hdN = d;
                    hwyN = val;
                } else if (!nat && d < hdS) {
                    hdS = d;
                    hwyS = val;
                }
            }
        }
        e.putString("gHwy", hwyN.isEmpty() ? hwyS : hwyN);
    }

    /** "NH 48;AH 47" -> "NH48" (a national highway wins), "MSH 4" -> "MSH4". */
    private static String refOf(String raw) {
        String best = "";
        for (String r : raw.split(";")) {
            String c = r.replaceAll("[\\s-]", "").toUpperCase(Locale.US).replaceFirst("^MH(?=SH)", "");
            if (!c.matches("(NH|SH|MSH|E)[0-9]+.*")) continue;
            if (best.isEmpty() || c.startsWith("NH") || (c.startsWith("E") && !best.startsWith("NH"))) best = c;
        }
        return best;
    }

    private static String dist(double km) {
        return km < 3 ? String.format(Locale.US, "%.1f", km) : String.valueOf(Math.round(km));
    }

    /** Nearest protected area (the middle of it, so only a centre point is asked for). */
    private static void osmSanct(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        String q = String.format(Locale.US, "[out:json][timeout:30];("
                + "nwr[\"boundary\"=\"protected_area\"][\"name\"](around:60000,%1$.4f,%2$.4f);"
                + "nwr[\"leisure\"=\"nature_reserve\"][\"name\"](around:60000,%1$.4f,%2$.4f););out center tags 120;", lat, lon);
        JSONArray els = new JSONObject(Grid.overpass(q)).getJSONArray("elements");
        String san = "";
        double sd = 1e9;
        for (int i = 0; i < els.length(); i++) {
            JSONObject o = els.getJSONObject(i);
            JSONObject tg = o.optJSONObject("tags");
            if (tg == null || nm(tg).isEmpty()) continue;
            double[] c = center(o);
            if (Double.isNaN(c[0]) || Double.isNaN(c[1])) continue;
            double d = Quakes.km(c[0], c[1], lat, lon);
            if (d < sd) {
                sd = d;
                san = nm(tg) + "|" + Math.round(d) + "|" + Astro.dir8(Trail.bearing(lat, lon, c[0], c[1]));
            }
        }
        if (san.isEmpty()) san = Sites.sanctuary(lat, lon);
        e.putString("gSan", san);
    }

    /** Ecoregion name (RESOLVE Ecoregions 2017, WWF). */
    private static String ecoregion(double lat, double lon) {
        // the online lookup answered "Narmada Valley" for Pune, so the built-in table is used instead
        return ecoOffline(lat, lon);
    }

    // approximate WWF ecoregions of India: name, then lat,lon sample points; the nearest point wins (no network needed)
    private static final Object[][] ECO = {
        {"Northern Western Ghats moist deciduous forests", 19.5, 73.4, 18.0, 73.6, 16.8, 73.9, 20.3, 73.7},
        {"South Western Ghats moist deciduous forests", 14.5, 74.6, 12.5, 75.5, 11.5, 76.3},
        {"South Western Ghats montane rain forests", 10.2, 77.1, 9.0, 77.3, 11.4, 76.6},
        {"Malabar Coast moist forests", 14.0, 74.7, 12.0, 75.2, 10.0, 76.4, 8.6, 76.8},
        {"North Western Ghats montane rain forests", 17.5, 73.7, 15.6, 74.2},
        {"Deccan thorn scrub forests", 17.3, 76.8, 18.2, 75.0, 15.5, 77.0, 13.5, 77.8},
        {"Central Deccan Plateau dry deciduous forests", 20.0, 78.0, 18.5, 79.4, 21.5, 76.5},
        {"Khathiar-Gir dry deciduous forests", 22.5, 71.5, 21.0, 71.0},
        {"Kathiawar-Gir dry deciduous forests", 21.5, 70.8},
        {"Narmada Valley dry deciduous forests", 22.3, 75.5, 22.0, 77.5},
        {"Northern dry deciduous forests", 23.0, 82.0, 21.2, 83.0, 22.0, 79.5},
        {"Eastern highlands moist deciduous forests", 20.5, 84.0, 19.5, 82.0, 21.5, 86.0},
        {"Chhota-Nagpur dry deciduous forests", 23.5, 85.3, 23.0, 86.5},
        {"Orissa semi-evergreen rain forests", 20.0, 84.5, 19.2, 83.5},
        {"Godavari-Krishna mangroves", 16.5, 82.0, 15.9, 80.8},
        {"Eastern Deccan Plateau moist forests", 17.5, 80.5, 18.5, 81.5},
        {"Mysore plateau dry deciduous forests", 12.5, 77.0, 13.0, 78.5},
        {"Southern Deccan Plateau dry deciduous forests", 14.5, 76.0, 12.0, 78.0},
        {"Deccan thorn scrub / Tamil dry forests", 10.5, 78.5, 9.5, 78.2},
        {"Coromandel Coast dry evergreen forests", 11.5, 79.8, 13.0, 80.2},
        {"Carnatic dry evergreen forests", 11.9, 79.6},
        {"Sundarbans mangroves", 21.9, 89.0},
        {"Lower Gangetic Plains moist deciduous forests", 24.5, 87.5, 25.5, 85.0, 23.5, 88.0},
        {"Upper Gangetic Plains moist deciduous forests", 26.8, 80.9, 27.5, 79.0, 26.0, 83.0},
        {"Terai-Duar savanna and grasslands", 27.0, 84.0, 26.8, 88.0, 28.5, 80.5},
        {"Rajputana dry forests", 25.5, 74.5, 24.0, 72.5},
        {"Northwestern thorn scrub forests", 28.0, 76.0, 27.0, 73.5, 30.5, 74.5},
        {"Thar desert", 27.0, 71.0, 26.0, 71.8},
        {"Kutch desert", 23.8, 69.8},
        {"Rann of Kutch seasonal salt marsh", 23.9, 70.5},
        {"Western Himalayan subalpine conifer forests", 31.5, 78.0, 30.5, 79.0},
        {"Western Himalayan broadleaf forests", 31.0, 77.0, 32.0, 76.5, 30.2, 80.0},
        {"Himalayan subtropical pine forests", 31.0, 77.5, 33.0, 75.0},
        {"Eastern Himalayan broadleaf forests", 27.5, 88.5, 27.2, 92.0},
        {"Brahmaputra Valley semi-evergreen forests", 26.3, 92.5, 27.0, 94.5},
        {"Meghalaya subtropical forests", 25.5, 91.5},
        {"Mizoram-Manipur-Kachin rain forests", 24.0, 93.5, 23.5, 92.8},
        {"Kashmir Valley / Ladakh steppe", 34.0, 77.0, 33.0, 78.0, 34.2, 74.8},
        {"Andaman Islands rain forests", 11.8, 92.8},
        {"Lakshadweep and Malabar islands", 10.5, 72.6}
    };

    private static String ecoOffline(double lat, double lon) {
        if (lat < 6 || lat > 37 || lon < 67 || lon > 98) return "";
        String best = "";
        double bd = 1e9;
        for (Object[] r : ECO) {
            for (int i = 1; i + 1 < r.length; i += 2) {
                double d = Quakes.km(((Number) r[i]).doubleValue(), ((Number) r[i + 1]).doubleValue(), lat, lon);
                if (d < bd) {
                    bd = d;
                    best = (String) r[0];
                }
            }
        }
        return bd > 600 ? "" : best;
    }

    private static String ecoOnline(double lat, double lon) throws Exception {
        String here = ecoAt(lat, lon);
        if (here.isEmpty()) return "";
        // sanity check: a point far away must NOT give the same answer, otherwise the server ignored the location
        String far = ecoAt(lat > 0 ? lat - 9 : lat + 9, lon > 0 ? lon - 9 : lon + 9);
        return here.equals(far) ? "" : here;
    }

    private static String ecoAt(double lat, double lon) throws Exception {
        String geom = java.net.URLEncoder.encode(String.format(Locale.US,
                "{\"x\":%.5f,\"y\":%.5f,\"spatialReference\":{\"wkid\":4326}}", lon, lat), "UTF-8");
        String url = "https://services.arcgis.com/P3ePLMYs2RVChkJx/ArcGIS/rest/services/Resolve_Ecoregions/FeatureServer/0/query"
                + "?where=1%3D1&geometry=" + geom + "&geometryType=esriGeometryPoint&inSR=4326"
                + "&spatialRel=esriSpatialRelIntersects&outFields=ECO_NAME&returnGeometry=false&resultRecordCount=1&f=json";
        JSONObject o = new JSONObject(Net.get(url));
        if (o.has("error")) throw new Exception("ecoregion server error");
        JSONArray f = o.getJSONArray("features");
        return f.length() == 0 ? "" : f.getJSONObject(0).getJSONObject("attributes").optString("ECO_NAME", "");
    }

    /** Main rock type at the place (Macrostrat geologic map). */
    private static String rock(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        String url = String.format(Locale.US, "https://macrostrat.org/api/v2/mobile/map_query?lat=%.5f&lng=%.5f&z=11", lat, lon);
        JSONObject d = new JSONObject(Net.get(url)).getJSONObject("success").getJSONObject("data");
        JSONArray m = d.optJSONArray("mapData");
        if (m == null || m.length() == 0) {   // second source: the unit map at medium scale
            try {
                JSONArray u = new JSONObject(Net.get(String.format(Locale.US,
                        "https://macrostrat.org/api/v2/geologic_units/map?lat=%.5f&lng=%.5f&scale=medium&response=long", lat, lon)))
                        .getJSONObject("success").getJSONArray("data");
                if (u.length() > 0) m = u;
            } catch (Throwable t) {
                Log.w(Store.TAG, "geo rock 2: " + t);
            }
        }
        if (m == null || m.length() == 0) return "";
        JSONObject o = m.getJSONObject(0);
        String full = o.optString("lith", "").trim();
        String s = full;
        if (s.isEmpty()) s = o.optString("name", "");
        // the rock type as the map names it ("Flood basalt"), the unit's description and its age range, like the status bar
        String lith = full.split("[,;]")[0].trim();
        String name = o.optString("name", "").trim();
        double ta = o.optDouble("t_age", Double.NaN), ba = o.optDouble("b_age", Double.NaN);
        String age = Double.isNaN(ta) || Double.isNaN(ba) ? "" : ageRange(ta, ba);
        e.putString("gRockX", lith + "|" + name + "|" + age + "|" + (Double.isNaN(ta) || Double.isNaN(ba) ? "" : era(ta, ba)));
        s = s.split("[,;]")[0].trim().toLowerCase(Locale.US);
        s = s.replaceAll("\\b(and|with|\\bor)\\b.*", "").trim();
        return s;
    }

    /** The era (or eras) a unit spans, from its youngest and oldest age in Ma. */
    static String era(double young, double old) {
        String a = young < 66 ? "CENOZOIC" : young < 252 ? "MESOZOIC" : young < 541 ? "PALEOZOIC" : "PRECAMBRIAN";
        String b = old < 66 ? "CENOZOIC" : old < 252 ? "MESOZOIC" : old < 541 ? "PALEOZOIC" : "PRECAMBRIAN";
        return a.equals(b) ? a : b + "-" + a;
    }

    /** "23-145 Ma" from the youngest and oldest age of the unit; billions as "Ga". */
    private static String ageRange(double young, double old) {
        if (old >= 1000) return String.format(Locale.US, "%.1f\u2013%.1f Ga", young / 1000, old / 1000);
        if (young < 1 && old < 1) return "<1 Ma";
        return Math.round(young) + "\u2013" + Math.round(old) + " Ma";
    }

    /** Coarse built-in rock type by nearest sample town (within 150 km), for where the online geology map has no data. Approximate. */
    private static final Object[][] ROCK = {
            {18.5, 73.8, "BASALT"}, {19.1, 72.9, "BASALT"}, {20.0, 73.8, "BASALT"}, {21.1, 79.1, "BASALT"}, {19.9, 75.3, "BASALT"},
            {16.7, 74.2, "BASALT"}, {17.0, 73.3, "LATERITE"}, {15.4, 74.0, "LATERITE"}, {15.9, 74.5, "BASALT"}, {13.0, 77.6, "GNEISS"},
            {12.3, 76.6, "GNEISS"}, {17.4, 78.5, "GRANITE"}, {13.1, 80.3, "ALLUVIUM"}, {9.9, 78.1, "GNEISS"}, {10.0, 76.3, "LATERITE"},
            {13.6, 79.4, "QUARTZITE"}, {17.7, 83.3, "GNEISS"}, {20.3, 85.8, "LATERITE"}, {22.6, 88.4, "ALLUVIUM"}, {23.3, 85.3, "GNEISS"},
            {21.2, 81.6, "LIMESTONE"}, {23.3, 77.4, "SANDSTONE"}, {22.7, 75.9, "BASALT"}, {23.2, 79.9, "GRANITE"}, {28.6, 77.2, "ALLUVIUM"},
            {26.8, 80.9, "ALLUVIUM"}, {25.6, 85.1, "ALLUVIUM"}, {26.9, 75.8, "QUARTZITE"}, {26.3, 73.0, "SANDSTONE"}, {27.0, 71.0, "SANDSTONE"},
            {24.6, 73.7, "SCHIST"}, {23.0, 72.6, "ALLUVIUM"}, {22.3, 70.8, "BASALT"}, {23.2, 69.7, "LIMESTONE"}, {30.7, 76.8, "ALLUVIUM"},
            {31.1, 77.2, "SLATE"}, {30.3, 78.0, "SANDSTONE"}, {34.2, 77.6, "GRANITE"}, {34.1, 74.8, "LIMESTONE"}, {27.0, 88.3, "GNEISS"},
            {26.1, 91.7, "GNEISS"}, {25.6, 91.9, "GNEISS"}, {8.1, 77.5, "GNEISS"}, {15.3, 75.1, "SCHIST"}, {16.5, 80.6, "ALLUVIUM"}};

    /** Rough age of the common bedrock types, only where it is well known; "" otherwise. */
    static String rockAge(String rock, double lat, double lon) {
        String r = rock == null ? "" : rock.toUpperCase(java.util.Locale.US);
        if (r.contains("BASALT") && lat > 14 && lat < 24 && lon > 71 && lon < 82) return "66 Ma";   // Deccan Traps
        if (r.contains("GNEISS") || r.contains("GRANITE")) return lat < 24 && lon > 74 ? "2.5 Ga" : "";
        if (r.contains("ALLUVIUM")) return "<2 Ma";
        return "";
    }

    /** Well-known name of the rock province, for where the online map gives no unit description; "" otherwise. */
    static String rockDesc(String rock, double lat, double lon) {
        String r = rock == null ? "" : rock.toUpperCase(java.util.Locale.US);
        if (r.contains("BASALT") && lat > 14 && lat < 24 && lon > 71 && lon < 82) return "MESOZOIC-CENOZOIC VOLCANIC ROCKS";
        if ((r.contains("GNEISS") || r.contains("GRANITE")) && lat < 24 && lon > 74) return "ARCHEAN GNEISSIC ROCKS";
        if (r.contains("ALLUVIUM") && lat > 24) return "CENOZOIC ALLUVIAL DEPOSITS";
        return "";
    }

    static String rockOffline(double lat, double lon) {
        String best = "";
        double bd = 150;
        for (Object[] r : ROCK) {
            double d = Quakes.km(lat, lon, (Double) r[0], (Double) r[1]);
            if (d < bd) {
                bd = d;
                best = (String) r[2];
            }
        }
        return best;
    }

    /** Terrain grid for the contour lines, and the slope right here. */
    private static void terrain(SharedPreferences.Editor e, double lat, double lon) throws Exception {
        StringBuilder la = new StringBuilder(), lo = new StringBuilder();
        for (int r = 0; r < N; r++) {
            for (int c = 0; c < N; c++) {
                double y = lat + SPAN - 2 * SPAN * r / (N - 1), x = lon - SPAN + 2 * SPAN * c / (N - 1);
                if (la.length() > 0) {
                    la.append(',');
                    lo.append(',');
                }
                la.append(String.format(Locale.US, "%.4f", y));
                lo.append(String.format(Locale.US, "%.4f", x));
            }
        }
        JSONArray z = new JSONObject(Net.get("https://api.open-meteo.com/v1/elevation?latitude=" + la + "&longitude=" + lo))
                .getJSONArray("elevation");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < z.length(); i++) b.append(i > 0 ? "," : "").append(Math.round(z.getDouble(i)));
        e.putString("gElev", b.toString());
        // slope from five points about 450 m apart
        double h = 0.004;
        String sla = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", lat + h, lat - h, lat, lat);
        String slo = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", lon, lon, lon + h, lon - h);
        JSONArray s = new JSONObject(Net.get("https://api.open-meteo.com/v1/elevation?latitude=" + sla + "&longitude=" + slo))
                .getJSONArray("elevation");
        double dy = (s.getDouble(0) - s.getDouble(1)) / (2 * h * 111_000.0);
        double dx = (s.getDouble(2) - s.getDouble(3)) / (2 * h * 111_000.0 * Math.cos(Math.toRadians(lat)));
        Store.putD(e, "gSlope", Math.toDegrees(Math.atan(Math.hypot(dx, dy))));
    }

    // ------------------------------------------------------------ climate (Koeppen) from last year's weather

    private static String climate(double lat, double lon, long now) throws Exception {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        int y = c.get(Calendar.YEAR) - 1;
        String url = String.format(Locale.US, "https://archive-api.open-meteo.com/v1/archive?latitude=%.3f&longitude=%.3f"
                + "&start_date=%d-01-01&end_date=%d-12-31&daily=temperature_2m_mean,precipitation_sum&timezone=UTC", lat, lon, y, y);
        JSONObject d = new JSONObject(Net.get(url)).getJSONObject("daily");
        JSONArray tm = d.getJSONArray("time"), tt = d.getJSONArray("temperature_2m_mean"), pp = d.getJSONArray("precipitation_sum");
        double[] t = new double[12], pr = new double[12];
        int[] n = new int[12];
        for (int i = 0; i < tm.length(); i++) {
            int mo = Integer.parseInt(tm.getString(i).substring(5, 7)) - 1;
            if (!tt.isNull(i)) {
                t[mo] += tt.getDouble(i);
                n[mo]++;
            }
            if (!pp.isNull(i)) pr[mo] += pp.getDouble(i);
        }
        for (int i = 0; i < 12; i++) t[i] = n[i] == 0 ? 0 : t[i] / n[i];
        return koppen(t, pr, lat >= 0);
    }

    static String koppen(double[] t, double[] p, boolean north) {
        double tmax = -99, tmin = 99, ta = 0, pa = 0, pmin = 1e9;
        for (int i = 0; i < 12; i++) {
            tmax = Math.max(tmax, t[i]);
            tmin = Math.min(tmin, t[i]);
            ta += t[i] / 12;
            pa += p[i];
            pmin = Math.min(pmin, p[i]);
        }
        double ps = 0, pw = 0, psMin = 1e9, psMax = 0, pwMin = 1e9, pwMax = 0;
        int warm10 = 0;
        for (int i = 0; i < 12; i++) {
            boolean summer = north ? (i >= 3 && i <= 8) : (i <= 2 || i >= 9);
            if (summer) {
                ps += p[i];
                psMin = Math.min(psMin, p[i]);
                psMax = Math.max(psMax, p[i]);
            } else {
                pw += p[i];
                pwMin = Math.min(pwMin, p[i]);
                pwMax = Math.max(pwMax, p[i]);
            }
            if (t[i] >= 10) warm10++;
        }
        double thr = ps >= 0.7 * pa ? 2 * ta + 28 : pw >= 0.7 * pa ? 2 * ta : 2 * ta + 14;
        if (tmax < 10) return tmax < 0 ? "ICE CAP EF" : "TUNDRA ET";
        if (pa < 10 * thr) {
            boolean desert = pa < 5 * thr;
            return (desert ? "DESERT BW" : "STEPPE BS") + (ta >= 18 ? "h" : "k");
        }
        if (tmin >= 18) {
            if (pmin >= 60) return "RAINFOREST Af";
            return pmin >= 100 - pa / 25 ? "MONSOON Am" : "SAVANNA Aw";
        }
        String third = tmax >= 22 ? "a" : warm10 >= 4 ? "b" : "c";
        if (tmin > -3) {
            if (psMin < 40 && psMin < pwMax / 3) return "MEDITERR. Cs" + third;
            if (pwMin < psMax / 10) return "SUBTROPICAL Cw" + third;
            return "TEMPERATE Cf" + third;
        }
        if (pwMin < psMax / 10) return "CONTINENTAL Dw" + third;
        return "CONTINENTAL Df" + third;
    }

    // ------------------------------------------------------------ the sea (coarse Indian coastline, offline)

    private static final double[][] COAST = {{23.9, 68.5}, {22.8, 69.4}, {22.5, 70.0}, {22.2, 68.97}, {21.6, 69.6}, {20.9, 70.4},
            {20.7, 71.0}, {21.8, 72.2}, {21.1, 72.8}, {20.4, 72.8}, {18.9, 72.8}, {17.0, 73.3}, {15.5, 73.8}, {14.8, 74.1},
            {12.9, 74.8}, {11.25, 75.8}, {9.95, 76.2}, {9.5, 76.3}, {8.9, 76.6}, {8.08, 77.55}, {8.8, 78.2}, {9.3, 79.3},
            {10.8, 79.9}, {13.1, 80.3}, {14.4, 80.1}, {17.7, 83.3}, {19.8, 85.8}, {20.3, 86.7}, {21.6, 87.5}, {21.8, 88.8}};

    /** "km|bearing" to the nearest coast, or "" when far from India. */
    static String sea(double lat, double lon) {
        double best = 1e9, bla = 0, blo = 0;
        for (int i = 0; i + 1 < COAST.length; i++) {
            for (int k = 0; k <= 20; k++) {
                double f = k / 20.0;
                double la = COAST[i][0] + (COAST[i + 1][0] - COAST[i][0]) * f, lo = COAST[i][1] + (COAST[i + 1][1] - COAST[i][1]) * f;
                double d = Quakes.km(la, lo, lat, lon);
                if (d < best) {
                    best = d;
                    bla = la;
                    blo = lo;
                }
            }
        }
        if (best > 700) return "";
        return Math.round(best) + "|" + Math.round(Trail.bearing(lat, lon, bla, blo));
    }

    // ------------------------------------------------------------ terrain lookups for the drawing

    /** Elevations as N*N metres, north row first, or null. */
    static double[] grid(SharedPreferences p) {
        String s = p.getString("gElev", "");
        if (s.isEmpty()) return null;
        String[] a = s.split(",");
        if (a.length != N * N) return null;
        double[] z = new double[N * N];
        try {
            for (int i = 0; i < z.length; i++) z[i] = Double.parseDouble(a[i]);
        } catch (Exception ex) {
            return null;
        }
        return z;
    }

    static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }
}
