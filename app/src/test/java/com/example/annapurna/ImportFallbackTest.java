// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ImportFallbackTest {

    @Test
    public void instagramLoginWallImportsWithNoNoiseName() {
        String html = "<html><head>"
                + "<meta property=\"og:title\" content=\"Login \u2022 Instagram\">"
                + "<meta property=\"og:description\" content=\"Log in to Instagram to see photos and videos.\">"
                + "</head><body><a href=\"/accounts/login/\">Log in</a>"
                + "<p>Create an account or log in to Instagram.</p></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(html);
        assertEquals("", parsed.name);
        assertEquals("", parsed.chef);
        assertEquals("", parsed.notes);
        assertTrue(parsed.importBlocked);
        assertTrue(parsed.needsManualEntry);
    }

    @Test
    public void instagramPrivateAccountIsBlockedNotNamed() {
        String html = "<html><head><meta property=\"og:title\" content=\"Instagram\"></head>"
                + "<body>This account is private. Log in to see their photos.</body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(html);
        assertEquals("", parsed.name);
        assertTrue(parsed.importBlocked);
        assertTrue(parsed.needsManualEntry);
    }

    @Test
    public void youTubePrivateAndConsentPagesKeepThumbnailOnly() {
        String privateHtml = "<html><head><title>Private video - YouTube</title>"
                + "<meta property=\"og:title\" content=\"Private video\"></head>"
                + "<body>This video is private.</body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed =
                WebRecipeParserUtil.parseYouTubeHtml(privateHtml, "abc123XYZ12");
        assertEquals("", parsed.name);
        assertEquals("", parsed.notes);
        assertEquals("https://img.youtube.com/vi/abc123XYZ12/hqdefault.jpg", parsed.thumbnailUrl);
        assertTrue(parsed.importBlocked);
        assertTrue(parsed.needsManualEntry);

        String consentHtml = "<html><head><title>Before you continue to YouTube</title></head>"
                + "<body><form action=\"https://consent.youtube.com/save\">"
                + "Before you continue to YouTube</form></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe consent =
                WebRecipeParserUtil.parseYouTubeHtml(consentHtml, "abc123XYZ12");
        assertEquals("", consent.name);
        assertEquals("https://img.youtube.com/vi/abc123XYZ12/hqdefault.jpg", consent.thumbnailUrl);
        assertTrue(consent.importBlocked);
        assertTrue(consent.needsManualEntry);
    }

    @Test
    public void emptyOrErrorOEmbedKeepsThumbnailAndFlagsManualEntry() {
        WebRecipeParserUtil.ParsedWebRecipe empty =
                WebRecipeParserUtil.parseYouTubeOEmbedJson("", "vid42abc123");
        assertEquals("", empty.name);
        assertEquals("https://img.youtube.com/vi/vid42abc123/hqdefault.jpg", empty.thumbnailUrl);
        assertTrue(empty.needsManualEntry);

        WebRecipeParserUtil.ParsedWebRecipe forbidden =
                WebRecipeParserUtil.parseYouTubeOEmbedJson("403 Forbidden: login required", "vid42abc123");
        assertEquals("", forbidden.name);
        assertEquals("https://img.youtube.com/vi/vid42abc123/hqdefault.jpg", forbidden.thumbnailUrl);
        assertTrue(forbidden.importBlocked);
        assertTrue(forbidden.needsManualEntry);
    }

    @Test
    public void ogOnlyWatchPageStillRecoversTitle() {
        // oEmbed failed, but the watch page OpenGraph tags are usable.
        String html = "<html><head>"
                + "<meta property=\"og:title\" content=\"Dal Tadka Recipe - YouTube\">"
                + "<meta property=\"og:image\" content=\"https://i.ytimg.com/vi/vid42abc123/hqdefault.jpg\">"
                + "</head><body><a href=\"/signin\">Sign in</a></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed =
                WebRecipeParserUtil.parseYouTubeHtml(html, "vid42abc123");
        assertEquals("Dal Tadka Recipe", parsed.name);
        assertFalse(parsed.importBlocked);
        assertFalse(parsed.needsManualEntry);
    }

    @Test
    public void ordinaryPageWithSignInLinkIsNotFlaggedBlocked() {
        String html = "<html><head><meta property=\"og:title\" content=\"Masala Dosa - YouTube\"></head>"
                + "<body><a>Sign in</a><a>Log in</a></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed =
                WebRecipeParserUtil.parseYouTubeHtml(html, "vid7");
        assertEquals("Masala Dosa", parsed.name);
        assertFalse(parsed.importBlocked);
    }

    @Test
    public void genericLoginPageTitleIsNotSavedAsRecipeName() {
        String html = "<html><head><title>Login</title>"
                + "<meta property=\"og:description\" content=\"Please log in to continue\">"
                + "</head><body>login required</body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseHtml(html);
        assertEquals("", parsed.name);
        assertEquals("", parsed.notes);
        assertTrue(parsed.importBlocked);
        assertTrue(parsed.needsManualEntry);
    }

    @Test
    public void mergeRecoversFromEmbedAndNeverMergesNoise() {
        WebRecipeParserUtil.ParsedWebRecipe target =
                WebRecipeParserUtil.parseInstagramHtml(
                        "<html><head><meta property=\"og:title\" content=\"Login \u2022 Instagram\">"
                                + "</head><body>/accounts/login/</body></html>");
        assertTrue(target.needsManualEntry);

        String embedHtml = "<html><body>"
                + "<img class=\"EmbeddedMediaImage\" src=\"https://cdn.example.com/cover.jpg\"/>"
                + "<span class=\"UsernameText\">chef_ananya</span>"
                + "<div class=\"Caption\"><a class=\"CaptionUsername\">chef_ananya</a>"
                + "Sabudana Vada<br/>Ingredients:<br/>- 1 cup sabudana</div>"
                + "</body></html>";
        AddRecipeImportHelper.mergeParsedRecipe(
                target, WebRecipeParserUtil.parseInstagramHtml(embedHtml));
        assertEquals("Sabudana Vada", target.name);
        assertEquals("chef_ananya", target.chef);
        assertEquals("https://cdn.example.com/cover.jpg", target.thumbnailUrl);

        WebRecipeParserUtil.ParsedWebRecipe noise = new WebRecipeParserUtil.ParsedWebRecipe();
        noise.name = "Instagram";
        noise.chef = "Login";
        noise.notes = "Log in to Instagram";
        WebRecipeParserUtil.ParsedWebRecipe empty = new WebRecipeParserUtil.ParsedWebRecipe();
        AddRecipeImportHelper.mergeParsedRecipe(empty, noise);
        assertEquals("", empty.name);
        assertEquals("", empty.chef);
        assertEquals("", empty.notes);
    }

    @Test
    public void fetchResultDistinguishesBlockedFromEmpty() {
        assertTrue(new AddRecipeImportHelper.FetchResult(403, "").looksBlocked());
        assertTrue(new AddRecipeImportHelper.FetchResult(404, "").looksBlocked());
        assertTrue(new AddRecipeImportHelper.FetchResult(429, "").looksBlocked());
        assertTrue(new AddRecipeImportHelper.FetchResult(200,
                "<title>Login \u2022 Instagram</title>").looksBlocked());
        assertTrue(new AddRecipeImportHelper.FetchResult(-1, "").isHttpError());
        assertFalse(new AddRecipeImportHelper.FetchResult(-1, "").looksBlocked());
        assertFalse(new AddRecipeImportHelper.FetchResult(200,
                "<title>Dal Tadka</title>").looksBlocked());
        assertFalse(new AddRecipeImportHelper.FetchResult(200, "").isHttpError());
    }

    @Test
    public void noiseTitleDetectionCoversWallVariants() {
        assertTrue(WebRecipeParserUtil.isNoiseTitle("Login \u2022 Instagram"));
        assertTrue(WebRecipeParserUtil.isNoiseTitle("Instagram"));
        assertTrue(WebRecipeParserUtil.isNoiseTitle("YouTube"));
        assertTrue(WebRecipeParserUtil.isNoiseTitle("Video unavailable"));
        assertTrue(WebRecipeParserUtil.isNoiseTitle("Sign in to confirm your age"));
        assertFalse(WebRecipeParserUtil.isNoiseTitle("Dal Tadka"));
        assertFalse(WebRecipeParserUtil.isNoiseTitle("Instagrammable Paneer Tikka"));
    }
}
