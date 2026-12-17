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
 * Delivers the periodic backup reminder (#109) as a notification, scheduled
 * with an inexact AlarmManager alarm in the same style as
 * {@link TimerAlertReceiver}. Inexact alarms need no exact-alarm permission
 * and are batched by the system, which is fine for a reminder measured in
 * days. Alarms do not survive a reboot, so MainActivity re-schedules on
 * launch and also performs a launch-time due check as a fallback.
 */
public class BackupReminderReceiver extends BroadcastReceiver {

    public static final String CHANNEL_ID = "annapurna_backup_reminders";

    private static final int NOTIFICATION_ID = 4003;
    private static final int ALARM_REQUEST_CODE = 4004;

    @Override
    public void onReceive(Context rawContext, Intent intent) {
        if (rawContext == null) return;
        Context context = LanguageHelper.localizedContext(rawContext);
        long now = System.currentTimeMillis();
        BackupReminderHelper.ensureBaseline(context, now);
        if (BackupReminderHelper.shouldShowNow(context, now)) {
            showNotification(context);
            BackupReminderHelper.markShown(context, now);
        }
        // Always re-arm: the next trigger is either the next due date or the
        // end of the snooze gap after the reminder just shown.
        schedule(context);
    }

    public static void showNotification(Context context) {
        ensureNotificationChannel(context);
        Intent openIntent = new Intent(context, SettingsActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                ALARM_REQUEST_CODE,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_settings)
                .setContentTitle(context.getString(R.string.backup_reminder_notification_title))
                .setContentText(context.getString(R.string.backup_reminder_notification_body))
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        context.getString(R.string.backup_reminder_notification_body)))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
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
                context.getString(R.string.notification_channel_backup_name),
                NotificationManager.IMPORTANCE_DEFAULT
        );
        channel.setDescription(context.getString(R.string.notification_channel_backup_desc));
        nm.createNotificationChannel(channel);
    }

    /** (Re)schedules the next reminder alarm, or cancels it if reminders are off. */
    public static void schedule(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        long now = System.currentTimeMillis();
        BackupReminderHelper.ensureBaseline(appContext, now);
        long triggerAt = BackupReminderHelper.nextTriggerAtMs(
                BackupReminderHelper.isEnabled(appContext),
                BackupReminderHelper.getLastBackupAtMs(appContext),
                BackupReminderHelper.getBaselineAtMs(appContext),
                BackupReminderHelper.getIntervalDays(appContext),
                BackupReminderHelper.getLastShownAtMs(appContext),
                now);
        if (triggerAt < 0L) {
            cancel(appContext);
            return;
        }
        // A trigger in the past would fire immediately; the launch-time check
        // surfaces an already-due reminder in the app, so only arm future
        // alarms here to avoid a notification the moment the app is opened.
        if (triggerAt <= now) {
            cancelAlarm(appContext);
            return;
        }
        ensureNotificationChannel(appContext);
        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) return;
        alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, alarmPendingIntent(appContext));
    }

    public static void cancel(Context context) {
        if (context == null) return;
        cancelAlarm(context.getApplicationContext());
        cancelNotification(context);
    }

    public static void cancelNotification(Context context) {
        if (context == null) return;
        NotificationManager nm = (NotificationManager)
                context.getApplicationContext().getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(NOTIFICATION_ID);
        }
    }

    private static void cancelAlarm(Context appContext) {
        AlarmManager alarmManager = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            PendingIntent existing = PendingIntent.getBroadcast(
                    appContext,
                    ALARM_REQUEST_CODE,
                    new Intent(appContext, BackupReminderReceiver.class),
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
            );
            if (existing != null) {
                alarmManager.cancel(existing);
                existing.cancel();
            }
        }
    }

    private static PendingIntent alarmPendingIntent(Context appContext) {
        Intent intent = new Intent(appContext, BackupReminderReceiver.class);
        return PendingIntent.getBroadcast(
                appContext,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
