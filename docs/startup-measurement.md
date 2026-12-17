# Cold startup: Baseline Profile and measurement

Annapurna ships a Baseline Profile so the code on the cold-start path
(`AnnapurnaApp` → `MainActivity` → `RecipeViewModel`/`RecipeRepository` →
Room → the recipe list) is AOT-compiled at install time instead of being
interpreted and JIT-compiled on first launch.

## What is in the repo

| Piece | Location |
| --- | --- |
| Profile Installer dependency (`androidx.profileinstaller:profileinstaller:1.4.1`) | `gradle/libs.versions.toml`, `app/build.gradle.kts` |
| Baseline Profile rules | `app/src/release/generated/baselineProfiles/baseline-prof.txt` |
| Startup Profile rules (DEX layout) | `app/src/release/generated/baselineProfiles/startup-prof.txt` |
| Cold-start timing script | `scripts/measure-cold-start.sh` |

How it fits together:

- At build time AGP compiles the text rules into
  `assets/dexopt/baseline.prof` inside the release APK/AAB. Rules from
  libraries that ship their own profiles (AppCompat, Material,
  RecyclerView, Profile Installer itself, …) are merged in automatically,
  which is why the checked-in files only list Annapurna's own classes.
- The release build has `isMinifyEnabled = true`; R8 rewrites the
  unobfuscated profile rules to match the obfuscated code. Profile
  Installer ships its own consumer keep rules, so no extra rules are
  needed in `app/proguard-rules.pro`.
- On Android 7–12L (API 24–32, which covers `minSdk 24`) Profile Installer
  installs the profile on first run. On newer versions ART/Play handle
  installation directly. Either way no app code has to call anything.
- `startup-prof.txt` is consumed by R8 at build time to lay out the DEX
  so startup classes sit together in the primary DEX. It contains the
  startup subset of the baseline rules (the baseline file additionally
  marks a couple of post-startup interaction methods with the `HP` flag).

> **The checked-in profile is hand-written.** It covers the verified
> startup path (application, splash/theme setup, ViewModel, repository,
> Room database/DAOs, first-frame list binding) but it was not captured
> from a running device. It should be regenerated with a Macrobenchmark
> run on a real device (see below) and the generated files committed in
> its place; that also picks up library and framework-adjacent code that
> a hand-written profile cannot enumerate reliably. Until then, treat any
> startup improvement as unmeasured.

## Measuring cold startup with adb

Install a release build on a device (a debug build is not representative:
no minification, debuggable, and the profile only ships in the release
variant):

```sh
./gradlew :app:installRelease
scripts/measure-cold-start.sh          # 10 runs, release applicationId
scripts/measure-cold-start.sh 20       # more runs
```

The script force-stops the app, resets its compiled code
(`cmd package compile --reset`, so each run resembles a fresh install
where only the Baseline Profile is pre-compiled), then times
`adb shell am start -W -n io.github.shashanks1011.annapurna/com.example.annapurna.MainActivity`
and reports min/median/mean/max of `TotalTime` (time to first frame).
Compare medians across at least 10 runs on the same device, same build
type, ideally plugged in and thermally settled. A single run is noise.

To compare with and without the profile, build once with the profile
files present and once with them temporarily removed (or check out the
commit before they were added), install each in turn, and run the script
for both. Record results here once measured on a device:

| Build | Device / Android | Median TotalTime (ms) | Runs |
| --- | --- | --- | --- |
| Without Baseline Profile | _pending device run_ | – | – |
| With Baseline Profile | _pending device run_ | – | – |

Sanity checks that the profile actually shipped and installed:

```sh
# The compiled profile must be inside the release APK:
unzip -l app/build/outputs/apk/release/app-release.apk | grep dexopt
#   assets/dexopt/baseline.prof
#   assets/dexopt/baseline.profm

# Force a profile-guided compile on the device and inspect dexopt state:
adb shell cmd package compile -m speed-profile -f io.github.shashanks1011.annapurna
adb shell dumpsys package io.github.shashanks1011.annapurna | grep -A2 -i dexopt
```

## Measuring properly with Macrobenchmark

`am start -W` is a quick smoke test. For numbers worth acting on, use
Macrobenchmark's `StartupTimingMetric`, which controls compilation state
per iteration and reports `timeToInitialDisplayMs` (and
`timeToFullDisplayMs` if the app reports fully drawn). This needs a
separate test module and a physical device (API 29+ recommended;
emulators give unreliable timings). It is deliberately **not** added to
the build yet: CI has no device or managed-device configuration, and the
module is only useful when someone runs it on hardware. The steps when
that happens:

1. Create a `:macrobenchmark` module (`com.android.test` plugin,
   `targetProjectPath = ":app"`, `androidx.benchmark:benchmark-macro-junit4`
   1.5.0 or newer, self-instrumenting). The module is usually Kotlin even
   though the app is Java; that does not affect the app module.
2. Give the app a non-debuggable, profileable `benchmark` build type
   (`initWith(release)`, `isDebuggable = false`, debug signing,
   `matchingFallbacks = ["release"]`, and
   `<profileable android:shell="true" />` in a `src/benchmark` manifest)
   so Macrobenchmark can profile it without root.
3. Add a startup benchmark comparing compilation modes:

   ```kotlin
   @RunWith(AndroidJUnit4::class)
   class StartupBenchmark {
       @get:Rule val rule = MacrobenchmarkRule()

       @Test fun startupWithProfile() = measure(
           CompilationMode.Partial(BaselineProfileMode.Require)
       )

       @Test fun startupWithoutProfile() = measure(CompilationMode.None())

       private fun measure(mode: CompilationMode) {
           rule.measureRepeated(
               packageName = "io.github.shashanks1011.annapurna",
               metrics = listOf(StartupTimingMetric()),
               compilationMode = mode,
               startupMode = StartupMode.COLD,
               iterations = 10,
           ) {
               startActivityAndWait()
           }
       }
   }
   ```

   `BaselineProfileMode.Require` fails the test if the profile is not
   installed, so a silent no-profile run cannot masquerade as a result.
4. Run it on a device:
   `./gradlew :macrobenchmark:connectedBenchmarkAndroidTest`
   (task name follows the build type) and compare
   `timeToInitialDisplayMs` medians between the two tests.

## Regenerating the profile from a device

Once the `:macrobenchmark` module exists, generate the real profile with
the Baseline Profile Gradle plugin instead of maintaining rules by hand:

1. Add the plugin to the version catalog
   (`androidx.baselineprofile`, version matching the Macrobenchmark
   library) and apply it in both `:app` and `:macrobenchmark`.
2. In `app/build.gradle.kts`:

   ```kotlin
   baselineProfile {
       dependency(project(":macrobenchmark"))
   }
   ```

3. Add a generator test in `:macrobenchmark` using `BaselineProfileRule`,
   covering the critical journeys — cold start to the recipe list,
   scrolling the list, and opening a recipe — with
   `includeInStartupProfile = true` for the startup journey so both
   `baseline-prof.txt` and `startup-prof.txt` are produced:

   ```kotlin
   @RunWith(AndroidJUnit4::class)
   class BaselineProfileGenerator {
       @get:Rule val rule = BaselineProfileRule()

       @Test fun generate() {
           rule.collect(
               packageName = "io.github.shashanks1011.annapurna",
               includeInStartupProfile = true,
           ) {
               startActivityAndWait()
               // Scroll the recipe list and open the first recipe here,
               // waiting for content to settle between steps.
           }
       }
   }
   ```

4. With a device connected (or a Gradle managed device configured), run:

   ```sh
   ./gradlew :app:generateReleaseBaselineProfile
   ```

   This overwrites the files in
   `app/src/release/generated/baselineProfiles/` with captured rules.
   Commit the regenerated files, then re-run the startup benchmark above
   to confirm the improvement before shipping.
