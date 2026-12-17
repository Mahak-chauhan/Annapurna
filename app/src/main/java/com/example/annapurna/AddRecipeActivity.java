// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.example.annapurna.databinding.ActivityAddRecipeBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.List;
import java.util.Objects;

public class AddRecipeActivity extends BaseActivity {

    public static final String EXTRA_RECIPE_ID = "RECIPE_ID";

    private static final String KEY_DISMISSED_CLIPBOARD_LINK = "dismissed_clipboard_link_hash";

    private static final String[] CATEGORY_KEYS = new String[]{
            "Main Course", "Breakfast", "Snacks", "Sweets", "Beverages", "Side Dish", "General"
    };
    private static final String[] DIFFICULTY_KEYS = new String[]{
            "Easy", "Medium", "Hard"
    };

    private ActivityAddRecipeBinding binding;

    // Data State
    private RecipeViewModel recipeViewModel;
    private RecipeEntity existingRecipe;
    private int recipeId = -1;
    private String selectedVideoPath = "";
    private String currentVideoSource = LinkParserUtil.SOURCE_LOCAL;
    private String generatedThumbnailUrl = "";
    private String initialSnapshot = "";
    private final Handler autoImportHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingAutoImportRunnable;
    private String lastAutoImportedUrl = "";
    private String acknowledgedDuplicateImportKey = "";
    private boolean duplicateCheckInFlight = false;
    private boolean isPopulatingExistingRecipe = false;
    private boolean labelsLoaded = false;
    private boolean clipboardLinkChecked = false;
    private volatile boolean isCopyingLocalVideo = false;
    private volatile boolean isCopyingLocalPhoto = false;
    private int localVideoCopyGeneration = 0;
    private int localPhotoCopyGeneration = 0;

    private final ActivityResultLauncher<Intent> photoPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri photoUri = result.getData().getData();
                    if (photoUri != null) {
                        boolean persistGranted = true;
                        try {
                            getContentResolver().takePersistableUriPermission(
                                    photoUri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                            );
                        } catch (SecurityException e) {
                            persistGranted = false;
                        }

                        generatedThumbnailUrl = photoUri.toString();
                        binding.txtSelectedPhotoPath.setText(R.string.saving_local_photo);
                        binding.txtSelectedPhotoPath.setVisibility(View.VISIBLE);
                        if (selectedVideoPath.isEmpty()) {
                            binding.txtPreviewBadge.setText(R.string.media_badge_photo);
                            binding.imgPreviewPlayIcon.setVisibility(View.GONE);
                        } else {
                            binding.imgPreviewPlayIcon.setVisibility(View.VISIBLE);
                        }
                        binding.cardPreviewContainer.setVisibility(View.VISIBLE);
                        Glide.with(this).load(photoUri).into(binding.imgVideoPreview);

                        persistLocalPhotoCopy(photoUri, persistGranted);
                    }
                }
            });

    private final ActivityResultLauncher<Intent> videoPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri videoUri = result.getData().getData();
                    if (videoUri != null) {
                        boolean persistGranted = true;
                        try {
                            getContentResolver().takePersistableUriPermission(
                                    videoUri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                            );
                        } catch (SecurityException e) {
                            persistGranted = false;
                        }

                        selectedVideoPath = videoUri.toString();
                        currentVideoSource = LinkParserUtil.SOURCE_LOCAL;
                        if (!hasCustomLocalPhoto()) {
                            generatedThumbnailUrl = "";
                        }

                        binding.editVideoUrl.setText("");
                        binding.txtDetectedSource.setText(getString(R.string.source_local_video));
                        binding.txtSelectedVideoPath.setText(R.string.saving_local_video);
                        binding.txtSelectedVideoPath.setVisibility(View.VISIBLE);

                        binding.txtPreviewBadge.setText(R.string.media_badge_local);
                        binding.imgPreviewPlayIcon.setVisibility(View.VISIBLE);
                        binding.cardPreviewContainer.setVisibility(View.VISIBLE);
                        Glide.with(this).load(hasCustomLocalPhoto() ? Uri.parse(generatedThumbnailUrl) : videoUri)
                                .into(binding.imgVideoPreview);

                        persistLocalVideoCopy(videoUri, persistGranted);
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddRecipeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setupImportButton();
        setupCategorySpinner();
        setupDifficultySpinner();
        setupMediaInputListeners();

        recipeViewModel = new ViewModelProvider(this).get(RecipeViewModel.class);
        setupChefSuggestions();

        if (getIntent() != null) {
            recipeId = getIntent().getIntExtra(EXTRA_RECIPE_ID, -1);
            if (recipeId == -1) {
                recipeId = getIntent().getIntExtra("EXTRA_RECIPE_ID", -1);
            }
        }

        if (recipeId != -1) {
            binding.txtAddRecipeTitle.setText(R.string.title_edit_recipe);
            binding.btnSaveRecipe.setText(R.string.action_update_recipe);
            loadExistingRecipe(recipeId);
        } else {
            binding.editServings.setText(String.valueOf(RecipeScalerUtil.DEFAULT_BASE_SERVINGS));
            handleIncomingSharedText(getIntent());
            initialSnapshot = captureFormSnapshot();
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                attemptExitWithUnsavedCheck();
            }
        });
        binding.btnBack.setOnClickListener(v -> attemptExitWithUnsavedCheck());
        binding.btnSaveRecipe.setOnClickListener(v -> saveRecipe());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Offline queue first: if a queued link resumes it fills the form,
        // and the clipboard check below then sees a non empty link field
        // and does not prompt.
        resumeQueuedImportIfOnline();
        // Clipboard reads need window focus on modern Android, so check here
        // rather than in onCreate. Post so the form is fully laid out first.
        binding.getRoot().post(this::offerClipboardRecipeLink);
    }

    private void resumeQueuedImportIfOnline() {
        if (recipeId != -1 || !ImportQueueStore.isOnline(this)) return;
        if (!safeText(binding.editVideoUrl).isEmpty()
                || !safeText(binding.editRecipeName).isEmpty()) return;
        String queued = ImportQueueStore.poll(this);
        if (queued.isEmpty()) return;
        Toast.makeText(this, R.string.toast_import_queue_resuming, Toast.LENGTH_SHORT).show();
        lastAutoImportedUrl = queued;
        binding.editVideoUrl.setText(queued);
        importRecipeFromWebUrl(queued, true);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (recipeId != -1 && intent != null
                && Intent.ACTION_SEND.equals(intent.getAction())) {
            // A shared link is a new recipe; never overwrite the one being edited.
            Intent fresh = new Intent(intent);
            fresh.setClass(this, AddRecipeActivity.class);
            fresh.removeExtra(EXTRA_RECIPE_ID);
            fresh.removeExtra("EXTRA_RECIPE_ID");
            startActivity(fresh);
            finish();
            return;
        }
        setIntent(intent);
        handleIncomingSharedText(intent);
    }

    /**
     * When a new recipe is started with an empty link field and the clipboard
     * holds an importable recipe link, offer to use it. The link is only
     * imported after the user accepts, and a dismissed link is remembered by
     * hash so the same copied link does not prompt again on the next visit.
     */
    private void offerClipboardRecipeLink() {
        if (clipboardLinkChecked || recipeId != -1 || isFinishing() || isDestroyed()) {
            return;
        }
        CharSequence entered = binding.editVideoUrl.getText();
        CharSequence enteredName = binding.editRecipeName.getText();
        if ((entered != null && !entered.toString().trim().isEmpty())
                || (enteredName != null && !enteredName.toString().trim().isEmpty())
                || !selectedVideoPath.isEmpty()) {
            // Shared link, or the form is already being filled in by hand
            return;
        }
        clipboardLinkChecked = true;

        String clipboardText = readClipboardText();
        String url = LinkParserUtil.extractImportableClipboardUrl(clipboardText);
        if (url.isEmpty() || url.equals(lastAutoImportedUrl)) {
            return;
        }
        String dismissedHash = getSharedPreferences(ThemeHelper.PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_DISMISSED_CLIPBOARD_LINK, "");
        if (String.valueOf(url.hashCode()).equals(dismissedHash)) {
            return;
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_clipboard_link_title)
                .setMessage(getString(R.string.dialog_clipboard_link_message, url))
                .setPositiveButton(R.string.action_use_link, (dialog, which) -> {
                    lastAutoImportedUrl = url;
                    binding.editVideoUrl.setText(url);
                    importRecipeFromWebUrl(url, true);
                })
                .setNegativeButton(R.string.action_cancel, (dialog, which) ->
                        getSharedPreferences(ThemeHelper.PREF_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putString(KEY_DISMISSED_CLIPBOARD_LINK,
                                        String.valueOf(url.hashCode()))
                                .apply())
                .show();
    }

    private String readClipboardText() {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()) {
                return "";
            }
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return "";
            }
            CharSequence text = clip.getItemAt(0).coerceToText(this);
            return text != null ? text.toString() : "";
        } catch (Exception e) {
            // Clipboard access can be refused before focus or by the system;
            // spotting a copied link is a convenience, never a blocker.
            return "";
        }
    }

    private boolean hasCustomLocalPhoto() {
        return generatedThumbnailUrl != null
                && (generatedThumbnailUrl.startsWith("file://") || generatedThumbnailUrl.startsWith("content://"));
    }

    private void setupMediaInputListeners() {
        binding.btnSelectPhoto.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            photoPickerLauncher.launch(intent);
        });

        binding.btnSelectVideo.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("video/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            videoPickerLauncher.launch(intent);
        });

        // Attach watcher BEFORE handleIncomingSharedText/loadExistingRecipe so shared links sync immediately
        binding.editVideoUrl.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                processEnteredUrl(s != null ? s.toString() : "");
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.btnClearVideo.setOnClickListener(v -> clearAttachedMedia());
        binding.cardPreviewContainer.setOnClickListener(v -> previewSelectedMedia());
    }

    private void previewSelectedMedia() {
        if (selectedVideoPath == null || selectedVideoPath.trim().isEmpty()) return;
        try {
            Uri uri = Uri.parse(selectedVideoPath);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
                File f = new File(uri.getPath());
                if (!f.exists()) {
                    Toast.makeText(this, R.string.toast_local_video_access_error, Toast.LENGTH_SHORT).show();
                    return;
                }
                Uri contentUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
                intent.setDataAndType(contentUri, "video/*");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else if ("content".equalsIgnoreCase(uri.getScheme())) {
                intent.setDataAndType(uri, "video/*");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                intent.setData(uri);
            }
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, R.string.toast_video_saved_ready, Toast.LENGTH_SHORT).show();
        }
    }

    private void persistLocalPhotoCopy(Uri sourceUri, boolean persistGranted) {
        final int copyGen = ++localPhotoCopyGeneration;
        isCopyingLocalPhoto = true;
        ((AnnapurnaApp) getApplication()).getDiskIOExecutor().execute(() -> {
            final String finalCopiedUri = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                    getApplicationContext(),
                    sourceUri,
                    MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS,
                    "photo_",
                    ".jpg",
                    LocalMediaStorageHelper.MAX_LOCAL_PHOTO_COPY_BYTES
            );
            runOnUiThread(() -> {
                if (copyGen != localPhotoCopyGeneration) return;
                isCopyingLocalPhoto = false;
                if (isFinishing() || isDestroyed()) return;
                if (finalCopiedUri != null) {
                    generatedThumbnailUrl = finalCopiedUri;
                    binding.txtSelectedPhotoPath.setText(R.string.label_photo_attached);
                    binding.txtSelectedPhotoPath.setVisibility(View.VISIBLE);
                    Toast.makeText(this, R.string.toast_photo_saved_ready, Toast.LENGTH_SHORT).show();
                } else if (persistGranted) {
                    binding.txtSelectedPhotoPath.setText(R.string.label_photo_attached);
                    binding.txtSelectedPhotoPath.setVisibility(View.VISIBLE);
                } else {
                    generatedThumbnailUrl = "";
                    binding.txtSelectedPhotoPath.setVisibility(View.GONE);
                    if (selectedVideoPath.isEmpty()) {
                        binding.cardPreviewContainer.setVisibility(View.GONE);
                    }
                    Toast.makeText(this, R.string.toast_local_photo_access_error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void persistLocalVideoCopy(Uri sourceUri, boolean persistGranted) {
        final int copyGen = ++localVideoCopyGeneration;
        isCopyingLocalVideo = true;
        ((AnnapurnaApp) getApplication()).getDiskIOExecutor().execute(() -> {
            final String finalCopiedUri = LocalMediaStorageHelper.copyUriToPrivateMediaFile(
                    getApplicationContext(),
                    sourceUri,
                    MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS,
                    "vid_",
                    ".mp4",
                    LocalMediaStorageHelper.MAX_LOCAL_VIDEO_COPY_BYTES
            );
            runOnUiThread(() -> {
                if (copyGen != localVideoCopyGeneration) return;
                isCopyingLocalVideo = false;
                if (isFinishing() || isDestroyed()) return;
                if (!LinkParserUtil.SOURCE_LOCAL.equals(currentVideoSource)) return;
                if (finalCopiedUri != null) {
                    selectedVideoPath = finalCopiedUri;
                    binding.txtSelectedVideoPath.setText(R.string.label_video_selected);
                    Toast.makeText(this, R.string.toast_video_saved_ready, Toast.LENGTH_SHORT).show();
                } else if (persistGranted) {
                    binding.txtSelectedVideoPath.setText(R.string.label_video_selected);
                } else {
                    clearAttachedMedia();
                    Toast.makeText(this, R.string.toast_local_video_access_error, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void clearAttachedMedia() {
        localVideoCopyGeneration++;
        localPhotoCopyGeneration++;
        isCopyingLocalVideo = false;
        isCopyingLocalPhoto = false;
        if (pendingAutoImportRunnable != null) {
            autoImportHandler.removeCallbacks(pendingAutoImportRunnable);
            pendingAutoImportRunnable = null;
        }
        lastAutoImportedUrl = "";
        selectedVideoPath = "";
        currentVideoSource = LinkParserUtil.SOURCE_LOCAL;
        generatedThumbnailUrl = "";
        binding.editVideoUrl.setText("");
        binding.txtDetectedSource.setText("");
        binding.txtSelectedVideoPath.setVisibility(View.GONE);
        binding.txtSelectedPhotoPath.setVisibility(View.GONE);
        Glide.with(this).clear(binding.imgVideoPreview);
        binding.imgVideoPreview.setImageDrawable(null);
        binding.cardPreviewContainer.setVisibility(View.GONE);
    }

    private void setupImportButton() {
        binding.btnImportWebUrl.setOnClickListener(v -> {
            if (pendingAutoImportRunnable != null) {
                autoImportHandler.removeCallbacks(pendingAutoImportRunnable);
                pendingAutoImportRunnable = null;
            }
            String urlText = binding.editVideoUrl.getText() != null
                    ? binding.editVideoUrl.getText().toString()
                    : "";
            importRecipeFromWebUrl(urlText, false);
        });
    }

    private void setupCategorySpinner() {
        String[] localizedCategories = new String[]{
                getString(R.string.cat_main_course),
                getString(R.string.cat_breakfast),
                getString(R.string.cat_snacks),
                getString(R.string.cat_sweets),
                getString(R.string.cat_beverages),
                getString(R.string.cat_side_dish),
                getString(R.string.cat_general)
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, localizedCategories);
        binding.spinnerCategory.setAdapter(adapter);
    }

    private void setupDifficultySpinner() {
        String[] localizedLevels = new String[]{
                getString(R.string.diff_easy),
                getString(R.string.diff_medium),
                getString(R.string.diff_hard)
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, localizedLevels);
        binding.spinnerDifficulty.setAdapter(adapter);
    }

    private void loadExistingRecipe(int id) {
        recipeViewModel.getLabelsForRecipe(id).observe(this, labels -> {
            if (!labelsLoaded) {
                labelsLoaded = true;
                List<String> names = new java.util.ArrayList<>();
                if (labels != null) {
                    for (RecipeLabelEntity label : labels) names.add(label.getName());
                }
                binding.editLabels.setText(RecipeLabelUtil.formatLabelInput(names));
                initialSnapshot = captureFormSnapshot();
            }
        });
        recipeViewModel.getRecipeById(id).observe(this, recipe -> {
            if (recipe != null && existingRecipe == null) {
                existingRecipe = recipe;
                binding.editRecipeName.setText(recipe.getName());
                binding.editChefName.setText(recipe.getChef());
                binding.editSecretTip.setText(recipe.getSecretTip());
                binding.editOccasion.setText(recipe.getOccasion());
                binding.editNotes.setText(recipe.getCookingNotes());

                binding.editIngredients.setText(recipe.getIngredients());
                binding.editInstructions.setText(recipe.getInstructions());
                if (recipe.getPrepTimeMinutes() > 0) {
                    binding.editPrepTime.setText(String.valueOf(recipe.getPrepTimeMinutes()));
                }
                if (recipe.getCookTimeMinutes() > 0) {
                    binding.editCookTime.setText(String.valueOf(recipe.getCookTimeMinutes()));
                }
                binding.editServings.setText(String.valueOf(recipe.getServings()));

                binding.nutritionSection.editCalories.setText(recipe.getCalories());
                binding.nutritionSection.editProtein.setText(recipe.getProtein());
                binding.nutritionSection.editCarbs.setText(recipe.getCarbs());
                binding.nutritionSection.editFats.setText(recipe.getFats());

                selectCategorySpinnerByKey(normalizeCategoryForSpinner(recipe.getCategory()));
                selectDifficultySpinnerByKey(recipe.getDifficulty());

                generatedThumbnailUrl = recipe.getThumbnailUrl() != null ? recipe.getThumbnailUrl() : "";

                if (recipe.getVideoPath() != null && !recipe.getVideoPath().isEmpty()) {
                    if (LinkParserUtil.SOURCE_LOCAL.equalsIgnoreCase(recipe.getVideoSource())
                            && !recipe.getVideoPath().startsWith("http")) {
                        selectedVideoPath = recipe.getVideoPath();
                        currentVideoSource = LinkParserUtil.SOURCE_LOCAL;
                        binding.txtDetectedSource.setText(getString(R.string.source_local_video));
                        binding.txtSelectedVideoPath.setText(R.string.label_video_selected);
                        binding.txtSelectedVideoPath.setVisibility(View.VISIBLE);
                        binding.txtPreviewBadge.setText(R.string.media_badge_local);
                        binding.imgPreviewPlayIcon.setVisibility(View.VISIBLE);
                        binding.cardPreviewContainer.setVisibility(View.VISIBLE);
                        Glide.with(this).load(Uri.parse(selectedVideoPath)).into(binding.imgVideoPreview);
                    } else {
                        isPopulatingExistingRecipe = true;
                        lastAutoImportedUrl = LinkParserUtil.normalizeWebUrl(recipe.getVideoPath());
                        binding.editVideoUrl.setText(recipe.getVideoPath());
                        isPopulatingExistingRecipe = false;
                    }
                } else if (!generatedThumbnailUrl.isEmpty()) {
                    if (hasCustomLocalPhoto()) {
                        binding.txtSelectedPhotoPath.setText(R.string.label_photo_attached);
                        binding.txtSelectedPhotoPath.setVisibility(View.VISIBLE);
                    }
                    binding.txtPreviewBadge.setText(R.string.media_badge_photo);
                    binding.imgPreviewPlayIcon.setVisibility(View.GONE);
                    binding.cardPreviewContainer.setVisibility(View.VISIBLE);
                    Glide.with(this).load(generatedThumbnailUrl).into(binding.imgVideoPreview);
                }
                initialSnapshot = captureFormSnapshot();
            }
        });
    }

    private void setupChefSuggestions() {
        if (recipeViewModel == null) return;
        recipeViewModel.getUniqueChefs().observe(this, (List<String> chefs) -> {
            if (chefs == null || chefs.isEmpty()) return;
            ArrayAdapter<String> chefAdapter = new ArrayAdapter<>(
                    this,
                    android.R.layout.simple_dropdown_item_1line,
                    chefs
            );
            binding.editChefName.setAdapter(chefAdapter);
        });
    }

    private String captureFormSnapshot() {
        return safeText(binding.editRecipeName) + "|" + safeText(binding.editChefName) + "|"
                + safeText(binding.editIngredients) + "|" + safeText(binding.editInstructions) + "|"
                + safeText(binding.editSecretTip) + "|" + safeText(binding.editOccasion) + "|"
                + safeText(binding.editNotes) + "|" + safeText(binding.editVideoUrl) + "|"
                + selectedVideoPath + "|" + generatedThumbnailUrl + "|" + safeText(binding.editLabels);
    }

    private void attemptExitWithUnsavedCheck() {
        String current = captureFormSnapshot();
        if (Objects.equals(current, initialSnapshot)) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_discard_title)
                .setMessage(R.string.dialog_discard_message)
                .setPositiveButton(R.string.action_discard, (d, w) -> finish())
                .setNegativeButton(R.string.action_keep_editing, null)
                .show();
    }

    private void selectCategorySpinnerByKey(String categoryKey) {
        for (int i = 0; i < CATEGORY_KEYS.length; i++) {
            if (CATEGORY_KEYS[i].equalsIgnoreCase(categoryKey)) {
                binding.spinnerCategory.setSelection(i);
                return;
            }
        }
    }

    private void selectDifficultySpinnerByKey(String difficultyKey) {
        if (difficultyKey == null) return;
        for (int i = 0; i < DIFFICULTY_KEYS.length; i++) {
            if (DIFFICULTY_KEYS[i].equalsIgnoreCase(difficultyKey)) {
                binding.spinnerDifficulty.setSelection(i);
                return;
            }
        }
    }

    private String normalizeCategoryForSpinner(String category) {
        if (category == null) return "Main Course";
        if ("Dessert".equalsIgnoreCase(category)) return "Sweets";
        if ("Beverage".equalsIgnoreCase(category)) return "Beverages";
        return category;
    }

    private void handleIncomingSharedText(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String type = intent.getType();
        if (type != null && !type.startsWith("text/")) return;

        // Apps disagree on where the link lives: YouTube and Instagram use
        // EXTRA_TEXT, some browsers use EXTRA_SUBJECT, and a few only fill the
        // clip data. Check all three, in that order.
        String clipText = null;
        ClipData clipData = intent.getClipData();
        if (clipData != null && clipData.getItemCount() > 0) {
            ClipData.Item item = clipData.getItemAt(0);
            if (item.getText() != null) {
                clipText = item.getText().toString();
            } else if (item.getUri() != null) {
                clipText = item.getUri().toString();
            }
        }
        String sharedUrl = LinkParserUtil.extractSharedUrl(
                intent.getStringExtra(Intent.EXTRA_TEXT),
                intent.getStringExtra(Intent.EXTRA_SUBJECT),
                clipText);
        if (sharedUrl.isEmpty()) {
            Toast.makeText(this, R.string.toast_shared_no_link, Toast.LENGTH_LONG).show();
            return;
        }
        if (LinkParserUtil.isUnsupportedSocialUrl(sharedUrl)) {
            // Show the shared link so processEnteredUrl can explain why it is rejected
            binding.editVideoUrl.setText(sharedUrl);
            return;
        }
        String extractedUrl = LinkParserUtil.normalizeWebUrl(sharedUrl);
        if (extractedUrl.startsWith("https://") || extractedUrl.startsWith("http://")) {
            lastAutoImportedUrl = extractedUrl;
            binding.editVideoUrl.setText(extractedUrl);
            importRecipeFromWebUrl(extractedUrl, true);
        } else {
            binding.editVideoUrl.setText(extractedUrl);
        }
    }

    private void processEnteredUrl(String rawText) {
        if (pendingAutoImportRunnable != null) {
            autoImportHandler.removeCallbacks(pendingAutoImportRunnable);
            pendingAutoImportRunnable = null;
        }
        if (rawText == null || rawText.trim().isEmpty()) {
            if (LinkParserUtil.SOURCE_LOCAL.equals(currentVideoSource)
                    && !selectedVideoPath.isEmpty()
                    && !selectedVideoPath.startsWith("http")) {
                binding.txtDetectedSource.setText(getString(R.string.source_local_video));
                binding.imgPreviewPlayIcon.setVisibility(View.VISIBLE);
            } else if (hasCustomLocalPhoto()) {
                binding.txtDetectedSource.setText("");
                selectedVideoPath = "";
                currentVideoSource = LinkParserUtil.SOURCE_LOCAL;
                binding.txtPreviewBadge.setText(R.string.media_badge_photo);
                binding.imgPreviewPlayIcon.setVisibility(View.GONE);
                binding.cardPreviewContainer.setVisibility(View.VISIBLE);
                Glide.with(this).load(generatedThumbnailUrl).into(binding.imgVideoPreview);
            } else {
                binding.txtDetectedSource.setText("");
                binding.cardPreviewContainer.setVisibility(View.GONE);
                selectedVideoPath = "";
                generatedThumbnailUrl = "";
                currentVideoSource = LinkParserUtil.SOURCE_LOCAL;
            }
            return;
        }

        binding.txtSelectedVideoPath.setVisibility(View.GONE);

        if (LinkParserUtil.isUnsupportedSocialUrl(rawText)) {
            currentVideoSource = LinkParserUtil.SOURCE_LOCAL;
            selectedVideoPath = "";
            if (!hasCustomLocalPhoto()) {
                generatedThumbnailUrl = "";
                binding.cardPreviewContainer.setVisibility(View.GONE);
            }
            binding.txtDetectedSource.setText(getString(R.string.error_unsupported_social_link));
            return;
        }

        String cleanUrl = LinkParserUtil.normalizeWebUrl(rawText);
        String detectedSource = LinkParserUtil.detectSource(cleanUrl);
        String previousVideoPath = selectedVideoPath;

        currentVideoSource = detectedSource;
        selectedVideoPath = cleanUrl;
        if (!isPopulatingExistingRecipe && !cleanUrl.equals(previousVideoPath) && !hasCustomLocalPhoto()) {
            generatedThumbnailUrl = "";
        }

        if (LinkParserUtil.SOURCE_YOUTUBE.equals(detectedSource)) {
            binding.txtDetectedSource.setText(getString(R.string.source_youtube_detected));
            binding.txtPreviewBadge.setText(R.string.media_badge_youtube);
            binding.imgPreviewPlayIcon.setVisibility(View.VISIBLE);
            String ytId = LinkParserUtil.extractYouTubeId(cleanUrl);
            String thumb = LinkParserUtil.getYouTubeThumbnailUrl(ytId);
            if (thumb != null && !hasCustomLocalPhoto()) {
                generatedThumbnailUrl = thumb;
            }
            binding.cardPreviewContainer.setVisibility(View.VISIBLE);
            if (generatedThumbnailUrl != null && !generatedThumbnailUrl.isEmpty()) {
                Glide.with(this).load(generatedThumbnailUrl).into(binding.imgVideoPreview);
            } else {
                Glide.with(this).clear(binding.imgVideoPreview);
                binding.imgVideoPreview.setImageDrawable(null);
            }
        } else if (LinkParserUtil.SOURCE_INSTAGRAM.equals(detectedSource)) {
            binding.txtDetectedSource.setText(getString(R.string.source_instagram_detected));
            binding.txtPreviewBadge.setText(R.string.media_badge_instagram);
            binding.imgPreviewPlayIcon.setVisibility(View.VISIBLE);
            binding.cardPreviewContainer.setVisibility(View.VISIBLE);
            if (generatedThumbnailUrl != null && !generatedThumbnailUrl.isEmpty()) {
                Glide.with(this).load(generatedThumbnailUrl).into(binding.imgVideoPreview);
            } else {
                Glide.with(this).clear(binding.imgVideoPreview);
                binding.imgVideoPreview.setImageDrawable(null);
            }
        } else if (LinkParserUtil.isSocialSource(detectedSource)) {
            binding.txtDetectedSource.setText(getString(socialSourceLabelRes(detectedSource)));
            binding.txtPreviewBadge.setText(socialBadgeRes(detectedSource));
            binding.imgPreviewPlayIcon.setVisibility(View.VISIBLE);
            binding.cardPreviewContainer.setVisibility(View.VISIBLE);
            if (generatedThumbnailUrl != null && !generatedThumbnailUrl.isEmpty()) {
                Glide.with(this).load(generatedThumbnailUrl).into(binding.imgVideoPreview);
            } else {
                Glide.with(this).clear(binding.imgVideoPreview);
                binding.imgVideoPreview.setImageDrawable(null);
            }
        } else {
            binding.txtDetectedSource.setText(getString(R.string.source_external_web));
            binding.txtPreviewBadge.setText(R.string.media_badge_web);
            binding.imgPreviewPlayIcon.setVisibility(View.VISIBLE);
            if (generatedThumbnailUrl != null && !generatedThumbnailUrl.isEmpty()) {
                binding.cardPreviewContainer.setVisibility(View.VISIBLE);
                Glide.with(this).load(generatedThumbnailUrl).into(binding.imgVideoPreview);
            } else {
                binding.cardPreviewContainer.setVisibility(View.GONE);
            }
        }

        if (!isPopulatingExistingRecipe
                && !cleanUrl.equals(lastAutoImportedUrl)
                && isCompleteImportableUrl(cleanUrl, detectedSource)) {
            pendingAutoImportRunnable = () -> {
                if (!isFinishing() && !isDestroyed()) {
                    lastAutoImportedUrl = cleanUrl;
                    importRecipeFromWebUrl(cleanUrl, true);
                }
            };
            autoImportHandler.postDelayed(pendingAutoImportRunnable, 450L);
        }
    }

    private boolean isCompleteImportableUrl(String cleanUrl, String detectedSource) {
        if (cleanUrl == null || (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://"))) {
            return false;
        }
        if (LinkParserUtil.SOURCE_YOUTUBE.equals(detectedSource)) {
            return LinkParserUtil.isValidYouTubeVideoUrl(cleanUrl);
        }
        if (LinkParserUtil.isSocialSource(detectedSource)) {
            return LinkParserUtil.isValidSocialPostUrl(cleanUrl);
        }
        int schemeEnd = cleanUrl.indexOf("://");
        int pathStart = cleanUrl.indexOf('/', schemeEnd + 3);
        return pathStart > 0 && pathStart < cleanUrl.length() - 2;
    }

    private int parseNonNegativeInt(TextInputEditText field) {
        if (field == null || field.getText() == null) return 0;
        String text = field.getText().toString().trim();
        if (text.isEmpty()) return 0;
        try {
            return Math.max(0, Integer.parseInt(text));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String safeText(EditText field) {
        return field != null && field.getText() != null ? field.getText().toString().trim() : "";
    }

    private void saveRecipe() {
        saveRecipe(false);
    }

    private void saveRecipe(boolean duplicateCheckDone) {
        if (isCopyingLocalVideo) {
            Toast.makeText(this, R.string.saving_local_video, Toast.LENGTH_SHORT).show();
            return;
        }
        if (isCopyingLocalPhoto) {
            Toast.makeText(this, R.string.saving_local_photo, Toast.LENGTH_SHORT).show();
            return;
        }
        String name = safeText(binding.editRecipeName);
        String chef = safeText(binding.editChefName);
        int catIdx = binding.spinnerCategory.getSelectedItemPosition();
        String category = (catIdx >= 0 && catIdx < CATEGORY_KEYS.length) ? CATEGORY_KEYS[catIdx] : "General";

        int diffIdx = binding.spinnerDifficulty.getSelectedItemPosition();
        String difficulty = (diffIdx >= 0 && diffIdx < DIFFICULTY_KEYS.length) ? DIFFICULTY_KEYS[diffIdx] : "Easy";

        if (name.isEmpty()) {
            binding.editRecipeName.setError(getString(R.string.error_recipe_title_required));
            binding.editRecipeName.requestFocus();
            return;
        }

        if (chef.isEmpty()) {
            binding.editChefName.setError(getString(R.string.error_chef_required));
            binding.editChefName.requestFocus();
            return;
        }

        // Always re-sync typed/shared URL right before persisting so links are never lost
        String typedUrl = safeText(binding.editVideoUrl);
        if (LinkParserUtil.isUnsupportedSocialUrl(typedUrl)) {
            binding.editVideoUrl.setError(getString(R.string.error_unsupported_social_link));
            binding.editVideoUrl.requestFocus();
            return;
        }
        if (!typedUrl.isEmpty()) {
            String normalizedUrl = LinkParserUtil.normalizeWebUrl(typedUrl);
            selectedVideoPath = normalizedUrl;
            currentVideoSource = LinkParserUtil.detectSource(normalizedUrl);
            if (LinkParserUtil.SOURCE_YOUTUBE.equals(currentVideoSource)
                    && (generatedThumbnailUrl == null || generatedThumbnailUrl.isEmpty())) {
                String ytThumb = LinkParserUtil.getYouTubeThumbnailUrl(LinkParserUtil.extractYouTubeId(normalizedUrl));
                if (ytThumb != null) {
                    generatedThumbnailUrl = ytThumb;
                }
            }
        }

        // Warn before saving a second copy of a link that is already saved,
        // even when the user pasted the link without importing it first.
        String duplicateKey = LinkParserUtil.duplicateImportKey(selectedVideoPath);
        if (!duplicateCheckDone && !duplicateKey.isEmpty()
                && !duplicateKey.equals(acknowledgedDuplicateImportKey)) {
            if (duplicateCheckInFlight) return;
            duplicateCheckInFlight = true;
            recipeViewModel.findDuplicateRecipeByImportUrl(selectedVideoPath, recipeId, duplicate -> {
                duplicateCheckInFlight = false;
                if (isFinishing() || isDestroyed()) return;
                if (duplicate == null) {
                    saveRecipe(true);
                } else {
                    showDuplicateRecipeDialog(duplicate, R.string.action_save_anyway, () -> {
                        acknowledgedDuplicateImportKey = duplicateKey;
                        saveRecipe(true);
                    });
                }
            });
            return;
        }

        int parsedServings = parseNonNegativeInt(binding.editServings);
        if (parsedServings <= 0) {
            parsedServings = RecipeScalerUtil.DEFAULT_BASE_SERVINGS;
        }

        RecipeEntity recipe = existingRecipe != null ? existingRecipe : new RecipeEntity();
        recipe.setName(name);
        recipe.setChef(chef);
        recipe.setCategory(category);
        recipe.setDifficulty(difficulty);
        recipe.setPrepTimeMinutes(parseNonNegativeInt(binding.editPrepTime));
        recipe.setCookTimeMinutes(parseNonNegativeInt(binding.editCookTime));
        recipe.setServings(parsedServings);

        recipe.setIngredients(safeText(binding.editIngredients));
        recipe.setInstructions(safeText(binding.editInstructions));

        recipe.setSecretTip(safeText(binding.editSecretTip));
        recipe.setOccasion(safeText(binding.editOccasion));
        recipe.setCookingNotes(safeText(binding.editNotes));

        recipe.setCalories(safeText(binding.nutritionSection.editCalories));
        recipe.setProtein(safeText(binding.nutritionSection.editProtein));
        recipe.setCarbs(safeText(binding.nutritionSection.editCarbs));
        recipe.setFats(safeText(binding.nutritionSection.editFats));

        recipe.setVideoPath(selectedVideoPath);
        recipe.setVideoSource(currentVideoSource);
        recipe.setThumbnailUrl(generatedThumbnailUrl);

        List<String> labelNames = RecipeLabelUtil.parseLabelInput(safeText(binding.editLabels));
        if (existingRecipe != null) {
            recipeViewModel.updateWithLabels(recipe, labelNames);
            Toast.makeText(this, R.string.toast_recipe_updated, Toast.LENGTH_SHORT).show();
        } else {
            recipeViewModel.insertWithLabels(recipe, labelNames);
            Toast.makeText(this, R.string.toast_recipe_saved, Toast.LENGTH_SHORT).show();
        }

        finish();
    }

    private void showDuplicateRecipeDialog(RecipeEntity duplicate, int proceedLabelRes,
                                           Runnable onProceed) {
        String duplicateName = duplicate.getName() != null && !duplicate.getName().trim().isEmpty()
                ? duplicate.getName().trim()
                : getString(R.string.import_placeholder_recipe_name);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_duplicate_import_title)
                .setMessage(getString(R.string.dialog_duplicate_import_message, duplicateName))
                .setPositiveButton(proceedLabelRes, (d, w) -> onProceed.run())
                .setNeutralButton(R.string.action_open_saved_recipe, (d, w) -> {
                    Intent intent = new Intent(this, RecipeDetailActivity.class);
                    intent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, duplicate.getId());
                    startActivity(intent);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void setImportingUi(boolean importing) {
        binding.progressImport.setVisibility(importing ? View.VISIBLE : View.GONE);
        binding.btnImportWebUrl.setEnabled(!importing);
        binding.btnImportWebUrl.setText(importing ? R.string.action_importing_recipe : R.string.action_import_web_recipe);
    }

    private void importRecipeFromWebUrl(String urlString, boolean isAutoTrigger) {
        if (LinkParserUtil.isUnsupportedSocialUrl(urlString)) {
            Toast.makeText(this, R.string.error_unsupported_social_link, Toast.LENGTH_SHORT).show();
            return;
        }
        String cleanUrl = LinkParserUtil.normalizeWebUrl(urlString);
        if (cleanUrl.isEmpty() || (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://"))) {
            if (!isAutoTrigger) {
                Toast.makeText(this, R.string.toast_invalid_web_url, Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (!ImportQueueStore.isOnline(this)) {
            ImportQueueStore.enqueue(this, cleanUrl);
            Toast.makeText(this, R.string.toast_import_queued_offline, Toast.LENGTH_LONG).show();
            return;
        }

        // Warn before importing a link that is already saved as a recipe.
        String duplicateKey = LinkParserUtil.duplicateImportKey(cleanUrl);
        if (!duplicateKey.isEmpty() && !duplicateKey.equals(acknowledgedDuplicateImportKey)) {
            if (duplicateCheckInFlight) return;
            duplicateCheckInFlight = true;
            recipeViewModel.findDuplicateRecipeByImportUrl(cleanUrl, recipeId, duplicate -> {
                duplicateCheckInFlight = false;
                if (isFinishing() || isDestroyed()) return;
                if (duplicate == null) {
                    acknowledgedDuplicateImportKey = duplicateKey;
                    importRecipeFromWebUrl(cleanUrl, isAutoTrigger);
                } else {
                    showDuplicateRecipeDialog(duplicate, R.string.action_import_anyway, () -> {
                        acknowledgedDuplicateImportKey = duplicateKey;
                        importRecipeFromWebUrl(cleanUrl, isAutoTrigger);
                    });
                }
            });
            return;
        }

        lastAutoImportedUrl = cleanUrl;
        setImportingUi(true);
        final String source = LinkParserUtil.detectSource(cleanUrl);

        ((AnnapurnaApp) getApplication()).getDiskIOExecutor().execute(() -> {
            try {
                final WebRecipeParserUtil.ParsedWebRecipe finalParsed =
                        AddRecipeImportHelper.fetchAndParseRecipe(
                                cleanUrl,
                                source,
                                ThemeHelper.isTranslateImportsEnabled(this),
                                getString(R.string.import_original_text_header),
                                LanguageHelper.isHindiSelected(this) ? "hi" : "en");
                // Save the thumbnail locally so it survives offline use and
                // expiring signed CDN links; keep the remote URL on failure.
                if (RemoteThumbnailSaver.isRemoteThumbnail(finalParsed.thumbnailUrl)) {
                    String localThumb = RemoteThumbnailSaver.saveThumbnailLocally(
                            getApplicationContext(), finalParsed.thumbnailUrl);
                    if (localThumb != null) {
                        finalParsed.thumbnailUrl = localThumb;
                    }
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setImportingUi(false);

                    if (!finalParsed.needsManualEntry
                            && finalParsed.name.isEmpty() && finalParsed.chef.isEmpty()
                            && !finalParsed.hasRichDetails && finalParsed.notes.isEmpty()
                            && finalParsed.thumbnailUrl.isEmpty()) {
                        if (!isAutoTrigger) {
                            Toast.makeText(this, R.string.toast_web_import_failed, Toast.LENGTH_SHORT).show();
                        }
                        return;
                    }

                    if (!finalParsed.name.isEmpty()
                            && (!isAutoTrigger || safeText(binding.editRecipeName).isEmpty())) {
                        binding.editRecipeName.setText(finalParsed.name);
                    }
                    if (!finalParsed.chef.isEmpty()
                            && (!isAutoTrigger || safeText(binding.editChefName).isEmpty())) {
                        binding.editChefName.setText(finalParsed.chef);
                    }
                    if (!finalParsed.category.isEmpty()) {
                        selectCategorySpinnerByKey(WebRecipeParserUtil.mapWebCategoryToAppCategory(finalParsed.category));
                    }
                    if (finalParsed.prepTimeMinutes > 0
                            && (!isAutoTrigger || safeText(binding.editPrepTime).isEmpty())) {
                        binding.editPrepTime.setText(String.valueOf(finalParsed.prepTimeMinutes));
                    }
                    if (finalParsed.cookTimeMinutes > 0
                            && (!isAutoTrigger || safeText(binding.editCookTime).isEmpty())) {
                        binding.editCookTime.setText(String.valueOf(finalParsed.cookTimeMinutes));
                    }
                    if (finalParsed.servings > 0
                            && (!isAutoTrigger || safeText(binding.editServings).isEmpty()
                            || safeText(binding.editServings).equals(String.valueOf(RecipeScalerUtil.DEFAULT_BASE_SERVINGS)))) {
                        binding.editServings.setText(String.valueOf(finalParsed.servings));
                    }
                    if (!finalParsed.ingredients.isEmpty()
                            && (!isAutoTrigger || safeText(binding.editIngredients).isEmpty())) {
                        binding.editIngredients.setText(finalParsed.ingredients);
                    }
                    if (!finalParsed.instructions.isEmpty()
                            && (!isAutoTrigger || safeText(binding.editInstructions).isEmpty())) {
                        binding.editInstructions.setText(finalParsed.instructions);
                    }
                    if (!finalParsed.notes.isEmpty()
                            && (!isAutoTrigger || safeText(binding.editNotes).isEmpty())) {
                        binding.editNotes.setText(finalParsed.notes);
                    }
                    if (!finalParsed.calories.isEmpty()) binding.nutritionSection.editCalories.setText(finalParsed.calories);
                    if (!finalParsed.protein.isEmpty()) binding.nutritionSection.editProtein.setText(finalParsed.protein);
                    if (!finalParsed.carbs.isEmpty()) binding.nutritionSection.editCarbs.setText(finalParsed.carbs);
                    if (!finalParsed.fats.isEmpty()) binding.nutritionSection.editFats.setText(finalParsed.fats);
                    if (!finalParsed.thumbnailUrl.isEmpty() && !hasCustomLocalPhoto()) {
                        generatedThumbnailUrl = finalParsed.thumbnailUrl;
                        binding.imgPreviewPlayIcon.setVisibility(View.VISIBLE);
                        binding.cardPreviewContainer.setVisibility(View.VISIBLE);
                        Glide.with(this).load(generatedThumbnailUrl).into(binding.imgVideoPreview);
                    }

                    if (finalParsed.needsManualEntry) {
                        // Blocked/private/login-wall import: keep the link and any
                        // thumbnail, use an editable placeholder instead of an
                        // empty (or login-noise) name, and explain what happened.
                        if (safeText(binding.editRecipeName).isEmpty()) {
                            binding.editRecipeName.setText(R.string.import_placeholder_recipe_name);
                        }
                        if (safeText(binding.editVideoUrl).isEmpty()
                                && !finalParsed.sourceUrl.isEmpty()) {
                            binding.editVideoUrl.setText(finalParsed.sourceUrl);
                        }
                        Toast.makeText(this, R.string.toast_import_blocked_manual_entry,
                                Toast.LENGTH_LONG).show();
                        return;
                    }

                    int toastRes = LinkParserUtil.isSocialSource(source)
                            ? socialImportedToastRes(source)
                            : (finalParsed.hasRichDetails ? R.string.toast_web_recipe_imported : R.string.toast_web_title_imported);
                    Toast.makeText(this, toastRes, Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        setImportingUi(false);
                        if (!ImportQueueStore.isOnline(this)) {
                            ImportQueueStore.enqueue(this, cleanUrl);
                            Toast.makeText(this, R.string.toast_import_queued_offline,
                                    Toast.LENGTH_LONG).show();
                        } else if (!isAutoTrigger) {
                            Toast.makeText(this, R.string.toast_web_import_failed, Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        });
    }

    private static int socialSourceLabelRes(String source) {
        if (LinkParserUtil.SOURCE_TIKTOK.equals(source)) return R.string.source_tiktok_detected;
        if (LinkParserUtil.SOURCE_FACEBOOK.equals(source)) return R.string.source_facebook_detected;
        if (LinkParserUtil.SOURCE_X.equals(source)) return R.string.source_x_detected;
        if (LinkParserUtil.SOURCE_PINTEREST.equals(source)) return R.string.source_pinterest_detected;
        return R.string.source_external_web;
    }

    private static int socialBadgeRes(String source) {
        if (LinkParserUtil.SOURCE_TIKTOK.equals(source)) return R.string.media_badge_tiktok;
        if (LinkParserUtil.SOURCE_FACEBOOK.equals(source)) return R.string.media_badge_facebook;
        if (LinkParserUtil.SOURCE_X.equals(source)) return R.string.media_badge_x;
        if (LinkParserUtil.SOURCE_PINTEREST.equals(source)) return R.string.media_badge_pinterest;
        return R.string.media_badge_web;
    }

    private static int socialImportedToastRes(String source) {
        if (LinkParserUtil.SOURCE_YOUTUBE.equals(source)) return R.string.toast_youtube_imported;
        if (LinkParserUtil.SOURCE_INSTAGRAM.equals(source)) return R.string.toast_instagram_imported;
        if (LinkParserUtil.SOURCE_TIKTOK.equals(source)) return R.string.toast_tiktok_imported;
        if (LinkParserUtil.SOURCE_FACEBOOK.equals(source)) return R.string.toast_facebook_imported;
        if (LinkParserUtil.SOURCE_X.equals(source)) return R.string.toast_x_imported;
        if (LinkParserUtil.SOURCE_PINTEREST.equals(source)) return R.string.toast_pinterest_imported;
        return R.string.toast_web_recipe_imported;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        autoImportHandler.removeCallbacksAndMessages(null);
    }
}
