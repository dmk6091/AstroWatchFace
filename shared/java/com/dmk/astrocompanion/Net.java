package com.dmk.astrocompanion;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class Net {
    static final String UA = "AstroWatchFace/1.0 (Astro app)";

    /** Set on the watch only: downloads a web address through the phone (see PhoneProxy). */
    interface Relay {
        String get(String url, int readMs) throws Exception;
    }

    static volatile Relay relay;
    /** After a direct download fails for lack of a name lookup or connection, go through the phone first until this time. */
    private static volatile long relayFirstUntil = 0;

    private Net() {}

    static String get(String url) throws Exception {
        return get(url, 15000, 20000);
    }

    /** Direct first; when the watch has no usable connection, through the phone (which has the better one). */
    static String get(String url, int connectMs, int readMs) throws Exception {
        Relay r = relay;
        if (r != null && System.currentTimeMillis() < relayFirstUntil) {
            try {
                return r.get(url, readMs);
            } catch (Exception ignored) {
                // phone not reachable: try directly
            }
        }
        try {
            return direct(url, connectMs, readMs);
        } catch (java.io.IOException ex) {
            if (r == null) throw ex;
            relayFirstUntil = System.currentTimeMillis() + 10 * 60_000L;
            try {
                return r.get(url, readMs);
            } catch (Exception ex2) {
                throw ex;   // report the direct failure
            }
        }
    }

    static String direct(String url, int connectMs, int readMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(connectMs);
        c.setReadTimeout(readMs);
        c.setRequestProperty("User-Agent", UA);
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code + " for " + url);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }
}
