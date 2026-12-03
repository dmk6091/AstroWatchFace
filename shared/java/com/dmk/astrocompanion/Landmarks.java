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

    /** The point on the other side of the Earth, with the ocean it falls in (rough). */
    static String[] antipode(double lat, double lon) {
        double la = -lat, lo = lon > 0 ? lon - 180 : lon + 180;
        String ns = la >= 0 ? "N" : "S", ew = lo >= 0 ? "E" : "W";
        String pos = String.format(Locale.US, "%.1f°%s %.1f°%s", Math.abs(la), ns, Math.abs(lo), ew);
        String sea;
        if (Math.abs(la) > 60) sea = "";
        else if (lo < -70 || lo > 147) sea = (la >= 0 ? "N " : "S ") + "PACIFIC";
        else if (lo < 20 && lo >= -70) sea = (la >= 0 ? "N " : "S ") + "ATLANTIC";
        else sea = la < 0 ? "INDIAN OCEAN" : "";
        return new String[]{"ANTIPODE " + pos + (sea.isEmpty() ? "" : " · " + sea), "ANTIPODE " + pos};
    }
}
