// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ImportTranslationUtilTest {

    private static final String HEADER = "Original text (%1$s), kept for reference:";

    /** Fake translator: reports a fixed language and prefixes lines with "EN: ". */
    private static class FakeTranslator implements ImportTranslationUtil.Translator {
        String language = "hi";
        boolean failIdentify = false;
        String failOnTextContaining = null;
        int identifyCalls = 0;
        int translateCalls = 0;

        @Override
        public String identifyLanguage(String sample) throws Exception {
            identifyCalls++;
            if (failIdentify) throw new Exception("offline");
            return language;
        }

        @Override
        public String translate(String text, String sourceLanguage, String targetLanguage) throws Exception {
            translateCalls++;
            if (failOnTextContaining != null && text.contains(failOnTextContaining)) {
                throw new Exception("model unavailable");
            }
            return "EN: " + text;
        }
    }

    private static WebRecipeParserUtil.ParsedWebRecipe hindiRecipe() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = new WebRecipeParserUtil.ParsedWebRecipe();
        parsed.name = "आलू पराठा";
        parsed.ingredients = "2 आलू\n1 कप आटा";
        parsed.instructions = "आलू उबालें\nपराठा सेंकें";
        parsed.notes = "नाश्ते के लिए बढ़िया";
        return parsed;
    }

    @Test
    public void toggleOffLeavesImportUntouchedAndSkipsTranslator() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = hindiRecipe();
        FakeTranslator fake = new FakeTranslator();

        ImportTranslationUtil.translateIfNeeded(parsed, false, fake, HEADER);

        assertEquals("आलू पराठा", parsed.name);
        assertEquals(0, fake.identifyCalls);
        assertEquals(0, fake.translateCalls);
        assertFalse(parsed.translatedToEnglish);
    }

    @Test
    public void englishImportIsUnchanged() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = hindiRecipe();
        parsed.name = "Aloo Paratha";
        FakeTranslator fake = new FakeTranslator();
        fake.language = "en";

        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER);

        assertEquals("Aloo Paratha", parsed.name);
        assertEquals(0, fake.translateCalls);
        assertFalse(parsed.translatedToEnglish);
    }

    @Test
    public void undetectedLanguageFallsBackToOriginal() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = hindiRecipe();
        FakeTranslator fake = new FakeTranslator();
        fake.language = "und";

        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER);

        assertEquals("आलू पराठा", parsed.name);
        assertEquals(0, fake.translateCalls);
        assertFalse(parsed.translatedToEnglish);
    }

    @Test
    public void hindiImportIsTranslatedAndOriginalPreserved() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = hindiRecipe();
        FakeTranslator fake = new FakeTranslator();

        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER);

        assertTrue(parsed.translatedToEnglish);
        assertEquals("hi", parsed.sourceLanguage);
        assertEquals("EN: आलू पराठा", parsed.name);
        assertEquals("EN: 2 आलू\nEN: 1 कप आटा", parsed.ingredients);
        assertEquals("EN: आलू उबालें\nEN: पराठा सेंकें", parsed.instructions);
        // Original wording stays on the parsed recipe and in the visible notes.
        assertEquals("आलू पराठा", parsed.originalName);
        assertEquals("2 आलू\n1 कप आटा", parsed.originalIngredients);
        assertEquals("आलू उबालें\nपराठा सेंकें", parsed.originalInstructions);
        assertEquals("नाश्ते के लिए बढ़िया", parsed.originalNotes);
        assertTrue(parsed.notes.startsWith("EN: नाश्ते के लिए बढ़िया"));
        assertTrue(parsed.notes.contains("Original text (hi), kept for reference:"));
        assertTrue(parsed.notes.contains("आलू पराठा"));
        assertTrue(parsed.notes.contains("नाश्ते के लिए बढ़िया"));
    }

    @Test
    public void identifyFailureKeepsOriginalImport() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = hindiRecipe();
        FakeTranslator fake = new FakeTranslator();
        fake.failIdentify = true;

        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER);

        assertEquals("आलू पराठा", parsed.name);
        assertEquals("नाश्ते के लिए बढ़िया", parsed.notes);
        assertFalse(parsed.translatedToEnglish);
    }

    @Test
    public void translateFailureKeepsOriginalWithoutOriginalBlock() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = hindiRecipe();
        FakeTranslator fake = new FakeTranslator();
        fake.failOnTextContaining = ""; // every line fails, e.g. pack not downloaded

        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER);

        assertEquals("आलू पराठा", parsed.name);
        assertEquals("2 आलू\n1 कप आटा", parsed.ingredients);
        assertEquals("नाश्ते के लिए बढ़िया", parsed.notes);
        assertFalse(parsed.translatedToEnglish);
        assertEquals("", parsed.originalName);
    }

    @Test
    public void partialFailureTranslatesOtherFieldsAndKeepsFailedLine() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = hindiRecipe();
        FakeTranslator fake = new FakeTranslator();
        fake.failOnTextContaining = "आटा";

        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER);

        assertEquals("EN: आलू पराठा", parsed.name);
        assertEquals("EN: 2 आलू\n1 कप आटा", parsed.ingredients);
        assertTrue(parsed.translatedToEnglish);
    }

    @Test
    public void urlAndNumberOnlyLinesAreNotTranslated() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = hindiRecipe();
        parsed.notes = "https://example.com/recipe\n200";
        FakeTranslator fake = new FakeTranslator();

        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER);

        assertTrue(parsed.notes.startsWith("https://example.com/recipe\n200"));
        assertEquals("", parsed.originalNotes);
    }

    @Test
    public void emptyImportSkipsTranslator() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = new WebRecipeParserUtil.ParsedWebRecipe();
        FakeTranslator fake = new FakeTranslator();

        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER);

        assertEquals(0, fake.identifyCalls);
        assertFalse(parsed.translatedToEnglish);
    }

    @Test
    public void slowTranslatorStopsAtTimeoutBudget() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = hindiRecipe();
        ImportTranslationUtil.Translator slow = new ImportTranslationUtil.Translator() {
            @Override
            public String identifyLanguage(String sample) {
                return "hi";
            }

            @Override
            public String translate(String text, String sourceLanguage, String targetLanguage) throws Exception {
                Thread.sleep(60);
                return "EN: " + text;
            }
        };

        // 1 ms budget: at most the first line can be attempted before the
        // deadline check stops further lines; the rest stay original.
        ImportTranslationUtil.translateIfNeeded(parsed, true, slow, HEADER, 1);

        assertEquals("2 आलू\n1 कप आटा", parsed.ingredients);
        assertEquals("आलू उबालें\nपराठा सेंकें", parsed.instructions);
    }

    @Test
    public void englishImportIsTranslatedToHindiWhenHindiSelected() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = new WebRecipeParserUtil.ParsedWebRecipe();
        parsed.name = "Dal Tadka"; parsed.ingredients = "1 cup dal";
        parsed.instructions = "Boil the dal."; parsed.notes = "Tasty";
        FakeTranslator fake = new FakeTranslator();
        fake.language = "en";
        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER, "hi");
        assertEquals("hi", parsed.translatedToLanguage);
        assertFalse(parsed.translatedToEnglish);
        assertEquals("Dal Tadka", parsed.originalName);
        assertTrue(parsed.notes.contains("Dal Tadka"));
        assertTrue(fake.translateCalls > 0);
    }

    @Test
    public void hindiImportIsUnchangedWhenHindiSelected() {
        WebRecipeParserUtil.ParsedWebRecipe parsed = new WebRecipeParserUtil.ParsedWebRecipe();
        parsed.name = "दाल तड़का"; parsed.ingredients = "1 कप दाल";
        parsed.instructions = "दाल उबालें।";
        FakeTranslator fake = new FakeTranslator();
        fake.language = "hi";
        ImportTranslationUtil.translateIfNeeded(parsed, true, fake, HEADER, "hi");
        assertEquals(0, fake.translateCalls);
        assertEquals("", parsed.translatedToLanguage);
    }
}
