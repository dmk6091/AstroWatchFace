package com.dmk.astrocompanion;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After a restart or an app update: bring the travel service and the 15-minute job back without opening the app. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        try {
            LocWorker.schedule(c);
        } catch (Throwable ignored) {
        }
        MoveService.start(c);
    }
}
