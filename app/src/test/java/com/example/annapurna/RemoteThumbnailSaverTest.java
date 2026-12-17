// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RemoteThumbnailSaverTest {

    @Test
    public void remoteDetection() {
        assertTrue(RemoteThumbnailSaver.isRemoteThumbnail("https://i.ytimg.com/vi/x/hq.jpg"));
        assertTrue(RemoteThumbnailSaver.isRemoteThumbnail(" http://example.com/a.png "));
        assertFalse(RemoteThumbnailSaver.isRemoteThumbnail("file:///data/thumb.jpg"));
        assertFalse(RemoteThumbnailSaver.isRemoteThumbnail("content://media/1"));
        assertFalse(RemoteThumbnailSaver.isRemoteThumbnail(""));
        assertFalse(RemoteThumbnailSaver.isRemoteThumbnail(null));
    }

    @Test
    public void extensionMapping() {
        assertEquals(".jpg", RemoteThumbnailSaver.extensionForContentType("image/jpeg"));
        assertEquals(".jpg", RemoteThumbnailSaver.extensionForContentType("image/jpeg; charset=binary"));
        assertEquals(".png", RemoteThumbnailSaver.extensionForContentType("IMAGE/PNG"));
        assertEquals(".webp", RemoteThumbnailSaver.extensionForContentType("image/webp"));
        assertNull(RemoteThumbnailSaver.extensionForContentType("text/html"));
        assertNull(RemoteThumbnailSaver.extensionForContentType(null));
    }

    @Test
    public void nonRemoteReturnsNullWithoutNetwork() {
        assertNull(RemoteThumbnailSaver.saveThumbnailLocally(null, "https://example.com/a.jpg"));
        assertNull(RemoteThumbnailSaver.saveThumbnailLocally(null, "file:///tmp/a.jpg"));
    }
}
