// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LinkParserUtil {

    public static final String SOURCE_LOCAL = "LOCAL";
    public static final String SOURCE_YOUTUBE = "YOUTUBE";
    public static final String SOURCE_INSTAGRAM = "INSTAGRAM";
    public static final String EMBED_APP_ORIGIN = "https://com.example.annapurna";

    private static final Pattern URL_PATTERN = Pattern.compile("(https?://\\S+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BARE_SOCIAL_URL_PATTERN = Pattern.compile(
            "(?<![A-Za-z0-9._/-])((?:www\\.|m\\.|music\\.)?(?:youtube\\.com|youtu\\.be|instagram\\.com)(?![A-Za-z0-9-]|\\.[A-Za-z0-9])(?:/\\S*)?)",
            Pattern.CASE_INSENSITIVE
    );
    // Real YouTube video IDs are exactly 11 characters.
    private static final Pattern SAFE_YOUTUBE_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");
    private static final Pattern INSTAGRAM_CODE = Pattern.compile("^[A-Za-z0-9_-]{5,64}$");
    private static final Pattern INSTAGRAM_USERNAME = Pattern.compile("^[A-Za-z0-9._]{1,30}$");

    private static final Set<String> YOUTUBE_HOSTS = new HashSet<>(Arrays.asList(
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "music.youtube.com",
            "youtube-nocookie.com",
            "www.youtube-nocookie.com"
    ));
    private static final Set<String> YOUTU_BE_HOSTS = new HashSet<>(Arrays.asList(
            "youtu.be",
            "www.youtu.be"
    ));
    private static final Set<String> INSTAGRAM_HOSTS = new HashSet<>(Arrays.asList(
            "instagram.com",
            "www.instagram.com",
            "m.instagram.com"
    ));
    private static final Set<String> ALLOWED_EMBED_HOSTS = new HashSet<>(Arrays.asList(
            "youtube-nocookie.com",
            "www.youtube-nocookie.com",
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "consent.youtube.com",
            "youtu.be",
            "instagram.com",
            "www.instagram.com"
    ));
    private static final Set<String> TRACKING_PARAMS = new HashSet<>(Arrays.asList(
            "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "yclid", "twclid",
            "mc_cid", "mc_eid", "igsh", "igshid", "si", "feature", "ref", "ref_src",
            "ref_url", "_ga", "_gl", "li_fat_id", "vero_id", "rb_clickid", "s_cid",
            "mkt_tok", "pk_campaign", "pk_kwd", "piwik_campaign", "spm", "share_id",
            "trk", "trkcampaign", "hmb_campaign", "hmb_medium", "hmb_source"
    ));

    // Extract raw HTTP/HTTPS URL (or bare YouTube/Instagram link) from text shared by external apps
    public static String extractUrl(String text) {
        if (text == null) return "";
        Matcher matcher = URL_PATTERN.matcher(text);
        if (matcher.find()) {
            return trimTrailingPunctuation(matcher.group(1));
        }
        Matcher bareMatcher = BARE_SOCIAL_URL_PATTERN.matcher(text);
        if (bareMatcher.find()) {
            return "https://" + trimTrailingPunctuation(bareMatcher.group(1));
        }
        return text.trim();
    }

    /**
     * Strip punctuation that belongs to the surrounding share text, not the URL.
     * Closing brackets are only stripped when unbalanced, so a URL that legitimately
     * ends in a balanced ")" (e.g. a wiki title) keeps it.
     */
    private static String trimTrailingPunctuation(String raw) {
        if (raw == null) return "";
        int end = raw.length();
        while (end > 0) {
            char c = raw.charAt(end - 1);
            if (c == '.' || c == ',' || c == ';' || c == ':' || c == '!' || c == '?'
                    || c == '"' || c == '\'' || c == '…' || c == '’' || c == '”'
                    || c == '»' || c == '*' || c == '`' || c == '|') {
                end--;
            } else if (c == ')' && countChar(raw, end, ')') > countChar(raw, end, '(')) {
                end--;
            } else if (c == ']' && countChar(raw, end, ']') > countChar(raw, end, '[')) {
                end--;
            } else if (c == '}' && countChar(raw, end, '}') > countChar(raw, end, '{')) {
                end--;
            } else if (c == '>' && countChar(raw, end, '>') > countChar(raw, end, '<')) {
                end--;
            } else {
                break;
            }
        }
        return raw.substring(0, end);
    }

    private static int countChar(String text, int end, char target) {
        int count = 0;
        for (int i = 0; i < end; i++) {
            if (text.charAt(i) == target) count++;
        }
        return count;
    }

    /**
     * Canonical form to store for a pasted/shared link:
     * <ul>
     *   <li>YouTube video (watch, youtu.be, shorts, live, mobile, music, embed)
     *       -&gt; {@code https://www.youtube.com/watch?v=<id>}</li>
     *   <li>Instagram post/reel/TV -&gt; {@code https://www.instagram.com/<type>/<code>/}
     *       ({@code reels} is canonicalised to {@code reel})</li>
     *   <li>Other web links keep their path and meaningful query parameters, with
     *       tracking parameters (utm_*, fbclid, igsh, si, ...) removed.</li>
     *   <li>YouTube/Instagram links that do not point at a specific video or post
     *       (channel, profile, search, playlist, explore, ...) return "" so they are
     *       never stored as a recipe video; see {@link #isUnsupportedSocialUrl}.</li>
     *   <li>Local {@code content://}/{@code file://} paths and plain text pass through.</li>
     * </ul>
     */
    public static String normalizeWebUrl(String rawUrl) {
        String extracted = extractUrl(rawUrl);
        if (extracted.isEmpty()) return "";
        String lower = extracted.toLowerCase(Locale.ROOT);
        if (lower.startsWith("content://") || lower.startsWith("file://")) {
            return extracted;
        }
        URI uri = parseWebUri(extracted);
        if (uri == null) {
            return extracted;
        }
        String host = hostOf(uri);
        if (isYouTubeHost(host)) {
            String videoId = extractYouTubeIdFromUri(uri, host);
            return videoId != null ? getCanonicalYouTubeUrl(videoId) : "";
        }
        if (INSTAGRAM_HOSTS.contains(host)) {
            String canonical = canonicalInstagramUrlFromUri(uri);
            return canonical != null ? canonical : "";
        }
        return rebuildWithoutTrackingParams(uri, host);
    }

    // Determine platform source type from the exact host, never a substring of the URL
    public static String detectSource(String url) {
        URI uri = parseWebUri(url);
        if (uri == null) {
            return SOURCE_LOCAL;
        }
        String host = hostOf(uri);
        if (isYouTubeHost(host)) {
            return SOURCE_YOUTUBE;
        }
        if (INSTAGRAM_HOSTS.contains(host)) {
            return SOURCE_INSTAGRAM;
        }
        return SOURCE_LOCAL;
    }

    public static boolean isValidYouTubeVideoUrl(String url) {
        URI uri = parseWebUri(url);
        return uri != null && isYouTubeHost(hostOf(uri))
                && extractYouTubeIdFromUri(uri, hostOf(uri)) != null;
    }

    public static boolean isValidInstagramPostUrl(String url) {
        URI uri = parseWebUri(url);
        return uri != null && INSTAGRAM_HOSTS.contains(hostOf(uri))
                && canonicalInstagramUrlFromUri(uri) != null;
    }

    /**
     * True for a YouTube/Instagram link that does not point at one specific video or
     * post (channel, profile, search results, playlist, explore, stories, a malformed
     * video ID, ...). Callers should reject these with a clear message instead of
     * storing or trying to import them.
     */
    public static boolean isUnsupportedSocialUrl(String url) {
        URI uri = parseWebUri(url);
        if (uri == null) {
            return false;
        }
        String host = hostOf(uri);
        if (isYouTubeHost(host)) {
            return extractYouTubeIdFromUri(uri, host) == null;
        }
        if (INSTAGRAM_HOSTS.contains(host)) {
            return canonicalInstagramUrlFromUri(uri) == null;
        }
        return false;
    }

    /**
     * Allowlist check for WebView top-level/frame navigation URLs inside embedded players.
     */
    public static boolean isAllowedEmbedUri(String url) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        try {
            URI uri = URI.create(url.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return false;
            }
            if (!"https".equalsIgnoreCase(scheme)) {
                return false;
            }
            return ALLOWED_EMBED_HOSTS.contains(host.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // Extract YouTube video ID from watch, youtu.be, Shorts, live, mobile, music, or embed URLs
    public static String extractYouTubeId(String url) {
        URI uri = parseWebUri(url);
        if (uri == null || !isYouTubeHost(hostOf(uri))) {
            return null;
        }
        return extractYouTubeIdFromUri(uri, hostOf(uri));
    }

    private static String extractYouTubeIdFromUri(URI uri, String host) {
        List<String> segments = pathSegments(uri);
        if (YOUTU_BE_HOSTS.contains(host)) {
            return segments.size() == 1 ? validYouTubeIdOrNull(segments.get(0)) : null;
        }
        if (segments.size() == 1 && "watch".equalsIgnoreCase(segments.get(0))) {
            return validYouTubeIdOrNull(queryParam(uri, "v"));
        }
        if (segments.size() == 2) {
            String type = segments.get(0).toLowerCase(Locale.ROOT);
            if (type.equals("shorts") || type.equals("live") || type.equals("embed")
                    || type.equals("v") || type.equals("videos")) {
                return validYouTubeIdOrNull(segments.get(1));
            }
        }
        return null;
    }

    private static String validYouTubeIdOrNull(String candidate) {
        return candidate != null && SAFE_YOUTUBE_ID.matcher(candidate).matches() ? candidate : null;
    }

    public static String getCanonicalYouTubeUrl(String videoId) {
        if (videoId == null || !SAFE_YOUTUBE_ID.matcher(videoId).matches()) return null;
        return "https://www.youtube.com/watch?v=" + videoId;
    }

    public static String getYouTubeOEmbedUrl(String rawUrl, String langTag) {
        String videoId = extractYouTubeId(rawUrl);
        if (videoId == null) return null;
        String hl = (langTag != null && !langTag.trim().isEmpty()) ? langTag.trim() : "en";
        try {
            return "https://www.youtube.com/oembed?url="
                    + URLEncoder.encode(getCanonicalYouTubeUrl(videoId), StandardCharsets.UTF_8.name())
                    + "&format=json&hl=" + hl;
        } catch (UnsupportedEncodingException e) {
            return null;
        }
    }

    public static String getYouTubeOEmbedUrl(String rawUrl) {
        return getYouTubeOEmbedUrl(rawUrl, "en");
    }

    // Build HQ YouTube thumbnail image URL
    public static String getYouTubeThumbnailUrl(String videoId) {
        if (videoId == null || !SAFE_YOUTUBE_ID.matcher(videoId).matches()) return null;
        return "https://img.youtube.com/vi/" + videoId + "/hqdefault.jpg";
    }

    /**
     * Canonical Instagram post/reel/TV URL, "" for an Instagram link that is not a
     * specific post (profile, explore, stories, ...), or the cleaned URL unchanged
     * for non-Instagram links.
     */
    public static String buildCleanInstagramPostUrl(String url) {
        URI uri = parseWebUri(url);
        if (uri != null && INSTAGRAM_HOSTS.contains(hostOf(uri))) {
            String canonical = canonicalInstagramUrlFromUri(uri);
            return canonical != null ? canonical : "";
        }
        return normalizeWebUrl(url);
    }

    private static String canonicalInstagramUrlFromUri(URI uri) {
        List<String> segments = pathSegments(uri);
        // Allow a trailing embed path on a stored/copied embed URL.
        if (segments.size() >= 3 && "embed".equalsIgnoreCase(segments.get(segments.size() - 1))) {
            segments = segments.subList(0, segments.size() - 1);
        } else if (segments.size() >= 4
                && "embed".equalsIgnoreCase(segments.get(segments.size() - 2))
                && "captioned".equalsIgnoreCase(segments.get(segments.size() - 1))) {
            segments = segments.subList(0, segments.size() - 2);
        }

        String type = null;
        String code = null;
        if (segments.size() == 2) {
            // /p/<code>, /reel/<code>, /reels/<code>, /tv/<code>
            type = segments.get(0);
            code = segments.get(1);
        } else if (segments.size() == 3 && "share".equalsIgnoreCase(segments.get(0))) {
            // Share-sheet links: /share/reel/<code>, /share/p/<code>
            type = segments.get(1);
            code = segments.get(2);
        } else if (segments.size() == 3
                && INSTAGRAM_USERNAME.matcher(segments.get(0)).matches()) {
            // Username-prefixed links: /<username>/reel/<code>, /<username>/p/<code>
            type = segments.get(1);
            code = segments.get(2);
        }
        if (type == null || code == null || !INSTAGRAM_CODE.matcher(code).matches()) {
            return null;
        }
        String canonicalType;
        switch (type.toLowerCase(Locale.ROOT)) {
            case "p":
                canonicalType = "p";
                break;
            case "reel":
            case "reels":
                canonicalType = "reel";
                break;
            case "tv":
                canonicalType = "tv";
                break;
            default:
                return null;
        }
        return "https://www.instagram.com/" + canonicalType + "/" + code + "/";
    }

    public static String getInstagramEmbedCaptionedUrl(String url) {
        String cleanUrl = buildCleanInstagramPostUrl(url);
        if (!cleanUrl.startsWith("https://www.instagram.com/")) return "";
        return cleanUrl + "embed/captioned/";
    }

    // Format responsive HTML for embedding YouTube in WebView with valid app Referer/origin (avoids Error 153)
    public static String getYouTubeEmbedHtml(String videoId) {
        if (videoId == null || !SAFE_YOUTUBE_ID.matcher(videoId).matches()) return "";
        String encodedOrigin;
        try {
            encodedOrigin = URLEncoder.encode(EMBED_APP_ORIGIN, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            encodedOrigin = "https%3A%2F%2Fcom.example.annapurna";
        }
        return "<!DOCTYPE html><html><head>" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\">" +
                "<style>html,body{margin:0;padding:0;width:100%;height:100%;background-color:#000000;overflow:hidden;}" +
                "iframe{width:100%;height:100%;border:0;display:block;}</style>" +
                "</head><body>" +
                "<iframe src=\"https://www.youtube.com/embed/" + videoId +
                "?playsinline=1&enablejsapi=1&rel=0&fs=1&autoplay=1&origin=" + encodedOrigin + "\" " +
                "referrerpolicy=\"strict-origin-when-cross-origin\" " +
                "allow=\"accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; fullscreen\" " +
                "allowfullscreen></iframe>" +
                "</body></html>";
    }

    // Format HTML for embedding Instagram Reels/Posts in WebView
    public static String getInstagramEmbedHtml(String url) {
        if (url == null) return "";
        String cleanUrl = buildCleanInstagramPostUrl(url);
        if (!cleanUrl.startsWith("https://www.instagram.com/")) return "";
        return "<!DOCTYPE html><html><head>" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\">" +
                "<style>html,body{margin:0;padding:0;width:100%;height:100%;background-color:#000000;overflow:hidden;}" +
                "iframe{width:100%;height:100%;border:0;display:block;}</style>" +
                "</head><body>" +
                "<iframe src=\"" + cleanUrl + "embed\" frameborder=\"0\" scrolling=\"yes\" allowtransparency=\"true\" allowfullscreen></iframe>" +
                "</body></html>";
    }

    private static boolean isYouTubeHost(String host) {
        return YOUTUBE_HOSTS.contains(host) || YOUTU_BE_HOSTS.contains(host);
    }

    /**
     * Parse the first web URL in {@code raw} (share text and bare social links included).
     * Returns null for local paths, plain text, non-http(s) schemes, URLs without a
     * host, and URLs carrying userinfo or a non-standard port, which are never treated
     * as a trusted social host.
     */
    private static URI parseWebUri(String raw) {
        if (raw == null) return null;
        String extracted = extractUrl(raw);
        if (extracted.startsWith("//")) {
            extracted = "https:" + extracted;
        }
        URI uri;
        try {
            uri = URI.create(extracted);
        } catch (IllegalArgumentException e) {
            return null;
        }
        String scheme = uri.getScheme();
        if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            return null;
        }
        if (uri.getHost() == null || uri.getUserInfo() != null) {
            return null;
        }
        int port = uri.getPort();
        if (port != -1 && port != 80 && port != 443) {
            return null;
        }
        return uri;
    }

    private static String hostOf(URI uri) {
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
    }

    private static List<String> pathSegments(URI uri) {
        List<String> segments = new ArrayList<>();
        String rawPath = uri.getRawPath();
        if (rawPath == null) return segments;
        for (String segment : rawPath.split("/")) {
            if (!segment.isEmpty()) {
                segments.add(segment);
            }
        }
        return segments;
    }

    private static String queryParam(URI uri, String name) {
        String rawQuery = uri.getRawQuery();
        if (rawQuery == null) return null;
        for (String pair : rawQuery.split("&")) {
            int equals = pair.indexOf('=');
            String key = equals >= 0 ? pair.substring(0, equals) : pair;
            if (name.equals(key)) {
                return equals >= 0 ? pair.substring(equals + 1) : "";
            }
        }
        return null;
    }

    private static String rebuildWithoutTrackingParams(URI uri, String host) {
        StringBuilder rebuilt = new StringBuilder();
        rebuilt.append(uri.getScheme().toLowerCase(Locale.ROOT)).append("://");
        if (host.contains(":")) {
            rebuilt.append('[').append(host).append(']');
        } else {
            rebuilt.append(host);
        }
        int port = uri.getPort();
        boolean defaultPort = ("http".equalsIgnoreCase(uri.getScheme()) && port == 80)
                || ("https".equalsIgnoreCase(uri.getScheme()) && port == 443);
        if (port != -1 && !defaultPort) {
            rebuilt.append(':').append(port);
        }
        if (uri.getRawPath() != null) {
            rebuilt.append(uri.getRawPath());
        }
        String query = filterTrackingParams(uri.getRawQuery());
        if (!query.isEmpty()) {
            rebuilt.append('?').append(query);
        }
        if (uri.getRawFragment() != null && !uri.getRawFragment().isEmpty()) {
            rebuilt.append('#').append(uri.getRawFragment());
        }
        return rebuilt.toString();
    }

    private static String filterTrackingParams(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) return "";
        List<String> kept = new ArrayList<>();
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) continue;
            int equals = pair.indexOf('=');
            String key = (equals >= 0 ? pair.substring(0, equals) : pair).toLowerCase(Locale.ROOT);
            if (!key.startsWith("utm_") && !TRACKING_PARAMS.contains(key)) {
                kept.add(pair);
            }
        }
        return String.join("&", kept);
    }
}
