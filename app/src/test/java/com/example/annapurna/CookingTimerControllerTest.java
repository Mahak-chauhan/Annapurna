// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CookingTimerControllerTest {

    @Test
    public void stopwatch_countsElapsedSecondsAcrossPauses() {
        CookingTimerController.TimerState state = new CookingTimerController.TimerState();
        state.start(10_000L);
        assertTrue(state.isRunning());
        assertFalse(state.isCountdownMode());

        // Sub-second tick does not advance
        assertFalse(state.tick(10_500L));
        assertEquals(0L, state.getSecondsElapsed());

        // 3 seconds elapsed
        assertFalse(state.tick(13_200L));
        assertEquals(3L, state.getSecondsElapsed());

        // Pause and tick should not advance
        state.pause();
        assertFalse(state.isRunning());
        assertFalse(state.tick(20_000L));
        assertEquals(3L, state.getSecondsElapsed());

        // Reset clears stopwatch state
        state.reset();
        assertEquals(0L, state.getSecondsElapsed());
        assertFalse(state.isRunning());
    }

    @Test
    public void countdown_decrementsAndCompletesAtZero() {
        CookingTimerController.TimerState state = new CookingTimerController.TimerState();
        state.startCountdown(2, 1_000L);
        assertTrue(state.isRunning());
        assertTrue(state.isCountdownMode());
        assertEquals(120L, state.getCountdownRemainingSeconds());

        assertFalse(state.tick(61_000L));
        assertEquals(60L, state.getCountdownRemainingSeconds());
        assertTrue(state.isRunning());

        // Reaching zero returns true and stops timer
        assertTrue(state.tick(121_000L));
        assertEquals(0L, state.getCountdownRemainingSeconds());
        assertFalse(state.isRunning());
        assertFalse(state.isCountdownMode());
    }

    @Test
    public void countdown_longPresetsStartAtExpectedDuration() {
        CookingTimerController.TimerState twenty = new CookingTimerController.TimerState();
        twenty.startCountdown(20, 1_000L);
        assertTrue(twenty.isRunning());
        assertTrue(twenty.isCountdownMode());
        assertEquals(1_200L, twenty.getCountdownRemainingSeconds());
        assertEquals("20:00", CookingTimerController.TimerState.formatMinutesSeconds(
                twenty.getCountdownRemainingSeconds()));

        CookingTimerController.TimerState thirty = new CookingTimerController.TimerState();
        thirty.startCountdown(30, 1_000L);
        assertTrue(thirty.isRunning());
        assertTrue(thirty.isCountdownMode());
        assertEquals(1_800L, thirty.getCountdownRemainingSeconds());
        assertEquals("30:00", CookingTimerController.TimerState.formatMinutesSeconds(
                thirty.getCountdownRemainingSeconds()));
    }

    @Test
    public void restore_runningStopwatch_appliesRecreationGapWithoutRestarting() {
        CookingTimerController.TimerState before = new CookingTimerController.TimerState();
        before.start(10_000L);
        assertFalse(before.tick(13_400L));
        assertEquals(3L, before.getSecondsElapsed());

        // Activity recreated 7s after the snapshot; the gap counts once and the
        // sub-second remainder (anchor at 13_000) is preserved.
        CookingTimerController.TimerState restored = new CookingTimerController.TimerState();
        assertFalse(restored.restore(before.isCountdownMode(), before.isRunning(),
                before.getSecondsElapsed(), before.getCountdownRemainingSeconds(),
                before.getLastTickElapsedMs(), 20_400L));
        assertTrue(restored.isRunning());
        assertFalse(restored.isCountdownMode());
        assertEquals(10L, restored.getSecondsElapsed());

        // Ticking continues from the restored anchor, not from zero or double-counted.
        assertFalse(restored.tick(21_399L));
        assertEquals(10L, restored.getSecondsElapsed());
        assertFalse(restored.tick(21_400L));
        assertEquals(11L, restored.getSecondsElapsed());
    }

    @Test
    public void restore_runningCountdown_decrementsByRecreationGap() {
        CookingTimerController.TimerState restored = new CookingTimerController.TimerState();
        // 2:00 countdown saved at t=1_000, restored at t=66_000.
        assertFalse(restored.restore(true, true, 0L, 120L, 1_000L, 66_000L));
        assertTrue(restored.isCountdownMode());
        assertTrue(restored.isRunning());
        assertEquals(55L, restored.getCountdownRemainingSeconds());
    }

    @Test
    public void restore_pausedTimer_ignoresRecreationGap() {
        CookingTimerController.TimerState countdown = new CookingTimerController.TimerState();
        assertFalse(countdown.restore(true, false, 0L, 90L, 5_000L, 600_000L));
        assertTrue(countdown.isCountdownMode());
        assertFalse(countdown.isRunning());
        assertEquals(90L, countdown.getCountdownRemainingSeconds());

        CookingTimerController.TimerState stopwatch = new CookingTimerController.TimerState();
        assertFalse(stopwatch.restore(false, false, 42L, 0L, 5_000L, 600_000L));
        assertFalse(stopwatch.isRunning());
        assertEquals(42L, stopwatch.getSecondsElapsed());
    }

    @Test
    public void restore_countdownExpiredDuringRecreation_stopsAndClearsMode() {
        CookingTimerController.TimerState restored = new CookingTimerController.TimerState();
        assertTrue(restored.restore(true, true, 0L, 30L, 1_000L, 45_000L));
        assertEquals(0L, restored.getCountdownRemainingSeconds());
        assertFalse(restored.isRunning());
        assertFalse(restored.isCountdownMode());
    }

    @Test
    public void restore_clockMovedBackwards_rebasesAnchorAndKeepsSavedValue() {
        CookingTimerController.TimerState restored = new CookingTimerController.TimerState();
        // elapsedRealtime reset (e.g. reboot): resume from the saved value.
        assertFalse(restored.restore(true, true, 0L, 120L, 900_000L, 2_000L));
        assertTrue(restored.isRunning());
        assertEquals(120L, restored.getCountdownRemainingSeconds());
        assertFalse(restored.tick(7_000L));
        assertEquals(115L, restored.getCountdownRemainingSeconds());
    }

    @Test
    public void restore_invalidSnapshot_isClampedToStoppedTimer() {
        CookingTimerController.TimerState restored = new CookingTimerController.TimerState();
        assertFalse(restored.restore(true, true, -5L, 0L, 1_000L, 2_000L));
        assertFalse(restored.isCountdownMode());
        assertFalse(restored.isRunning());
        assertEquals(0L, restored.getSecondsElapsed());
        assertEquals(0L, restored.getCountdownRemainingSeconds());
    }

    @Test
    public void formatMinutesSeconds_formatsZeroPaddedMinutesAndSeconds() {
        assertEquals("00:00", CookingTimerController.TimerState.formatMinutesSeconds(0));
        assertEquals("00:09", CookingTimerController.TimerState.formatMinutesSeconds(9));
        assertEquals("01:05", CookingTimerController.TimerState.formatMinutesSeconds(65));
        assertEquals("10:00", CookingTimerController.TimerState.formatMinutesSeconds(600));
        assertEquals("00:00", CookingTimerController.TimerState.formatMinutesSeconds(-5));
    }

    @Test
    public void extractStepDurationMinutes_detectsMinutesHoursAndRanges() {
        assertEquals(5, CookingTimerController.extractStepDurationMinutes(
                "Toss gently and set aside for 5 minutes."));
        assertEquals(15, CookingTimerController.extractStepDurationMinutes(
                "Simmer covered on low heat for 10-15 mins until tender."));
        assertEquals(10, CookingTimerController.extractStepDurationMinutes(
                "Steep masala for 10m before straining."));
        assertEquals(90, CookingTimerController.extractStepDurationMinutes(
                "Soak overnight or rest for 1 hour 30 minutes."));
        assertEquals(90, CookingTimerController.extractStepDurationMinutes(
                "Marinate for 1.5 hrs."));
        assertEquals(1, CookingTimerController.extractStepDurationMinutes(
                "Whisk briskly for 45 seconds."));
        assertEquals(0, CookingTimerController.extractStepDurationMinutes(
                "Rinse quickly for 15 seconds."));
        assertEquals(0, CookingTimerController.extractStepDurationMinutes(
                "Add 250 ml milk and 2 cups flour."));
        assertEquals(0, CookingTimerController.extractStepDurationMinutes(""));
    }
}
