// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.os.Bundle;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.view.ViewCompat;

/** Small helpers for consistent TalkBack behaviour in the core flows. */
public final class AccessibilityUtils {

    private AccessibilityUtils() {
    }

    /** Announces a state change without moving accessibility focus. */
    public static void announce(View view, CharSequence message) {
        if (view == null || message == null || message.length() == 0) {
            return;
        }
        view.post(() -> view.announceForAccessibility(message));
    }

    /** Marks a view as a heading for heading navigation. */
    public static void setHeading(View view) {
        if (view != null) {
            ViewCompat.setAccessibilityHeading(view, true);
        }
    }

    /** Gives a pane a title that is announced when it appears. */
    public static void setPaneTitle(View view, CharSequence title) {
        if (view != null && title != null) {
            ViewCompat.setAccessibilityPaneTitle(view, title);
        }
    }

    /** Sets the state description (for example Favorite or Purchased) where supported. */
    public static void setStateDescription(View view, CharSequence state) {
        if (view != null) {
            ViewCompat.setStateDescription(view, state);
        }
    }

    /**
     * Moves both input and accessibility focus to a view, for example when
     * Cooking Mode opens or closes and the previously focused view is hidden.
     */
    @android.annotation.SuppressLint("AccessibilityFocus")
    public static void requestAccessibilityFocus(View view) {
        if (view == null) {
            return;
        }
        view.post(() -> {
            view.requestFocus();
            view.performAccessibilityAction(
                    AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, new Bundle());
        });
    }
}
