package com.dmk.astrocompanion;

import java.util.Locale;

/** Small offline lists for the rim text: famous geological sites and hot springs, and the antipode. Coordinates are approximate. */
final class Landmarks {
    private Landmarks() {}

    // {name, lat, lon}
    private static final Object[][] SITES = {
        {"LONAR CRATER", 19.9767, 76.5083}, {"KAAS PLATEAU", 17.7200, 73.8200}, {"MAHABALESHWAR", 17.9237, 73.6586},
        {"BHIMASHANKAR", 19.0720, 73.5350}, {"KONKAN KADA", 19.3860, 73.7750}, {"MATHERAN", 18.9867, 73.2678},
        {"KOYNA SAHYADRI", 17.4000, 73.7500}, {"AMBOLI GHAT", 15.9560, 74.0010}, {"AJANTA CAVES", 20.5519, 75.7033},
        {"ELLORA CAVES", 20.0258, 75.1780}, {"KARLA CAVES", 18.7830, 73.4700}, {"DUDHSAGAR FALLS", 15.3144, 74.3144},
        {"JOG FALLS", 14.2294, 74.8125}, {"MOUNT ABU", 24.5926, 72.7156}, {"WHITE RANN", 23.8300, 69.6600},
        {"MARBLE ROCKS", 23.1350, 79.8000}, {"ANAMUDI", 10.1700, 77.0600}, {"CHILIKA LAKE", 19.7167, 85.3167},
        {"BARREN ISLAND", 12.2780, 93.8590}, {"SUNDARBANS", 21.9500, 89.1800}, {"THAR SAM DUNES", 26.8300, 70.5000},
        {"GANGOTRI GLACIER", 30.9941, 78.9400}, {"NANDA DEVI", 30.3764, 79.9708}, {"KANCHENJUNGA", 27.7025, 88.1475},
    };

    // {name, lat, lon}
    private static final Object[][] SPRINGS = {
        {"VAJRESHWARI", 19.5000, 73.0170}, {"AKLOLI", 19.4800, 73.0300}, {"UNKESHWAR", 19.6500, 78.2500},
        {"TURAL", 17.1920, 73.6030}, {"UNHAVARE", 16.6700, 73.5200}, {"UNAI", 20.8500, 73.1700},
        {"LASUNDRA", 22.5800, 73.1200}, {"MANIKARAN", 32.0300, 77.3500}, {"TATTAPANI", 31.3300, 77.1000},
        {"YAMUNOTRI", 31.0100, 78.4600}, {"TAPOVAN", 30.5300, 79.5800}, {"RAJGIR", 25.0000, 85.4170},
        {"BAKRESHWAR", 23.8800, 87.3800}, {"TAPTAPANI", 19.5290, 84.3680}, {"PUGA", 33.2300, 78.3200},
    };


    // mountain passes and ghats: {name, lat, lon}. Written from memory: positions can be several km off.
    private static final Object[][] PASSES = {
        // Maharashtra and Goa
        {"KATRAJ GHAT", 18.4500, 73.8600}, {"TAMHINI GHAT", 18.4300, 73.4400}, {"BHOR GHAT", 18.7600, 73.3900},
        {"MALSHEJ GHAT", 19.3420, 73.7790}, {"THAL GHAT", 19.6600, 73.4800}, {"VARANDHA GHAT", 18.0800, 73.5000},
        {"AMBENALI GHAT", 17.9700, 73.5300}, {"KUMBHARLI GHAT", 17.3800, 73.6200}, {"AMBA GHAT", 16.9500, 73.7500},
        {"ANUSKURA GHAT", 16.5700, 73.7200}, {"PHONDA GHAT", 16.5000, 73.9500}, {"AMBOLI GHAT", 15.9560, 74.0010},
        {"DIVE GHAT", 18.3700, 73.9900}, {"KHAMBATKI GHAT", 18.0200, 73.9500}, {"SAPUTARA GHAT", 20.5700, 73.7500},
        {"CHORLA GHAT", 15.6800, 74.1500},
        // Karnataka
        {"AGUMBE GHAT", 13.5000, 75.0900}, {"CHARMADI GHAT", 13.0500, 75.4200}, {"SHIRADI GHAT", 12.9300, 75.6000},
        {"SAMPAJE GHAT", 12.4000, 75.6000}, {"ANMOD GHAT", 15.3300, 74.3100},
        // Kerala and Tamil Nadu
        {"PALAKKAD GAP", 10.7700, 76.6500}, {"THAMARASSERY CHURAM", 11.5200, 76.0000}, {"SENGOTTAI GAP", 8.9667, 77.2500},
        {"KUMILY PASS", 9.6000, 77.1700}, {"BODI GHAT", 10.0100, 77.3500},
        // Rajasthan
        {"HALDIGHATI PASS", 24.8800, 73.6900},
        // Himalaya
        {"ZOJILA PASS", 34.2800, 75.4700}, {"BANIHAL PASS", 33.5000, 75.2000}, {"PIR PANJAL PASS", 33.6000, 74.5000},
        {"KHARDUNG LA", 34.2780, 77.6040}, {"TANGLANG LA", 33.4800, 77.7700}, {"CHANG LA", 34.0300, 77.9400},
        {"FOTU LA", 34.2800, 76.9600}, {"NAMIKA LA", 34.3500, 76.6700}, {"KARAKORAM PASS", 35.5100, 77.8300},
        {"SHINGO LA", 32.9000, 77.0000}, {"BARALACHA LA", 32.7600, 77.4170}, {"ROHTANG PASS", 32.3720, 77.2470},
        {"KUNZUM PASS", 32.3950, 77.6300}, {"JALORI PASS", 31.5600, 77.3700}, {"SACH PASS", 32.8300, 76.3300},
        {"INDRAHAR PASS", 32.2300, 76.3800}, {"SHIPKI LA", 31.8300, 78.7500}, {"LIPULEKH PASS", 30.2380, 81.0300},
        {"MANA PASS", 31.0000, 79.4000}, {"NITI PASS", 30.9500, 79.8500}, {"NATHU LA", 27.3870, 88.8310},
        {"JELEP LA", 27.3700, 88.8700}, {"GOECHA LA", 27.8000, 88.2000}, {"SELA PASS", 27.5000, 92.1000},
        {"BOMDILA PASS", 27.2650, 92.4150}, {"PANGSAU PASS", 27.2000, 96.1000},
    };

    private static String nearest(Object[][] list, double lat, double lon) {
        String best = "";
        double bd = 1e9, bb = 0;
        for (Object[] r : list) {
            double la = (Double) r[1], lo = (Double) r[2];
            double d = Quakes.km(lat, lon, la, lo);
            if (d < bd) {
                bd = d;
                best = (String) r[0];
                bb = Trail.bearing(lat, lon, la, lo);
            }
        }
        return best.isEmpty() ? "" : best + "|" + Math.round(bd) + "|" + Astro.dir8(bb);
    }

    /** {full text, short text} for the nearest geological site, e.g. "KAAS PLATEAU 110 km S". */
    static String[] site(double lat, double lon) {
        String[] f = nearest(SITES, lat, lon).split("\\|");
        if (f.length < 3) return new String[0];
        return new String[]{f[0] + " " + f[1] + " km " + f[2], f[0] + " " + f[1] + " km"};
    }

    /** {full, short} for the nearest hot spring. */
    static String[] spring(double lat, double lon) {
        String[] f = nearest(SPRINGS, lat, lon).split("\\|");
        if (f.length < 3) return new String[0];
        return new String[]{f[0] + " HOT SPRING " + f[1] + " km", f[0] + " SPRING " + f[1] + " km", f[0] + " " + f[1] + " km"};
    }

    /** {full, short} for the nearest mountain pass or ghat, e.g. "KATRAJ GHAT 22 km SE". */
    static String[] pass(double lat, double lon) {
        String[] f = nearest(PASSES, lat, lon).split("\\|");
        if (f.length < 3) return new String[0];
        return new String[]{f[0] + " " + f[1] + " km " + f[2], f[0] + " " + f[1] + " km"};
    }

    /** The nearer of the map lookup ("NAME|km|lat|lon" in prefs) and the built-in list of well-known ghats; a well-known ghat
     *  wins when it is at most 5 km farther than a small local pass, so tiny khinds don't push Katraj or Bhor off the face. */
    static String[] passFor(android.content.SharedPreferences p, double lat, double lon) {
        String[] known = pass(lat, lon);
        double knownKm = Double.NaN;
        if (known.length >= 2) {
            try {
                knownKm = Double.parseDouble(known[1].replaceAll("^.* (\\d+) km$", "$1"));
            } catch (Exception ignored) {
            }
        }
        String[] f = p.getString("gPass", "").split("\\|", -1);
        if (f.length >= 4 && !f[0].isEmpty()) {
            try {
                double la = Double.parseDouble(f[2]), lo = Double.parseDouble(f[3]);
                double km = Quakes.km(lat, lon, la, lo);
                String dir = Astro.dir8(Trail.bearing(lat, lon, la, lo));
                if (Double.isNaN(knownKm) || Math.round(km) < knownKm - 5) {
                    return new String[]{f[0] + " " + Math.round(km) + " km " + dir, f[0] + " " + Math.round(km) + " km"};
                }
            } catch (Exception ignored) {
            }
        }
        return known;
    }

    // ---- soil type (India's standard classes), nearest sample town within 300 km. Regional approximation.
    private static final String B = "BLACK SOIL", R = "RED SOIL", LT = "LATERITE SOIL", AL = "ALLUVIAL SOIL", DS = "DESERT SOIL",
            MT = "MOUNTAIN SOIL", CS = "COASTAL SAND";
    private static final Object[][] SOIL = {
            // Deccan, Malwa and Gujarat: black cotton soil
            {18.5, 73.8, B}, {20.0, 73.8, B}, {19.9, 75.3, B}, {21.1, 79.1, B}, {17.7, 75.9, B}, {20.9, 77.8, B}, {18.4, 76.6, B},
            {16.7, 74.2, B}, {15.9, 74.5, B}, {15.4, 75.1, B}, {16.2, 77.4, B}, {16.8, 75.7, B}, {22.7, 75.9, B}, {23.2, 75.8, B},
            {23.3, 77.4, B}, {22.3, 70.8, B}, {21.2, 72.8, B}, {21.0, 75.6, B}, {15.8, 78.0, B}, {16.3, 80.4, B}, {25.2, 75.9, B},
            {15.1, 76.9, B}, {23.0, 71.0, B},
            // peninsula and east: red soil
            {17.4, 78.5, R}, {18.0, 79.6, R}, {13.0, 77.6, R}, {12.3, 76.6, R}, {9.9, 78.1, R}, {13.6, 79.4, R}, {11.7, 78.2, R},
            {8.7, 77.7, R}, {17.7, 83.3, R}, {23.3, 85.3, R}, {22.8, 86.2, R}, {21.2, 81.6, R}, {22.1, 82.1, R}, {23.2, 79.9, R},
            {19.1, 82.0, R}, {24.6, 73.7, R}, {25.6, 91.9, R}, {11.7, 92.7, R}, {9.2, 92.8, R}, {11.0, 77.0, R}, {14.5, 75.9, R},
            {12.9, 79.1, R}, {20.2, 83.5, R}, {18.8, 80.5, R},
            // west coast, Ghats, Kerala, Odisha hills: laterite
            {10.0, 76.3, LT}, {11.3, 75.8, LT}, {8.5, 77.0, LT}, {12.9, 74.9, LT}, {15.4, 74.0, LT}, {17.0, 73.3, LT}, {19.1, 72.9, LT},
            {17.9, 73.7, LT}, {20.3, 85.8, LT}, {8.1, 77.5, LT}, {9.6, 77.0, LT}, {12.5, 75.7, LT}, {21.0, 86.8, LT},
            // river plains and deltas: alluvial
            {22.6, 88.4, AL}, {25.6, 85.1, AL}, {25.3, 83.0, AL}, {26.8, 80.9, AL}, {28.6, 77.2, AL}, {27.2, 78.0, AL}, {31.6, 74.9, AL},
            {30.7, 76.8, AL}, {23.0, 72.6, AL}, {22.3, 73.2, AL}, {26.9, 75.8, AL}, {26.2, 78.2, AL}, {25.4, 81.8, AL}, {26.1, 91.7, AL},
            {27.5, 95.0, AL}, {24.8, 93.9, AL}, {32.7, 74.9, AL}, {30.3, 78.0, AL}, {13.1, 80.3, AL}, {11.9, 79.8, AL}, {20.5, 86.0, AL},
            {16.5, 80.6, AL}, {21.5, 87.0, AL}, {26.5, 87.5, AL}, {29.4, 79.5, AL}, {28.4, 79.4, AL}, {29.0, 75.7, AL}, {27.0, 74.2, AL},
            // desert and cold desert
            {26.3, 73.0, DS}, {28.0, 73.3, DS}, {26.9, 70.9, DS}, {23.2, 69.7, DS}, {25.7, 71.4, DS}, {34.2, 77.6, DS}, {34.6, 76.1, DS},
            {32.2, 78.0, DS}, {27.4, 72.0, DS},
            // Himalaya, Northeast hills: mountain soil
            {31.1, 77.2, MT}, {32.2, 77.2, MT}, {34.1, 74.8, MT}, {30.7, 79.1, MT}, {27.3, 88.6, MT}, {27.0, 88.3, MT}, {27.1, 93.6, MT},
            {25.7, 94.1, MT}, {23.7, 92.7, MT}, {31.1, 78.4, MT}, {32.2, 76.3, MT}, {33.8, 75.5, MT}, {29.6, 80.2, MT}, {28.2, 85.0, MT},
            // coral islands
            {10.6, 72.6, CS}, {10.1, 73.0, CS}};

    /** Soil class of the nearest sample town (within 300 km), or "" when none is near. */
    static String soil(double lat, double lon) {
        String best = "";
        double bd = 300;
        for (Object[] r : SOIL) {
            double d = Quakes.km(lat, lon, (Double) r[0], (Double) r[1]);
            if (d < bd) {
                bd = d;
                best = (String) r[2];
            }
        }
        return best;
    }

    /** Seismic zone (IS 1893, II to V) at sample towns; the nearest one within 300 km is used. Approximate: zones change along fault lines. */
    private static final Object[][] SEIS = {
            {34.1, 74.8, 5}, {34.2, 77.6, 5}, {32.2, 76.3, 5}, {32.7, 74.9, 4}, {31.1, 77.2, 4}, {30.3, 78.0, 4}, {29.6, 80.2, 5},
            {30.7, 76.8, 4}, {31.6, 74.9, 4}, {28.6, 77.2, 4}, {26.8, 80.9, 3}, {25.3, 83.0, 3}, {25.6, 85.1, 4}, {26.8, 83.4, 4},
            {27.0, 88.3, 4}, {27.3, 88.6, 4}, {26.1, 91.7, 5}, {25.6, 91.9, 5}, {24.8, 93.9, 5}, {25.7, 94.1, 5}, {23.7, 92.7, 5},
            {23.8, 91.3, 5}, {27.1, 93.6, 5}, {22.6, 88.4, 3}, {23.3, 85.3, 2}, {20.3, 85.8, 3}, {17.7, 83.3, 2}, {16.5, 80.6, 3},
            {17.4, 78.5, 2}, {13.1, 80.3, 3}, {12.97, 77.6, 2}, {12.3, 76.6, 2}, {9.9, 78.1, 2}, {11.0, 77.0, 3}, {10.0, 76.3, 3},
            {8.5, 77.0, 3}, {12.9, 74.8, 3}, {15.4, 74.0, 3}, {15.3, 75.1, 2}, {17.0, 73.3, 3}, {18.5, 73.8, 3}, {19.1, 72.9, 3},
            {20.0, 73.8, 3}, {16.7, 74.2, 3}, {19.9, 75.3, 2}, {21.1, 79.1, 2}, {21.2, 81.6, 2}, {23.3, 77.4, 2}, {22.7, 75.9, 2},
            {23.2, 79.9, 3}, {26.2, 78.2, 3}, {26.9, 75.8, 2}, {26.3, 73.0, 2}, {24.6, 73.7, 2}, {23.0, 72.6, 3}, {21.2, 72.8, 3},
            {22.3, 70.8, 3}, {23.25, 69.7, 5}, {20.7, 70.9, 3}, {11.7, 92.7, 5}, {15.5, 73.8, 3}};

    /** "SEISMIC ZONE III" for the nearest sample town within 300 km, or "" when none is near. */
    static String seismic(double lat, double lon) {
        int best = 0;
        double bd = 300;
        for (Object[] r : SEIS) {
            double d = Quakes.km(lat, lon, (Double) r[0], (Double) r[1]);
            if (d < bd) {
                bd = d;
                best = (Integer) r[2];
            }
        }
        return best == 0 ? "" : "SEISMIC ZONE " + new String[]{"", "I", "II", "III", "IV", "V"}[best];
    }
}
