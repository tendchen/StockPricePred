# Task List: Compose Multiplatform Web Migration

- `[ ]` Step 1: Configure Kotlin Multiplatform and Compose Multiplatform plugins in Gradle (`settings.gradle.kts`, root `build.gradle.kts`, `app/build.gradle.kts`)
- `[ ]` Step 2: Restructure source directories into `commonMain`, `androidMain`, and `wasmJsMain`
- `[ ]` Step 3: Refactor Repository, API, ViewModel, and UI into `commonMain` using Ktor and multiplatform abstractions
- `[ ]` Step 4: Add entry point for Web (`main.kt` for Wasm/JS) and HTML container (`index.html`)
- `[ ]` Step 5: Test local web build and create GitHub Actions workflow for GitHub Pages deployment
