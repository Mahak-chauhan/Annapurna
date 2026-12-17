// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.AlarmManager;
import android.app.Application;
import android.content.Context;
import android.os.SystemClock;
import android.view.ContextThemeWrapper;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlarmManager;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Controller-level restore after activity recreation: the timer resumes from its
 * original anchor and the background alert / permission flow is left untouched.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class CookingTimerRestoreTest {

    @Test
    public void restoreRunningCountdown_resumesRemainingAndSchedulesNoAlarm() {
        Context app = RuntimeEnvironment.getApplication();
        Context themed = new ContextThemeWrapper(app, R.style.Theme_Annapurna);
        TextView mainTimer = new TextView(themed);
        TextView cookingTimer = new TextView(themed);
        MaterialButton mainToggle = new MaterialButton(themed);
        MaterialButton cookingToggle = new MaterialButton(themed);
        AtomicBoolean permissionRequested = new AtomicBoolean(false);
        AtomicBoolean completionAnnounced = new AtomicBoolean(false);

        CookingTimerController controller = new CookingTimerController(
                themed, mainTimer, mainToggle, cookingTimer, cookingToggle,
                new CookingTimerController.HostCallbacks() {
                    @Override
                    public int getRecipeId() {
                        return 7;
                    }

                    @Override
                    public String getRecipeName() {
                        return "Test Recipe";
                    }

                    @Override
                    public void onRequestNotificationPermissionIfNeeded() {
                        permissionRequested.set(true);
                    }

                    @Override
                    public void onCountdownCompletedInForeground(String recipeName) {
                        completionAnnounced.set(true);
                    }
                });

        // 2:00 countdown whose last tick was 65s ago (recreation gap).
        long anchor = SystemClock.elapsedRealtime() - 65_000L;
        controller.restoreTimerState(true, true, 0L, 120L, anchor);

        assertTrue(controller.isCountdownMode());
        assertTrue(controller.isRunning());
        assertEquals(55L, controller.getCountdownRemainingSeconds());
        assertEquals(app.getString(R.string.timer_countdown_format, 0L, 55L),
                cookingTimer.getText().toString());
        assertEquals(app.getString(R.string.action_pause),
                cookingToggle.getText().toString());

        // Notifications unchanged: no new alarm, no permission request, no
        // foreground completion announcement on restore.
        AlarmManager alarmManager =
                (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        ShadowAlarmManager shadowAlarmManager = Shadows.shadowOf(alarmManager);
        assertTrue(shadowAlarmManager.getScheduledAlarms().isEmpty());
        assertFalse(permissionRequested.get());
        assertFalse(completionAnnounced.get());

        controller.destroy();
    }

    @Test
    public void restorePausedStopwatch_rendersElapsedAndStaysPaused() {
        Context app = RuntimeEnvironment.getApplication();
        Context themed = new ContextThemeWrapper(app, R.style.Theme_Annapurna);
        TextView mainTimer = new TextView(themed);
        TextView cookingTimer = new TextView(themed);
        MaterialButton mainToggle = new MaterialButton(themed);
        MaterialButton cookingToggle = new MaterialButton(themed);

        CookingTimerController controller = new CookingTimerController(
                themed, mainTimer, mainToggle, cookingTimer, cookingToggle, null);

        controller.restoreTimerState(false, false, 754L, 0L,
                SystemClock.elapsedRealtime() - 600_000L);

        assertFalse(controller.isCountdownMode());
        assertFalse(controller.isRunning());
        assertEquals(754L, controller.getSecondsElapsed());
        assertEquals(app.getString(R.string.timer_running_format, 12L, 34L),
                mainTimer.getText().toString());
        assertEquals(app.getString(R.string.action_start),
                mainToggle.getText().toString());

        controller.destroy();
    }
}
