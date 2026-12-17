// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class WebRecipeParserYouTubeTitleTest {

    // Before / after / channel table for cleanYouTubeTitle.
    private static final String[][] TITLE_CASES = {
            // Plain titles and the original " - YouTube" behaviour.
            {"Masala Chai Recipe", "Masala Chai Recipe", "Chef Ranveer"},
            {"Masala Chai Recipe - YouTube", "Masala Chai Recipe", "Chef Ranveer"},
            {"Masala Chai Recipe | YouTube", "Masala Chai Recipe", ""},
            {"Aloo Paratha - youtube", "Aloo Paratha", "Mom Kitchen"},

            // Channel name repeated in the title (stored separately as chef).
            {"Paneer Butter Masala | Chef Ranveer", "Paneer Butter Masala", "Chef Ranveer"},
            {"Paneer Butter Masala - Chef Ranveer", "Paneer Butter Masala", "Chef Ranveer"},
            {"Paneer Butter Masala (Chef Ranveer)", "Paneer Butter Masala", "Chef Ranveer"},
            {"Paneer Butter Masala - chef ranveer!", "Paneer Butter Masala", "Chef Ranveer"},
            {"Paneer Butter Masala | Mom's Kitchen", "Paneer Butter Masala", "Mom's Kitchen"},
            {"Paneer Butter Masala - Chef Ranveer Recipes", "Paneer Butter Masala", "Chef Ranveer"},
            {"Chef Ranveer", "", "Chef Ranveer"},
            {"YouTube", "", ""},

            // Pipe suffix with an unknown channel is attribution clutter.
            {"Dal Tadka | Some Food Channel", "Dal Tadka", ""},
            {"Dal Tadka | Grandma Kitchen", "Dal Tadka", "Other Channel"},

            // Language and format tags.
            {"Chicken Curry - Recipe in Hindi", "Chicken Curry", "Chef Ranveer"},
            {"Chicken Curry Recipe in Hindi", "Chicken Curry Recipe", "Chef Ranveer"},
            {"Chicken Curry (in Tamil)", "Chicken Curry", ""},
            {"Chicken Curry | Hindi Recipe", "Chicken Curry", ""},
            {"Chicken Curry - Hindi", "Chicken Curry", ""},
            {"Chicken Curry (Full Video)", "Chicken Curry", ""},
            {"Chicken Curry [Full Recipe]", "Chicken Curry", ""},
            {"Chicken Curry - Official Video", "Chicken Curry", ""},
            {"Chicken Curry Full Video", "Chicken Curry", ""},

            // Episode markers.
            {"Rajma Chawal EP 12", "Rajma Chawal", ""},
            {"Rajma Chawal - Ep. 12", "Rajma Chawal", ""},
            {"Rajma Chawal (Episode 3)", "Rajma Chawal", ""},
            {"Rajma Chawal | Part 2", "Rajma Chawal", ""},

            // Stacked and repeated separators collapse one suffix at a time.
            {"Paneer - Recipe in Hindi | Chef Ranveer (Full Video) EP 12 - YouTube",
                    "Paneer", "Chef Ranveer"},
            {"Paneer | Chef Ranveer - YouTube", "Paneer", "Chef Ranveer"},
            {"Paneer - - Recipe in Hindi", "Paneer", ""},
            {"Paneer || Chef Ranveer", "Paneer", "Chef Ranveer"},
            {"Paneer -", "Paneer", ""},

            // Meaningful parts are kept.
            {"Dal Tadka - Restaurant Style", "Dal Tadka - Restaurant Style", "Chef Ranveer"},
            {"Paneer (No Onion No Garlic)", "Paneer (No Onion No Garlic)", ""},
            {"Paneer (15 Minutes)", "Paneer (15 Minutes)", ""},
            {"Paneer | Dhaba Style", "Paneer | Dhaba Style", ""},
            {"Paneer | 15 Minute Recipe", "Paneer | 15 Minute Recipe", ""},
            {"Paneer | Creamy Restaurant Style Gravy At Home",
                    "Paneer | Creamy Restaurant Style Gravy At Home", ""},
            {"Sugar-Free Cake - Recipe in Hindi", "Sugar-Free Cake", ""},
            {"Chai - 5 Minute Recipe", "Chai - 5 Minute Recipe", ""},
            {"Full Recipe Paneer", "Full Recipe Paneer", ""},
            {"", "", "Chef Ranveer"},
    };

    @Test
    public void cleanYouTubeTitleTable() {
        for (String[] titleCase : TITLE_CASES) {
            assertEquals("title: " + titleCase[0] + " (channel: " + titleCase[2] + ")",
                    titleCase[1],
                    WebRecipeParserUtil.cleanYouTubeTitle(titleCase[0], titleCase[2]));
        }
        assertEquals("", WebRecipeParserUtil.cleanYouTubeTitle(null, "Chef Ranveer"));
        assertEquals("Paneer", WebRecipeParserUtil.cleanYouTubeTitle("Paneer - YouTube", null));
    }

    @Test
    public void oEmbedTitleCleanedAndChefStillSet() {
        String json = "{\"title\":\"Paneer Butter Masala - Recipe in Hindi | Chef Ranveer\","
                + "\"author_name\":\"Chef Ranveer\","
                + "\"thumbnail_url\":\"https://img.youtube.com/vi/abc123/hqdefault.jpg\"}";
        WebRecipeParserUtil.ParsedWebRecipe parsed =
                WebRecipeParserUtil.parseYouTubeOEmbedJson(json, "abc123");
        assertEquals("Paneer Butter Masala", parsed.name);
        assertEquals("Chef Ranveer", parsed.chef);
    }

    @Test
    public void htmlTitleCleanedAndChefStillSet() {
        String html = "<html><head>"
                + "<meta property=\"og:title\" content=\"Dal Tadka (Full Video) EP 4 | Mom Kitchen - YouTube\">"
                + "<link itemprop=\"name\" content=\"Mom Kitchen\">"
                + "</head><body></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed =
                WebRecipeParserUtil.parseYouTubeHtml(html, "vid42");
        assertEquals("Dal Tadka", parsed.name);
        assertEquals("Mom Kitchen", parsed.chef);
    }
}
