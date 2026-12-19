// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure logic lifted out of RecipeDetailActivity: duplication field copy,
 * share text assembly, meta/nutrition joining, index clamping, and the
 * grocery candidate planning behind "add ingredients to grocery list".
 * No Android types, so every method is unit testable on the JVM.
 */
public final class RecipeDetailHelper {

    /** Canonical (stored) day names, in dialog order. */
    public static final String[] CANONICAL_DAYS = new String[]{
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };

    public static final String DEFAULT_DIFFICULTY = "Easy";
    public static final String META_SEPARATOR = "  \u2022  ";
    public static final String NUTRITION_SEPARATOR = "   ";
    /** Shown as the total time when a recipe stores no prep/cook time. */
    public static final int FALLBACK_TOTAL_MINUTES = 15;
    public static final int MIN_SERVINGS = 1;
    public static final int MAX_SERVINGS = 50;

    private RecipeDetailHelper() {
    }

    public static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    public static int clampServingCount(int servingCount) {
        return Math.max(MIN_SERVINGS, Math.min(MAX_SERVINGS, servingCount));
    }

    /** Clamps a step index into range; an empty step list clamps to 0. */
    public static int clampStepIndex(int index, int stepCount) {
        if (stepCount <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(index, stepCount - 1));
    }

    public static int totalTimeMinutes(RecipeEntity recipe) {
        return recipe.getPrepTimeMinutes() + recipe.getCookTimeMinutes();
    }

    public static int displayTotalMinutes(RecipeEntity recipe) {
        int total = totalTimeMinutes(recipe);
        return total > 0 ? total : FALLBACK_TOTAL_MINUTES;
    }

    /** Stored difficulty as-is, or the default when blank. */
    public static String difficultyOrDefault(RecipeEntity recipe) {
        return hasText(recipe.getDifficulty()) ? recipe.getDifficulty() : DEFAULT_DIFFICULTY;
    }

    public static String joinMetaParts(List<String> parts) {
        return String.join(META_SEPARATOR, parts);
    }

    public static String joinNutritionParts(List<String> parts) {
        return String.join(NUTRITION_SEPARATOR, parts).trim();
    }

    /**
     * Field-by-field copy for the duplicate action. The copy is a new row:
     * no id, not a favourite, playback position reset, and label assignments
     * are not carried over, matching the previous inline copy exactly.
     */
    public static RecipeEntity duplicateOf(RecipeEntity source, String copyName) {
        if (source == null) {
            return null;
        }
        RecipeEntity copy = new RecipeEntity(
                copyName, source.getChef(), source.getCategory(), source.getVideoPath());
        copy.setSecretTip(source.getSecretTip());
        copy.setOccasion(source.getOccasion());
        copy.setCookingNotes(source.getCookingNotes());
        copy.setIngredients(source.getIngredients());
        copy.setInstructions(source.getInstructions());
        copy.setCalories(source.getCalories());
        copy.setProtein(source.getProtein());
        copy.setCarbs(source.getCarbs());
        copy.setFats(source.getFats());
        copy.setPrepTimeMinutes(source.getPrepTimeMinutes());
        copy.setCookTimeMinutes(source.getCookTimeMinutes());
        copy.setDifficulty(source.getDifficulty());
        copy.setServings(source.getServings());
        copy.setFavorite(false);
        copy.setVideoSource(source.getVideoSource());
        copy.setThumbnailUrl(source.getThumbnailUrl());
        copy.setVideoPlaybackPosition(0L);
        return copy;
    }

    /** Ingredient lines parsed, scaled to the serving count, and converted. */
    public static List<String> scaledIngredientLines(
            String rawIngredients, int baseServings, int servingCount, boolean useMetricUnits) {
        List<String> scaled = new ArrayList<>();
        for (String line : RecipeScalerUtil.parseIngredientLines(rawIngredients)) {
            scaled.add(RecipeScalerUtil.scaleAndConvertIngredientLine(
                    line, baseServings, servingCount, useMetricUnits));
        }
        return scaled;
    }

    /** Already-localised labels for {@link #buildPlainTextShare}. */
    public static final class ShareLabels {
        public final String chefLabel;
        public final String ingredientsHeader;
        public final String instructionsLabel;
        /** Formatted occasion line, or null when the recipe has no occasion. */
        public final String occasionLabel;
        public final String secretTipLabel;
        public final String notesLabel;
        public final String footer;

        public ShareLabels(String chefLabel, String ingredientsHeader, String instructionsLabel,
                           String occasionLabel, String secretTipLabel, String notesLabel,
                           String footer) {
            this.chefLabel = chefLabel;
            this.ingredientsHeader = ingredientsHeader;
            this.instructionsLabel = instructionsLabel;
            this.occasionLabel = occasionLabel;
            this.secretTipLabel = secretTipLabel;
            this.notesLabel = notesLabel;
            this.footer = footer;
        }
    }

    /** Plain-text share body; scaled ingredient lines are supplied by the caller. */
    public static String buildPlainTextShare(
            RecipeEntity recipe, ShareLabels labels, List<String> scaledIngredients) {
        StringBuilder shareText = new StringBuilder();
        shareText.append("*").append(recipe.getName()).append("*\n");
        shareText.append(labels.chefLabel).append("\n\n");

        if (recipe.getVideoPath() != null && !recipe.getVideoPath().isEmpty()) {
            shareText.append("Video / Link: ").append(recipe.getVideoPath()).append("\n\n");
        }
        if (scaledIngredients != null && !scaledIngredients.isEmpty()) {
            shareText.append("*").append(labels.ingredientsHeader).append(":*\n");
            for (String item : scaledIngredients) {
                shareText.append("- ").append(item).append("\n");
            }
            shareText.append("\n");
        }
        if (hasText(recipe.getInstructions())) {
            shareText.append("*").append(labels.instructionsLabel).append(":*\n")
                    .append(recipe.getInstructions()).append("\n\n");
        }
        if (labels.occasionLabel != null) {
            shareText.append(labels.occasionLabel).append("\n\n");
        }
        if (hasText(recipe.getSecretTip())) {
            shareText.append(labels.secretTipLabel).append(": ")
                    .append(recipe.getSecretTip()).append("\n\n");
        }
        if (hasText(recipe.getCookingNotes())) {
            shareText.append(labels.notesLabel).append(": ")
                    .append(recipe.getCookingNotes()).append("\n\n");
        }

        shareText.append(labels.footer);
        return shareText.toString();
    }

    /** Lower-cased trimmed names of unpurchased grocery items, for de-duplication. */
    public static Set<String> unpurchasedGroceryKeys(List<GroceryItemEntity> items) {
        Set<String> keys = new HashSet<>();
        if (items != null) {
            for (GroceryItemEntity item : items) {
                if (item != null && !item.isPurchased() && item.getName() != null) {
                    keys.add(item.getName().trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return keys;
    }

    public enum GroceryCandidateState {
        NEW, ON_LIST, IN_PANTRY
    }

    /**
     * Classifies each candidate ingredient against the current grocery list
     * and pantry, in candidate order. On-list wins over in-pantry.
     */
    public static List<GroceryCandidateState> classifyGroceryCandidates(
            List<String> candidateNames, Set<String> existingKeys,
            List<PantryItemEntity> pantryItems) {
        List<GroceryCandidateState> states = new ArrayList<>();
        if (candidateNames == null) {
            return states;
        }
        for (String candidate : candidateNames) {
            boolean onList = existingKeys != null
                    && existingKeys.contains(candidate.trim().toLowerCase(Locale.ROOT));
            boolean inPantry = false;
            if (pantryItems != null) {
                for (PantryItemEntity pantryItem : pantryItems) {
                    if (pantryItem != null
                            && RecipeScalerUtil.matchesPantryItem(candidate, pantryItem.getName())) {
                        inPantry = true;
                        break;
                    }
                }
            }
            states.add(onList ? GroceryCandidateState.ON_LIST
                    : inPantry ? GroceryCandidateState.IN_PANTRY
                    : GroceryCandidateState.NEW);
        }
        return states;
    }

    /** Outcome of planning a grocery insert: rows to add plus duplicates skipped. */
    public static final class GroceryInsertPlan {
        public final List<GroceryItemEntity> itemsToAdd;
        public final int skippedDuplicates;

        GroceryInsertPlan(List<GroceryItemEntity> itemsToAdd, int skippedDuplicates) {
            this.itemsToAdd = itemsToAdd;
            this.skippedDuplicates = skippedDuplicates;
        }
    }

    /**
     * Picks which selected names still need inserting. {@code existingKeys}
     * is updated as names are accepted, so duplicates inside the selection
     * itself are skipped too.
     */
    public static GroceryInsertPlan planGroceryInsert(
            List<String> selectedNames, Set<String> existingKeys, String recipeName) {
        List<GroceryItemEntity> itemsToAdd = new ArrayList<>();
        int skipped = 0;
        if (selectedNames != null) {
            for (String candidate : selectedNames) {
                if (existingKeys.add(candidate.trim().toLowerCase(Locale.ROOT))) {
                    itemsToAdd.add(new GroceryItemEntity(candidate, recipeName));
                } else {
                    skipped++;
                }
            }
        }
        return new GroceryInsertPlan(itemsToAdd, skipped);
    }
}
