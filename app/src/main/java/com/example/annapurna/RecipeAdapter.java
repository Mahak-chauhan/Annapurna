// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import java.util.Objects;

/**
 * Modern ListAdapter utilizing DiffUtil for asynchronous list diffing
 * and smooth item animations.
 */
public class RecipeAdapter extends ListAdapter<RecipeEntity, RecipeAdapter.RecipeViewHolder> {

    public interface OnRecipeClickListener {
        void onRecipeClick(RecipeEntity recipe);

        default void onFavoriteToggle(RecipeEntity recipe) {
        }
    }

    private final OnRecipeClickListener listener;

    private static final DiffUtil.ItemCallback<RecipeEntity> DIFF_CALLBACK = new DiffUtil.ItemCallback<RecipeEntity>() {
        @Override
        public boolean areItemsTheSame(@NonNull RecipeEntity oldItem, @NonNull RecipeEntity newItem) {
            return oldItem.getId() == newItem.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull RecipeEntity oldItem, @NonNull RecipeEntity newItem) {
            return oldItem.getId() == newItem.getId() &&
                    Objects.equals(oldItem.getName(), newItem.getName()) &&
                    Objects.equals(oldItem.getChef(), newItem.getChef()) &&
                    Objects.equals(oldItem.getCategory(), newItem.getCategory()) &&
                    oldItem.isFavorite() == newItem.isFavorite() &&
                    Objects.equals(oldItem.getVideoPath(), newItem.getVideoPath()) &&
                    Objects.equals(oldItem.getThumbnailUrl(), newItem.getThumbnailUrl()) &&
                    oldItem.getPrepTimeMinutes() == newItem.getPrepTimeMinutes() &&
                    oldItem.getCookTimeMinutes() == newItem.getCookTimeMinutes() &&
                    Objects.equals(oldItem.getDifficulty(), newItem.getDifficulty()) &&
                    oldItem.getServings() == newItem.getServings();
        }
    };

    public RecipeAdapter(OnRecipeClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    @NonNull
    @Override
    public RecipeViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recipe, parent, false);
        return new RecipeViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecipeViewHolder holder, int position) {
        RecipeEntity recipe = getItem(position);
        holder.bind(recipe, listener);
    }

    public static String localizeCategory(Context context, String category) {
        if (category == null) return "";
        if ("Main Course".equalsIgnoreCase(category)) return context.getString(R.string.cat_main_course);
        if ("Breakfast".equalsIgnoreCase(category)) return context.getString(R.string.cat_breakfast);
        if ("Snacks".equalsIgnoreCase(category)) return context.getString(R.string.cat_snacks);
        if ("Sweets".equalsIgnoreCase(category) || "Dessert".equalsIgnoreCase(category)) {
            return context.getString(R.string.cat_sweets);
        }
        if ("Beverages".equalsIgnoreCase(category) || "Beverage".equalsIgnoreCase(category)) {
            return context.getString(R.string.cat_beverages);
        }
        if ("Side Dish".equalsIgnoreCase(category)) return context.getString(R.string.cat_side_dish);
        if ("General".equalsIgnoreCase(category)) return context.getString(R.string.cat_general);
        return category;
    }

    public static String localizeDifficulty(Context context, String difficulty) {
        if (difficulty == null) return "";
        if ("Easy".equalsIgnoreCase(difficulty)) return context.getString(R.string.diff_easy);
        if ("Medium".equalsIgnoreCase(difficulty)) return context.getString(R.string.diff_medium);
        if ("Hard".equalsIgnoreCase(difficulty)) return context.getString(R.string.diff_hard);
        return difficulty;
    }

    static class RecipeViewHolder extends RecyclerView.ViewHolder {
        private final View cardItemThumb;
        private final ImageView imgItemPlaceholder;
        private final ImageView imgItemThumbnail;
        private final ImageView imgThumbPlayOverlay;
        private final TextView txtName;
        private final TextView txtChef;
        private final TextView txtCategory;
        private final ImageButton btnFavorite;
        private final ImageView imgVideoBadge;

        public RecipeViewHolder(@NonNull View itemView) {
            super(itemView);
            cardItemThumb = itemView.findViewById(R.id.cardItemThumb);
            imgItemPlaceholder = itemView.findViewById(R.id.imgItemPlaceholder);
            imgItemThumbnail = itemView.findViewById(R.id.imgItemThumbnail);
            imgThumbPlayOverlay = itemView.findViewById(R.id.imgThumbPlayOverlay);
            txtName = itemView.findViewById(R.id.txtItemName);
            txtChef = itemView.findViewById(R.id.txtItemChef);
            txtCategory = itemView.findViewById(R.id.txtItemCategory);
            btnFavorite = itemView.findViewById(R.id.btnItemFavorite);
            imgVideoBadge = itemView.findViewById(R.id.imgItemVideoBadge);
        }

        public void bind(RecipeEntity recipe, OnRecipeClickListener listener) {
            Context ctx = itemView.getContext();
            if (txtName != null) txtName.setText(recipe.getName());
            if (txtChef != null) {
                String chef = recipe.getChef();
                txtChef.setText(chef != null && !chef.trim().isEmpty()
                        ? ctx.getString(R.string.label_by_chef, chef)
                        : "");
            }
            if (txtCategory != null) {
                StringBuilder meta = new StringBuilder();
                if (recipe.getCategory() != null) {
                    meta.append(localizeCategory(ctx, recipe.getCategory()));
                }
                int totalTime = recipe.getPrepTimeMinutes() + recipe.getCookTimeMinutes();
                if (totalTime > 0) {
                    meta.append(" • ").append(totalTime).append("m");
                }
                if (recipe.getDifficulty() != null && !recipe.getDifficulty().trim().isEmpty()) {
                    meta.append(" • ").append(localizeDifficulty(ctx, recipe.getDifficulty()));
                }
                txtCategory.setText(meta.toString());
            }

            if (cardItemThumb != null && imgItemThumbnail != null) {
                cardItemThumb.setVisibility(View.VISIBLE);
                String thumbUrl = recipe.getThumbnailUrl();
                String videoPath = recipe.getVideoPath();
                boolean isLocalVideo = videoPath != null && !videoPath.trim().isEmpty()
                        && LinkParserUtil.SOURCE_LOCAL.equalsIgnoreCase(recipe.getVideoSource())
                        && !videoPath.startsWith("http");
                if (thumbUrl != null && !thumbUrl.trim().isEmpty()) {
                    if (imgItemPlaceholder != null) imgItemPlaceholder.setVisibility(View.GONE);
                    imgItemThumbnail.setVisibility(View.VISIBLE);
                    Glide.with(ctx).load(thumbUrl.trim()).into(imgItemThumbnail);
                } else if (isLocalVideo) {
                    if (imgItemPlaceholder != null) imgItemPlaceholder.setVisibility(View.GONE);
                    imgItemThumbnail.setVisibility(View.VISIBLE);
                    Glide.with(ctx).load(Uri.parse(videoPath)).into(imgItemThumbnail);
                } else {
                    Glide.with(ctx).clear(imgItemThumbnail);
                    imgItemThumbnail.setVisibility(View.GONE);
                    if (imgItemPlaceholder != null) imgItemPlaceholder.setVisibility(View.VISIBLE);
                }
            }

            if (btnFavorite != null) {
                btnFavorite.setContentDescription(ctx.getString(
                        recipe.isFavorite()
                                ? R.string.desc_remove_from_favorites
                                : R.string.desc_add_to_favorites,
                        recipe.getName()));
                AccessibilityUtils.setStateDescription(btnFavorite, ctx.getString(
                        recipe.isFavorite() ? R.string.a11y_favorite : R.string.a11y_not_favorite));
                btnFavorite.setImageResource(
                        recipe.isFavorite()
                                ? R.drawable.ic_star_filled
                                : R.drawable.ic_star_outline
                );
                btnFavorite.setOnClickListener(v -> {
                    if (listener != null) listener.onFavoriteToggle(recipe);
                });
            }

            String rawVideoPath = recipe.getVideoPath() != null ? recipe.getVideoPath().trim() : "";
            boolean hasMedia = !rawVideoPath.isEmpty();
            String source = recipe.getVideoSource();
            boolean isPlayableVideo = hasMedia && (
                    LinkParserUtil.SOURCE_YOUTUBE.equalsIgnoreCase(source)
                    || LinkParserUtil.SOURCE_INSTAGRAM.equalsIgnoreCase(source)
                    || LinkParserUtil.SOURCE_YOUTUBE.equals(LinkParserUtil.detectSource(rawVideoPath))
                    || LinkParserUtil.SOURCE_INSTAGRAM.equals(LinkParserUtil.detectSource(rawVideoPath))
                    || (!rawVideoPath.startsWith("http://") && !rawVideoPath.startsWith("https://"))
            );
            if (imgThumbPlayOverlay != null) {
                imgThumbPlayOverlay.setVisibility(isPlayableVideo ? View.VISIBLE : View.GONE);
            }
            if (imgVideoBadge != null) {
                imgVideoBadge.setVisibility(hasMedia ? View.VISIBLE : View.GONE);
            }

            // One grouped label for the card; the favorite button stays separate.
            StringBuilder details = new StringBuilder();
            if (txtChef != null && txtChef.getText().length() > 0) {
                details.append(txtChef.getText());
            }
            if (txtCategory != null && txtCategory.getText().length() > 0) {
                if (details.length() > 0) details.append(". ");
                details.append(txtCategory.getText());
            }
            if (details.length() > 0) details.append(". ");
            details.append(ctx.getString(
                    recipe.isFavorite() ? R.string.a11y_favorite : R.string.a11y_not_favorite));
            if (hasMedia) {
                details.append(". ").append(ctx.getString(R.string.a11y_recipe_video));
            }
            itemView.setContentDescription(
                    ctx.getString(R.string.desc_open_recipe, recipe.getName(), details.toString()));
            itemView.setFocusable(true);
            itemView.setOnClickListener(v -> {
                if (listener != null) listener.onRecipeClick(recipe);
            });
        }
    }
}
