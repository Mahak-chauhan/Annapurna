// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Fixture tests for ingredient/step extraction from video descriptions and
 * captions: inline lists, sub-section headers, timestamps/chapters,
 * quantity-first lists without a header, and Hindi/Hinglish headers.
 */
public class WebRecipeParserExtractionTest {

    private static WebRecipeParserUtil.ParsedWebRecipe extract(String description) {
        WebRecipeParserUtil.ParsedWebRecipe result =
                new WebRecipeParserUtil.ParsedWebRecipe();
        WebRecipeParserUtil.extractRecipeFromVideoDescription(description, result);
        return result;
    }

    @Test
    public void englishInlineListsAndSubSections() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = extract(
                "Crispy Aloo Paratha, just like home.\n"
                        + "Ingredients: 2 cups whole wheat flour, 1 tsp salt; "
                        + "200g potatoes, boiled and mashed, 1 onion, finely chopped, "
                        + "salt and turmeric to taste\n"
                        + "For the dough:\n"
                        + "- 1 tbsp oil\n"
                        + "- Water as needed\n"
                        + "Method: Knead the flour with water, rest the dough for 20 minutes; "
                        + "roll out a disc, add the filling, and seal the edges. "
                        + "Fry on a hot tawa till golden.\n"
                        + "For serving:\n"
                        + "Serve hot with curd; garnish with butter");

        assertEquals(
                "2 cups whole wheat flour\n"
                        + "1 tsp salt\n"
                        + "200g potatoes, boiled and mashed\n"
                        + "1 onion, finely chopped\n"
                        + "salt\n"
                        + "turmeric to taste\n"
                        + "For the dough:\n"
                        + "1 tbsp oil\n"
                        + "Water as needed",
                parsed.ingredients);
        assertEquals(
                "1. Knead the flour with water\n"
                        + "2. Rest the dough for 20 minutes\n"
                        + "3. Roll out a disc\n"
                        + "4. Add the filling\n"
                        + "5. Seal the edges.\n"
                        + "6. Fry on a hot tawa till golden.\n"
                        + "For serving:\n"
                        + "7. Serve hot with curd\n"
                        + "8. Garnish with butter",
                parsed.instructions);
        assertEquals("Crispy Aloo Paratha, just like home.", parsed.notes);
    }

    @Test
    public void hindiHeadersSubSectionsAndInlineList() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = extract(
                "घर जैसी दाल तड़का\n"
                        + "आवश्यक सामग्री: 1 कप अरहर दाल, 2 टमाटर, १ छोटा चम्मच हल्दी; "
                        + "नमक स्वाद अनुसार\n"
                        + "तड़के के लिए: 1 बड़ा चम्मच घी, 1 छोटा चम्मच जीरा, 2 सूखी लाल मिर्च\n"
                        + "बनाने की विधि:\n"
                        + "दाल को धोकर कुकर में डालें; 3 सीटी तक पकाएं। "
                        + "घी गरम करें, जीरा डालें, फिर दाल में तड़का लगाएं।\n"
                        + "टिप्स: दाल गाढ़ी हो तो गरम पानी मिलाएं।");

        assertEquals(
                "1 कप अरहर दाल\n"
                        + "2 टमाटर\n"
                        + "१ छोटा चम्मच हल्दी\n"
                        + "नमक स्वाद अनुसार\n"
                        + "तड़के के लिए:\n"
                        + "1 बड़ा चम्मच घी\n"
                        + "1 छोटा चम्मच जीरा\n"
                        + "2 सूखी लाल मिर्च",
                parsed.ingredients);
        assertEquals(
                "1. दाल को धोकर कुकर में डालें\n"
                        + "2. 3 सीटी तक पकाएं।\n"
                        + "3. घी गरम करें\n"
                        + "4. जीरा डालें\n"
                        + "5. दाल में तड़का लगाएं।",
                parsed.instructions);
        assertEquals(
                "घर जैसी दाल तड़का\nदाल गाढ़ी हो तो गरम पानी मिलाएं।",
                parsed.notes);
    }

    @Test
    public void hinglishHeadersAndSteps() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = extract(
                "Masala Maggi, hostel style\n"
                        + "Aavashyak samagri:\n"
                        + "- 2 packet maggi\n"
                        + "- aadha cup matar, 1 pyaaz kata hua; 1 tsp masala\n"
                        + "Tadke ke liye: 1 tbsp tel, 1 hari mirch\n"
                        + "Banane ki vidhi: tel garam karein, pyaaz dalein aur bhunein; "
                        + "paani dalein, maggi milayein, phir 2 minute pakayein.\n"
                        + "Garam garam parosein");

        assertEquals(
                "2 packet maggi\n"
                        + "aadha cup matar\n"
                        + "1 pyaaz kata hua\n"
                        + "1 tsp masala\n"
                        + "Tadke ke liye:\n"
                        + "1 tbsp tel\n"
                        + "1 hari mirch",
                parsed.ingredients);
        assertEquals(
                "1. Tel garam karein\n"
                        + "2. Pyaaz dalein aur bhunein\n"
                        + "3. Paani dalein\n"
                        + "4. Maggi milayein\n"
                        + "5. 2 minute pakayein.\n"
                        + "6. Garam garam parosein",
                parsed.instructions);
        assertEquals("Masala Maggi, hostel style", parsed.notes);
    }

    @Test
    public void quantityFirstWithoutHeader() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = extract(
                "Weeknight paneer bhurji\n"
                        + "Serves 3\n"
                        + "200g paneer, crumbled\n"
                        + "1 1/2 cups chopped tomatoes\n"
                        + "½ tsp turmeric\n"
                        + "2-3 green chillies\n"
                        + "Salt to taste\n"
                        + "- Coriander for garnish\n"
                        + "Heat oil in a pan. Add onions and fry till pink. "
                        + "Add paneer, mix well, and cook for 3 minutes.\n"
                        + "Leftovers keep well in the fridge for a day and taste "
                        + "even better reheated with a squeeze of lemon over the top.");

        assertEquals(3, parsed.servings);
        assertEquals(
                "200g paneer, crumbled\n"
                        + "1 1/2 cups chopped tomatoes\n"
                        + "½ tsp turmeric\n"
                        + "2-3 green chillies\n"
                        + "Salt to taste\n"
                        + "Coriander for garnish",
                parsed.ingredients);
        assertEquals(
                "1. Heat oil in a pan.\n"
                        + "2. Add onions and fry till pink.\n"
                        + "3. Add paneer\n"
                        + "4. Mix well\n"
                        + "5. Cook for 3 minutes.",
                parsed.instructions);
        assertEquals(
                "Weeknight paneer bhurji\n"
                        + "Leftovers keep well in the fridge for a day and taste "
                        + "even better reheated with a squeeze of lemon over the top.",
                parsed.notes);
    }

    @Test
    public void timestampedChaptersAndSteps() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = extract(
                "Chapters:\n"
                        + "00:00 Intro\n"
                        + "00:25 Ingredients\n"
                        + "00:40 2 cups rice, 1 tsp cumin seeds\n"
                        + "01:10 Making the tempering\n"
                        + "01:45 Heat ghee in a cooker\n"
                        + "[02:20] Add rice and stir well\n"
                        + "03:05 - Pour in 3 cups water; cover and cook for 2 whistles\n"
                        + "04:00 Serving the pulao\n"
                        + "04:30 Taste test\n"
                        + "Subscribe for more recipes");

        assertEquals("2 cups rice\n1 tsp cumin seeds", parsed.ingredients);
        assertEquals(
                "1. [01:10] Making the tempering\n"
                        + "2. [01:45] Heat ghee in a cooker\n"
                        + "3. [02:20] Add rice and stir well\n"
                        + "4. [03:05] Pour in 3 cups water\n"
                        + "5. Cover and cook for 2 whistles\n"
                        + "6. [04:00] Serving the pulao",
                parsed.instructions);
        assertEquals("[00:00] Intro\n[04:30] Taste test", parsed.notes);
    }

    @Test
    public void chapterTimeMarksKeepHoursAndTrailingMarks() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = extract(
                "Chapters:\n"
                        + "0:00 Intro\n"
                        + "1:02:30 Bake the loaf\n"
                        + "Add onions and fry 1:05:00\n"
                        + "2:00:00 Serving the bread");

        assertEquals(
                "1. [1:02:30] Bake the loaf\n"
                        + "2. [1:05:00] Add onions and fry\n"
                        + "3. [2:00:00] Serving the bread",
                parsed.instructions);
        assertEquals("[0:00] Intro", parsed.notes);
    }

    @Test
    public void singleLineCaptionWithInlineHeaders() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = extract(
                "Quick poha Ingredients: 2 cups flattened rice, 1 tsp mustard seeds, "
                        + "curry leaves Method: rinse the poha; temper mustard seeds, "
                        + "add poha, and toss well");

        assertEquals(
                "2 cups flattened rice\n1 tsp mustard seeds\ncurry leaves",
                parsed.ingredients);
        assertEquals(
                "1. Rinse the poha\n"
                        + "2. Temper mustard seeds\n"
                        + "3. Add poha\n"
                        + "4. Toss well",
                parsed.instructions);
        assertEquals("Quick poha", parsed.notes);
    }

    @Test
    public void unparsedTextIsPreservedInNotes() {
        StringBuilder longNote = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            longNote.append("This batter also works for idli and uttapam. ");
        }
        WebRecipeParserUtil.ParsedWebRecipe parsed =
                new WebRecipeParserUtil.ParsedWebRecipe();
        parsed.notes = "From the family notebook.";
        WebRecipeParserUtil.extractRecipeFromVideoDescription(
                "Fermented batter basics\n"
                        + longNote.toString().trim() + "\n"
                        + "Ingredients:\n"
                        + "- 3 cups rice\n"
                        + "\n"
                        + "Disclaimer: timings vary with the weather in your kitchen.\n"
                        + "https://example.com/full-recipe\n"
                        + "#fermentation",
                parsed);

        assertEquals("3 cups rice", parsed.ingredients);
        assertTrue(parsed.notes.startsWith("From the family notebook."));
        assertTrue(parsed.notes.contains("Fermented batter basics"));
        assertTrue(parsed.notes.contains(longNote.toString().trim()));
        assertTrue(parsed.notes.contains(
                "Disclaimer: timings vary with the weather in your kitchen."));
        assertFalse(parsed.notes.contains("example.com"));
        assertFalse(parsed.notes.contains("#fermentation"));
    }

    @Test
    public void quantityFirstDetection() {
        assertTrue(WebRecipeParserUtil.isQuantityFirst("200g paneer"));
        assertTrue(WebRecipeParserUtil.isQuantityFirst("1 1/2 cups flour"));
        assertTrue(WebRecipeParserUtil.isQuantityFirst("aadha cup doodh"));
        assertTrue(WebRecipeParserUtil.isQuantityFirst("आधा कप दूध"));
        assertTrue(WebRecipeParserUtil.isQuantityFirst("2 onions, finely chopped"));
        assertFalse(WebRecipeParserUtil.isQuantityFirst("2 minutes later"));
        assertFalse(WebRecipeParserUtil.isQuantityFirst("1. Heat the oil"));
        assertFalse(WebRecipeParserUtil.isQuantityFirst("Heat the oil"));
        assertFalse(WebRecipeParserUtil.isQuantityFirst("2026 special recipe"));
    }
}
