// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class ImportHistoryStoreTest {

    @Test
    public void encodeDecodeRoundTripKeepsOrderAndFields() {
        List<ImportHistoryStore.Entry> entries = Arrays.asList(
                new ImportHistoryStore.Entry(7, "Paneer", "https://youtu.be/abc", "YOUTUBE", 123L),
                new ImportHistoryStore.Entry(3, "Dal", "https://example.com/dal", "WEB", 99L));
        List<ImportHistoryStore.Entry> decoded = ImportHistoryStore.decode(ImportHistoryStore.encode(entries));
        assertEquals(2, decoded.size());
        assertEquals(7, decoded.get(0).recipeId);
        assertEquals("Paneer", decoded.get(0).title);
        assertEquals("https://example.com/dal", decoded.get(1).url);
        assertEquals(99L, decoded.get(1).importedAtMillis);
    }

    @Test
    public void decodeSkipsBadEntriesAndGarbage() {
        assertTrue(ImportHistoryStore.decode("not json").isEmpty());
        assertTrue(ImportHistoryStore.decode("").isEmpty());
        String raw = "[{\"recipeId\":0,\"url\":\"https://x.co\"},"
                + "{\"recipeId\":5,\"url\":\"file:///tmp/a\"},"
                + "{\"recipeId\":6,\"url\":\"https://x.co/r\",\"title\":\"Ok\"}]";
        List<ImportHistoryStore.Entry> decoded = ImportHistoryStore.decode(raw);
        assertEquals(1, decoded.size());
        assertEquals(6, decoded.get(0).recipeId);
    }

    @Test
    public void isImportUrlOnlyWebLinks() {
        assertTrue(ImportHistoryStore.isImportUrl("https://youtube.com/watch?v=1"));
        assertTrue(ImportHistoryStore.isImportUrl("http://example.com"));
        assertFalse(ImportHistoryStore.isImportUrl("content://media/1"));
        assertFalse(ImportHistoryStore.isImportUrl(null));
        assertFalse(ImportHistoryStore.isImportUrl(""));
    }
}
