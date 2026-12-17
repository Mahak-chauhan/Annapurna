// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.annapurna.databinding.ActivityMainBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class MainActivity extends BaseActivity {

    private static final int SORT_NEWEST = 0;
    private static final int SORT_AZ = 1;
    private static final int SORT_QUICKEST = 2;
    private static final int SORT_FAVORITES = 3;

    private ActivityMainBinding binding;
    private RecipeViewModel recipeViewModel;
    private RecipeAdapter recipeAdapter;
    private List<RecipeEntity> fullRecipeList = new ArrayList<>();
    private final List<RecipeEntity> filteredRecipeList = new ArrayList<>();
    private final Random randomPicker = new Random();
    private static final String STATE_SELECTED_CATEGORY = "selected_category";
    private static final String STATE_SEARCH_QUERY = "search_query";
    private static final String STATE_SELECTED_RECIPE_ID = "selected_recipe_id";

    private String selectedCategory = "ALL";
    private int selectedLabelId = 0;
    private List<RecipeLabelEntity> allLabels = new ArrayList<>();
    private List<RecipeLabelCrossRef> labelCrossRefs = new ArrayList<>();
    private int currentSortMode = SORT_NEWEST;
    private int selectedRecipeId = -1;
    private boolean twoPane;
    private boolean suppressCategoryAnnouncement;

    private final ActivityResultLauncher<Intent> recipeDetailLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RecipeDetailActivity.RESULT_RECIPE_DELETED && result.getData() != null) {
                    int deletedId = result.getData().getIntExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, -1);
                    handleRecipeDeletedWithUndo(deletedId);
                }
            });

    @Override
    protected void onBeforeCreate() {
        SplashScreen.installSplashScreen(this);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        handleShortcutIntent(getIntent());
        if (savedInstanceState == null) {
            checkBackupReminderOnLaunch();
        }

        currentSortMode = ThemeHelper.getSavedSortMode(this);

        // Restore browsing state across a fold/unfold or rotation resize.
        // Search text is restored before its TextWatcher is registered below,
        // and the category chip before its checked-state listener.
        if (savedInstanceState != null) {
            String savedCategory = savedInstanceState.getString(STATE_SELECTED_CATEGORY);
            if (savedCategory != null) {
                selectedCategory = savedCategory;
            }
            selectedRecipeId = savedInstanceState.getInt(STATE_SELECTED_RECIPE_ID, -1);
            String savedQuery = savedInstanceState.getString(STATE_SEARCH_QUERY);
            if (savedQuery != null) {
                binding.etSearch.setText(savedQuery);
                binding.etSearch.setSelection(savedQuery.length());
            }
        }
        selectCategoryChip(selectedCategory);

        int windowWidthDp = getResources().getConfiguration().screenWidthDp;
        twoPane = AdaptiveLayout.isTwoPane(windowWidthDp);
        binding.layoutRecipeDetailPane.setVisibility(twoPane ? View.VISIBLE : View.GONE);
        binding.btnOpenFullRecipe.setOnClickListener(v -> {
            if (selectedRecipeId > 0) {
                launchRecipeDetail(selectedRecipeId);
            }
        });

        binding.rvRecipes.setLayoutManager(
                new GridLayoutManager(this, AdaptiveLayout.recipeGridColumns(windowWidthDp)));
        recipeAdapter = new RecipeAdapter(new RecipeAdapter.OnRecipeClickListener() {
            @Override
            public void onRecipeClick(RecipeEntity recipe) {
                openRecipe(recipe);
            }

            @Override
            public void onFavoriteToggle(RecipeEntity recipe) {
                if (recipeViewModel != null) {
                    recipeViewModel.toggleFavorite(recipe.getId(), recipe.isFavorite());
                    AccessibilityUtils.announce(binding.getRoot(), getString(
                            recipe.isFavorite()
                                    ? R.string.announce_favorite_removed
                                    : R.string.announce_favorite_added,
                            recipe.getName()));
                }
            }
        });
        binding.rvRecipes.setAdapter(recipeAdapter);
        AccessibilityUtils.setHeading(binding.txtGreetingHeader);
        AccessibilityUtils.setHeading(binding.txtEmptyTitle);
        updateThemeToggleDescription();
        updateSortDescription();

        binding.rvRecipes.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 8 && binding.fabAddRecipe.isExtended()) {
                    binding.fabAddRecipe.shrink();
                } else if (dy < -8 && !binding.fabAddRecipe.isExtended()) {
                    binding.fabAddRecipe.extend();
                }
            }
        });

        // Observe LiveData from Room via ViewModel
        recipeViewModel = new ViewModelProvider(this).get(RecipeViewModel.class);
        recipeViewModel.getAllRecipes().observe(this, recipes -> {
            fullRecipeList = recipes != null ? recipes : new ArrayList<>();
            updateCategoryChipCounts();
            filterRecipes(binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "");
            refreshDetailPane();
        });

        binding.btnClearFilters.setOnClickListener(v -> {
            binding.etSearch.setText("");
            selectedCategory = "ALL";
            selectedLabelId = 0;
            suppressCategoryAnnouncement = true;
            binding.chipGroupCategories.check(R.id.chipAll);
            suppressCategoryAnnouncement = false;
            rebuildLabelChips();
            filterRecipes("");
            AccessibilityUtils.announce(
                    binding.getRoot(), getString(R.string.announce_filters_cleared));
            AccessibilityUtils.requestAccessibilityFocus(binding.etSearch);
        });
        binding.btnManageLabels.setOnClickListener(v -> showManageLabelsDialog());
        recipeViewModel.getAllLabels().observe(this, labels -> {
            allLabels = labels != null ? labels : new ArrayList<>();
            if (selectedLabelId > 0 && allLabels.stream().noneMatch(l -> l.getId() == selectedLabelId)) {
                selectedLabelId = 0;
            }
            rebuildLabelChips();
            filterRecipes(currentSearchQuery());
        });
        recipeViewModel.getAllLabelCrossRefs().observe(this, refs -> {
            labelCrossRefs = refs != null ? refs : new ArrayList<>();
            filterRecipes(currentSearchQuery());
        });

        binding.btnClearSearch.setOnClickListener(v -> binding.etSearch.setText(""));
        binding.btnSurpriseMe.setOnClickListener(v -> openRandomRecipe());
        binding.btnSortRecipes.setOnClickListener(this::showSortMenu);

        binding.fabAddRecipe.setOnClickListener(v -> {
            ShortcutManagerCompat.reportShortcutUsed(this, "add_recipe");
            startActivity(new Intent(MainActivity.this, AddRecipeActivity.class));
        });
        binding.btnEmptyAddRecipe.setOnClickListener(v -> {
            ShortcutManagerCompat.reportShortcutUsed(this, "add_recipe");
            startActivity(new Intent(MainActivity.this, AddRecipeActivity.class));
        });
        binding.btnSettings
                .setOnClickListener(v -> startActivity(new Intent(MainActivity.this, SettingsActivity.class)));
        binding.btnGrocery.setOnClickListener(v -> {
            ShortcutManagerCompat.reportShortcutUsed(this, "grocery_list");
            startActivity(new Intent(MainActivity.this, GroceryListActivity.class));
        });
        binding.btnMealPlanner
                .setOnClickListener(v -> startActivity(new Intent(MainActivity.this, MealPlannerActivity.class)));

        binding.btnLanguage.setOnClickListener(v -> {
            String next = LanguageHelper.isHindiSelected(this)
                    ? LanguageHelper.LANGUAGE_ENGLISH
                    : LanguageHelper.LANGUAGE_HINDI;
            LanguageHelper.saveAndApplyLanguage(this, next);
            TodayMealWidgetProvider.sendRefreshBroadcast(getApplicationContext());
        });

        binding.btnThemeToggle.setOnClickListener(v -> {
            int currentMode = ThemeHelper.getSavedAppearance(this);
            int nextMode;
            int modeLabelRes;
            if (currentMode == ThemeHelper.APPEARANCE_LIGHT) {
                nextMode = ThemeHelper.APPEARANCE_DARK;
                modeLabelRes = R.string.theme_mode_dark;
            } else if (currentMode == ThemeHelper.APPEARANCE_DARK) {
                nextMode = ThemeHelper.APPEARANCE_SYSTEM;
                modeLabelRes = R.string.theme_mode_system;
            } else {
                nextMode = ThemeHelper.APPEARANCE_LIGHT;
                modeLabelRes = R.string.theme_mode_light;
            }
            ThemeHelper.saveAppearance(this, nextMode);
            Toast.makeText(this, getString(R.string.toast_switched_theme, getString(modeLabelRes)), Toast.LENGTH_SHORT)
                    .show();
            recreate();
        });

        binding.chipGroupCategories.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int checkedId = checkedIds.isEmpty() ? View.NO_ID : checkedIds.get(0);
            if (checkedId == R.id.chipFavorites) {
                selectedCategory = "FAVORITES";
            } else if (checkedId == R.id.chipQuick) {
                selectedCategory = "QUICK";
            } else if (checkedId == R.id.chipBreakfast) {
                selectedCategory = "Breakfast";
            } else if (checkedId == R.id.chipMainCourse) {
                selectedCategory = "Main Course";
            } else if (checkedId == R.id.chipSweets) {
                selectedCategory = "Sweets";
            } else if (checkedId == R.id.chipSnacks) {
                selectedCategory = "Snacks";
            } else if (checkedId == R.id.chipBeverages) {
                selectedCategory = "Beverages";
            } else if (checkedId == R.id.chipSideDish) {
                selectedCategory = "Side Dish";
            } else {
                selectedCategory = "ALL";
            }
            filterRecipes(
                    binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "",
                    !suppressCategoryAnnouncement);
        });

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.btnClearSearch.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                filterRecipes(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                InputMethodManager imm = getSystemService(InputMethodManager.class);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
                }
                v.clearFocus();
                return true;
            }
            return false;
        });
    }

    @Override
    protected void applyWindowInsetsToRoot() {
        if (binding == null) {
            super.applyWindowInsetsToRoot();
            return;
        }
        final int rvInitialBottom = binding.rvRecipes.getPaddingBottom();
        final ViewGroup.MarginLayoutParams fabLp = (ViewGroup.MarginLayoutParams) binding.fabAddRecipe
                .getLayoutParams();
        final int fabInitialBottomMargin = fabLp.bottomMargin;
        final int fabInitialEndMargin = fabLp.getMarginEnd();

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            binding.rvRecipes.setPadding(
                    binding.rvRecipes.getPaddingLeft(),
                    binding.rvRecipes.getPaddingTop(),
                    binding.rvRecipes.getPaddingRight(),
                    rvInitialBottom + bars.bottom);
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) binding.fabAddRecipe.getLayoutParams();
            params.bottomMargin = fabInitialBottomMargin + bars.bottom;
            params.setMarginEnd(fabInitialEndMargin);
            binding.fabAddRecipe.setLayoutParams(params);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void handleRecipeDeletedWithUndo(int deletedId) {
        if (deletedId <= 0 || recipeViewModel == null)
            return;
        for (RecipeEntity recipe : fullRecipeList) {
            if (recipe.getId() == deletedId) {
                recipeViewModel.deleteRecipeWithMealPlanSnapshot(recipe, affectedMealPlans -> {
                    if (isFinishing() || isDestroyed()) {
                        recipeViewModel.cleanupOrphanedMedia();
                        return;
                    }
                    Snackbar.make(
                            binding.getRoot(),
                            getString(R.string.toast_recipe_deleted_undo, recipe.getName()),
                            Snackbar.LENGTH_LONG)
                            .setAnchorView(binding.fabAddRecipe)
                            .setAction(R.string.action_undo,
                                    v -> recipeViewModel.restoreRecipeWithMealPlans(recipe, affectedMealPlans))
                            .addCallback(new Snackbar.Callback() {
                                @Override
                                public void onDismissed(Snackbar transientBottomBar, int event) {
                                    if (event != DISMISS_EVENT_ACTION && recipeViewModel != null) {
                                        recipeViewModel.cleanupOrphanedMedia();
                                    }
                                }
                            })
                            .show();
                });
                return;
            }
        }
    }


    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_SELECTED_CATEGORY, selectedCategory);
        outState.putInt(STATE_SELECTED_RECIPE_ID, selectedRecipeId);
        outState.putString(STATE_SEARCH_QUERY,
                binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "");
    }

    private void selectCategoryChip(String category) {
        int chipId;
        if ("FAVORITES".equals(category)) {
            chipId = R.id.chipFavorites;
        } else if ("QUICK".equals(category)) {
            chipId = R.id.chipQuick;
        } else if ("Breakfast".equals(category)) {
            chipId = R.id.chipBreakfast;
        } else if ("Main Course".equals(category)) {
            chipId = R.id.chipMainCourse;
        } else if ("Sweets".equals(category)) {
            chipId = R.id.chipSweets;
        } else if ("Snacks".equals(category)) {
            chipId = R.id.chipSnacks;
        } else if ("Beverages".equals(category)) {
            chipId = R.id.chipBeverages;
        } else if ("Side Dish".equals(category)) {
            chipId = R.id.chipSideDish;
        } else {
            chipId = R.id.chipAll;
        }
        binding.chipGroupCategories.check(chipId);
    }

    /** Expanded windows show the recipe beside the list; compact ones open it. */
    private void openRecipe(RecipeEntity recipe) {
        selectedRecipeId = recipe.getId();
        if (twoPane) {
            showDetailPane(recipe);
        } else {
            launchRecipeDetail(recipe.getId());
        }
    }

    private void launchRecipeDetail(int recipeId) {
        Intent intent = new Intent(MainActivity.this, RecipeDetailActivity.class);
        intent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, recipeId);
        recipeDetailLauncher.launch(intent);
    }

    /** Rebinds the detail pane after a resize or a recipe list update. */
    private void refreshDetailPane() {
        if (!twoPane) {
            return;
        }
        for (RecipeEntity recipe : fullRecipeList) {
            if (recipe.getId() == selectedRecipeId) {
                showDetailPane(recipe);
                return;
            }
        }
        selectedRecipeId = -1;
        binding.txtDetailPaneName.setText(R.string.detail_pane_placeholder);
        binding.txtDetailPaneMeta.setText("");
        binding.txtDetailPaneIngredients.setText("");
        binding.btnOpenFullRecipe.setVisibility(View.GONE);
    }

    private void showDetailPane(RecipeEntity recipe) {
        binding.txtDetailPaneName.setText(recipe.getName());
        List<String> meta = new ArrayList<>();
        if (recipe.getCategory() != null && !recipe.getCategory().trim().isEmpty()) {
            meta.add(recipe.getCategory().trim());
        }
        if (recipe.getPrepTimeMinutes() > 0) {
            meta.add(getString(R.string.meta_prep_mins, recipe.getPrepTimeMinutes()));
        }
        if (recipe.getCookTimeMinutes() > 0) {
            meta.add(getString(R.string.meta_cook_mins, recipe.getCookTimeMinutes()));
        }
        if (recipe.getServings() > 0) {
            meta.add(getString(R.string.meta_servings, recipe.getServings()));
        }
        binding.txtDetailPaneMeta.setText(String.join(" \u2022 ", meta));
        String ingredients = recipe.getIngredients();
        binding.txtDetailPaneIngredients.setText(
                ingredients != null && !ingredients.trim().isEmpty()
                        ? ingredients.trim()
                        : getString(R.string.empty_ingredients_placeholder));
        binding.btnOpenFullRecipe.setVisibility(View.VISIBLE);
    }

    private void showSortMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu menu = popup.getMenu();
        menu.add(0, SORT_NEWEST, 0, R.string.sort_newest);
        menu.add(0, SORT_AZ, 1, R.string.sort_az);
        menu.add(0, SORT_QUICKEST, 2, R.string.sort_quickest);
        menu.add(0, SORT_FAVORITES, 3, R.string.sort_favorites);
        menu.setGroupCheckable(0, true, true);
        MenuItem selectedItem = menu.findItem(currentSortMode);
        if (selectedItem == null) {
            selectedItem = menu.findItem(SORT_NEWEST);
        }
        if (selectedItem != null) {
            selectedItem.setChecked(true);
        }
        popup.setOnMenuItemClickListener(item -> {
            currentSortMode = item.getItemId();
            ThemeHelper.saveSortMode(this, currentSortMode);
            item.setChecked(true);
            updateSortDescription();
            filterRecipes(binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "");
            AccessibilityUtils.announce(binding.getRoot(), getString(
                    R.string.announce_sort_changed, getString(sortLabelRes(currentSortMode))));
            return true;
        });
        popup.show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateGreetingHeader();
    }

    private void updateGreetingHeader() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greeting;

        if (hour >= 4 && hour < 12) {
            greeting = getString(R.string.good_morning);
        } else if (hour >= 12 && hour < 17) {
            greeting = getString(R.string.good_afternoon);
        } else if (hour >= 17 && hour < 22) {
            greeting = getString(R.string.good_evening);
        } else {
            greeting = getString(R.string.good_night);
        }

        binding.txtGreetingHeader.setText(getString(R.string.greeting_chef, greeting));
    }

    private int sortLabelRes(int sortMode) {
        switch (sortMode) {
            case SORT_AZ:
                return R.string.sort_az;
            case SORT_QUICKEST:
                return R.string.sort_quickest;
            case SORT_FAVORITES:
                return R.string.sort_favorites;
            case SORT_NEWEST:
            default:
                return R.string.sort_newest;
        }
    }

    private void updateSortDescription() {
        binding.btnSortRecipes.setContentDescription(getString(
                R.string.desc_sort_recipes_current, getString(sortLabelRes(currentSortMode))));
    }

    private void updateThemeToggleDescription() {
        int mode = ThemeHelper.getSavedAppearance(this);
        int labelRes = mode == ThemeHelper.APPEARANCE_LIGHT
                ? R.string.theme_mode_light
                : mode == ThemeHelper.APPEARANCE_DARK
                        ? R.string.theme_mode_dark
                        : R.string.theme_mode_system;
        binding.btnThemeToggle.setContentDescription(
                getString(R.string.desc_theme_current, getString(labelRes)));
    }

    private void filterRecipes(String query) {
        filterRecipes(query, false);
    }

    private void filterRecipes(String query, boolean announceResults) {
        String lowerQuery = query.toLowerCase(Locale.getDefault()).trim();
        List<RecipeEntity> filtered = new ArrayList<>();

        for (RecipeEntity r : fullRecipeList) {
            boolean matchesCategory = matchesSelectedCategory(r)
                    && RecipeLabelUtil.recipeHasLabel(r.getId(), selectedLabelId, labelCrossRefs);
            boolean matchesSearch = lowerQuery.isEmpty() ||
                    containsIgnoreCase(r.getName(), lowerQuery) ||
                    containsIgnoreCase(r.getChef(), lowerQuery) ||
                    containsIgnoreCase(r.getCategory(), lowerQuery) ||
                    containsIgnoreCase(r.getOccasion(), lowerQuery) ||
                    containsIgnoreCase(r.getIngredients(), lowerQuery) ||
                    matchesLabelName(r.getId(), lowerQuery);

            if (matchesCategory && matchesSearch) {
                filtered.add(r);
            }
        }

        sortRecipes(filtered);
        filteredRecipeList.clear();
        filteredRecipeList.addAll(filtered);
        recipeAdapter.submitList(filtered);
        updateRecipeListVisibility(filtered);
        if (announceResults) {
            AccessibilityUtils.announce(binding.getRoot(), getResources().getQuantityString(
                    R.plurals.announce_recipe_results_plurals, filtered.size(), filtered.size()));
        }
    }

    private String currentSearchQuery() {
        return binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "";
    }

    private boolean matchesLabelName(int recipeId, String lowerQuery) {
        if (lowerQuery.isEmpty()) return false;
        for (RecipeLabelCrossRef ref : labelCrossRefs) {
            if (ref.getRecipeId() != recipeId) continue;
            for (RecipeLabelEntity label : allLabels) {
                if (label.getId() == ref.getLabelId() && containsIgnoreCase(label.getName(), lowerQuery)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void rebuildLabelChips() {
        binding.chipGroupLabels.removeAllViews();
        addLabelChip(0, getString(R.string.cat_all_labels));
        for (RecipeLabelEntity label : allLabels) {
            addLabelChip(label.getId(), label.getName() != null ? label.getName() : "");
        }
    }

    private void addLabelChip(int labelId, String text) {
        Chip chip = new Chip(this);
        chip.setId(View.generateViewId());
        chip.setText(text);
        chip.setCheckable(true);
        chip.setChecked(labelId == selectedLabelId);
        chip.setChipCornerRadius(12f * getResources().getDisplayMetrics().density);
        chip.setOnClickListener(v -> {
            selectedLabelId = labelId;
            rebuildLabelChips();
            filterRecipes(currentSearchQuery());
        });
        binding.chipGroupLabels.addView(chip);
    }

    private void showManageLabelsDialog() {
        List<String> items = new ArrayList<>();
        items.add(getString(R.string.action_add_label));
        for (RecipeLabelEntity label : allLabels) items.add(label.getName());
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.action_manage_labels)
                .setItems(items.toArray(new CharSequence[0]), (dialog, which) -> {
                    if (which == 0) {
                        showLabelNameDialog(R.string.dialog_add_label_title, "",
                                name -> recipeViewModel.createLabel(name));
                    } else {
                        showLabelActionsDialog(allLabels.get(which - 1));
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showLabelActionsDialog(RecipeLabelEntity label) {
        CharSequence[] actions = {getString(R.string.action_rename), getString(R.string.action_delete)};
        new MaterialAlertDialogBuilder(this)
                .setTitle(label.getName())
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        showLabelNameDialog(R.string.dialog_rename_label_title, label.getName(),
                                name -> recipeViewModel.renameLabel(label.getId(), name));
                    } else {
                        new MaterialAlertDialogBuilder(this)
                                .setTitle(R.string.dialog_delete_label_title)
                                .setMessage(getString(R.string.dialog_delete_label_message, label.getName()))
                                .setPositiveButton(R.string.action_delete,
                                        (d, w) -> recipeViewModel.deleteLabel(label.getId()))
                                .setNegativeButton(R.string.action_cancel, null)
                                .show();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private interface LabelNameCallback { void onName(String name); }

    private void showLabelNameDialog(@StringRes int titleRes, String initial, LabelNameCallback callback) {
        EditText input = new EditText(this);
        input.setHint(R.string.hint_label_name);
        input.setText(initial);
        input.setSelection(input.getText().length());
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding, padding, padding);
        new MaterialAlertDialogBuilder(this)
                .setTitle(titleRes)
                .setView(input)
                .setPositiveButton(R.string.action_save, (dialog, which) -> {
                    String name = RecipeLabelUtil.normalizeName(input.getText().toString());
                    if (name.isEmpty()) {
                        Toast.makeText(this, R.string.toast_label_name_required, Toast.LENGTH_SHORT).show();
                    } else {
                        callback.onName(name);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void openRandomRecipe() {
        List<RecipeEntity> pool = !filteredRecipeList.isEmpty() ? filteredRecipeList : fullRecipeList;
        if (pool.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_recipes_add_first, Toast.LENGTH_SHORT).show();
            return;
        }
        RecipeEntity picked = pool.get(randomPicker.nextInt(pool.size()));
        Toast.makeText(this, getString(R.string.toast_surprise_recipe, picked.getName()), Toast.LENGTH_SHORT).show();
        openRecipe(picked);
    }

    private void sortRecipes(List<RecipeEntity> list) {
        if (currentSortMode == SORT_AZ) {
            list.sort((a, b) -> {
                String na = a.getName() != null ? a.getName() : "";
                String nb = b.getName() != null ? b.getName() : "";
                return na.compareToIgnoreCase(nb);
            });
        } else if (currentSortMode == SORT_QUICKEST) {
            list.sort((a, b) -> {
                int ta = a.getPrepTimeMinutes() + a.getCookTimeMinutes();
                int tb = b.getPrepTimeMinutes() + b.getCookTimeMinutes();
                int scoreA = ta > 0 ? ta : Integer.MAX_VALUE;
                int scoreB = tb > 0 ? tb : Integer.MAX_VALUE;
                return Integer.compare(scoreA, scoreB);
            });
        } else if (currentSortMode == SORT_FAVORITES) {
            list.sort((a, b) -> {
                int favCmp = Boolean.compare(b.isFavorite(), a.isFavorite());
                return favCmp != 0 ? favCmp : Integer.compare(b.getId(), a.getId());
            });
        } else {
            list.sort((a, b) -> Integer.compare(b.getId(), a.getId()));
        }
    }

    private boolean matchesSelectedCategory(RecipeEntity r) {
        return matchesCategory(r, selectedCategory);
    }

    static boolean matchesCategory(RecipeEntity r, String category) {
        if (r == null || category == null)
            return false;
        if ("ALL".equals(category))
            return true;
        if ("FAVORITES".equals(category))
            return r.isFavorite();
        if ("QUICK".equals(category)) {
            int totalTime = r.getPrepTimeMinutes() + r.getCookTimeMinutes();
            return totalTime > 0 && totalTime <= 30;
        }
        String cat = r.getCategory();
        if (cat == null)
            return false;
        if ("Sweets".equals(category) && "Dessert".equalsIgnoreCase(cat))
            return true;
        if ("Beverages".equals(category) && "Beverage".equalsIgnoreCase(cat))
            return true;
        return cat.equalsIgnoreCase(category);

    }

    static int countRecipesForCategory(List<RecipeEntity> recipes, String category) {
        if (recipes == null || category == null)
            return 0;
        int count = 0;
        for (RecipeEntity r : recipes) {
            if (matchesCategory(r, category)) {
                count++;
            }
        }
        return count;
    }

    private void updateCategoryChipCounts() {
        updateCategoryChipLabel(binding.chipAll, "ALL", R.string.cat_all);
        updateCategoryChipLabel(binding.chipFavorites, "FAVORITES", R.string.cat_favorites);
        updateCategoryChipLabel(binding.chipQuick, "QUICK", R.string.cat_quick);
        updateCategoryChipLabel(binding.chipBreakfast, "Breakfast", R.string.cat_breakfast);
        updateCategoryChipLabel(binding.chipMainCourse, "Main Course", R.string.cat_main_course);
        updateCategoryChipLabel(binding.chipSweets, "Sweets", R.string.cat_sweets);
        updateCategoryChipLabel(binding.chipSnacks, "Snacks", R.string.cat_snacks);
        updateCategoryChipLabel(binding.chipBeverages, "Beverages", R.string.cat_beverages);
        updateCategoryChipLabel(binding.chipSideDish, "Side Dish", R.string.cat_side_dish);
    }

    private void updateCategoryChipLabel(Chip chip, String categoryKey, @StringRes int labelRes) {
        int count = countRecipesForCategory(fullRecipeList, categoryKey);
        chip.setText(getString(R.string.cat_with_count, getString(labelRes), count));
    }

    private boolean containsIgnoreCase(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.getDefault()).contains(lowerQuery);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShortcutIntent(intent);
    }

    /**
     * Launch-time backup reminder check (#109). Re-arms the alarm (alarms do
     * not survive a reboot) and, if a reminder is due, shows it in the app so
     * it still reaches users who have not granted notification permission.
     */
    private void checkBackupReminderOnLaunch() {
        long now = System.currentTimeMillis();
        BackupReminderHelper.ensureBaseline(this, now);
        if (BackupReminderHelper.shouldShowNow(this, now)) {
            BackupReminderHelper.markShown(this, now);
            BackupReminderReceiver.schedule(this);
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.dialog_backup_reminder_title)
                    .setMessage(R.string.dialog_backup_reminder_message)
                    .setPositiveButton(R.string.action_backup_now, (dialog, which) ->
                            startActivity(new Intent(MainActivity.this, SettingsActivity.class)))
                    .setNegativeButton(R.string.action_backup_reminder_later, null)
                    .show();
        } else {
            BackupReminderReceiver.schedule(this);
        }
    }

    private void handleShortcutIntent(Intent intent) {
        if (intent == null)
            return;
        String action = intent.getAction();
        if (AnnapurnaApp.ACTION_SHORTCUT_ADD_RECIPE.equals(action)) {
            intent.setAction(null);
            ShortcutManagerCompat.reportShortcutUsed(this, "add_recipe");
            startActivity(new Intent(MainActivity.this, AddRecipeActivity.class));
        } else if (AnnapurnaApp.ACTION_SHORTCUT_GROCERY.equals(action)) {
            intent.setAction(null);
            ShortcutManagerCompat.reportShortcutUsed(this, "grocery_list");
            startActivity(new Intent(MainActivity.this, GroceryListActivity.class));
        }
    }

    private void updateRecipeListVisibility(List<RecipeEntity> recipes) {
        if (recipes == null || recipes.isEmpty()) {
            binding.rvRecipes.setVisibility(View.GONE);
            binding.layoutEmptyState.setVisibility(View.VISIBLE);
            boolean hasAnyRecipes = !fullRecipeList.isEmpty();
            binding.txtEmptyTitle.setText(hasAnyRecipes ? R.string.empty_filtered_title : R.string.empty_recipes_title);
            binding.txtEmptySubtitle
                    .setText(hasAnyRecipes ? R.string.empty_filtered_subtitle : R.string.empty_recipes_subtitle);
            binding.btnEmptyAddRecipe.setVisibility(hasAnyRecipes ? View.GONE : View.VISIBLE);
            binding.btnClearFilters.setVisibility(hasAnyRecipes ? View.VISIBLE : View.GONE);
        } else {
            binding.rvRecipes.setVisibility(View.VISIBLE);
            binding.layoutEmptyState.setVisibility(View.GONE);
        }
    }
}
