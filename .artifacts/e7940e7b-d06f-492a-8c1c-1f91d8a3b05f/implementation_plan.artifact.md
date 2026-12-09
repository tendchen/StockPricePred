# Migrate Android StockPricePred to Compose Multiplatform Web (Wasm/JS)

## Overview

Convert the existing Android-only Jetpack Compose application (`StockPricePred`) into a Kotlin Multiplatform (KMP) project targeting Web (Wasm/JS), allowing it to run smoothly in any browser on Windows, Mac, iPhone, iPad, and Android, with free hosting on GitHub Pages.

## User Review Required

> [!IMPORTANT]
> This migration transforms the app architecture from a pure Android app (`com.android.application`) to a Kotlin Multiplatform project. Android-specific APIs (such as `Context`, `SharedPreferences`, and Retrofit) will be migrated to multiplatform equivalents (`Multiplatform Settings` or in-memory storage, and Ktor client).

## Open Questions

- None. We will use Ktor for network requests and Kotlin Multiplatform Settings (or simple JSON file/localStorage) for watchlist/settings storage.

## Proposed Changes

### Project Structure & Gradle Configuration

#### [MODIFY] [settings.gradle.kts](file:///C:/Users/tendc/AndroidStudioProjects/StockPricePred/settings.gradle.kts)
- Configure KMP plugins and repositories for multiplatform.

#### [MODIFY] [build.gradle.kts](file:///C:/Users/tendc/AndroidStudioProjects/StockPricePred/build.gradle.kts)
- Root build file update for KMP and Compose Multiplatform plugins.

#### [MODIFY] [app/build.gradle.kts](file:///C:/Users/tendc/AndroidStudioProjects/StockPricePred/app/build.gradle.kts)
- Convert to KMP module with `androidTarget` and `wasmJsTarget` (or `jsTarget`).

### Source Code Refactoring (`commonMain`, `androidMain`, `wasmJsMain`)

#### [NEW] [StockApi.kt](file:///C:/Users/tendc/AndroidStudioProjects/StockPricePred/app/src/commonMain/kotlin/com/tendchen/stockpricepred/StockApi.kt)
- Multiplatform network client using Ktor for Yahoo Finance and TWSE APIs.

#### [NEW] [StockRepository.kt](file:///C:/Users/tendc/AndroidStudioProjects/StockPricePred/app/src/commonMain/kotlin/com/tendchen/stockpricepred/StockRepository.kt)
- Shared data repository and parsing logic.

#### [NEW] [StockViewModel.kt](file:///C:/Users/tendc/AndroidStudioProjects/StockPricePred/app/src/commonMain/kotlin/com/tendchen/stockpricepred/StockViewModel.kt)
- Multiplatform ViewModel / State management for stock quotes and watchlist.

#### [NEW] [StockScreen.kt](file:///C:/Users/tendc/AndroidStudioProjects/StockPricePred/app/src/commonMain/kotlin/com/tendchen/stockpricepred/StockScreen.kt)
- Shared Jetpack Compose / Compose Multiplatform UI supporting web browsers.

### Deployment Configuration

#### [NEW] [github workflow (deploy.yml)](file:///C:/Users/tendc/AndroidStudioProjects/StockPricePred/.github/workflows/deploy.yml)
- GitHub Actions workflow to build the web distribution and publish to GitHub Pages automatically.

## Verification Plan

### Automated Tests
- Run Gradle multiplatform build task (`app:wasmJsBinaries` or `app:assembleWeb`) to ensure clean compilation.

### Manual Verification
- Run the web preview locally via `./gradlew :app:wasmJsRun` or open the built web bundle in Chrome/Safari.
- Verify GitHub Pages deployment URL.
