// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Activity;
import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;

/**
 * Manages stopwatch and countdown cooking timers with background AlarmManager notification fallback.
 */
public class CookingTimerController {

    public interface HostCallbacks {
        int getRecipeId();
        String getRecipeName();
        void onRequestNotificationPermissionIfNeeded();
        void onCountdownCompletedInForeground(String recipeName);
    }

    /**
     * Pure-Java timer state machine for reliable elapsedRealtime math and unit testing.
     */
    public static class TimerState {
        private long secondsElapsed = 0L;
        private long countdownRemainingSeconds = 0L;
        private boolean countdownMode = false;
        private boolean running = false;
        private long lastTickElapsedMs = 0L;

        public void start(long nowElapsedMs) {
            lastTickElapsedMs = nowElapsedMs;
            running = true;
        }

        public void pause() {
            running = false;
        }

        public void reset() {
            secondsElapsed = 0L;
            countdownRemainingSeconds = 0L;
            countdownMode = false;
            running = false;
            lastTickElapsedMs = 0L;
        }

        public void startCountdown(int minutes, long nowElapsedMs) {
            if (minutes <= 0) return;
            countdownMode = true;
            countdownRemainingSeconds = minutes * 60L;
            lastTickElapsedMs = nowElapsedMs;
            running = true;
        }

        /**
         * Advances timer by elapsed milliseconds since last tick.
         *
         * @return true if a countdown just reached 0 during this tick.
         */
        public boolean tick(long nowElapsedMs) {
            if (!running) return false;
            long deltaSec = (nowElapsedMs - lastTickElapsedMs) / 1000L;
            if (deltaSec <= 0L) {
                return false;
            }
            lastTickElapsedMs += deltaSec * 1000L;

            if (countdownMode) {
                countdownRemainingSeconds = Math.max(0L, countdownRemainingSeconds - deltaSec);
                if (countdownRemainingSeconds == 0L) {
                    running = false;
                    countdownMode = false;
                    return true;
                }
            } else {
                secondsElapsed += deltaSec;
            }
            return false;
        }

        public boolean isCountdownMode() {
            return countdownMode;
        }

        public boolean isRunning() {
            return running;
        }

        public long getSecondsElapsed() {
            return secondsElapsed;
        }

        public long getCountdownRemainingSeconds() {
            return countdownRemainingSeconds;
        }

        public long getLastTickElapsedMs() {
            return lastTickElapsedMs;
        }

        /**
         * Restores a snapshot taken before activity recreation. For a running
         * timer, whole seconds that passed while the activity was gone are
         * applied exactly once instead of restarting from the saved value,
         * then the {@code elapsedRealtime} anchor is rebased to
         * {@code nowElapsedMs} so ticking resumes on a one-second cadence
         * from the recreation (matching the controller's delayed tick).
         * A paused timer is restored untouched. If the clock moved backwards
         * (e.g. the device rebooted), the anchor is likewise rebased to
         * {@code nowElapsedMs} so the timer resumes from the saved value
         * rather than stalling.
         *
         * @return true if a running countdown reached zero during recreation.
         *         The already-scheduled background alert covers that case, so
         *         callers must not schedule, cancel, or re-announce anything.
         */
        public boolean restore(boolean savedCountdownMode, boolean savedRunning,
                               long savedSecondsElapsed, long savedCountdownRemainingSeconds,
                               long savedLastTickElapsedMs, long nowElapsedMs) {
            secondsElapsed = Math.max(0L, savedSecondsElapsed);
            countdownRemainingSeconds = Math.max(0L, savedCountdownRemainingSeconds);
            countdownMode = savedCountdownMode && countdownRemainingSeconds > 0L;
            running = savedRunning && (countdownMode || !savedCountdownMode);
            lastTickElapsedMs = savedLastTickElapsedMs;

            if (!running) {
                return false;
            }
            if (nowElapsedMs < lastTickElapsedMs) {
                lastTickElapsedMs = nowElapsedMs;
                return false;
            }
            boolean finished = tick(nowElapsedMs);
            // Rebase the anchor to the restore time: tick() only advances it
            // by whole seconds, leaving a stale sub-second phase that would
            // make the next tick fire early relative to the resumed cadence.
            lastTickElapsedMs = nowElapsedMs;
            return finished;
        }

        public static String formatMinutesSeconds(long totalSeconds) {
            long clamped = Math.max(0L, totalSeconds);
            long mins = clamped / 60L;
            long secs = clamped % 60L;
            return String.format(Locale.US, "%02d:%02d", mins, secs);
        }
    }

    /**
     * Scans a recipe instruction line in linear time for the first cooking duration
     * (e.g. "5 minutes", "10m", "10-15 mins", "1 hour 30 min") and returns rounded minutes
     * clamped to [1, 600], or 0 if no timer duration is present.
     */
    public static int extractStepDurationMinutes(String stepText) {
        if (stepText == null || stepText.trim().isEmpty()) {
            return 0;
        }
        String lower = stepText.toLowerCase(Locale.US);
        int len = lower.length();
        int i = 0;

        while (i < len) {
            char ch = lower.charAt(i);
            if (!Character.isDigit(ch)) {
                i++;
                continue;
            }
            if (i > 0 && Character.isLetter(lower.charAt(i - 1))) {
                while (i < len && Character.isLetterOrDigit(lower.charAt(i))) i++;
                continue;
            }

            int numStart = i;
            boolean seenDot = false;
            while (i < len) {
                char c = lower.charAt(i);
                if (Character.isDigit(c)) {
                    i++;
                } else if (c == '.' && !seenDot && i + 1 < len && Character.isDigit(lower.charAt(i + 1))) {
                    seenDot = true;
                    i++;
                } else {
                    break;
                }
            }

            double numberValue;
            try {
                numberValue = Double.parseDouble(lower.substring(numStart, i));
            } catch (NumberFormatException e) {
                continue;
            }

            if (i < len && (lower.charAt(i) == '-' || lower.charAt(i) == '–' || lower.charAt(i) == '/')) {
                // In ranges like "10-15 minutes", continue to inspect the upper number right before the unit.
                i++;
                continue;
            }

            boolean attachedToNumber = (i < len && Character.isLetter(lower.charAt(i)));
            int wsStart = i;
            while (wsStart < len && Character.isWhitespace(lower.charAt(wsStart))) {
                wsStart++;
            }
            int unitStart = attachedToNumber ? i : wsStart;
            int unitEnd = unitStart;
            while (unitEnd < len && Character.isLetter(lower.charAt(unitEnd))) {
                unitEnd++;
            }
            if (unitEnd == unitStart) {
                continue;
            }
            String unit = lower.substring(unitStart, unitEnd);

            if (isHourUnit(unit, attachedToNumber)) {
                int totalMins = (int) Math.round(numberValue * 60.0);
                int extraMins = parseTrailingMinuteComponent(lower, unitEnd);
                totalMins += extraMins;
                if (totalMins > 0) {
                    return Math.min(600, totalMins);
                }
            } else if (isMinuteUnit(unit, attachedToNumber)) {
                int totalMins = (int) Math.round(numberValue);
                if (totalMins > 0) {
                    return Math.min(600, totalMins);
                }
            } else if (isSecondUnit(unit) && numberValue >= 30.0) {
                return 1;
            }
            i = unitEnd;
        }
        return 0;
    }

    private static int parseTrailingMinuteComponent(String lower, int startIdx) {
        int len = lower.length();
        int idx = startIdx;
        while (idx < len && (Character.isWhitespace(lower.charAt(idx)) || lower.charAt(idx) == ',' || lower.charAt(idx) == '&')) {
            idx++;
        }
        if (lower.startsWith("and", idx) && (idx + 3 == len || !Character.isLetterOrDigit(lower.charAt(idx + 3)))) {
            idx += 3;
            while (idx < len && Character.isWhitespace(lower.charAt(idx))) {
                idx++;
            }
        }
        if (idx >= len || !Character.isDigit(lower.charAt(idx))) {
            return 0;
        }
        int numStart = idx;
        while (idx < len && (Character.isDigit(lower.charAt(idx)) || lower.charAt(idx) == '.')) {
            idx++;
        }
        double val;
        try {
            val = Double.parseDouble(lower.substring(numStart, idx));
        } catch (NumberFormatException e) {
            return 0;
        }
        boolean attached = (idx < len && Character.isLetter(lower.charAt(idx)));
        while (idx < len && Character.isWhitespace(lower.charAt(idx))) {
            idx++;
        }
        int uEnd = idx;
        while (uEnd < len && Character.isLetter(lower.charAt(uEnd))) {
            uEnd++;
        }
        String unit = lower.substring(idx, uEnd);
        if (isMinuteUnit(unit, attached)) {
            return Math.max(0, (int) Math.round(val));
        }
        return 0;
    }

    private static boolean isHourUnit(String unit, boolean attached) {
        return "hr".equals(unit) || "hrs".equals(unit) || "hour".equals(unit) || "hours".equals(unit)
                || (attached && "h".equals(unit));
    }

    private static boolean isMinuteUnit(String unit, boolean attached) {
        return "min".equals(unit) || "mins".equals(unit) || "minute".equals(unit) || "minutes".equals(unit)
                || (attached && "m".equals(unit));
    }

    private static boolean isSecondUnit(String unit) {
        return "sec".equals(unit) || "secs".equals(unit) || "second".equals(unit) || "seconds".equals(unit);
    }

    private final Context appContext;
    private final TextView txtMainTimer;
    private final MaterialButton btnMainStart;
    private final TextView txtCookingTimer;
    private final MaterialButton btnCookingToggle;
    private final HostCallbacks callbacks;

    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final TimerState state = new TimerState();

    private final Runnable timerRunnable = new Runnable() {
        @Override
        public void run() {
            if (!state.isRunning()) return;
            boolean finished = state.tick(SystemClock.elapsedRealtime());
            renderTimerText();
            if (finished) {
                handleCountdownComplete();
                return;
            }
            timerHandler.postDelayed(this, 1000L);
        }
    };

    public CookingTimerController(
            Context context,
            TextView txtMainTimer,
            MaterialButton btnMainStart,
            TextView txtCookingTimer,
            MaterialButton btnCookingToggle,
            HostCallbacks callbacks
    ) {
        this.appContext = context.getApplicationContext();
        this.txtMainTimer = txtMainTimer;
        this.btnMainStart = btnMainStart;
        this.txtCookingTimer = txtCookingTimer;
        this.btnCookingToggle = btnCookingToggle;
        this.callbacks = callbacks;
    }

    public void toggleTimerRunning() {
        if (state.isRunning()) {
            pauseTimer();
        } else {
            startTimer();
        }
    }

    public void startTimer() {
        timerHandler.removeCallbacks(timerRunnable);
        long now = SystemClock.elapsedRealtime();
        state.start(now);
        if (state.isCountdownMode() && state.getCountdownRemainingSeconds() > 0L) {
            scheduleBackgroundAlert(now);
        }
        renderTimerText();
        announceState(R.string.announce_timer_started);
        timerHandler.postDelayed(timerRunnable, 1000L);
    }

    public void pauseTimer() {
        timerHandler.removeCallbacks(timerRunnable);
        state.pause();
        TimerAlertReceiver.cancelCountdownAlert(appContext);
        renderTimerText();
        announceState(R.string.announce_timer_paused);
    }

    public void resetTimer() {
        timerHandler.removeCallbacks(timerRunnable);
        state.reset();
        TimerAlertReceiver.cancelCountdownAlert(appContext);
        renderTimerText();
        announceState(R.string.announce_timer_reset);
    }

    public void startCountdownMinutes(int minutes) {
        if (minutes <= 0) return;
        timerHandler.removeCallbacks(timerRunnable);
        long now = SystemClock.elapsedRealtime();
        state.startCountdown(minutes, now);
        if (callbacks != null) {
            callbacks.onRequestNotificationPermissionIfNeeded();
        }
        scheduleBackgroundAlert(now);
        renderTimerText();
        AccessibilityUtils.announce(visibleTimerView(),
                appContext.getResources().getQuantityString(
                        R.plurals.announce_countdown_started_plurals, minutes, minutes));
        timerHandler.postDelayed(timerRunnable, 1000L);
    }

    public void showCustomTimerDialog(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(R.string.hint_minutes);
        int pad = (int) (16 * activity.getResources().getDisplayMetrics().density);
        FrameLayout container = new FrameLayout(activity);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input);

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.dialog_custom_timer_title)
                .setView(container)
                .setPositiveButton(R.string.action_set, (d, w) -> {
                    String raw = input.getText() != null ? input.getText().toString().trim() : "";
                    try {
                        int mins = Integer.parseInt(raw);
                        if (mins > 0 && mins <= 600) {
                            startCountdownMinutes(mins);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    public void onResume() {
        if (state.isRunning()) {
            timerHandler.removeCallbacks(timerRunnable);
            timerHandler.post(timerRunnable);
        }
    }

    // Snapshot accessors for activity saved-instance state.
    public boolean isCountdownMode() {
        return state.isCountdownMode();
    }

    public boolean isRunning() {
        return state.isRunning();
    }

    public long getSecondsElapsed() {
        return state.getSecondsElapsed();
    }

    public long getCountdownRemainingSeconds() {
        return state.getCountdownRemainingSeconds();
    }

    public long getLastTickElapsedMs() {
        return state.getLastTickElapsedMs();
    }

    /**
     * Restores a timer snapshot after activity recreation and resumes ticking if
     * it was running. Deliberately does not schedule or cancel the background
     * alert and does not request notification permission: a running countdown's
     * original AlarmManager alert is still pending at its original trigger time,
     * including when it expired while the activity was being recreated.
     */
    public void restoreTimerState(boolean countdownMode, boolean running,
                                  long secondsElapsed, long countdownRemainingSeconds,
                                  long lastTickElapsedMs) {
        timerHandler.removeCallbacks(timerRunnable);
        state.restore(countdownMode, running, secondsElapsed,
                countdownRemainingSeconds, lastTickElapsedMs, SystemClock.elapsedRealtime());
        renderTimerText();
        if (state.isRunning()) {
            timerHandler.postDelayed(timerRunnable, 1000L);
        }
    }

    public void renderTimerText() {
        String text;
        if (state.isCountdownMode()) {
            long mins = state.getCountdownRemainingSeconds() / 60L;
            long secs = state.getCountdownRemainingSeconds() % 60L;
            text = appContext.getString(R.string.timer_countdown_format, mins, secs);
        } else if (state.getSecondsElapsed() > 0L || state.isRunning()) {
            long mins = state.getSecondsElapsed() / 60L;
            long secs = state.getSecondsElapsed() % 60L;
            text = appContext.getString(R.string.timer_running_format, mins, secs);
        } else {
            text = appContext.getString(R.string.timer_initial);
        }
        txtMainTimer.setText(text);
        txtCookingTimer.setText(text);
        int toggleLabel = state.isRunning() ? R.string.action_pause : R.string.action_start;
        btnMainStart.setText(toggleLabel);
        btnCookingToggle.setText(toggleLabel);
        int toggleDescription = state.isRunning()
                ? R.string.desc_pause_timer : R.string.desc_start_timer;
        btnMainStart.setContentDescription(appContext.getString(toggleDescription));
        btnCookingToggle.setContentDescription(appContext.getString(toggleDescription));
        AccessibilityUtils.setStateDescription(btnMainStart, text);
        AccessibilityUtils.setStateDescription(btnCookingToggle, text);
    }

    private android.view.View visibleTimerView() {
        return txtCookingTimer.isShown() ? txtCookingTimer : txtMainTimer;
    }

    private void announceState(int messageRes) {
        AccessibilityUtils.announce(visibleTimerView(), appContext.getString(messageRes));
    }

    public void destroy() {
        timerHandler.removeCallbacks(timerRunnable);
    }

    private void scheduleBackgroundAlert(long nowElapsedMs) {
        int recipeId = callbacks != null ? callbacks.getRecipeId() : -1;
        String recipeName = callbacks != null ? callbacks.getRecipeName() : appContext.getString(R.string.app_name);
        long triggerAtMs = nowElapsedMs + (state.getCountdownRemainingSeconds() * 1000L);
        TimerAlertReceiver.scheduleCountdownAlert(appContext, triggerAtMs, recipeId, recipeName);
    }

    private void handleCountdownComplete() {
        TimerAlertReceiver.cancelCountdownAlert(appContext);
        renderTimerText();

        try {
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_ALARM, 85);
            tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 800);
            timerHandler.postDelayed(tg::release, 900L);
        } catch (Exception ignored) {
        }

        if (callbacks != null) {
            String recipeName = callbacks.getRecipeName();
            if (recipeName == null || recipeName.trim().isEmpty()) {
                recipeName = appContext.getString(R.string.app_name);
            }
            callbacks.onCountdownCompletedInForeground(recipeName);
        }
    }
}
