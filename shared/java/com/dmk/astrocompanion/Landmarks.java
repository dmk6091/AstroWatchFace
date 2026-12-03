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

    /** Prefer the map lookup ("NAME|km|lat|lon" in prefs); fall back to the offline list. */
    static String[] passFor(android.content.SharedPreferences p, double lat, double lon) {
        String[] f = p.getString("gPass", "").split("\\|", -1);
        if (f.length >= 4 && !f[0].isEmpty()) {
            try {
                double la = Double.parseDouble(f[2]), lo = Double.parseDouble(f[3]);
                double km = Quakes.km(lat, lon, la, lo);
                String dir = Astro.dir8(Trail.bearing(lat, lon, la, lo));
                return new String[]{f[0] + " " + Math.round(km) + " km " + dir, f[0] + " " + Math.round(km) + " km"};
            } catch (Exception ignored) {
            }
        }
        return pass(lat, lon);
    }
}
