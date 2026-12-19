// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class RecipeFilterHelperTest {

    private static RecipeEntity recipe(int id, String name, String category) {
        RecipeEntity recipe = new RecipeEntity(name, "Mom", category, "");
        recipe.setId(id);
        return recipe;
    }

    private static List<String> names(List<RecipeEntity> recipes) {
        List<String> names = new ArrayList<>();
        for (RecipeEntity recipe : recipes) {
            names.add(recipe.getName());
        }
        return names;
    }

    @Test
    public void matchesCategory_handlesSpecialAndLegacyCategories() {
        RecipeEntity cake = recipe(1, "Cake", "Dessert");
        RecipeEntity chai = recipe(2, "Chai", "Beverage");
        RecipeEntity poha = recipe(3, "Poha", "breakfast");
        poha.setFavorite(true);
        poha.setPrepTimeMinutes(5);
        poha.setCookTimeMinutes(10);

        assertTrue(RecipeFilterHelper.matchesCategory(cake, RecipeFilterHelper.CATEGORY_ALL));
        assertTrue(RecipeFilterHelper.matchesCategory(cake, RecipeFilterHelper.CATEGORY_SWEETS));
        assertTrue(RecipeFilterHelper.matchesCategory(chai, RecipeFilterHelper.CATEGORY_BEVERAGES));
        assertTrue(RecipeFilterHelper.matchesCategory(poha, RecipeFilterHelper.CATEGORY_BREAKFAST));
        assertTrue(RecipeFilterHelper.matchesCategory(poha, RecipeFilterHelper.CATEGORY_FAVORITES));
        assertTrue(RecipeFilterHelper.matchesCategory(poha, RecipeFilterHelper.CATEGORY_QUICK));
        assertFalse(RecipeFilterHelper.matchesCategory(cake, RecipeFilterHelper.CATEGORY_FAVORITES));
        // No stored time never counts as quick, and nulls never match.
        assertFalse(RecipeFilterHelper.matchesCategory(cake, RecipeFilterHelper.CATEGORY_QUICK));
        assertFalse(RecipeFilterHelper.matchesCategory(null, RecipeFilterHelper.CATEGORY_ALL));
        assertFalse(RecipeFilterHelper.matchesCategory(cake, null));
        assertFalse(RecipeFilterHelper.matchesCategory(
                recipe(4, "Mystery", null), RecipeFilterHelper.CATEGORY_SNACKS));
    }

    @Test
    public void filterRecipes_searchesFieldsAndLabelNames() {
        RecipeEntity dal = recipe(1, "Dal Tadka", "Main Course");
        dal.setIngredients("lentils, ghee");
        RecipeEntity poha = recipe(2, "Poha", "Breakfast");
        poha.setOccasion("Diwali");
        RecipeEntity chai = recipe(3, "Masala Chai", "Beverages");
        List<RecipeEntity> all = Arrays.asList(dal, poha, chai);

        RecipeLabelEntity festive = new RecipeLabelEntity("Festive");
        festive.setId(7);
        List<RecipeLabelCrossRef> refs = Collections.singletonList(new RecipeLabelCrossRef(2, 7));
        List<RecipeLabelEntity> labels = Collections.singletonList(festive);

        assertEquals(Collections.singletonList("Dal Tadka"), names(RecipeFilterHelper.filterRecipes(
                all, "GHEE", RecipeFilterHelper.CATEGORY_ALL, 0, refs, labels,
                RecipeFilterHelper.SORT_NEWEST, Locale.ROOT)));
        assertEquals(Collections.singletonList("Poha"), names(RecipeFilterHelper.filterRecipes(
                all, "festive", RecipeFilterHelper.CATEGORY_ALL, 0, refs, labels,
                RecipeFilterHelper.SORT_NEWEST, Locale.ROOT)));
        // Category chip and label chip narrow together.
        assertEquals(Collections.singletonList("Poha"), names(RecipeFilterHelper.filterRecipes(
                all, "", RecipeFilterHelper.CATEGORY_BREAKFAST, 7, refs, labels,
                RecipeFilterHelper.SORT_NEWEST, Locale.ROOT)));
        assertTrue(RecipeFilterHelper.filterRecipes(
                all, "", RecipeFilterHelper.CATEGORY_BREAKFAST, 9, refs, labels,
                RecipeFilterHelper.SORT_NEWEST, Locale.ROOT).isEmpty());
        // Null query/list behave like an empty search over no recipes.
        assertEquals(3, RecipeFilterHelper.filterRecipes(
                all, null, RecipeFilterHelper.CATEGORY_ALL, 0, null, null,
                RecipeFilterHelper.SORT_NEWEST, Locale.ROOT).size());
        assertTrue(RecipeFilterHelper.filterRecipes(
                null, "dal", RecipeFilterHelper.CATEGORY_ALL, 0, null, null,
                RecipeFilterHelper.SORT_NEWEST, Locale.ROOT).isEmpty());
    }

    @Test
    public void sortRecipes_ordersEachMode() {
        RecipeEntity banana = recipe(1, "Banana Bread", "Sweets");
        banana.setPrepTimeMinutes(10);
        banana.setCookTimeMinutes(50);
        RecipeEntity apple = recipe(2, "apple pie", "Sweets");
        apple.setFavorite(true);
        RecipeEntity cherry = recipe(3, "Cherry Jam", "Sweets");
        cherry.setPrepTimeMinutes(5);
        cherry.setCookTimeMinutes(5);
        List<RecipeEntity> recipes = Arrays.asList(banana, apple, cherry);

        List<RecipeEntity> byName = new ArrayList<>(recipes);
        RecipeFilterHelper.sortRecipes(byName, RecipeFilterHelper.SORT_AZ);
        assertEquals(Arrays.asList("apple pie", "Banana Bread", "Cherry Jam"), names(byName));

        // Unknown total time sorts last in quickest mode.
        List<RecipeEntity> byTime = new ArrayList<>(recipes);
        RecipeFilterHelper.sortRecipes(byTime, RecipeFilterHelper.SORT_QUICKEST);
        assertEquals(Arrays.asList("Cherry Jam", "Banana Bread", "apple pie"), names(byTime));

        List<RecipeEntity> byFavorite = new ArrayList<>(recipes);
        RecipeFilterHelper.sortRecipes(byFavorite, RecipeFilterHelper.SORT_FAVORITES);
        assertEquals(Arrays.asList("apple pie", "Cherry Jam", "Banana Bread"), names(byFavorite));

        List<RecipeEntity> newest = new ArrayList<>(recipes);
        RecipeFilterHelper.sortRecipes(newest, RecipeFilterHelper.SORT_NEWEST);
        assertEquals(Arrays.asList("Cherry Jam", "apple pie", "Banana Bread"), names(newest));

        List<RecipeEntity> unknownMode = new ArrayList<>(recipes);
        RecipeFilterHelper.sortRecipes(unknownMode, 99);
        assertEquals(names(newest), names(unknownMode));
    }

    @Test
    public void countAndFind_coverNulls() {
        RecipeEntity dal = recipe(1, "Dal", "Main Course");
        List<RecipeEntity> recipes = Arrays.asList(dal, recipe(2, "Poha", "Breakfast"));
        assertEquals(1, RecipeFilterHelper.countForCategory(
                recipes, RecipeFilterHelper.CATEGORY_MAIN_COURSE));
        assertEquals(0, RecipeFilterHelper.countForCategory(null, RecipeFilterHelper.CATEGORY_ALL));
        assertSame(dal, RecipeFilterHelper.findRecipeById(recipes, 1));
        assertNull(RecipeFilterHelper.findRecipeById(recipes, 99));
        assertNull(RecipeFilterHelper.findRecipeById(null, 1));
    }
}
