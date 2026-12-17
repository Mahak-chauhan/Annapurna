// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import java.util.ArrayList;
import java.util.List;

@Entity(tableName = "recipes")
public class RecipeEntity {

    @PrimaryKey(autoGenerate = true)
    private int id;

    private String name;
    private String chef;
    private String category;
    private String secretTip;
    private String occasion;
    private String cookingNotes;
    private String videoPath;
    private long videoPlaybackPosition;
    private boolean isFavorite;

    /** Label names carried for backup/restore; assignments live in recipe_label_cross_ref. */
    @Ignore
    private List<String> labelNames = new ArrayList<>();

    // NEW FIELDS FOR YOUTUBE & INSTAGRAM INTEGRATION
    private String videoSource;  // "LOCAL", "YOUTUBE", or "INSTAGRAM"
    private String thumbnailUrl; // Web image URL for YouTube/Instagram preview

    // NEW FIELDS FOR CHECKLIST & INSTRUCTIONS
    private String ingredients;
    private String instructions;

    // NEW FIELDS FOR NUTRITION SUMMARY
    private String calories;
    private String protein;
    private String carbs;
    private String fats;

    // Required by Room
    public RecipeEntity() {
        this.videoSource = LinkParserUtil.SOURCE_LOCAL;
    }

    // Parameterized constructor for creation (Ignored by Room)
    @Ignore
    public RecipeEntity(String name, String chef, String category, String videoPath) {
        this.name = name;
        this.chef = chef;
        this.category = category;
        this.videoPath = videoPath;
        this.videoSource = LinkParserUtil.SOURCE_LOCAL;
    }

    // Full constructor if needed elsewhere
    @Ignore
    public RecipeEntity(String name, String chef, String category, String secretTip, String occasion, String cookingNotes, String videoPath) {
        this.name = name;
        this.chef = chef;
        this.category = category;
        this.secretTip = secretTip;
        this.occasion = occasion;
        this.cookingNotes = cookingNotes;
        this.videoPath = videoPath;
        this.videoSource = LinkParserUtil.SOURCE_LOCAL;
    }

    // Primary Key Getters & Setters
    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getChef() {
        return chef;
    }

    public void setChef(String chef) {
        this.chef = chef;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getSecretTip() {
        return secretTip;
    }

    public void setSecretTip(String secretTip) {
        this.secretTip = secretTip;
    }

    public String getOccasion() {
        return occasion;
    }

    public void setOccasion(String occasion) {
        this.occasion = occasion;
    }

    public String getCookingNotes() {
        return cookingNotes;
    }

    public void setCookingNotes(String cookingNotes) {
        this.cookingNotes = cookingNotes;
    }

    public String getVideoPath() {
        return videoPath;
    }

    public void setVideoPath(String videoPath) {
        this.videoPath = videoPath;
    }

    public long getVideoPlaybackPosition() {
        return videoPlaybackPosition;
    }

    public void setVideoPlaybackPosition(long videoPlaybackPosition) {
        this.videoPlaybackPosition = videoPlaybackPosition;
    }

    public boolean isFavorite() {
        return isFavorite;
    }

    public void setFavorite(boolean favorite) {
        isFavorite = favorite;
    }

    public String getVideoSource() {
        return videoSource != null ? videoSource : LinkParserUtil.SOURCE_LOCAL;
    }

    public void setVideoSource(String videoSource) {
        this.videoSource = videoSource;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public void setThumbnailUrl(String thumbnailUrl) {
        this.thumbnailUrl = thumbnailUrl;
    }

    // GETTERS AND SETTERS FOR INGREDIENTS & INSTRUCTIONS
    public String getIngredients() {
        return ingredients;
    }

    public void setIngredients(String ingredients) {
        this.ingredients = ingredients;
    }

    public String getInstructions() {
        return instructions;
    }

    public void setInstructions(String instructions) {
        this.instructions = instructions;
    }

    // GETTERS AND SETTERS FOR NUTRITION
    public String getCalories() { return calories; }
    public void setCalories(String calories) { this.calories = calories; }

    public String getProtein() { return protein; }
    public void setProtein(String protein) { this.protein = protein; }

    public String getCarbs() { return carbs; }
    public void setCarbs(String carbs) { this.carbs = carbs; }

    public String getFats() { return fats; }
    public void setFats(String fats) { this.fats = fats; }

    // NEW FIELDS FOR PREP TIME, COOK TIME, DIFFICULTY, BASE SERVINGS
    private int prepTimeMinutes;
    private int cookTimeMinutes;
    private String difficulty;
    private int servings = RecipeScalerUtil.DEFAULT_BASE_SERVINGS;

    public int getPrepTimeMinutes() { return prepTimeMinutes; }
    public void setPrepTimeMinutes(int prepTimeMinutes) { this.prepTimeMinutes = prepTimeMinutes; }

    public int getCookTimeMinutes() { return cookTimeMinutes; }
    public void setCookTimeMinutes(int cookTimeMinutes) { this.cookTimeMinutes = cookTimeMinutes; }

    public String getDifficulty() { return difficulty; }
    public void setDifficulty(String difficulty) { this.difficulty = difficulty; }

    public int getServings() {
        return servings > 0 ? servings : RecipeScalerUtil.DEFAULT_BASE_SERVINGS;
    }

    public void setServings(int servings) {
        this.servings = servings > 0 ? servings : RecipeScalerUtil.DEFAULT_BASE_SERVINGS;
    }

    public List<String> getLabelNames() { return new ArrayList<>(labelNames); }
    public void setLabelNames(List<String> names) {
        this.labelNames = names != null ? new ArrayList<>(names) : new ArrayList<>();
    }
}
