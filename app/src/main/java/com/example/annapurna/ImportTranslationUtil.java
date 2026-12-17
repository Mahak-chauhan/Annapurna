// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.Locale;

/**
 * Pure plumbing that translates imported recipe metadata (name, notes, ingredients,
 * instructions) to the app language (English, or Hindi when Hindi is selected) through a pluggable {@link Translator}.
 *
 * <p>Design notes (issue #116):
 * <ul>
 *   <li>Translation is best-effort. Any failure (offline, model not downloaded,
 *       unsupported or undetected language, timeout) leaves the original text
 *       untouched so importing and saving are never blocked.</li>
 *   <li>Fields are translated line by line so ingredient/step line breaks survive.</li>
 *   <li>When a field actually changes, its original text is kept on the parsed
 *       recipe and appended to the notes, so the creator's wording stays accessible
 *       (and editable) after import instead of being silently replaced.</li>
 *   <li>Work is bounded by an overall time and character budget; whatever has not
 *       been translated when the budget runs out stays in the original language.</li>
 * </ul>
 * The production translator is on-device (see {@code MlKitMetadataTranslator});
 * tests substitute a fake, so this class has no Android or ML Kit dependency.
 */
public final class ImportTranslationUtil {

    /** Blocking translator; implementations are only called off the main thread. */
    public interface Translator {
        /** Returns a BCP-47 language tag for {@code sample}, or "und" if unknown. */
        String identifyLanguage(String sample) throws Exception;

        /** Translates one line from {@code sourceLanguage} to {@code targetLanguage}. */
        String translate(String text, String sourceLanguage, String targetLanguage) throws Exception;
    }

    static final long DEFAULT_TIMEOUT_MS = 40_000L;
    static final int MAX_SAMPLE_CHARS = 600;
    static final int MAX_TRANSLATED_CHARS = 20_000;

    private ImportTranslationUtil() {
    }

    public static void translateIfNeeded(
            WebRecipeParserUtil.ParsedWebRecipe parsed,
            boolean enabled,
            Translator translator,
            String originalHeaderTemplate
    ) {
        translateIfNeeded(parsed, enabled, translator, originalHeaderTemplate, "en", DEFAULT_TIMEOUT_MS);
    }

    public static void translateIfNeeded(
            WebRecipeParserUtil.ParsedWebRecipe parsed,
            boolean enabled,
            Translator translator,
            String originalHeaderTemplate,
            String targetLanguage
    ) {
        translateIfNeeded(parsed, enabled, translator, originalHeaderTemplate,
                targetLanguage, DEFAULT_TIMEOUT_MS);
    }

    static void translateIfNeeded(
            WebRecipeParserUtil.ParsedWebRecipe parsed,
            boolean enabled,
            Translator translator,
            String originalHeaderTemplate,
            long timeoutMs
    ) {
        translateIfNeeded(parsed, enabled, translator, originalHeaderTemplate, "en", timeoutMs);
    }

    static void translateIfNeeded(
            WebRecipeParserUtil.ParsedWebRecipe parsed,
            boolean enabled,
            Translator translator,
            String originalHeaderTemplate,
            String targetLanguage,
            long timeoutMs
    ) {
        String target = targetLanguage == null ? "en"
                : targetLanguage.trim().toLowerCase(Locale.ROOT);
        if (target.isEmpty()) target = "en";
        if (!enabled || parsed == null || translator == null) return;
        String sample = buildSample(parsed);
        if (sample.isEmpty()) return;

        long deadlineNanos = System.nanoTime() + timeoutMs * 1_000_000L;
        String language;
        try {
            language = translator.identifyLanguage(sample);
        } catch (Exception e) {
            return; // Offline / model unavailable: import the original.
        }
        if (language == null) return;
        language = language.trim().toLowerCase(Locale.ROOT);
        if (language.isEmpty() || "und".equals(language)
                || language.equals(target) || language.startsWith(target + "-")) {
            return; // Already in the app language (or unknown): unchanged.
        }

        Budget budget = new Budget(deadlineNanos);
        String originalName = nullToEmpty(parsed.name);
        String originalIngredients = nullToEmpty(parsed.ingredients);
        String originalInstructions = nullToEmpty(parsed.instructions);
        String originalNotes = nullToEmpty(parsed.notes);

        String name = translateField(originalName, language, target, translator, budget);
        String ingredients = translateField(originalIngredients, language, target, translator, budget);
        String instructions = translateField(originalInstructions, language, target, translator, budget);
        String notes = translateField(originalNotes, language, target, translator, budget);

        boolean nameChanged = !name.equals(originalName);
        boolean ingredientsChanged = !ingredients.equals(originalIngredients);
        boolean instructionsChanged = !instructions.equals(originalInstructions);
        boolean notesChanged = !notes.equals(originalNotes);
        if (!nameChanged && !ingredientsChanged && !instructionsChanged && !notesChanged) {
            return;
        }

        parsed.name = name;
        parsed.ingredients = ingredients;
        parsed.instructions = instructions;
        parsed.sourceLanguage = language;
        parsed.translatedToLanguage = target;
        parsed.translatedToEnglish = "en".equals(target);
        if (nameChanged) parsed.originalName = originalName;
        if (ingredientsChanged) parsed.originalIngredients = originalIngredients;
        if (instructionsChanged) parsed.originalInstructions = originalInstructions;
        if (notesChanged) parsed.originalNotes = originalNotes;

        StringBuilder originalBlock = new StringBuilder(formatHeader(originalHeaderTemplate, language));
        appendOriginal(originalBlock, nameChanged ? originalName : "");
        appendOriginal(originalBlock, ingredientsChanged ? originalIngredients : "");
        appendOriginal(originalBlock, instructionsChanged ? originalInstructions : "");
        appendOriginal(originalBlock, notesChanged ? originalNotes : "");
        parsed.notes = notes.isEmpty() ? originalBlock.toString() : notes + "\n\n" + originalBlock;
    }

    static String buildSample(WebRecipeParserUtil.ParsedWebRecipe parsed) {
        StringBuilder sample = new StringBuilder();
        appendSample(sample, parsed.name);
        appendSample(sample, parsed.ingredients);
        appendSample(sample, parsed.instructions);
        // Notes are last: descriptions often carry English links/hashtags that
        // would otherwise skew detection away from the recipe text itself.
        appendSample(sample, parsed.notes);
        String text = sample.toString().trim();
        return text.length() > MAX_SAMPLE_CHARS ? text.substring(0, MAX_SAMPLE_CHARS) : text;
    }

    private static void appendSample(StringBuilder sample, String field) {
        if (field == null || field.trim().isEmpty() || sample.length() >= MAX_SAMPLE_CHARS) return;
        if (sample.length() > 0) sample.append('\n');
        sample.append(field.trim());
    }

    private static String translateField(
            String field, String language, String target, Translator translator, Budget budget) {
        if (field.isEmpty()) return field;
        String[] lines = field.split("\n", -1);
        StringBuilder out = new StringBuilder(field.length());
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) out.append('\n');
            out.append(translateLine(lines[i], language, target, translator, budget));
        }
        return out.toString();
    }

    private static String translateLine(
            String line, String language, String target, Translator translator, Budget budget) {
        String trimmed = line.trim();
        if (trimmed.isEmpty() || !hasLetter(trimmed) || isUrlOnly(trimmed)) return line;
        if (!budget.tryConsume(trimmed.length())) return line;
        try {
            String translated = translator.translate(trimmed, language, target);
            if (translated == null || translated.trim().isEmpty()) return line;
            // Keep any leading bullet/indent the parser produced.
            int indent = 0;
            while (indent < line.length() && Character.isWhitespace(line.charAt(indent))) indent++;
            return line.substring(0, indent) + translated.trim();
        } catch (Exception e) {
            return line; // Per-line fallback: keep the original wording.
        }
    }

    private static boolean hasLetter(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isLetter(text.charAt(i))) return true;
        }
        return false;
    }

    private static boolean isUrlOnly(String trimmed) {
        String lower = trimmed.toLowerCase(Locale.ROOT);
        return (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www."))
                && !trimmed.contains(" ");
    }

    private static void appendOriginal(StringBuilder block, String original) {
        if (original == null || original.isEmpty()) return;
        block.append('\n').append(original);
    }

    private static String formatHeader(String template, String language) {
        if (template == null || template.trim().isEmpty()) {
            return "Original text (" + language + "):";
        }
        try {
            return String.format(Locale.ROOT, template, language);
        } catch (Exception e) {
            return template;
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /** Overall time/character budget so a slow model can never hang an import. */
    private static final class Budget {
        private final long deadlineNanos;
        private int remainingChars = MAX_TRANSLATED_CHARS;

        Budget(long deadlineNanos) {
            this.deadlineNanos = deadlineNanos;
        }

        boolean tryConsume(int chars) {
            if (chars > remainingChars) return false;
            if (System.nanoTime() > deadlineNanos) return false;
            remainingChars -= chars;
            return true;
        }
    }
}
