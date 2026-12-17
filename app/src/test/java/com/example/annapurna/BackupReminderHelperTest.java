// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Due-date logic for the periodic backup reminder (#109). Pure JVM tests. */
public class BackupReminderHelperTest {

    private static final long DAY = 24L * 60L * 60L * 1000L;
    private static final long T0 = 1_700_000_000_000L;

    @Test
    public void normalizeIntervalDays_snapsToAllowedValues() {
        assertEquals(7, BackupReminderHelper.normalizeIntervalDays(7));
        assertEquals(7, BackupReminderHelper.normalizeIntervalDays(1));
        assertEquals(7, BackupReminderHelper.normalizeIntervalDays(10));
        assertEquals(14, BackupReminderHelper.normalizeIntervalDays(11));
        assertEquals(30, BackupReminderHelper.normalizeIntervalDays(30));
        assertEquals(90, BackupReminderHelper.normalizeIntervalDays(365));
        assertEquals(30, BackupReminderHelper.normalizeIntervalDays(0));
    }

    @Test
    public void nextDueAt_countsFromLastBackup() {
        assertEquals(T0 + 30 * DAY,
                BackupReminderHelper.nextDueAtMs(true, T0, 0L, 30));
    }

    @Test
    public void nextDueAt_countsFromBaselineWhenNeverBackedUp() {
        assertEquals(T0 + 7 * DAY,
                BackupReminderHelper.nextDueAtMs(true, 0L, T0, 7));
    }

    @Test
    public void nextDueAt_prefersLastBackupOverBaseline() {
        assertEquals(T0 + 14 * DAY,
                BackupReminderHelper.nextDueAtMs(true, T0, T0 - 90 * DAY, 14));
    }

    @Test
    public void nextDueAt_noAnchorOrDisabledIsNeverDue() {
        assertEquals(-1L, BackupReminderHelper.nextDueAtMs(true, 0L, 0L, 30));
        assertEquals(-1L, BackupReminderHelper.nextDueAtMs(false, T0, T0, 30));
        assertFalse(BackupReminderHelper.isDue(true, 0L, 0L, 30, T0 + 365 * DAY));
        assertFalse(BackupReminderHelper.isDue(false, T0, 0L, 7, T0 + 365 * DAY));
    }

    @Test
    public void isDue_boundaryIsInclusive() {
        assertFalse(BackupReminderHelper.isDue(true, T0, 0L, 30, T0 + 30 * DAY - 1));
        assertTrue(BackupReminderHelper.isDue(true, T0, 0L, 30, T0 + 30 * DAY));
        assertTrue(BackupReminderHelper.isDue(true, T0, 0L, 30, T0 + 31 * DAY));
    }

    @Test
    public void shouldShow_notBeforeDue() {
        assertFalse(BackupReminderHelper.shouldShow(true, T0, 0L, 30, 0L, T0 + DAY));
    }

    @Test
    public void shouldShow_dueAndNeverShown() {
        assertTrue(BackupReminderHelper.shouldShow(true, T0, 0L, 30, 0L, T0 + 30 * DAY));
    }

    @Test
    public void shouldShow_snoozedAfterShowing() {
        long shownAt = T0 + 30 * DAY;
        assertFalse(BackupReminderHelper.shouldShow(
                true, T0, 0L, 30, shownAt, shownAt + DAY));
        assertFalse(BackupReminderHelper.shouldShow(
                true, T0, 0L, 30, shownAt, shownAt + 7 * DAY - 1));
        assertTrue(BackupReminderHelper.shouldShow(
                true, T0, 0L, 30, shownAt, shownAt + 7 * DAY));
    }

    @Test
    public void shouldShow_snoozeCappedByShortInterval() {
        // With a 7-day interval the snooze is 7 days, not longer.
        long shownAt = T0 + 7 * DAY;
        assertTrue(BackupReminderHelper.shouldShow(
                true, T0, 0L, 7, shownAt, shownAt + 7 * DAY));
    }

    @Test
    public void shouldShow_clockMovedBackwardsSuppresses() {
        long shownAt = T0 + 30 * DAY;
        assertFalse(BackupReminderHelper.shouldShow(
                true, T0, 0L, 30, shownAt, shownAt - DAY));
    }

    @Test
    public void nextTrigger_futureDueDate() {
        assertEquals(T0 + 30 * DAY, BackupReminderHelper.nextTriggerAtMs(
                true, T0, 0L, 30, 0L, T0 + DAY));
    }

    @Test
    public void nextTrigger_dueAndNotSnoozedIsNow() {
        long now = T0 + 45 * DAY;
        assertEquals(now, BackupReminderHelper.nextTriggerAtMs(
                true, T0, 0L, 30, 0L, now));
    }

    @Test
    public void nextTrigger_dueButSnoozedIsSnoozeExpiry() {
        long shownAt = T0 + 30 * DAY;
        assertEquals(shownAt + 7 * DAY, BackupReminderHelper.nextTriggerAtMs(
                true, T0, 0L, 30, shownAt, shownAt + DAY));
    }

    @Test
    public void nextTrigger_disabledOrNoAnchor() {
        assertEquals(-1L, BackupReminderHelper.nextTriggerAtMs(
                false, T0, 0L, 30, 0L, T0));
        assertEquals(-1L, BackupReminderHelper.nextTriggerAtMs(
                true, 0L, 0L, 30, 0L, T0));
    }
}
