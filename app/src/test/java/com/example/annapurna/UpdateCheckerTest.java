// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class UpdateCheckerTest {

    @Test
    public void isNewerVersion_detectsNewerVersionsCorrectly() {
        assertTrue(UpdateChecker.isNewerVersion("2.9.3", "2.9.2"));
        assertTrue(UpdateChecker.isNewerVersion("3.0.0", "2.9.2"));
        assertTrue(UpdateChecker.isNewerVersion("2.10.0", "2.9.2"));

        assertFalse(UpdateChecker.isNewerVersion("2.9.2", "2.9.2"));
        assertFalse(UpdateChecker.isNewerVersion("2.9.1", "2.9.2"));
        assertFalse(UpdateChecker.isNewerVersion("2.8.0", "2.9.2"));
    }

    @Test
    public void isAllowedUrl_onlyAllowsHttpsGitHubHosts() {
        assertTrue(UpdateChecker.isAllowedUrl(
                "https://api.github.com/repos/ShashankS1011/Annapurna/releases/latest"));
        assertTrue(UpdateChecker.isAllowedUrl(
                "https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/Annapurna-v2.12.2.apk"));
        assertTrue(UpdateChecker.isAllowedUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/1/Annapurna.apk"));

        assertFalse(UpdateChecker.isAllowedUrl("http://github.com/ShashankS1011/Annapurna"));
        assertFalse(UpdateChecker.isAllowedUrl("https://github.com.evil.example/Annapurna.apk"));
        assertFalse(UpdateChecker.isAllowedUrl("https://evil.example/Annapurna.apk"));
        assertFalse(UpdateChecker.isAllowedUrl(""));
        assertFalse(UpdateChecker.isAllowedUrl(null));
        assertFalse(UpdateChecker.isAllowedUrl("not a url"));
    }

    @Test
    public void selectApkDownloadUrl_prefersUniversalOverSplitsAndNonApkAssets() throws Exception {
        JSONArray assets = new JSONArray("["
                + "{\"name\":\"SHA256SUMS.txt\",\"browser_download_url\":"
                + "\"https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/SHA256SUMS.txt\"},"
                + "{\"name\":\"Annapurna-v2.12.2-arm64-v8a.apk\",\"browser_download_url\":"
                + "\"https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/Annapurna-v2.12.2-arm64-v8a.apk\"},"
                + "{\"name\":\"Annapurna-v2.12.2.apk\",\"browser_download_url\":"
                + "\"https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/Annapurna-v2.12.2.apk\"}"
                + "]");

        assertEquals(
                "https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/Annapurna-v2.12.2.apk",
                UpdateChecker.selectApkDownloadUrl(assets));
    }

    @Test
    public void selectApkDownloadUrl_fallsBackToFirstSplitAndRejectsForeignHosts() throws Exception {
        JSONArray splitsOnly = new JSONArray("["
                + "{\"name\":\"Annapurna-v2.12.2-x86_64.apk\",\"browser_download_url\":"
                + "\"https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/Annapurna-v2.12.2-x86_64.apk\"},"
                + "{\"name\":\"Annapurna-v2.12.2-arm64-v8a.apk\",\"browser_download_url\":"
                + "\"https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/Annapurna-v2.12.2-arm64-v8a.apk\"}"
                + "]");
        assertEquals(
                "https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/Annapurna-v2.12.2-x86_64.apk",
                UpdateChecker.selectApkDownloadUrl(splitsOnly));

        JSONArray foreignHost = new JSONArray("["
                + "{\"name\":\"Annapurna-v2.12.2.apk\",\"browser_download_url\":"
                + "\"https://evil.example/Annapurna-v2.12.2.apk\"}"
                + "]");
        assertNull(UpdateChecker.selectApkDownloadUrl(foreignHost));
        assertNull(UpdateChecker.selectApkDownloadUrl(null));
        assertNull(UpdateChecker.selectApkDownloadUrl(new JSONArray()));
    }
}
