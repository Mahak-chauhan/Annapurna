// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdaptiveLayoutTest {

    @Test
    public void compactWindows_keepSingleColumnPhoneLayout() {
        assertFalse(AdaptiveLayout.isTwoPane(360));
        assertFalse(AdaptiveLayout.isTwoPane(599));
        assertEquals(1, AdaptiveLayout.recipeGridColumns(360));
        assertEquals(1, AdaptiveLayout.recipeGridColumns(599));
        assertEquals(1, AdaptiveLayout.mealPlannerColumns(360));
        assertEquals(1, AdaptiveLayout.mealPlannerColumns(599));
    }

    @Test
    public void mediumWindows_useTwoColumnsWithoutDetailPane() {
        assertFalse(AdaptiveLayout.isTwoPane(600));
        assertFalse(AdaptiveLayout.isTwoPane(839));
        assertEquals(2, AdaptiveLayout.recipeGridColumns(600));
        assertEquals(2, AdaptiveLayout.recipeGridColumns(839));
        assertEquals(2, AdaptiveLayout.mealPlannerColumns(600));
        assertEquals(2, AdaptiveLayout.mealPlannerColumns(839));
    }

    @Test
    public void expandedWindows_showListDetailAndPlannerGrid() {
        assertTrue(AdaptiveLayout.isTwoPane(840));
        assertTrue(AdaptiveLayout.isTwoPane(1280));
        // The detail pane takes part of the width, so the list stays in one
        // readable column until the window is very wide.
        assertEquals(1, AdaptiveLayout.recipeGridColumns(840));
        assertEquals(1, AdaptiveLayout.recipeGridColumns(1199));
        assertEquals(2, AdaptiveLayout.recipeGridColumns(1200));
        assertEquals(2, AdaptiveLayout.mealPlannerColumns(840));
        assertEquals(2, AdaptiveLayout.mealPlannerColumns(1280));
    }

    @Test
    public void degenerateWidths_fallBackToCompact() {
        assertFalse(AdaptiveLayout.isTwoPane(0));
        assertEquals(1, AdaptiveLayout.recipeGridColumns(0));
        assertEquals(1, AdaptiveLayout.mealPlannerColumns(0));
    }
}
