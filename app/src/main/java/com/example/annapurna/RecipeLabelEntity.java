// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "recipe_labels", indices = {@Index(value = {"name"}, unique = true)})
public class RecipeLabelEntity {
    @PrimaryKey(autoGenerate = true)
    private int id;

    @ColumnInfo(collate = ColumnInfo.NOCASE)
    private String name;

    public RecipeLabelEntity() {}
    @Ignore public RecipeLabelEntity(String name) { this.name = name; }
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
