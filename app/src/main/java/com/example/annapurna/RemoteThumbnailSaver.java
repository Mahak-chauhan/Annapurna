// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Downloads an imported video thumbnail into app private storage so the
 * recipe keeps its picture offline and after signed CDN links expire.
 * Returns null on any failure; callers keep the remote URL as fallback.
 */
public final class RemoteThumbnailSaver {

    static final long MAX_THUMBNAIL_BYTES = 5L * 1024L * 1024L;

    private RemoteThumbnailSaver() {
    }

    public static boolean isRemoteThumbnail(String url) {
        if (url == null) return false;
        String trimmed = url.trim().toLowerCase(Locale.ROOT);
        return trimmed.startsWith("https://") || trimmed.startsWith("http://");
    }

    /** Extension for an image content type, or null when not an image we accept. */
    static String extensionForContentType(String contentType) {
        if (contentType == null) return null;
        String type = contentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        switch (type) {
            case "image/jpeg":
            case "image/jpg":
                return ".jpg";
            case "image/png":
                return ".png";
            case "image/webp":
                return ".webp";
            case "image/gif":
                return ".gif";
            default:
                return null;
        }
    }

    /** Blocking download. Call off the main thread. */
    public static String saveThumbnailLocally(Context context, String remoteUrl) {
        if (context == null || !isRemoteThumbnail(remoteUrl)) return null;
        HttpURLConnection connection = null;
        File destFile = null;
        try {
            connection = (HttpURLConnection) new URL(remoteUrl.trim()).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Annapurna");
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            String ext = extensionForContentType(connection.getContentType());
            if (ext == null) ext = ".jpg";
            long declared = connection.getContentLengthLong();
            if (declared > MAX_THUMBNAIL_BYTES) return null;

            File dir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
            if (!dir.exists() && !dir.mkdirs()) return null;
            destFile = new File(dir, "thumb_" + System.currentTimeMillis() + ext);

            long copied = 0L;
            try (InputStream in = connection.getInputStream();
                 FileOutputStream out = new FileOutputStream(destFile)) {
                byte[] buf = new byte[16 * 1024];
                int read;
                while ((read = in.read(buf)) != -1) {
                    copied += read;
                    if (copied > MAX_THUMBNAIL_BYTES) {
                        out.close();
                        //noinspection ResultOfMethodCallIgnored
                        destFile.delete();
                        return null;
                    }
                    out.write(buf, 0, read);
                }
                out.flush();
            }
            if (copied == 0L) {
                //noinspection ResultOfMethodCallIgnored
                destFile.delete();
                return null;
            }
            return Uri.fromFile(destFile).toString();
        } catch (Exception ignored) {
            if (destFile != null && destFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destFile.delete();
            }
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
