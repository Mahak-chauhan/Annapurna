// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Receives the daily pantry expiry alarm and runs the check off the main thread. */
public class PantryExpiryReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        PendingResult pendingResult = goAsync();
        Runnable check = () -> {
            try {
                PantryExpiryNotifier.checkAndNotify(appContext);
            } finally {
                pendingResult.finish();
            }
        };
        if (appContext instanceof AnnapurnaApp) {
            ((AnnapurnaApp) appContext).getDiskIOExecutor().execute(check);
        } else {
            new Thread(check, "pantry-expiry-check").start();
        }
    }
}
