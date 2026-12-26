package com.dmk.astrocompanion;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Every ~15 min in the background: take the phone's position and send it to the watch. */
public class LocWorker extends androidx.work.Worker {
    public LocWorker(@NonNull Context c, @NonNull WorkerParameters p) {
        super(c, p);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        try {
            Store.p(c).edit().putLong("locJobT", System.currentTimeMillis()).apply();
            MoveService.start(c);   // brings the travel service back if Android stopped it or the phone restarted
            MoveService.syncFa(c);  // today's distance from Field Atlas goes to the watch even when the service itself cannot run
            Where.update(c);
            push(c);
        } catch (Throwable ignored) {
        }
        return Result.success();
    }

    /** Sends the phone's saved position to the watch (which refetches everything when it moved more than ~2 km). */
    static void push(Context c) {
        SharedPreferences p = Store.p(c);
        if (Store.hasLocation(p) && !p.getBoolean("locApprox", false)) {
            sendRaw(c, Link.K_LOC + "=" + Store.d(p, "lat", 0) + "," + Store.d(p, "lon", 0));
        }
    }

    /** One "key=value" setting message to every connected watch. */
    static void sendRaw(Context c, String payload) {
        boolean sent = false;
        String err = "";
        int count = 0;
        try {
            {
                java.util.List<Node> nodes = Tasks.await(Wearable.getNodeClient(c).getConnectedNodes(), 10, TimeUnit.SECONDS);
                count = nodes.size();
                for (Node n : nodes) {
                    try {
                        Tasks.await(Wearable.getMessageClient(c).sendMessage(n.getId(), Link.SET,
                                payload.getBytes(StandardCharsets.UTF_8)), 10, TimeUnit.SECONDS);
                        sent = true;
                    } catch (Throwable t) {
                        err = t.getClass().getSimpleName();
                    }
                }
            }
        } catch (Throwable t) {
            err = t.getClass().getSimpleName();
        }
        Store.p(c).edit().putLong("sendTry", System.currentTimeMillis()).putInt("sendNodes", count).putString("sendErr", sent ? "" : err).apply();
        if (sent) Store.p(c).edit().putLong(payload.startsWith(Link.K_DIST) ? "distSentT" : "locSentT", System.currentTimeMillis()).apply();
    }

    static void schedule(Context c) {
        Constraints k = new Constraints.Builder().build();
        WorkManager.getInstance(c.getApplicationContext()).enqueueUniquePeriodicWork("loc_to_watch",
                ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(LocWorker.class, 15, TimeUnit.MINUTES).setConstraints(k).build());
    }
}
