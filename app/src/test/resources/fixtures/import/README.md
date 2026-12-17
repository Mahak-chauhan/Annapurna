# Import parsing fixtures

Trimmed, anonymized sample payloads for `WebRecipeParserUtil`, loaded by
`WebRecipeParserFixtureTest` from the classpath. Tests must not use the
network: every payload needed by a test lives in this directory.

| Fixture | Parser entry point | Covers |
| --- | --- | --- |
| `youtube_oembed_paratha.json` | `parseYouTubeOEmbedJson` | HTML entities in title/author/thumbnail, Hindi title, emoji |
| `youtube_oembed_missing_fields.json` | `parseYouTubeOEmbedJson` | Missing author/thumbnail, thumbnail fallback from video id |
| `youtube_watch_hindi.html` | `parseYouTubeHtml` | Open Graph tags, `itemprop` author, `shortDescription` JSON string with `\n` and `\uXXXX` escapes, Hindi सामग्री/विधि sections, hashtags, servings/time hints |
| `instagram_og_hindi.html` | `parseInstagramHtml` | `og:title`/`og:description` header format, `&#10;` line breaks, entities, emoji/hashtags, Hindi sections |
| `instagram_embed_caption.html` | `parseInstagramHtml` | `/embed/captioned/`-style caption HTML without Open Graph tags, `UsernameText`, `EmbeddedMediaImage`, `<br>` line breaks |
| `instagram_login_wall.html` | `parseInstagramHtml` | Login-wall metadata must not become a recipe name/chef |
| `web_og_recipe.html` | `parseHtml` | Generic Open Graph fallback, missing chef |

Rules for new fixtures:

- Keep them trimmed to the tags/fields the parser reads; drop scripts,
  tracking parameters, and page chrome.
- Anonymize: use invented channel/user names, `example.com` image hosts,
  and placeholder ids. Never commit a real account's payload verbatim.
- Preserve the awkward bits that motivated the fixture (entities, emoji,
  hashtag blocks, Hindi text, missing fields) instead of cleaning them up.
- When a parser change alters import behaviour, update the affected
  fixture expectations in `WebRecipeParserFixtureTest` in the same change,
  and add a fixture here for any newly supported payload shape.
