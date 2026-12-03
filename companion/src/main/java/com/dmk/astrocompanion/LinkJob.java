package com.dmk.astrocompanion;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.WorkerParameters;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Work the phone asked for, run in the background so it finishes even if the screen goes off. */
public class LinkJob extends androidx.work.Worker {
    static final String REFRESH = "refresh", UPDATE = "update", FILES = "files";

    public LinkJob(@NonNull Context c, @NonNull WorkerParameters p) {
        super(c, p);
    }

    static void start(Context c, String job) {
        WorkManager.getInstance(c.getApplicationContext()).enqueueUniqueWork("link_" + job, ExistingWorkPolicy.REPLACE,
                new OneTimeWorkRequest.Builder(LinkJob.class).setInputData(new Data.Builder().putString("job", job).build())
                        .build());
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        String job = getInputData().getString("job");
        try {
            if (REFRESH.equals(job)) {
                // a manual refresh also retries a place lookup that is waiting on its 30-minute retry marker
                android.content.SharedPreferences sp = Store.p(c);
                if (System.currentTimeMillis() - sp.getLong("gT", 0) > 6 * 86_400_000L) sp.edit().putLong("gT", 0).apply();
                java.text.SimpleDateFormat hms = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US);
                Store.p(c).edit().putString("rstate", "Refreshing… started " + hms.format(new java.util.Date())
                        + " (the map lookup can take a minute or two)").apply();
                WatchLink.publish(c);
                String res;
                try {
                    res = Engine.refresh(c, true);
                } catch (Throwable t) {
                    res = "failed: " + Grid.why(t);
                }
                boolean fail = res.contains("failed") || res.startsWith("no location");
                Store.p(c).edit().putString("rstate", (fail ? "Refresh finished with problems at " : "Refreshed OK at ")
                        + hms.format(new java.util.Date()) + (fail ? " – see the red lines below" : "")).apply();
                WatchLink.publish(c);
            } else if (UPDATE.equals(job)) {
                Updater.run(c, false, s -> WatchLink.progress(c, s));
            } else if (FILES.equals(job)) {
                File zip = WatchLink.zipFile(c);
                if (!zip.exists()) return Result.success();
                File face = null, app = null, trail = null;
                try (ZipInputStream in = new ZipInputStream(new FileInputStream(zip))) {
                    ZipEntry ze;
                    byte[] buf = new byte[64 * 1024];
                    while ((ze = in.getNextEntry()) != null) {
                        String name = new File(ze.getName()).getName();   // no folders in the zip
                        if (!name.equals(Installer.FACE_APK) && !name.equals(Installer.APP_APK) && !name.equals(Installer.TRAIL_APK)) continue;
                        File out = new File(Installer.dir(c), name);
                        try (FileOutputStream fo = new FileOutputStream(out)) {
                            int n;
                            while ((n = in.read(buf)) > 0) fo.write(buf, 0, n);
                        }
                        if (name.equals(Installer.FACE_APK)) face = out;
                        else if (name.equals(Installer.TRAIL_APK)) trail = out;
                        else app = out;
                    }
                }
                zip.delete();
                Updater.installFiles(c, face, app, trail, s -> WatchLink.progress(c, s));
            }
        } catch (Throwable t) {
            WatchLink.status(c, "Update: " + t.getMessage());
        }
        return Result.success();
    }
}
