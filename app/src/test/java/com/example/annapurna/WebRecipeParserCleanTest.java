// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WebRecipeParserCleanTest {

    @Test
    public void testCleanHtmlTextNormalizesAndStripsTags() {
        assertEquals("Palak Paneer & Roti", WebRecipeParserUtil.cleanHtmlText("  <b>Palak</b>   Paneer &amp; Roti  "));
        assertEquals("Dal Tadka", WebRecipeParserUtil.cleanHtmlText("<p>Dal</p>\n\t<span>Tadka</span>"));
        assertEquals("A < B", WebRecipeParserUtil.cleanHtmlText("A < B"));
        assertEquals("", WebRecipeParserUtil.cleanHtmlText(null));
    }

    @Test
    public void testCleanHtmlTextLinearTimeOnUnclosedAndRepeatedTags() {
        StringBuilder sb = new StringBuilder();
        for (int idx = 0; idx < 2000; idx++) {
            sb.append("<tag ");
        }
        sb.append("Chai");
        String cleaned = WebRecipeParserUtil.cleanHtmlText(sb.toString());
        assertEquals(sb.toString().trim(), cleaned);
    }

    @Test
    public void testParseIsoDurationAndCategoryMapping() {
        assertEquals(75, WebRecipeParserUtil.parseIsoDurationMinutes("PT1H15M"));
        assertEquals(16, WebRecipeParserUtil.parseIsoDurationMinutes("PT15M45S"));
        assertEquals(0, WebRecipeParserUtil.parseIsoDurationMinutes("invalid"));
        assertEquals("Beverages", WebRecipeParserUtil.mapWebCategoryToAppCategory("Indian Tea / Beverage"));
        assertEquals("Sweets", WebRecipeParserUtil.mapWebCategoryToAppCategory("Festival Mithai"));
    }

    @Test
    public void testParseYouTubeHtmlAndDescriptionSections() {
        String html = "<html><head>"
                + "<meta property=\"og:title\" content=\"Masala Chai Recipe - YouTube\">"
                + "<link itemprop=\"name\" content=\"Chef Ranveer\">"
                + "</head><body><script>var yt = {\"shortDescription\":\"Quick evening chai! Serves 4\\n\\nIngredients:\\n- 2 cups water\\n- 2 tsp tea leaves\\n\\nMethod:\\n1. Boil water with ginger.\\n2. Add milk and simmer.\"};</script></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseYouTubeHtml(html, "abcXYZ12345");
        assertEquals("Masala Chai Recipe", parsed.name);
        assertEquals("Chef Ranveer", parsed.chef);
        assertEquals(4, parsed.servings);
        assertEquals("Beverages", parsed.category);
        assertEquals("2 cups water\n2 tsp tea leaves", parsed.ingredients);
        assertEquals("1. Boil water with ginger.\n2. Add milk and simmer.", parsed.instructions);
        assertEquals("https://img.youtube.com/vi/abcXYZ12345/hqdefault.jpg", parsed.thumbnailUrl);
    }

    @Test
    public void testParseInstagramHtmlCaption() {
        String html = "<html><head>"
                + "<meta property=\"og:title\" content=\"Grandma Kitchen on Instagram: &quot;Crispy Poha Recipe&quot;\">"
                + "<meta property=\"og:description\" content=\"10K likes, 45 comments - grandmakitchen on June 1, 2026: &quot;Crispy Poha Breakfast\\nIngredients:\\n- 2 cups flattened rice\\n- 1 tsp mustard seeds\\nInstructions:\\nRinse poha and temper spices.&quot;\">"
                + "<meta property=\"og:image\" content=\"https://cdn.example.com/poha.jpg\">"
                + "</head></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(html);
        assertEquals("grandmakitchen", parsed.chef);
        assertEquals("Crispy Poha Breakfast", parsed.name);
        assertEquals("Breakfast", parsed.category);
        assertEquals("https://cdn.example.com/poha.jpg", parsed.thumbnailUrl);
        assertEquals("2 cups flattened rice\n1 tsp mustard seeds", parsed.ingredients);
        assertEquals("1. Rinse poha and temper spices.", parsed.instructions);
    }

    @Test
    public void testExtractServingsHintAndLinearTimeSafety() {
        assertEquals(4, WebRecipeParserUtil.extractServingsHint("Serves 4"));
        assertEquals(6, WebRecipeParserUtil.extractServingsHint("Serves: 6 people"));
        assertEquals(3, WebRecipeParserUtil.extractServingsHint("Makes 3 servings"));
        assertEquals(1, WebRecipeParserUtil.extractServingsHint("1 serving"));
        assertEquals(0, WebRecipeParserUtil.extractServingsHint("No count here"));

        StringBuilder evilServes = new StringBuilder("serves");
        StringBuilder evilDigits = new StringBuilder();
        for (int i = 0; i < 20000; i++) {
            evilServes.append(' ');
            evilDigits.append('9');
        }
        evilDigits.append("servings");
        assertEquals(0, WebRecipeParserUtil.extractServingsHint(evilServes.toString()));
        assertEquals(0, WebRecipeParserUtil.extractServingsHint(evilDigits.toString()));
    }

    @Test
    public void testYouTubeOwnerChannelAndTimeHints() {
        String html = "<html><head><meta property=\"og:title\" content=\"Aloo Paratha - YouTube\"></head>"
                + "<body><script>var ytInitialPlayerResponse = {\"ownerChannelName\":\"Mom Kitchen\","
                + "\"shortDescription\":\"Prep time: 15 mins\\nCook time: 20 min\\nServes 4\"};</script></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseYouTubeHtml(html, "vid99");
        assertEquals("Aloo Paratha", parsed.name);
        assertEquals("Mom Kitchen", parsed.chef);
        assertEquals(15, parsed.prepTimeMinutes);
        assertEquals(20, parsed.cookTimeMinutes);
        assertEquals(4, parsed.servings);
        assertEquals("Breakfast", parsed.category);
    }

    @Test
    public void testInstagramEmbedCaptionedAndLoginWallNoise() {
        String embedHtml = "<html><body>"
                + "<img class=\"EmbeddedMediaImage\" src=\"https://cdn.example.com/reel_cover.jpg\"/>"
                + "<span class=\"UsernameText\">chef_ananya</span>"
                + "<div class=\"Caption\"><a class=\"CaptionUsername\">chef_ananya</a>"
                + "Crispy Sabudana Vada<br/>Prep: 20 mins<br/>Ingredients:<br/>- 1 cup sabudana<br/>Method:<br/>1. Fry until golden.</div>"
                + "</body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(embedHtml);
        assertEquals("chef_ananya", parsed.chef);
        assertEquals("Crispy Sabudana Vada", parsed.name);
        assertEquals("https://cdn.example.com/reel_cover.jpg", parsed.thumbnailUrl);
        assertEquals(20, parsed.prepTimeMinutes);
        assertEquals("1 cup sabudana", parsed.ingredients);
        assertEquals("1. Fry until golden.", parsed.instructions);

        String loginHtml = "<html><head><meta property=\"og:title\" content=\"Login • Instagram\"></head></html>";
        WebRecipeParserUtil.ParsedWebRecipe loginParsed = WebRecipeParserUtil.parseInstagramHtml(loginHtml);
        assertEquals("", loginParsed.name);

        String authorOnlyHtml = "<html><head><meta property=\"og:title\" content=\"Ranveer Brar on Instagram\"></head></html>";
        WebRecipeParserUtil.ParsedWebRecipe authorOnlyParsed = WebRecipeParserUtil.parseInstagramHtml(authorOnlyHtml);
        assertEquals("Ranveer Brar", authorOnlyParsed.chef);
        assertEquals("", authorOnlyParsed.name);
        assertEquals("", authorOnlyParsed.notes);
    }

    @Test
    public void testCleanHtmlTextDecodesNamedEntities() {
        assertEquals("Cr\u00E8me br\u00FBl\u00E9e",
                WebRecipeParserUtil.cleanHtmlText("Cr&egrave;me br&ucirc;l&eacute;e"));
        assertEquals("\u00BD tsp \u2014 chef\u2019s \u2026",
                WebRecipeParserUtil.cleanHtmlText("&frac12; tsp &mdash; chef&rsquo;s &hellip;"));
        assertEquals("180\u00B0C \u00B1 5 \u00D7 2",
                WebRecipeParserUtil.cleanHtmlText("180&deg;C &plusmn; 5 &times; 2"));
        assertEquals("Palak Paneer",
                WebRecipeParserUtil.cleanHtmlText("Palak&nbsp;&nbsp;Paneer"));
        assertEquals("\u0391 \u221E \u2713 \u20B9",
                WebRecipeParserUtil.cleanHtmlText("&Alpha; &infin; &check; &#8377;"));
        assertEquals("\"quoted\" 'apos' <tag>",
                WebRecipeParserUtil.cleanHtmlText("&quot;quoted&quot; &apos;apos&apos; &lt;tag&gt;"));
    }

    @Test
    public void testCleanHtmlTextDecodesDecimalHexAndAstralEntities() {
        assertEquals("chef's \u2019", WebRecipeParserUtil.cleanHtmlText("chef&#39;s &#8217;"));
        assertEquals("' \u2019 /", WebRecipeParserUtil.cleanHtmlText("&#x27; &#X2019; &#x2F;"));
        assertEquals("'", WebRecipeParserUtil.cleanHtmlText("&#0039;"));
        assertEquals("\uD83D\uDE00 \uD83D\uDE00",
                WebRecipeParserUtil.cleanHtmlText("&#128512; &#x1F600;"));
    }

    @Test
    public void testCleanHtmlTextLeavesMalformedEntitiesAsIs() {
        assertEquals("&foo; &unknownentity;", WebRecipeParserUtil.cleanHtmlText("&foo; &unknownentity;"));
        assertEquals("Fish &amp Chips", WebRecipeParserUtil.cleanHtmlText("Fish &amp Chips"));
        assertEquals("&#; &#x; &#xZZ; &#12a;", WebRecipeParserUtil.cleanHtmlText("&#; &#x; &#xZZ; &#12a;"));
        assertEquals("&#0; &#xD800; &#1114112; &#x110000;",
                WebRecipeParserUtil.cleanHtmlText("&#0; &#xD800; &#1114112; &#x110000;"));
        assertEquals("&#150; &#39 &;", WebRecipeParserUtil.cleanHtmlText("&#150; &#39 &;"));
    }

    @Test
    public void testCleanHtmlTextDoesNotDoubleDecode() {
        assertEquals("&#39;", WebRecipeParserUtil.cleanHtmlText("&amp;#39;"));
        assertEquals("&amp;", WebRecipeParserUtil.cleanHtmlText("&amp;amp;"));
        assertEquals("&lt;b&gt;", WebRecipeParserUtil.cleanHtmlText("&amp;lt;b&amp;gt;"));
        assertEquals("&&", WebRecipeParserUtil.cleanHtmlText("&&amp;"));
    }

    @Test
    public void testCleanHtmlTextStripsRealTagsOnly() {
        assertEquals("Dal Tadka",
                WebRecipeParserUtil.cleanHtmlText("<p>Dal</p> <span class=\"x\">Tadka</span>"));
        assertEquals("a b", WebRecipeParserUtil.cleanHtmlText("a<br>b"));
        assertEquals("Chai", WebRecipeParserUtil.cleanHtmlText("<!-- note -->Chai"));
        assertEquals("1 < 2 and 3 > 2", WebRecipeParserUtil.cleanHtmlText("1 < 2 and 3 > 2"));
        assertEquals("a < b > c", WebRecipeParserUtil.cleanHtmlText("a < b > c"));
        assertEquals("I <3 chai", WebRecipeParserUtil.cleanHtmlText("I <3 chai"));
        assertEquals("< b >Chai", WebRecipeParserUtil.cleanHtmlText("< b >Chai"));
        assertEquals("<b Chai", WebRecipeParserUtil.cleanHtmlText("<b Chai"));
        assertEquals("<b>bold</b>", WebRecipeParserUtil.cleanHtmlText("&lt;b&gt;bold&lt;/b&gt;"));
    }

    @Test
    public void testYouTubeDescriptionEntitiesDecodedOnce() {
        String html = "<html><head><meta property=\"og:title\" content=\"Chef&#39;s Chai - YouTube\"></head>"
                + "<body><script>var yt = {\"ownerChannelName\":\"Asha &amp; Co\","
                + "\"shortDescription\":\"Grandma&rsquo;s chai &mdash; serves 2\\n\\nIngredients:\\n"
                + "- 1&frac12; cups water\\n- 2 tsp tea &amp; spices\\n\\nMethod:\\n1. Boil &amp; simmer.\"};"
                + "</script></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseYouTubeHtml(html, "vid42");
        assertEquals("Chef's Chai", parsed.name);
        assertEquals("Asha & Co", parsed.chef);
        assertEquals(2, parsed.servings);
        assertEquals("Grandma\u2019s chai \u2014 serves 2", parsed.notes);
        assertEquals("1\u00BD cups water\n2 tsp tea & spices", parsed.ingredients);
        assertEquals("1. Boil & simmer.", parsed.instructions);
    }

    @Test
    public void testDescriptionNewlineEntitiesAndCaptionEntities() {
        String ytHtml = "<html><head><meta property=\"og:title\" content=\"Rice - YouTube\"></head>"
                + "<body><script>var yt = {\"shortDescription\":\"Ingredients:&#10;- 1 cup rice&#10;"
                + "- salt &amp; pepper&#10;Method:&#10;Cook &hellip;\"};</script></body></html>";
        WebRecipeParserUtil.ParsedWebRecipe ytParsed = WebRecipeParserUtil.parseYouTubeHtml(ytHtml, "vid43");
        assertEquals("1 cup rice\nsalt & pepper", ytParsed.ingredients);
        assertEquals("1. Cook \u2026", ytParsed.instructions);

        String igHtml = "<html><head>"
                + "<meta property=\"og:title\" content=\"Caf&eacute; Kitchen on Instagram: &quot;Poha&quot;\">"
                + "<meta property=\"og:description\" content=\"10K likes, 45 comments - cafekitchen on June 1, 2026: "
                + "&quot;Poha &amp; Peas\\nIngredients:\\n- 2 cups poha &frac12; tsp haldi&quot;\">"
                + "</head></html>";
        WebRecipeParserUtil.ParsedWebRecipe igParsed = WebRecipeParserUtil.parseInstagramHtml(igHtml);
        assertEquals("cafekitchen", igParsed.chef);
        assertEquals("Poha & Peas", igParsed.name);
        assertEquals("2 cups poha \u00BD tsp haldi", igParsed.ingredients);

        String ogHtml = "<html><head>"
                + "<meta property=\"og:title\" content=\"Cr&egrave;me &amp; Berries\">"
                + "<meta property=\"og:description\" content=\"Ingredients:&#10;- 1&frac12; cups cream&#10;"
                + "Method:&#10;Whip &hellip;\">"
                + "</head></html>";
        WebRecipeParserUtil.ParsedWebRecipe ogParsed = WebRecipeParserUtil.parseHtml(ogHtml);
        assertEquals("Cr\u00E8me & Berries", ogParsed.name);
        assertEquals("1\u00BD cups cream", ogParsed.ingredients);
        assertEquals("1. Whip \u2026", ogParsed.instructions);
    }

    @Test
    public void testCleanImportedTitleStripsEmojiHashtagsAndMentions() {
        assertEquals("Best Butter Chicken!",
                WebRecipeParserUtil.cleanImportedTitle(
                        "🔥 BEST BUTTER CHICKEN!!! 🍗 #recipe #foodie @chef.kitchen"));
        assertEquals("Crispy Poha",
                WebRecipeParserUtil.cleanImportedTitle("✨ Crispy Poha ✨ #breakfast"));
        assertEquals("Paneer Tikka",
                WebRecipeParserUtil.cleanImportedTitle("Paneer Tikka 👩‍🍳 @home.cook #dinner"));
        assertEquals("Dal Tadka",
                WebRecipeParserUtil.cleanImportedTitle("Dal Tadka#recipe"));
    }

    @Test
    public void testCleanImportedTitleStripsDecorativeSeparatorsAndRepeatedPunctuation() {
        assertEquals("Paneer Butter Masala Restaurant Style",
                WebRecipeParserUtil.cleanImportedTitle("Paneer Butter Masala | Restaurant Style"));
        assertEquals("Masala Chai",
                WebRecipeParserUtil.cleanImportedTitle("★ ★ Masala Chai ★ ★"));
        assertEquals("Wait. For It? Paneer",
                WebRecipeParserUtil.cleanImportedTitle("Wait... For It?? Paneer"));
        assertEquals("Aloo Paratha",
                WebRecipeParserUtil.cleanImportedTitle("--- Aloo Paratha ---"));
        assertEquals("Chole Bhature",
                WebRecipeParserUtil.cleanImportedTitle("Chole ~ Bhature •"));
        assertEquals("Palak Paneer",
                WebRecipeParserUtil.cleanImportedTitle("Palak   \n\t  Paneer"));
        assertEquals("Samosa", WebRecipeParserUtil.cleanImportedTitle("Samosa (#snack)"));
    }

    @Test
    public void testCleanImportedTitlePreservesMeaningfulCharacters() {
        assertEquals("1/2 Cup Rice & Grandma's Dal",
                WebRecipeParserUtil.cleanImportedTitle("1/2 Cup Rice & Grandma's Dal"));
        assertEquals("Fish & Chips at 350°F",
                WebRecipeParserUtil.cleanImportedTitle("Fish & Chips at 350°F"));
        assertEquals("10-Minute Stir-Fry",
                WebRecipeParserUtil.cleanImportedTitle("10-Minute Stir-Fry"));
        assertEquals("#1 Rated Biryani",
                WebRecipeParserUtil.cleanImportedTitle("#1 Rated Biryani"));
        assertEquals("Sweet/Sour Chicken",
                WebRecipeParserUtil.cleanImportedTitle("Sweet/Sour Chicken"));
    }

    @Test
    public void testCleanImportedTitleFixesOnlyAllCapsCasing() {
        assertEquals("Best Butter Chicken",
                WebRecipeParserUtil.cleanImportedTitle("BEST BUTTER CHICKEN"));
        assertEquals("Grandma's 1/2 Cup Dal & Rice",
                WebRecipeParserUtil.cleanImportedTitle("GRANDMA'S 1/2 CUP DAL & RICE"));
        assertEquals("McDonald's Style Burger",
                WebRecipeParserUtil.cleanImportedTitle("McDonald's Style Burger"));
        assertEquals("BEST Chicken Curry",
                WebRecipeParserUtil.cleanImportedTitle("BEST Chicken Curry"));
    }

    @Test
    public void testCleanImportedTitleNeverReturnsEmptyForNonEmptyInput() {
        assertEquals("🔥🔥 #foodie",
                WebRecipeParserUtil.cleanImportedTitle("🔥🔥 #foodie"));
        assertEquals("!!!", WebRecipeParserUtil.cleanImportedTitle("!!!"));
        assertEquals("", WebRecipeParserUtil.cleanImportedTitle(null));
        assertEquals("", WebRecipeParserUtil.cleanImportedTitle("   "));
    }

    @Test
    public void testImportedTitlesAreCleanedAcrossSources() {
        WebRecipeParserUtil.ParsedWebRecipe web = WebRecipeParserUtil.parseHtml(
                "<html><head><meta property=\"og:title\" "
                        + "content=\"🔥 BEST PANEER TIKKA!!! #recipe @chef\"></head></html>");
        assertEquals("Best Paneer Tikka!", web.name);

        WebRecipeParserUtil.ParsedWebRecipe youtube = WebRecipeParserUtil.parseYouTubeHtml(
                "<html><head><meta property=\"og:title\" "
                        + "content=\"🍗 Butter Chicken | Restaurant Style #shorts - YouTube\"></head></html>",
                "vid114");
        assertEquals("Butter Chicken Restaurant Style", youtube.name);

        WebRecipeParserUtil.ParsedWebRecipe instagram = WebRecipeParserUtil.parseInstagramHtml(
                "<html><head>"
                        + "<meta property=\"og:title\" content=\"Grandma Kitchen on Instagram: "
                        + "&quot;✨ Crispy Poha #breakfast @grandmakitchen&quot;\">"
                        + "<meta property=\"og:description\" content=\"10K likes, 45 comments - "
                        + "grandmakitchen on June 1, 2026: &quot;✨ Crispy Poha #breakfast "
                        + "@grandmakitchen\nIngredients:\n- 2 cups flattened rice&quot;\">"
                        + "</head></html>");
        assertEquals("Crispy Poha", instagram.name);
    }

    @Test
    public void testInstagramCaptionHashtagBlockImportsCleanNameAndNotes() {
        String caption = "✨ Crispy Masala Dosa at Home 😋🔥 #SouthIndianFood #DosaRecipe\n"
                + "Golden, lacy edges with spicy potato filling — save this for Sunday brunch! 📌 #breakfast\n"
                + "Ingredients:\n"
                + "- 2 cups dosa batter\n"
                + "- 1 tsp mustard seeds #tempering\n"
                + "Method:\n"
                + "1. Spread the batter thin and cook until crisp. #dosa\n"
                + "2. Add the potato filling and fold.\n"
                + ".\n"
                + ".\n"
                + "#foodie #recipeoftheday #instafood 😍";
        String html = "<html><head>"
                + "<meta property=\"og:title\" content=\"Grandma Kitchen on Instagram\">"
                + "<meta property=\"og:description\" content=\"12K likes, 45 comments - grandmakitchen on June 1, 2026: &quot;"
                + caption + "&quot;\">"
                + "</head></html>";

        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(html);

        assertEquals("grandmakitchen", parsed.chef);
        assertEquals("Crispy Masala Dosa at Home", parsed.name);
        assertEquals("Crispy Masala Dosa at Home\n"
                + "Golden, lacy edges with spicy potato filling — save this for Sunday brunch!",
                parsed.notes);
        assertEquals("2 cups dosa batter\n1 tsp mustard seeds", parsed.ingredients);
        assertEquals("1. Spread the batter thin and cook until crisp.\n"
                + "2. Add the potato filling and fold.", parsed.instructions);
        assertEquals("Breakfast", parsed.category);
        assertFalse(parsed.name.contains("#"));
        assertFalse(parsed.notes.contains("#"));
        assertFalse(parsed.ingredients.contains("#"));
        assertFalse(parsed.instructions.contains("#"));

    }

    @Test
    public void testInstagramLongCaptionTitleTruncatesAtWordBoundary() {
        String caption = "Slow-Cooked Hyderabadi Chicken Biryani with Fragrant Saffron Rice "
                + "and Mirchi ka Salan 😍 #BiryaniLove\n"
                + "Layered, dum-cooked, and perfect for Sunday lunch. #biryani #sundaylunch";
        String html = "<html><head>"
                + "<meta property=\"og:description\" content=\"8,204 likes, 132 comments - dumkitchen on July 4, 2026: &quot;"
                + caption + "&quot;\">"
                + "</head></html>";

        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(html);

        // The 70-character limit falls just after "and"; the title must end at a
        // complete word instead of mid-word or with a dangling conjunction.
        assertEquals("Slow-Cooked Hyderabadi Chicken Biryani with Fragrant Saffron Rice",
                parsed.name);
        assertTrue(parsed.name.length() <= 70);
        assertFalse(parsed.name.contains("#"));
        assertFalse(parsed.notes.contains("#"));

    }

    @Test
    public void testInstagramEmbedCaptionStartingWithHashtagBlock() {
        String embedHtml = "<html><body>"
                + "<span class=\"UsernameText\">chef_ananya</span>"
                + "<div class=\"Caption\"><a class=\"CaptionUsername\">chef_ananya</a>"
                + "#viral #recipeoftheday<br/>"
                + "🔥🔥🔥<br/>"
                + ".<br/>"
                + "Best #Vegan Coconut Curry 😋 #currynight<br/>"
                + "Creamy, fragrant, and ready in 25 minutes. Save this one! 📌<br/>"
                + "#foodporn #currylover #plantbased</div>"
                + "</body></html>";

        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(embedHtml);

        assertEquals("chef_ananya", parsed.chef);
        assertEquals("Best Coconut Curry", parsed.name);
        assertEquals("Best Coconut Curry\n"
                + "Creamy, fragrant, and ready in 25 minutes. Save this one!",
                parsed.notes);
        assertFalse(parsed.notes.contains("#"));

    }

    @Test
    public void testInstagramCaptionWithUnicodeHashtags() {
        String caption = "मसाला चाय ☕ #चाय #chai\n"
                + "अदरक और इलायची वाली कड़क चाय। #teatime";
        String html = "<html><head>"
                + "<meta property=\"og:description\" content=\"3K likes, 21 comments - chaikitchen on August 9, 2026: &quot;"
                + caption + "&quot;\">"
                + "</head></html>";

        WebRecipeParserUtil.ParsedWebRecipe parsed = WebRecipeParserUtil.parseInstagramHtml(html);

        assertEquals("मसाला चाय", parsed.name);
        assertEquals("मसाला चाय\nअदरक और इलायची वाली कड़क चाय।", parsed.notes);
        // The removed #chai hashtag still works as a category hint.
        assertEquals("Beverages", parsed.category);
        assertFalse(parsed.notes.contains("#"));
    }
}
