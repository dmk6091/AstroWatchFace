package com.dmk.astrocompanion;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;

/**
 * Downloads a web address through the phone. The watch's own connection (Bluetooth through the phone) often fails to
 * look up names; the phone's connection does not. Request: "id\nurl" (Link.GET); answer: 4 bytes id, 1 byte status
 * (0 ok, 1 error), then gzipped text or an error text (Link.GOT).
 */
final class PhoneProxy {
    private static final AtomicInteger NEXT = new AtomicInteger((int) (System.currentTimeMillis() & 0xFFFFFF));
    private static final ConcurrentHashMap<Integer, Object[]> PENDING = new ConcurrentHashMap<>();   // id -> {latch, status, bytes}

    private PhoneProxy() {}

    /** Called from the message listener when the phone's answer arrives. */
    static void deliver(byte[] d) {
        if (d == null || d.length < 5) return;
        int id = ((d[0] & 255) << 24) | ((d[1] & 255) << 16) | ((d[2] & 255) << 8) | (d[3] & 255);
        Object[] slot = PENDING.get(id);
        if (slot == null) return;
        slot[1] = (int) d[4];
        byte[] body = new byte[d.length - 5];
        System.arraycopy(d, 5, body, 0, body.length);
        slot[2] = body;
        ((CountDownLatch) slot[0]).countDown();
    }

    static String get(Context c, String url, int readMs) throws Exception {
        SharedPreferences p = Store.p(c);
        int id = NEXT.incrementAndGet();
        Object[] slot = {new CountDownLatch(1), -1, null};
        PENDING.put(id, slot);
        try {
            List<Node> nodes = Tasks.await(Wearable.getNodeClient(c).getConnectedNodes(), 5, TimeUnit.SECONDS);
            if (nodes.isEmpty()) throw new java.io.IOException("phone not connected");
            byte[] req = (id + "\n" + url).getBytes(StandardCharsets.UTF_8);
            boolean sent = false;
            for (Node n : nodes) {
                try {
                    Tasks.await(Wearable.getMessageClient(c).sendMessage(n.getId(), Link.GET, req), 8, TimeUnit.SECONDS);
                    sent = true;
                } catch (Throwable ignored) {
                }
            }
            if (!sent) throw new java.io.IOException("could not message the phone");
            long wait = Math.max(25_000L, readMs + 15_000L);
            if (!((CountDownLatch) slot[0]).await(wait, TimeUnit.MILLISECONDS)) throw new java.io.IOException("phone did not answer");
            byte[] body = (byte[]) slot[2];
            if ((Integer) slot[1] != 0) throw new Exception("phone: " + new String(body, StandardCharsets.UTF_8));
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(body))) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = gz.read(buf)) > 0) out.write(buf, 0, n);
            }
            p.edit().putInt("pxN", p.getInt("pxN", 0) + 1).putLong("pxT", System.currentTimeMillis()).apply();
            return out.toString("UTF-8");
        } catch (Exception ex) {
            p.edit().putString("pxErr", new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date())
                    + " " + ex.getMessage()).apply();
            throw ex;
        } finally {
            PENDING.remove(id);
        }
    }
}
