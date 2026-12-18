// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Checks GitHub Releases API for new version availability.
 */
public final class UpdateChecker {

    private static final String GITHUB_RELEASES_API =
            "https://api.github.com/repos/ShashankS1011/Annapurna/releases/latest";
    private static final String PREF_LAST_CHECK_MS = "last_update_check_ms";
    private static final long CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L; // 12 hours

    public interface UpdateCheckCallback {
        void onResult(boolean hasUpdate, String latestVersion, String downloadUrl);
    }

    private UpdateChecker() {
    }

    public static void checkForUpdates(Context context, ExecutorService executor, UpdateCheckCallback callback) {
        if (executor == null) {
            executor = Executors.newSingleThreadExecutor();
        }
        final ExecutorService exec = executor;

        exec.execute(() -> {
            boolean hasUpdate = false;
            String latestVersion = BuildConfig.VERSION_NAME;
            String downloadUrl = AboutActivity.GITHUB_REPO + "/releases/latest";

            try {
                URL url = new URL(GITHUB_RELEASES_API);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("User-Agent", "Annapurna-Android-App");
                conn.setRequestProperty("Accept", "application/vnd.github+json");

                if (conn.getResponseCode() == 200) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream()))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            sb.append(line);
                        }
                    }
                    JSONObject json = new JSONObject(sb.toString());
                    String rawTag = json.optString("tag_name", "");
                    String htmlUrl = json.optString("html_url", downloadUrl);
                    if (!rawTag.isEmpty()) {
                        String cleanTag = rawTag.startsWith("v") ? rawTag.substring(1) : rawTag;
                        latestVersion = cleanTag;
                        downloadUrl = htmlUrl;
                        org.json.JSONArray assets = json.optJSONArray("assets");
                        if (assets != null && assets.length() > 0) {
                            JSONObject asset = assets.optJSONObject(0);
                            if (asset != null && asset.has("browser_download_url")) {
                                downloadUrl = asset.optString("browser_download_url", htmlUrl);
                            }
                        }
                        if (isNewerVersion(cleanTag, BuildConfig.VERSION_NAME)) {
                            hasUpdate = true;
                        }
                    }
                }
                conn.disconnect();
            } catch (Exception ignored) {
            }

            final boolean finalHasUpdate = hasUpdate;
            final String finalLatestVersion = latestVersion;
            final String finalDownloadUrl = downloadUrl;

            if (callback != null) {
                callback.onResult(finalHasUpdate, finalLatestVersion, finalDownloadUrl);
            }
        });
    }

    public static boolean isNewerVersion(String remoteVersion, String currentVersion) {
        if (remoteVersion == null || currentVersion == null) return false;
        String[] remoteParts = remoteVersion.trim().split("\\.");
        String[] currentParts = currentVersion.trim().split("\\.");

        int length = Math.max(remoteParts.length, currentParts.length);
        for (int i = 0; i < length; i++) {
            int remotePart = i < remoteParts.length ? parsePart(remoteParts[i]) : 0;
            int currentPart = i < currentParts.length ? parsePart(currentParts[i]) : 0;

            if (remotePart > currentPart) return true;
            if (remotePart < currentPart) return false;
        }
        return false;
    }

    private static int parsePart(String part) {
        try {
            return Integer.parseInt(part.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 0;
        }
    }
}
