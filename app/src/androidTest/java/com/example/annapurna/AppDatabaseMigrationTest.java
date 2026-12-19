// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class AppDatabaseMigrationTest {

    private static final String TEST_DB = "migration-test-db";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase.class
    );

    @Test
    public void migrate5To6AddsServingsDefault2() throws IOException {
        try (SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 5)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, isFavorite, videoPlaybackPosition) " +
                    "VALUES ('Khichdi', 'Mom', 'Main Course', '', 10, 20, 0, 0)");
        }

        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(TEST_DB, 6, true, AppDatabase.MIGRATION_5_6)) {
            try (android.database.Cursor cursor = db.query("SELECT name, servings FROM recipes WHERE name = 'Khichdi'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Khichdi", cursor.getString(0));
                assertEquals(2, cursor.getInt(1));
            }
        }
    }

    @Test
    public void migrate6To7CreatesLabelTablesAndKeepsRecipes() throws IOException {
        try (SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 6)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, videoPlaybackPosition, isFavorite, servings) "
                    + "VALUES ('Khichdi', 'Mom', 'Main Course', '', 10, 20, 0, 0, 2)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(TEST_DB, 7, true, AppDatabase.MIGRATION_6_7)) {
            try (android.database.Cursor cursor = db.query("SELECT name FROM recipes WHERE name = 'Khichdi'")) {
                assertTrue(cursor.moveToFirst());
            }
            db.execSQL("INSERT INTO recipe_labels (name) VALUES ('Festival')");
            db.execSQL("INSERT INTO recipe_label_cross_ref (recipeId, labelId) "
                    + "SELECT id, (SELECT id FROM recipe_labels WHERE name = 'Festival') FROM recipes");
            // Deleting a label removes only its assignments, not the recipe.
            db.execSQL("PRAGMA foreign_keys = ON");
            db.execSQL("DELETE FROM recipe_labels WHERE name = 'Festival'");
            try (android.database.Cursor cursor = db.query("SELECT COUNT(*) FROM recipes")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(1, cursor.getInt(0));
            }
            try (android.database.Cursor cursor = db.query("SELECT COUNT(*) FROM recipe_label_cross_ref")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(0, cursor.getInt(0));
            }
        }
    }

    @Test
    public void migrate7To8AddsNullablePantryExpiry() throws IOException {
        String dbName = TEST_DB + "-7-8";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 7)) {
            db.execSQL("INSERT INTO pantry_items (name, quantity, isAvailable) "
                    + "VALUES ('Turmeric', '100g', 1)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                dbName, 8, true, AppDatabase.MIGRATION_7_8)) {
            // Existing rows survive with no expiry set...
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, quantity, expiryDateMillis FROM pantry_items")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Turmeric", cursor.getString(0));
                assertEquals("100g", cursor.getString(1));
                assertTrue(cursor.isNull(2));
            }
            // ...and the new column accepts a value.
            db.execSQL("UPDATE pantry_items SET expiryDateMillis = 1893456000000 "
                    + "WHERE name = 'Turmeric'");
            try (android.database.Cursor cursor = db.query(
                    "SELECT expiryDateMillis FROM pantry_items WHERE name = 'Turmeric'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals(1893456000000L, cursor.getLong(0));
            }
        }
    }

    @Test
    public void migrate5To8FullChainPreservesAllData() throws IOException {
        String dbName = TEST_DB + "-5-8";
        try (SupportSQLiteDatabase db = helper.createDatabase(dbName, 5)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, isFavorite, videoPlaybackPosition) "
                    + "VALUES ('Khichdi', 'Mom', 'Main Course', '', 10, 20, 1, 0)");
            db.execSQL("INSERT INTO grocery_items (name, source, isPurchased, timestamp) "
                    + "VALUES ('Rice', 'Khichdi', 0, 1700000000000)");
            db.execSQL("INSERT INTO meal_plans (dayOfWeek, mealType, recipeId, recipeName) "
                    + "SELECT 'Monday', 'Dinner', id, name FROM recipes");
            db.execSQL("INSERT INTO pantry_items (name, quantity, isAvailable) "
                    + "VALUES ('Turmeric', '100g', 1)");
        }

        // The same migration chain AppDatabase.getInstance registers,
        // validated against the exported v8 schema.
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(dbName, 8, true,
                AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7, AppDatabase.MIGRATION_7_8)) {
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, chef, isFavorite, servings FROM recipes")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Khichdi", cursor.getString(0));
                assertEquals("Mom", cursor.getString(1));
                assertEquals(1, cursor.getInt(2));
                // Added by 5->6 with its default.
                assertEquals(2, cursor.getInt(3));
            }
            assertEquals(1, countRows(db, "grocery_items"));
            assertEquals(1, countRows(db, "meal_plans"));
            try (android.database.Cursor cursor = db.query(
                    "SELECT name, expiryDateMillis FROM pantry_items")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Turmeric", cursor.getString(0));
                // Added by 7->8, unset for pre-existing rows.
                assertTrue(cursor.isNull(1));
            }
            // Label tables from 6->7 exist and are usable at v8.
            db.execSQL("INSERT INTO recipe_labels (name) VALUES ('Comfort')");
            db.execSQL("INSERT INTO recipe_label_cross_ref (recipeId, labelId) "
                    + "SELECT id, (SELECT id FROM recipe_labels WHERE name = 'Comfort') FROM recipes");
            assertEquals(1, countRows(db, "recipe_label_cross_ref"));
        }
    }

    private static int countRows(SupportSQLiteDatabase db, String table) {
        try (android.database.Cursor cursor = db.query("SELECT COUNT(*) FROM " + table)) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }
}
