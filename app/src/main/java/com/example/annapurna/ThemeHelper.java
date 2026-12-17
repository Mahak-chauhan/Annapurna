// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.TypedValue;

import androidx.annotation.AttrRes;
import androidx.annotation.ColorInt;
import androidx.appcompat.app.AppCompatDelegate;

/**
 * Utility helper to manage appearance (Light/Dark/System), Kitchen Themes,
 * and shared preference keys consistently across the entire app.
 */
public class ThemeHelper {

    public static final String PREF_NAME = "AnnapurnaPrefs";
    private static final String LEGACY_PREF_NAME = "annapurna_settings";

    public static final String KEY_APPEARANCE = "key_appearance";
    public static final String KEY_THEME = "selected_theme";
    public static final String KEY_COOKING_MODE = "cooking_mode";
    public static final String KEY_SORT_MODE = "key_sort_mode";
    public static final String KEY_TRANSLATE_IMPORTS = "translate_imports_to_english";
    public static final String KEY_PANTRY_EXPIRY_NOTIFICATIONS = "pantry_expiry_notifications";

    public static final int APPEARANCE_LIGHT = 0;
    public static final int APPEARANCE_DARK = 1;
    public static final int APPEARANCE_SYSTEM = 2;

    public static final String THEME_KESAR = "Kesar";
    public static final String THEME_TULSI = "Tulsi";
    public static final String THEME_MITTI = "Mitti";
    public static final String THEME_MASALA = "Masala";
    public static final String THEME_HALDI = "Haldi";

    public static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static void applySavedAppearance(Context context) {
        int mode = getSavedAppearance(context);
        switch (mode) {
            case APPEARANCE_LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case APPEARANCE_DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            case APPEARANCE_SYSTEM:
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    /**
     * Applies the user's selected Kitchen Theme to an Activity.
     * MUST be called before super.onCreate() and setContentView().
     */
    public static void applyKitchenTheme(Activity activity) {
        String theme = getSavedKitchenTheme(activity);
        switch (theme) {
            case THEME_TULSI:
                activity.setTheme(R.style.Theme_Annapurna_Tulsi);
                break;
            case THEME_MITTI:
                activity.setTheme(R.style.Theme_Annapurna_Mitti);
                break;
            case THEME_MASALA:
                activity.setTheme(R.style.Theme_Annapurna_Masala);
                break;
            case THEME_HALDI:
                activity.setTheme(R.style.Theme_Annapurna_Haldi);
                break;
            case THEME_KESAR:
            default:
                activity.setTheme(R.style.Theme_Annapurna_Kesar);
                break;
        }
    }

    public static void saveAppearance(Context context, int appearanceMode) {
        getPrefs(context).edit().putInt(KEY_APPEARANCE, appearanceMode).apply();
        applySavedAppearance(context);
    }

    public static int getSavedAppearance(Context context) {
        SharedPreferences prefs = getPrefs(context);
        if (prefs.contains(KEY_APPEARANCE)) {
            return prefs.getInt(KEY_APPEARANCE, APPEARANCE_SYSTEM);
        }
        // Migrate legacy key if present
        SharedPreferences legacy = context.getSharedPreferences(LEGACY_PREF_NAME, Context.MODE_PRIVATE);
        if (legacy.contains(KEY_APPEARANCE)) {
            int legacyVal = legacy.getInt(KEY_APPEARANCE, APPEARANCE_SYSTEM);
            prefs.edit().putInt(KEY_APPEARANCE, legacyVal).apply();
            return legacyVal;
        }
        return APPEARANCE_SYSTEM;
    }

    public static void saveKitchenTheme(Context context, String themeName) {
        getPrefs(context).edit().putString(KEY_THEME, themeName).apply();
    }

    public static String getSavedKitchenTheme(Context context) {
        return getPrefs(context).getString(KEY_THEME, THEME_KESAR);
    }

    public static boolean isCookingModeEnabled(Context context) {
        return getPrefs(context).getBoolean(KEY_COOKING_MODE, false);
    }

    public static void setCookingModeEnabled(Context context, boolean enabled) {
        getPrefs(context).edit().putBoolean(KEY_COOKING_MODE, enabled).apply();
    }

    /** Whether non-English imported metadata is translated to English (default on). */
    public static boolean isTranslateImportsEnabled(Context context) {
        return getPrefs(context).getBoolean(KEY_TRANSLATE_IMPORTS, true);
    }

    public static void setTranslateImportsEnabled(Context context, boolean enabled) {
        getPrefs(context).edit().putBoolean(KEY_TRANSLATE_IMPORTS, enabled).apply();
    }

    /** Whether pantry items expiring soon raise a notification (default off). */
    public static boolean isPantryExpiryNotificationsEnabled(Context context) {
        return getPrefs(context).getBoolean(KEY_PANTRY_EXPIRY_NOTIFICATIONS, false);
    }

    public static void setPantryExpiryNotificationsEnabled(Context context, boolean enabled) {
        getPrefs(context).edit().putBoolean(KEY_PANTRY_EXPIRY_NOTIFICATIONS, enabled).apply();
    }

    public static int getSavedSortMode(Context context) {
        return getPrefs(context).getInt(KEY_SORT_MODE, 0);
    }

    public static void saveSortMode(Context context, int sortMode) {
        getPrefs(context).edit().putInt(KEY_SORT_MODE, sortMode).apply();
    }

    @ColorInt
    public static int resolveColorAttr(Context context, @AttrRes int attrResId) {
        TypedValue typedValue = new TypedValue();
        if (context.getTheme().resolveAttribute(attrResId, typedValue, true)) {
            return typedValue.data;
        }
        return 0;
    }
}
