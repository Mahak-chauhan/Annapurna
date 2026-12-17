// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Periodic backup reminder state and due-date logic (#109).
 *
 * <p>State lives in the existing {@link ThemeHelper} preferences file, so no new
 * storage or dependency is introduced. Scheduling and notification delivery are
 * handled by {@link BackupReminderReceiver} using AlarmManager (inexact, so no
 * exact-alarm permission) in the same style as the cooking timer alerts; a
 * launch-time check in MainActivity covers the cases where an alarm was lost
 * (for example after a reboot) or notification permission was not granted.
 *
 * <p>A user who has never exported a backup is not reminded immediately: the
 * first time the reminder is seen (app launch, or switching it on) a baseline
 * timestamp is recorded and the first reminder becomes due one interval after
 * that. After a successful export the clock restarts from the export time.
 * Once a reminder has been shown, it is not shown again for a short snooze
 * period even if it is still due, so dismissing it does not nag on every launch.
 */
public final class BackupReminderHelper {

    public static final String KEY_ENABLED = "backup_reminder_enabled";
    public static final String KEY_INTERVAL_DAYS = "backup_reminder_interval_days";
    public static final String KEY_LAST_BACKUP_AT_MS = "last_successful_backup_at_ms";
    public static final String KEY_BASELINE_AT_MS = "backup_reminder_baseline_at_ms";
    public static final String KEY_LAST_SHOWN_AT_MS = "backup_reminder_last_shown_at_ms";

    public static final int DEFAULT_INTERVAL_DAYS = 30;
    public static final int[] ALLOWED_INTERVAL_DAYS = {7, 14, 30, 90};

    static final long DAY_MS = 24L * 60L * 60L * 1000L;
    /** Minimum gap between two shown reminders while one is still due. */
    static final long SNOOZE_MS = 7L * DAY_MS;

    private BackupReminderHelper() {
    }

    // ---- Pure due-date logic (unit tested) ----

    /** Snaps an arbitrary stored value to the nearest allowed interval. */
    public static int normalizeIntervalDays(int days) {
        if (days <= 0) return DEFAULT_INTERVAL_DAYS;
        int best = DEFAULT_INTERVAL_DAYS;
        int bestDistance = Integer.MAX_VALUE;
        for (int allowed : ALLOWED_INTERVAL_DAYS) {
            int distance = Math.abs(allowed - days);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = allowed;
            }
        }
        return best;
    }

    /**
     * When the next reminder becomes due, or {@code -1} if reminders are off.
     * The clock runs from the last successful backup, or from the baseline
     * (first seen / switched on) when there has never been a backup. With
     * neither timestamp there is nothing to count from yet, so the reminder
     * is not due until a baseline is recorded.
     */
    public static long nextDueAtMs(boolean enabled, long lastBackupAtMs, long baselineAtMs,
                                   int intervalDays) {
        if (!enabled) return -1L;
        long anchor = lastBackupAtMs > 0L ? lastBackupAtMs : baselineAtMs;
        if (anchor <= 0L) return -1L;
        return anchor + normalizeIntervalDays(intervalDays) * DAY_MS;
    }

    public static boolean isDue(boolean enabled, long lastBackupAtMs, long baselineAtMs,
                                int intervalDays, long nowMs) {
        long dueAt = nextDueAtMs(enabled, lastBackupAtMs, baselineAtMs, intervalDays);
        return dueAt >= 0L && nowMs >= dueAt;
    }

    /**
     * Whether a reminder should actually be surfaced now: it must be due and
     * the snooze gap since it was last shown must have elapsed. A last-shown
     * timestamp in the future (clock moved backwards) also suppresses it.
     */
    public static boolean shouldShow(boolean enabled, long lastBackupAtMs, long baselineAtMs,
                                     int intervalDays, long lastShownAtMs, long nowMs) {
        if (!isDue(enabled, lastBackupAtMs, baselineAtMs, intervalDays, nowMs)) return false;
        if (lastShownAtMs <= 0L) return true;
        long snooze = Math.min(SNOOZE_MS, normalizeIntervalDays(intervalDays) * DAY_MS);
        return nowMs - lastShownAtMs >= snooze;
    }

    /**
     * When the alarm should next fire, or {@code -1} if reminders are off.
     * If a reminder is already due but snoozed, the alarm is set for when the
     * snooze expires; if it is due and not snoozed the caller should surface
     * it straight away, so this returns {@code nowMs}.
     */
    public static long nextTriggerAtMs(boolean enabled, long lastBackupAtMs, long baselineAtMs,
                                       int intervalDays, long lastShownAtMs, long nowMs) {
        long dueAt = nextDueAtMs(enabled, lastBackupAtMs, baselineAtMs, intervalDays);
        if (dueAt < 0L) return -1L;
        if (nowMs < dueAt) return dueAt;
        if (shouldShow(enabled, lastBackupAtMs, baselineAtMs, intervalDays, lastShownAtMs, nowMs)) {
            return nowMs;
        }
        long snooze = Math.min(SNOOZE_MS, normalizeIntervalDays(intervalDays) * DAY_MS);
        return lastShownAtMs + snooze;
    }

    // ---- Stored state ----

    public static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
        if (enabled) {
            ensureBaseline(context, System.currentTimeMillis());
            BackupReminderReceiver.schedule(context);
        } else {
            BackupReminderReceiver.cancel(context);
        }
    }

    public static int getIntervalDays(Context context) {
        return normalizeIntervalDays(
                prefs(context).getInt(KEY_INTERVAL_DAYS, DEFAULT_INTERVAL_DAYS));
    }

    public static void setIntervalDays(Context context, int days) {
        prefs(context).edit().putInt(KEY_INTERVAL_DAYS, normalizeIntervalDays(days)).apply();
        BackupReminderReceiver.schedule(context);
    }

    public static long getLastBackupAtMs(Context context) {
        return prefs(context).getLong(KEY_LAST_BACKUP_AT_MS, 0L);
    }

    public static long getBaselineAtMs(Context context) {
        return prefs(context).getLong(KEY_BASELINE_AT_MS, 0L);
    }

    public static long getLastShownAtMs(Context context) {
        return prefs(context).getLong(KEY_LAST_SHOWN_AT_MS, 0L);
    }

    /**
     * Records the baseline the first time reminders are seen, so a user who
     * has never backed up gets a full interval before the first reminder.
     * No-op once a backup or a baseline exists.
     */
    public static void ensureBaseline(Context context, long nowMs) {
        SharedPreferences prefs = prefs(context);
        if (prefs.getLong(KEY_LAST_BACKUP_AT_MS, 0L) <= 0L
                && prefs.getLong(KEY_BASELINE_AT_MS, 0L) <= 0L) {
            prefs.edit().putLong(KEY_BASELINE_AT_MS, nowMs).apply();
        }
    }

    /** Called after a full backup export succeeds; restarts the reminder clock. */
    public static void recordSuccessfulBackup(Context context, long nowMs) {
        prefs(context).edit()
                .putLong(KEY_LAST_BACKUP_AT_MS, nowMs)
                .putLong(KEY_LAST_SHOWN_AT_MS, 0L)
                .apply();
        BackupReminderReceiver.cancelNotification(context);
        BackupReminderReceiver.schedule(context);
    }

    public static void markShown(Context context, long nowMs) {
        prefs(context).edit().putLong(KEY_LAST_SHOWN_AT_MS, nowMs).apply();
    }

    public static boolean shouldShowNow(Context context, long nowMs) {
        return shouldShow(isEnabled(context), getLastBackupAtMs(context),
                getBaselineAtMs(context), getIntervalDays(context),
                getLastShownAtMs(context), nowMs);
    }

    private static SharedPreferences prefs(Context context) {
        return ThemeHelper.getPrefs(context.getApplicationContext());
    }
}
