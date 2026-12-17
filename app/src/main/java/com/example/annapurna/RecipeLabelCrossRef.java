// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Ignore;
import androidx.room.Index;

@Entity(tableName = "recipe_label_cross_ref",
        primaryKeys = {"recipeId", "labelId"},
        foreignKeys = {
            @ForeignKey(entity = RecipeEntity.class, parentColumns = "id", childColumns = "recipeId", onDelete = ForeignKey.CASCADE),
            @ForeignKey(entity = RecipeLabelEntity.class, parentColumns = "id", childColumns = "labelId", onDelete = ForeignKey.CASCADE)
        },
        indices = {@Index(value = {"labelId"})})
public class RecipeLabelCrossRef {
    private int recipeId;
    private int labelId;
    public RecipeLabelCrossRef() {}
    @Ignore public RecipeLabelCrossRef(int recipeId, int labelId) { this.recipeId = recipeId; this.labelId = labelId; }
    public int getRecipeId() { return recipeId; }
    public void setRecipeId(int recipeId) { this.recipeId = recipeId; }
    public int getLabelId() { return labelId; }
    public void setLabelId(int labelId) { this.labelId = labelId; }
}
