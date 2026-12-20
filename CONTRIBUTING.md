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
   - The current Room schema is **v8** (`AppDatabase`); explicit migrations exist for 5→6, 6→7 (which adds the `recipe_labels` and `recipe_label_cross_ref` tables behind user-defined recipe labels), and 7→8 (which adds `expiryDateMillis` to `pantry_items` for pantry expiry tracking), and destructive fallback is allowed only from legacy dev schemas 1-4.
   - If modifying a Room `@Entity`, increment the `AppDatabase` version, write a deterministic `Migration` from the previous version (never rely on destructive fallback for a released schema), add or update a migration test, and commit the exported schema JSON generated under `app/schemas/` (currently `5.json` through `8.json` are committed). If your change affects backed-up data, also update `BackupHelper` export/import and its tests so backups round-trip the new fields, as labels do.
7. **Recipe Import & Translation:**
   - Import parsing (`WebRecipeParserUtil`, `AddRecipeImportHelper`) must stay linear-time and must never block saving a recipe: any fetch, parse, or translation failure falls back to whatever metadata was extracted, or to manual entry.
   - Imported non-English metadata is translated to English on-device via ML Kit (`ImportTranslationUtil` + `MlKitMetadataTranslator`, controlled by the Settings toggle, on by default). Keep translation best-effort and off the main thread, preserve the original text in the recipe notes when a field changes, and do not send imported text to a network translation service. Language packs download over Wi-Fi only; until a pack is present the original text is kept.
8. **Verification:**
   - Confirm `./gradlew testDebugUnitTest lintDebug assembleDebug` passes cleanly before opening a PR.

---

## Claiming an Issue

Please claim an issue before starting work on it, so that two contributors do not unknowingly work on the same change.

1. **Choose an issue:** Browse the [open issues](https://github.com/ShashankS1011/Annapurna/issues), especially those labelled `good first issue` or `help wanted`. Read the full discussion and check the assignee, recent comments, and any linked pull requests before choosing one.
2. **Ask to be assigned:** Comment on the issue to say that you would like to work on it, and briefly outline how you plan to approach it. If the issue is already assigned or another contributor has been confirmed, do not start the same work unless the maintainer reassigns it or agrees that help is wanted.
3. **Wait for confirmation:** Begin substantial work once the maintainer assigns the issue to you or confirms your claim in the comments. For a new idea, a large change, or a change with no matching issue, open an issue first and discuss the scope before writing code.
4. **Keep the claim current:** Work on one claimed issue at a time where possible. If you get blocked, need clarification, or can no longer continue, comment on the issue so that it can be reassigned or picked up by someone else.
5. **Open the pull request:** Keep the pull request focused on the claimed issue, complete the pull request template, and link the issue in the description (for example, `Closes #123`) so that it is closed when the pull request is merged.

## Translation Workflow (English / Hindi / Marathi)

Annapurna supports English, Hindi, and Marathi. Every user-visible string must be available in all three languages in the same pull request; do not add English text and leave Hindi or Marathi translation for a later change.

| Language | Resource file |
| --- | --- |
| English (EN) | `app/src/main/res/values/strings.xml` |
| Hindi (HI) | `app/src/main/res/values-hi/strings.xml` |
| Marathi (MR) | `app/src/main/res/values-mr/strings.xml` |

1. **Start with English:** Add or update the string or plural in `values/strings.xml` using a clear, stable resource name. Never hardcode user-visible text in Java code or XML layouts.
2. **Translate in the same change:** Add the same resource name to `values-hi/strings.xml` and `values-mr/strings.xml` in the same commit or pull request. If an English string changes meaning, update its Hindi and Marathi versions too; if a string is removed, remove it from all three files.
3. **Preserve formatting:** Keep placeholders and format arguments (for example, `%1$s` and `%2$d`), plural quantities, line breaks, and escaping identical in meaning across EN, HI, and MR. Do not translate resource names, placeholders, or product and feature names that are intentionally kept in English.
4. **Use natural wording:** Prefer wording that a native Hindi or Marathi speaker would use in a family cookbook, and reuse the terminology already present in the existing translations. Do not copy the English text into the Hindi or Marathi file as a placeholder.
5. **Ask for review when unsure:** If you are not confident in a Hindi or Marathi translation, say so in the pull request and ask for a native-speaker review rather than guessing silently.
6. **Check all three languages:** Switch the app language to English, Hindi, and Marathi and check the affected screens for missing text, truncation, and layout problems. Then run `./gradlew lintDebug` (and the other verification commands above) to catch missing translations and formatting errors before opening the pull request.

When you open a pull request, use the template in `.github/pull_request_template.md` and tick the translation checklist items that apply to your change.

---

## Automated CI & Quality Checks

Pull requests and pushes to `master` are checked automatically by GitHub Actions:

- **`Android CI / Build & Test` (`.github/workflows/android.yml`):** Enforces `en`/`hi`/`mr` translation parity, runs unit tests with JaCoCo coverage, runs Android Lint, builds debug and release APKs, and executes instrumented UI tests on emulators (API 26 and API 35).
- **`PR Quality & Hygiene` (`.github/workflows/pr-quality.yml`):** Validates the Gradle wrapper checksum, checks dependency diffs on PRs for vulnerabilities/licenses, verifies that the current Room `@Database` version has a matching exported schema in `app/schemas/`, checks that `CITATION.cff` matches `versionName` in `app/build.gradle.kts`, enforces the emoji-free policy across code/resources/docs/metadata, and blocks committed `.jks`/`.keystore`/`keystore.properties` files.
- **`Release Verification & Size Check` (`.github/workflows/release-verification.yml`):** Runs a strict zero-error/zero-warning Lint gate on `app/build/reports/lint-results-debug.xml`, builds unsigned release APKs (`./gradlew assembleRelease`), verifies R8 mapping generation, and logs APK sizes.
- **`CodeQL` (`.github/workflows/codeql.yml`):** Scans Java sources for security issues such as polynomial regular expressions (`java/polynomial-redos`).
- **`Release Tag & Version Guard` (`.github/workflows/release-tag-guard.yml`) & `Annapurna Release` (`.github/workflows/release.yml`):** Verifies that pushed `v*` tags match `versionName` and `CITATION.cff` and publishes signed ABI-split and universal APKs with `SHA256SUMS.txt`.

If your change modifies any workflow under `.github/workflows/`, keep every `uses:` reference pinned to its full 40-character commit SHA (required by repository Actions policy). Please also review [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) when participating in issues and pull requests.

