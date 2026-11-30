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
            Where.update(c);
            SharedPreferences p = Store.p(c);
            if (Store.hasLocation(p) && !p.getBoolean("locApprox", false)) {
                String payload = Link.K_LOC + "=" + Store.d(p, "lat", 0) + "," + Store.d(p, "lon", 0);
                for (Node n : Tasks.await(Wearable.getNodeClient(c).getConnectedNodes(), 10, TimeUnit.SECONDS)) {
                    try {
                        Tasks.await(Wearable.getMessageClient(c).sendMessage(n.getId(), Link.SET,
                                payload.getBytes(StandardCharsets.UTF_8)), 10, TimeUnit.SECONDS);
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return Result.success();
    }

    static void schedule(Context c) {
        Constraints k = new Constraints.Builder().build();
        WorkManager.getInstance(c.getApplicationContext()).enqueueUniquePeriodicWork("loc_to_watch",
                ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(LocWorker.class, 15, TimeUnit.MINUTES).setConstraints(k).build());
    }
}
