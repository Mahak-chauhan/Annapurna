// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Locale;

import static org.junit.Assert.*;

// Robolectric provides a real org.json implementation; the plain
// android stub throws, which parseSocialOEmbedJson would swallow.
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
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
    public void testExtractSharedUrl() {
        // Link buried in share text
        assertEquals(CANONICAL_YOUTUBE, LinkParserUtil.extractSharedUrl(
                "Watch this recipe " + CANONICAL_YOUTUBE + " via YouTube", null, null));
        // Link only in the subject or clip data candidate
        assertEquals("https://www.instagram.com/reel/C9xYz123abc/",
                LinkParserUtil.extractSharedUrl("Check this out",
                        "https://www.instagram.com/reel/C9xYz123abc/", null));
        assertEquals(CANONICAL_YOUTUBE, LinkParserUtil.extractSharedUrl(
                null, "No link here", CANONICAL_YOUTUBE));
        // Bare social link without a scheme
        assertEquals("https://youtu.be/" + VIDEO_ID,
                LinkParserUtil.extractSharedUrl("youtu.be/" + VIDEO_ID, null, null));
        // First candidate with a link wins
        assertEquals(CANONICAL_YOUTUBE, LinkParserUtil.extractSharedUrl(
                CANONICAL_YOUTUBE, "https://example.com/other", null));
        // No link anywhere: empty, never the plain text itself
        assertEquals("", LinkParserUtil.extractSharedUrl("Just some text", "A title", null));
        assertEquals("", LinkParserUtil.extractSharedUrl(null, null, null));
        assertEquals("", LinkParserUtil.extractSharedUrl());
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
    public void testTikTokVariantsCanonicalise() {
        assertEquals(LinkParserUtil.SOURCE_TIKTOK,
                LinkParserUtil.detectSource("https://www.tiktok.com/@grandma.kitchen/video/7234567890123456789"));
        assertEquals("https://www.tiktok.com/@grandma.kitchen/video/7234567890123456789",
                LinkParserUtil.normalizeWebUrl(
                        "https://www.tiktok.com/@grandma.kitchen/video/7234567890123456789?is_from_webapp=1&sender_device=pc"));
        assertEquals("https://www.tiktok.com/@grandma.kitchen/photo/7234567890123456789",
                LinkParserUtil.normalizeWebUrl("tiktok.com/@grandma.kitchen/photo/7234567890123456789"));
        assertEquals("https://vm.tiktok.com/ZMabc123/",
                LinkParserUtil.normalizeWebUrl("Try this https://vm.tiktok.com/ZMabc123/ !"));
        assertEquals("https://vt.tiktok.com/ZSxyz789/",
                LinkParserUtil.normalizeWebUrl("https://vt.tiktok.com/ZSxyz789/?_t=abc"));
        assertEquals("https://www.tiktok.com/t/ZTabc123/",
                LinkParserUtil.normalizeWebUrl("https://www.tiktok.com/t/ZTabc123/"));
        assertTrue(LinkParserUtil.isValidSocialPostUrl(
                "https://www.tiktok.com/@grandma.kitchen/video/7234567890123456789"));
        String oEmbed = LinkParserUtil.getSocialOEmbedUrl(
                "https://www.tiktok.com/@grandma.kitchen/video/7234567890123456789",
                LinkParserUtil.SOURCE_TIKTOK);
        assertNotNull(oEmbed);
        assertTrue(oEmbed.startsWith("https://www.tiktok.com/oembed?url="));
    }

    @Test
    public void testFacebookVariantsCanonicalise() {
        assertEquals(LinkParserUtil.SOURCE_FACEBOOK,
                LinkParserUtil.detectSource("https://www.facebook.com/watch/?v=123456789012345"));
        assertEquals("https://www.facebook.com/watch/?v=123456789012345",
                LinkParserUtil.normalizeWebUrl(
                        "https://www.facebook.com/watch/?v=123456789012345&ref=sharing"));
        assertEquals("https://www.facebook.com/reel/123456789012345",
                LinkParserUtil.normalizeWebUrl("https://m.facebook.com/reel/123456789012345?mibextid=abc"));
        assertEquals("https://www.facebook.com/grandmakitchen/videos/123456789012345",
                LinkParserUtil.normalizeWebUrl(
                        "https://www.facebook.com/grandmakitchen/videos/123456789012345/"));
        assertEquals("https://www.facebook.com/share/r/AbC123xYz/",
                LinkParserUtil.normalizeWebUrl("https://www.facebook.com/share/r/AbC123xYz/?mibextid=abc"));
        assertEquals("https://fb.watch/AbC123xYz/",
                LinkParserUtil.normalizeWebUrl("fb.watch/AbC123xYz"));
        assertEquals("https://www.facebook.com/photo/?fbid=123456789012345",
                LinkParserUtil.normalizeWebUrl("https://www.facebook.com/photo/?fbid=123456789012345&set=a.123"));
        assertNull(LinkParserUtil.getSocialOEmbedUrl(
                "https://www.facebook.com/reel/123456789012345", LinkParserUtil.SOURCE_FACEBOOK));
    }

    @Test
    public void testXVariantsCanonicalise() {
        assertEquals(LinkParserUtil.SOURCE_X,
                LinkParserUtil.detectSource("https://x.com/grandmakitchen/status/1234567890123456789"));
        assertEquals("https://x.com/grandmakitchen/status/1234567890123456789",
                LinkParserUtil.normalizeWebUrl(
                        "https://twitter.com/grandmakitchen/status/1234567890123456789?s=20&t=abc"));
        assertEquals("https://x.com/i/status/1234567890123456789",
                LinkParserUtil.normalizeWebUrl("https://mobile.twitter.com/i/web/status/1234567890123456789"));
        assertEquals("https://t.co/AbC123xYz9",
                LinkParserUtil.normalizeWebUrl("https://t.co/AbC123xYz9"));
        String oEmbed = LinkParserUtil.getSocialOEmbedUrl(
                "https://x.com/grandmakitchen/status/1234567890123456789", LinkParserUtil.SOURCE_X);
        assertNotNull(oEmbed);
        assertTrue(oEmbed.startsWith("https://publish.twitter.com/oembed?url="));
    }

    @Test
    public void testPinterestVariantsCanonicalise() {
        assertEquals(LinkParserUtil.SOURCE_PINTEREST,
                LinkParserUtil.detectSource("https://www.pinterest.com/pin/123456789012345678/"));
        assertEquals("https://www.pinterest.com/pin/123456789012345678/",
                LinkParserUtil.normalizeWebUrl(
                        "https://www.pinterest.co.uk/pin/dal-tadka-recipe--123456789012345678/?utm_source=share"));
        assertEquals("https://pin.it/AbC123xYz",
                LinkParserUtil.normalizeWebUrl("pin.it/AbC123xYz"));
        String oEmbed = LinkParserUtil.getSocialOEmbedUrl(
                "https://www.pinterest.com/pin/123456789012345678/", LinkParserUtil.SOURCE_PINTEREST);
        assertNotNull(oEmbed);
        assertTrue(oEmbed.startsWith("https://www.pinterest.com/oembed.json?url="));
    }

    @Test
    public void testNewSocialProfileAndSearchLinksAreRejected() {
        String[] unsupported = {
                "https://www.tiktok.com/@grandma.kitchen",
                "https://www.tiktok.com/discover/dal",
                "https://www.facebook.com/grandmakitchen",
                "https://www.facebook.com/groups/123456789012345",
                "https://x.com/grandmakitchen",
                "https://x.com/search?q=dal",
                "https://www.pinterest.com/grandmakitchen/dinner-ideas/",
                "https://www.pinterest.com/search/pins/?q=dal",
        };
        for (String url : unsupported) {
            assertTrue(url, LinkParserUtil.isUnsupportedSocialUrl(url));
            assertEquals(url, "", LinkParserUtil.normalizeWebUrl(url));
            assertFalse(url, LinkParserUtil.isValidSocialPostUrl(url));
        }
        // Lookalike hosts are plain web links, never social sources
        assertEquals(LinkParserUtil.SOURCE_LOCAL,
                LinkParserUtil.detectSource("https://tiktok.com.evil.example/@a/video/1234567890123456789"));
        assertEquals(LinkParserUtil.SOURCE_LOCAL,
                LinkParserUtil.detectSource("https://notpinterest.com/pin/123456789012345678/"));
    }

    @Test
    public void testSocialOEmbedJsonParses() {
        WebRecipeParserUtil.ParsedWebRecipe tiktok = WebRecipeParserUtil.parseSocialOEmbedJson(
                "{\"title\":\"Dal Tadka\\nIngredients:\\n1 cup dal\\nMethod:\\nBoil and temper\","
                        + "\"author_name\":\"Grandma Kitchen\","
                        + "\"thumbnail_url\":\"https://example.com/thumb.jpg\"}");
        assertEquals("Grandma Kitchen", tiktok.chef);
        assertEquals("https://example.com/thumb.jpg", tiktok.thumbnailUrl);
        assertFalse(tiktok.name.isEmpty());

        WebRecipeParserUtil.ParsedWebRecipe x = WebRecipeParserUtil.parseSocialOEmbedJson(
                "{\"author_name\":\"Grandma Kitchen\",\"html\":\"<blockquote><p>Paneer Butter Masala recipe</p>"
                        + "<a href=\\\"https://x.com/a/status/1\\\">link</a></blockquote>\"}");
        assertEquals("Grandma Kitchen", x.chef);
        assertTrue(x.name.contains("Paneer"));

        assertTrue(WebRecipeParserUtil.parseSocialOEmbedJson("").needsManualEntry);
        assertTrue(WebRecipeParserUtil.parseSocialOEmbedJson("not json").needsManualEntry);
    }

    @Test
    public void testDuplicateImportKeyMatchesYouTubeVariants() {
        assertTrue(LinkParserUtil.isSameImportUrl(
                "https://youtu.be/" + VIDEO_ID + "?si=tracking",
                "https://www.youtube.com/shorts/" + VIDEO_ID + "?feature=share"));
        assertTrue(LinkParserUtil.isSameImportUrl(
                CANONICAL_YOUTUBE,
                "m.youtube.com/watch?v=" + VIDEO_ID + "&t=42s"));
        assertFalse(LinkParserUtil.isSameImportUrl(
                CANONICAL_YOUTUBE,
                "https://www.youtube.com/watch?v=abc123XYZ09"));
    }

    @Test
    public void testDuplicateImportKeyMatchesInstagramVariants() {
        assertTrue(LinkParserUtil.isSameImportUrl(
                "https://www.instagram.com/reels/C9xYz123abc/?igsh=xyz",
                "https://instagram.com/grandma.kitchen/reel/C9xYz123abc/"));
        assertFalse(LinkParserUtil.isSameImportUrl(
                "https://www.instagram.com/reel/C9xYz123abc/",
                "https://www.instagram.com/reel/C9xYz123abd/"));
    }

    @Test
    public void testDuplicateImportKeyMatchesWebPageVariants() {
        assertTrue(LinkParserUtil.isSameImportUrl(
                "http://www.example.com/recipes/dal/?utm_source=share&servings=4#ingredients",
                "https://example.com/recipes/dal?servings=4"));
        assertTrue(LinkParserUtil.isSameImportUrl(
                "https://example.com/recipe?b=2&a=1",
                "https://example.com/recipe/?a=1&b=2"));
        assertFalse(LinkParserUtil.isSameImportUrl(
                "https://example.com/recipes/dal",
                "https://example.com/recipes/poha"));
    }

    @Test
    public void testDuplicateImportKeyIgnoresLocalAndUnsupportedLinks() {
        assertEquals("", LinkParserUtil.duplicateImportKey("content://media/external/video/media/123"));
        assertEquals("", LinkParserUtil.duplicateImportKey("https://www.youtube.com/@grandmakitchen"));
        assertEquals("", LinkParserUtil.duplicateImportKey(null));
        assertFalse(LinkParserUtil.isSameImportUrl(
                "content://media/external/video/media/123",
                "content://media/external/video/media/123"));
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

    @Test
    public void testExtractImportableClipboardUrl() {
        // Copied share text with a video link is spotted and canonicalised
        assertEquals(CANONICAL_YOUTUBE, LinkParserUtil.extractImportableClipboardUrl(
                "Try this paneer recipe https://youtu.be/" + VIDEO_ID + "?si=abc123"));
        assertEquals("https://www.instagram.com/reel/C9xYz123abc/",
                LinkParserUtil.extractImportableClipboardUrl(
                        "https://www.instagram.com/reel/C9xYz123abc/?igsh=xyz"));
        // Bare social links copied without a scheme still count
        assertEquals(CANONICAL_YOUTUBE, LinkParserUtil.extractImportableClipboardUrl(
                "youtube.com/shorts/" + VIDEO_ID));
        // Recipe web pages count, tracking parameters are dropped
        assertEquals("https://example.com/recipes/dal",
                LinkParserUtil.extractImportableClipboardUrl(
                        "https://example.com/recipes/dal?utm_source=share"));
    }

    @Test
    public void testExtractImportableClipboardUrlRejectsNonRecipeText() {
        assertEquals("", LinkParserUtil.extractImportableClipboardUrl(null));
        assertEquals("", LinkParserUtil.extractImportableClipboardUrl(""));
        assertEquals("", LinkParserUtil.extractImportableClipboardUrl("shopping list milk and eggs"));
        assertEquals("", LinkParserUtil.extractImportableClipboardUrl("content://media/external/video/123"));
        assertEquals("", LinkParserUtil.extractImportableClipboardUrl("file:///storage/emulated/0/recipe.mp4"));
        // Social links that are not one specific video or post are never offered
        assertEquals("", LinkParserUtil.extractImportableClipboardUrl(
                "https://www.youtube.com/@SomeChannel"));
        assertEquals("", LinkParserUtil.extractImportableClipboardUrl(
                "https://www.instagram.com/some.profile/"));
    }
}
