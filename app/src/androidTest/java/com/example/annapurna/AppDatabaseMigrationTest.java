// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;

import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class AppDatabaseMigrationTest {

    private static final String TEST_DB = "migration-test-db";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            AppDatabase.class
    );

    private static int count(SupportSQLiteDatabase db, String sql) {
        try (Cursor cursor = db.query(sql)) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }

    private static void assertIndex(SupportSQLiteDatabase db, String table, String index,
                                    boolean unique, String column) {
        boolean found = false;
        try (Cursor cursor = db.query("PRAGMA index_list(`" + table + "`)")) {
            int nameColumn = cursor.getColumnIndexOrThrow("name");
            int uniqueColumn = cursor.getColumnIndexOrThrow("unique");
            while (cursor.moveToNext()) {
                if (index.equals(cursor.getString(nameColumn))) {
                    found = true;
                    assertEquals("unique flag for " + index, unique ? 1 : 0,
                            cursor.getInt(uniqueColumn));
                }
            }
        }
        assertTrue("missing index " + index + " on " + table, found);
        try (Cursor cursor = db.query("PRAGMA index_info(`" + index + "`)")) {
            assertTrue(cursor.moveToFirst());
            assertEquals(column, cursor.getString(cursor.getColumnIndexOrThrow("name")));
            assertFalse("index " + index + " should cover a single column",
                    cursor.moveToNext());
        }
    }

    @Test
    public void migrate5To6AddsServingsDefault2() throws IOException {
        try (SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 5)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, prepTimeMinutes, cookTimeMinutes, isFavorite, videoPlaybackPosition) " +
                    "VALUES ('Khichdi', 'Mom', 'Main Course', '', 10, 20, 0, 0)");
        }

        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(TEST_DB, 6, true, AppDatabase.MIGRATION_5_6)) {
            try (Cursor cursor = db.query("SELECT name, servings FROM recipes WHERE name = 'Khichdi'")) {
                assertTrue(cursor.moveToFirst());
                assertEquals("Khichdi", cursor.getString(0));
                assertEquals(2, cursor.getInt(1));
            }
        }
    }

    @Test
    public void migrate6To7CreatesLabelTablesAndKeepsRecipes() throws IOException {
        try (SupportSQLiteDatabase db = helper.createDatabase(TEST_DB, 6)) {
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, videoPlaybackPosition, isFavorite, prepTimeMinutes, cookTimeMinutes, servings) "
                    + "VALUES ('Khichdi', 'Mom', 'Main Course', '', 0, 0, 10, 20, 2)");
            db.execSQL("INSERT INTO recipes (name, chef, category, videoPath, videoPlaybackPosition, isFavorite, prepTimeMinutes, cookTimeMinutes, servings) "
                    + "VALUES ('Pongal', 'Mom', 'Main Course', '', 0, 0, 10, 20, 2)");
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(TEST_DB, 7, true, AppDatabase.MIGRATION_6_7)) {
            // Foreign-key enforcement must actually be on for the cascade
            // assertions below to mean anything. Set it before any writes,
            // as the pragma is a no-op inside a transaction.
            db.execSQL("PRAGMA foreign_keys = ON");
            assertEquals(1, count(db, "PRAGMA foreign_keys"));
            assertEquals(2, count(db, "SELECT COUNT(*) FROM recipes"));

            // Indices created by the migration match the exported v7 schema.
            assertIndex(db, "recipe_labels", "index_recipe_labels_name", true, "name");
            assertIndex(db, "recipe_label_cross_ref",
                    "index_recipe_label_cross_ref_labelId", false, "labelId");

            // Both cross-ref foreign keys cascade on delete.
            int cascadeForeignKeys = 0;
            try (Cursor cursor = db.query("PRAGMA foreign_key_list(`recipe_label_cross_ref`)")) {
                int onDeleteColumn = cursor.getColumnIndexOrThrow("on_delete");
                while (cursor.moveToNext()) {
                    assertEquals("CASCADE", cursor.getString(onDeleteColumn));
                    cascadeForeignKeys++;
                }
            }
            assertEquals(2, cascadeForeignKeys);

            db.execSQL("INSERT INTO recipe_labels (name) VALUES ('Festival')");
            db.execSQL("INSERT INTO recipe_labels (name) VALUES ('Weeknight')");

            // Label names are unique case-insensitively (COLLATE NOCASE).
            assertThrows(SQLiteConstraintException.class,
                    () -> db.execSQL("INSERT INTO recipe_labels (name) VALUES ('festival')"));
            assertThrows(SQLiteConstraintException.class,
                    () -> db.execSQL("INSERT INTO recipe_labels (name) VALUES ('WEEKNIGHT')"));
            assertEquals(2, count(db, "SELECT COUNT(*) FROM recipe_labels"));

            db.execSQL("INSERT INTO recipe_label_cross_ref (recipeId, labelId) "
                    + "SELECT r.id, l.id FROM recipes r, recipe_labels l "
                    + "WHERE r.name = 'Khichdi' AND l.name = 'Festival'");
            db.execSQL("INSERT INTO recipe_label_cross_ref (recipeId, labelId) "
                    + "SELECT r.id, l.id FROM recipes r, recipe_labels l "
                    + "WHERE r.name = 'Khichdi' AND l.name = 'Weeknight'");
            db.execSQL("INSERT INTO recipe_label_cross_ref (recipeId, labelId) "
                    + "SELECT r.id, l.id FROM recipes r, recipe_labels l "
                    + "WHERE r.name = 'Pongal' AND l.name = 'Festival'");

            // The composite primary key rejects a duplicate assignment.
            assertThrows(SQLiteConstraintException.class,
                    () -> db.execSQL("INSERT INTO recipe_label_cross_ref (recipeId, labelId) "
                            + "SELECT r.id, l.id FROM recipes r, recipe_labels l "
                            + "WHERE r.name = 'Khichdi' AND l.name = 'Festival'"));
            assertEquals(3, count(db, "SELECT COUNT(*) FROM recipe_label_cross_ref"));

            // Deleting a label removes only its assignments, not the recipes.
            db.execSQL("DELETE FROM recipe_labels WHERE name = 'Festival'");
            assertEquals(2, count(db, "SELECT COUNT(*) FROM recipes"));
            assertEquals(1, count(db, "SELECT COUNT(*) FROM recipe_labels"));
            assertEquals(1, count(db, "SELECT COUNT(*) FROM recipe_label_cross_ref"));

            // Deleting a recipe removes only its assignments, not the label.
            db.execSQL("DELETE FROM recipes WHERE name = 'Khichdi'");
            assertEquals(1, count(db, "SELECT COUNT(*) FROM recipes"));
            assertEquals(1, count(db, "SELECT COUNT(*) FROM recipe_labels"));
            assertEquals(0, count(db, "SELECT COUNT(*) FROM recipe_label_cross_ref"));
        }
    }
}
