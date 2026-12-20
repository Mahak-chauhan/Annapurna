// SPDX-License-Identifier: MIT
package com.example.annapurna;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class SampleRecipeSeederTest {

    @Test
    public void createStarterRecipes_returnsExpectedRecipes() {
        List<RecipeEntity> recipes = SampleRecipeSeeder.createStarterRecipes();

        assertEquals(4, recipes.size());

        String[] expectedNames = {
                "Grandma's Dal Tadka",
                "Kadak Masala Chai",
                "Kanda Batata Poha",
                "Festive Besan Ladoo"
        };

        String[] expectedChefs = {
                "Dadi", "Mom", "Shashank", "Nani"
        };

        String[] expectedCategories = {
                "Main Course", "Beverages", "Breakfast", "Sweets"
        };

        for (int i = 0; i < recipes.size(); i++) {
            RecipeEntity recipe = recipes.get(i);

            assertEquals(expectedNames[i], recipe.getName());
            assertEquals(expectedChefs[i], recipe.getChef());
            assertEquals(expectedCategories[i], recipe.getCategory());
        }
    }

    @Test
    public void createStarterRecipes_containsValidRecipeDetails() {
        List<RecipeEntity> recipes = SampleRecipeSeeder.createStarterRecipes();

        for (RecipeEntity recipe : recipes) {
            assertNotNull(recipe.getName());
            assertFalse(recipe.getName().trim().isEmpty());

            assertNotNull(recipe.getChef());
            assertFalse(recipe.getChef().trim().isEmpty());

            assertNotNull(recipe.getCategory());
            assertFalse(recipe.getCategory().trim().isEmpty());

            assertNotNull(recipe.getIngredients());
            assertFalse(recipe.getIngredients().trim().isEmpty());

            assertNotNull(recipe.getInstructions());
            assertFalse(recipe.getInstructions().trim().isEmpty());

            assertTrue("Servings must be positive for " + recipe.getName(),
                    recipe.getServings() > 0);
        }
    }

    @Test
    public void hindiStartersAreInHindiWithCanonicalKeys() {
        List<RecipeEntity> recipes = SampleRecipeSeeder.createStarterRecipes(true);
        assertEquals(4, recipes.size());
        String[] expectedCategories = {"Main Course", "Beverages", "Breakfast", "Sweets"};
        String[] expectedDifficulties = {"Easy", "Easy", "Easy", "Medium"};
        for (int i = 0; i < recipes.size(); i++) {
            RecipeEntity recipe = recipes.get(i);
            assertTrue(recipe.getName().matches(".*[\u0900-\u097F].*"));
            assertTrue(recipe.getIngredients().matches("(?s).*[\u0900-\u097F].*"));
            assertTrue(recipe.getInstructions().matches("(?s).*[\u0900-\u097F].*"));
            assertEquals(expectedCategories[i], recipe.getCategory());
            assertEquals(expectedDifficulties[i], recipe.getDifficulty());
        }
    }

    @Test
    public void marathiStartersAreInMarathiWithCanonicalKeys() {
        List<RecipeEntity> recipes = SampleRecipeSeeder.createStarterRecipes("mr");
        assertEquals(4, recipes.size());
        String[] expectedCategories = {"Main Course", "Beverages", "Breakfast", "Sweets"};
        String[] expectedDifficulties = {"Easy", "Easy", "Easy", "Medium"};
        for (int i = 0; i < recipes.size(); i++) {
            RecipeEntity recipe = recipes.get(i);
            assertTrue(recipe.getName().matches(".*[\u0900-\u097F].*"));
            assertTrue(recipe.getIngredients().matches("(?s).*[\u0900-\u097F].*"));
            assertTrue(recipe.getInstructions().matches("(?s).*[\u0900-\u097F].*"));
            assertEquals(expectedCategories[i], recipe.getCategory());
            assertEquals(expectedDifficulties[i], recipe.getDifficulty());
        }
    }
}
