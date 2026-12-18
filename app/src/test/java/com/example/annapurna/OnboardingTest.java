// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class OnboardingTest {

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        ThemeHelper.getPrefs(context).edit().clear().commit();
    }

    @Test
    public void onboardingState_defaultsToFalse() {
        boolean completed = ThemeHelper.getPrefs(context)
                .getBoolean(OnboardingActivity.KEY_HAS_COMPLETED_ONBOARDING, false);
        assertFalse(completed);
    }

    @Test
    public void onboardingState_savesCompletedStatusCorrectly() {
        ThemeHelper.getPrefs(context).edit()
                .putBoolean(OnboardingActivity.KEY_HAS_COMPLETED_ONBOARDING, true)
                .commit();

        boolean completed = ThemeHelper.getPrefs(context)
                .getBoolean(OnboardingActivity.KEY_HAS_COMPLETED_ONBOARDING, false);
        assertTrue(completed);
    }
}
