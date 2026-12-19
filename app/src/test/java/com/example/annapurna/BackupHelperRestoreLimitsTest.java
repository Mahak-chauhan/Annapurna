// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Restore-side archive limits: path traversal entries must never write
 * outside the media directories, and entry-count, total-size and
 * compression-ratio limits must reject hostile archives without leaving
 * partially extracted media behind.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class BackupHelperRestoreLimitsTest {

    private static final String RECIPE_JSON =
            "{\"version\":3,\"recipes\":[{\"name\":\"Poha\",\"chef\":\"Mom\","
                    + "\"category\":\"Breakfast\",\"videoPath\":\"\","
                    + "\"thumbnailUrl\":\"recipe_photos/photo.jpg\"}]}";

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void zipSlipEntries_neverWriteOutsideTargetDir() throws Exception {
        String[] hostileNames = {
                "recipe_photos/../../evil.jpg",
                "recipe_photos/../evil.jpg",
                "../evil.jpg",
                "recipe_photos/sub/evil.jpg",
                "recipe_photos\\..\\evil.jpg",
                "/evil.jpg",
        };
        for (int i = 0; i < hostileNames.length; i++) {
            File caseDir = tempFolder.newFolder("case" + i);
            File targetPhotosDir = new File(caseDir, "photos");
            assertTrue(targetPhotosDir.mkdirs());

            ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
            try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
                putEntry(zos, hostileNames[i], "malicious".getBytes(StandardCharsets.UTF_8));
                putEntry(zos, BackupHelper.ZIP_BACKUP_JSON_ENTRY,
                        RECIPE_JSON.getBytes(StandardCharsets.UTF_8));
            }

            BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                    new ByteArrayInputStream(zipBuffer.toByteArray()), targetPhotosDir, null);

            // On Android 14+ the zip reader itself rejects ".." names and
            // the whole backup is refused; on the JVM the entry is skipped
            // and the recipe restores. Either way nothing may be written,
            // inside or outside the target directory.
            assertTrue("hostile entry " + hostileNames[i] + " restored "
                            + restored.recipes.size() + " recipes",
                    restored.recipes.size() <= 1);
            List<File> written = new ArrayList<>();
            collectFiles(caseDir, written);
            assertTrue("hostile entry " + hostileNames[i] + " wrote " + written,
                    written.isEmpty());
            assertFalse(new File(tempFolder.getRoot(), "evil.jpg").exists());
        }
    }

    @Test
    public void entryCountLimit_rejectsArchiveOverLimitAndCleansUp() throws Exception {
        File targetPhotosDir = tempFolder.newFolder("over_limit_photos");
        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
            putEntry(zos, "recipe_photos/photo.jpg", new byte[]{1, 2, 3});
            putEntry(zos, BackupHelper.ZIP_BACKUP_JSON_ENTRY,
                    RECIPE_JSON.getBytes(StandardCharsets.UTF_8));
            // 2 entries above plus 499 more is 501, one over the limit.
            for (int i = 0; i < 499; i++) {
                putEntry(zos, "junk/" + i + ".txt", new byte[]{1});
            }
        }

        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()), targetPhotosDir, null);

        assertEquals(0, restored.recipes.size());
        assertEquals(0, countFiles(targetPhotosDir));
    }

    @Test
    public void entryCountLimit_archiveAtLimitRestores() throws Exception {
        File targetPhotosDir = tempFolder.newFolder("at_limit_photos");
        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
            putEntry(zos, BackupHelper.ZIP_BACKUP_JSON_ENTRY,
                    RECIPE_JSON.getBytes(StandardCharsets.UTF_8));
            for (int i = 0; i < 499; i++) {
                putEntry(zos, "junk/" + i + ".txt", new byte[]{1});
            }
        }

        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()), targetPhotosDir, null);

        assertEquals(1, restored.recipes.size());
        assertEquals("Poha", restored.recipes.get(0).getName());
    }

    @Test
    public void totalUncompressedLimit_rejectsAndCleansUpExtractedMedia() throws Exception {
        File targetPhotosDir = tempFolder.newFolder("total_limit_photos");
        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
            // Two photos that are each within the per-entry cap but
            // together exceed the (test-sized) total cap.
            putZerosEntry(zos, "recipe_photos/photo.jpg", 600_000);
            putZerosEntry(zos, "recipe_photos/other.jpg", 600_000);
            putEntry(zos, BackupHelper.ZIP_BACKUP_JSON_ENTRY,
                    RECIPE_JSON.getBytes(StandardCharsets.UTF_8));
        }

        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()), targetPhotosDir, null,
                1_000_000L, Integer.MAX_VALUE);

        assertEquals(0, restored.recipes.size());
        assertEquals("partially extracted media must be removed",
                0, countFiles(targetPhotosDir));
    }

    @Test
    public void totalUncompressedLimit_countsUnknownEntriesToo() throws Exception {
        File targetPhotosDir = tempFolder.newFolder("unknown_entry_photos");
        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
            putEntry(zos, BackupHelper.ZIP_BACKUP_JSON_ENTRY,
                    RECIPE_JSON.getBytes(StandardCharsets.UTF_8));
            // An entry the restore would otherwise skip still has to be
            // decompressed, so it counts toward the total.
            putZerosEntry(zos, "junk/padding.bin", 2_000_000);
        }

        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()), targetPhotosDir, null,
                1_000_000L, Integer.MAX_VALUE);

        assertEquals(0, restored.recipes.size());
    }

    @Test
    public void compressionRatioGuard_rejectsZipBomb() throws Exception {
        File targetPhotosDir = tempFolder.newFolder("bomb_photos");
        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
            // 20 MB of zeros is within the per-photo and total caps, but
            // expands at roughly 1000:1.
            putZerosEntry(zos, "recipe_photos/photo.jpg", 20L * 1024 * 1024);
            putEntry(zos, BackupHelper.ZIP_BACKUP_JSON_ENTRY,
                    RECIPE_JSON.getBytes(StandardCharsets.UTF_8));
        }

        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()), targetPhotosDir, null);

        assertEquals(0, restored.recipes.size());
        assertEquals(0, countFiles(targetPhotosDir));
    }

    @Test
    public void compressionRatioGuard_allowsLargeIncompressibleMedia() throws Exception {
        File targetPhotosDir = tempFolder.newFolder("real_photo_photos");
        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
            // 11 MB of random bytes, like a real photo/video payload:
            // past the ratio guard's size floor but expanding at ~1:1.
            zos.putNextEntry(new ZipEntry("recipe_photos/photo.jpg"));
            byte[] chunk = new byte[64 * 1024];
            Random random = new Random(42);
            for (int i = 0; i < 176; i++) {
                random.nextBytes(chunk);
                zos.write(chunk);
            }
            zos.closeEntry();
            putEntry(zos, BackupHelper.ZIP_BACKUP_JSON_ENTRY,
                    RECIPE_JSON.getBytes(StandardCharsets.UTF_8));
        }

        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()), targetPhotosDir, null);

        assertEquals(1, restored.recipes.size());
        assertEquals(1, countFiles(targetPhotosDir));
    }

    @Test
    public void oversizedPhotoEntry_skippedButBackupRestores() throws Exception {
        File targetPhotosDir = tempFolder.newFolder("oversized_photo_photos");
        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
            // 26 MB, over the 25 MB per-photo cap. A repeated 1 MB random
            // block keeps the expansion ratio around 26:1 so only the
            // per-entry cap is exercised.
            zos.putNextEntry(new ZipEntry("recipe_photos/photo.jpg"));
            byte[] block = new byte[1024 * 1024];
            new Random(7).nextBytes(block);
            for (int i = 0; i < 26; i++) {
                zos.write(block);
            }
            zos.closeEntry();
            putEntry(zos, BackupHelper.ZIP_BACKUP_JSON_ENTRY,
                    RECIPE_JSON.getBytes(StandardCharsets.UTF_8));
        }

        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()), targetPhotosDir, null);

        assertEquals(1, restored.recipes.size());
        assertEquals(0, countFiles(targetPhotosDir));
        // The thumbnail keeps its in-archive name rather than pointing at
        // a file that was never extracted.
        assertEquals("recipe_photos/photo.jpg", restored.recipes.get(0).getThumbnailUrl());
    }

    @Test
    public void oversizedJsonEntry_rejectsBackup() throws Exception {
        File targetPhotosDir = tempFolder.newFolder("oversized_json_photos");
        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
            // Over the 16 MB backup.json cap. The ratio guard is disabled
            // through the test seam so only the JSON cap is exercised.
            putZerosEntry(zos, BackupHelper.ZIP_BACKUP_JSON_ENTRY, 17L * 1024 * 1024);
        }

        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()), targetPhotosDir, null,
                512L * 1024 * 1024, Integer.MAX_VALUE);

        assertEquals(0, restored.recipes.size());
    }

    @Test
    public void plainJsonImport_isSizeBounded() throws Exception {
        String json = "{\"version\":3,\"recipes\":[]}";
        assertEquals(json, BackupHelper.readPlainJsonBounded(
                new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))));

        InputStream oversized = new InputStream() {
            private long remaining = 17L * 1024 * 1024;

            @Override
            public int read() {
                return remaining-- > 0 ? ' ' : -1;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) {
                if (remaining <= 0) return -1;
                int count = (int) Math.min(length, remaining);
                java.util.Arrays.fill(buffer, offset, offset + count, (byte) ' ');
                remaining -= count;
                return count;
            }
        };
        assertThrows(IOException.class, () -> BackupHelper.readPlainJsonBounded(oversized));
    }

    private static void putEntry(ZipOutputStream zos, String name, byte[] content)
            throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content);
        zos.closeEntry();
    }

    private static void putZerosEntry(ZipOutputStream zos, String name, long size)
            throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        byte[] zeros = new byte[64 * 1024];
        long remaining = size;
        while (remaining > 0) {
            int count = (int) Math.min(zeros.length, remaining);
            zos.write(zeros, 0, count);
            remaining -= count;
        }
        zos.closeEntry();
    }

    private static void collectFiles(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                collectFiles(child, out);
            } else {
                out.add(child);
            }
        }
    }

    private static int countFiles(File dir) {
        List<File> files = new ArrayList<>();
        collectFiles(dir, files);
        return files.size();
    }
}
