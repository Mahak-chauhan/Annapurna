// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

/**
 * Window-width breakpoints for tablet and foldable layouts.
 *
 * <p>Widths are the current window width in dp (not the physical screen), so
 * the same rules apply to split-screen, freeform windows, and a fold/unfold
 * resize. Breakpoints follow the Material window size classes: compact below
 * 600dp, medium from 600dp, and expanded from 840dp.
 */
final class AdaptiveLayout {

    static final int MEDIUM_MIN_WIDTH_DP = 600;
    static final int EXPANDED_MIN_WIDTH_DP = 840;
    /** At this width the list pane is wide enough for two recipe columns. */
    static final int WIDE_LIST_MIN_WIDTH_DP = 1200;

    private AdaptiveLayout() {
    }

    /** True when the recipe list and selected recipe sit side by side. */
    static boolean isTwoPane(int windowWidthDp) {
        return windowWidthDp >= EXPANDED_MIN_WIDTH_DP;
    }

    /**
     * Recipe grid columns for the given window width. Compact windows keep
     * the single-column phone list; medium windows get two columns; expanded
     * windows reserve part of the width for the detail pane, so the list
     * only returns to two columns on very wide windows.
     */
    static int recipeGridColumns(int windowWidthDp) {
        if (windowWidthDp < MEDIUM_MIN_WIDTH_DP) {
            return 1;
        }
        if (windowWidthDp < EXPANDED_MIN_WIDTH_DP) {
            return 2;
        }
        return windowWidthDp >= WIDE_LIST_MIN_WIDTH_DP ? 2 : 1;
    }

    /** Meal planner slot columns: one stacked column, then a 2x2 grid. */
    static int mealPlannerColumns(int windowWidthDp) {
        return windowWidthDp >= MEDIUM_MIN_WIDTH_DP ? 2 : 1;
    }
}
