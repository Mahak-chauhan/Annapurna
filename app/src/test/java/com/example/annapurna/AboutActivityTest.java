// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowToast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class AboutActivityTest {

    @Test
    public void displaysOpenSourceLicenseSummaryAndOpensDialog() {
        try (ActivityController<AboutActivity> controller = Robolectric.buildActivity(AboutActivity.class)) {
            AboutActivity activity = controller.setup().get();

            TextView summary = activity.findViewById(R.id.txtLicenseSummary);
            assertNotNull(summary);
            String text = summary.getText().toString();
            assertTrue(text.contains("MIT License"));
            assertTrue(text.contains("2026 Shashank Singh"));

            activity.findViewById(R.id.btnViewLicense).performClick();
            AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
            assertNotNull(dialog);
            assertTrue(dialog.isShowing());
            dialog.dismiss();

            activity.findViewById(R.id.cardOpenSourceLicense).performClick();
            AlertDialog cardDialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
            assertNotNull(cardDialog);
            assertTrue(cardDialog.isShowing());
            cardDialog.dismiss();
        }
    }

    @Test
    public void sourceRepoButtonLaunchesRepositoryBrowserIntent() {
        try (ActivityController<AboutActivity> controller = Robolectric.buildActivity(AboutActivity.class)) {
            AboutActivity activity = controller.setup().get();

            activity.findViewById(R.id.btnViewSourceRepo).performClick();

            Intent launched = Shadows.shadowOf(RuntimeEnvironment.getApplication())
                    .getNextStartedActivity();
            assertNotNull(launched);
            assertEquals(Intent.ACTION_VIEW, launched.getAction());
            assertEquals(Uri.parse(AboutActivity.GITHUB_REPO), launched.getData());
        }
    }

    @Test
    public void openLinkFailureShowsLocalizedToast() {
        try (ActivityController<AboutActivity> controller = Robolectric.buildActivity(AboutActivity.class)) {
            AboutActivity activity = controller.setup().get();

            activity.showOpenLinkFailedToast();

            assertEquals(activity.getString(R.string.toast_open_link_failed),
                    ShadowToast.getTextOfLatestToast());
        }
    }

    @Test
    @Config(application = Application.class, sdk = 35, qualifiers = "hi")
    public void openLinkFailureToastIsInHindiWhenHindiSelected() {
        try (ActivityController<AboutActivity> controller = Robolectric.buildActivity(AboutActivity.class)) {
            AboutActivity activity = controller.setup().get();

            activity.showOpenLinkFailedToast();

            assertEquals("लिंक नहीं खुल सका। इसे खोलने के लिए कोई ऐप नहीं मिला।",
                    ShadowToast.getTextOfLatestToast());
        }
    }
}
