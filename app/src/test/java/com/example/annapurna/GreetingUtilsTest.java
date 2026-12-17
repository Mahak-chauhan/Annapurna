// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;
import static org.junit.Assert.*;

public class GreetingUtilsTest {


    @Test
    public void testGetTimeBasedGreetingMorningRangeAndBoundary() {
        assertEquals(R.string.greeting_late_night, GreetingUtils.getTimeBasedGreetingRes(4));
        assertEquals(R.string.greeting_morning, GreetingUtils.getTimeBasedGreetingRes(5));
        assertEquals(R.string.greeting_morning, GreetingUtils.getTimeBasedGreetingRes(8));
        assertEquals(R.string.greeting_morning, GreetingUtils.getTimeBasedGreetingRes(11));
    }

    @Test
    public void testGetTimeBasedGreetingAfternoonRangeAndBoundary() {
        assertEquals(R.string.greeting_afternoon, GreetingUtils.getTimeBasedGreetingRes(12));
        assertEquals(R.string.greeting_afternoon, GreetingUtils.getTimeBasedGreetingRes(14));
        assertEquals(R.string.greeting_afternoon, GreetingUtils.getTimeBasedGreetingRes(16));
    }

    @Test
    public void testGetTimeBasedGreetingEveningRangeAndBoundary() {
        assertEquals(R.string.greeting_evening, GreetingUtils.getTimeBasedGreetingRes(17));
        assertEquals(R.string.greeting_evening, GreetingUtils.getTimeBasedGreetingRes(19));
        assertEquals(R.string.greeting_evening, GreetingUtils.getTimeBasedGreetingRes(20));
    }

    @Test
    public void testGetTimeBasedGreetingLateNightRangeAndBoundary() {
        assertEquals(R.string.greeting_late_night, GreetingUtils.getTimeBasedGreetingRes(21));
        assertEquals(R.string.greeting_late_night, GreetingUtils.getTimeBasedGreetingRes(23));
        assertEquals(R.string.greeting_late_night, GreetingUtils.getTimeBasedGreetingRes(0));
        assertEquals(R.string.greeting_late_night, GreetingUtils.getTimeBasedGreetingRes(3));
    }

    @Test
    public void testGetRandomWelcomeLineNotNull() {
        int line = GreetingUtils.getRandomWelcomeLineRes();
        assertTrue(line != 0);
    }
}
