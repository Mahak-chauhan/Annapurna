// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Schema.org JSON-LD Recipe metadata, YouTube oEmbed/watch metadata,
 * Instagram caption metadata, OpenGraph tags, and HTML titles using linear-time scanning.
 */
public class WebRecipeParserUtil {

    public static class ParsedWebRecipe {
        public String name = "";
        public String chef = "";
        public String category = "";
        public String ingredients = "";
        public String instructions = "";
        public String notes = "";
        public int prepTimeMinutes = 0;
        public int cookTimeMinutes = 0;
        public int servings = 0;
        public String calories = "";
        public String protein = "";
        public String carbs = "";
        public String fats = "";
        public String thumbnailUrl = "";
        public boolean hasRichDetails = false;
        /** True when the page looked like a login/consent/private/blocked wall. */
        public boolean importBlocked = false;
        /** True when no usable name was fetched; caller should offer manual entry. */
        public boolean needsManualEntry = false;
        /** Original link, preserved so manual entry still saves the source. */
        public String sourceUrl = "";
        // Set only when imported metadata was translated to English: the detected
        // source language and the creator's original wording, kept for reference.
        public String sourceLanguage = "";
        public boolean translatedToEnglish = false;
        public String translatedToLanguage = "";
        public String originalName = "";
        public String originalNotes = "";
        public String originalIngredients = "";
        public String originalInstructions = "";
    }

    private static final int MAX_HTML_LENGTH = 2_000_000;
    private static final int MAX_INSTAGRAM_TITLE_LENGTH = 70;

    private static final Pattern ISO_DURATION_PATTERN = Pattern.compile(
            "P(?:\\d+D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?",
            Pattern.CASE_INSENSITIVE
    );

    public static ParsedWebRecipe parseHtml(String html) {
        ParsedWebRecipe result = new ParsedWebRecipe();
        if (html == null || html.trim().isEmpty()) {
            return result;
        }
        String boundedHtml = html.length() > MAX_HTML_LENGTH ? html.substring(0, MAX_HTML_LENGTH) : html;
        String lowerHtml = boundedHtml.toLowerCase(Locale.ROOT);
        result.importBlocked = isBlockedOrLoginWallHtml(lowerHtml);

        int searchFrom = 0;
        while (searchFrom < lowerHtml.length()) {
            int scriptStart = lowerHtml.indexOf("<script", searchFrom);
            if (scriptStart < 0) break;
            int tagEnd = boundedHtml.indexOf('>', scriptStart + 7);
            if (tagEnd < 0) break;

            String openTagLower = lowerHtml.substring(scriptStart, tagEnd + 1);
            int scriptClose = lowerHtml.indexOf("</script", tagEnd + 1);
            if (scriptClose < 0) break;
            int scriptCloseEnd = boundedHtml.indexOf('>', scriptClose + 8);
            searchFrom = scriptCloseEnd >= 0 ? scriptCloseEnd + 1 : scriptClose + 8;

            if (openTagLower.contains("application/ld+json")) {
                String jsonBlock = boundedHtml.substring(tagEnd + 1, scriptClose).trim();
                JSONObject recipeObj = findRecipeNode(jsonBlock);
                if (recipeObj != null) {
                    populateFromJsonLd(recipeObj, result);
                    sanitizeNoiseFields(result);
                    if (!result.name.isEmpty()) {
                        result.importBlocked = false;
                        return result;
                    }
                }
            }
        }

        // Fallback to OpenGraph / <meta> / <title> using linear-time scanning
        String ogTitle = extractMetaContent(boundedHtml, lowerHtml, "property", "og:title");
        if (!ogTitle.isEmpty() && !isNoiseTitle(cleanHtmlText(ogTitle))) {
            result.name = cleanImportedTitle(cleanHtmlText(ogTitle));
        }
        if (result.name.isEmpty()) {
            String titleInner = extractTitleTagText(boundedHtml, lowerHtml);
            if (!titleInner.isEmpty() && !isNoiseTitle(cleanHtmlText(titleInner))) {
                result.name = cleanImportedTitle(cleanHtmlText(titleInner));
            }
        }
        String ogImage = extractMetaContent(boundedHtml, lowerHtml, "property", "og:image");
        if (!ogImage.isEmpty()) {
            result.thumbnailUrl = cleanHtmlText(ogImage);
        }
        String description = extractMetaContent(boundedHtml, lowerHtml, "property", "og:description");
        if (description.isEmpty()) {
            description = extractMetaContent(boundedHtml, lowerHtml, "name", "description");
        }
        if (!description.isEmpty() && !isNoiseTitle(cleanHtmlText(description))) {
            extractRecipeFromVideoDescription(cleanHtmlTextPreservingNewlines(description), result);
        }
        sanitizeNoiseFields(result);
        if (!result.name.isEmpty()) result.importBlocked = false;
        result.needsManualEntry = result.name.isEmpty();
        return result;
    }

    public static ParsedWebRecipe parseYouTubeOEmbedJson(String json, String videoId) {
        ParsedWebRecipe result = new ParsedWebRecipe();
        if (videoId != null && !videoId.isEmpty()) {
            String fallbackThumb = LinkParserUtil.getYouTubeThumbnailUrl(videoId);
            if (fallbackThumb != null) {
                result.thumbnailUrl = fallbackThumb;
            }
        }
        if (json == null || json.trim().isEmpty()) {
            result.needsManualEntry = true;
            return result;
        }
        try {
            JSONObject obj = new JSONObject(json);
            String title = cleanHtmlText(obj.optString("title", ""));
            String author = cleanHtmlText(obj.optString("author_name", ""));
            String thumb = cleanHtmlText(obj.optString("thumbnail_url", ""));

            if (!title.isEmpty() && !isNoiseTitle(title)) {
                result.name = cleanImportedTitle(cleanYouTubeTitle(title, author));
            }
            if (!author.isEmpty() && !isNoiseTitle(author)) {
                result.chef = author;
            }
            if (!thumb.isEmpty()) {
                result.thumbnailUrl = thumb;
            }
            if (result.category.isEmpty() && !result.name.isEmpty()) {
                result.category = mapWebCategoryToAppCategory(result.name);
            }
        } catch (JSONException | RuntimeException ignored) {
            result.importBlocked = isBlockedOrLoginWallHtml(json.toLowerCase(Locale.ROOT));
        }
        result.needsManualEntry = result.name.isEmpty();
        return result;
    }


    /**
     * Parses a TikTok/X/Pinterest oEmbed JSON response. TikTok and Pinterest
     * carry the caption in {@code title}; X carries the post text inside the
     * embed {@code html} blockquote. The caption is run through the same
     * description extractor as YouTube/Instagram, so ingredients and steps
     * written in the caption are picked up.
     */
    public static ParsedWebRecipe parseSocialOEmbedJson(String json) {
        ParsedWebRecipe result = new ParsedWebRecipe();
        if (json == null || json.trim().isEmpty()) {
            result.needsManualEntry = true;
            return result;
        }
        try {
            JSONObject obj = new JSONObject(json);
            String author = cleanHtmlText(obj.optString("author_name", ""));
            if (!author.isEmpty() && !isNoiseTitle(author)) {
                result.chef = author;
            }
            String thumb = cleanHtmlText(obj.optString("thumbnail_url", ""));
            if (!thumb.isEmpty()) {
                result.thumbnailUrl = thumb;
            }
            String caption = cleanHtmlTextPreservingNewlines(obj.optString("title", ""));
            if (caption.isEmpty()) {
                caption = extractOEmbedHtmlText(obj.optString("html", ""));
            }
            if (!caption.isEmpty() && !isNoiseTitle(cleanHtmlText(caption))) {
                extractRecipeFromVideoDescription(caption, result);
                if (result.name.isEmpty()) {
                    String firstLine = cleanImportedTitle(firstMeaningfulLine(caption));
                    if (!firstLine.isEmpty() && !isNoiseTitle(firstLine)) {
                        result.name = firstLine.length() > MAX_INSTAGRAM_TITLE_LENGTH
                                ? firstLine.substring(0, MAX_INSTAGRAM_TITLE_LENGTH).trim()
                                : firstLine;
                    }
                }
            }
            if (result.category.isEmpty() && !result.name.isEmpty()) {
                result.category = mapWebCategoryToAppCategory(result.name);
            }
        } catch (JSONException | RuntimeException ignored) {
            result.importBlocked = isBlockedOrLoginWallHtml(json.toLowerCase(Locale.ROOT));
        }
        sanitizeNoiseFields(result);
        result.needsManualEntry = result.name.isEmpty();
        return result;
    }

    /** Post text from an oEmbed embed snippet (X puts it in the first {@code <p>}). */
    private static String extractOEmbedHtmlText(String html) {
        if (html == null || html.isEmpty()) return "";
        String lower = html.toLowerCase(Locale.ROOT);
        int pStart = lower.indexOf("<p");
        if (pStart >= 0) {
            int tagEnd = html.indexOf('>', pStart);
            int pEnd = lower.indexOf("</p>", tagEnd);
            if (tagEnd >= 0 && pEnd > tagEnd) {
                return cleanHtmlTextPreservingNewlines(html.substring(tagEnd + 1, pEnd));
            }
        }
        return "";
    }

    public static ParsedWebRecipe parseYouTubeHtml(String html, String videoId) {
        ParsedWebRecipe result = new ParsedWebRecipe();
        if (videoId != null && !videoId.isEmpty()) {
            String fallbackThumb = LinkParserUtil.getYouTubeThumbnailUrl(videoId);
            if (fallbackThumb != null) {
                result.thumbnailUrl = fallbackThumb;
            }
        }
        if (html == null || html.trim().isEmpty()) {
            result.needsManualEntry = true;
            return result;
        }

        String boundedHtml = html.length() > MAX_HTML_LENGTH ? html.substring(0, MAX_HTML_LENGTH) : html;
        String lowerHtml = boundedHtml.toLowerCase(Locale.ROOT);
        result.importBlocked = isBlockedOrLoginWallHtml(lowerHtml);

        String ogTitle = extractMetaContent(boundedHtml, lowerHtml, "property", "og:title");
        if (ogTitle.isEmpty()) {
            ogTitle = extractTitleTagText(boundedHtml, lowerHtml);
        }
        // Cleaned below, once the channel name is known, so a channel name
        // repeated in the title can be dropped without losing the chef field.
        String rawTitle = cleanHtmlText(ogTitle);

        String ogImage = extractMetaContent(boundedHtml, lowerHtml, "property", "og:image");
        if (!ogImage.isEmpty()) {
            result.thumbnailUrl = cleanHtmlText(ogImage);
        }

        String authorName = extractTagAttributeContent(boundedHtml, lowerHtml, "<link", "itemprop", "name");
        if (authorName.isEmpty()) {
            authorName = extractMetaContent(boundedHtml, lowerHtml, "itemprop", "name");
        }
        if (authorName.isEmpty()) {
            authorName = extractJsonStringProperty(boundedHtml, "\"ownerChannelName\"");
        }
        if (authorName.isEmpty()) {
            authorName = extractJsonStringProperty(boundedHtml, "\"author\"");
        }
        if (!authorName.isEmpty() && !isNoiseTitle(cleanHtmlText(authorName))) {
            result.chef = cleanHtmlText(authorName);
        }

        String cleanedTitle = cleanImportedTitle(cleanYouTubeTitle(rawTitle, result.chef));
        if (!cleanedTitle.isEmpty() && !isNoiseTitle(cleanedTitle)) {
            result.name = cleanedTitle;
        }

        String description = extractJsonStringProperty(boundedHtml, "\"shortDescription\"");
        if (description.isEmpty()) {
            description = extractMetaContent(boundedHtml, lowerHtml, "property", "og:description");
        }
        if (description.isEmpty()) {
            description = extractMetaContent(boundedHtml, lowerHtml, "name", "description");
        }
        if (!description.isEmpty() && !isNoiseTitle(cleanHtmlText(description))) {
            extractRecipeFromVideoDescription(
                    cleanHtmlTextPreservingNewlines(description), result);
        }

        sanitizeNoiseFields(result);
        if (!result.name.isEmpty()) result.importBlocked = false;
        result.needsManualEntry = result.name.isEmpty();
        if (result.category.isEmpty() && (!result.name.isEmpty() || !result.notes.isEmpty())) {
            result.category = mapWebCategoryToAppCategory(result.name + " " + result.notes);
        }
        return result;
    }

    private static final String YOUTUBE_TITLE_LANGUAGES =
            "hindi|english|urdu|bengali|bangla|tamil|telugu|kannada|malayalam|marathi"
                    + "|gujarati|punjabi|odia|oriya|assamese|hinglish";

    private static final Pattern YOUTUBE_TITLE_BRACKET_TAG = Pattern.compile(
            "^(.*?)[\\s\\-\\u2013\\u2014|\\u2022\\u00b7:]*[\\(\\[]([^\\(\\)\\[\\]]+)[\\)\\]][.!]*$");
    private static final Pattern YOUTUBE_TITLE_SEPARATOR_SEGMENT = Pattern.compile(
            "^(.*?)\\s*[-\\u2013\\u2014\\u2022\\u00b7:]\\s*([^-\\u2013\\u2014\\u2022\\u00b7:|]+)$");
    private static final Pattern YOUTUBE_TITLE_BARE_EPISODE = Pattern.compile(
            "(?i)^(.*?)[\\s\\-\\u2013\\u2014|\\u2022\\u00b7:]+(?:ep\\.?|episode|part)\\s*#?\\s*\\d+$");
    private static final Pattern YOUTUBE_TITLE_BARE_TAG = Pattern.compile(
            "(?i)^(.*?)\\s+(?:full video|official video|full recipe|in (?:"
                    + YOUTUBE_TITLE_LANGUAGES + "))$");
    private static final Pattern YOUTUBE_TITLE_EPISODE_SEGMENT = Pattern.compile(
            "(?:ep|episode|part) ?#?\\d+");
    private static final Pattern YOUTUBE_TITLE_LANGUAGE_SEGMENT = Pattern.compile(
            "(?:recipe in |in )?(?:" + YOUTUBE_TITLE_LANGUAGES + ")(?: recipe| subtitles)?"
                    + "|with (?:" + YOUTUBE_TITLE_LANGUAGES + ") subtitles");

    /**
     * Cleans a YouTube video title for use as a recipe name.
     *
     * <p>Only trailing clutter is removed, repeatedly, so stacked suffixes such as
     * {@code "Paneer - Recipe in Hindi | Chef Name (Full Video) EP 12 - YouTube"}
     * collapse to {@code "Paneer"}:
     * <ul>
     *   <li>{@code - YouTube} / {@code | YouTube} and other separator variants;</li>
     *   <li>the channel name repeated after a separator or in brackets, when the
     *       channel is known (it is stored separately as the chef);</li>
     *   <li>language tags ({@code - Recipe in Hindi}, {@code (in Tamil)},
     *       {@code | Hindi Recipe}) and format tags ({@code (Full Video)},
     *       {@code - Official Video}, {@code [Full Recipe]});</li>
     *   <li>episode markers ({@code EP 12}, {@code Episode 3}, {@code Part 2});</li>
     *   <li>a short final pipe segment, which on YouTube is an attribution/tag
     *       separator ({@code | Chef Name}) rather than part of the dish name.</li>
     * </ul>
     *
     * <p>Decisions to avoid stripping meaningful words: a dash/colon segment is
     * only removed when it matches a known tag or the channel, so
     * {@code "Dal Tadka - Restaurant Style"} is kept whole; bracketed text is
     * only removed when it is a known tag, so {@code "(No Onion No Garlic)"}
     * stays; a pipe segment containing digits (e.g. {@code | 15 Minute Recipe})
     * or a cooking descriptor (e.g. {@code | Dhaba Style}), or longer than four
     * words, is kept unless it matches the channel or a known tag. Clickbait
     * wording inside the title itself is left alone. A title that is only
     * clutter (e.g. just the channel name) cleans to an empty string.
     */
    static String cleanYouTubeTitle(String title, String channelName) {
        if (title == null) return "";
        String channel = channelName == null ? "" : channelName.trim();
        String cleaned = stripDanglingYouTubeTitleSeparators(title.trim());
        for (int i = 0; i < 10 && !cleaned.isEmpty(); i++) {
            if (isYouTubeTitleSuffixSegment(cleaned, channel)) {
                return "";
            }
            String next = stripOneYouTubeTitleSuffix(cleaned, channel);
            if (next.equals(cleaned)) break;
            cleaned = stripDanglingYouTubeTitleSeparators(next);
        }
        return cleaned;
    }

    private static String stripOneYouTubeTitleSuffix(String title, String channel) {
        Matcher bracket = YOUTUBE_TITLE_BRACKET_TAG.matcher(title);
        if (bracket.matches() && isYouTubeTitleSuffixSegment(bracket.group(2), channel)) {
            return bracket.group(1).trim();
        }

        int pipe = title.lastIndexOf('|');
        if (pipe > 0) {
            String head = title.substring(0, pipe).trim();
            String tail = title.substring(pipe + 1).trim();
            if (!head.isEmpty() && (isYouTubeTitleSuffixSegment(tail, channel)
                    || isShortYouTubePipeAttribution(tail))) {
                return head;
            }
        }

        Matcher segment = YOUTUBE_TITLE_SEPARATOR_SEGMENT.matcher(title);
        if (segment.matches() && !segment.group(1).trim().isEmpty()
                && isYouTubeTitleSuffixSegment(segment.group(2), channel)) {
            return segment.group(1).trim();
        }

        Matcher episode = YOUTUBE_TITLE_BARE_EPISODE.matcher(title);
        if (episode.matches() && !episode.group(1).trim().isEmpty()) {
            return episode.group(1).trim();
        }

        Matcher bareTag = YOUTUBE_TITLE_BARE_TAG.matcher(title);
        if (bareTag.matches() && !bareTag.group(1).trim().isEmpty()) {
            return bareTag.group(1).trim();
        }

        return title;
    }

    private static boolean isYouTubeTitleSuffixSegment(String segment, String channel) {
        String normalized = normalizeYouTubeTitleSegment(segment);
        if (normalized.isEmpty() || normalized.equals("youtube")) {
            return true;
        }
        String normalizedChannel = normalizeYouTubeTitleSegment(channel);
        if (!normalizedChannel.isEmpty()) {
            if (normalized.equals(normalizedChannel)) {
                return true;
            }
            if (normalized.startsWith(normalizedChannel + " ")) {
                String rest = normalized.substring(normalizedChannel.length() + 1);
                if (rest.equals("recipes") || rest.equals("recipe") || rest.equals("kitchen")
                        || rest.equals("cooking") || rest.equals("official")
                        || rest.equals("channel") || rest.equals("food") || rest.equals("foods")) {
                    return true;
                }
            }
        }
        switch (normalized) {
            case "full video":
            case "official video":
            case "full recipe":
            case "full recipe video":
            case "recipe video":
            case "video recipe":
            case "cooking video":
            case "official recipe":
            case "with subtitles":
            case "subtitles":
            case "hd":
            case "full hd":
            case "4k":
                return true;
            default:
                break;
        }
        return YOUTUBE_TITLE_EPISODE_SEGMENT.matcher(normalized).matches()
                || YOUTUBE_TITLE_LANGUAGE_SEGMENT.matcher(normalized).matches();
    }

    private static boolean isShortYouTubePipeAttribution(String tail) {
        String normalized = normalizeYouTubeTitleSegment(tail);
        if (normalized.isEmpty()) return true;
        for (int i = 0; i < normalized.length(); i++) {
            if (Character.isDigit(normalized.charAt(i))) return false;
        }
        String[] words = normalized.split(" ");
        if (words.length > 4) return false;
        for (String word : words) {
            switch (word) {
                case "style":
                case "homemade":
                case "authentic":
                case "traditional":
                case "restaurant":
                case "dhaba":
                case "creamy":
                case "crispy":
                case "spicy":
                case "healthy":
                case "instant":
                    return false;
                default:
                    break;
            }
        }
        return true;
    }

    private static String normalizeYouTubeTitleSegment(String segment) {
        if (segment == null) return "";
        String normalized = segment.trim().toLowerCase(Locale.ROOT)
                .replace("&", " and ")
                .replaceAll("[-\\u2013\\u2014]", " ")
                .replaceAll("[.!,'\"@()\\[\\]]", "")
                .replaceAll("\\s+", " ")
                .trim();
        return normalized;
    }

    private static String stripDanglingYouTubeTitleSeparators(String title) {
        String cleaned = title.trim();
        while (!cleaned.isEmpty() && "-–—|•·:;, ".indexOf(cleaned.charAt(0)) >= 0) {
            cleaned = cleaned.substring(1).trim();
        }
        while (!cleaned.isEmpty()
                && "-–—|•·:;, ".indexOf(cleaned.charAt(cleaned.length() - 1)) >= 0) {
            cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
        }
        return cleaned;
    }

    public static ParsedWebRecipe parseInstagramHtml(String html) {
        ParsedWebRecipe result = new ParsedWebRecipe();
        if (html == null || html.trim().isEmpty()) {
            result.needsManualEntry = true;
            return result;
        }

        String boundedHtml = html.length() > MAX_HTML_LENGTH ? html.substring(0, MAX_HTML_LENGTH) : html;
        String lowerHtml = boundedHtml.toLowerCase(Locale.ROOT);
        result.importBlocked = isBlockedOrLoginWallHtml(lowerHtml);

        String ogTitle = cleanHtmlTextPreservingNewlines(
                extractMetaContent(boundedHtml, lowerHtml, "property", "og:title"));
        String ogDesc = cleanHtmlTextPreservingNewlines(
                extractMetaContent(boundedHtml, lowerHtml, "property", "og:description"));
        if (ogDesc.isEmpty()) {
            ogDesc = cleanHtmlTextPreservingNewlines(
                    extractMetaContent(boundedHtml, lowerHtml, "name", "description"));
        }
        ogDesc = unescapeLiteralNewlines(ogDesc);
        ogTitle = unescapeLiteralNewlines(ogTitle);
        String ogImage = extractMetaContent(boundedHtml, lowerHtml, "property", "og:image");
        if (!ogImage.isEmpty()) {
            result.thumbnailUrl = cleanHtmlText(ogImage);
        }

        // Common Instagram og:title / og:description header formats:
        // "Chef Name on Instagram: \"Recipe caption...\""
        // "12K likes, 50 comments - username on Month Day, Year: \"Recipe caption...\""
        String captionSource = !ogDesc.isEmpty() ? ogDesc : ogTitle;
        String extractedCaption = captionSource;

        int colonQuote = captionSource.indexOf(": \"");
        if (colonQuote > 0 && colonQuote < 180) {
            String header = captionSource.substring(0, colonQuote).trim();
            extractedCaption = captionSource.substring(colonQuote + 3);
            if (extractedCaption.endsWith("\"")) {
                extractedCaption = extractedCaption.substring(0, extractedCaption.length() - 1);
            }
            String chefCandidate = extractInstagramAuthorFromHeader(header);
            if (!chefCandidate.isEmpty()) {
                result.chef = chefCandidate;
            }
        } else if (!ogTitle.isEmpty()) {
            String titleChef = extractInstagramAuthorFromHeader(ogTitle);
            if (!titleChef.isEmpty()) {
                result.chef = titleChef;
                if (ogDesc.isEmpty()) {
                    extractedCaption = "";
                }
            }
        }

        // Fallback for /embed/captioned/ HTML pages when login wall omits OpenGraph tags
        if (result.chef.isEmpty()) {
            String embedAuthor = extractInstagramEmbedUsernameText(boundedHtml, lowerHtml);
            if (embedAuthor.isEmpty()) {
                embedAuthor = extractJsonStringProperty(boundedHtml, "\"full_name\"");
            }
            if (embedAuthor.isEmpty()) {
                embedAuthor = extractJsonStringProperty(boundedHtml, "\"username\"");
            }
            if (!embedAuthor.isEmpty()) {
                result.chef = cleanHtmlText(embedAuthor);
            }
        }

        String embedCaption = "";
        int captionClassIdx = lowerHtml.indexOf("class=\"caption\"");
        if (captionClassIdx < 0) {
            captionClassIdx = lowerHtml.indexOf("class='caption'");
        }
        if (captionClassIdx >= 0) {
            embedCaption = extractInstagramEmbedCaption(boundedHtml, lowerHtml, captionClassIdx, result.chef);
        }
        if ((extractedCaption.isEmpty() || isInstagramLoginNoise(extractedCaption)) && !embedCaption.isEmpty()) {
            extractedCaption = embedCaption;
        }

        if (result.thumbnailUrl.isEmpty()) {
            String embedImg = extractInstagramEmbedImage(boundedHtml, lowerHtml);
            if (!embedImg.isEmpty()) {
                result.thumbnailUrl = embedImg;
            }
        }

        if (!extractedCaption.isEmpty() && !isInstagramLoginNoise(extractedCaption)) {
            String cleanedCaption = cleanInstagramCaption(extractedCaption);
            extractRecipeFromVideoDescription(cleanedCaption, result);
            String firstLine = cleanImportedTitle(firstMeaningfulLine(cleanedCaption));
            if (!firstLine.isEmpty() && !isInstagramLoginNoise(firstLine)) {
                result.name = cleanInstagramTitle(firstLine);
            }
        }

        if (result.name.isEmpty() && !ogTitle.isEmpty() && !isInstagramLoginNoise(ogTitle)
                && extractInstagramAuthorFromHeader(ogTitle).isEmpty()) {
            String fallbackTitle = cleanImportedTitle(stripSuffixIgnoreCase(cleanHtmlText(ogTitle), " on Instagram"));
            if (!fallbackTitle.isEmpty() && !isInstagramLoginNoise(fallbackTitle)
                    && !fallbackTitle.equalsIgnoreCase(result.chef)) {
                result.name = cleanInstagramTitle(fallbackTitle);
            }
        }

        sanitizeNoiseFields(result);
        if (!result.name.isEmpty()) result.importBlocked = false;
        result.needsManualEntry = result.name.isEmpty();
        if (result.category.isEmpty() && (!result.name.isEmpty() || !result.notes.isEmpty())) {
            // Hashtags are removed from the imported text, but words such as
            // "breakfast" or "dessert" in them are still useful category hints.
            result.category = mapWebCategoryToAppCategory(
                    result.name + " " + result.notes + " " + extractHashtagWords(extractedCaption));
        }
        return result;
    }

    // Section modes used by extractRecipeFromVideoDescription.
    private static final int MODE_GENERAL = 0;
    private static final int MODE_INGREDIENTS = 1;
    private static final int MODE_INSTRUCTIONS = 2;
    private static final int MODE_NOTES = 3;
    private static final int MODE_CHAPTERS = 4;

    private static final Set<String> INGREDIENT_HEADERS = new HashSet<>(Arrays.asList(
            "ingredient", "ingredients", "ingredient list", "ingredients list",
            "ingredients needed", "ingredients required", "what you need",
            "you will need", "you ll need", "shopping list",
            "सामग्री", "आवश्यक सामग्री", "ज़रूरी सामग्री", "जरूरी सामग्री",
            "सामग्री सूची", "लगने वाली सामग्री", "आवश्यक चीजें", "आवश्यक चीज़ें",
            "samagri", "aavashyak samagri", "avashyak samagri", "zaruri samagri",
            "zaroori samagri", "samagri list", "lagne wali samagri",
            "kya kya chahiye", "kya chahiye", "chahiye hoga",
            "aavashyak cheezein", "zaruri cheezein", "zaroori cheezein"
    ));

    private static final Set<String> INSTRUCTION_HEADERS = new HashSet<>(Arrays.asList(
            "instruction", "instructions", "method", "directions", "direction",
            "steps", "step by step", "preparation", "how to make", "how to prepare",
            "procedure", "cooking instructions", "recipe steps", "cooking method",
            "method of preparation", "lets cook", "let s cook",
            "विधि", "बनाने की विधि", "तैयारी", "बनाने का तरीका", "कैसे बनाएं",
            "कैसे बनायें", "पकाने की विधि", "रेसिपी विधि", "बनाने की प्रक्रिया",
            "vidhi", "banane ki vidhi", "banane ka tarika", "banane ka tareeka",
            "kaise banaye", "kaise banayein", "kaise banayen", "tarika", "tareeka",
            "tayari", "taiyari", "pakane ki vidhi", "recipe banane ki vidhi",
            "banane ke steps", "banane ki process"
    ));

    private static final Set<String> NOTES_HEADERS = new HashSet<>(Arrays.asList(
            "note", "notes", "tip", "tips", "pro tip", "pro tips", "chef tip",
            "serving suggestion", "serving suggestions",
            "नोट्स", "टिप्स", "सुझाव", "परोसने का सुझाव",
            "sujhav", "parosne ka sujhav", "khaas baat", "खास बात"
    ));

    private static final Set<String> CHAPTER_HEADERS = new HashSet<>(Arrays.asList(
            "chapter", "chapters", "timestamp", "timestamps", "timeline",
            "अध्याय", "चैप्टर", "समय सूची"
    ));

    private static final Set<String> QUANTITY_WORDS = new HashSet<>(Arrays.asList(
            "a", "an", "half", "quarter", "one", "two", "three", "four", "five",
            "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
            "ek", "do", "teen", "tin", "chaar", "char", "paanch", "panch",
            "chhe", "chhah", "saat", "aath", "nau", "das",
            "aadha", "adha", "aadhi", "adhi", "paav", "pav",
            "एक", "दो", "तीन", "चार", "पांच", "पाँच", "छह", "सात", "आठ", "नौ",
            "दस", "आधा", "आधी", "पाव"
    ));

    private static final Set<String> QUANTITY_UNITS = new HashSet<>(Arrays.asList(
            "cup", "cups", "tbsp", "tbs", "tsp", "teaspoon", "teaspoons",
            "tablespoon", "tablespoons", "gram", "grams", "g", "gm", "gms",
            "kg", "kilogram", "kilograms", "ml", "millilitre", "millilitres",
            "milliliter", "milliliters", "l", "litre", "litres", "liter", "liters",
            "pinch", "pinches", "handful", "piece", "pieces", "slice", "slices",
            "clove", "cloves", "inch", "inches", "cm", "mm", "packet", "packets",
            "pack", "can", "cans", "bunch", "bunches", "sprig", "sprigs",
            "stick", "sticks", "bowl", "bowls", "glass", "glasses", "katori",
            "chamach", "chammach", "bada", "bade", "chhota", "chhote", "chota",
            "कप", "चम्मच", "बड़ा", "बड़े", "छोटा", "छोटे", "ग्राम", "किलो",
            "मिली", "लीटर", "चुटकी", "कटोरी", "गिलास", "टुकड़ा", "टुकड़े",
            "दाना", "दाने"
    ));

    private static final Set<String> NOT_INGREDIENT_AFTER_QUANTITY = new HashSet<>(Arrays.asList(
            "minute", "minutes", "min", "mins", "second", "seconds", "sec", "secs",
            "hour", "hours", "hr", "hrs", "serving", "servings", "people",
            "person", "persons", "calorie", "calories", "kcal", "degree", "degrees",
            "way", "ways", "tip", "tips", "reason", "reasons", "step", "steps",
            "time", "times", "day", "days", "week", "weeks", "year", "years",
            "मिनट", "सेकंड", "घंटा", "घंटे", "लोग", "सर्विंग"
    ));

    private static final Set<String> COOKING_VERBS = new HashSet<>(Arrays.asList(
            "add", "bake", "beat", "blend", "boil", "bring", "brush", "chop",
            "coat", "cook", "cover", "crush", "cut", "drain", "drizzle", "flip",
            "fold", "fry", "garnish", "grate", "grease", "grill", "grind", "heat",
            "knead", "layer", "let", "lower", "marinate", "mash", "melt", "mix",
            "peel", "place", "pour", "preheat", "press", "reduce", "remove",
            "rest", "rinse", "roast", "roll", "saute", "sauté", "season", "serve",
            "set", "shape", "simmer", "slice", "soak", "spread", "sprinkle",
            "seal", "steam", "stir", "strain", "stuff", "temper", "toast", "toss",
            "assemble", "close", "divide", "dust", "fill", "flatten", "repeat",
            "reserve", "return", "scatter", "squeeze", "wrap",
            "transfer", "turn", "uncover", "warm", "wash", "whisk",
            "dalein", "daalein", "dalen", "daalen", "milayein", "milayen",
            "pakayein", "pakayen", "bhunein", "bhunen", "ubalein", "ubalen",
            "kaatein", "katein", "gholein", "gholen", "lagayein", "lagayen",
            "rakhein", "rakhen", "dhakein", "dhaken", "chalayein", "chalayen",
            "parosein", "parosen", "sajayein", "sajayen", "nikalein", "nikalen",
            "chhanein", "chhanen", "karein", "karen", "kijiye", "gundhein", "belain", "belein", "sekain", "sekein",
            "डालें", "डालिए", "मिलाएं", "मिलाएँ", "मिलाइए", "पकाएं", "पकाएँ",
            "भूनें", "उबालें", "काटें", "घोलें", "लगाएं", "लगाएँ", "रखें", "ढकें",
            "चलाएं", "चलाएँ", "परोसें", "सजाएं", "सजाएँ", "निकालें", "छानें",
            "गूंथें", "बेलें", "सेंकें", "गरम", "तड़का", "करें", "कीजिए", "करिए"
    ));

    // Hindi/Hinglish imperative verbs, which end the clause rather than
    // starting it. Kept separate so English nouns that double as verbs
    // ("coriander for garnish") are not read as steps.
    private static final Set<String> VERB_FINAL_WORDS = new HashSet<>(Arrays.asList(
            "dalein", "daalein", "dalen", "daalen", "milayein", "milayen",
            "pakayein", "pakayen", "bhunein", "bhunen", "ubalein", "ubalen",
            "kaatein", "katein", "gholein", "gholen", "lagayein", "lagayen",
            "rakhein", "rakhen", "dhakein", "dhaken", "chalayein", "chalayen",
            "parosein", "parosen", "sajayein", "sajayen", "nikalein", "nikalen",
            "chhanein", "chhanen", "karein", "karen", "kijiye",
            "gundhein", "belain", "belein", "sekain", "sekein",
            "डालें", "डालिए", "मिलाएं", "मिलाएँ", "मिलाइए", "पकाएं", "पकाएँ",
            "भूनें", "उबालें", "काटें", "घोलें", "लगाएं", "लगाएँ", "रखें", "ढकें",
            "चलाएं", "चलाएँ", "परोसें", "सजाएं", "सजाएँ", "निकालें", "छानें",
            "गूंथें", "बेलें", "सेंकें", "करें", "कीजिए", "करिए"
    ));

    private static final Set<String> CHAPTER_ACTION_WORDS = new HashSet<>(Arrays.asList(
            "making", "preparing", "preparation", "frying", "cooking", "baking",
            "mixing", "kneading", "rolling", "tempering", "garnishing", "serving",
            "assembling", "assembly", "heating", "boiling", "chopping",
            "marinating", "soaking", "grinding", "shaping", "steaming",
            "roasting", "grilling", "sauteing", "sautéing", "plating",
            "बनाना", "तैयारी", "तड़का", "परोसना", "banana", "tayari", "tadka", "parosna"
    ));

    private static final Set<String> INGREDIENT_DESCRIPTORS = new HashSet<>(Arrays.asList(
            "finely", "roughly", "thinly", "freshly", "coarsely", "chopped",
            "diced", "sliced", "grated", "minced", "crushed", "washed", "soaked",
            "drained", "peeled", "boiled", "roasted", "ground", "optional",
            "divided", "softened", "melted", "beaten", "sifted", "deveined",
            "trimmed", "halved", "quartered", "cubed", "shredded", "crumbled",
            "rinsed", "patted", "plus", "with", "approx", "approximately",
            "बारीक", "कटा", "कटी", "कसे", "पिसा", "पिसी", "उबला", "उबली",
            "barik", "kata", "kati", "pisa", "pisi", "ubla", "ubli"
    ));

    private static final Set<String> SUBSECTION_WORDS = new HashSet<>(Arrays.asList(
            "dough", "batter", "filling", "sauce", "tempering", "tadka", "topping",
            "garnish", "marinade", "masala", "gravy", "frosting", "icing",
            "syrup", "stuffing", "coating", "salad", "raita", "chutney", "chatni",
            "serving", "assembly", "plating", "base", "crust", "glaze", "dip",
            "आटा", "घोल", "भरावन", "तड़का", "सॉस", "चटनी", "गार्निश", "मैरिनेड",
            "मसाला", "aata", "atta", "ghol", "bharawan"
    ));

    private static class HeaderMatch {
        int mode;
        String inline = "";
    }

    private static class SubsectionMatch {
        String title = "";
        String inline = "";
        boolean qualified;
    }

    /** Clears login/consent/private-wall text so it is never saved as recipe data. */
    public static void sanitizeNoiseFields(ParsedWebRecipe result) {
        if (result == null) return;
        if (isNoiseTitle(result.name)) result.name = "";
        if (isNoiseTitle(result.chef)) result.chef = "";
        if (isNoiseTitle(result.notes)) result.notes = "";
    }

    /** Titles/headers that are platform walls, not recipe or author names. */
    public static boolean isNoiseTitle(String text) {
        if (text == null) return true;
        String lower = text.trim().toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) return true;
        return lower.equals("instagram") || lower.equals("youtube")
                || lower.equals("login") || lower.equals("log in") || lower.equals("sign in")
                || lower.startsWith("login ") || lower.startsWith("login \u2022")
                || lower.startsWith("log in ") || lower.startsWith("log in \u2022")
                || lower.startsWith("sign in ") || lower.startsWith("sign in \u2022")
                || lower.startsWith("create an account")
                || lower.startsWith("before you continue")
                || lower.contains("log in to instagram")
                || lower.contains("login to instagram")
                || lower.contains("please log in")
                || lower.contains("log in to continue")
                || lower.contains("login required")
                || lower.contains("sign in to confirm")
                || lower.equals("private video") || lower.startsWith("private video ")
                || lower.equals("video unavailable") || lower.startsWith("video unavailable")
                || lower.contains("this video is private")
                || lower.contains("this account is private")
                || lower.contains("page isn't available")
                || lower.contains("page isn\u2019t available")
                || lower.contains("sorry, this page")
                || lower.equals("consent") || lower.startsWith("consent \u2022")
                || lower.contains("unusual traffic")
                || lower.contains("are you a robot");
    }

    /**
     * Strong wall markers only: ordinary YouTube/Instagram pages also contain
     * generic "sign in"/"log in" links, so those alone must not flag a page.
     * Input is expected to be lower-cased HTML (or a short error body).
     */
    public static boolean isBlockedOrLoginWallHtml(String lowerHtml) {
        if (lowerHtml == null || lowerHtml.isEmpty()) return false;
        return lowerHtml.contains("login \u2022 instagram")
                || lowerHtml.contains("log in to instagram")
                || lowerHtml.contains("create an account or log in")
                || lowerHtml.contains("accounts/login")
                || lowerHtml.contains("this account is private")
                || lowerHtml.contains("sorry, this page isn't available")
                || lowerHtml.contains("consent.youtube.com")
                || lowerHtml.contains("consent.google.com")
                || lowerHtml.contains("before you continue to youtube")
                || lowerHtml.contains("sign in to confirm your age")
                || lowerHtml.contains("sign in to confirm you")
                || lowerHtml.contains("this video is private")
                || lowerHtml.contains("private video")
                || lowerHtml.contains("video unavailable")
                || lowerHtml.contains("this video is unavailable")
                || lowerHtml.contains("unusual traffic")
                || lowerHtml.contains("please log in to continue")
                || lowerHtml.contains("login required");
    }

    /**
     * Parses structured recipe sections from a YouTube video description or
     * Instagram Reel caption in linear time. Handles English, Hindi and
     * Hinglish headers, inline comma/semicolon lists, sub-section headers
     * ("For the dough:", "तड़के के लिए:"), timestamp/chapter lines, and
     * quantity-first ingredient lists with no header at all. Text that does
     * not parse as an ingredient or a step is preserved in notes instead of
     * being dropped (social promo lines excepted).
     */
    public static void extractRecipeFromVideoDescription(String description, ParsedWebRecipe result) {
        if (description == null || description.trim().isEmpty() || result == null) {
            return;
        }
        String normalized = description.replace("\r\n", "\n").replace('\r', '\n');
        normalized = splitInlineSectionHeaders(normalized);
        String[] lines = normalized.split("\n");

        StringBuilder ingredientsSb = new StringBuilder();
        StringBuilder instructionsSb = new StringBuilder();
        StringBuilder notesSb = new StringBuilder();
        int mode = MODE_GENERAL;
        int[] stepCounter = {1};

        for (int i = 0; i < lines.length; i++) {
            String rawLine = lines[i].trim();
            if (rawLine.isEmpty()) continue;

            if (result.servings == 0) {
                int parsedServings = extractServingsHint(rawLine);
                if (parsedServings > 0) result.servings = parsedServings;
            }
            extractTimeHints(rawLine, result);

            boolean[] hadTimestamp = {false};
            String[] timeMark = {""};
            String line = stripTimestamps(rawLine, hadTimestamp, timeMark).trim();
            if (line.isEmpty() || isSocialPromoLine(line)) continue;
            if (mode != MODE_INSTRUCTIONS && isMetadataOnlyLine(line)) continue;

            HeaderMatch header = parseSectionHeader(line);
            if (header != null) {
                mode = header.mode;
                if (!header.inline.isEmpty()) {
                    if (mode == MODE_CHAPTERS) {
                        mode = processChapterTitle(header.inline, timeMark[0], ingredientsSb,
                                instructionsSb, notesSb, stepCounter);
                    } else {
                        processInlineForMode(mode, header.inline, ingredientsSb,
                                instructionsSb, notesSb, stepCounter);
                    }
                }
                continue;
            }

            if (isStopSectionHeader(line)) {
                mode = MODE_GENERAL;
                appendLine(notesSb, line);
                continue;
            }

            SubsectionMatch subsection = parseSubsection(line, mode);
            if (subsection != null && subsection.qualified) {
                mode = applySubsection(subsection, mode, lines, i, ingredientsSb,
                        instructionsSb, notesSb, stepCounter);
                continue;
            }
            // "Salt: 1 tsp" is an ingredient, not a sub-section.
            if (mode != MODE_INSTRUCTIONS && isIngredientWithQuantityAfterColon(line)) {
                mode = MODE_INGREDIENTS;
                appendIngredients(ingredientsSb, line);
                continue;
            }
            if (subsection != null) {
                mode = applySubsection(subsection, mode, lines, i, ingredientsSb,
                        instructionsSb, notesSb, stepCounter);
                continue;
            }

            if (hadTimestamp[0] || mode == MODE_CHAPTERS) {
                mode = processChapterTitle(line, timeMark[0], ingredientsSb, instructionsSb,
                        notesSb, stepCounter);
                continue;
            }

            if (mode == MODE_INGREDIENTS) {
                if (isNumberedStep(line) || isImperativeStep(line)) {
                    mode = MODE_INSTRUCTIONS;
                    appendInstructionSteps(instructionsSb, stepCounter, line);
                } else if (!isQuantityFirst(line) && !isBulletLine(line)
                        && wordCount(line) > 9 && line.endsWith(".")) {
                    mode = MODE_GENERAL;
                    appendLine(notesSb, line);
                } else {
                    appendIngredients(ingredientsSb, line);
                }
            } else if (mode == MODE_INSTRUCTIONS) {
                if (isProseNoteLine(line)) {
                    mode = MODE_GENERAL;
                    appendLine(notesSb, line);
                } else {
                    appendInstructionSteps(instructionsSb, stepCounter, line);
                }
            } else if (mode == MODE_NOTES) {
                appendLine(notesSb, line);
            } else if (isQuantityFirst(line) || isBulletIngredient(line)
                    || isIngredientPhrase(line)) {
                mode = MODE_INGREDIENTS;
                appendIngredients(ingredientsSb, line);
            } else if (isNumberedStep(line) || isImperativeStep(line)) {
                mode = MODE_INSTRUCTIONS;
                appendInstructionSteps(instructionsSb, stepCounter, line);
            } else {
                appendLine(notesSb, line);
            }
        }
        mergeExtracted(result, ingredientsSb.toString(), instructionsSb.toString(), notesSb);
    }

    private static void mergeExtracted(ParsedWebRecipe result, String ingredients,
                                       String instructions, StringBuilder notesSb) {
        if (!ingredients.isEmpty()) {
            if (result.ingredients.isEmpty()) {
                result.ingredients = ingredients;
            } else if (!result.ingredients.contains(ingredients)) {
                appendLine(notesSb, "Ingredients:\n" + ingredients);
            }
        }
        if (!instructions.isEmpty()) {
            if (result.instructions.isEmpty()) {
                result.instructions = instructions;
            } else if (!result.instructions.contains(instructions)) {
                appendLine(notesSb, "Instructions:\n" + instructions);
            }
        }
        if (notesSb.length() > 0) {
            String notes = notesSb.toString();
            if (result.notes.isEmpty()) {
                result.notes = notes;
            } else if (!result.notes.contains(notes)) {
                result.notes = result.notes + "\n" + notes;
            }
        }
        result.hasRichDetails = !result.ingredients.isEmpty()
                || !result.instructions.isEmpty()
                || result.prepTimeMinutes > 0
                || result.cookTimeMinutes > 0;
    }

    private static void processInlineForMode(int mode, String inline,
                                             StringBuilder ingredientsSb,
                                             StringBuilder instructionsSb,
                                             StringBuilder notesSb, int[] stepCounter) {
        if (mode == MODE_INGREDIENTS) {
            appendIngredients(ingredientsSb, inline);
        } else if (mode == MODE_INSTRUCTIONS) {
            appendInstructionSteps(instructionsSb, stepCounter, inline);
        } else {
            appendLine(notesSb, inline);
        }
    }

    private static int applySubsection(SubsectionMatch subsection, int currentMode,
                                       String[] lines, int index,
                                       StringBuilder ingredientsSb,
                                       StringBuilder instructionsSb,
                                       StringBuilder notesSb, int[] stepCounter) {
        int target = subsectionTargetMode(subsection, currentMode, lines, index);
        if (target == MODE_INGREDIENTS) {
            appendLine(ingredientsSb, subsection.title);
            if (!subsection.inline.isEmpty()) appendIngredients(ingredientsSb, subsection.inline);
            return MODE_INGREDIENTS;
        }
        if (target == MODE_INSTRUCTIONS) {
            appendLine(instructionsSb, subsection.title);
            if (!subsection.inline.isEmpty()) {
                appendInstructionSteps(instructionsSb, stepCounter, subsection.inline);
            }
            return MODE_INSTRUCTIONS;
        }
        appendLine(notesSb, subsection.inline.isEmpty()
                ? subsection.title : subsection.title + " " + subsection.inline);
        return MODE_GENERAL;
    }

    private static int subsectionTargetMode(SubsectionMatch subsection, int currentMode,
                                            String[] lines, int index) {
        if (!subsection.inline.isEmpty()) {
            if (isQuantityFirst(subsection.inline)) return MODE_INGREDIENTS;
            if (isNumberedStep(subsection.inline) || isImperativeStep(subsection.inline)) {
                return MODE_INSTRUCTIONS;
            }
        }
        if (currentMode == MODE_INGREDIENTS || currentMode == MODE_INSTRUCTIONS) {
            return currentMode;
        }
        String next = nextMeaningfulLine(lines, index);
        if (!next.isEmpty()) {
            if (isQuantityFirst(next) || isBulletIngredient(next)) return MODE_INGREDIENTS;
            if (isNumberedStep(next) || isImperativeStep(next)) return MODE_INSTRUCTIONS;
        }
        String titleKey = normalizeHeaderKey(subsection.title);
        if (titleKey.contains("serving") || titleKey.contains("assembly")
                || titleKey.contains("plating") || titleKey.contains("परोस")) {
            return MODE_INSTRUCTIONS;
        }
        if (hasSubsectionWord(titleKey) || titleKey.startsWith("for ")
                || titleKey.endsWith("ke liye") || titleKey.endsWith("के लिए")) {
            return MODE_INGREDIENTS;
        }
        return MODE_GENERAL;
    }

    private static String nextMeaningfulLine(String[] lines, int index) {
        for (int i = index + 1; i < lines.length; i++) {
            String candidate = lines[i].trim();
            if (candidate.isEmpty()) continue;
            boolean[] ignored = {false};
            candidate = stripTimestamps(candidate, ignored).trim();
            if (candidate.isEmpty() || isSocialPromoLine(candidate)) continue;
            if (parseSectionHeader(candidate) != null) return "";
            if (parseSubsection(candidate, MODE_GENERAL) != null) continue;
            return candidate;
        }
        return "";
    }

    /**
     * Handles one timestamp/chapter line with the timestamp already stripped.
     * Chapter titles that name a cooking action become steps, quantity-first
     * titles become ingredients, section titles switch mode, and anything
     * else (Intro, Taste test, ...) is preserved in notes.
     */
    private static int processChapterTitle(String title, String timeMark,
                                           StringBuilder ingredientsSb,
                                           StringBuilder instructionsSb,
                                           StringBuilder notesSb, int[] stepCounter) {
        HeaderMatch header = parseSectionHeader(title);
        if (header != null) {
            if (!header.inline.isEmpty()) {
                processInlineForMode(header.mode, header.inline, ingredientsSb,
                        instructionsSb, notesSb, stepCounter);
            }
            return header.mode;
        }
        String key = normalizeHeaderKey(title);
        if (key.contains("ingredient") || key.contains("samagri")
                || key.contains("सामग्री")) {
            return MODE_INGREDIENTS;
        }
        if (key.equals("method") || key.equals("instructions") || key.equals("vidhi")
                || key.contains("banane ki vidhi") || key.contains("बनाने की विधि")) {
            return MODE_INSTRUCTIONS;
        }
        if (isQuantityFirst(title)) {
            appendIngredients(ingredientsSb, title);
            return MODE_INGREDIENTS;
        }
        if (isNumberedStep(title) || isImperativeStep(title) || hasChapterActionWord(key)) {
            appendInstructionSteps(instructionsSb, stepCounter, title, timeMark);
            return MODE_INSTRUCTIONS;
        }
        appendLine(notesSb, timeMark.isEmpty() ? title : "[" + timeMark + "] " + title);
        return MODE_CHAPTERS;
    }

    private static boolean hasChapterActionWord(String key) {
        for (String word : key.split(" ")) {
            if (CHAPTER_ACTION_WORDS.contains(word)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Header recognition
    // ------------------------------------------------------------------

    private static HeaderMatch parseSectionHeader(String line) {
        String cleaned = stripDecorations(line);
        if (cleaned.isEmpty()) return null;
        int mode = headerModeForKey(normalizeHeaderKey(cleaned));
        if (mode >= 0) {
            HeaderMatch match = new HeaderMatch();
            match.mode = mode;
            return match;
        }
        int colon = cleaned.indexOf(':');
        if (colon > 0) {
            mode = headerModeForKey(normalizeHeaderKey(cleaned.substring(0, colon)));
            if (mode >= 0) {
                HeaderMatch match = new HeaderMatch();
                match.mode = mode;
                match.inline = cleaned.substring(colon + 1).trim();
                return match;
            }
        }
        int dash = indexOfDashSeparator(cleaned);
        if (dash > 0) {
            mode = headerModeForKey(normalizeHeaderKey(cleaned.substring(0, dash)));
            if (mode >= 0) {
                HeaderMatch match = new HeaderMatch();
                match.mode = mode;
                match.inline = cleaned.substring(dash + 3).trim();
                return match;
            }
        }
        String lower = cleaned.toLowerCase(Locale.ROOT);
        HeaderMatch phraseMatch = matchHeaderPhrase(lower, cleaned, INGREDIENT_HEADERS,
                MODE_INGREDIENTS);
        if (phraseMatch != null && isQuantityFirst(phraseMatch.inline)) return phraseMatch;
        phraseMatch = matchHeaderPhrase(lower, cleaned, INSTRUCTION_HEADERS,
                MODE_INSTRUCTIONS);
        if (phraseMatch != null && (isNumberedStep(phraseMatch.inline)
                || isImperativeStep(phraseMatch.inline))) {
            return phraseMatch;
        }
        return null;
    }

    private static HeaderMatch matchHeaderPhrase(String lower, String cleaned,
                                                 Set<String> headers, int mode) {
        String best = null;
        for (String header : headers) {
            if (lower.startsWith(header + " ")
                    && (best == null || header.length() > best.length())) {
                best = header;
            }
        }
        if (best == null || best.length() >= cleaned.length()) return null;
        String inline = stripLeadingSeparators(cleaned.substring(best.length()).trim());
        if (inline.isEmpty()) return null;
        HeaderMatch match = new HeaderMatch();
        match.mode = mode;
        match.inline = inline;
        return match;
    }

    private static int headerModeForKey(String key) {
        if (key.isEmpty()) return -1;
        if (INGREDIENT_HEADERS.contains(key)) return MODE_INGREDIENTS;
        if (INSTRUCTION_HEADERS.contains(key)) return MODE_INSTRUCTIONS;
        if (NOTES_HEADERS.contains(key)) return MODE_NOTES;
        if (CHAPTER_HEADERS.contains(key)) return MODE_CHAPTERS;
        return -1;
    }

    private static boolean isStopSectionHeader(String line) {
        String key = normalizeHeaderKey(line);
        return key.startsWith("disclaimer") || key.startsWith("business inquir")
                || key.startsWith("music") || key.startsWith("camera")
                || key.startsWith("gear") || key.startsWith("credits")
                || key.startsWith("copyright") || key.startsWith("contact")
                || key.startsWith("social media");
    }

    private static boolean isSocialPromoLine(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("www.") || lower.startsWith("#")
                || lower.contains("subscribe") || lower.contains("follow us")
                || lower.contains("follow me") || lower.contains("link in bio")
                || lower.startsWith("like and share") || lower.startsWith("like, share")
                || lower.contains("turn on notifications") || lower.contains("hit the bell");
    }

    private static boolean isMetadataOnlyLine(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        if (wordCount(line) > 7 || !containsDigit(line)) return false;
        return lower.startsWith("serves") || lower.startsWith("servings")
                || lower.startsWith("prep time") || lower.startsWith("cook time")
                || lower.startsWith("cooking time") || lower.startsWith("total time")
                || lower.startsWith("prep:") || lower.startsWith("cook:")
                || lower.startsWith("calories:") || lower.startsWith("calories ");
    }

    /**
     * Splits a section header that appears mid-line, as in single-line
     * captions: "... Ingredients: flour, salt Method: mix well".
     */
    private static String splitInlineSectionHeaders(String text) {
        String[] phrases = {
                "aavashyak samagri", "banane ki vidhi", "banane ka tarika",
                "kaise banayein", "ingredients", "ingredient list", "instructions",
                "method", "steps", "samagri", "timestamps", "chapters",
                "आवश्यक सामग्री", "बनाने की विधि", "सामग्री", "विधि"
        };
        String result = text;
        for (String phrase : phrases) {
            int searchFrom = 0;
            while (true) {
                String lower = result.toLowerCase(Locale.ROOT);
                int idx = lower.indexOf(phrase, searchFrom);
                if (idx < 0) break;
                searchFrom = idx + phrase.length();
                if (idx == 0 || result.charAt(idx - 1) != ' ') continue;
                int after = idx + phrase.length();
                if (after >= result.length()
                        || (result.charAt(after) != ':' && result.charAt(after) != '-')) {
                    continue;
                }
                String before = lower.substring(Math.max(0, idx - 12), idx).trim();
                if (before.endsWith("wet") || before.endsWith("dry")
                        || before.endsWith("for the") || before.endsWith("for")) {
                    continue;
                }
                int lineStart = lower.lastIndexOf('\n', idx - 1) + 1;
                String linePrefix = lower.substring(lineStart, idx).trim();
                if (!linePrefix.isEmpty()
                        && headerModeForKey(normalizeHeaderKey(
                                linePrefix + " " + phrase)) >= 0) {
                    continue;
                }
                result = result.substring(0, idx) + "\n" + result.substring(idx);
                searchFrom = idx + 1 + phrase.length();
            }
        }
        return result;
    }

    // ------------------------------------------------------------------
    // Sub-section headers
    // ------------------------------------------------------------------

    private static SubsectionMatch parseSubsection(String line, int mode) {
        String cleaned = stripDecorations(line);
        if (cleaned.isEmpty() || isQuantityFirst(cleaned) || isNumberedStep(cleaned)) {
            return null;
        }
        String title;
        String inline = "";
        boolean explicit;
        int colon = cleaned.indexOf(':');
        int dash = indexOfDashSeparator(cleaned);
        if (colon > 0) {
            title = cleaned.substring(0, colon).trim();
            inline = cleaned.substring(colon + 1).trim();
            explicit = true;
        } else if (dash > 0) {
            title = cleaned.substring(0, dash).trim();
            inline = cleaned.substring(dash + 3).trim();
            explicit = true;
        } else {
            title = cleaned;
            String trimmed = line.trim();
            explicit = trimmed.startsWith("[") || trimmed.startsWith("**")
                    || isAllCapsTitle(cleaned);
        }
        if (!explicit) return null;
        if (title.isEmpty() || title.length() > 48 || wordCount(title) > 6
                || title.contains(".") || containsDigit(title)) {
            return null;
        }
        String key = normalizeHeaderKey(title);
        if (key.isEmpty() || headerModeForKey(key) >= 0) return null;
        boolean qualified = key.startsWith("for ") || key.equals("for")
                || key.endsWith("ke liye") || key.endsWith("के लिए")
                || hasSubsectionWord(key)
                || key.contains("ingredients") || key.contains("samagri")
                || key.contains("सामग्री");
        boolean generic = (mode == MODE_INGREDIENTS || mode == MODE_INSTRUCTIONS)
                && inline.isEmpty() && !isImperativeStep(title);
        if (!qualified && !generic) return null;
        SubsectionMatch match = new SubsectionMatch();
        match.title = stripDecorations(title) + ":";
        match.inline = inline;
        match.qualified = qualified;
        return match;
    }

    private static boolean hasSubsectionWord(String key) {
        for (String word : key.split(" ")) {
            if (SUBSECTION_WORDS.contains(word)) return true;
        }
        return false;
    }

    private static boolean isAllCapsTitle(String text) {
        boolean hasUpperCase = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isUpperCase(c)) {
                hasUpperCase = true;
            } else if (Character.isLowerCase(c)) {
                return false;
            }
        }
        // Scripts without case (e.g. Devanagari) never count as all-caps.
        return hasUpperCase && wordCount(text) <= 6;
    }

    private static boolean isIngredientWithQuantityAfterColon(String line) {
        int colon = line.indexOf(':');
        if (colon <= 0) return false;
        String prefix = line.substring(0, colon).trim();
        String rest = line.substring(colon + 1).trim();
        return wordCount(prefix) <= 4 && !containsDigit(prefix) && isQuantityFirst(rest);
    }

    // ------------------------------------------------------------------
    // Ingredients
    // ------------------------------------------------------------------

    private static void appendIngredients(StringBuilder sb, String text) {
        if (text == null) return;
        for (String chunk : splitOutsideParens(text, ";•|")) {
            for (String piece : splitOnDashBeforeQuantity(chunk)) {
                appendIngredientChunk(sb, piece);
            }
        }
    }

    private static void appendIngredientChunk(StringBuilder sb, String chunk) {
        List<String> items = new ArrayList<>();
        for (String rawSegment : splitOutsideParens(chunk, ",")) {
            String segment = stripConjunctionPrefix(cleanBulletPrefix(rawSegment));
            if (segment.isEmpty()) continue;
            if (items.isEmpty() || startsNewIngredient(segment)) {
                items.add(segment);
            } else {
                int last = items.size() - 1;
                items.set(last, items.get(last) + ", " + segment);
            }
        }
        // "flour, salt and turmeric" -> the final "and" joins two list items.
        if (items.size() > 1) {
            List<String> andParts = splitOnConjunction(items.get(items.size() - 1));
            if (andParts.size() == 2) {
                items.remove(items.size() - 1);
                items.addAll(andParts);
            }
        }
        for (String item : items) {
            String cleaned = stripTrailingPeriod(stripListNumbering(item));
            if (!cleaned.isEmpty()) appendLine(sb, cleaned);
        }
    }

    private static boolean startsNewIngredient(String segment) {
        if (isQuantityFirst(segment)) return true;
        if (INGREDIENT_DESCRIPTORS.contains(firstWordLower(segment))) return false;
        String lower = segment.toLowerCase(Locale.ROOT);
        if (lower.startsWith("to taste") || lower.startsWith("as needed")
                || lower.startsWith("as required") || lower.startsWith("for garnish")
                || lower.startsWith("for serving") || lower.startsWith("or more")) {
            return false;
        }
        // A short noun phrase is a plain list item ("flour, salt, turmeric");
        // a longer segment is a descriptor of the previous item.
        return wordCount(segment) <= 5 && !isImperativeStep(segment);
    }

    private static List<String> splitOnDashBeforeQuantity(String chunk) {
        List<String> parts = new ArrayList<>();
        String remaining = chunk;
        while (true) {
            int dash = indexOfDashSeparator(remaining);
            if (dash <= 0) break;
            String after = remaining.substring(dash + 3).trim();
            if (!isQuantityFirst(after)) break;
            parts.add(remaining.substring(0, dash));
            remaining = after;
        }
        parts.add(remaining);
        return parts;
    }

    private static List<String> splitOnConjunction(String text) {
        String[] conjunctions = {" and ", " aur ", " और "};
        for (String conjunction : conjunctions) {
            int idx = text.toLowerCase(Locale.ROOT).indexOf(conjunction);
            if (idx > 0) {
                String left = text.substring(0, idx).trim();
                String right = text.substring(idx + conjunction.length()).trim();
                if (wordCount(left) <= 4 && wordCount(right) <= 4
                        && !INGREDIENT_DESCRIPTORS.contains(firstWordLower(right))) {
                    List<String> parts = new ArrayList<>();
                    parts.add(left);
                    parts.add(right);
                    return parts;
                }
            }
        }
        List<String> single = new ArrayList<>();
        single.add(text);
        return single;
    }

    private static boolean isBulletLine(String line) {
        String trimmed = line.trim();
        return trimmed.startsWith("-") || trimmed.startsWith("*")
                || trimmed.startsWith("•") || trimmed.startsWith("▪")
                || trimmed.startsWith("✓") || trimmed.startsWith("✔");
    }

    private static boolean isBulletIngredient(String line) {
        if (!isBulletLine(line)) return false;
        String cleaned = cleanBulletPrefix(line);
        return isQuantityFirst(cleaned)
                || (wordCount(cleaned) <= 6 && !cleaned.endsWith(".")
                && !isImperativeStep(cleaned));
    }

    private static boolean isIngredientPhrase(String line) {
        String lower = cleanBulletPrefix(line).toLowerCase(Locale.ROOT);
        if (wordCount(lower) > 6 || isImperativeStep(lower)) return false;
        return lower.endsWith("to taste") || lower.endsWith("as needed")
                || lower.endsWith("as required") || lower.endsWith("for frying")
                || lower.endsWith("for garnish") || lower.endsWith("for serving");
    }

    // ------------------------------------------------------------------
    // Instructions
    // ------------------------------------------------------------------

    private static void appendInstructionSteps(StringBuilder sb, int[] stepCounter,
                                               String text) {
        if (text == null) return;
        for (String chunk : splitOutsideParens(text, ";|")) {
            for (String numbered : splitNumberedSteps(chunk)) {
                for (String sentence : splitStepSentences(numbered)) {
                    appendCommaSeparatedSteps(sb, stepCounter, sentence);
                }
            }
        }
    }

    /**
     * Same as above, but the first step produced keeps the video time mark
     * it came from, e.g. "3. [02:20] Add rice and stir well", so imported
     * chapters stay traceable to the moment in the video. Later steps split
     * from the same chapter line share that moment and are not re-marked.
     */
    private static void appendInstructionSteps(StringBuilder sb, int[] stepCounter,
                                               String text, String timeMark) {
        if (timeMark == null || timeMark.isEmpty()) {
            appendInstructionSteps(sb, stepCounter, text);
            return;
        }
        int start = sb.length();
        appendInstructionSteps(sb, stepCounter, text);
        if (sb.length() <= start) return;
        int dot = sb.indexOf(". ", start);
        if (dot >= 0) {
            sb.insert(dot + 2, "[" + timeMark + "] ");
        }
    }

    private static void appendCommaSeparatedSteps(StringBuilder sb, int[] stepCounter,
                                                  String sentence) {
        String current = "";
        for (String rawSegment : splitOutsideParens(sentence, ",")) {
            String segment = rawSegment.trim();
            if (segment.isEmpty()) continue;
            if (current.isEmpty()) {
                current = segment;
                continue;
            }
            String stripped = stripStepConjunction(segment);
            if (isImperativeStep(stripped) && !isIntroductoryPhrase(current)) {
                appendInstructionStep(sb, stepCounter, current);
                current = capitalizeFirst(stripped);
            } else {
                current = current + ", " + segment;
            }
        }
        if (!current.isEmpty()) appendInstructionStep(sb, stepCounter, current);
    }

    private static boolean isIntroductoryPhrase(String text) {
        String first = firstWordLower(text);
        return first.equals("in") || first.equals("on") || first.equals("over")
                || first.equals("once") || first.equals("when") || first.equals("after")
                || first.equals("before") || first.equals("while") || first.equals("for");
    }

    private static List<String> splitStepSentences(String text) {
        List<String> parts = new ArrayList<>();
        String remaining = text.trim();
        while (true) {
            int splitAt = -1;
            for (int i = 0; i + 1 < remaining.length(); i++) {
                char c = remaining.charAt(i);
                if ((c == '.' || c == '।') && remaining.charAt(i + 1) == ' ') {
                    String next = remaining.substring(i + 2).trim();
                    if (isNumberedStep(next) || isImperativeStep(next)) {
                        splitAt = i;
                        break;
                    }
                }
            }
            if (splitAt < 0) break;
            parts.add(remaining.substring(0, splitAt + 1));
            remaining = remaining.substring(splitAt + 2).trim();
        }
        if (!remaining.isEmpty()) parts.add(remaining);
        return parts;
    }

    private static List<String> splitNumberedSteps(String text) {
        List<String> parts = new ArrayList<>();
        String remaining = text.trim();
        while (true) {
            int splitAt = findInlineStepMarker(remaining);
            if (splitAt < 0) break;
            parts.add(remaining.substring(0, splitAt).trim());
            remaining = remaining.substring(splitAt).trim();
        }
        if (!remaining.isEmpty()) parts.add(remaining);
        return parts;
    }

    private static int findInlineStepMarker(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (int i = 1; i < text.length(); i++) {
            if (text.charAt(i - 1) != ' ') continue;
            if (lower.startsWith("step ", i) || text.startsWith("चरण ", i)) {
                int pos = i + (lower.startsWith("step ", i) ? 5 : 4);
                int digitStart = pos;
                while (pos < text.length() && isDigitChar(text.charAt(pos))) pos++;
                if (pos > digitStart && pos < text.length()
                        && ":.)-".indexOf(text.charAt(pos)) >= 0) {
                    return i;
                }
                continue;
            }
            if (isDigitChar(text.charAt(i))) {
                int pos = i;
                while (pos < text.length() && isDigitChar(text.charAt(pos))) pos++;
                if (pos - i <= 2 && pos + 1 < text.length()
                        && (text.charAt(pos) == '.' || text.charAt(pos) == ')')
                        && text.charAt(pos + 1) == ' ') {
                    String next = text.substring(pos + 2).trim();
                    if (isImperativeStep(next)) return i;
                }
            }
        }
        return -1;
    }

    private static void appendInstructionStep(StringBuilder sb, int[] stepCounter,
                                              String rawStep) {
        String cleaned = capitalizeFirst(stripStepPrefix(cleanBulletPrefix(rawStep)));
        if (cleaned.isEmpty()) return;
        if (sb.length() > 0) sb.append('\n');
        sb.append(stepCounter[0]++).append(". ").append(cleaned);
    }

    private static String stripStepPrefix(String text) {
        String cleaned = text.trim();
        String lower = cleaned.toLowerCase(Locale.ROOT);
        int pos = -1;
        if (lower.startsWith("step ")) pos = 5;
        else if (cleaned.startsWith("चरण ")) pos = 4;
        if (pos > 0) {
            int digitStart = pos;
            while (pos < cleaned.length() && isDigitChar(cleaned.charAt(pos))) pos++;
            if (pos > digitStart) {
                while (pos < cleaned.length()
                        && ":.)- ".indexOf(cleaned.charAt(pos)) >= 0) pos++;
                return cleaned.substring(pos).trim();
            }
        }
        return stripListNumbering(cleaned);
    }

    private static String stripListNumbering(String text) {
        String cleaned = text.trim();
        int digitEnd = 0;
        while (digitEnd < cleaned.length() && isDigitChar(cleaned.charAt(digitEnd))) {
            digitEnd++;
        }
        if (digitEnd > 0 && digitEnd < cleaned.length()
                && (cleaned.charAt(digitEnd) == '.' || cleaned.charAt(digitEnd) == ')')
                && (digitEnd + 1 >= cleaned.length()
                || cleaned.charAt(digitEnd + 1) == ' ')) {
            return cleaned.substring(digitEnd + 1).trim();
        }
        return cleaned;
    }

    private static boolean isNumberedStep(String text) {
        String cleaned = cleanBulletPrefix(text);
        String lower = cleaned.toLowerCase(Locale.ROOT);
        if (lower.startsWith("step ") || cleaned.startsWith("चरण ")) {
            return containsDigit(cleaned.substring(0, Math.min(cleaned.length(), 12)));
        }
        int digitEnd = 0;
        while (digitEnd < cleaned.length() && isDigitChar(cleaned.charAt(digitEnd))) {
            digitEnd++;
        }
        return digitEnd > 0 && digitEnd <= 2 && digitEnd < cleaned.length()
                && (cleaned.charAt(digitEnd) == '.' || cleaned.charAt(digitEnd) == ')')
                && !isQuantityFirst(cleaned.substring(digitEnd + 1).trim());
    }

    private static boolean isImperativeStep(String text) {
        String cleaned = stripStepConjunction(cleanBulletPrefix(text));
        if (COOKING_VERBS.contains(firstWordLower(cleaned))) return true;
        // Hindi/Hinglish steps are verb-final: "tel garam karein",
        // "घी गरम करें", "pyaaz dalein".
        return VERB_FINAL_WORDS.contains(lastWordLower(cleaned));
    }

    private static String lastWordLower(String text) {
        String cleaned = text.trim();
        int start = cleaned.length();
        while (start > 0 && !Character.isWhitespace(cleaned.charAt(start - 1))) {
            start--;
        }
        return firstWordLower(cleaned.substring(start));
    }

    /**
     * A long prose sentence after the steps (storage advice, serving
     * commentary) is a note, not another step.
     */
    private static boolean isProseNoteLine(String line) {
        if (wordCount(line) < 9 || !line.endsWith(".")
                || isNumberedStep(line) || isImperativeStep(line)
                || isIntroductoryPhrase(line)) {
            return false;
        }
        for (String segment : splitOutsideParens(line, ",")) {
            if (isImperativeStep(stripStepConjunction(segment.trim()))) return false;
        }
        return true;
    }

    private static String stripStepConjunction(String text) {
        String cleaned = text.trim();
        String[] conjunctions = {"and ", "then ", "aur ", "phir ", "और ", "फिर "};
        String lower = cleaned.toLowerCase(Locale.ROOT);
        for (String conjunction : conjunctions) {
            if (lower.startsWith(conjunction)) {
                return cleaned.substring(conjunction.length()).trim();
            }
        }
        return cleaned;
    }

    private static String stripConjunctionPrefix(String text) {
        return stripStepConjunction(text);
    }

    // ------------------------------------------------------------------
    // Quantity-first detection
    // ------------------------------------------------------------------

    static boolean isQuantityFirst(String text) {
        if (text == null) return false;
        String s = cleanBulletPrefix(text).trim();
        String lower = s.toLowerCase(Locale.ROOT);
        String[] approxPrefixes = {"approx. ", "approx ", "about ", "around ",
                "lagbhag ", "लगभग "};
        for (String prefix : approxPrefixes) {
            if (lower.startsWith(prefix)) {
                s = s.substring(prefix.length()).trim();
                lower = s.toLowerCase(Locale.ROOT);
                break;
            }
        }
        if (s.isEmpty()) return false;
        char first = s.charAt(0);
        if ("½¼¾⅓⅔⅛".indexOf(first) >= 0) return wordCount(s) >= 2;

        String firstWord = firstWordLower(s);
        if (QUANTITY_WORDS.contains(firstWord)) {
            String rest = s.substring(firstWord.length()).trim();
            if (rest.isEmpty()) return false;
            String secondWord = firstWordLower(rest);
            if (NOT_INGREDIENT_AFTER_QUANTITY.contains(secondWord)) return false;
            return QUANTITY_UNITS.contains(secondWord) || wordCount(s) <= 8;
        }
        if (!isDigitChar(first)) return false;

        int pos = 0;
        long value = 0;
        while (pos < s.length() && isDigitChar(s.charAt(pos))) {
            value = value * 10 + digitValue(s.charAt(pos));
            pos++;
        }
        // Attached unit: "200g paneer", "500ml milk".
        if (pos < s.length() && Character.isLetter(s.charAt(pos))) {
            int unitEnd = pos;
            while (unitEnd < s.length() && Character.isLetter(s.charAt(unitEnd))) unitEnd++;
            String unit = s.substring(pos, unitEnd).toLowerCase(Locale.ROOT);
            return QUANTITY_UNITS.contains(unit) && unitEnd < s.length();
        }
        // Decimal, fraction or range: "1.5 cups", "1/2 cup", "2-3 chillies".
        if (pos + 1 < s.length()
                && (s.charAt(pos) == '.' || s.charAt(pos) == '/' || s.charAt(pos) == '-')
                && isDigitChar(s.charAt(pos + 1))) {
            pos++;
            while (pos < s.length() && isDigitChar(s.charAt(pos))) pos++;
            if (pos < s.length() && Character.isLetter(s.charAt(pos))) {
                int unitEnd = pos;
                while (unitEnd < s.length() && Character.isLetter(s.charAt(unitEnd))) unitEnd++;
                String unit = s.substring(pos, unitEnd).toLowerCase(Locale.ROOT);
                return QUANTITY_UNITS.contains(unit) && unitEnd < s.length();
            }
        } else if (pos < s.length() && (s.charAt(pos) == '.' || s.charAt(pos) == ')')) {
            return false; // list numbering, not a quantity
        }
        if (pos < s.length() && "½¼¾⅓⅔⅛".indexOf(s.charAt(pos)) >= 0) pos++;

        String rest = s.substring(pos).trim();
        if (rest.isEmpty()) return false;
        String restFirst = firstWordLower(rest);
        if (restFirst.contains("/")) { // mixed fraction: "1 1/2 cups"
            rest = rest.substring(restFirst.length()).trim();
            if (rest.isEmpty()) return false;
            restFirst = firstWordLower(rest);
        }
        if (NOT_INGREDIENT_AFTER_QUANTITY.contains(restFirst)) return false;
        if (value >= 1000 && !QUANTITY_UNITS.contains(restFirst)) return false;
        return QUANTITY_UNITS.contains(restFirst) || wordCount(s) <= 8;
    }

    private static boolean isDigitChar(char c) {
        return Character.isDigit(c);
    }

    private static int digitValue(char c) {
        int value = Character.getNumericValue(c);
        return value < 0 ? 0 : value;
    }

    private static boolean containsDigit(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (isDigitChar(text.charAt(i))) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Timestamps
    // ------------------------------------------------------------------

    /**
     * Strips leading/trailing/bracketed timestamps such as "[00:00]",
     * "01:23 -", "(1:02:03)" or "Intro 00:00".
     */
    private static String stripTimestamps(String line, boolean[] hadTimestamp) {
        return stripTimestamps(line, hadTimestamp, new String[]{""});
    }

    private static String stripTimestamps(String line, boolean[] hadTimestamp,
                                          String[] timeMark) {
        String result = line.trim();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < result.length(); i++) {
            char c = result.charAt(i);
            if (c == '[' || c == '(') {
                int close = result.indexOf(c == '[' ? ']' : ')', i);
                if (close > i && isTimestampToken(result.substring(i + 1, close).trim())) {
                    hadTimestamp[0] = true;
                    if (timeMark[0].isEmpty()) {
                        timeMark[0] = result.substring(i + 1, close).trim();
                    }
                    i = close;
                    continue;
                }
            }
            sb.append(c);
        }
        result = sb.toString().trim();

        int leadingEnd = timestampPrefixEnd(result);
        if (leadingEnd > 0) {
            hadTimestamp[0] = true;
            if (timeMark[0].isEmpty()) timeMark[0] = result.substring(0, leadingEnd);
            result = stripLeadingSeparators(result.substring(leadingEnd).trim());
        }
        int lastSpace = result.lastIndexOf(' ');
        if (lastSpace > 0) {
            String tail = result.substring(lastSpace + 1).trim();
            if (isTimestampToken(tail)) {
                hadTimestamp[0] = true;
                if (timeMark[0].isEmpty()) timeMark[0] = tail;
                result = stripTrailingSeparators(result.substring(0, lastSpace).trim());
            }
        }
        return result;
    }

    private static int timestampPrefixEnd(String text) {
        int pos = 0;
        int firstDigits = 0;
        while (pos < text.length() && isDigitChar(text.charAt(pos))) {
            pos++;
            firstDigits++;
        }
        if (firstDigits == 0 || firstDigits > 2 || pos >= text.length()
                || text.charAt(pos) != ':') {
            return -1;
        }
        return scanTimestampTail(text, pos);
    }

    private static boolean isTimestampToken(String token) {
        int pos = 0;
        int firstDigits = 0;
        while (pos < token.length() && isDigitChar(token.charAt(pos))) {
            pos++;
            firstDigits++;
        }
        if (firstDigits == 0 || firstDigits > 2 || pos >= token.length()
                || token.charAt(pos) != ':') {
            return false;
        }
        return scanTimestampTail(token, pos) == token.length();
    }

    /** Scans ":ss" or ":mm:ss" starting at the colon; returns end index or -1. */
    private static int scanTimestampTail(String text, int colonPos) {
        int pos = colonPos + 1;
        int digits = 0;
        int value = 0;
        while (pos < text.length() && isDigitChar(text.charAt(pos))) {
            value = value * 10 + digitValue(text.charAt(pos));
            pos++;
            digits++;
        }
        if (digits != 2 || value > 59) return -1;
        if (pos < text.length() && text.charAt(pos) == ':') {
            return scanTimestampTail(text, pos);
        }
        return pos;
    }

    // ------------------------------------------------------------------
    // Small text helpers
    // ------------------------------------------------------------------

    private static List<String> splitOutsideParens(String text, String delimiters) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(' || c == '[' || c == '{') depth++;
            else if (c == ')' || c == ']' || c == '}') depth = Math.max(0, depth - 1);
            if (depth == 0 && delimiters.indexOf(c) >= 0) {
                parts.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        parts.add(current.toString());
        return parts;
    }

    private static int indexOfDashSeparator(String text) {
        String[] separators = {" - ", " – ", " — "};
        int best = -1;
        for (String separator : separators) {
            int idx = text.indexOf(separator);
            if (idx > 0 && (best < 0 || idx < best)) best = idx;
        }
        return best;
    }

    private static String normalizeHeaderKey(String text) {
        if (text == null) return "";
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        boolean lastWasSpace = true;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c == '(' || c == '[') {
                depth++;
                continue;
            }
            if (c == ')' || c == ']') {
                depth = Math.max(0, depth - 1);
                continue;
            }
            if (depth > 0) continue;
            boolean keep = Character.isLetterOrDigit(c)
                    || (c >= '\u0900' && c <= '\u097F');
            if (keep) {
                sb.append(c);
                lastWasSpace = false;
            } else if (!lastWasSpace) {
                sb.append(' ');
                lastWasSpace = true;
            }
        }
        return sb.toString().trim();
    }

    private static String stripDecorations(String text) {
        String result = text.trim();
        int start = 0;
        while (start < result.length()) {
            char c = result.charAt(start);
            if (Character.isLetterOrDigit(c) || (c >= '\u0900' && c <= '\u097F')
                    || "½¼¾⅓⅔⅛".indexOf(c) >= 0) {
                break;
            }
            start++;
        }
        int end = result.length();
        while (end > start) {
            char c = result.charAt(end - 1);
            if (Character.isLetterOrDigit(c) || (c >= '\u0900' && c <= '\u097F')
                    || c == ':' || c == '.' || c == ')') {
                break;
            }
            end--;
        }
        return result.substring(start, end).trim();
    }

    private static String stripLeadingSeparators(String text) {
        int start = 0;
        while (start < text.length() && ":|-–— ".indexOf(text.charAt(start)) >= 0) start++;
        return text.substring(start).trim();
    }

    private static String stripTrailingSeparators(String text) {
        int end = text.length();
        while (end > 0 && "|-–— ".indexOf(text.charAt(end - 1)) >= 0) end--;
        return text.substring(0, end).trim();
    }

    private static String stripTrailingPeriod(String text) {
        String result = text.trim();
        if (result.endsWith(".") && !result.endsWith("..")) {
            result = result.substring(0, result.length() - 1).trim();
        }
        return result;
    }

    private static String capitalizeFirst(String text) {
        if (text.isEmpty()) return text;
        char first = text.charAt(0);
        if (first >= 'a' && first <= 'z') {
            return Character.toUpperCase(first) + text.substring(1);
        }
        return text;
    }

    private static int wordCount(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return 0;
        int count = 1;
        for (int i = 1; i < trimmed.length(); i++) {
            if (Character.isWhitespace(trimmed.charAt(i))
                    && !Character.isWhitespace(trimmed.charAt(i - 1))) {
                count++;
            }
        }
        return count;
    }

    private static String firstWordLower(String text) {
        String cleaned = text.trim();
        int end = 0;
        while (end < cleaned.length() && !Character.isWhitespace(cleaned.charAt(end))) end++;
        String word = cleaned.substring(0, end).toLowerCase(Locale.ROOT);
        int start = 0;
        while (start < word.length()
                && !Character.isLetterOrDigit(word.charAt(start))
                && !isDevanagariWordChar(word.charAt(start))) {
            start++;
        }
        int wordEnd = word.length();
        while (wordEnd > start
                && !Character.isLetterOrDigit(word.charAt(wordEnd - 1))
                && !isDevanagariWordChar(word.charAt(wordEnd - 1))
                && word.charAt(wordEnd - 1) != '/') {
            wordEnd--;
        }
        return word.substring(start, wordEnd);
    }

    private static boolean isDevanagariWordChar(char c) {
        return c >= '\u0900' && c <= '\u097F' && c != '\u0964' && c != '\u0965';
    }

    private static String cleanBulletPrefix(String s) {
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '-' || c == '*' || c == '•' || c == '▪' || c == '◦'
                    || c == '>' || c == '✓' || c == '✔'
                    || Character.isWhitespace(c)) {
                i++;
            } else {
                break;
            }
        }
        return s.substring(i).trim();
    }

    private static void appendLine(StringBuilder sb, String line) {
        if (line == null || line.isEmpty()) return;
        if (sb.length() > 0) sb.append('\n');
        sb.append(line);
    }

    static int extractServingsHint(String line) {
        if (line == null || line.isEmpty()) return 0;
        String lower = line.toLowerCase(Locale.ROOT);
        if (!lower.contains("serv")) return 0;

        int searchFrom = 0;
        while (searchFrom < lower.length()) {
            int servesIdx = lower.indexOf("serves", searchFrom);
            if (servesIdx < 0) break;
            boolean leftBoundary = servesIdx == 0 || !Character.isLetterOrDigit(lower.charAt(servesIdx - 1));
            int after = servesIdx + 6;
            boolean rightBoundary = after >= lower.length() || !Character.isLetterOrDigit(lower.charAt(after));
            if (leftBoundary && rightBoundary) {
                int pos = after;
                while (pos < lower.length() && Character.isWhitespace(lower.charAt(pos))) pos++;
                if (pos < lower.length() && lower.charAt(pos) == ':') {
                    pos++;
                    while (pos < lower.length() && Character.isWhitespace(lower.charAt(pos))) pos++;
                }
                int digitStart = pos;
                while (pos < lower.length() && Character.isDigit(lower.charAt(pos))) pos++;
                if (pos > digitStart) {
                    int parsed = Math.min(50, Math.max(0, safeParseInt(lower.substring(digitStart, pos))));
                    if (parsed > 0) return parsed;
                }
            }
            searchFrom = after;
        }

        int srvSearchFrom = 0;
        while (srvSearchFrom < lower.length()) {
            int srvIdx = lower.indexOf("serving", srvSearchFrom);
            if (srvIdx < 0) break;
            int afterWord = srvIdx + 7;
            if (afterWord < lower.length() && lower.charAt(afterWord) == 's') {
                afterWord++;
            }
            boolean rightBoundary = afterWord >= lower.length() || !Character.isLetterOrDigit(lower.charAt(afterWord));
            if (rightBoundary && srvIdx > 0 && Character.isWhitespace(lower.charAt(srvIdx - 1))) {
                int pos = srvIdx - 1;
                while (pos >= 0 && Character.isWhitespace(lower.charAt(pos))) pos--;
                int digitEnd = pos + 1;
                while (pos >= 0 && Character.isDigit(lower.charAt(pos))) pos--;
                int digitStart = pos + 1;
                if (digitEnd > digitStart && (digitStart == 0 || !Character.isLetterOrDigit(lower.charAt(digitStart - 1)))) {
                    int parsed = Math.min(50, Math.max(0, safeParseInt(lower.substring(digitStart, digitEnd))));
                    if (parsed > 0) return parsed;
                }
            }
            srvSearchFrom = afterWord;
        }
        return 0;
    }

    private static String extractInstagramAuthorFromHeader(String header) {
        if (header == null || header.isEmpty()) return "";
        String lower = header.toLowerCase(Locale.ROOT);
        int onIg = lower.indexOf(" on instagram");
        if (onIg > 0) {
            return header.substring(0, onIg).trim();
        }
        int bulletIg = lower.indexOf("instagram");
        if (bulletIg > 0 && header.contains("(") && header.contains(")")) {
            int parenStart = header.indexOf('(');
            String beforeParen = header.substring(0, parenStart).trim();
            if (!beforeParen.isEmpty()) {
                return beforeParen;
            }
        }
        int dash = header.indexOf(" - ");
        int onDate = lower.lastIndexOf(" on ");
        if (dash > 0 && onDate > dash) {
            return header.substring(dash + 3, onDate).trim();
        }
        return "";
    }

    private static boolean isInstagramLoginNoise(String text) {
        return isNoiseTitle(text);
    }

    static void extractTimeHints(String line, ParsedWebRecipe result) {
        if (line == null || line.isEmpty() || result == null) return;
        String lower = line.toLowerCase(Locale.ROOT);
        if (result.prepTimeMinutes == 0 && lower.contains("prep")) {
            int mins = extractMinutesAfterKeyword(lower, "prep");
            if (mins > 0) result.prepTimeMinutes = mins;
        }
        if (result.cookTimeMinutes == 0 && lower.contains("cook")) {
            int mins = extractMinutesAfterKeyword(lower, "cook");
            if (mins > 0) result.cookTimeMinutes = mins;
        }
    }

    private static int extractMinutesAfterKeyword(String lower, String keyword) {
        int idx = lower.indexOf(keyword);
        while (idx >= 0) {
            boolean leftOk = idx == 0 || !Character.isLetterOrDigit(lower.charAt(idx - 1));
            int pos = idx + keyword.length();
            if (leftOk) {
                int scanLimit = Math.min(lower.length(), pos + 18);
                while (pos < scanLimit && !Character.isDigit(lower.charAt(pos))) {
                    if (lower.charAt(pos) == '\n') break;
                    pos++;
                }
                int digitStart = pos;
                while (pos < lower.length() && Character.isDigit(lower.charAt(pos))) pos++;
                if (pos > digitStart) {
                    int val = safeParseInt(lower.substring(digitStart, pos));
                    while (pos < lower.length() && Character.isWhitespace(lower.charAt(pos))) pos++;
                    String tail = lower.substring(pos, Math.min(lower.length(), pos + 8));
                    if (tail.startsWith("h")) {
                        return Math.min(600, val * 60);
                    }
                    if (tail.startsWith("m")) {
                        return Math.min(600, val);
                    }
                }
            }
            idx = lower.indexOf(keyword, idx + keyword.length());
        }
        return 0;
    }

    private static String extractInstagramEmbedUsernameText(String html, String lowerHtml) {
        String classToken = "usernametext";
        int idx = lowerHtml.indexOf(classToken);
        while (idx >= 0) {
            int openEnd = html.indexOf('>', idx);
            if (openEnd >= 0) {
                int closeStart = html.indexOf('<', openEnd + 1);
                if (closeStart > openEnd + 1) {
                    String candidate = cleanHtmlText(html.substring(openEnd + 1, closeStart));
                    if (!candidate.isEmpty()) return candidate;
                }
            }
            idx = lowerHtml.indexOf(classToken, idx + classToken.length());
        }
        return "";
    }

    private static String extractInstagramEmbedCaption(String html, String lowerHtml, int captionClassIdx, String chef) {
        int openEnd = html.indexOf('>', captionClassIdx);
        if (openEnd < 0) return "";
        int limit = Math.min(html.length(), openEnd + 8000);
        int depth = 1;
        int pos = openEnd + 1;
        int endIdx = -1;
        while (pos < limit && depth > 0) {
            int nextDivOpen = lowerHtml.indexOf("<div", pos);
            int nextDivClose = lowerHtml.indexOf("</div>", pos);
            if (nextDivClose < 0 || nextDivClose >= limit) break;
            if (nextDivOpen >= 0 && nextDivOpen < nextDivClose) {
                depth++;
                pos = nextDivOpen + 4;
            } else {
                depth--;
                if (depth == 0) {
                    endIdx = nextDivClose;
                    break;
                }
                pos = nextDivClose + 6;
            }
        }
        if (endIdx <= openEnd) return "";
        String rawBlock = html.substring(openEnd + 1, endIdx)
                .replace("<br>", "\n")
                .replace("<br/>", "\n")
                .replace("<br />", "\n")
                .replace("<BR>", "\n")
                .replace("<BR/>", "\n")
                .replace("<BR />", "\n")
                .replace("</p>", "\n")
                .replace("</P>", "\n");
        String cleaned = unescapeLiteralNewlines(cleanHtmlTextPreservingNewlines(rawBlock));
        if (chef != null && !chef.isEmpty() && cleaned.startsWith(chef)) {
            cleaned = cleaned.substring(chef.length()).trim();
        }
        return cleaned;
    }

    private static String extractInstagramEmbedImage(String html, String lowerHtml) {
        int idx = lowerHtml.indexOf("embeddedmediaimage");
        if (idx < 0) return "";
        int tagStart = lowerHtml.lastIndexOf("<img", idx);
        if (tagStart < 0) return "";
        int tagEnd = findTagCloseIndex(html, tagStart + 4);
        if (tagEnd < 0) return "";
        String tag = html.substring(tagStart, tagEnd + 1);
        String lowerTag = lowerHtml.substring(tagStart, tagEnd + 1);
        return cleanHtmlText(extractHtmlAttribute(tag, lowerTag, "src"));
    }

    /**
     * Removes hashtag tokens and hashtag-only / separator lines from an Instagram
     * caption so they do not leak into the imported name, notes, ingredients, or
     * instructions. Emoji clusters at the edges of a line are also dropped, while
     * emoji inside a sentence are left alone.
     */
    private static String cleanInstagramCaption(String caption) {
        String normalized = caption.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder cleaned = new StringBuilder();
        boolean pendingBlankLine = false;
        for (String rawLine : normalized.split("\n", -1)) {
            if (rawLine.trim().isEmpty()) {
                if (cleaned.length() > 0) {
                    pendingBlankLine = true;
                }
                continue;
            }
            String line = stripCaptionLineEdges(removeHashtagTokens(rawLine.trim()));
            if (line.isEmpty() || !containsLetterOrDigit(line)) {
                // Hashtag blocks, dot separators, and emoji-only lines.
                continue;
            }
            if (cleaned.length() > 0) {
                cleaned.append(pendingBlankLine ? "\n\n" : "\n");
            }
            cleaned.append(line);
            pendingBlankLine = false;
        }
        return cleaned.toString();
    }

    /**
     * Builds a recipe name from the first caption line: hashtags and emoji are
     * removed, and a long line is shortened at a word boundary so the title
     * never ends mid-word or with a trailing emoji, hashtag, or dangling
     * conjunction such as "and" or "with".
     */
    private static String cleanInstagramTitle(String title) {
        String withoutHashtags = removeHashtagTokens(title == null ? "" : title);
        StringBuilder withoutEmoji = new StringBuilder(withoutHashtags.length());
        for (int i = 0; i < withoutHashtags.length();) {
            int codePoint = withoutHashtags.codePointAt(i);
            if (!isEmojiCodePoint(codePoint)) {
                withoutEmoji.appendCodePoint(codePoint);
            }
            i += Character.charCount(codePoint);
        }

        String cleaned = stripTitleEdges(normalizeCaptionWhitespace(withoutEmoji.toString()));
        if (cleaned.codePointCount(0, cleaned.length()) <= MAX_INSTAGRAM_TITLE_LENGTH) {
            return cleaned;
        }

        int limitIndex = cleaned.offsetByCodePoints(0, MAX_INSTAGRAM_TITLE_LENGTH);
        String prefix = cleaned.substring(0, limitIndex);
        int cut = prefix.length();
        boolean cutsMidWord = limitIndex < cleaned.length()
                && !Character.isWhitespace(cleaned.charAt(limitIndex))
                && !Character.isWhitespace(prefix.charAt(prefix.length() - 1));
        if (cutsMidWord) {
            int lastSpace = prefix.lastIndexOf(' ');
            int lastHyphen = prefix.lastIndexOf('-');
            if (lastHyphen > lastSpace && lastHyphen > 0) {
                // Ending after a complete hyphenated component is still a clean break.
                cut = lastHyphen;
            } else if (lastSpace > 0) {
                cut = lastSpace;
            } else {
                // A single word longer than the limit is kept whole rather than
                // being cut in the middle.
                int nextSpace = cleaned.indexOf(' ', limitIndex);
                cut = nextSpace >= 0 ? nextSpace : cleaned.length();
            }
        }
        return stripTitleEdges(stripDanglingTitleWords(
                stripTitleEdges(cleaned.substring(0, cut))));
    }

    private static String stripDanglingTitleWords(String title) {
        String result = title;
        while (true) {
            int lastSpace = result.lastIndexOf(' ');
            if (lastSpace <= 0) {
                return result;
            }
            String lastWord = result.substring(lastSpace + 1).toLowerCase(Locale.ROOT);
            switch (lastWord) {
                case "a":
                case "an":
                case "the":
                case "and":
                case "or":
                case "with":
                case "for":
                case "of":
                case "in":
                case "on":
                case "to":
                case "by":
                case "at":
                case "from":
                case "&":
                    result = stripTitleEdges(result.substring(0, lastSpace));
                    break;
                default:
                    return result;
            }
        }
    }

    private static String removeHashtagTokens(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            int codePoint = text.codePointAt(i);
            if (codePoint == '#' || codePoint == '＃') {
                int hashtagEnd = scanHashtagEnd(text, i);
                if (hashtagEnd > i) {
                    i = hashtagEnd;
                    continue;
                }
            }
            out.appendCodePoint(codePoint);
            i += Character.charCount(codePoint);
        }
        return normalizeCaptionWhitespace(out.toString());
    }

    private static String extractHashtagWords(String text) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder words = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            int codePoint = text.codePointAt(i);
            if (codePoint == '#' || codePoint == '＃') {
                int hashtagEnd = scanHashtagEnd(text, i);
                if (hashtagEnd > i) {
                    if (words.length() > 0) words.append(' ');
                    words.append(text, i + Character.charCount(codePoint), hashtagEnd);
                    i = hashtagEnd;
                    continue;
                }
            }
            i += Character.charCount(codePoint);
        }
        return words.toString();
    }

    /**
     * Returns the index just past a hashtag starting at {@code hashIndex}, or -1
     * when the '#' is not a hashtag (for example "2 #10 cans", a URL fragment,
     * or "C#"). Hashtag bodies may contain Unicode letters, digits, underscores,
     * and combining marks, and must contain at least one letter or underscore.
     */
    private static int scanHashtagEnd(String text, int hashIndex) {
        if (hashIndex > 0) {
            int previous = text.codePointBefore(hashIndex);
            if (Character.isLetterOrDigit(previous) || previous == '_'
                    || previous == '#' || previous == '＃' || previous == '/') {
                return -1;
            }
        }
        int pos = hashIndex + Character.charCount(text.codePointAt(hashIndex));
        boolean hasLetterOrUnderscore = false;
        while (pos < text.length()) {
            int codePoint = text.codePointAt(pos);
            if (codePoint == '_' || Character.isLetter(codePoint)) {
                hasLetterOrUnderscore = true;
            } else if (!isHashtagContinuation(codePoint)) {
                break;
            }
            pos += Character.charCount(codePoint);
        }
        return hasLetterOrUnderscore ? pos : -1;
    }

    private static boolean isHashtagContinuation(int codePoint) {
        if (Character.isLetterOrDigit(codePoint) || codePoint == '_'
                || codePoint == 0x200C || codePoint == 0x200D) {
            return true;
        }
        int type = Character.getType(codePoint);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK;
    }

    private static String normalizeCaptionWhitespace(String text) {
        StringBuilder collapsed = new StringBuilder(text.length());
        boolean lastWasSpace = true;
        for (int i = 0; i < text.length();) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (codePoint == 0x200B || codePoint == 0xFEFF) {
                continue;
            }
            if (Character.isWhitespace(codePoint) || codePoint == 0x00A0) {
                if (!lastWasSpace) {
                    collapsed.append(' ');
                    lastWasSpace = true;
                }
            } else {
                collapsed.appendCodePoint(codePoint);
                lastWasSpace = false;
            }
        }
        int len = collapsed.length();
        if (len > 0 && collapsed.charAt(len - 1) == ' ') {
            collapsed.setLength(len - 1);
        }
        // Removing a hashtag can leave "Dosa !", "( Dosa)", or "Dosa ()"; tidy that up.
        String tidied = collapsed.toString()
                .replace(" ,", ",")
                .replace(" .", ".")
                .replace(" !", "!")
                .replace(" ?", "?")
                .replace(" ;", ";")
                .replace(" :", ":")
                .replace(" %", "%")
                .replace(" )", ")")
                .replace(" ]", "]")
                .replace("( ", "(")
                .replace("[ ", "[")
                .trim();
        String withoutEmptyBrackets = tidied
                .replace("()", "")
                .replace("[]", "")
                .replace("{}", "");
        return withoutEmptyBrackets.equals(tidied)
                ? tidied
                : normalizeCaptionWhitespace(withoutEmptyBrackets);
    }

    private static String stripCaptionLineEdges(String line) {
        String result = line;
        while (!result.isEmpty()) {
            int codePoint = result.codePointAt(0);
            if (isEmojiCodePoint(codePoint) || Character.isWhitespace(codePoint)
                    || isCaptionEdgeSeparator(codePoint)) {
                result = result.substring(Character.charCount(codePoint));
            } else {
                break;
            }
        }
        while (!result.isEmpty()) {
            int codePoint = result.codePointBefore(result.length());
            if (isEmojiCodePoint(codePoint) || Character.isWhitespace(codePoint)
                    || isCaptionEdgeSeparator(codePoint)) {
                result = result.substring(0, result.length() - Character.charCount(codePoint));
            } else {
                break;
            }
        }
        return normalizeCaptionWhitespace(result);
    }

    private static String stripTitleEdges(String title) {
        String result = title;
        while (!result.isEmpty()) {
            int codePoint = result.codePointAt(0);
            if (isEmojiCodePoint(codePoint) || Character.isWhitespace(codePoint)
                    || isCaptionEdgeSeparator(codePoint) || codePoint == '/'
                    || codePoint == '"' || codePoint == '\'' || codePoint == '“'
                    || codePoint == '”' || codePoint == '‘' || codePoint == '’') {
                result = result.substring(Character.charCount(codePoint));
            } else {
                break;
            }
        }
        while (!result.isEmpty()) {
            int codePoint = result.codePointBefore(result.length());
            if (isEmojiCodePoint(codePoint) || Character.isWhitespace(codePoint)
                    || isCaptionEdgeSeparator(codePoint) || codePoint == '.'
                    || codePoint == '…' || codePoint == '"' || codePoint == '\''
                    || codePoint == '”' || codePoint == '’') {
                result = result.substring(0, result.length() - Character.charCount(codePoint));
            } else {
                break;
            }
        }
        return result.trim();
    }

    private static boolean isCaptionEdgeSeparator(int codePoint) {
        return codePoint == '-' || codePoint == '–' || codePoint == '—'
                || codePoint == '|' || codePoint == ':' || codePoint == ';'
                || codePoint == ',' || codePoint == '•' || codePoint == '·'
                || codePoint == '~' || codePoint == '*';
    }

    private static boolean isEmojiCodePoint(int codePoint) {
        if (codePoint == 0x200D || codePoint == 0xFE0F || codePoint == 0x20E3) {
            return true;
        }
        return (codePoint >= 0x1F000 && codePoint <= 0x1FAFF)
                || (codePoint >= 0x2600 && codePoint <= 0x27BF)
                || (codePoint >= 0x2B00 && codePoint <= 0x2BFF)
                || (codePoint >= 0x2300 && codePoint <= 0x23FF)
                || codePoint == 0x203C || codePoint == 0x2049
                || codePoint == 0x3030 || codePoint == 0x303D
                || codePoint == 0x3297 || codePoint == 0x3299;
    }

    private static boolean containsLetterOrDigit(String text) {
        for (int i = 0; i < text.length();) {
            int codePoint = text.codePointAt(i);
            if (Character.isLetterOrDigit(codePoint)) {
                return true;
            }
            i += Character.charCount(codePoint);
        }
        return false;
    }

    private static String firstMeaningfulLine(String text) {
        for (String raw : text.split("\n")) {
            String trimmed = raw.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith("http")) {
                return trimmed;
            }
        }
        return "";
    }

    private static String stripSuffixIgnoreCase(String value, String suffix) {
        if (value == null) return "";
        if (value.toLowerCase(Locale.ROOT).endsWith(suffix.toLowerCase(Locale.ROOT))) {
            return value.substring(0, value.length() - suffix.length()).trim();
        }
        return value.trim();
    }

    private static String extractJsonStringProperty(String html, String quotedKey) {
        int keyIdx = html.indexOf(quotedKey);
        while (keyIdx >= 0) {
            int pos = keyIdx + quotedKey.length();
            while (pos < html.length() && Character.isWhitespace(html.charAt(pos))) pos++;
            if (pos < html.length() && html.charAt(pos) == ':') {
                pos++;
                while (pos < html.length() && Character.isWhitespace(html.charAt(pos))) pos++;
                if (pos < html.length() && html.charAt(pos) == '"') {
                    int endQuote = findJsonStringEnd(html, pos + 1);
                    if (endQuote > pos) {
                        return unescapeJsonString(html.substring(pos + 1, endQuote));
                    }
                }
            }
            keyIdx = html.indexOf(quotedKey, keyIdx + quotedKey.length());
        }
        return "";
    }

    private static String unescapeJsonString(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char next = raw.charAt(++i);
                switch (next) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (i + 4 < raw.length()) {
                            try {
                                int code = Integer.parseInt(raw.substring(i + 1, i + 5), 16);
                                sb.append((char) code);
                                i += 4;
                            } catch (NumberFormatException ignored) {
                                sb.append("\\u");
                            }
                        } else {
                            sb.append("\\u");
                        }
                        break;
                    default:
                        sb.append(next);
                        break;
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String unescapeLiteralNewlines(String text) {
        if (text == null || text.isEmpty()) return "";
        return text.replace("\\n", "\n");
    }

    private static int findJsonStringEnd(String s, int fromIdx) {
        boolean escaped = false;
        int limit = Math.min(s.length(), fromIdx + 20_000);
        for (int i = fromIdx; i < limit; i++) {
            char c = s.charAt(i);
            if (escaped) {
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                return i;
            }
        }
        return -1;
    }

    private static String extractMetaContent(String html, String lowerHtml, String attrKey, String attrValue) {
        return extractTagAttributeContent(html, lowerHtml, "<meta", attrKey, attrValue);
    }

    private static String extractTagAttributeContent(String html, String lowerHtml, String tagPrefix, String attrKey, String attrValue) {
        int searchFrom = 0;
        while (searchFrom < lowerHtml.length()) {
            int tagStart = lowerHtml.indexOf(tagPrefix, searchFrom);
            if (tagStart < 0) break;
            int tagEnd = findTagCloseIndex(html, tagStart + tagPrefix.length());
            if (tagEnd < 0) break;
            searchFrom = tagEnd + 1;

            String tag = html.substring(tagStart, tagEnd + 1);
            String lowerTag = lowerHtml.substring(tagStart, tagEnd + 1);
            String val = extractHtmlAttribute(tag, lowerTag, attrKey);
            if (attrValue.equalsIgnoreCase(val)) {
                String content = extractHtmlAttribute(tag, lowerTag, "content");
                if (!content.isEmpty()) {
                    return content;
                }
            }
        }
        return "";
    }

    private static String extractTitleTagText(String html, String lowerHtml) {
        String openPrefix = "<title";
        String closePrefix = "</title";
        int searchFrom = 0;
        while (searchFrom < lowerHtml.length()) {
            int start = lowerHtml.indexOf(openPrefix, searchFrom);
            if (start < 0) break;
            int afterName = start + openPrefix.length();
            if (afterName >= lowerHtml.length()) break;
            char boundary = lowerHtml.charAt(afterName);
            if (boundary != '>' && !Character.isWhitespace(boundary)) {
                searchFrom = afterName;
                continue;
            }
            int tagEnd = findTagCloseIndex(html, afterName);
            if (tagEnd < 0) break;
            int closeStart = lowerHtml.indexOf(closePrefix, tagEnd + 1);
            if (closeStart < 0) break;
            return html.substring(tagEnd + 1, closeStart);
        }
        return "";
    }

    private static int findTagCloseIndex(String html, int fromIndex) {
        char activeQuote = 0;
        for (int i = fromIndex; i < html.length(); i++) {
            char c = html.charAt(i);
            if (activeQuote != 0) {
                if (c == activeQuote) activeQuote = 0;
            } else {
                if (c == '"' || c == '\'') {
                    activeQuote = c;
                } else if (c == '>') {
                    return i;
                }
            }
        }
        return -1;
    }

    private static String extractHtmlAttribute(String tag, String lowerTag, String attrName) {
        int searchFrom = 0;
        while (searchFrom < lowerTag.length()) {
            int idx = lowerTag.indexOf(attrName, searchFrom);
            if (idx < 0) return "";
            if (idx > 0 && Character.isLetterOrDigit(lowerTag.charAt(idx - 1))) {
                searchFrom = idx + attrName.length();
                continue;
            }
            int pos = idx + attrName.length();
            while (pos < lowerTag.length() && Character.isWhitespace(lowerTag.charAt(pos))) pos++;
            if (pos >= lowerTag.length() || lowerTag.charAt(pos) != '=') {
                searchFrom = pos;
                continue;
            }
            pos++;
            while (pos < lowerTag.length() && Character.isWhitespace(lowerTag.charAt(pos))) pos++;
            if (pos >= tag.length()) return "";

            char quote = tag.charAt(pos);
            if (quote == '"' || quote == '\'') {
                int end = tag.indexOf(quote, pos + 1);
                return end > pos ? tag.substring(pos + 1, end) : "";
            } else {
                int end = pos;
                while (end < tag.length() && !Character.isWhitespace(tag.charAt(end)) && tag.charAt(end) != '>') {
                    end++;
                }
                return tag.substring(pos, end);
            }
        }
        return "";
    }

    private static JSONObject findRecipeNode(String rawJson) {
        try {
            if (rawJson.startsWith("[")) {
                return findRecipeInArray(new JSONArray(rawJson));
            } else if (rawJson.startsWith("{")) {
                return findRecipeInObject(new JSONObject(rawJson));
            }
        } catch (JSONException ignored) {
        }
        return null;
    }

    private static JSONObject findRecipeInArray(JSONArray array) {
        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.optJSONObject(i);
            if (obj != null) {
                JSONObject found = findRecipeInObject(obj);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static JSONObject findRecipeInObject(JSONObject obj) {
        if (isRecipeType(obj.opt("@type"))) {
            return obj;
        }
        JSONArray graph = obj.optJSONArray("@graph");
        if (graph != null) {
            return findRecipeInArray(graph);
        }
        return null;
    }

    private static boolean isRecipeType(Object typeObj) {
        if (typeObj instanceof String) {
            return "Recipe".equalsIgnoreCase(((String) typeObj).trim());
        }
        if (typeObj instanceof JSONArray) {
            JSONArray arr = (JSONArray) typeObj;
            for (int i = 0; i < arr.length(); i++) {
                if ("Recipe".equalsIgnoreCase(arr.optString(i, "").trim())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void populateFromJsonLd(JSONObject obj, ParsedWebRecipe result) {
        result.name = cleanImportedTitle(cleanHtmlText(obj.optString("name", "")));
        result.chef = extractAuthor(obj.opt("author"));
        result.category = extractFirstString(obj.opt("recipeCategory"));
        result.prepTimeMinutes = parseIsoDurationMinutes(obj.optString("prepTime", ""));
        result.cookTimeMinutes = parseIsoDurationMinutes(obj.optString("cookTime", ""));
        result.servings = parseLeadingPositiveInt(extractFirstString(obj.opt("recipeYield")));
        result.thumbnailUrl = extractImageUrl(obj.opt("image"));

        JSONArray ingArray = obj.optJSONArray("recipeIngredient");
        if (ingArray != null) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ingArray.length(); i++) {
                String item = cleanHtmlText(ingArray.optString(i, ""));
                if (!item.isEmpty()) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append(item);
                }
            }
            result.ingredients = sb.toString();
        }

        result.instructions = extractInstructions(obj.opt("recipeInstructions"));

        JSONObject nutrition = obj.optJSONObject("nutrition");
        if (nutrition != null) {
            result.calories = extractNumericString(nutrition.optString("calories", ""));
            result.protein = extractNumericString(nutrition.optString("proteinContent", ""));
            result.carbs = extractNumericString(nutrition.optString("carbohydrateContent", ""));
            result.fats = extractNumericString(nutrition.optString("fatContent", ""));
        }

        result.hasRichDetails = !result.ingredients.isEmpty()
                || !result.instructions.isEmpty()
                || result.prepTimeMinutes > 0
                || result.cookTimeMinutes > 0;
    }

    private static String extractAuthor(Object authorObj) {
        if (authorObj instanceof String) {
            return cleanHtmlText((String) authorObj);
        }
        if (authorObj instanceof JSONObject) {
            return cleanHtmlText(((JSONObject) authorObj).optString("name", ""));
        }
        if (authorObj instanceof JSONArray) {
            JSONArray arr = (JSONArray) authorObj;
            if (arr.length() > 0) {
                return extractAuthor(arr.opt(0));
            }
        }
        return "";
    }

    private static String extractFirstString(Object val) {
        if (val instanceof String) {
            return cleanHtmlText((String) val);
        }
        if (val instanceof Number) {
            return String.valueOf(val);
        }
        if (val instanceof JSONArray && ((JSONArray) val).length() > 0) {
            return cleanHtmlText(((JSONArray) val).optString(0, ""));
        }
        return "";
    }

    private static String extractImageUrl(Object imageObj) {
        if (imageObj instanceof String) {
            return cleanHtmlText((String) imageObj);
        }
        if (imageObj instanceof JSONObject) {
            return cleanHtmlText(((JSONObject) imageObj).optString("url", ""));
        }
        if (imageObj instanceof JSONArray && ((JSONArray) imageObj).length() > 0) {
            return extractImageUrl(((JSONArray) imageObj).opt(0));
        }
        return "";
    }

    private static String extractInstructions(Object instrObj) {
        if (instrObj == null) return "";
        if (instrObj instanceof String) {
            return cleanHtmlText((String) instrObj);
        }
        if (instrObj instanceof JSONArray) {
            JSONArray arr = (JSONArray) instrObj;
            StringBuilder sb = new StringBuilder();
            int stepIndex = 1;
            for (int i = 0; i < arr.length(); i++) {
                Object element = arr.opt(i);
                if (element instanceof String) {
                    String text = cleanHtmlText((String) element);
                    if (!text.isEmpty()) {
                        if (sb.length() > 0) sb.append("\n");
                        sb.append(stepIndex++).append(". ").append(text);
                    }
                } else if (element instanceof JSONObject) {
                    JSONObject stepObj = (JSONObject) element;
                    if (stepObj.has("itemListElement")) {
                        String nested = extractInstructions(stepObj.opt("itemListElement"));
                        if (!nested.isEmpty()) {
                            if (sb.length() > 0) sb.append("\n");
                            sb.append(nested);
                        }
                    } else {
                        String text = cleanHtmlText(stepObj.optString("text", ""));
                        if (text.isEmpty()) text = cleanHtmlText(stepObj.optString("name", ""));
                        if (!text.isEmpty()) {
                            if (sb.length() > 0) sb.append("\n");
                            sb.append(stepIndex++).append(". ").append(text);
                        }
                    }
                }
            }
            return sb.toString();
        }
        return "";
    }

    public static int parseIsoDurationMinutes(String isoDuration) {
        if (isoDuration == null || isoDuration.trim().isEmpty()) return 0;
        Matcher m = ISO_DURATION_PATTERN.matcher(isoDuration.trim());
        if (!m.matches()) return 0;
        int hours = m.group(1) != null ? safeParseInt(m.group(1)) : 0;
        int mins = m.group(2) != null ? safeParseInt(m.group(2)) : 0;
        int secs = m.group(3) != null ? safeParseInt(m.group(3)) : 0;
        int total = hours * 60 + mins + (secs >= 30 ? 1 : 0);
        return Math.max(0, total);
    }

    private static int parseLeadingPositiveInt(String text) {
        if (text == null) return 0;
        Matcher m = Pattern.compile("(\\d+)").matcher(text);
        if (m.find()) {
            return Math.max(0, safeParseInt(m.group(1)));
        }
        return 0;
    }

    private static String extractNumericString(String text) {
        if (text == null) return "";
        Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)").matcher(text.trim());
        return m.find() ? m.group(1) : "";
    }

    private static int safeParseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // Named HTML entities (the HTML4 set plus common HTML5 additions), decoded
    // in pure Java so imported text does not depend on android.text.Html.
    private static final Map<String, Integer> NAMED_ENTITIES = new HashMap<>();

    static {
        NAMED_ENTITIES.put("Aacute", 193);
        NAMED_ENTITIES.put("aacute", 225);
        NAMED_ENTITIES.put("Acirc", 194);
        NAMED_ENTITIES.put("acirc", 226);
        NAMED_ENTITIES.put("acute", 180);
        NAMED_ENTITIES.put("AElig", 198);
        NAMED_ENTITIES.put("aelig", 230);
        NAMED_ENTITIES.put("Agrave", 192);
        NAMED_ENTITIES.put("agrave", 224);
        NAMED_ENTITIES.put("alefsym", 8501);
        NAMED_ENTITIES.put("Alpha", 913);
        NAMED_ENTITIES.put("alpha", 945);
        NAMED_ENTITIES.put("AMP", 38);
        NAMED_ENTITIES.put("amp", 38);
        NAMED_ENTITIES.put("and", 8743);
        NAMED_ENTITIES.put("ang", 8736);
        NAMED_ENTITIES.put("apos", 39);
        NAMED_ENTITIES.put("Aring", 197);
        NAMED_ENTITIES.put("aring", 229);
        NAMED_ENTITIES.put("ast", 42);
        NAMED_ENTITIES.put("asymp", 8776);
        NAMED_ENTITIES.put("Atilde", 195);
        NAMED_ENTITIES.put("atilde", 227);
        NAMED_ENTITIES.put("Auml", 196);
        NAMED_ENTITIES.put("auml", 228);
        NAMED_ENTITIES.put("bdquo", 8222);
        NAMED_ENTITIES.put("Beta", 914);
        NAMED_ENTITIES.put("beta", 946);
        NAMED_ENTITIES.put("brvbar", 166);
        NAMED_ENTITIES.put("bsol", 92);
        NAMED_ENTITIES.put("bull", 8226);
        NAMED_ENTITIES.put("cap", 8745);
        NAMED_ENTITIES.put("Ccedil", 199);
        NAMED_ENTITIES.put("ccedil", 231);
        NAMED_ENTITIES.put("cedil", 184);
        NAMED_ENTITIES.put("cent", 162);
        NAMED_ENTITIES.put("check", 10003);
        NAMED_ENTITIES.put("checkmark", 10003);
        NAMED_ENTITIES.put("Chi", 935);
        NAMED_ENTITIES.put("chi", 967);
        NAMED_ENTITIES.put("circ", 710);
        NAMED_ENTITIES.put("clubs", 9827);
        NAMED_ENTITIES.put("colon", 58);
        NAMED_ENTITIES.put("comma", 44);
        NAMED_ENTITIES.put("commat", 64);
        NAMED_ENTITIES.put("cong", 8773);
        NAMED_ENTITIES.put("COPY", 169);
        NAMED_ENTITIES.put("copy", 169);
        NAMED_ENTITIES.put("crarr", 8629);
        NAMED_ENTITIES.put("cross", 10007);
        NAMED_ENTITIES.put("cup", 8746);
        NAMED_ENTITIES.put("curren", 164);
        NAMED_ENTITIES.put("Dagger", 8225);
        NAMED_ENTITIES.put("dagger", 8224);
        NAMED_ENTITIES.put("dArr", 8659);
        NAMED_ENTITIES.put("darr", 8595);
        NAMED_ENTITIES.put("deg", 176);
        NAMED_ENTITIES.put("Delta", 916);
        NAMED_ENTITIES.put("delta", 948);
        NAMED_ENTITIES.put("diams", 9830);
        NAMED_ENTITIES.put("divide", 247);
        NAMED_ENTITIES.put("dollar", 36);
        NAMED_ENTITIES.put("Eacute", 201);
        NAMED_ENTITIES.put("eacute", 233);
        NAMED_ENTITIES.put("Ecirc", 202);
        NAMED_ENTITIES.put("ecirc", 234);
        NAMED_ENTITIES.put("Egrave", 200);
        NAMED_ENTITIES.put("egrave", 232);
        NAMED_ENTITIES.put("empty", 8709);
        NAMED_ENTITIES.put("emsp", 8195);
        NAMED_ENTITIES.put("ensp", 8194);
        NAMED_ENTITIES.put("Epsilon", 917);
        NAMED_ENTITIES.put("epsilon", 949);
        NAMED_ENTITIES.put("equals", 61);
        NAMED_ENTITIES.put("equiv", 8801);
        NAMED_ENTITIES.put("Eta", 919);
        NAMED_ENTITIES.put("eta", 951);
        NAMED_ENTITIES.put("ETH", 208);
        NAMED_ENTITIES.put("eth", 240);
        NAMED_ENTITIES.put("Euml", 203);
        NAMED_ENTITIES.put("euml", 235);
        NAMED_ENTITIES.put("euro", 8364);
        NAMED_ENTITIES.put("excl", 33);
        NAMED_ENTITIES.put("exist", 8707);
        NAMED_ENTITIES.put("female", 9792);
        NAMED_ENTITIES.put("fnof", 402);
        NAMED_ENTITIES.put("forall", 8704);
        NAMED_ENTITIES.put("frac12", 189);
        NAMED_ENTITIES.put("frac14", 188);
        NAMED_ENTITIES.put("frac34", 190);
        NAMED_ENTITIES.put("frasl", 8260);
        NAMED_ENTITIES.put("Gamma", 915);
        NAMED_ENTITIES.put("gamma", 947);
        NAMED_ENTITIES.put("ge", 8805);
        NAMED_ENTITIES.put("grave", 96);
        NAMED_ENTITIES.put("GT", 62);
        NAMED_ENTITIES.put("gt", 62);
        NAMED_ENTITIES.put("hArr", 8660);
        NAMED_ENTITIES.put("harr", 8596);
        NAMED_ENTITIES.put("Hat", 94);
        NAMED_ENTITIES.put("hearts", 9829);
        NAMED_ENTITIES.put("hellip", 8230);
        NAMED_ENTITIES.put("Iacute", 205);
        NAMED_ENTITIES.put("iacute", 237);
        NAMED_ENTITIES.put("Icirc", 206);
        NAMED_ENTITIES.put("icirc", 238);
        NAMED_ENTITIES.put("iexcl", 161);
        NAMED_ENTITIES.put("Igrave", 204);
        NAMED_ENTITIES.put("igrave", 236);
        NAMED_ENTITIES.put("image", 8465);
        NAMED_ENTITIES.put("infin", 8734);
        NAMED_ENTITIES.put("int", 8747);
        NAMED_ENTITIES.put("Iota", 921);
        NAMED_ENTITIES.put("iota", 953);
        NAMED_ENTITIES.put("iquest", 191);
        NAMED_ENTITIES.put("isin", 8712);
        NAMED_ENTITIES.put("Iuml", 207);
        NAMED_ENTITIES.put("iuml", 239);
        NAMED_ENTITIES.put("Kappa", 922);
        NAMED_ENTITIES.put("kappa", 954);
        NAMED_ENTITIES.put("Lambda", 923);
        NAMED_ENTITIES.put("lambda", 955);
        NAMED_ENTITIES.put("lang", 9001);
        NAMED_ENTITIES.put("laquo", 171);
        NAMED_ENTITIES.put("lArr", 8656);
        NAMED_ENTITIES.put("larr", 8592);
        NAMED_ENTITIES.put("lceil", 8968);
        NAMED_ENTITIES.put("lcub", 123);
        NAMED_ENTITIES.put("ldquo", 8220);
        NAMED_ENTITIES.put("le", 8804);
        NAMED_ENTITIES.put("lfloor", 8970);
        NAMED_ENTITIES.put("lowast", 8727);
        NAMED_ENTITIES.put("lowbar", 95);
        NAMED_ENTITIES.put("loz", 9674);
        NAMED_ENTITIES.put("lpar", 40);
        NAMED_ENTITIES.put("lrm", 8206);
        NAMED_ENTITIES.put("lsaquo", 8249);
        NAMED_ENTITIES.put("lsqb", 91);
        NAMED_ENTITIES.put("lsquo", 8216);
        NAMED_ENTITIES.put("LT", 60);
        NAMED_ENTITIES.put("lt", 60);
        NAMED_ENTITIES.put("macr", 175);
        NAMED_ENTITIES.put("male", 9794);
        NAMED_ENTITIES.put("mdash", 8212);
        NAMED_ENTITIES.put("micro", 181);
        NAMED_ENTITIES.put("middot", 183);
        NAMED_ENTITIES.put("minus", 8722);
        NAMED_ENTITIES.put("Mu", 924);
        NAMED_ENTITIES.put("mu", 956);
        NAMED_ENTITIES.put("nabla", 8711);
        NAMED_ENTITIES.put("nbsp", 160);
        NAMED_ENTITIES.put("ndash", 8211);
        NAMED_ENTITIES.put("ne", 8800);
        NAMED_ENTITIES.put("NewLine", 10);
        NAMED_ENTITIES.put("ni", 8715);
        NAMED_ENTITIES.put("not", 172);
        NAMED_ENTITIES.put("notin", 8713);
        NAMED_ENTITIES.put("nsub", 8836);
        NAMED_ENTITIES.put("Ntilde", 209);
        NAMED_ENTITIES.put("ntilde", 241);
        NAMED_ENTITIES.put("Nu", 925);
        NAMED_ENTITIES.put("nu", 957);
        NAMED_ENTITIES.put("num", 35);
        NAMED_ENTITIES.put("Oacute", 211);
        NAMED_ENTITIES.put("oacute", 243);
        NAMED_ENTITIES.put("Ocirc", 212);
        NAMED_ENTITIES.put("ocirc", 244);
        NAMED_ENTITIES.put("OElig", 338);
        NAMED_ENTITIES.put("oelig", 339);
        NAMED_ENTITIES.put("Ograve", 210);
        NAMED_ENTITIES.put("ograve", 242);
        NAMED_ENTITIES.put("oline", 8254);
        NAMED_ENTITIES.put("Omega", 937);
        NAMED_ENTITIES.put("omega", 969);
        NAMED_ENTITIES.put("Omicron", 927);
        NAMED_ENTITIES.put("omicron", 959);
        NAMED_ENTITIES.put("oplus", 8853);
        NAMED_ENTITIES.put("or", 8744);
        NAMED_ENTITIES.put("ordf", 170);
        NAMED_ENTITIES.put("ordm", 186);
        NAMED_ENTITIES.put("Oslash", 216);
        NAMED_ENTITIES.put("oslash", 248);
        NAMED_ENTITIES.put("Otilde", 213);
        NAMED_ENTITIES.put("otilde", 245);
        NAMED_ENTITIES.put("otimes", 8855);
        NAMED_ENTITIES.put("Ouml", 214);
        NAMED_ENTITIES.put("ouml", 246);
        NAMED_ENTITIES.put("para", 182);
        NAMED_ENTITIES.put("part", 8706);
        NAMED_ENTITIES.put("percnt", 37);
        NAMED_ENTITIES.put("period", 46);
        NAMED_ENTITIES.put("permil", 8240);
        NAMED_ENTITIES.put("perp", 8869);
        NAMED_ENTITIES.put("Phi", 934);
        NAMED_ENTITIES.put("phi", 966);
        NAMED_ENTITIES.put("phone", 9742);
        NAMED_ENTITIES.put("Pi", 928);
        NAMED_ENTITIES.put("pi", 960);
        NAMED_ENTITIES.put("piv", 982);
        NAMED_ENTITIES.put("plus", 43);
        NAMED_ENTITIES.put("plusmn", 177);
        NAMED_ENTITIES.put("pound", 163);
        NAMED_ENTITIES.put("Prime", 8243);
        NAMED_ENTITIES.put("prime", 8242);
        NAMED_ENTITIES.put("prod", 8719);
        NAMED_ENTITIES.put("prop", 8733);
        NAMED_ENTITIES.put("Psi", 936);
        NAMED_ENTITIES.put("psi", 968);
        NAMED_ENTITIES.put("quest", 63);
        NAMED_ENTITIES.put("QUOT", 34);
        NAMED_ENTITIES.put("quot", 34);
        NAMED_ENTITIES.put("radic", 8730);
        NAMED_ENTITIES.put("rang", 9002);
        NAMED_ENTITIES.put("raquo", 187);
        NAMED_ENTITIES.put("rArr", 8658);
        NAMED_ENTITIES.put("rarr", 8594);
        NAMED_ENTITIES.put("rceil", 8969);
        NAMED_ENTITIES.put("rcub", 125);
        NAMED_ENTITIES.put("rdquo", 8221);
        NAMED_ENTITIES.put("real", 8476);
        NAMED_ENTITIES.put("REG", 174);
        NAMED_ENTITIES.put("reg", 174);
        NAMED_ENTITIES.put("rfloor", 8971);
        NAMED_ENTITIES.put("Rho", 929);
        NAMED_ENTITIES.put("rho", 961);
        NAMED_ENTITIES.put("rlm", 8207);
        NAMED_ENTITIES.put("rpar", 41);
        NAMED_ENTITIES.put("rsaquo", 8250);
        NAMED_ENTITIES.put("rsqb", 93);
        NAMED_ENTITIES.put("rsquo", 8217);
        NAMED_ENTITIES.put("sbquo", 8218);
        NAMED_ENTITIES.put("Scaron", 352);
        NAMED_ENTITIES.put("scaron", 353);
        NAMED_ENTITIES.put("sdot", 8901);
        NAMED_ENTITIES.put("sect", 167);
        NAMED_ENTITIES.put("semi", 59);
        NAMED_ENTITIES.put("shy", 173);
        NAMED_ENTITIES.put("Sigma", 931);
        NAMED_ENTITIES.put("sigma", 963);
        NAMED_ENTITIES.put("sigmaf", 962);
        NAMED_ENTITIES.put("sim", 8764);
        NAMED_ENTITIES.put("sol", 47);
        NAMED_ENTITIES.put("spades", 9824);
        NAMED_ENTITIES.put("star", 9734);
        NAMED_ENTITIES.put("sub", 8834);
        NAMED_ENTITIES.put("sube", 8838);
        NAMED_ENTITIES.put("sum", 8721);
        NAMED_ENTITIES.put("sup", 8835);
        NAMED_ENTITIES.put("sup1", 185);
        NAMED_ENTITIES.put("sup2", 178);
        NAMED_ENTITIES.put("sup3", 179);
        NAMED_ENTITIES.put("supe", 8839);
        NAMED_ENTITIES.put("szlig", 223);
        NAMED_ENTITIES.put("Tab", 9);
        NAMED_ENTITIES.put("Tau", 932);
        NAMED_ENTITIES.put("tau", 964);
        NAMED_ENTITIES.put("there4", 8756);
        NAMED_ENTITIES.put("Theta", 920);
        NAMED_ENTITIES.put("theta", 952);
        NAMED_ENTITIES.put("thetasym", 977);
        NAMED_ENTITIES.put("thinsp", 8201);
        NAMED_ENTITIES.put("THORN", 222);
        NAMED_ENTITIES.put("thorn", 254);
        NAMED_ENTITIES.put("tilde", 732);
        NAMED_ENTITIES.put("times", 215);
        NAMED_ENTITIES.put("trade", 8482);
        NAMED_ENTITIES.put("Uacute", 218);
        NAMED_ENTITIES.put("uacute", 250);
        NAMED_ENTITIES.put("uArr", 8657);
        NAMED_ENTITIES.put("uarr", 8593);
        NAMED_ENTITIES.put("Ucirc", 219);
        NAMED_ENTITIES.put("ucirc", 251);
        NAMED_ENTITIES.put("Ugrave", 217);
        NAMED_ENTITIES.put("ugrave", 249);
        NAMED_ENTITIES.put("uml", 168);
        NAMED_ENTITIES.put("upsih", 978);
        NAMED_ENTITIES.put("Upsilon", 933);
        NAMED_ENTITIES.put("upsilon", 965);
        NAMED_ENTITIES.put("Uuml", 220);
        NAMED_ENTITIES.put("uuml", 252);
        NAMED_ENTITIES.put("verbar", 124);
        NAMED_ENTITIES.put("weierp", 8472);
        NAMED_ENTITIES.put("Xi", 926);
        NAMED_ENTITIES.put("xi", 958);
        NAMED_ENTITIES.put("Yacute", 221);
        NAMED_ENTITIES.put("yacute", 253);
        NAMED_ENTITIES.put("yen", 165);
        NAMED_ENTITIES.put("Yuml", 376);
        NAMED_ENTITIES.put("yuml", 255);
        NAMED_ENTITIES.put("ZeroWidthSpace", 8203);
        NAMED_ENTITIES.put("Zeta", 918);
        NAMED_ENTITIES.put("zeta", 950);
        NAMED_ENTITIES.put("zwj", 8205);
        NAMED_ENTITIES.put("zwnj", 8204);
    }

    // Longest entity reference considered, including "&" and ";". Anything
    // longer cannot be a valid entity and is left as-is, which also keeps
    // scanning linear on adversarial input.
    private static final int MAX_ENTITY_LENGTH = 32;

    /**
     * Cleans an imported recipe title for display: strips emoji and other
     * pictographs, hashtags, @mentions, repeated punctuation, and decorative
     * separators, and collapses whitespace. Casing is only fixed when the
     * whole title is upper-case. Meaningful characters such as the slash in
     * "1/2", "&amp;", and apostrophes are preserved. If cleaning would leave
     * nothing readable, the original title is returned unchanged so an import
     * never ends up nameless.
     */
    static String cleanImportedTitle(String title) {
        if (title == null) return "";
        String original = collapseTitleWhitespace(title);
        if (original.isEmpty()) return "";

        StringBuilder out = new StringBuilder(title.length());
        int i = 0;
        while (i < title.length()) {
            int cp = title.codePointAt(i);
            int width = Character.charCount(cp);
            int nextIndex = i + width;
            int nextCp = nextIndex < title.length() ? title.codePointAt(nextIndex) : -1;

            // Hashtags and @mentions are dropped as whole tokens. A "#" before
            // a digit (as in "#1 recipe") and an "@" inside a word (as in an
            // email address) are not social tokens and are kept.
            if ((cp == '#' || cp == '@') && nextCp != -1
                    && (Character.isLetter(nextCp) || nextCp == '_'
                            || (cp == '@' && Character.isDigit(nextCp)))) {
                int last = lastNonSpaceCodePoint(out);
                boolean atBoundary = last == -1 || out.charAt(out.length() - 1) == ' '
                        || last == '(' || last == '[' || last == '{' || last == ':'
                        || last == ';' || last == ',';
                if (cp == '#' || atBoundary) {
                    int end = nextIndex;
                    while (end < title.length()) {
                        int tokenCp = title.codePointAt(end);
                        int tokenType = Character.getType(tokenCp);
                        if (Character.isLetterOrDigit(tokenCp) || tokenCp == '_'
                                || tokenType == Character.NON_SPACING_MARK
                                || tokenType == Character.COMBINING_SPACING_MARK) {
                            end += Character.charCount(tokenCp);
                        } else if (cp == '@' && tokenCp == '.' && end + 1 < title.length()
                                && Character.isLetterOrDigit(title.codePointAt(end + 1))) {
                            end++;
                        } else {
                            break;
                        }
                    }
                    appendTitleSpace(out);
                    i = end;
                    continue;
                }
            }

            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                appendTitleSpace(out);
                i = nextIndex;
                continue;
            }
            int type = Character.getType(cp);
            if (type == Character.CONTROL || type == Character.FORMAT) {
                i = nextIndex;
                continue;
            }
            if (isDecorativeSymbol(cp) || isDecorativeSeparator(cp)) {
                appendTitleSpace(out);
                i = nextIndex;
                continue;
            }

            if (cp == '-' || cp == '/') {
                // Keep a hyphen/slash only when it joins two words or numbers
                // ("stir-fry", "1/2", "10 - 15"); spaced or repeated ones are
                // decorative separators.
                int prevCp = i > 0 ? title.codePointBefore(i) : -1;
                int followingIndex = skipTitleWhitespace(title, nextIndex);
                int followingCp = followingIndex < title.length()
                        ? title.codePointAt(followingIndex) : -1;
                int prevNonSpace = lastNonSpaceCodePoint(out);
                boolean joined = Character.isLetterOrDigit(prevCp)
                        && Character.isLetterOrDigit(nextCp);
                boolean numberRange = Character.isDigit(prevNonSpace)
                        && Character.isDigit(followingCp);
                if (joined || numberRange) {
                    trimTitleTrailingSpace(out);
                    out.append((char) cp);
                    i = numberRange && !joined ? followingIndex : nextIndex;
                } else {
                    appendTitleSpace(out);
                    i = nextIndex;
                }
                continue;
            }

            if (cp == '\'' || cp == '’') {
                int prevCp = i > 0 ? title.codePointBefore(i) : -1;
                if (Character.isLetter(prevCp) && Character.isLetter(nextCp)) {
                    out.appendCodePoint(cp);
                } else {
                    appendTitleSpace(out);
                }
                i = nextIndex;
                continue;
            }

            if (cp == '"' || cp == '“' || cp == '”' || cp == '„' || cp == '‘') {
                appendTitleSpace(out);
                i = nextIndex;
                continue;
            }

            if (cp == '&' || cp == '+') {
                if (lastNonSpaceCodePoint(out) != cp) {
                    out.append((char) cp);
                }
                i = nextIndex;
                continue;
            }

            int punctuation = cp == '…' ? '.' : cp;
            if (punctuation == '!' || punctuation == '?' || punctuation == '.'
                    || punctuation == ',' || punctuation == ':' || punctuation == ';') {
                int last = lastNonSpaceCodePoint(out);
                boolean repeated = last == punctuation
                        || ((last == '!' || last == '?')
                                && (punctuation == '!' || punctuation == '?'));
                if (!repeated) {
                    trimTitleTrailingSpace(out);
                    out.append((char) punctuation);
                }
                i = nextIndex;
                continue;
            }

            if (cp == '#' || cp == '@') {
                int prevCp = i > 0 ? title.codePointBefore(i) : -1;
                if (Character.isLetterOrDigit(prevCp) || Character.isDigit(nextCp)) {
                    out.append((char) cp);
                } else {
                    appendTitleSpace(out);
                }
                i = nextIndex;
                continue;
            }

            out.appendCodePoint(cp);
            i = nextIndex;
        }

        String cleaned = tidyImportedTitle(out.toString());
        boolean hasLetterOrDigit = false;
        boolean hasLetter = false;
        boolean hasLowerCase = false;
        for (int j = 0; j < cleaned.length();) {
            int cp = cleaned.codePointAt(j);
            if (Character.isLetterOrDigit(cp)) hasLetterOrDigit = true;
            if (Character.isLetter(cp)) hasLetter = true;
            if (Character.isLowerCase(cp)) hasLowerCase = true;
            j += Character.charCount(cp);
        }
        if (!hasLetterOrDigit) {
            return original;
        }
        if (hasLetter && !hasLowerCase) {
            return titleCaseImportedTitle(cleaned);
        }
        return cleaned;
    }

    private static boolean isDecorativeSymbol(int cp) {
        // Degree and ordinal signs are symbols but carry meaning ("350°F").
        if (cp == 0x00B0 || cp == 0x00AA || cp == 0x00BA) return false;
        if (cp >= 0x1F000 && cp <= 0x1FAFF) return true; // emoji and pictographs
        if (cp >= 0x2190 && cp <= 0x2BFF) return true; // arrows, dingbats, stars
        if (cp >= 0x2300 && cp <= 0x23FF) return true; // miscellaneous technical
        if (cp >= 0xFE00 && cp <= 0xFE0F) return true; // variation selectors
        if (cp == 0x200D || cp == 0x20E3 || cp == 0x203C || cp == 0x2049
                || cp == 0x2122 || cp == 0x2139 || cp == 0x3030 || cp == 0x303D
                || cp == 0x3297 || cp == 0x3299) return true;
        return Character.getType(cp) == Character.OTHER_SYMBOL;
    }

    private static boolean isDecorativeSeparator(int cp) {
        return cp == '|' || cp == '•' || cp == '·' || cp == '~' || cp == '*'
                || cp == '=' || cp == '^' || cp == '\\' || cp == '_' || cp == '`'
                || cp == '<' || cp == '>' || cp == '—' || cp == '–' || cp == '―'
                || cp == '«' || cp == '»' || cp == '‹' || cp == '›' || cp == '¦';
    }

    /** Collapses spacing, drops empty brackets, and trims edge punctuation. */
    private static String tidyImportedTitle(String text) {
        String result = collapseTitleWhitespace(text);
        for (int pass = 0; pass < 3; pass++) {
            String before = result;
            result = result.replace("()", "").replace("[]", "").replace("{}", "")
                    .replace("( )", "").replace("[ ]", "").replace("{ }", "");
            StringBuilder spaced = new StringBuilder(result.length());
            for (int i = 0; i < result.length(); i++) {
                char c = result.charAt(i);
                if (c == ' ' && i + 1 < result.length()) {
                    char next = result.charAt(i + 1);
                    char prev = spaced.length() > 0 ? spaced.charAt(spaced.length() - 1) : 0;
                    if (next == '.' || next == ',' || next == '!' || next == '?'
                            || next == ':' || next == ';' || next == ')' || next == ']'
                            || next == '}' || prev == '(' || prev == '[' || prev == '{') {
                        continue;
                    }
                }
                // Collapse punctuation runs left behind once spaces are gone.
                if ((c == '!' || c == '?' || c == '.' || c == ',' || c == ':' || c == ';')
                        && spaced.length() > 0) {
                    char prev = spaced.charAt(spaced.length() - 1);
                    if (prev == c || ((prev == '!' || prev == '?') && (c == '!' || c == '?'))) {
                        continue;
                    }
                }
                spaced.append(c);
            }
            result = collapseTitleWhitespace(spaced.toString());
            result = trimImportedTitleEdges(result);
            result = unwrapImportedTitleBrackets(result);
            if (result.equals(before)) break;
        }
        return result;
    }

    private static String trimImportedTitleEdges(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && ".,!?:;-)]}>/'\"".indexOf(text.charAt(start)) >= 0) start++;
        while (end > start && ".,:;-<([{'\"".indexOf(text.charAt(end - 1)) >= 0) end--;
        return collapseTitleWhitespace(text.substring(start, end));
    }

    private static String unwrapImportedTitleBrackets(String text) {
        String result = text;
        while (result.length() >= 2) {
            char open = result.charAt(0);
            char close = open == '(' ? ')' : open == '[' ? ']' : open == '{' ? '}' : 0;
            if (close == 0 || result.charAt(result.length() - 1) != close) break;
            int depth = 0;
            boolean wrapsWholeTitle = true;
            for (int i = 0; i < result.length(); i++) {
                char c = result.charAt(i);
                if (c == open) depth++;
                if (c == close) depth--;
                if (depth == 0 && i < result.length() - 1) {
                    wrapsWholeTitle = false;
                    break;
                }
            }
            if (!wrapsWholeTitle || depth != 0) break;
            result = collapseTitleWhitespace(result.substring(1, result.length() - 1));
            result = trimImportedTitleEdges(result);
        }
        return result;
    }

    private static String titleCaseImportedTitle(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(lower.length());
        boolean capitalizeNext = true;
        int previousCp = -1;
        for (int i = 0; i < lower.length();) {
            int cp = lower.codePointAt(i);
            if (previousCp == '°' && Character.isLetter(cp)) {
                // Keep temperature units upper-case ("350°F", not "350°f").
                out.appendCodePoint(Character.toUpperCase(cp));
                capitalizeNext = false;
            } else if (capitalizeNext && Character.isLetter(cp)) {
                out.appendCodePoint(Character.toTitleCase(cp));
                capitalizeNext = false;
            } else {
                out.appendCodePoint(cp);
                capitalizeNext = cp == ' ' || cp == '-' || cp == '/' || cp == '('
                        || cp == '[' || cp == '{' || cp == '&';
            }
            previousCp = cp;
            i += Character.charCount(cp);
        }
        return out.toString();
    }

    private static String collapseTitleWhitespace(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                appendTitleSpace(out);
            } else {
                out.appendCodePoint(cp);
            }
            i += Character.charCount(cp);
        }
        return out.toString().trim();
    }

    private static void appendTitleSpace(StringBuilder out) {
        if (out.length() > 0 && out.charAt(out.length() - 1) != ' ') {
            out.append(' ');
        }
    }

    private static void trimTitleTrailingSpace(StringBuilder out) {
        if (out.length() > 0 && out.charAt(out.length() - 1) == ' ') {
            out.setLength(out.length() - 1);
        }
    }

    private static int lastNonSpaceCodePoint(StringBuilder out) {
        int end = out.length();
        if (end > 0 && out.charAt(end - 1) == ' ') end--;
        return end > 0 ? Character.codePointBefore(out, end) : -1;
    }

    private static int skipTitleWhitespace(String text, int from) {
        int i = from;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            if (!Character.isWhitespace(cp) && !Character.isSpaceChar(cp)) break;
            i += Character.charCount(cp);
        }
        return i;
    }

    private static String cleanHtmlTextPreservingNewlines(String text) {
        return cleanHtmlTextInternal(text, true);
    }

    static String cleanHtmlText(String text) {
        return cleanHtmlTextInternal(text, false);
    }

    /**
     * Strips real HTML tags and decodes HTML entities (named, decimal, and
     * hex) in a single linear pass. Decoded text is never rescanned, so
     * double-encoded input such as {@code &amp;#39;} decodes once to
     * {@code &#39;}, and {@code &lt;b&gt;} stays literal text instead of
     * being treated as a tag. Malformed or unknown entities (missing
     * semicolon, bad digits, out-of-range code points) are left as-is, as is
     * a stray {@code <} that does not start a real tag, e.g. "1 < 2".
     * Whitespace runs collapse to one space; when {@code preserveNewlines}
     * is set, line breaks (including {@code &#10;} and {@code <br>}) are
     * kept, with at most one blank line.
     */
    private static String cleanHtmlTextInternal(String text, boolean preserveNewlines) {
        if (text == null || text.isEmpty()) return "";
        StringBuilder out = new StringBuilder(text.length());
        int lastGreaterThan = text.lastIndexOf('>');
        boolean pendingSpace = false;
        int pendingNewlines = 0;
        // 0 = last break was content, 1 = literal newline, 2 = <br>/</p> tag.
        // A source newline next to a line-break tag is formatting, not an
        // extra blank line, and vice versa.
        int lastBreakSource = 0;
        boolean swallowLineFeed = false;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '<' && i < lastGreaterThan) {
                int tagEnd = scanTagEnd(text, i);
                if (tagEnd >= 0) {
                    if (preserveNewlines && isLineBreakTag(text, i)) {
                        if (lastBreakSource != 1) {
                            pendingNewlines = Math.min(2, pendingNewlines + 1);
                        }
                        pendingSpace = false;
                        lastBreakSource = 2;
                    } else if (pendingNewlines == 0) {
                        pendingSpace = true;
                    }
                    swallowLineFeed = false;
                    i = tagEnd + 1;
                    continue;
                }
            }

            int codePoint;
            if (c == '&') {
                int[] entity = scanEntity(text, i);
                if (entity != null) {
                    codePoint = entity[0];
                    i = entity[1];
                } else {
                    codePoint = '&';
                    i++;
                }
            } else {
                codePoint = text.codePointAt(i);
                i += Character.charCount(codePoint);
            }

            if (codePoint == '\n' && swallowLineFeed) {
                swallowLineFeed = false;
                continue;
            }
            swallowLineFeed = codePoint == '\r';

            if (codePoint == '\n' || codePoint == '\r'
                    || codePoint == 0x2028 || codePoint == 0x2029) {
                if (preserveNewlines) {
                    if (lastBreakSource != 2) {
                        pendingNewlines = Math.min(2, pendingNewlines + 1);
                    }
                    pendingSpace = false;
                    lastBreakSource = 1;
                } else if (pendingNewlines == 0) {
                    pendingSpace = true;
                }
                continue;
            }
            if (codePoint == 0x200B || codePoint == 0xFEFF) {
                continue; // zero-width space / BOM: drop without adding a space
            }
            if (isSpaceLike(codePoint)) {
                if (pendingNewlines == 0) {
                    pendingSpace = true;
                }
                continue;
            }

            if (out.length() > 0) {
                if (pendingNewlines > 0) {
                    for (int n = 0; n < pendingNewlines; n++) {
                        out.append('\n');
                    }
                } else if (pendingSpace) {
                    out.append(' ');
                }
            }
            pendingNewlines = 0;
            pendingSpace = false;
            lastBreakSource = 0;
            out.append(Character.toChars(codePoint));
        }
        return out.toString();
    }

    private static boolean isSpaceLike(int codePoint) {
        return Character.isWhitespace(codePoint)
                || codePoint == 0x00A0 // no-break space
                || codePoint == 0x2007 // figure space
                || codePoint == 0x202F; // narrow no-break space
    }

    /**
     * If a real tag starts at {@code start} ({@code <name ...>},
     * {@code </name>}, {@code <!...>}, {@code <?...>}), returns the index of
     * its closing {@code >}; otherwise returns -1 so the {@code <} is kept
     * as literal text. A {@code <} before the closing {@code >} means this
     * was not a tag after all.
     */
    private static int scanTagEnd(String text, int start) {
        int i = start + 1;
        if (i >= text.length()) return -1;
        char first = text.charAt(i);
        if (first == '/') {
            i++;
            if (i >= text.length() || !isAsciiLetter(text.charAt(i))) return -1;
        } else if (first == '!' || first == '?') {
            i++;
        } else if (!isAsciiLetter(first)) {
            return -1;
        }
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '>') return i;
            if (c == '<') return -1;
            i++;
        }
        return -1;
    }

    private static boolean isLineBreakTag(String text, int start) {
        int i = start + 1;
        boolean closing = i < text.length() && text.charAt(i) == '/';
        if (closing) i++;
        int nameStart = i;
        while (i < text.length() && isAsciiLetterOrDigit(text.charAt(i))) {
            i++;
        }
        String name = text.substring(nameStart, i).toLowerCase(Locale.ROOT);
        return name.equals("br") || (closing && name.equals("p"));
    }

    /**
     * If a valid entity reference starts at {@code start}, returns
     * {codePoint, index just past the ';'}; otherwise returns null and the
     * caller leaves the text as-is. Numeric references to NUL, C0/C1
     * controls (other than tab/newline/form feed), surrogates, or values
     * above U+10FFFF are treated as malformed.
     */
    private static int[] scanEntity(String text, int start) {
        int limit = Math.min(text.length(), start + MAX_ENTITY_LENGTH);
        int i = start + 1;
        if (i >= limit) return null;
        if (text.charAt(i) == '#') {
            i++;
            boolean hex = i < limit && (text.charAt(i) == 'x' || text.charAt(i) == 'X');
            if (hex) i++;
            int digitStart = i;
            long value = 0;
            boolean tooBig = false;
            while (i < limit) {
                int digit = asciiDigitValue(text.charAt(i), hex);
                if (digit < 0) break;
                if (!tooBig) {
                    value = value * (hex ? 16 : 10) + digit;
                    tooBig = value > Character.MAX_CODE_POINT;
                }
                i++;
            }
            if (i == digitStart || i >= text.length() || text.charAt(i) != ';') return null;
            if (tooBig || value == 0
                    || (value < 0x20 && value != '\t' && value != '\n'
                            && value != '\f' && value != '\r')
                    || (value >= 0x7F && value <= 0x9F)
                    || (value >= Character.MIN_SURROGATE && value <= Character.MAX_SURROGATE)) {
                return null;
            }
            return new int[]{(int) value, i + 1};
        }
        if (!isAsciiLetter(text.charAt(i))) return null;
        int nameStart = i;
        while (i < limit && isAsciiLetterOrDigit(text.charAt(i))) {
            i++;
        }
        if (i >= text.length() || text.charAt(i) != ';') return null;
        Integer codePoint = NAMED_ENTITIES.get(text.substring(nameStart, i));
        return codePoint == null ? null : new int[]{codePoint, i + 1};
    }

    private static boolean isAsciiLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isAsciiLetterOrDigit(char c) {
        return isAsciiLetter(c) || (c >= '0' && c <= '9');
    }

    private static int asciiDigitValue(char c, boolean hex) {
        if (c >= '0' && c <= '9') return c - '0';
        if (hex && c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (hex && c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }

    public static String mapWebCategoryToAppCategory(String webCategory) {
        if (webCategory == null || webCategory.trim().isEmpty()) return "Main Course";
        String lower = webCategory.toLowerCase(Locale.ROOT);
        if (lower.contains("breakfast") || lower.contains("brunch") || lower.contains("poha")
                || lower.contains("upma") || lower.contains("idli") || lower.contains("dosa")
                || lower.contains("paratha")) return "Breakfast";
        if (lower.contains("snack") || lower.contains("appetizer") || lower.contains("starter")
                || lower.contains("samosa") || lower.contains("pakora") || lower.contains("chaat")) return "Snacks";
        if (lower.contains("dessert") || lower.contains("sweet") || lower.contains("cake")
                || lower.contains("mithai") || lower.contains("kheer") || lower.contains("halwa")
                || lower.contains("ladoo") || lower.contains("gulab jamun") || lower.contains("barfi")) return "Sweets";
        if (lower.contains("drink") || lower.contains("beverage") || lower.contains("smoothie")
                || lower.contains("tea") || lower.contains("chai") || lower.contains("coffee")
                || lower.contains("lassi") || lower.contains("juice") || lower.contains("milkshake")) return "Beverages";
        if (lower.contains("side") || lower.contains("salad") || lower.contains("chutney")
                || lower.contains("raita") || lower.contains("achar")) return "Side Dish";
        return "Main Course";
    }
}
