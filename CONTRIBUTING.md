# Contributing to Annapurna

Thank you for your interest in improving Annapurna. Contributions of bug fixes, new features, translations, UI polish, and tests are welcome.

---

## Development Setup

### Prerequisites
- Android Studio (Koala / Ladybug / Meerkat or newer)
- JDK 17+ (the project compiles Java 11 bytecode via Gradle)
- Android SDK Platform 37 (`compileSdk = 37`, `targetSdk = 37`, `minSdk = 24`)

### Build and Test Locally
```bash
git clone https://github.com/ShashankS1011/Annapurna.git
cd Annapurna

# Run local JVM unit tests
./gradlew testDebugUnitTest

# Run Android Lint checks (must pass with 0 errors and 0 warnings)
./gradlew lintDebug

# Build debug APK
./gradlew assembleDebug
```

---

## Pull Request Guidelines

1. **Pick or Open an Issue:** Check existing [open issues](https://github.com/ShashankS1011/Annapurna/issues) (especially those labeled `good first issue` or `help wanted`) or open a new issue before starting large changes.
2. **Create a Focused Branch:** Keep pull requests focused on a single feature or fix.
3. **Architecture & Code Style:**
   - Follow the existing Java 11 + MVVM architecture (`RecipeViewModel`, `RecipeRepository`, `AppDatabase`, `BaseActivity`).
   - Avoid blocking the main UI thread; use `((AnnapurnaApp) getApplication()).getDiskIOExecutor()` for Room/file operations.
   - Avoid polynomial regular expressions (`java/polynomial-redos`) on untrusted input such as HTML or URLs.
4. **Localization Parity (English / Hindi / Marathi):**
   - Never hardcode user-visible strings in Java or XML layouts.
   - Add every new string or plural resource to all three locales — `app/src/main/res/values/strings.xml` (English), `app/src/main/res/values-hi/strings.xml` (Hindi), and `app/src/main/res/values-mr/strings.xml` (Marathi) — keeping the same resource names and format arguments in each, so Hindi and Marathi stay at full parity with English and Lint remains clean. Do not add a string to English only and leave translation for later.
5. **Icons & Assets:**
   - Use 24dp Material vector drawables in `app/src/main/res/drawable/` rather than legacy `@android:drawable/` bitmaps.
   - Keep UI strings, documentation, and layouts free of emojis.
6. **Database Migrations:**
   - The current Room schema is **v7** (`AppDatabase`); explicit migrations exist for 5→6 and 6→7 (the latter adds the `recipe_labels` and `recipe_label_cross_ref` tables behind user-defined recipe labels), and destructive fallback is allowed only from legacy dev schemas 1-4.
   - If modifying a Room `@Entity`, increment the `AppDatabase` version, write a deterministic `Migration` from the previous version (never rely on destructive fallback for a released schema), add or update a migration test, and commit the exported schema JSON generated under `app/schemas/` (currently `5.json` and `6.json` are committed). If your change affects backed-up data, also update `BackupHelper` export/import and its tests so backups round-trip the new fields, as labels do.
7. **Recipe Import & Translation:**
   - Import parsing (`WebRecipeParserUtil`, `AddRecipeImportHelper`) must stay linear-time and must never block saving a recipe: any fetch, parse, or translation failure falls back to whatever metadata was extracted, or to manual entry.
   - Imported non-English metadata is translated to English on-device via ML Kit (`ImportTranslationUtil` + `MlKitMetadataTranslator`, controlled by the Settings toggle, on by default). Keep translation best-effort and off the main thread, preserve the original text in the recipe notes when a field changes, and do not send imported text to a network translation service. Language packs download over Wi-Fi only; until a pack is present the original text is kept.
8. **Verification:**
   - Confirm `./gradlew testDebugUnitTest lintDebug assembleDebug` passes cleanly before opening a PR.
