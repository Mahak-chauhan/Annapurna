# Translating imported recipe metadata to English

When a YouTube, Instagram, or web recipe is imported, its name, notes,
ingredients, and instructions can be translated to English so the recipe is
readable and searchable. Only metadata is translated, never the video itself.
The chef/channel name and category are left as-is.

## Approach: on-device (ML Kit), not a translation API

| | On-device ML Kit Translate | Cloud translation API |
| --- | --- | --- |
| Privacy | Imported text never leaves the phone | Title/description sent to a third party |
| Cost | Free, no API key | Per-character billing and key management |
| Offline | Works once the language pack is downloaded | Never works offline |
| Download size | ~30 MB language pack per language, downloaded on demand | None |
| Quality | Good for recipe text; weaker on slang/Hinglish | Usually better |

On-device was chosen for privacy, cost, and offline behaviour, matching the
app's local-first storage. Dependencies: `com.google.mlkit:translate` and
`com.google.mlkit:language-id` (bundled language-identification model, so
detection works without Google Play services). Both support the app's
`minSdk 24`; no Firebase project or API key is needed.

## Behaviour

- Settings → Imported Recipes → "Translate imported recipes to English"
  (on by default). When off, imports are stored exactly as published.
- The metadata language is detected from the name/ingredients/instructions
  (notes last, since descriptions carry English links and hashtags). English
  or undetected text is left unchanged.
- Fields are translated line by line so ingredient and step line breaks
  survive; URL-only and number-only lines are passed through.
- The creator's original wording is preserved: it is appended to the recipe
  notes under an "Original text (…), kept for reference:" heading and can be
  edited or deleted before saving.
- Language packs download over Wi-Fi only. If the pack is missing, the device
  is offline, the language is unsupported, or translation times out (bounded
  budget, so imports cannot hang), the original metadata is imported as-is.
  A pack download that outlasts one import keeps running in the background,
  so a later import can succeed with no user action.

## Known limitations

- Roman-script Hindi/Hinglish titles may be detected as English or another
  Latin-script language and left untranslated.
- First import in a new language needs Wi-Fi and may take a while to fetch
  the pack; that import falls back to the original text if it takes too long.
