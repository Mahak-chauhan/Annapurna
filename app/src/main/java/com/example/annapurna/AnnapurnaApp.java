// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Intent;

import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AnnapurnaApp extends Application {

    public static final String ACTION_SHORTCUT_ADD_RECIPE = "com.example.annapurna.action.ADD_RECIPE";
    public static final String ACTION_SHORTCUT_GROCERY = "com.example.annapurna.action.GROCERY_LIST";

    private final ExecutorService diskIOExecutor = Executors.newFixedThreadPool(2);

    @Override
    public void onCreate() {
        super.onCreate();
        LanguageHelper.applySavedLanguage(this);
        ThemeHelper.applySavedAppearance(this);
        publishAppShortcuts();
        // Keep the daily pantry expiry check scheduled (it is lost on reboot
        // until the boot receiver or the next app start restores it), and run
        // one check now; de-duplication stops repeat notifications.
        PantryExpiryNotifier.schedulePeriodicCheck(this);
        diskIOExecutor.execute(() -> PantryExpiryNotifier.checkAndNotify(this));
    }

    public ExecutorService getDiskIOExecutor() {
        return diskIOExecutor;
    }

    private void publishAppShortcuts() {
        Intent addRecipeIntent = new Intent(this, MainActivity.class)
                .setAction(ACTION_SHORTCUT_ADD_RECIPE);
        ShortcutInfoCompat addRecipeShortcut = new ShortcutInfoCompat.Builder(this, "add_recipe")
                .setShortLabel(getString(R.string.shortcut_add_recipe_short))
                .setLongLabel(getString(R.string.shortcut_add_recipe_long))
                .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_add))
                .setIntent(addRecipeIntent)
                .build();

        Intent groceryIntent = new Intent(this, MainActivity.class)
                .setAction(ACTION_SHORTCUT_GROCERY);
        ShortcutInfoCompat groceryShortcut = new ShortcutInfoCompat.Builder(this, "grocery_list")
                .setShortLabel(getString(R.string.shortcut_grocery_short))
                .setLongLabel(getString(R.string.shortcut_grocery_long))
                .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_grocery))
                .setIntent(groceryIntent)
                .build();

        ShortcutManagerCompat.setDynamicShortcuts(this, Arrays.asList(addRecipeShortcut, groceryShortcut));
    }
}
