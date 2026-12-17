// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import androidx.core.app.TaskStackBuilder;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TodayMealWidgetProvider extends AppWidgetProvider {

    public static void sendRefreshBroadcast(Context context) {
        Context appContext = LanguageHelper.localizedContext(context.getApplicationContext());
        AppWidgetManager manager = AppWidgetManager.getInstance(appContext);
        ComponentName componentName = new ComponentName(appContext, TodayMealWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(componentName);
        if (ids != null && ids.length > 0) {
            Intent updateIntent = new Intent(appContext, TodayMealWidgetProvider.class);
            updateIntent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            updateIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            appContext.sendBroadcast(updateIntent);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        final PendingResult pendingResult = goAsync();
        Context appContext = LanguageHelper.localizedContext(context.getApplicationContext());

        Runnable work = () -> {
            try {
                Date now = new Date();
                String queryDay = new SimpleDateFormat("EEEE", Locale.US).format(now);
                String displayDay = new SimpleDateFormat("EEEE", LanguageHelper.effectiveLocale(appContext)).format(now);

                AppDatabase db = AppDatabase.getInstance(appContext);
                List<MealPlanEntity> plans = db.mealPlanDao().getMealPlansForDay(queryDay);

                String noneLabel = appContext.getString(R.string.widget_none);
                String breakfast = noneLabel, lunch = noneLabel, snacks = noneLabel, dinner = noneLabel;
                int breakfastId = -1, lunchId = -1, snacksId = -1, dinnerId = -1;

                for (MealPlanEntity p : plans) {
                    if ("Breakfast".equalsIgnoreCase(p.getMealType())) {
                        breakfast = p.getRecipeName();
                        breakfastId = p.getRecipeId();
                    } else if ("Lunch".equalsIgnoreCase(p.getMealType())) {
                        lunch = p.getRecipeName();
                        lunchId = p.getRecipeId();
                    } else if ("Snacks".equalsIgnoreCase(p.getMealType())) {
                        snacks = p.getRecipeName();
                        snacksId = p.getRecipeId();
                    } else if ("Dinner".equalsIgnoreCase(p.getMealType())) {
                        dinner = p.getRecipeName();
                        dinnerId = p.getRecipeId();
                    }
                }

                Intent plannerIntent = new Intent(appContext, MealPlannerActivity.class);
                PendingIntent plannerPendingIntent = TaskStackBuilder.create(appContext)
                        .addNextIntentWithParentStack(plannerIntent)
                        .getPendingIntent(0, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

                String selectedTheme = ThemeHelper.getSavedKitchenTheme(appContext);
                int widgetBgRes = R.drawable.bg_widget_kesar;
                if (ThemeHelper.THEME_TULSI.equals(selectedTheme)) widgetBgRes = R.drawable.bg_widget_tulsi;
                else if (ThemeHelper.THEME_MITTI.equals(selectedTheme)) widgetBgRes = R.drawable.bg_widget_mitti;
                else if (ThemeHelper.THEME_MASALA.equals(selectedTheme)) widgetBgRes = R.drawable.bg_widget_masala;
                else if (ThemeHelper.THEME_HALDI.equals(selectedTheme)) widgetBgRes = R.drawable.bg_widget_haldi;

                for (int appWidgetId : appWidgetIds) {
                    RemoteViews views = new RemoteViews(appContext.getPackageName(), R.layout.widget_today_meals);
                    views.setInt(R.id.widgetContainer, "setBackgroundResource", widgetBgRes);
                    views.setTextViewText(R.id.tvWidgetTitle, appContext.getString(R.string.widget_title_format, displayDay));
                    views.setOnClickPendingIntent(R.id.widgetContainer, plannerPendingIntent);

                    views.setTextViewText(R.id.tvWidgetBreakfast, appContext.getString(R.string.widget_breakfast_format, breakfast));
                    views.setTextViewText(R.id.tvWidgetLunch, appContext.getString(R.string.widget_lunch_format, lunch));
                    views.setTextViewText(R.id.tvWidgetSnacks, appContext.getString(R.string.widget_snacks_format, snacks));
                    views.setTextViewText(R.id.tvWidgetDinner, appContext.getString(R.string.widget_dinner_format, dinner));

                    views.setOnClickPendingIntent(R.id.tvWidgetBreakfast,
                            createSlotPendingIntent(appContext, appWidgetId, 1, breakfastId, plannerPendingIntent));
                    views.setOnClickPendingIntent(R.id.tvWidgetLunch,
                            createSlotPendingIntent(appContext, appWidgetId, 2, lunchId, plannerPendingIntent));
                    views.setOnClickPendingIntent(R.id.tvWidgetSnacks,
                            createSlotPendingIntent(appContext, appWidgetId, 3, snacksId, plannerPendingIntent));
                    views.setOnClickPendingIntent(R.id.tvWidgetDinner,
                            createSlotPendingIntent(appContext, appWidgetId, 4, dinnerId, plannerPendingIntent));

                    appWidgetManager.updateAppWidget(appWidgetId, views);
                }
            } finally {
                pendingResult.finish();
            }
        };

        if (appContext instanceof AnnapurnaApp) {
            ((AnnapurnaApp) appContext).getDiskIOExecutor().execute(work);
        } else {
            new Thread(work).start();
        }
    }

    private PendingIntent createSlotPendingIntent(
            Context context,
            int appWidgetId,
            int slotIndex,
            int recipeId,
            PendingIntent fallbackPlannerIntent
    ) {
        if (recipeId <= 0) {
            return fallbackPlannerIntent;
        }
        Intent detailIntent = new Intent(context, RecipeDetailActivity.class);
        detailIntent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, recipeId);
        int requestCode = (appWidgetId * 10) + slotIndex;
        PendingIntent detailPendingIntent = TaskStackBuilder.create(context)
                .addNextIntentWithParentStack(detailIntent)
                .getPendingIntent(requestCode, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return detailPendingIntent != null ? detailPendingIntent : fallbackPlannerIntent;
    }
}
