// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class LocalMediaStorageHelperTest {

    private static final String AUTHORITY = "com.example.annapurna.test.media";
    private static final Uri SOURCE_URI = Uri.parse("content://" + AUTHORITY + "/item/1");

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        FakeMediaProvider.reset();
        Robolectric.buildContentProvider(FakeMediaProvider.class).create(AUTHORITY);
    }

    @Test
    public void copyUri_copiesBytesIntoPrivateFolderWithMimeExtension() throws Exception {
        byte[] data = "fake-png-bytes".getBytes(StandardCharsets.UTF_8);
        FakeMediaProvider.dataFile = writeSource(data);
        FakeMediaProvider.declaredSize = data.length;
        FakeMediaProvider.mimeType = "image/png";

        String result = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, SOURCE_URI, "photos_ok", "photo_", ".jpg", 1024);

        assertNotNull(result);
        File copied = new File(Uri.parse(result).getPath());
        assertTrue(copied.exists());
        assertEquals(new File(context.getFilesDir(), "photos_ok"), copied.getParentFile());
        assertTrue(copied.getName().startsWith("photo_"));
        assertTrue(copied.getName().endsWith(".png"));
        assertArrayEquals(data, Files.readAllBytes(copied.toPath()));
    }

    @Test
    public void copyUri_usesDefaultExtensionWhenMimeUnknown() throws Exception {
        byte[] data = "video-bytes".getBytes(StandardCharsets.UTF_8);
        FakeMediaProvider.dataFile = writeSource(data);
        FakeMediaProvider.declaredSize = -1;
        FakeMediaProvider.mimeType = null;

        String result = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, SOURCE_URI, "videos_ok", "vid_", ".mp4", 1024);

        assertNotNull(result);
        assertTrue(result.endsWith(".mp4"));
        assertArrayEquals(data, Files.readAllBytes(new File(Uri.parse(result).getPath()).toPath()));
    }

    @Test
    public void copyUri_exactlyAtCapSucceeds() throws Exception {
        byte[] data = new byte[64];
        FakeMediaProvider.dataFile = writeSource(data);
        FakeMediaProvider.declaredSize = data.length;
        FakeMediaProvider.mimeType = "image/jpeg";

        String result = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, SOURCE_URI, "photos_cap", "photo_", ".jpg", data.length);

        assertNotNull(result);
        assertEquals(data.length, new File(Uri.parse(result).getPath()).length());
    }

    @Test
    public void copyUri_declaredSizeOverCapReturnsNullWithoutCopying() throws Exception {
        FakeMediaProvider.dataFile = writeSource(new byte[10]);
        FakeMediaProvider.declaredSize = 10_000;
        FakeMediaProvider.mimeType = "image/jpeg";

        String result = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, SOURCE_URI, "photos_declared_big", "photo_", ".jpg", 100);

        assertNull(result);
        assertFolderEmptyOrMissing("photos_declared_big");
    }

    @Test
    public void copyUri_streamedSizeOverCapReturnsNullAndDeletesPartialFile() throws Exception {
        // Declared size lies low, so only the streaming guard can catch this.
        FakeMediaProvider.dataFile = writeSource(new byte[500]);
        FakeMediaProvider.declaredSize = 10;
        FakeMediaProvider.mimeType = "video/mp4";

        String result = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, SOURCE_URI, "videos_stream_big", "vid_", ".mp4", 100);

        assertNull(result);
        assertFolderEmptyOrMissing("videos_stream_big");
    }

    @Test
    public void copyUri_emptyStreamReturnsNullAndLeavesNoFile() throws Exception {
        FakeMediaProvider.dataFile = writeSource(new byte[0]);
        FakeMediaProvider.declaredSize = 0;
        FakeMediaProvider.mimeType = "image/jpeg";

        String result = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, SOURCE_URI, "photos_empty", "photo_", ".jpg", 100);

        assertNull(result);
        assertFolderEmptyOrMissing("photos_empty");
    }

    @Test
    public void copyUri_unreadableSourceReturnsNull() throws Exception {
        FakeMediaProvider.dataFile = writeSource(new byte[10]);
        FakeMediaProvider.declaredSize = 10;
        FakeMediaProvider.mimeType = "image/jpeg";
        FakeMediaProvider.failOpen = true;

        String result = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, SOURCE_URI, "photos_unreadable", "photo_", ".jpg", 100);

        assertNull(result);
        assertFolderEmptyOrMissing("photos_unreadable");
    }

    @Test
    public void copyUri_nullArgumentsReturnNull() {
        assertNull(LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                null, SOURCE_URI, "photos", "photo_", ".jpg", 100));
        assertNull(LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, null, "photos", "photo_", ".jpg", 100));
        assertNull(LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, SOURCE_URI, null, "photo_", ".jpg", 100));
        assertNull(LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                context, SOURCE_URI, "photos", null, ".jpg", 100));
    }

    @Test
    public void copyCaps_matchDocumentedLimits() {
        assertEquals(25L * 1024L * 1024L, LocalMediaStorageHelper.MAX_LOCAL_PHOTO_COPY_BYTES);
        assertEquals(250L * 1024L * 1024L, LocalMediaStorageHelper.MAX_LOCAL_VIDEO_COPY_BYTES);
    }

    private File writeSource(byte[] data) throws IOException {
        File file = tempFolder.newFile();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(data);
        }
        return file;
    }

    private void assertFolderEmptyOrMissing(String folderName) {
        File dir = new File(context.getFilesDir(), folderName);
        File[] files = dir.listFiles();
        assertTrue("expected no leftover files in " + folderName,
                files == null || files.length == 0);
    }

    /** Serves a single fake media item whose size, type and readability tests control. */
    public static class FakeMediaProvider extends ContentProvider {
        static File dataFile;
        static long declaredSize = -1;
        static String mimeType;
        static boolean failOpen;

        static void reset() {
            dataFile = null;
            declaredSize = -1;
            mimeType = null;
            failOpen = false;
        }

        @Override
        public boolean onCreate() {
            return true;
        }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection,
                            String[] selectionArgs, String sortOrder) {
            MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.SIZE});
            if (declaredSize >= 0) {
                cursor.addRow(new Object[]{declaredSize});
            } else {
                cursor.addRow(new Object[]{null});
            }
            return cursor;
        }

        @Override
        public String getType(Uri uri) {
            return mimeType;
        }

        @Override
        public AssetFileDescriptor openAssetFile(Uri uri, String mode)
                throws FileNotFoundException {
            if (failOpen || dataFile == null) {
                throw new FileNotFoundException("unreadable in test");
            }
            ParcelFileDescriptor pfd = ParcelFileDescriptor.open(
                    dataFile, ParcelFileDescriptor.MODE_READ_ONLY);
            return new AssetFileDescriptor(pfd, 0, dataFile.length());
        }

        @Override
        public Uri insert(Uri uri, ContentValues values) {
            return null;
        }

        @Override
        public int delete(Uri uri, String selection, String[] selectionArgs) {
            return 0;
        }

        @Override
        public int update(Uri uri, ContentValues values, String selection,
                          String[] selectionArgs) {
            return 0;
        }
    }
}
