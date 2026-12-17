// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.annapurna.databinding.ActivityGroceryListBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;

public class GroceryListActivity extends BaseActivity {

    static final int SORT_DEFAULT = 0;
    static final int SORT_AZ = 1;
    private static final String STATE_SORT_MODE = "state_sort_mode";

    private ActivityGroceryListBinding binding;
    private GroceryAdapter groceryAdapter;
    private List<GroceryItemEntity> currentGroceryItems = new ArrayList<>();
    private int currentSortMode = SORT_DEFAULT;
    private AppDatabase db;
    private ExecutorService diskExecutor;
    private boolean askedNotificationPermissionThisSession = false;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (Boolean.TRUE.equals(isGranted) && diskExecutor != null) {
                    diskExecutor.execute(
                            () -> PantryExpiryNotifier.checkAndNotify(getApplicationContext()));
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            currentSortMode = savedInstanceState.getInt(STATE_SORT_MODE, SORT_DEFAULT);
        }
        binding = ActivityGroceryListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        db = AppDatabase.getInstance(getApplicationContext());
        diskExecutor = ((AnnapurnaApp) getApplication()).getDiskIOExecutor();

        binding.btnGroceryBack.setOnClickListener(v -> finish());
        AccessibilityUtils.setHeading(binding.tvProgressTitle);
        updateSortDescription();

        binding.rvGroceryList.setLayoutManager(new LinearLayoutManager(this));
        groceryAdapter = new GroceryAdapter(new GroceryAdapter.OnGroceryItemClickListener() {
            @Override
            public void onItemCheckChanged(GroceryItemEntity item, boolean isChecked) {
                diskExecutor.execute(() -> db.groceryDao().updatePurchasedStatus(item.getId(), isChecked));
                AccessibilityUtils.announce(binding.getRoot(), getString(
                        isChecked
                                ? R.string.announce_grocery_purchased
                                : R.string.announce_grocery_not_purchased,
                        item.getName()));
            }

            @Override
            public void onItemDeleted(GroceryItemEntity item) {
                deleteGroceryItemWithUndo(item);
            }
        });
        binding.rvGroceryList.setAdapter(groceryAdapter);

        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                0,
                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT
        ) {
            @Override
            public boolean onMove(
                    @NonNull RecyclerView recyclerView,
                    @NonNull RecyclerView.ViewHolder viewHolder,
                    @NonNull RecyclerView.ViewHolder target
            ) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int pos = viewHolder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    List<GroceryItemEntity> items = groceryAdapter.getCurrentList();
                    if (pos < items.size()) {
                        deleteGroceryItemWithUndo(items.get(pos));
                    }
                }
            }
        }).attachToRecyclerView(binding.rvGroceryList);

        binding.btnAddGroceryItem.setOnClickListener(v -> addManualGroceryItem());
        binding.etAddGroceryItem.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                addManualGroceryItem();
                return true;
            }
            return false;
        });
        binding.btnSortGrocery.setOnClickListener(this::showSortMenu);
        binding.btnClearPurchased.setOnClickListener(v -> clearPurchasedItems());
        binding.btnCopyGrocery.setOnClickListener(v -> copyGroceryList());
        binding.btnShareGrocery.setOnClickListener(v -> shareGroceryList());
        binding.btnClearAll.setOnClickListener(v -> clearAllItems());
        binding.btnCheckPantry.setOnClickListener(v -> checkPantryItems());
        binding.btnManagePantry.setOnClickListener(v -> showManagePantryDialog());

        observeGroceryItems();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SORT_MODE, currentSortMode);
    }

    private void deleteGroceryItemWithUndo(GroceryItemEntity item) {
        diskExecutor.execute(() -> db.groceryDao().deleteGroceryItem(item));
        Snackbar.make(
                binding.getRoot(),
                getString(R.string.toast_grocery_item_removed, item.getName()),
                Snackbar.LENGTH_LONG
        )
                .setAction(R.string.action_undo, v ->
                        diskExecutor.execute(() -> db.groceryDao().insertGroceryItem(item)))
                .show();
    }

    private void observeGroceryItems() {
        db.groceryDao().getAllGroceryItems().observe(this, items -> {
            currentGroceryItems = items != null ? items : new ArrayList<>();
            applySortAndSubmitList();

            int total = currentGroceryItems.size();
            int purchased = 0;
            for (GroceryItemEntity item : currentGroceryItems) {
                if (item.isPurchased()) {
                    purchased++;
                }
            }

            String progressText = getResources().getQuantityString(
                    R.plurals.grocery_progress_count_plurals, total, purchased, total);
            binding.tvProgressCount.setText(progressText);
            binding.tvProgressCount.setContentDescription(
                    getString(R.string.desc_grocery_progress, progressText));
            binding.pbGroceryProgress.setMax(total > 0 ? total : 1);
            binding.pbGroceryProgress.setProgress(purchased);

            if (total == 0) {
                binding.rvGroceryList.setVisibility(View.GONE);
                binding.layoutGroceryEmpty.setVisibility(View.VISIBLE);
            } else {
                binding.rvGroceryList.setVisibility(View.VISIBLE);
                binding.layoutGroceryEmpty.setVisibility(View.GONE);
            }
        });
    }

    private void showSortMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        Menu menu = popup.getMenu();
        menu.add(0, SORT_DEFAULT, 0, R.string.sort_grocery_default);
        menu.add(0, SORT_AZ, 1, R.string.sort_az);
        menu.setGroupCheckable(0, true, true);
        MenuItem selectedItem = menu.findItem(currentSortMode);
        if (selectedItem == null) {
            selectedItem = menu.findItem(SORT_DEFAULT);
        }
        if (selectedItem != null) {
            selectedItem.setChecked(true);
        }
        popup.setOnMenuItemClickListener(item -> {
            currentSortMode = item.getItemId();
            item.setChecked(true);
            updateSortDescription();
            applySortAndSubmitList();
            AccessibilityUtils.announce(binding.getRoot(), getString(
                    R.string.announce_sort_changed, getString(sortLabelRes(currentSortMode))));
            return true;
        });
        popup.show();
    }

    private int sortLabelRes(int sortMode) {
        return sortMode == SORT_AZ ? R.string.sort_az : R.string.sort_grocery_default;
    }

    private void updateSortDescription() {
        binding.btnSortGrocery.setContentDescription(getString(
                R.string.desc_sort_grocery_current, getString(sortLabelRes(currentSortMode))));
    }

    private void applySortAndSubmitList() {
        groceryAdapter.submitList(sortGroceryItems(currentGroceryItems, currentSortMode));
    }

    static List<GroceryItemEntity> sortGroceryItems(List<GroceryItemEntity> items, int sortMode) {
        List<GroceryItemEntity> sorted = items != null ? new ArrayList<>(items) : new ArrayList<>();
        if (sortMode == SORT_AZ) {
            sorted.sort((a, b) -> {
                if (a == null && b == null) return 0;
                if (a == null) return 1;
                if (b == null) return -1;
                int purchasedCmp = Boolean.compare(a.isPurchased(), b.isPurchased());
                if (purchasedCmp != 0) {
                    return purchasedCmp;
                }
                String nameA = a.getName() != null ? a.getName().trim() : "";
                String nameB = b.getName() != null ? b.getName().trim() : "";
                int nameCmp = nameA.compareToIgnoreCase(nameB);
                return nameCmp != 0 ? nameCmp : Integer.compare(b.getId(), a.getId());
            });
        }
        return sorted;
    }

    private void addManualGroceryItem() {
        String name = binding.etAddGroceryItem.getText() != null
                ? binding.etAddGroceryItem.getText().toString().trim()
                : "";
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.toast_enter_item_name, Toast.LENGTH_SHORT).show();
            return;
        }

        diskExecutor.execute(() -> {
            List<GroceryItemEntity> existing = db.groceryDao().getAllGroceryItemsList();
            for (GroceryItemEntity g : existing) {
                if (!g.isPurchased() && g.getName() != null
                        && g.getName().trim().equalsIgnoreCase(name)) {
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(GroceryListActivity.this, R.string.toast_item_already_in_list, Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }
            }

            GroceryItemEntity newItem = new GroceryItemEntity(name, getString(R.string.source_manual_add));
            db.groceryDao().insertGroceryItem(newItem);
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    binding.etAddGroceryItem.setText("");
                    Toast.makeText(GroceryListActivity.this, R.string.toast_item_added, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void clearPurchasedItems() {
        diskExecutor.execute(() -> {
            List<GroceryItemEntity> clearedItems =
                    snapshotPurchasedItems(db.groceryDao().getAllGroceryItemsList());
            if (!clearedItems.isEmpty()) {
                db.groceryDao().deletePurchasedItems();
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (clearedItems.isEmpty()) {
                    Toast.makeText(GroceryListActivity.this, R.string.toast_cleared_purchased, Toast.LENGTH_SHORT).show();
                    return;
                }
                Snackbar.make(
                        binding.getRoot(),
                        R.string.toast_cleared_purchased,
                        Snackbar.LENGTH_LONG
                )
                        .setAction(R.string.action_undo, v ->
                                diskExecutor.execute(() ->
                                        db.groceryDao().insertGroceryItems(clearedItems)))
                        .show();
            });
        });
    }

    static List<GroceryItemEntity> snapshotPurchasedItems(List<GroceryItemEntity> items) {
        List<GroceryItemEntity> snapshot = new ArrayList<>();
        if (items == null) {
            return snapshot;
        }
        for (GroceryItemEntity item : items) {
            if (item != null && item.isPurchased()) {
                GroceryItemEntity copy = new GroceryItemEntity();
                copy.setId(item.getId());
                copy.setName(item.getName());
                copy.setSource(item.getSource());
                copy.setPurchased(item.isPurchased());
                copy.setTimestamp(item.getTimestamp());
                snapshot.add(copy);
            }
        }
        return snapshot;
    }

    private void clearAllItems() {
        if (currentGroceryItems.isEmpty()) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_clear_grocery_title)
                .setMessage(R.string.dialog_clear_grocery_message)
                .setPositiveButton(R.string.action_clear_all, (dialog, which) -> diskExecutor.execute(() -> {
                    db.groceryDao().deleteAllGroceryItems();
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(GroceryListActivity.this, R.string.toast_shopping_list_cleared, Toast.LENGTH_SHORT).show();
                        }
                    });
                }))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void checkPantryItems() {
        diskExecutor.execute(() -> {
            List<PantryItemEntity> pantryItems = db.pantryDao().getAvailablePantryItemsList();
            if (pantryItems.isEmpty()) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_no_pantry_items, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            List<GroceryItemEntity> allGrocery = db.groceryDao().getAllGroceryItemsList();
            int matched = 0;

            for (GroceryItemEntity g : allGrocery) {
                if (!g.isPurchased() && g.getName() != null) {
                    for (PantryItemEntity p : pantryItems) {
                        if (RecipeScalerUtil.matchesPantryItem(g.getName(), p.getName())) {
                            db.groceryDao().updatePurchasedStatus(g.getId(), true);
                            matched++;
                            break;
                        }
                    }
                }
            }

            final int count = matched;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    String msg = getResources().getQuantityString(
                            R.plurals.toast_matched_pantry_plurals, count, count);
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private String buildGroceryListBody() {
        List<String> unpurchasedNames = new ArrayList<>();
        for (GroceryItemEntity item : sortGroceryItems(currentGroceryItems, currentSortMode)) {
            if (!item.isPurchased() && item.getName() != null && !item.getName().trim().isEmpty()) {
                unpurchasedNames.add(item.getName());
            }
        }
        return RecipeScalerUtil.formatGroceryShareBody(
                unpurchasedNames,
                getString(R.string.title_grocery_list),
                getString(R.string.share_footer)
        );
    }

    private void copyGroceryList() {
        String body = buildGroceryListBody();
        if (body.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_unpurchased_grocery, Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(this, R.string.toast_grocery_copy_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(
                getString(R.string.title_grocery_list), body));
        Toast.makeText(this, R.string.toast_grocery_copied, Toast.LENGTH_SHORT).show();
    }

    private void shareGroceryList() {
        String body = buildGroceryListBody();
        if (body.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_unpurchased_grocery, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, body);
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_grocery_chooser)));
    }

    private void showManagePantryDialog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText etPantryName = new EditText(this);
        etPantryName.setHint(R.string.hint_pantry_item);
        etPantryName.setSingleLine(true);
        etPantryName.setImeOptions(EditorInfo.IME_ACTION_DONE);
        LinearLayout.LayoutParams etParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etPantryName.setLayoutParams(etParams);

        MaterialButton btnAdd = new MaterialButton(this);
        btnAdd.setText(R.string.action_add);
        btnAdd.setContentDescription(getString(R.string.desc_add_pantry_item));
        btnAdd.setMinHeight((int) (48 * density));

        inputRow.addView(etPantryName);
        inputRow.addView(btnAdd);
        root.addView(inputRow);

        Long[] selectedExpiryMillis = new Long[1];
        LinearLayout expiryRow = new LinearLayout(this);
        expiryRow.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton btnExpiryDate = new MaterialButton(
                this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnExpiryDate.setText(R.string.pantry_expiry_date_optional);
        btnExpiryDate.setMinHeight((int) (48 * density));
        btnExpiryDate.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialButton btnClearExpiry = new MaterialButton(
                this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnClearExpiry.setText(R.string.pantry_expiry_clear_date);
        btnClearExpiry.setMinHeight((int) (48 * density));
        btnClearExpiry.setVisibility(View.GONE);
        Runnable updateExpiryButtons = () -> {
            if (selectedExpiryMillis[0] == null) {
                btnExpiryDate.setText(R.string.pantry_expiry_date_optional);
                btnClearExpiry.setVisibility(View.GONE);
            } else {
                btnExpiryDate.setText(getString(R.string.pantry_expiry_date_format,
                        DateFormat.getDateInstance(DateFormat.MEDIUM, LanguageHelper.effectiveLocale(this))
                                .format(new Date(selectedExpiryMillis[0]))));
                btnClearExpiry.setVisibility(View.VISIBLE);
            }
        };
        btnExpiryDate.setOnClickListener(v -> showExpiryDatePicker(selectedExpiryMillis[0], picked -> {
            selectedExpiryMillis[0] = picked;
            updateExpiryButtons.run();
        }));
        btnClearExpiry.setOnClickListener(v -> {
            selectedExpiryMillis[0] = null;
            updateExpiryButtons.run();
        });
        expiryRow.addView(btnExpiryDate);
        expiryRow.addView(btnClearExpiry);
        root.addView(expiryRow);

        TextView txtHelp = new TextView(this);
        txtHelp.setText(getString(R.string.pantry_dialog_hint) + "\n"
                + getString(R.string.pantry_expiry_dialog_hint));
        txtHelp.setTextSize(12f);
        txtHelp.setPadding(0, pad / 2, 0, pad / 2);
        root.addView(txtHelp);

        ScrollView scrollView = new ScrollView(this);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (260 * density)
        );
        scrollView.setLayoutParams(scrollParams);

        LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(listContainer);
        root.addView(scrollView);

        Runnable[] refreshRef = new Runnable[1];
        refreshRef[0] = () -> diskExecutor.execute(() -> {
            List<PantryItemEntity> items = db.pantryDao().getAvailablePantryItemsList();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                listContainer.removeAllViews();
                if (items.isEmpty()) {
                    TextView empty = new TextView(this);
                    empty.setText(R.string.pantry_empty_hint);
                    listContainer.addView(empty);
                } else {
                    for (PantryItemEntity item : items) {
                        LinearLayout row = new LinearLayout(this);
                        row.setOrientation(LinearLayout.VERTICAL);

                        LinearLayout nameRow = new LinearLayout(this);
                        nameRow.setOrientation(LinearLayout.HORIZONTAL);
                        TextView name = new TextView(this);
                        name.setText(getString(R.string.bullet_item_format, item.getName()));
                        name.setTextSize(15f);
                        name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        MaterialButton btnRemove = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                        btnRemove.setText(R.string.action_remove);
                        btnRemove.setContentDescription(
                                getString(R.string.desc_remove_pantry_item, item.getName()));
                        btnRemove.setMinHeight((int) (48 * density));
                        btnRemove.setOnClickListener(v -> diskExecutor.execute(() -> {
                            db.pantryDao().deletePantryItem(item);
                            if (refreshRef[0] != null) refreshRef[0].run();
                        }));
                        nameRow.addView(name);
                        nameRow.addView(btnRemove);
                        row.addView(nameRow);

                        LinearLayout expiryItemRow = new LinearLayout(this);
                        expiryItemRow.setOrientation(LinearLayout.HORIZONTAL);
                        TextView expiryLabel = new TextView(this);
                        expiryLabel.setTextSize(13f);
                        expiryLabel.setLayoutParams(new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        if (item.getExpiryDateMillis() == null) {
                            expiryLabel.setText(R.string.pantry_expiry_date_optional);
                        } else {
                            int formatRes = PantryExpiryUtil.isExpired(
                                    item, System.currentTimeMillis())
                                    ? R.string.pantry_expiry_expired_format
                                    : R.string.pantry_expiry_date_format;
                            expiryLabel.setText(getString(formatRes,
                                    DateFormat.getDateInstance(DateFormat.MEDIUM, LanguageHelper.effectiveLocale(this))
                                            .format(new Date(item.getExpiryDateMillis()))));
                        }
                        MaterialButton btnSetExpiry = new MaterialButton(this, null,
                                com.google.android.material.R.attr.materialButtonOutlinedStyle);
                        btnSetExpiry.setText(R.string.pantry_expiry_set_date);
                        btnSetExpiry.setContentDescription(
                                getString(R.string.desc_set_pantry_expiry, item.getName()));
                        btnSetExpiry.setMinHeight((int) (48 * density));
                        btnSetExpiry.setOnClickListener(v -> showExpiryDatePicker(
                                item.getExpiryDateMillis(), picked -> diskExecutor.execute(() -> {
                                    item.setExpiryDateMillis(picked);
                                    db.pantryDao().updatePantryItem(item);
                                    runOnUiThread(() -> {
                                        if (refreshRef[0] != null) refreshRef[0].run();
                                    });
                                    onPantryExpiryChanged();
                                })));
                        expiryItemRow.addView(expiryLabel);
                        expiryItemRow.addView(btnSetExpiry);
                        if (item.getExpiryDateMillis() != null) {
                            MaterialButton btnClearItemExpiry = new MaterialButton(this, null,
                                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
                            btnClearItemExpiry.setText(R.string.pantry_expiry_clear_date);
                            btnClearItemExpiry.setMinHeight((int) (48 * density));
                            btnClearItemExpiry.setOnClickListener(v -> diskExecutor.execute(() -> {
                                item.setExpiryDateMillis(null);
                                db.pantryDao().updatePantryItem(item);
                                runOnUiThread(() -> {
                                    if (refreshRef[0] != null) refreshRef[0].run();
                                });
                            }));
                            expiryItemRow.addView(btnClearItemExpiry);
                        }
                        row.addView(expiryItemRow);
                        listContainer.addView(row);
                    }
                }
            });
        });

        Runnable addAction = () -> {
            String itemName = etPantryName.getText() != null ? etPantryName.getText().toString().trim() : "";
            if (itemName.isEmpty()) return;
            diskExecutor.execute(() -> {
                List<PantryItemEntity> existingPantry = db.pantryDao().getAllPantryItemsList();
                for (PantryItemEntity p : existingPantry) {
                    if (p.getName() != null && p.getName().trim().equalsIgnoreCase(itemName)) {
                        runOnUiThread(() -> {
                            if (!isFinishing() && !isDestroyed()) {
                                Toast.makeText(this, R.string.toast_pantry_already_exists, Toast.LENGTH_SHORT).show();
                            }
                        });
                        return;
                    }
                }
                Long expiryMillis = selectedExpiryMillis[0];
                db.pantryDao().insertPantryItem(
                        new PantryItemEntity(itemName, "In Stock", expiryMillis));
                if (expiryMillis != null) onPantryExpiryChanged();
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        etPantryName.setText("");
                        selectedExpiryMillis[0] = null;
                        updateExpiryButtons.run();
                        refreshRef[0].run();
                    }
                });
            });
        };

        btnAdd.setOnClickListener(v -> addAction.run());
        etPantryName.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                addAction.run();
                return true;
            }
            return false;
        });

        refreshRef[0].run();

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_manage_pantry_title)
                .setView(root)
                .setPositiveButton(R.string.action_check_pantry, (d, w) -> checkPantryItems())
                .setNegativeButton(R.string.action_close, null)
                .show();
    }

    private void showExpiryDatePicker(Long currentMillis, java.util.function.Consumer<Long> onPicked) {
        Calendar calendar = Calendar.getInstance();
        if (currentMillis != null) calendar.setTimeInMillis(currentMillis);
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            Calendar picked = Calendar.getInstance();
            picked.set(year, month, dayOfMonth, 0, 0, 0);
            picked.set(Calendar.MILLISECOND, 0);
            onPicked.accept(picked.getTimeInMillis());
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** After an expiry date is set: keep the daily check scheduled and run one now. */
    private void onPantryExpiryChanged() {
        if (!ThemeHelper.isPantryExpiryNotificationsEnabled(this)) return;
        PantryExpiryNotifier.schedulePeriodicCheck(this);
        runOnUiThread(this::requestNotificationPermissionIfNeeded);
        diskExecutor.execute(() -> PantryExpiryNotifier.checkAndNotify(getApplicationContext()));
    }

    private void requestNotificationPermissionIfNeeded() {
        if (askedNotificationPermissionThisSession
                || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            askedNotificationPermissionThisSession = true;
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private static class GroceryAdapter extends ListAdapter<GroceryItemEntity, GroceryAdapter.ViewHolder> {

        interface OnGroceryItemClickListener {
            void onItemCheckChanged(GroceryItemEntity item, boolean isChecked);
            void onItemDeleted(GroceryItemEntity item);
        }

        private static final DiffUtil.ItemCallback<GroceryItemEntity> DIFF_CALLBACK =
                new DiffUtil.ItemCallback<GroceryItemEntity>() {
                    @Override
                    public boolean areItemsTheSame(@NonNull GroceryItemEntity oldItem, @NonNull GroceryItemEntity newItem) {
                        return oldItem.getId() == newItem.getId();
                    }

                    @Override
                    public boolean areContentsTheSame(@NonNull GroceryItemEntity oldItem, @NonNull GroceryItemEntity newItem) {
                        return oldItem.getId() == newItem.getId() &&
                                Objects.equals(oldItem.getName(), newItem.getName()) &&
                                Objects.equals(oldItem.getSource(), newItem.getSource()) &&
                                oldItem.isPurchased() == newItem.isPurchased();
                    }
                };

        private final OnGroceryItemClickListener listener;

        GroceryAdapter(OnGroceryItemClickListener listener) {
            super(DIFF_CALLBACK);
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_grocery, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            GroceryItemEntity item = getItem(position);

            holder.tvGroceryName.setText(item.getName());
            if (item.getSource() != null && !item.getSource().isEmpty()) {
                holder.tvGrocerySource.setText(
                        holder.itemView.getContext().getString(R.string.label_source_prefix, item.getSource()));
                holder.tvGrocerySource.setVisibility(View.VISIBLE);
            } else {
                holder.tvGrocerySource.setVisibility(View.GONE);
            }

            android.content.Context ctx = holder.itemView.getContext();
            String source = item.getSource() != null && !item.getSource().isEmpty()
                    ? ctx.getString(R.string.label_source_prefix, item.getSource())
                    : "";
            holder.cbItem.setContentDescription(source.isEmpty()
                    ? item.getName()
                    : ctx.getString(R.string.desc_grocery_item_with_source, item.getName(), source));
            AccessibilityUtils.setStateDescription(holder.cbItem, ctx.getString(
                    item.isPurchased() ? R.string.a11y_purchased : R.string.a11y_not_purchased));
            holder.btnDeleteGrocery.setContentDescription(
                    ctx.getString(R.string.desc_delete_grocery_item, item.getName()));

            holder.cbItem.setOnCheckedChangeListener(null);
            holder.cbItem.setChecked(item.isPurchased());

            applyStrikeThrough(holder.tvGroceryName, item.isPurchased());
            holder.itemView.setAlpha(item.isPurchased() ? 0.6f : 1.0f);

            holder.cbItem.setOnCheckedChangeListener((buttonView, isChecked) -> {
                item.setPurchased(isChecked);
                AccessibilityUtils.setStateDescription(holder.cbItem, ctx.getString(
                        isChecked ? R.string.a11y_purchased : R.string.a11y_not_purchased));
                applyStrikeThrough(holder.tvGroceryName, isChecked);
                holder.itemView.setAlpha(isChecked ? 0.6f : 1.0f);
                if (listener != null) {
                    listener.onItemCheckChanged(item, isChecked);
                }
            });

            holder.btnDeleteGrocery.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onItemDeleted(item);
                }
            });
        }

        private void applyStrikeThrough(TextView textView, boolean strike) {
            if (strike) {
                textView.setPaintFlags(textView.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            } else {
                textView.setPaintFlags(textView.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
            }
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            CheckBox cbItem;
            TextView tvGroceryName;
            TextView tvGrocerySource;
            ImageButton btnDeleteGrocery;

            ViewHolder(View itemView) {
                super(itemView);
                cbItem = itemView.findViewById(R.id.cbGroceryItem);
                tvGroceryName = itemView.findViewById(R.id.tvGroceryName);
                tvGrocerySource = itemView.findViewById(R.id.tvGrocerySource);
                btnDeleteGrocery = itemView.findViewById(R.id.btnDeleteGrocery);
            }
        }
    }
}
