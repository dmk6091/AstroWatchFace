package com.dmk.astrocompanion;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.android.gms.wearable.DataEvent;
import com.google.android.gms.wearable.DataEventBuffer;
import com.google.android.gms.wearable.DataMapItem;
import com.google.android.gms.wearable.WearableListenerService;

/** Runs in the background: keeps the watch's battery, for WatchBattery (the status bar module reads it). */
public class PhoneLink extends WearableListenerService {
    @Override
    public void onDataChanged(DataEventBuffer events) {
        for (DataEvent ev : events) {
            if (ev.getType() == DataEvent.TYPE_CHANGED && Link.STATUS.equals(ev.getDataItem().getUri().getPath())) {
                try {
                    store(getApplicationContext(), DataMapItem.fromDataItem(ev.getDataItem()).getDataMap()
                            .getInt(Link.K_BATT, -1), DataMapItem.fromDataItem(ev.getDataItem()).getDataMap()
                            .getBoolean(Link.K_CHG, false), DataMapItem.fromDataItem(ev.getDataItem()).getDataMap()
                            .getString(Link.K_MODEL, ""));
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** The watch asks for a web address (its own connection often cannot look names up): download it here and send it back gzipped. */
    @Override
    public void onMessageReceived(com.google.android.gms.wearable.MessageEvent ev) {
        if (!Link.GET.equals(ev.getPath())) return;
        final Context c = getApplicationContext();
        final String src = ev.getSourceNodeId();
        final String req = new String(ev.getData(), java.nio.charset.StandardCharsets.UTF_8);
        new Thread(() -> answer(c, src, req)).start();
    }

    private static void answer(Context c, String node, String req) {
        int nl = req.indexOf('\n');
        int id = 0;
        byte[] body;
        int status = 0;
        try {
            id = Integer.parseInt(req.substring(0, nl));
            String url = req.substring(nl + 1).trim();
            String host = new java.net.URL(url).getHost().toLowerCase(java.util.Locale.US);
            // only public web addresses over https, never this phone's own network
            if (!url.startsWith("https://") || host.equals("localhost") || host.matches("[0-9.:\\[\\]]+") || !host.contains(".")) {
                throw new Exception("address not allowed");
            }
            String text = Net.get(url, 10_000, 60_000);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            try (java.util.zip.GZIPOutputStream gz = new java.util.zip.GZIPOutputStream(bo)) {
                gz.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            body = bo.toByteArray();
            if (body.length > 90_000) throw new Exception("answer too large (" + body.length / 1024 + " KB)");
        } catch (Throwable t) {
            status = 1;
            String m = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
            body = (m.length() > 200 ? m.substring(0, 200) : m).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
        byte[] out = new byte[5 + body.length];
        out[0] = (byte) (id >>> 24);
        out[1] = (byte) (id >>> 16);
        out[2] = (byte) (id >>> 8);
        out[3] = (byte) id;
        out[4] = (byte) status;
        System.arraycopy(body, 0, out, 5, body.length);
        try {
            com.google.android.gms.tasks.Tasks.await(com.google.android.gms.wearable.Wearable.getMessageClient(c)
                    .sendMessage(node, Link.GOT, out), 10, java.util.concurrent.TimeUnit.SECONDS);
            c.getSharedPreferences("watchbatt", Context.MODE_PRIVATE).edit().putLong("relayT", System.currentTimeMillis())
                    .putInt("relayN", c.getSharedPreferences("watchbatt", Context.MODE_PRIVATE).getInt("relayN", 0) + 1).apply();
        } catch (Throwable ignored) {
        }
    }

    static void store(Context c, int pct, boolean charging, String model) {
        SharedPreferences.Editor e = c.getSharedPreferences("watchbatt", Context.MODE_PRIVATE).edit();
        e.putInt("pct", pct).putBoolean("chg", charging).putString("model", model)
                .putLong("t", System.currentTimeMillis()).apply();
    }
}
