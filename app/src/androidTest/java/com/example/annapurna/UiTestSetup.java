// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.content.Context;
import android.os.Build;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;

/**
 * Shared setup for instrumented UI tests.
 *
 * <p>On API 33+ the app requests {@code POST_NOTIFICATIONS} at runtime
 * (pantry expiry, cooking timer, backup reminder). If that system
 * permission dialog appears while a test is running it takes window
 * focus away from the activity under test, and Espresso then fails
 * with {@code RootViewWithoutFocusException} ("Waited for the root of
 * the view hierarchy to have window focus ... for over 10 seconds").
 * Granting the permission before launching any activity means the
 * dialog is never shown.
 *
 * <p>This uses {@code UiAutomation.grantRuntimePermission} directly —
 * the same mechanism {@code GrantPermissionRule} uses internally —
 * because {@code androidx.test:rules} is not among the androidTest
 * dependencies.
 */
final class UiTestSetup {

    private UiTestSetup() {
    }

    /** Grants POST_NOTIFICATIONS to the app under test, if applicable. */
    static void grantNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        Context context = ApplicationProvider.getApplicationContext();
        try {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .grantRuntimePermission(
                            context.getPackageName(),
                            Manifest.permission.POST_NOTIFICATIONS);
        } catch (SecurityException ignored) {
            // Permission already granted, or the package does not declare
            // it on this device; either way no dialog will be shown.
        }
    }
}
