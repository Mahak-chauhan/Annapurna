// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Set;

/**
 * Pure expiry-window and de-duplication logic for pantry expiry notifications.
 *
 * <p>An item is reported at most twice for a given expiry date: once when it
 * enters the "expiring soon" window and once after it has expired. Editing
 * the expiry date produces a new signature, so a corrected date can be
 * reported again. Daily checks therefore never re-notify the same state.
 */
public final class PantryExpiryUtil {

    /** Items expiring within this many days (or already expired) are reported. */
    public static final int EXPIRY_WINDOW_DAYS = 3;

    public static final long DAY_MILLIS = 24L * 60L * 60L * 1000L;

    /** Local hour at which the daily periodic check runs. */
    public static final int DAILY_CHECK_HOUR = 9;

    private PantryExpiryUtil() {
    }

    /** Latest expiry timestamp (inclusive) that a check at {@code nowMillis} reports. */
    public static long expiryThresholdMillis(long nowMillis) {
        return nowMillis + EXPIRY_WINDOW_DAYS * DAY_MILLIS;
    }

    public static boolean isExpiringSoonOrExpired(PantryItemEntity item, long nowMillis) {
        if (item == null || !item.isAvailable() || item.getExpiryDateMillis() == null) {
            return false;
        }
        return item.getExpiryDateMillis() <= expiryThresholdMillis(nowMillis);
    }

    public static boolean isExpired(PantryItemEntity item, long nowMillis) {
        return item != null
                && item.getExpiryDateMillis() != null
                && item.getExpiryDateMillis() < startOfDayMillis(nowMillis);
    }

    /**
     * Stable identity of one notification state for an item. The stage flips
     * from {@code soon} to {@code expired} once the expiry day has passed,
     * which is the only way the same expiry date is reported a second time.
     */
    public static String notificationSignature(PantryItemEntity item, long nowMillis) {
        if (item == null || item.getExpiryDateMillis() == null) return "";
        String stage = isExpired(item, nowMillis) ? "expired" : "soon";
        return item.getId() + ":" + item.getExpiryDateMillis() + ":" + stage;
    }

    /**
     * Items that should be included in a notification now: available, inside
     * the expiry window, and not already notified in their current state.
     */
    public static List<PantryItemEntity> selectItemsToNotify(
            List<PantryItemEntity> items, long nowMillis, Set<String> alreadyNotified) {
        List<PantryItemEntity> result = new ArrayList<>();
        if (items == null) return result;
        for (PantryItemEntity item : items) {
            if (!isExpiringSoonOrExpired(item, nowMillis)) continue;
            if (alreadyNotified != null
                    && alreadyNotified.contains(notificationSignature(item, nowMillis))) {
                continue;
            }
            result.add(item);
        }
        return result;
    }

    /**
     * Signatures worth keeping after a check: only those still belonging to a
     * current item, so deleted items or superseded expiry dates do not
     * accumulate in preferences forever.
     */
    public static java.util.Set<String> retainCurrentSignatures(
            List<PantryItemEntity> currentItems, long nowMillis, Set<String> signatures) {
        java.util.Set<String> retained = new java.util.HashSet<>();
        if (currentItems == null || signatures == null) return retained;
        for (PantryItemEntity item : currentItems) {
            if (item == null || item.getExpiryDateMillis() == null) continue;
            // Keep both stages for a current expiry date: the "soon" record
            // must survive until the item expires, and vice versa.
            String soon = item.getId() + ":" + item.getExpiryDateMillis() + ":soon";
            String expired = item.getId() + ":" + item.getExpiryDateMillis() + ":expired";
            if (signatures.contains(soon)) retained.add(soon);
            if (signatures.contains(expired)) retained.add(expired);
        }
        return retained;
    }

    public static long startOfDayMillis(long millis) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(millis);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    /** Next local {@link #DAILY_CHECK_HOUR}:00 strictly after {@code nowMillis}. */
    public static long nextDailyCheckMillis(long nowMillis) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(nowMillis);
        calendar.set(Calendar.HOUR_OF_DAY, DAILY_CHECK_HOUR);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        if (calendar.getTimeInMillis() <= nowMillis) {
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }
        return calendar.getTimeInMillis();
    }
}
