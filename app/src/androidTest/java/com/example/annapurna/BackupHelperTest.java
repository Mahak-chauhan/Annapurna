// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class BackupHelperTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testRoundTripSerializationPreservesAllFields() throws Exception {
        RecipeEntity recipe = new RecipeEntity("Dal Tadka", "Dadi", "Main Course", "https://youtu.be/abc123");
        recipe.setIngredients("1 cup Toor Dal\n1 tsp Turmeric");
        recipe.setInstructions("1. Boil dal.\n2. Add tadka.");
        recipe.setPrepTimeMinutes(10);
        recipe.setCookTimeMinutes(25);
        recipe.setServings(4);
        recipe.setDifficulty("Easy");
        recipe.setCalories("220");
        recipe.setProtein("11");
        recipe.setCarbs("32");
        recipe.setFats("5");
        recipe.setSecretTip("Use pure cow ghee for tadka");
        recipe.setFavorite(true);
        recipe.setVideoSource(LinkParserUtil.SOURCE_YOUTUBE);

        BackupHelper.BackupBundle bundle = new BackupHelper.BackupBundle();
        bundle.recipes.add(recipe);
        bundle.mealPlans.add(new MealPlanEntity("Monday", "Dinner", 1, "Dal Tadka"));
        bundle.groceryItems.add(new GroceryItemEntity("1 cup Toor Dal", "Dal Tadka"));
        bundle.pantryItems.add(new PantryItemEntity("Turmeric", "100g"));

        String json = BackupHelper.serializeBackupBundleToJsonString(bundle);
        BackupHelper.BackupBundle restored = BackupHelper.parseBackupBundleFromJsonString(json);

        assertEquals(1, restored.recipes.size());
        RecipeEntity out = restored.recipes.get(0);
        assertEquals("Dal Tadka", out.getName());
        assertEquals("Dadi", out.getChef());
        assertEquals(4, out.getServings());
        assertEquals("1 cup Toor Dal\n1 tsp Turmeric", out.getIngredients());
        assertEquals("1. Boil dal.\n2. Add tadka.", out.getInstructions());
        assertEquals(10, out.getPrepTimeMinutes());
        assertEquals(25, out.getCookTimeMinutes());
        assertEquals("Easy", out.getDifficulty());
        assertEquals("220", out.getCalories());
        assertTrue(out.isFavorite());

        assertEquals(1, restored.mealPlans.size());
        assertEquals("Monday", restored.mealPlans.get(0).getDayOfWeek());
        assertEquals("Dal Tadka", restored.mealPlans.get(0).getRecipeName());

        assertEquals(1, restored.groceryItems.size());
        assertEquals("1 cup Toor Dal", restored.groceryItems.get(0).getName());

        assertEquals(1, restored.pantryItems.size());
        assertEquals("Turmeric", restored.pantryItems.get(0).getName());
        assertEquals("100g", restored.pantryItems.get(0).getQuantity());
    }

    @Test
    public void testDeduplicateNewRecipes() {
        RecipeEntity existing = new RecipeEntity("Poha", "Mom", "Breakfast", "");
        RecipeEntity duplicate = new RecipeEntity(" poha ", "mom", "Breakfast", "");
        RecipeEntity brandNew = new RecipeEntity("Upma", "Mom", "Breakfast", "");

        List<RecipeEntity> deduped = BackupHelper.deduplicateNewRecipes(
                Collections.singletonList(existing),
                Arrays.asList(duplicate, brandNew)
        );
        assertEquals(1, deduped.size());
        assertEquals("Upma", deduped.get(0).getName());
    }

    @Test
    public void testLegacyArrayBackupCompatibility() throws Exception {
        String legacyJson = "[{\"name\":\"Poha\",\"chef\":\"Mom\",\"category\":\"Breakfast\",\"videoPath\":\"\"}]";
        List<RecipeEntity> restored = BackupHelper.parseRecipesFromJsonString(legacyJson);
        assertEquals(1, restored.size());
        assertEquals("Poha", restored.get(0).getName());
        assertEquals("Mom", restored.get(0).getChef());
        assertEquals(2, restored.get(0).getServings());
    }

    @Test
    public void testPortableZipBackupRoundTripWithPhotos() throws Exception {
        File sourcePhotosDir = tempFolder.newFolder("source_photos");
        File photoFile = new File(sourcePhotosDir, "photo_halwa.jpg");
        byte[] expectedBytes = new byte[]{10, 20, 30, 40, 50};
        try (FileOutputStream fos = new FileOutputStream(photoFile)) {
            fos.write(expectedBytes);
        }

        String originalThumb = "file:///data/user/0/com.example.annapurna/files/recipe_photos/photo_halwa.jpg";
        RecipeEntity recipe = new RecipeEntity("Gajar Halwa", "Mom", "Sweets", "");
        recipe.setThumbnailUrl(originalThumb);
        recipe.setIngredients("500g Carrots\n2 cups Milk");

        BackupHelper.BackupBundle bundle = new BackupHelper.BackupBundle();
        bundle.recipes.add(recipe);
        bundle.mealPlans.add(new MealPlanEntity("Sunday", "Dinner", 1, "Gajar Halwa"));

        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        assertTrue(BackupHelper.writeBackupZipToStream(zipBuffer, bundle, sourcePhotosDir));
        assertEquals(originalThumb, recipe.getThumbnailUrl());

        File targetPhotosDir = tempFolder.newFolder("target_photos");
        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()),
                targetPhotosDir
        );

        assertEquals(1, restored.recipes.size());
        assertEquals(1, restored.mealPlans.size());
        String restoredThumb = restored.recipes.get(0).getThumbnailUrl();
        assertTrue(restoredThumb.startsWith("file://"));
        assertTrue(restoredThumb.contains("photo_halwa.jpg"));

        File[] extractedFiles = targetPhotosDir.listFiles();
        assertTrue(extractedFiles != null && extractedFiles.length == 1);
        assertEquals(expectedBytes.length, extractedFiles[0].length());
    }

    @Test
    public void testPortableZipBackupBlocksZipSlip() throws Exception {
        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipBuffer)) {
            zos.putNextEntry(new ZipEntry("recipe_photos/../../evil.txt"));
            zos.write("malicious".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            String json = "{\"version\":3,\"recipes\":[{\"name\":\"Poha\",\"chef\":\"Mom\",\"category\":\"Breakfast\",\"videoPath\":\"\"}]}";
            zos.putNextEntry(new ZipEntry(BackupHelper.ZIP_BACKUP_JSON_ENTRY));
            zos.write(json.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        File targetPhotosDir = tempFolder.newFolder("safe_target");
        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(zipBuffer.toByteArray()),
                targetPhotosDir
        );

        // A backup containing a path traversal entry is rejected as a
        // whole: nothing is extracted and nothing is restored from it.
        assertEquals(0, restored.recipes.size());
        File escapedFile = new File(tempFolder.getRoot(), "evil.txt");
        assertFalse(escapedFile.exists());
    }
}
