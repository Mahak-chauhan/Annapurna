// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import androidx.annotation.StringRes;

import java.util.Calendar;
import java.util.Random;

public class GreetingUtils {

    @StringRes
    private static final int[] WELCOME_LINES = {
            R.string.welcome_line_1,
            R.string.welcome_line_2,
            R.string.welcome_line_3,
            R.string.welcome_line_4,
            R.string.welcome_line_5
    };

    public static String getTimeBasedGreeting(Context context) {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return context.getString(getTimeBasedGreetingRes(hour));
    }

    /** Returns the greeting string resource for the given hour of day (0-23). */
    @StringRes
    public static int getTimeBasedGreetingRes(int hour) {
        if (hour >= 5 && hour < 12) {
            return R.string.greeting_morning;
        } else if (hour >= 12 && hour < 17) {
            return R.string.greeting_afternoon;
        } else if (hour >= 17 && hour < 21) {
            return R.string.greeting_evening;
        } else {
            return R.string.greeting_late_night;
        }
    }

    public static String getRandomWelcomeLine(Context context) {
        return context.getString(getRandomWelcomeLineRes());
    }

    @StringRes
    public static int getRandomWelcomeLineRes() {
        int index = new Random().nextInt(WELCOME_LINES.length);
        return WELCOME_LINES[index];
    }
}
