// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.app.Application;
import android.app.NotificationManager;
import android.content.Context;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowNotificationManager;

import java.util.Calendar;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class PantryExpiryNotifierTest {

    private Context context;
    private AppDatabase db;
    private ExecutorService executor;

    @Before
    public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        db = AppDatabase.getInstance(context);
        executor = Executors.newSingleThreadExecutor();
        ThemeHelper.getPrefs(context).edit().clear().commit();
        ThemeHelper.setPantryExpiryNotificationsEnabled(context, true);
        runOffMain(() -> {
            db.pantryDao().deleteAllPantryItems();
            return null;
        });
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancelAll();
        Shadows.shadowOf(RuntimeEnvironment.getApplication())
                .grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
    }

    @After
    public void tearDown() {
        if (executor != null) executor.shutdownNow();
    }

    private <T> T runOffMain(Callable<T> task) throws Exception {
        return executor.submit(task).get();
    }

    private int checkAndNotify() throws Exception {
        return runOffMain(() -> PantryExpiryNotifier.checkAndNotify(context));
    }

    private void insert(String name, Long expiryMillis) throws Exception {
        runOffMain(() -> db.pantryDao().insertPantryItem(
                new PantryItemEntity(name, "In Stock", expiryMillis)));
    }

    private static long startOfTodayPlusDays(int days) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        calendar.add(Calendar.DAY_OF_YEAR, days);
        return calendar.getTimeInMillis();
    }

    private ShadowNotificationManager shadowNotifications() {
        return Shadows.shadowOf(context.getSystemService(NotificationManager.class));
    }

    @Test
    public void postsOneSummaryAndDoesNotRepeatOnNextCheck() throws Exception {
        insert("Milk", startOfTodayPlusDays(1));
        insert("Curd", startOfTodayPlusDays(-1));
        insert("Rice", startOfTodayPlusDays(30));
        insert("Salt", null);

        assertEquals(2, checkAndNotify());
        assertEquals(1, shadowNotifications().getAllNotifications().size());
        assertNotNull(context.getSystemService(NotificationManager.class)
                .getNotificationChannel(PantryExpiryNotifier.CHANNEL_ID));

        // Daily checks must not spam the same items again.
        assertEquals(0, checkAndNotify());
        assertEquals(1, shadowNotifications().getAllNotifications().size());
    }

    @Test
    public void toggleOffSuppressesNotification() throws Exception {
        insert("Milk", startOfTodayPlusDays(0));
        ThemeHelper.setPantryExpiryNotificationsEnabled(context, false);

        assertEquals(0, checkAndNotify());
        assertTrue(shadowNotifications().getAllNotifications().isEmpty());

        ThemeHelper.setPantryExpiryNotificationsEnabled(context, true);
        assertEquals(1, checkAndNotify());
    }

    @Test
    public void missingPermissionDoesNotConsumeDedupe() throws Exception {
        insert("Milk", startOfTodayPlusDays(0));
        Shadows.shadowOf(RuntimeEnvironment.getApplication())
                .denyPermissions(Manifest.permission.POST_NOTIFICATIONS);

        assertEquals(0, checkAndNotify());
        assertTrue(shadowNotifications().getAllNotifications().isEmpty());

        Shadows.shadowOf(RuntimeEnvironment.getApplication())
                .grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        assertEquals(1, checkAndNotify());
        assertEquals(1, shadowNotifications().getAllNotifications().size());
    }

    @Test
    public void backupRoundTripPreservesExpiryDate() throws Exception {
        long expiry = startOfTodayPlusDays(4);
        BackupHelper.BackupBundle bundle = new BackupHelper.BackupBundle();
        bundle.pantryItems.add(new PantryItemEntity("Milk", "1L", expiry));
        bundle.pantryItems.add(new PantryItemEntity("Salt", "In Stock"));

        BackupHelper.BackupBundle parsed = BackupHelper.parseBackupBundleFromJsonString(
                BackupHelper.serializeBackupBundleToJsonString(bundle));

        assertEquals(2, parsed.pantryItems.size());
        assertEquals(Long.valueOf(expiry), parsed.pantryItems.get(0).getExpiryDateMillis());
        assertNull(parsed.pantryItems.get(1).getExpiryDateMillis());
    }
}
