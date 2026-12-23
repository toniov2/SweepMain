# SweepMaid

Modern Android device cleaner, duplicate finder, APK extractor, media compressor, and storage analyzer built with **Kotlin**, **Jetpack Compose**, and **Material 3 Expressive** (Android 17 aesthetic & adaptive layouts).

---

## Key Features

### 1. Core Cleaning & Analysis Engines
- **CorpseFinder (`CorpseFinderEngine`)** — detects leftover directories, orphaned `Android/obb` & `Android/media` folders from uninstalled apps, while protecting active apps and respecting keep-worthy/common-name exclusions.
- **SystemCleaner (`SystemCleanerEngine`)** — clears empty folders, temporary files, logs, thumbnails, crash dumps, and user-defined custom filters.
- **AppCleaner (`AppCleanerEngine` + `SweepMaidAccessibilityService`)** — computes app cache footprints via `StorageStatsManager`, external `/cache` scanning, Shizuku / Sui / Root (`su`) `pm trim-caches` / cache cleanup, and multi-OEM Accessibility automation profiles (**AOSP / Pixel**, **One UI**, **MIUI / HyperOS**, **ColorOS / OxygenOS / RealmeUI**, **EMUI / MagicOS**). Includes live Accessibility action logs and skipped protected-package diagnostics.
- **Deduplicator (`DeduplicatorEngine` + `ImageHashHelper`)** — finds:
  - **Exact Duplicates**: multi-stage size grouping -> partial SHA-256 -> full SHA-256 verification.
  - **Perceptual Similar Photos (`dHash`)**: 64-bit difference hashing with configurable Hamming distance threshold (`0–10`) so burst shots and slightly re-saved images are grouped safely.
- **PhotoSwipe (`PhotoSwipeEngine`)** — Tinder-style swipe sessions saved in Room (`PhotoSwipeSessionEntity`, `PhotoSwipeDecisionEntity`). Photos queued for deletion are never erased mid-swipe; batch deletion happens safely at session review using Android `MediaStore.createDeleteRequest` / SAF / direct removal, with sort modes (**Newest**, **Largest**, **Similar Burst**).
- **Media Compressor (`MediaCompressorEngine`)** — batch JPEG/WebP photo compression with **EXIF / GPS preservation** (`ExifInterface`), **Before / After** size & visual preview, and **MP4 H.264 video transcoding** powered by **AndroidX Media3 Transformer**.
- **App Control & APK Extractor (`AppManagerEngine`, `ApkExtractorEngine`)** — inspect installed/system apps, launch, freeze/unfreeze, force-stop, clear cache/data (when privileged), and export single APKs or split-APK bundles (`.apks` ZIP) with install/share/open-folder actions.
- **Storage Analyzer (`StorageAnalyzerEngine`)** — segmented visual breakdown (`Apps`, `Media`, `System / Other`, `Free`), category drill-down (`MediaStore`), and virtualized folder explorer supporting Internal Storage, SAF (`OpenDocumentTree`), and privileged inspection.

### 2. Privilege & Automation Modes
- **Standard / SAF**: zero-root operation using `MANAGE_EXTERNAL_STORAGE`, `PACKAGE_USAGE_STATS`, `SYSTEM_ALERT_WINDOW`, and Storage Access Framework trees.
- **Shizuku & Sui (`ShizukuHelper`)**: hardens Binder checks (`Shizuku.pingBinder()`, UID detection, automatic Sui root elevation awareness) for unprompted cache trimming, package freeze/unfreeze, force-stop, and protected directory access.
- **Direct Root (`su`)**: probes root binary availability and runs privileged shell commands when enabled (`Prefer Root (su)`).
- **Background Auto-Clean (`ScheduledCleanWorker`)**: powered by **WorkManager**, configurable interval (`12h / 24h / 72h / 7d`), optional charging-only constraint, post-clean notification (`POST_NOTIFICATIONS` on Android 13+), and immediate "Run now" trigger.

### 3. Material 3 Expressive UI & Adaptive Large-Screen Support
- **Adaptive Layouts (`BoxWithConstraints`)**:
  - Bottom `NavigationBar` on phones -> `NavigationRail` on tablets/foldables (`>= 600.dp`).
  - Two-column dashboards, cleaner grids, APK extractor grids, and photo sessions (`>= 780.dp`).
  - **Master-Detail Split Panes** in **Settings** (`>= 840.dp`), **App Control Inspector** (`>= 840.dp`), **Storage Analyzer** (`>= 840.dp`), **Media Compressor** (`>= 840.dp`), and **PhotoSwipe Deck** (`>= 800.dp`).
- **Android 17 Expressive Design**:
  - Dynamic Color (`Material You`) with custom light/dark tonal palettes.
  - Shape-morphing buttons, connected card groups (`expressiveGroupShape`), organic icon containers (`ScallopedCookieShape`, `PebbleShape`, `RoundedCloverShape`, `SoftDiamondShape`), and Google Play style morphing loading indicators (`LoadingIndicator` / `ContainedLoadingIndicator`).
  - Clipped transitions (`SizeTransform(clip = true)` + `clipToBounds()`) preventing animation overflow across screens.
- **History Analytics & Backup**:
  - `Canvas` bar chart of the last 10 cleanups inside the Clean History sheet.
  - Full JSON settings, exclusions, and custom filters export/import via SAF document pickers.

---

## Tech Stack

- **Language**: Kotlin
- **UI**: Jetpack Compose, Material 3 (`material3:1.5.0-alpha15` Expressive APIs), Coil
- **Persistence**: Room (`ExclusionEntity`, `CleanHistoryEntity`, `CustomFilterEntity`, `PhotoSwipeSessionEntity`, `PhotoSwipeDecisionEntity`) + Jetpack DataStore Preferences
- **Background Jobs**: AndroidX WorkManager (`work-runtime-ktx`)
- **Media**: AndroidX Media3 (`media3-transformer`, `media3-effect`, `media3-common`), `androidx.exifinterface`
- **Privileged APIs**: Shizuku API & Provider (`dev.rikka.shizuku`), direct `su` shell bridge, `AccessibilityService`

---

## Build & Test

```bash
# Assemble debug APK
./gradlew :app:assembleDebug

# Run local JVM + Robolectric unit tests
./gradlew :app:testDebugUnitTest
```

Unit & Robolectric coverage in `app/src/test/java/com/example/SweepMaidEnginesTest.kt` validates:
- Byte formatting, SHA-256 hashing, and fast exclusion matching (`StorageAccessHelper`)
- Room persistence for exclusions, clean history, custom filters, and PhotoSwipe sessions/decisions/undo
- Perceptual `dHash` generation and Hamming distance scoring (`ImageHashHelper`)
- Shizuku / Sui / Root (`su`) privilege resolution (`ShizukuStatus`)
- Reclaimable byte calculation for both exact SHA-256 and perceptual `dHash` clusters (`DuplicateCluster`)

---

## GitHub Actions CI/CD & Automatic Releases

The workflow in `.github/workflows/android-ci.yml` runs on **JDK 21**, automatically installs Android SDK 37, runs unit tests & Android Lint, and builds **installable Debug & Release APKs** on every push, pull request, tag, or manual trigger:

1. **No Secrets Required**: Both `SweepMaid-v<version>-debug.apk` and `SweepMaid-v<version>-release-beta.apk` are automatically signed with the included `debug.keystore.base64` (so future updates install cleanly over previous versions without signature errors) and uploaded as downloadable artifacts.
2. **Custom Upload Key (Optional)**: Add repository secrets **`KEYSTORE_BASE64`**, **`STORE_PASSWORD`**, and **`KEY_PASSWORD`** in **Settings → Secrets and variables → Actions** to sign release APKs with your own Play Store / upload keystore (`alias: upload`).
3. **One-Click GitHub Releases**:
   - Push a tag matching `v*` (e.g., `v1.1.0-beta`), **OR**
   - Go to **Actions → Android CI & APK Build → Run workflow**, enter a tag (e.g., `v1.1.0-beta`), and click **Run workflow** to automatically publish a GitHub Release with the APKs attached.
