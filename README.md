# Annapurna - Family Cookbook, Meal Planner & Kitchen Assistant

[![Android CI](https://github.com/ShashankS1011/Annapurna/actions/workflows/android.yml/badge.svg)](https://github.com/ShashankS1011/Annapurna/actions/workflows/android.yml)
[![CodeQL](https://github.com/ShashankS1011/Annapurna/actions/workflows/codeql.yml/badge.svg)](https://github.com/ShashankS1011/Annapurna/actions/workflows/codeql.yml)
[![Latest Release](https://img.shields.io/github/v/release/ShashankS1011/Annapurna?label=Release&color=2EA44F)](https://github.com/ShashankS1011/Annapurna/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Platform: Android 7.0+](https://img.shields.io/badge/Platform-Android%207.0%2B-blue?logo=android)](https://www.android.com)
[![Good First Issues](https://img.shields.io/github/issues/ShashankS1011/Annapurna/good%20first%20issue?color=7057ff&label=good%20first%20issues)](https://github.com/ShashankS1011/Annapurna/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22)

**Annapurna** is an offline-first, zero-tracker native Android app built to preserve generational family recipes, organize 7-day meal schedules, manage grocery and pantry lists, and assist hands-free cooking in the kitchen. The cookbook, planner, grocery/pantry lists, and cooking tools all work with no connection at all; the network is used only when you explicitly ask for it - importing a recipe link, streaming a linked video, checking for an app update, or downloading an on-device translation language pack. Built with Java 11, Room Persistence Library (Schema v8), MVVM architecture, Material Components, and Jetpack Media3 ExoPlayer.

![Annapurna Showcase Banner](docs/social-preview-m3.png)

---

## Why Annapurna?

| Privacy-First & Offline | Hands-Free Kitchen Assistant | Smart Recipe & Meal Hub |
| :--- | :--- | :--- |
| Zero ads, zero analytics, zero accounts—recipes and plans stay in local Room SQLite with full v3 JSON backup/restore, and nothing is uploaded; network access happens only for imports, video streaming, update checks, or translation-pack downloads you start. | Built-in stopwatch/countdown timers, TextToSpeech step-by-step voice guide, screen-awake cooking mode, and live serving/metric scaling. | Auto-import recipes from YouTube, Instagram Reels, or food blogs, play videos inline, plan 7-day macros, and auto-check grocery items from your pantry. |

---

## Download & Install

[![Download APK](https://img.shields.io/badge/Download_APK-v2.12.2-2EA44F?style=for-the-badge&logo=android&logoColor=white)](https://github.com/ShashankS1011/Annapurna/releases/tag/v2.12.2)
[![Obtainium Ready](https://img.shields.io/badge/Track_Updates-Obtainium-6750A4?style=for-the-badge&logo=android&logoColor=white)](https://obtainium.imranr.dev/)

* **Direct APK:** [Download v2.12.2 APK](https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/Annapurna-v2.12.2.apk) | [Latest Release](https://github.com/ShashankS1011/Annapurna/releases/latest) | [All Releases](https://github.com/ShashankS1011/Annapurna/releases)
* **Auto-Update with [Obtainium](https://obtainium.imranr.dev/):** Tap **Add App** in Obtainium and paste `https://github.com/ShashankS1011/Annapurna` to receive automatic GitHub release updates directly on your phone.

#### Which APK should I download?

Releases publish a universal APK plus smaller per-ABI splits:

| File | Who it is for |
| :--- | :--- |
| `Annapurna-<tag>.apk` | Universal build for every supported device. Pick this if you are unsure. |
| `Annapurna-<tag>-arm64-v8a.apk` | Most modern phones (64-bit ARM). |
| `Annapurna-<tag>-armeabi-v7a.apk` | Older 32-bit ARM devices. |
| `Annapurna-<tag>-x86_64.apk` / `Annapurna-<tag>-x86.apk` | x86_64 / x86 devices and emulators. |

The universal APK is large - roughly 68 MB in recent releases - mostly because it bundles native libraries for every ABI, including the ML Kit on-device translation engine. A per-ABI split downloads only your device's libraries and is considerably smaller. Separately, each ML Kit translation language pack is about 30 MB and downloads on demand (over Wi-Fi) the first time a language is needed; translation itself then runs entirely on your device.

#### Verify your download

Every release includes a `SHA256SUMS.txt` with the SHA-256 checksum of each APK, and the release notes list the signing certificate's SHA-256 fingerprint. To verify a download before installing:

```bash
# Linux / macOS, in the folder containing the APK and SHA256SUMS.txt
sha256sum --check SHA256SUMS.txt
```

```powershell
# Windows PowerShell: compare this hash with the matching line in SHA256SUMS.txt
Get-FileHash .\Annapurna-<tag>.apk -Algorithm SHA256
```

---

## Screenshots

| Recipe Vault | Recipe & Kitchen Assistant | Weekly Meal Planner | Grocery & Pantry List |
| :---: | :---: | :---: | :---: |
| ![Recipe Vault](fastlane/metadata/android/en-US/images/phoneScreenshots/1.png) | ![Recipe Detail](fastlane/metadata/android/en-US/images/phoneScreenshots/2.png) | ![Weekly Meal Planner](fastlane/metadata/android/en-US/images/phoneScreenshots/3.png) | ![Grocery Shopping List](fastlane/metadata/android/en-US/images/phoneScreenshots/4.png) |

| Hands-Free Cooking Mode | Add & Auto-Import Recipe | Settings & Spice Themes | Adaptive Light Theme |
| :---: | :---: | :---: | :---: |
| ![Hands-Free Cooking Mode](fastlane/metadata/android/en-US/images/phoneScreenshots/5.png) | ![Add and Auto-Import Recipe](fastlane/metadata/android/en-US/images/phoneScreenshots/6.png) | ![Settings and Spice Themes](fastlane/metadata/android/en-US/images/phoneScreenshots/7.png) | ![Adaptive Light Theme](fastlane/metadata/android/en-US/images/phoneScreenshots/8.png) |

---

## App Video Walkthrough

<div align="center">
  <img src="docs/annapurna-demo.webp" alt="Annapurna App Video Walkthrough" width="380" style="border-radius: 16px; box-shadow: 0 4px 20px rgba(0,0,0,0.3);" />
  <br />
  <br />
  <sub>30-second Annapurna app video walkthrough created and contributed by <strong>Vishaal S</strong> (<a href="https://github.com/Butteryjam">@Butteryjam</a>). (<a href="https://github.com/ShashankS1011/Annapurna/releases/download/v2.12.2/annapurna-demo.mp4">Download HD MP4 Video</a>)</sub>
</div>

---

## Visual Showcase & Spice Themes

Annapurna ships with 5 adaptive Spice Themes (`Kesar`, `Tulsi`, `Mitti`, `Masala`, and `Haldi`) supporting System Default, Light, and Dark appearance modes across activities and the home screen widget.

![Annapurna Spice Themes Palette](docs/spice-themes-palette-m3.png)

---

## Application Architecture

```mermaid
graph TD
    subgraph UI ["1. Presentation Layer (Activities, Widget & Adaptive Layout)"]
        A["MainActivity & AdaptiveLayout - Vault, Search, Labels & Two-Pane"]
        B["RecipeDetailActivity - Scaling, Timers, TTS & Media"]
        C["MealPlannerActivity - 7-Day Schedule & Macros"]
        D["GroceryListActivity - Checklist, Grouping & Pantry Expiry"]
        E["SettingsActivity & TodayMealWidgetProvider - Themes, Language & Widget"]
    end

    subgraph Logic ["2. Domain & Utility Layer (MVVM)"]
        F["RecipeViewModel & RecipeRepository"]
        G["RecipeScalerUtil, RecipeFilterHelper & RecipeDetailHelper"]
        H["WebRecipeParserUtil, LinkParserUtil & ImportTranslationUtil"]
        I["BackupHelper - Portable v3 ZIP + Photos & JSON Backup"]
    end

    subgraph Storage ["3. Offline Persistence Layer"]
        J[("Room SQLite Database v8")]
        K["Recipes, Labels, Meal Plans, Grocery Items & Pantry"]
    end

    subgraph Media ["4. Media & Platform Layer"]
        L["Jetpack Media3 ExoPlayer & RecipeMediaController"]
        M["YouTube/Instagram Embed WebView & TikTok/Facebook/X/Pinterest Links"]
        N["CookingTimer, PantryExpiry & BackupReminder Receivers, TTS & Shortcuts"]
    end

    UI --> Logic
    Logic --> Storage
    Logic --> Media
```

---

## Key Features

### 1. Recipe Vault, Search, Sorting & Safe Undo
* **Structured Family Vault:** Store ingredients, step-by-step instructions, prep/cook times, base servings, difficulty, chef credits, special occasions, secret family tips, and nutritional macros.
* **Smart Search, Filters & Custom Labels:** Filter by category (`All`, `Favorites`, `Quick (<30m)`, `Breakfast`, `Main Course`, `Sweets`, `Snacks`, `Beverages`, `Side Dish`, `General`), filter or organize by custom user labels (`Manage Labels`), and search across recipe names, chefs, ingredients, labels, and occasions (`RecipeFilterHelper`).
* **Responsive Two-Pane Adaptive Layout:** Automatically switches to a side-by-side list-and-detail layout on tablets and large screens (`AdaptiveLayout`) while preserving compact navigation on phones.
* **Persistent Sorting, Surprise Me & One-Tap Duplicate:** Sort recipes by Newest First, Name (A-Z), Quickest First, or Favorites First, roll a random pick with **Surprise Me**, or duplicate any recipe into an editable copy right from the detail screen.
* **Undo Protection & Media Cleanup:** Deleting a recipe offers an Undo Snackbar that restores both the recipe and its scheduled meal plan slots, while permanently removing orphaned local photos/videos once deletion is finalized.
* **Unsaved Changes Guard:** Prevents accidental data loss when backing out of recipe edits.

### 2. Local Recipe Photos, Social Media & Web Recipe Import
* **Local Recipe Photo Picker:** Attach custom gallery photos (`Attach Recipe Photo`) copied safely into app vault storage alongside or without a video link.
* **Automatic Video & Web Recipe Importer:** Pasting or sharing links from **YouTube, Instagram, TikTok, Facebook, X, Pinterest**, or recipe web pages automatically extracts the recipe title, creator/channel author name, cover thumbnail, prep/cook times, servings, structured ingredients, steps, and notes using linear-time parsing (`WebRecipeParserUtil` & `LinkParserUtil`).
* **Optional On-Device Recipe Translation:** Automatically translates imported titles, ingredients, and steps into your selected app language (English, Hindi, or Marathi) using on-device ML Kit (`ImportTranslationUtil` & `MlKitMetadataTranslator`), while preserving the original text in recipe notes.
* **Interactive Video Player & Vault Video Storage:** Uploaded gallery videos are copied safely into app storage so permissions never expire, display a cover thumbnail and tap-to-play overlay in Recipe Detail, and offer inline Media3 ExoPlayer (`Play Here`) with timestamp resume alongside `Open Player` and recipe card play indicators. YouTube and Instagram Reels feature inline `WebView` playback plus one-tap external app launch for all supported platforms.

### 3. Hands-Free Cooking Assistant
* **Full-Screen Step-by-Step Cooking Mode:** Distraction-free step reader with Previous/Next step navigation, TextToSpeech (`Read Step`), wake-lock toggle, synced timer bar with automatic step-duration quick-start detection, and an **Ingredients** quick-view bottom sheet showing scaled & converted checklists without leaving the step view.
* **Dynamic Serving Size Scaler & Unit Converter:** Adjust servings on the fly and toggle ingredients between original kitchen units (cups, tbsp, tsp, fl oz, oz, lb) and metric equivalents (`ml`, `g`) in `RecipeDetailActivity`, sending only missing ingredients to your grocery list.
* **Markdown, Printable HTML & Recipe Bundle Export:** Share any scaled recipe as plain text, Markdown, or a standalone `.zip` recipe bundle (with local media), or export styled `.md` / `.html` files via Android Storage Access Framework.
* **Background-Safe Countdown & Stopwatch Timers:** Built-in timer supporting `elapsedRealtime` accuracy, quick countdown presets (`5m`, `10m`, `15m`, or custom duration), foreground alarm chime, and `TimerAlertReceiver` completion notifications when backgrounded.
* **Step-by-Step Voice Assistant:** Android TextToSpeech reads instructions line by line with Previous/Next step controls and an inline active-step preview.

### 4. Weekly Meal Planner & Home Screen Widget
* **7-Day Schedule:** Plan Breakfast, Lunch, Snacks, and Dinner for every day of the week with live daily calorie, protein, carb, and fat totals.
* **Searchable Planner & Quick Controls:** Search recipes directly inside slot pickers, duplicate a full day's meals with **Copy Day**, swipe/clear planned slots with Undo Snackbar recovery, clear the entire week with confirmation, or share either a single day or the weekly plan.
* **Spice-Themed Actionable Widget:** AppWidget (`TodayMealWidgetProvider`) showing today's planned meals on the Android home screen, automatically styled to match your active Spice Theme and opening planned recipes directly on tap.

### 5. Smart Grocery List, Grouping & Pantry Expiry Alerts
* **Pantry-Aware Ingredient Import & Swipe-to-Remove:** Pick and send only missing recipe ingredients (pantry staples are pre-deselected automatically) or import the entire weekly meal plan without duplicating unpurchased entries, and swipe items left or right to remove with instant Undo Snackbar recovery.
* **Word-Boundary Pantry Matching & Aisle Grouping:** Maintain your kitchen pantry staples with optional expiry dates (`PantryExpiryUtil`), check off matching grocery items automatically using whole-word regex boundaries, and group shopping items cleanly (`GroceryGroupingHelper`).
* **Pantry Expiry Notifications:** Schedule daily reminders when pantry items expire within 3 days (`PantryExpiryNotifier`, `PantryExpiryReceiver`, `PantryExpiryBootReceiver`).
* **Progress Tracking & Sharing:** Live shopping progress bar, strikethrough completion state, clear-purchased/clear-all actions, and one-tap sharing of unpurchased items.

### 6. Themes, Portable ZIP Backup, Starter Vault & Localization
* **5 Spice Themes + Appearance Modes:** Choose between Kesar (Saffron Orange), Tulsi (Botanical Green), Mitti (Terracotta Brown), Masala (Spiced Crimson), and Haldi (Turmeric Yellow), paired with Light, Dark, or System Default modes in Settings.
* **Portable ZIP & JSON Backup with Reminders:** Export and import full backups as portable `.zip` archives (bundling `backup.json` + local `recipe_photos/` and optional `recipe_videos/` with Zip-Slip path validation) or lightweight `.json` files covering recipes, labels, meal plans, grocery items, and pantry staples with recipe ID remapping, plus configurable periodic backup reminders (`BackupReminderHelper`).
* **Localized Starter Recipes & Multilingual Support:** Load 4 curated family starter recipes with duplicate protection directly from Settings in your active app language, with full **English**, **Hindi** (`values-hi`), and **Marathi** (`values-mr`) UI & TTS support (`LanguageHelper`, `TtsLanguageHelper`, string parity enforced), Android 12+ SplashScreen API, Edge-to-Edge insets, dynamic launcher shortcuts, monochrome themed app icon, accessibility helpers (`AccessibilityUtils`), and 24dp Material vector icons throughout.

---

## Technical Specifications

| Component | Specification / Library |
| :--- | :--- |
| **Language & Tooling** | Java 11, Gradle Kotlin DSL (`build.gradle.kts`) |
| **Android SDK** | Min SDK 24 (Android 7.0), Compile & Target SDK 37 |
| **Architecture** | MVVM (`ViewModel`, `Repository`, `LiveData`) + `BaseActivity` |
| **Database** | Room Persistence Library (`Schema v8` with `Migration(5,6)` through `Migration(7,8)`; destructive fallback from versions 1-4; exported schemas v5-v8 in `app/schemas/`) |
| **Media & Translation** | Jetpack Media3 ExoPlayer, Glide 5, Restricted WebView Embeds, ML Kit On-Device Translation |
| **UI & Resources** | Material Components, Core SplashScreen, ViewBinding, Adaptive Two-Pane Layout, 24dp Material Vectors |
| **Networking & Parsing** | `java.net.HttpURLConnection`, `org.json`, linear-time HTML extraction |
| **Quality & Security** | JUnit 4 + Robolectric unit tests, AndroidX Espresso/Room instrumentation tests, Android Lint (0 issues), CodeQL |

---

## Project Structure

```
Annapurna/
├── app/
│   ├── schemas/com.example.annapurna.AppDatabase/   # Exported Room schemas (v5-v8)
│   └── src/
│       ├── main/
│       │   ├── java/com/example/annapurna/
│       │   │   ├── AboutActivity.java              # App story, attribution & MIT license view
│       │   │   ├── AccessibilityUtils.java         # TalkBack announcements & focus helpers
│       │   │   ├── AdaptiveLayout.java             # Responsive two-pane tablet/phone helper
│       │   │   ├── AddRecipeActivity.java          # Create/edit recipes & multi-platform link UI
│       │   │   ├── AddRecipeImportHelper.java      # Web URL fetch, translation & metadata merge
│       │   │   ├── AnnapurnaApp.java               # App init, shortcuts & shared executor
│       │   │   ├── AppDatabase.java                # Room database v8 & migrations
│       │   │   ├── BackupHelper.java               # v3 portable ZIP (+photos/videos) & JSON backup
│       │   │   ├── BackupReminderHelper.java       # Periodic backup reminder scheduler & state
│       │   │   ├── BackupReminderReceiver.java     # Notification receiver for backup reminders
│       │   │   ├── BaseActivity.java               # Dynamic Spice, language & appearance theming
│       │   │   ├── CookingTimerController.java     # Stopwatch, countdown & step-duration detector
│       │   │   ├── GreetingUtils.java              # Time-of-day chef greeting helper
│       │   │   ├── GroceryDao.java / GroceryItemEntity.java / GroceryGroupingHelper.java
│       │   │   ├── GroceryListActivity.java        # Shopping list, swipe undo, pantry & expiry UI
│       │   │   ├── ImportHistoryStore.java / ImportQueueStore.java
│       │   │   ├── ImportTranslationUtil.java / MlKitMetadataTranslator.java
│       │   │   ├── LanguageHelper.java / TtsLanguageHelper.java  # EN/HI/MR locale & TTS routing
│       │   │   ├── LinkParserUtil.java             # YouTube, Instagram, TikTok, Facebook, X & Pinterest URL parser
│       │   │   ├── LocalMediaStorageHelper.java    # Safe size-bounded private photo/video copier
│       │   │   ├── MainActivity.java               # Recipe vault, filters, search, sort & surprise
│       │   │   ├── MealPlanDao.java / MealPlanEntity.java / MealPlanFormatterUtil.java
│       │   │   ├── MealPlannerActivity.java        # 7-day planner, searchable picker, Copy Day & macros
│       │   │   ├── MediaStorageCleanupUtil.java    # Orphaned local photo/video cleanup
│       │   │   ├── PantryDao.java / PantryItemEntity.java / PantryExpiryUtil.java
│       │   │   ├── PantryExpiryNotifier.java / PantryExpiryReceiver.java / PantryExpiryBootReceiver.java
│       │   │   ├── RecipeAdapter.java / RecipeDao.java / RecipeEntity.java
│       │   │   ├── RecipeDetailActivity.java / RecipeDetailHelper.java
│       │   │   ├── RecipeFilterHelper.java         # Search, category & label filtering helper
│       │   │   ├── RecipeLabelDao.java / RecipeLabelEntity.java / RecipeLabelCrossRef.java / RecipeLabelUtil.java
│       │   │   ├── RecipeMediaController.java      # ExoPlayer, WebView embeds & fullscreen controller
│       │   │   ├── RecipeRepository.java / RecipeViewModel.java
│       │   │   ├── RecipeScalerUtil.java           # Scaling, metric conversion, Markdown/HTML & pantry helpers
│       │   │   ├── RemoteThumbnailSaver.java       # Cached remote thumbnail downloader
│       │   │   ├── SampleRecipeSeeder.java         # EN/HI/MR curated family starter recipes seeder
│       │   │   ├── SettingsActivity.java           # Appearance, themes, language, backup & updates
│       │   │   ├── ThemeHelper.java                # Preference keys & Spice theme resolution
│       │   │   ├── TimerAlertReceiver.java         # Background countdown notification alert receiver
│       │   │   ├── TodayMealWidgetProvider.java    # Spice-themed home screen widget
│       │   │   ├── UpdateChecker.java              # GitHub release update check & Asset selection
│       │   │   └── WebRecipeParserUtil.java        # Schema.org JSON-LD & OpenGraph parser
│       │   └── res/
│       │       ├── drawable/                       # Material 24dp vectors & adaptive assets
│       │       ├── layout/                         # Screen, two-pane & widget XML layouts
│       │       ├── values/                         # English strings, plurals, colors & themes
│       │       ├── values-hi/                      # Hindi translations & plurals
│       │       └── values-mr/                      # Marathi translations & plurals
│       ├── test/                                   # Local JVM & Robolectric unit tests
│       └── androidTest/                            # Instrumented Room, Backup, WebParser & Espresso UI tests
├── docs/                                           # Demo media, banners, theme palette & technical notes
├── .github/
│   ├── ISSUE_TEMPLATE/                             # Bug report & feature request forms
│   ├── pull_request_template.md                    # PR verification checklist
│   ├── CODEOWNERS & dependabot.yml
│   └── workflows/                                  # Android CI, release APK & CodeQL workflows
├── CITATION.cff                                    # Citation metadata
├── CONTRIBUTING.md                                 # Contributor setup & style guide
├── PRIVACY_POLICY.md                               # On-device privacy policy
├── SECURITY.md                                     # Vulnerability disclosure policy
├── TRADEMARKS.md                                   # Brand & trademark guidelines
└── README.md
```

---

## Getting Started

### Prerequisites
* Android Studio (Koala / Ladybug / Meerkat or newer)
* JDK 17+ (compiling Java 11 bytecode via Gradle toolchain)
* Android SDK Platform 37

### Build & Verify
```bash
# Clone the repository
git clone https://github.com/ShashankS1011/Annapurna.git
cd Annapurna

# Run local JVM unit tests
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lintDebug

# Build debug & release APKs
./gradlew assembleDebug assembleRelease
```

---

## Contributing

Contributions, translations, bug reports, and UI improvements are welcome. Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request, and check open [`good first issue`](https://github.com/ShashankS1011/Annapurna/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22) tickets if you are looking for a great place to start.

---

## Dedication

Annapurna is a tribute to mothers everywhere—who, no matter what storms, exhaustion, or quiet worries they are carrying in their own lives, still step into the kitchen and cook something special for their loved ones every single time.

This project is deeply inspired by my own mother, whose care, resilience, and unforgettable home-cooked meals turned everyday moments into lifelong memories.

---

## Developer & Creator

Created and maintained by **Shashank Singh** ([GitHub](https://github.com/ShashankS1011)).

---

## License & Brand Policy

- **Source Code:** Licensed under the [MIT License](./LICENSE).
- **Promotional Media:** The official Annapurna promotional video(s) (including files in `/promo`, `docs/annapurna-demo.mp4`, and on official release channels) are **Copyright © 2026 Shashank Singh and Vishaal S. All Rights Reserved.** They are excluded from the MIT License and may not be altered or reused to promote forks or unofficial builds. See [promo/LICENSE](./promo/LICENSE).
- **Name & Branding:** The **Annapurna** name and official branding are governed by our [Trademark & Brand Policy](./TRADEMARKS.md). You are free to fork and modify the code under MIT, but modified builds must not use the Annapurna name, logo, or promo materials in a way that implies endorsement or official status.
