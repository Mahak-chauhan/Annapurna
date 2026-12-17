// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RecipeRepository {

    public interface MealPlanSnapshotCallback {
        void onDeleted(List<MealPlanEntity> affectedMealPlans);
    }

    private final Context appContext;
    private final AppDatabase db;
    private final RecipeDao recipeDao;
    private final MealPlanDao mealPlanDao;
    private final RecipeLabelDao labelDao;
    private final LiveData<List<RecipeEntity>> allRecipes;
    private final ExecutorService executorService;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public RecipeRepository(Application application) {
        this.appContext = application.getApplicationContext();
        db = AppDatabase.getInstance(application);
        recipeDao = db.recipeDao();
        mealPlanDao = db.mealPlanDao();
        labelDao = db.recipeLabelDao();
        allRecipes = recipeDao.getAllRecipes();
        executorService = application instanceof AnnapurnaApp
                ? ((AnnapurnaApp) application).getDiskIOExecutor()
                : Executors.newSingleThreadExecutor();
    }

    public LiveData<List<RecipeEntity>> getAllRecipes() {
        return allRecipes;
    }

    public LiveData<RecipeEntity> getRecipeById(int id) {
        return recipeDao.getRecipeById(id);
    }

    public LiveData<List<String>> getUniqueChefs() {
        return recipeDao.getUniqueChefs();
    }

    public LiveData<List<RecipeLabelEntity>> getAllLabels() { return labelDao.getAllLabels(); }
    public LiveData<List<RecipeLabelCrossRef>> getAllLabelCrossRefs() { return labelDao.getAllCrossRefs(); }
    public LiveData<List<RecipeLabelEntity>> getLabelsForRecipe(int recipeId) {
        return labelDao.getLabelsForRecipe(recipeId);
    }

    /** Creates (or reuses) a label by name. Blank names are ignored. */
    public void createLabel(String rawName) {
        String name = RecipeLabelUtil.normalizeName(rawName);
        if (name.isEmpty()) return;
        executorService.execute(() -> ensureLabelId(name));
    }

    /** Renames a label; renaming onto an existing label merges assignments into it. */
    public void renameLabel(int labelId, String rawName) {
        String name = RecipeLabelUtil.normalizeName(rawName);
        if (labelId <= 0 || name.isEmpty()) return;
        executorService.execute(() -> db.runInTransaction(() -> {
            RecipeLabelEntity existing = labelDao.getLabelByName(name);
            if (existing != null && existing.getId() != labelId) {
                labelDao.moveCrossRefs(labelId, existing.getId());
                labelDao.deleteLabelById(labelId);
            } else {
                RecipeLabelEntity label = new RecipeLabelEntity(name);
                label.setId(labelId);
                labelDao.updateLabel(label);
            }
        }));
    }

    /** Removes a label and its assignments; recipes themselves are kept. */
    public void deleteLabel(int labelId) {
        if (labelId <= 0) return;
        executorService.execute(() -> labelDao.deleteLabelById(labelId));
    }

    public void insertWithLabels(RecipeEntity recipe, List<String> labelNames) {
        executorService.execute(() -> db.runInTransaction(() -> {
            long id = recipeDao.insertRecipe(recipe);
            recipe.setId((int) id);
            replaceLabels(recipe.getId(), labelNames);
        }));
    }

    public void updateWithLabels(RecipeEntity recipe, List<String> labelNames) {
        executorService.execute(() -> {
            db.runInTransaction(() -> {
                recipeDao.updateRecipe(recipe);
                replaceLabels(recipe.getId(), labelNames);
            });
            mealPlanDao.updateRecipeNameForMealPlans(recipe.getId(), recipe.getName());
            MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(appContext);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
        });
    }

    private int ensureLabelId(String name) {
        RecipeLabelEntity existing = labelDao.getLabelByName(name);
        if (existing != null) return existing.getId();
        long id = labelDao.insertLabel(new RecipeLabelEntity(name));
        if (id > 0) return (int) id;
        RecipeLabelEntity raced = labelDao.getLabelByName(name);
        return raced != null ? raced.getId() : -1;
    }

    private void replaceLabels(int recipeId, List<String> labelNames) {
        labelDao.deleteCrossRefsForRecipe(recipeId);
        List<RecipeLabelCrossRef> refs = new ArrayList<>();
        for (String name : RecipeLabelUtil.normalizeNames(labelNames)) {
            int labelId = ensureLabelId(name);
            if (labelId > 0) refs.add(new RecipeLabelCrossRef(recipeId, labelId));
        }
        if (!refs.isEmpty()) labelDao.insertCrossRefs(refs);
    }

    public void insert(RecipeEntity recipe) {
        executorService.execute(() -> recipeDao.insertRecipe(recipe));
    }

    public void update(RecipeEntity recipe) {
        executorService.execute(() -> {
            recipeDao.updateRecipe(recipe);
            mealPlanDao.updateRecipeNameForMealPlans(recipe.getId(), recipe.getName());
            MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(appContext);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
        });
    }

    public void delete(RecipeEntity recipe) {
        executorService.execute(() -> {
            mealPlanDao.deleteMealPlansByRecipeId(recipe.getId());
            recipeDao.deleteRecipe(recipe);
            MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(appContext);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
        });
    }

    public void deleteWithMealPlanSnapshot(RecipeEntity recipe, MealPlanSnapshotCallback callback) {
        executorService.execute(() -> {
            List<MealPlanEntity> affected = mealPlanDao.getMealPlansByRecipeId(recipe.getId());
            mealPlanDao.deleteMealPlansByRecipeId(recipe.getId());
            recipeDao.deleteRecipe(recipe);
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
            if (callback != null) {
                List<MealPlanEntity> safeList = affected != null ? affected : Collections.emptyList();
                mainHandler.post(() -> callback.onDeleted(safeList));
            }
        });
    }

    public void restoreRecipeWithMealPlans(RecipeEntity recipe, List<MealPlanEntity> mealPlans) {
        executorService.execute(() -> {
            recipeDao.insertRecipe(recipe);
            if (mealPlans != null && !mealPlans.isEmpty()) {
                mealPlanDao.insertMealPlans(mealPlans);
            }
            TodayMealWidgetProvider.sendRefreshBroadcast(appContext);
        });
    }

    public void cleanupOrphanedMedia() {
        executorService.execute(() -> MediaStorageCleanupUtil.cleanupOrphanedLocalMedia(appContext));
    }

    public void updateFavoriteStatus(int id, boolean isFavorite) {
        executorService.execute(() -> recipeDao.updateFavoriteStatus(id, isFavorite));
    }
}
