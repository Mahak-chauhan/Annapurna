// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for {@link AddRecipeImportHelper#mergeParsedRecipe}: the
 * first non empty value wins, later fallback sources only fill gaps, noise
 * (login wall) fields from a source are never merged, and the rich details
 * flag is recomputed from the merged result.
 */
public class AddRecipeImportHelperMergeTest {

    private static WebRecipeParserUtil.ParsedWebRecipe fullRecipe(String prefix) {
        WebRecipeParserUtil.ParsedWebRecipe recipe = new WebRecipeParserUtil.ParsedWebRecipe();
        recipe.name = prefix + " Dal Tadka";
        recipe.chef = prefix + " Chef";
        recipe.thumbnailUrl = "https://example.com/" + prefix + ".jpg";
        recipe.ingredients = prefix + " 1 cup dal";
        recipe.instructions = prefix + " Cook the dal";
        recipe.notes = prefix + " Serve hot";
        recipe.servings = 4;
        recipe.prepTimeMinutes = 10;
        recipe.cookTimeMinutes = 25;
        recipe.category = prefix + " Dinner";
        recipe.sourceUrl = "https://example.com/" + prefix;
        return recipe;
    }

    @Test
    public void nullTargetOrSourceIsANoOp() {
        WebRecipeParserUtil.ParsedWebRecipe source = fullRecipe("source");
        // Must not throw.
        AddRecipeImportHelper.mergeParsedRecipe(null, source);
        AddRecipeImportHelper.mergeParsedRecipe(null, null);

        WebRecipeParserUtil.ParsedWebRecipe target = fullRecipe("target");
        AddRecipeImportHelper.mergeParsedRecipe(target, null);
        assertEquals("target Dal Tadka", target.name);
        assertEquals("target 1 cup dal", target.ingredients);
        assertEquals(4, target.servings);
    }

    @Test
    public void emptyTargetIsFilledFromSource() {
        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        AddRecipeImportHelper.mergeParsedRecipe(target, fullRecipe("source"));

        assertEquals("source Dal Tadka", target.name);
        assertEquals("source Chef", target.chef);
        assertEquals("https://example.com/source.jpg", target.thumbnailUrl);
        assertEquals("source 1 cup dal", target.ingredients);
        assertEquals("source Cook the dal", target.instructions);
        assertEquals("source Serve hot", target.notes);
        assertEquals(4, target.servings);
        assertEquals(10, target.prepTimeMinutes);
        assertEquals(25, target.cookTimeMinutes);
        assertEquals("source Dinner", target.category);
        assertEquals("https://example.com/source", target.sourceUrl);
        assertTrue(target.hasRichDetails);
    }

    @Test
    public void existingTargetValuesAreNeverOverwritten() {
        WebRecipeParserUtil.ParsedWebRecipe target = fullRecipe("target");
        WebRecipeParserUtil.ParsedWebRecipe source = fullRecipe("source");
        source.servings = 8;
        source.prepTimeMinutes = 99;
        source.cookTimeMinutes = 99;

        AddRecipeImportHelper.mergeParsedRecipe(target, source);

        assertEquals("target Dal Tadka", target.name);
        assertEquals("target Chef", target.chef);
        assertEquals("https://example.com/target.jpg", target.thumbnailUrl);
        assertEquals("target 1 cup dal", target.ingredients);
        assertEquals("target Cook the dal", target.instructions);
        assertEquals("target Serve hot", target.notes);
        assertEquals(4, target.servings);
        assertEquals(10, target.prepTimeMinutes);
        assertEquals(25, target.cookTimeMinutes);
        assertEquals("target Dinner", target.category);
        assertEquals("https://example.com/target", target.sourceUrl);
    }

    @Test
    public void onlyEmptyAndZeroFieldsAreFilled() {
        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        target.name = "Kept Name";
        target.servings = 2;
        target.cookTimeMinutes = 15;

        AddRecipeImportHelper.mergeParsedRecipe(target, fullRecipe("source"));

        assertEquals("Kept Name", target.name);
        assertEquals(2, target.servings);
        assertEquals(15, target.cookTimeMinutes);
        // The gaps around the kept values are filled.
        assertEquals("source Chef", target.chef);
        assertEquals("source 1 cup dal", target.ingredients);
        assertEquals(10, target.prepTimeMinutes);
        assertEquals("source Dinner", target.category);
    }

    @Test
    public void sequentialMergesFollowTheFallbackChain() {
        // oEmbed gives a name only, the watch page fills the rest, and a
        // later embed result must not replace anything already recovered.
        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        target.sourceUrl = "https://youtube.example/watch?v=abc";
        target.thumbnailUrl = "https://img.example/abc.jpg";

        WebRecipeParserUtil.ParsedWebRecipe oEmbed = new WebRecipeParserUtil.ParsedWebRecipe();
        oEmbed.name = "Dal Tadka";
        oEmbed.chef = "Chef Ananya";
        AddRecipeImportHelper.mergeParsedRecipe(target, oEmbed);
        assertEquals("Dal Tadka", target.name);
        assertFalse(target.hasRichDetails);

        AddRecipeImportHelper.mergeParsedRecipe(target, fullRecipe("watch"));
        assertEquals("Dal Tadka", target.name);
        assertEquals("Chef Ananya", target.chef);
        assertEquals("https://img.example/abc.jpg", target.thumbnailUrl);
        assertEquals("https://youtube.example/watch?v=abc", target.sourceUrl);
        assertEquals("watch 1 cup dal", target.ingredients);
        assertTrue(target.hasRichDetails);

        AddRecipeImportHelper.mergeParsedRecipe(target, fullRecipe("embed"));
        assertEquals("watch 1 cup dal", target.ingredients);
        assertEquals("watch Serve hot", target.notes);
    }

    @Test
    public void noiseFieldsFromSourceAreSanitizedBeforeMerging() {
        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        WebRecipeParserUtil.ParsedWebRecipe source = fullRecipe("source");
        source.name = "Login \u2022 Instagram";
        source.chef = "Instagram";
        source.notes = "Log in to Instagram";

        AddRecipeImportHelper.mergeParsedRecipe(target, source);

        assertEquals("", target.name);
        assertEquals("", target.chef);
        assertEquals("", target.notes);
        // Sanitizing clears the noise fields on the source itself, while
        // genuine fields from the same source still merge.
        assertEquals("", source.name);
        assertEquals("source 1 cup dal", target.ingredients);
        assertEquals("https://example.com/source.jpg", target.thumbnailUrl);
    }

    @Test
    public void importBlockedIsOrMerged() {
        WebRecipeParserUtil.ParsedWebRecipe blockedSource = new WebRecipeParserUtil.ParsedWebRecipe();
        blockedSource.importBlocked = true;

        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        AddRecipeImportHelper.mergeParsedRecipe(target, blockedSource);
        assertTrue(target.importBlocked);

        // A later unblocked source does not clear an earlier block, and an
        // unblocked merge into an unblocked target stays unblocked.
        AddRecipeImportHelper.mergeParsedRecipe(
                target, new WebRecipeParserUtil.ParsedWebRecipe());
        assertTrue(target.importBlocked);

        WebRecipeParserUtil.ParsedWebRecipe clean = new WebRecipeParserUtil.ParsedWebRecipe();
        AddRecipeImportHelper.mergeParsedRecipe(
                clean, new WebRecipeParserUtil.ParsedWebRecipe());
        assertFalse(clean.importBlocked);
    }

    @Test
    public void hasRichDetailsIsRecomputedFromMergedFields() {
        assertRichDetailsAfterMerge(source -> source.ingredients = "1 cup dal");
        assertRichDetailsAfterMerge(source -> source.instructions = "Cook it");
        assertRichDetailsAfterMerge(source -> source.notes = "Serve hot");
        assertRichDetailsAfterMerge(source -> source.prepTimeMinutes = 5);
        assertRichDetailsAfterMerge(source -> source.cookTimeMinutes = 5);

        // Identity fields alone are not rich details.
        WebRecipeParserUtil.ParsedWebRecipe identityOnly =
                new WebRecipeParserUtil.ParsedWebRecipe();
        identityOnly.name = "Dal Tadka";
        identityOnly.chef = "Chef Ananya";
        identityOnly.thumbnailUrl = "https://example.com/dal.jpg";
        identityOnly.servings = 4;
        identityOnly.category = "Dinner";
        identityOnly.sourceUrl = "https://example.com/dal";
        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        AddRecipeImportHelper.mergeParsedRecipe(target, identityOnly);
        assertFalse(target.hasRichDetails);
    }

    @Test
    public void staleRichDetailsFlagIsClearedWhenNoRichFieldsExist() {
        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        target.hasRichDetails = true;
        AddRecipeImportHelper.mergeParsedRecipe(
                target, new WebRecipeParserUtil.ParsedWebRecipe());
        assertFalse(target.hasRichDetails);
    }

    @Test
    public void needsManualEntryIsLeftForTheCaller() {
        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        target.needsManualEntry = true;
        AddRecipeImportHelper.mergeParsedRecipe(target, fullRecipe("source"));
        assertTrue(target.needsManualEntry);

        WebRecipeParserUtil.ParsedWebRecipe manualSource =
                new WebRecipeParserUtil.ParsedWebRecipe();
        manualSource.needsManualEntry = true;
        WebRecipeParserUtil.ParsedWebRecipe clean = new WebRecipeParserUtil.ParsedWebRecipe();
        AddRecipeImportHelper.mergeParsedRecipe(clean, manualSource);
        assertFalse(clean.needsManualEntry);
    }

    @Test
    public void whitespaceOnlyTargetFieldCountsAsFilled() {
        // Merge checks isEmpty, not isBlank, so a whitespace value is kept
        // rather than replaced. Pinning this down so a future trim change
        // is a deliberate decision.
        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        target.name = " ";
        AddRecipeImportHelper.mergeParsedRecipe(target, fullRecipe("source"));
        assertEquals(" ", target.name);
    }

    private interface SourceSetup {
        void apply(WebRecipeParserUtil.ParsedWebRecipe source);
    }

    private static void assertRichDetailsAfterMerge(SourceSetup setup) {
        WebRecipeParserUtil.ParsedWebRecipe source = new WebRecipeParserUtil.ParsedWebRecipe();
        setup.apply(source);
        WebRecipeParserUtil.ParsedWebRecipe target = new WebRecipeParserUtil.ParsedWebRecipe();
        AddRecipeImportHelper.mergeParsedRecipe(target, source);
        assertTrue(target.hasRichDetails);
    }
}
