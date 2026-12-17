// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

/**
 * Delivers background-safe cooking countdown timer alerts even if the user leaves the app.
 */
public class TimerAlertReceiver extends BroadcastReceiver {

    public static final String CHANNEL_ID = "annapurna_cooking_timer";
    public static final String EXTRA_RECIPE_NAME = "timer_recipe_name";
    public static final String EXTRA_RECIPE_ID = "timer_recipe_id";

    private static final int NOTIFICATION_ID = 4001;
    private static final int ALARM_REQUEST_CODE = 4002;

    @Override
    public void onReceive(Context rawContext, Intent intent) {
        Context context = LanguageHelper.localizedContext(rawContext);
        if (context == null) return;
        ensureNotificationChannel(context);

        String rawRecipeName = intent != null ? intent.getStringExtra(EXTRA_RECIPE_NAME) : null;
        String recipeName = (rawRecipeName == null || rawRecipeName.trim().isEmpty())
                ? context.getString(R.string.app_name)
                : rawRecipeName;
        int recipeId = intent != null ? intent.getIntExtra(EXTRA_RECIPE_ID, -1) : -1;

        Intent openIntent;
        if (recipeId > 0) {
            openIntent = new Intent(context, RecipeDetailActivity.class);
            openIntent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, recipeId);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        } else {
            openIntent = new Intent(context, MainActivity.class);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        }

        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                ALARM_REQUEST_CODE,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_timer)
                .setContentTitle(context.getString(R.string.timer_notification_title))
                .setContentText(context.getString(R.string.timer_notification_body, recipeName))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(contentIntent);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build());
        }
    }

    public static void ensureNotificationChannel(Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CHANNEL_ID) != null) return;

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_timer_name),
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription(context.getString(R.string.notification_channel_timer_desc));
        channel.enableVibration(true);
        nm.createNotificationChannel(channel);
    }

    public static void scheduleCountdownAlert(
            Context context,
            long triggerAtElapsedRealtimeMs,
            int recipeId,
            String recipeName
    ) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        ensureNotificationChannel(appContext);

        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;

        Intent intent = new Intent(appContext, TimerAlertReceiver.class);
        intent.putExtra(EXTRA_RECIPE_ID, recipeId);
        intent.putExtra(EXTRA_RECIPE_NAME, recipeName != null ? recipeName : "");

        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                appContext,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAtElapsedRealtimeMs,
                pendingIntent
        );
    }

    public static void cancelCountdownAlert(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            Intent intent = new Intent(appContext, TimerAlertReceiver.class);
            PendingIntent existing = PendingIntent.getBroadcast(
                    appContext,
                    ALARM_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
            );
            if (existing != null) {
                alarmManager.cancel(existing);
                existing.cancel();
            }
        }
        NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(NOTIFICATION_ID);
        }
    }
}
