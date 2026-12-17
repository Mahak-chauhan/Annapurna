// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Fixture-driven tests for YouTube/Instagram/web import parsing.
 * Payloads are trimmed and anonymized under
 * {@code src/test/resources/fixtures/import/} (see the README there);
 * these tests never touch the network.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class WebRecipeParserFixtureTest {

    private static String loadFixture(String fileName) throws IOException {
        String path = "/fixtures/import/" + fileName;
        try (InputStream in = WebRecipeParserFixtureTest.class.getResourceAsStream(path)) {
            assertNotNull("Missing test fixture " + path, in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    public void youTubeOEmbedFixture_decodesEntitiesKeepsHindiStripsEmoji() throws IOException {
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseYouTubeOEmbedJson(
                loadFixture("youtube_oembed_paratha.json"), "abc123XYZ09");

        assertEquals("आलू पराठा & दही Aloo Paratha Dhaba Style", parsed.name);
        assertEquals("Rasoi & Tadka", parsed.chef);
        assertEquals("https://i.ytimg.com/vi/abc123XYZ09/hqdefault.jpg?sqp=example&rs=example",
                parsed.thumbnailUrl);
        assertEquals("Breakfast", parsed.category);
        // oEmbed carries no description, so no ingredients can be extracted.
        assertEquals("", parsed.ingredients);
        assertEquals("", parsed.instructions);
        assertFalse(parsed.hasRichDetails);
    }

    @Test
    public void youTubeOEmbedMissingFieldsFixture_fallsBackToVideoThumbnail() throws IOException {
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseYouTubeOEmbedJson(
                loadFixture("youtube_oembed_missing_fields.json"), "abc123XYZ09");

        assertEquals("सिर्फ़ शीर्षक वाली रेसिपी", parsed.name);
        assertEquals("", parsed.chef);
        assertEquals("https://img.youtube.com/vi/abc123XYZ09/hqdefault.jpg", parsed.thumbnailUrl);
        assertEquals("", parsed.ingredients);
    }

    @Test
    public void youTubeWatchHindiFixture_parsesOgTagsAndDescriptionSections() throws IOException {
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseYouTubeHtml(
                loadFixture("youtube_watch_hindi.html"), "abc123XYZ09");

        assertEquals("पालक पनीर & नान", parsed.name);
        assertEquals("Rasoi & Tadka", parsed.chef);
        assertEquals("https://i.ytimg.com/vi/abc123XYZ09/maxresdefault.jpg?sqp=example&rs=example",
                parsed.thumbnailUrl);
        assertEquals("250 ग्राम पालक\n200 ग्राम पनीर & अदरक\n1 tsp garam masala",
                parsed.ingredients);
        assertEquals("1. पालक उबालकर पीस लें।\n2. पनीर डालकर 5 मिनट पकाएँ।",
                parsed.instructions);
        assertEquals(4, parsed.servings);
        assertEquals(15, parsed.prepTimeMinutes);
        assertEquals(25, parsed.cookTimeMinutes);
        assertTrue(parsed.hasRichDetails);
        // Hashtag/promo lines after the method must not leak into steps or notes.
        assertFalse(parsed.instructions.contains("#recipe"));
        assertFalse(parsed.notes.contains("Follow me"));
    }

    @Test
    public void instagramOgHindiFixture_parsesHeaderCaptionAndSections() throws IOException {
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(
                loadFixture("instagram_og_hindi.html"));

        assertEquals("मसाला चाय (Masala Chai) घर पर", parsed.name);
        assertEquals("rasoi.example", parsed.chef);
        assertEquals("https://cdn.example.com/masala-chai.jpg?ig_cache_key=example&oh=example",
                parsed.thumbnailUrl);
        assertEquals("2 कप पानी\n1 tsp चाय पत्ती & अदरक", parsed.ingredients);
        assertEquals("1. पानी उबालें।\n2. दूध डालकर छान लें।", parsed.instructions);
        assertEquals(2, parsed.servings);
        assertEquals("Beverages", parsed.category);
        assertFalse(parsed.notes.contains("#MasalaChai"));
    }

    @Test
    public void instagramEmbedCaptionFixture_parsesCaptionWithoutOgTags() throws IOException {
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(
                loadFixture("instagram_embed_caption.html"));

        assertEquals("कुरकुरी साबूदाना टिक्की & चटनी", parsed.name);
        assertEquals("rasoi.example", parsed.chef);
        assertEquals("https://cdn.example.com/sabudana.jpg?oh=example&oe=example",
                parsed.thumbnailUrl);
        assertEquals("1 कप साबूदाना\n2 उबले आलू 'मसले हुए'", parsed.ingredients);
        assertEquals("1. मिश्रण के गोले बनाएँ।\n2. सुनहरा होने तक तलें।",
                parsed.instructions);
        assertFalse(parsed.notes.contains("#Sabudana"));
    }

    @Test
    public void instagramLoginWallFixture_yieldsNoRecipeFields() throws IOException {
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(
                loadFixture("instagram_login_wall.html"));

        assertEquals("", parsed.name);
        assertEquals("", parsed.chef);
        assertEquals("", parsed.ingredients);
        assertEquals("", parsed.instructions);
        assertEquals("", parsed.notes);
        assertFalse(parsed.hasRichDetails);
    }

    @Test
    public void webOgRecipeFixture_parsesOgFallbackWithMissingChef() throws IOException {
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseHtml(
                loadFixture("web_og_recipe.html"));

        assertEquals("टमाटर & धनिया सूप घर जैसा", parsed.name);
        assertEquals("", parsed.chef);
        assertEquals("https://cdn.example.com/tomato-soup.jpg?x=1&y=2", parsed.thumbnailUrl);
        assertEquals("4 टमाटर\n1 tsp जीरा & काली मिर्च", parsed.ingredients);
        assertEquals("1. टमाटर उबालें।\n2. पीसकर छान लें।", parsed.instructions);
    }
}
