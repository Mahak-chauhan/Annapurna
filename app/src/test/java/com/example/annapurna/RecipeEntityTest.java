// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RecipeEntityTest {

    @Test
    public void testRecipeEntityCreationAndGetters() {
        RecipeEntity recipe = new RecipeEntity("Shahi Paneer", "Mom", "Main Course", "video.mp4");
        assertEquals(2, recipe.getServings());

        recipe.setId(1);
        recipe.setSecretTip("Add a pinch of kasuri methi at the end.");
        recipe.setOccasion("Diwali Special");
        recipe.setCookingNotes("Simmer gently");
        recipe.setIngredients("200g Paneer\n2 Tomatoes");
        recipe.setInstructions("1. Blend tomatoes.\n2. Simmer paneer.");
        recipe.setCalories("350");
        recipe.setProtein("18");
        recipe.setCarbs("12");
        recipe.setFats("24");
        recipe.setPrepTimeMinutes(15);
        recipe.setCookTimeMinutes(20);
        recipe.setServings(6);
        recipe.setDifficulty("Medium");
        recipe.setFavorite(true);
        recipe.setVideoSource(LinkParserUtil.SOURCE_YOUTUBE);
        recipe.setThumbnailUrl("https://img.youtube.com/vi/abc/hqdefault.jpg");

        assertEquals(1, recipe.getId());
        assertEquals("Shahi Paneer", recipe.getName());
        assertEquals("Mom", recipe.getChef());
        assertEquals("Main Course", recipe.getCategory());
        assertEquals("video.mp4", recipe.getVideoPath());
        assertEquals("Add a pinch of kasuri methi at the end.", recipe.getSecretTip());
        assertEquals("Diwali Special", recipe.getOccasion());
        assertEquals("Simmer gently", recipe.getCookingNotes());
        assertEquals("200g Paneer\n2 Tomatoes", recipe.getIngredients());
        assertEquals("1. Blend tomatoes.\n2. Simmer paneer.", recipe.getInstructions());
        assertEquals("350", recipe.getCalories());
        assertEquals("18", recipe.getProtein());
        assertEquals("12", recipe.getCarbs());
        assertEquals("24", recipe.getFats());
        assertEquals(15, recipe.getPrepTimeMinutes());
        assertEquals(20, recipe.getCookTimeMinutes());
        assertEquals(6, recipe.getServings());
        assertEquals("Medium", recipe.getDifficulty());
        assertTrue(recipe.isFavorite());
        assertEquals(LinkParserUtil.SOURCE_YOUTUBE, recipe.getVideoSource());
        assertEquals("https://img.youtube.com/vi/abc/hqdefault.jpg", recipe.getThumbnailUrl());

        recipe.setServings(0);
        assertEquals(2, recipe.getServings());
    }

    @Test
    public void testDefaultConstructorDefaults() {
        RecipeEntity recipe = new RecipeEntity();

        assertEquals(0, recipe.getId());
        assertNull(recipe.getName());
        assertNull(recipe.getChef());
        assertNull(recipe.getCategory());
        assertNull(recipe.getSecretTip());
        assertNull(recipe.getOccasion());
        assertNull(recipe.getCookingNotes());
        assertNull(recipe.getVideoPath());
        assertEquals(0L, recipe.getVideoPlaybackPosition());
        assertFalse(recipe.isFavorite());
        assertEquals(LinkParserUtil.SOURCE_LOCAL, recipe.getVideoSource());
        assertNull(recipe.getThumbnailUrl());
        assertNull(recipe.getIngredients());
        assertNull(recipe.getInstructions());
        assertNull(recipe.getCalories());
        assertNull(recipe.getProtein());
        assertNull(recipe.getCarbs());
        assertNull(recipe.getFats());
        assertEquals(0, recipe.getPrepTimeMinutes());
        assertEquals(0, recipe.getCookTimeMinutes());
        assertNull(recipe.getDifficulty());
        assertEquals(2, recipe.getServings());
        assertEquals(RecipeScalerUtil.DEFAULT_BASE_SERVINGS, recipe.getServings());
    }

    @Test
    public void testSetServingsNormalizesNonPositiveToDefault() {
        RecipeEntity recipe = new RecipeEntity();

        recipe.setServings(0);
        assertEquals(2, recipe.getServings());

        recipe.setServings(-1);
        assertEquals(2, recipe.getServings());

        recipe.setServings(-100);
        assertEquals(2, recipe.getServings());

        recipe.setServings(Integer.MIN_VALUE);
        assertEquals(RecipeScalerUtil.DEFAULT_BASE_SERVINGS, recipe.getServings());
    }

    @Test
    public void testSetServingsPreservesPositiveValues() {
        RecipeEntity recipe = new RecipeEntity();

        recipe.setServings(1);
        assertEquals(1, recipe.getServings());

        recipe.setServings(6);
        assertEquals(6, recipe.getServings());

        // There is no upper clamp: large positive values are kept as-is.
        recipe.setServings(Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, recipe.getServings());
    }

    @Test
    public void testGetVideoSourceFallsBackToLocalWhenNull() {
        RecipeEntity recipe = new RecipeEntity();

        recipe.setVideoSource(null);
        assertEquals(LinkParserUtil.SOURCE_LOCAL, recipe.getVideoSource());
    }
}
