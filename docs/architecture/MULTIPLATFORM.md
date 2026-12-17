# SwingFrame — Compose Multiplatform Architecture

SwingFrame's entire UI system and analysis engine live in a Kotlin Multiplatform
`shared` module. The Android app module is a thin shell that boots the shared
code and hosts platform implementations.

```
SwingFrame/
├── app/                        # Android shell (thin)
│   └── src/main/java/app/swingframe/
│       └── MainActivity.kt     # installs AndroidContextHolder + hosts Compose
├── shared/                     # KMP module — ALL product code
│   ├── build.gradle.kts
│   └── src/
│       ├── commonMain/kotlin/app/swingframe/
│       │   ├── ui/theme/               # Color.kt, Theme.kt (pure Compose)
│       │   ├── domain/ai/              # SwingAnalyzer, models, PreProcessResult
│       │   ├── domain/history/         # SwingHistoryEntry, SwingHistoryStore (SQLDelight)
│       │   ├── presentation/           # every screen: video, ai, history, root, splash
│       │   ├── platform/               # expect declarations (seams)
│       │   └── util/                   # locale-free formatting helpers
│       ├── commonMain/sqldelight/      # SwingHistory.sq schema
│       ├── androidMain/kotlin/app/swingframe/
│       │   ├── platform/               # actuals: ExoPlayer, ML Kit, picker, driver
│       │   └── domain/ai/              # VideoPreProcessor, OnDevicePoseAnalyzer
│       └── androidMain/res/drawable/   # app_logo.png
└── gradle/libs.versions.toml           # single version source
```

## Targets

Today: **Android only** (`androidTarget` in `shared`), minSdk 33, compileSdk 36.
The layout is ready for more targets: add `iosX64()/iosArm64()/iosSimulatorArm64()`
(or `jvm("desktop")`) to `shared/build.gradle.kts`, then provide `iosMain`/
`desktopMain` actuals for the four seams below.

## Platform seams (expect/actual)

All seams live in package `app.swingframe.platform` — actuals MUST use the
same package.

| Seam | commonMain | Android actual |
|---|---|---|
| `PlatformVideoPlayer` + `createPlatformVideoPlayer()` | interface (play/pause/seek/prepare(String)) | ExoPlayer (`AndroidVideoPlayer`, `SeekParameters.EXACT`) |
| `VideoPlayerSurface(player, modifier)` | `@Composable expect` | `AndroidView(PlayerView)`, `useController=false` |
| `PlatformVideoAnalyzer` + factory | `processVideo(uri, onProgress)` | `VideoPreProcessor` + ML Kit `OnDevicePoseAnalyzer` |
| `rememberVideoPicker(onPicked)` | returns launcher lambda | `ActivityResultContracts.GetContent()` (`video/*`) |
| `splashLogoPainter()` | returns `Painter` | `painterResource(app.swingframe.shared.R.drawable.app_logo)` |
| `createSwingDatabase()` | returns `SwingDb` | `AndroidSqliteDriver` ("swingframe.db") |

`AndroidContextHolder.install(context)` is called from `MainActivity.onCreate`
**before** `setContent` — platform actuals resolve the application context from
it lazily (player, analyzer, database).

## Library stack (from `gradle/libs.versions.toml`)

| Concern | Library | Version |
|---|---|---|
| Kotlin | org.jetbrains.kotlin | 2.0.20 |
| Compose Multiplatform | org.jetbrains.compose | 1.7.3 |
| Navigation | androidx.navigation3 (runtime + ui) | 1.2.2 |
| Persistence | app.cash.sqldelight (runtime, android-driver, coroutines-extensions) | 2.0.2 |
| JSON | kotlinx.serialization | 1.7.3 |
| Coroutines | kotlinx.coroutines | 1.9.0 |
| Dates/IDs | kotlinx.datetime | 0.6.1 |
| ViewModel (CMP) | androidx.lifecycle:lifecycle-viewmodel-compose | 2.8.4 |
| Video | androidx.media3 (exoplayer + ui) — androidMain | 1.3.1 |
| Pose AI | com.google.mlkit:pose-detection-accurate — androidMain | 17.0.0 |
| AGP / Gradle | com.android.tools.build:gradle / wrapper | 8.13.2 / 8.13 |

## Key rules for contributors

1. **`commonMain` must stay pure.** No `android.*`, `java.*`, `String.format`,
   `Locale`, `UUID`, `TreeMap`, `Dispatchers.IO`, `System.currentTimeMillis()`.
   Use `kotlin.math`, `kotlin.random`, `kotlinx.datetime.Clock`, and the helpers
   in `app.swingframe.util.Format`.
2. **UI strings are hardcoded** (the app has no `strings.xml`) — never use
   `stringResource`.
3. **Persistence** goes through SQLDelight (`.sq` files in
   `commonMain/sqldelight`) and `kotlinx.serialization` (`@Serializable`
   models). Never touch `org.json` or raw files.
4. **Navigation** is Navigation 3: the root keeps a `NavBackStack<RootTab>`;
   tab switches `clear()` + `add()` the stack.
5. **Platform-only code** (Media3, ML Kit, file picker, SQLite driver, drawables)
   belongs in `androidMain` behind a seam — never imported from `commonMain`.

## Build

```bash
./gradlew assembleDebug      # Android APK (root project)
./gradlew :shared:build      # shared module checks
```

Or run `swingframe-build.ps1` on Windows (unchanged — builds the root project).

> First build must be run locally (IDE or JDK 17 + Android SDK): this repo's CI
> sandbox has no JVM toolchain.
