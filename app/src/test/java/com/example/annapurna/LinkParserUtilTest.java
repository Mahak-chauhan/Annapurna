// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import java.util.Locale;

import static org.junit.Assert.*;

public class LinkParserUtilTest {

    private static final String VIDEO_ID = "dQw4w9WgXcQ";
    private static final String CANONICAL_YOUTUBE = "https://www.youtube.com/watch?v=" + VIDEO_ID;

    @Test
    public void testExtractUrl() {
        String input = "Check out this recipe at https://www.youtube.com/watch?v=dQw4w9WgXcQ for delicious food!";
        String url = LinkParserUtil.extractUrl(input);
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", url);
    }

    @Test
    public void testExtractUrlStripsShareTextPunctuation() {
        assertEquals(CANONICAL_YOUTUBE,
                LinkParserUtil.extractUrl("Watch this: (" + CANONICAL_YOUTUBE + ")"));
        assertEquals(CANONICAL_YOUTUBE,
                LinkParserUtil.extractUrl("Watch this: \"" + CANONICAL_YOUTUBE + "\"."));
        assertEquals("https://youtu.be/" + VIDEO_ID + "?si=abc123",
                LinkParserUtil.extractUrl("Try it!! https://youtu.be/" + VIDEO_ID + "?si=abc123..."));
        assertEquals("https://www.instagram.com/reel/C9xYz123abc/?igsh=xyz",
                LinkParserUtil.extractUrl("[recipe](https://www.instagram.com/reel/C9xYz123abc/?igsh=xyz)"));
        // Balanced closing bracket is part of the URL and must be kept
        assertEquals("https://example.com/wiki/Dal_(food)",
                LinkParserUtil.extractUrl("(see https://example.com/wiki/Dal_(food))"));
    }

    @Test
    public void testDetectSource() {
        assertEquals(LinkParserUtil.SOURCE_YOUTUBE, LinkParserUtil.detectSource(CANONICAL_YOUTUBE));
        assertEquals(LinkParserUtil.SOURCE_YOUTUBE, LinkParserUtil.detectSource("https://youtu.be/" + VIDEO_ID));
        assertEquals(LinkParserUtil.SOURCE_YOUTUBE, LinkParserUtil.detectSource("https://music.youtube.com/watch?v=" + VIDEO_ID));
        assertEquals(LinkParserUtil.SOURCE_YOUTUBE, LinkParserUtil.detectSource("m.youtube.com/shorts/" + VIDEO_ID));
        assertEquals(LinkParserUtil.SOURCE_INSTAGRAM, LinkParserUtil.detectSource("https://www.instagram.com/reel/C9xYz123abc/"));
        assertEquals(LinkParserUtil.SOURCE_LOCAL, LinkParserUtil.detectSource("content://media/external/video/media/123"));
        assertEquals(LinkParserUtil.SOURCE_LOCAL, LinkParserUtil.detectSource(null));
    }

    @Test
    public void testDetectSourceRejectsSubstringHosts() {
        // Host lookalikes and social names buried in another site's path/query are not social links
        assertEquals(LinkParserUtil.SOURCE_LOCAL,
                LinkParserUtil.detectSource("https://notyoutube.com/watch?v=" + VIDEO_ID));
        assertEquals(LinkParserUtil.SOURCE_LOCAL,
                LinkParserUtil.detectSource("https://youtube.com.evil.example/watch?v=" + VIDEO_ID));
        assertEquals(LinkParserUtil.SOURCE_LOCAL,
                LinkParserUtil.detectSource("https://evil.example/youtube.com/watch?v=" + VIDEO_ID));
        assertEquals(LinkParserUtil.SOURCE_LOCAL,
                LinkParserUtil.detectSource("https://example.com/recipe?next=instagram.com/reel/C9xYz123abc"));
        assertEquals(LinkParserUtil.SOURCE_LOCAL,
                LinkParserUtil.detectSource("https://instagram.com@evil.example/reel/C9xYz123abc/"));
        assertNull(LinkParserUtil.extractYouTubeId("https://evil.example/shorts/" + VIDEO_ID));
        assertFalse(LinkParserUtil.isUnsupportedSocialUrl("https://youtube.com.evil.example/@chef"));
        assertEquals(LinkParserUtil.SOURCE_LOCAL,
                LinkParserUtil.detectSource("youtube.com.evil.example/watch?v=" + VIDEO_ID));
    }

    @Test
    public void testDetectSourceLocaleIndependent() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(LinkParserUtil.SOURCE_INSTAGRAM, LinkParserUtil.detectSource("HTTPS://INSTAGRAM.COM/reel/C9xYz123abc"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    public void testIsAllowedEmbedUri() {
        assertTrue(LinkParserUtil.isAllowedEmbedUri("https://www.youtube-nocookie.com/embed/abc123"));
        assertTrue(LinkParserUtil.isAllowedEmbedUri("https://www.youtube.com/watch?v=abc123"));
        assertTrue(LinkParserUtil.isAllowedEmbedUri("https://youtu.be/abc123"));
        assertTrue(LinkParserUtil.isAllowedEmbedUri("https://www.instagram.com/reel/abc123/embed"));

        assertFalse(LinkParserUtil.isAllowedEmbedUri("http://www.youtube.com/watch?v=abc123"));
        assertFalse(LinkParserUtil.isAllowedEmbedUri("https://evil.example.com/youtube.com"));
        assertFalse(LinkParserUtil.isAllowedEmbedUri("javascript:alert(1)"));
        assertFalse(LinkParserUtil.isAllowedEmbedUri("file:///etc/passwd"));
        assertFalse(LinkParserUtil.isAllowedEmbedUri(null));
    }

    @Test
    public void testExtractYouTubeIdFromAllVariants() {
        String[] variants = {
                "https://www.youtube.com/watch?v=" + VIDEO_ID,
                "https://youtube.com/watch?feature=share&v=" + VIDEO_ID + "&t=42s",
                "http://www.youtube.com/watch?v=" + VIDEO_ID + "&list=PL123&utm_source=share",
                "https://youtu.be/" + VIDEO_ID + "?si=tracking123",
                "https://www.youtu.be/" + VIDEO_ID,
                "https://youtube.com/shorts/" + VIDEO_ID + "?feature=share",
                "https://www.youtube.com/live/" + VIDEO_ID + "?si=abc",
                "https://m.youtube.com/watch?v=" + VIDEO_ID,
                "https://m.youtube.com/shorts/" + VIDEO_ID,
                "https://music.youtube.com/watch?v=" + VIDEO_ID + "&si=abc",
                "https://www.youtube.com/embed/" + VIDEO_ID + "?rel=0",
                "https://www.youtube-nocookie.com/embed/" + VIDEO_ID,
                "www.youtube.com/watch?v=" + VIDEO_ID,
                "youtu.be/" + VIDEO_ID,
                "Check this out https://youtu.be/" + VIDEO_ID + "?si=xyz!",
        };
        for (String variant : variants) {
            assertEquals(variant, VIDEO_ID, LinkParserUtil.extractYouTubeId(variant));
            assertTrue(variant, LinkParserUtil.isValidYouTubeVideoUrl(variant));
            assertEquals(variant, CANONICAL_YOUTUBE, LinkParserUtil.normalizeWebUrl(variant));
        }
    }

    @Test
    public void testYouTubeIdMustBeExactlyElevenCharacters() {
        assertNull(LinkParserUtil.extractYouTubeId("https://www.youtube.com/watch?v=abc123"));
        assertNull(LinkParserUtil.extractYouTubeId("https://www.youtube.com/watch?v=" + VIDEO_ID + "x"));
        assertNull(LinkParserUtil.extractYouTubeId("https://youtu.be/" + VIDEO_ID + "x"));
        assertNull(LinkParserUtil.extractYouTubeId("https://youtube.com/shorts/short"));
        assertNull(LinkParserUtil.extractYouTubeId("https://www.youtube.com/watch?v=dQw4w9WgXc!"));
        assertNull(LinkParserUtil.extractYouTubeId("https://www.youtube.com/watch"));
        assertNull(LinkParserUtil.getCanonicalYouTubeUrl("abc123"));
        assertNull(LinkParserUtil.getYouTubeThumbnailUrl(VIDEO_ID + "x"));
        assertEquals("", LinkParserUtil.getYouTubeEmbedHtml("abc123"));
        assertNull(LinkParserUtil.getYouTubeOEmbedUrl("https://youtu.be/abc123"));
    }

    @Test
    public void testInstagramVariantsCanonicalise() {
        assertEquals("https://www.instagram.com/p/C9xYz123abc/",
                LinkParserUtil.normalizeWebUrl("https://www.instagram.com/p/C9xYz123abc/?igsh=MzRlODBiNWFlZA=="));
        assertEquals("https://www.instagram.com/reel/C9xYz123abc/",
                LinkParserUtil.normalizeWebUrl("https://www.instagram.com/reel/C9xYz123abc/?igsh=xyz&utm_medium=share"));
        assertEquals("https://www.instagram.com/reel/C9xYz123abc/",
                LinkParserUtil.normalizeWebUrl("https://instagram.com/reels/C9xYz123abc/"));
        assertEquals("https://www.instagram.com/tv/C9xYz123abc/",
                LinkParserUtil.normalizeWebUrl("https://m.instagram.com/tv/C9xYz123abc/?igsh=xyz"));
        assertEquals("https://www.instagram.com/reel/C9xYz123abc/",
                LinkParserUtil.normalizeWebUrl("https://www.instagram.com/grandma.kitchen/reel/C9xYz123abc/?igsh=xyz"));
        assertEquals("https://www.instagram.com/reel/C9xYz123abc/",
                LinkParserUtil.normalizeWebUrl("https://www.instagram.com/share/reel/C9xYz123abc/?igsh=xyz"));
        assertEquals("https://www.instagram.com/p/C9xYz123abc/",
                LinkParserUtil.normalizeWebUrl("instagram.com/p/C9xYz123abc?igsh=xyz"));
        assertEquals("https://www.instagram.com/reel/C9xYz123abc/",
                LinkParserUtil.buildCleanInstagramPostUrl(
                        "Shared from Instagram https://www.instagram.com/reels/C9xYz123abc/?igsh=xyz."));
        assertTrue(LinkParserUtil.isValidInstagramPostUrl("https://www.instagram.com/reel/C9xYz123abc/"));
    }

    @Test
    public void testChannelProfileAndSearchLinksAreRejected() {
        String[] unsupported = {
                "https://www.youtube.com/@grandmakitchen",
                "https://www.youtube.com/channel/UC1234567890abcdefghij",
                "https://www.youtube.com/c/GrandmaKitchen",
                "https://www.youtube.com/results?search_query=dal+tadka",
                "https://www.youtube.com/playlist?list=PL1234567890",
                "https://www.youtube.com/",
                "https://music.youtube.com/playlist?list=OLAK5uy_123",
                "https://www.instagram.com/grandma.kitchen/",
                "https://www.instagram.com/explore/",
                "https://www.instagram.com/explore/tags/dal/",
                "https://www.instagram.com/accounts/login/",
                "https://www.instagram.com/stories/grandma.kitchen/1234567890/",
                "https://www.instagram.com/reel/",
                "https://www.instagram.com/some/arbitrary/path/",
        };
        for (String url : unsupported) {
            assertTrue(url, LinkParserUtil.isUnsupportedSocialUrl(url));
            assertEquals(url, "", LinkParserUtil.normalizeWebUrl(url));
        }
        assertEquals("", LinkParserUtil.buildCleanInstagramPostUrl("https://www.instagram.com/grandma.kitchen/"));
        assertEquals("", LinkParserUtil.getInstagramEmbedHtml("https://www.instagram.com/grandma.kitchen/"));
        assertEquals("", LinkParserUtil.getInstagramEmbedCaptionedUrl("https://www.instagram.com/explore/"));
        assertNull(LinkParserUtil.getYouTubeOEmbedUrl("https://www.youtube.com/@grandmakitchen"));
        // Source is still detected so the UI can explain the rejection
        assertEquals(LinkParserUtil.SOURCE_YOUTUBE,
                LinkParserUtil.detectSource("https://www.youtube.com/@grandmakitchen"));
        assertEquals(LinkParserUtil.SOURCE_INSTAGRAM,
                LinkParserUtil.detectSource("https://www.instagram.com/grandma.kitchen/"));
    }

    @Test
    public void testTrackingParamsRemovedFromWebLinks() {
        assertEquals("https://example.com/recipes/dal?page=2",
                LinkParserUtil.normalizeWebUrl(
                        "https://example.com/recipes/dal?utm_source=newsletter&utm_medium=email"
                                + "&fbclid=abc&gclid=xyz&page=2&igsh=zzz&si=qqq"));
        assertEquals("https://example.com/recipes/dal#ingredients",
                LinkParserUtil.normalizeWebUrl("https://EXAMPLE.com/recipes/dal?utm_campaign=share#ingredients"));
        assertEquals("https://example.com/recipes/dal?servings=4",
                LinkParserUtil.normalizeWebUrl("Try this https://example.com/recipes/dal?servings=4&ref=share!"));
        // Local paths pass through untouched
        assertEquals("content://media/external/video/media/123",
                LinkParserUtil.normalizeWebUrl("content://media/external/video/media/123"));
        assertEquals("", LinkParserUtil.normalizeWebUrl(null));
        assertEquals("", LinkParserUtil.normalizeWebUrl("  "));
    }

    @Test
    public void testNormalizeBareSocialUrlsAndInstagramCleanup() {
        assertEquals(CANONICAL_YOUTUBE,
                LinkParserUtil.normalizeWebUrl("Check this www.youtube.com/watch?v=" + VIDEO_ID + "!"));
        assertEquals("https://www.instagram.com/reel/C9xYz123abc/",
                LinkParserUtil.buildCleanInstagramPostUrl("https://www.instagram.com/reels/C9xYz123abc/?igsh=MzRlODBiNWFlZA=="));
        String oEmbed = LinkParserUtil.getYouTubeOEmbedUrl("https://youtu.be/" + VIDEO_ID + "?si=tracking");
        assertNotNull(oEmbed);
        assertTrue(oEmbed.contains("youtube.com/oembed"));
        assertTrue(oEmbed.contains("watch%3Fv%3D" + VIDEO_ID));
        assertFalse(oEmbed.contains("tracking"));
    }

    @Test
    public void testGetYouTubeThumbnailUrl() {
        String thumb = LinkParserUtil.getYouTubeThumbnailUrl(VIDEO_ID);
        assertEquals("https://img.youtube.com/vi/" + VIDEO_ID + "/hqdefault.jpg", thumb);
        assertNull(LinkParserUtil.getYouTubeThumbnailUrl(null));
    }

    @Test
    public void testEmbedHtml() {
        String ytHtml = LinkParserUtil.getYouTubeEmbedHtml(VIDEO_ID);
        assertTrue(ytHtml.contains("https://www.youtube.com/embed/" + VIDEO_ID));
        assertTrue(ytHtml.contains("autoplay=1"));
        assertTrue(ytHtml.contains("strict-origin-when-cross-origin"));
        assertTrue(LinkParserUtil.isAllowedEmbedUri("https://consent.youtube.com/m?continue=https://www.youtube.com"));

        String igHtml = LinkParserUtil.getInstagramEmbedHtml("https://instagram.com/p/C9xYz123abc?igsh=123");
        assertTrue(igHtml.contains("https://www.instagram.com/p/C9xYz123abc/embed"));

        assertEquals(
                "https://www.instagram.com/reel/C9xYz123abc/embed/captioned/",
                LinkParserUtil.getInstagramEmbedCaptionedUrl("https://www.instagram.com/reels/C9xYz123abc/?igsh=xyz")
        );
    }
}
