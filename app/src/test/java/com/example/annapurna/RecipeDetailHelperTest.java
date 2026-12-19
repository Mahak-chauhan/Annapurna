// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RecipeDetailHelperTest {

    private static RecipeEntity fullRecipe() {
        RecipeEntity recipe = new RecipeEntity("Dal Tadka", "Mom", "Main Course", "https://example.com/dal");
        recipe.setId(42);
        recipe.setSecretTip("Ghee last");
        recipe.setOccasion("Diwali");
        recipe.setCookingNotes("Soak overnight");
        recipe.setIngredients("1 cup dal\n2 tomatoes");
        recipe.setInstructions("Boil.\nTemper.");
        recipe.setCalories("300");
        recipe.setProtein("12");
        recipe.setCarbs("40");
        recipe.setFats("9");
        recipe.setPrepTimeMinutes(10);
        recipe.setCookTimeMinutes(25);
        recipe.setDifficulty("Medium");
        recipe.setServings(4);
        recipe.setFavorite(true);
        recipe.setVideoSource(LinkParserUtil.SOURCE_YOUTUBE);
        recipe.setThumbnailUrl("https://example.com/thumb.jpg");
        recipe.setVideoPlaybackPosition(12345L);
        recipe.setLabelNames(Collections.singletonList("Festive"));
        return recipe;
    }

    @Test
    public void duplicateOf_copiesFieldsButResetsIdentityState() {
        RecipeEntity source = fullRecipe();
        RecipeEntity copy = RecipeDetailHelper.duplicateOf(source, "Dal Tadka (copy)");

        assertEquals(0, copy.getId());
        assertEquals("Dal Tadka (copy)", copy.getName());
        assertEquals("Mom", copy.getChef());
        assertEquals("Main Course", copy.getCategory());
        assertEquals("https://example.com/dal", copy.getVideoPath());
        assertEquals("Ghee last", copy.getSecretTip());
        assertEquals("Diwali", copy.getOccasion());
        assertEquals("Soak overnight", copy.getCookingNotes());
        assertEquals("1 cup dal\n2 tomatoes", copy.getIngredients());
        assertEquals("Boil.\nTemper.", copy.getInstructions());
        assertEquals("300", copy.getCalories());
        assertEquals("12", copy.getProtein());
        assertEquals("40", copy.getCarbs());
        assertEquals("9", copy.getFats());
        assertEquals(10, copy.getPrepTimeMinutes());
        assertEquals(25, copy.getCookTimeMinutes());
        assertEquals("Medium", copy.getDifficulty());
        assertEquals(4, copy.getServings());
        assertEquals(LinkParserUtil.SOURCE_YOUTUBE, copy.getVideoSource());
        assertEquals("https://example.com/thumb.jpg", copy.getThumbnailUrl());
        // Reset, matching the previous inline copy: not a favourite, no
        // playback position, and label assignments are not carried over.
        assertFalse(copy.isFavorite());
        assertEquals(0L, copy.getVideoPlaybackPosition());
        assertTrue(copy.getLabelNames().isEmpty());
    }

    @Test
    public void duplicateOf_nullSourceReturnsNull() {
        assertNull(RecipeDetailHelper.duplicateOf(null, "copy"));
    }

    @Test
    public void clampHelpers_keepValuesInRange() {
        assertEquals(1, RecipeDetailHelper.clampServingCount(0));
        assertEquals(50, RecipeDetailHelper.clampServingCount(99));
        assertEquals(4, RecipeDetailHelper.clampServingCount(4));
        assertEquals(0, RecipeDetailHelper.clampStepIndex(-3, 5));
        assertEquals(4, RecipeDetailHelper.clampStepIndex(9, 5));
        assertEquals(2, RecipeDetailHelper.clampStepIndex(2, 5));
        assertEquals(0, RecipeDetailHelper.clampStepIndex(2, 0));
    }

    @Test
    public void displayValues_fallBackWhenUnset() {
        RecipeEntity recipe = new RecipeEntity("Poha", "Mom", "Breakfast", "");
        assertEquals(RecipeDetailHelper.FALLBACK_TOTAL_MINUTES,
                RecipeDetailHelper.displayTotalMinutes(recipe));
        assertEquals("Easy", RecipeDetailHelper.difficultyOrDefault(recipe));
        recipe.setDifficulty("  ");
        assertEquals("Easy", RecipeDetailHelper.difficultyOrDefault(recipe));
        recipe.setDifficulty("Hard");
        assertEquals("Hard", RecipeDetailHelper.difficultyOrDefault(recipe));
        recipe.setPrepTimeMinutes(5);
        recipe.setCookTimeMinutes(10);
        assertEquals(15, RecipeDetailHelper.totalTimeMinutes(recipe));
        assertEquals(15, RecipeDetailHelper.displayTotalMinutes(recipe));
    }

    @Test
    public void joinHelpers_matchDetailSeparators() {
        assertEquals("Prep 10  \u2022  Cook 25  \u2022  Serves 4",
                RecipeDetailHelper.joinMetaParts(Arrays.asList("Prep 10", "Cook 25", "Serves 4")));
        assertEquals("Serves 4",
                RecipeDetailHelper.joinMetaParts(Collections.singletonList("Serves 4")));
        assertEquals("300 kcal   12 g protein",
                RecipeDetailHelper.joinNutritionParts(Arrays.asList("300 kcal", "12 g protein")));
        assertEquals("", RecipeDetailHelper.joinNutritionParts(Collections.emptyList()));
    }

    @Test
    public void hasText_rejectsNullAndBlank() {
        assertFalse(RecipeDetailHelper.hasText(null));
        assertFalse(RecipeDetailHelper.hasText("   "));
        assertTrue(RecipeDetailHelper.hasText(" dal "));
    }

    @Test
    public void buildPlainTextShare_assemblesAllSections() {
        RecipeDetailHelper.ShareLabels labels = new RecipeDetailHelper.ShareLabels(
                "Chef: Mom", "Ingredients", "Instructions", "Occasion: Diwali",
                "Secret tip", "Notes", "Shared from Annapurna");
        String text = RecipeDetailHelper.buildPlainTextShare(
                fullRecipe(), labels, Arrays.asList("1 cup dal", "2 tomatoes"));

        assertEquals("*Dal Tadka*\n"
                + "Chef: Mom\n\n"
                + "Video / Link: https://example.com/dal\n\n"
                + "*Ingredients:*\n"
                + "- 1 cup dal\n"
                + "- 2 tomatoes\n"
                + "\n"
                + "*Instructions:*\n"
                + "Boil.\nTemper.\n\n"
                + "Occasion: Diwali\n\n"
                + "Secret tip: Ghee last\n\n"
                + "Notes: Soak overnight\n\n"
                + "Shared from Annapurna", text);
    }

    @Test
    public void buildPlainTextShare_omitsEmptySections() {
        RecipeEntity recipe = new RecipeEntity("Poha", "Mom", "Breakfast", "");
        RecipeDetailHelper.ShareLabels labels = new RecipeDetailHelper.ShareLabels(
                "Chef: Mom", "Ingredients", "Instructions", null,
                "Secret tip", "Notes", "Footer");
        String text = RecipeDetailHelper.buildPlainTextShare(
                recipe, labels, Collections.emptyList());
        assertEquals("*Poha*\nChef: Mom\n\nFooter", text);
    }

    @Test
    public void scaledIngredientLines_scalesEachParsedLine() {
        assertEquals(Arrays.asList("2 cup dal", "4 tomatoes"),
                RecipeDetailHelper.scaledIngredientLines("1 cup dal\n2 tomatoes", 2, 4, false));
        assertTrue(RecipeDetailHelper.scaledIngredientLines(null, 2, 4, false).isEmpty());
        assertTrue(RecipeDetailHelper.scaledIngredientLines("  ", 2, 4, false).isEmpty());
    }

    @Test
    public void groceryPlanning_classifiesAndDeduplicates() {
        GroceryItemEntity onList = new GroceryItemEntity(" Milk ", "Manual");
        GroceryItemEntity bought = new GroceryItemEntity("Eggs", "Manual");
        bought.setPurchased(true);
        Set<String> keys = RecipeDetailHelper.unpurchasedGroceryKeys(Arrays.asList(onList, bought));
        assertEquals(Collections.singleton("milk"), keys);
        assertTrue(RecipeDetailHelper.unpurchasedGroceryKeys(null).isEmpty());

        List<PantryItemEntity> pantry = Collections.singletonList(
                new PantryItemEntity("rice", "In Stock"));
        List<RecipeDetailHelper.GroceryCandidateState> states =
                RecipeDetailHelper.classifyGroceryCandidates(
                        Arrays.asList("milk", "2 cups rice", "paneer"), keys, pantry);
        assertEquals(Arrays.asList(
                RecipeDetailHelper.GroceryCandidateState.ON_LIST,
                RecipeDetailHelper.GroceryCandidateState.IN_PANTRY,
                RecipeDetailHelper.GroceryCandidateState.NEW), states);

        Set<String> existing = new HashSet<>(Collections.singleton("milk"));
        RecipeDetailHelper.GroceryInsertPlan plan = RecipeDetailHelper.planGroceryInsert(
                Arrays.asList("Milk", "Paneer", " paneer ", "Curd"), existing, "Dal Tadka");
        assertEquals(2, plan.itemsToAdd.size());
        assertEquals("Paneer", plan.itemsToAdd.get(0).getName());
        assertEquals("Dal Tadka", plan.itemsToAdd.get(0).getSource());
        assertEquals("Curd", plan.itemsToAdd.get(1).getName());
        assertEquals(2, plan.skippedDuplicates);
    }
}
