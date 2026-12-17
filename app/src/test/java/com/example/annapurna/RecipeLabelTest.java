// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class RecipeLabelTest {

    @Test
    public void parseLabelInput_trimsDedupesAndDropsBlanks() {
        // Dedupe is case-insensitive and keeps the first occurrence as typed
        // ("Festival", not "FESTIVAL"); label casing is otherwise preserved.
        assertEquals(Arrays.asList("Festival", "kids favorites"),
                RecipeLabelUtil.parseLabelInput(" Festival, ,kids   favorites , FESTIVAL "));
        assertEquals(Collections.emptyList(), RecipeLabelUtil.parseLabelInput(null));
        assertEquals("Festival, Kids favorites",
                RecipeLabelUtil.formatLabelInput(Arrays.asList("Festival", "Kids favorites")));
    }

    @Test
    public void recipeHasLabel_filtersOnlySelectedLabel() {
        List<RecipeLabelCrossRef> refs = Arrays.asList(
                new RecipeLabelCrossRef(1, 10), new RecipeLabelCrossRef(1, 11),
                new RecipeLabelCrossRef(2, 11));
        assertTrue(RecipeLabelUtil.recipeHasLabel(1, 0, refs));
        assertTrue(RecipeLabelUtil.recipeHasLabel(1, 10, refs));
        assertFalse(RecipeLabelUtil.recipeHasLabel(2, 10, refs));
        assertFalse(RecipeLabelUtil.recipeHasLabel(1, 10, null));
    }

    @Test
    public void backupRoundTrip_preservesLabelsIncludingUnassigned() throws Exception {
        RecipeEntity recipe = new RecipeEntity("Halwa", "Mom", "Sweets", "");
        recipe.setLabelNames(Arrays.asList("Festival", "Grandma's recipes"));
        BackupHelper.BackupBundle bundle = new BackupHelper.BackupBundle();
        bundle.recipes.add(recipe);
        bundle.labels.add(new RecipeLabelEntity("Festival"));
        bundle.labels.add(new RecipeLabelEntity("Unused label"));

        BackupHelper.BackupBundle restored = BackupHelper.parseBackupBundleFromJsonString(
                BackupHelper.serializeBackupBundleToJsonString(bundle));

        assertEquals(Arrays.asList("Festival", "Grandma's recipes"),
                restored.recipes.get(0).getLabelNames());
        List<String> labelNames = restored.labels.stream()
                .map(RecipeLabelEntity::getName).collect(Collectors.toList());
        assertTrue(labelNames.contains("Unused label"));
        assertTrue(labelNames.contains("Grandma's recipes"));
    }

    @Test
    public void oldBackupWithoutLabels_stillParses() throws Exception {
        String json = "{\"version\":3,\"recipes\":[{\"name\":\"Poha\",\"chef\":\"Mom\","
                + "\"category\":\"Breakfast\",\"videoPath\":\"\"}]}";
        BackupHelper.BackupBundle restored = BackupHelper.parseBackupBundleFromJsonString(json);
        assertEquals(1, restored.recipes.size());
        assertTrue(restored.recipes.get(0).getLabelNames().isEmpty());
        assertTrue(restored.labels.isEmpty());
    }
}
