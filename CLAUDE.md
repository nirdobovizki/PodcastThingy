# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Podcast Thingy: a single-module Android podcast player (Kotlin, Jetpack Compose + Material3, package `com.nbdtech.podcastthingy`, minSdk 29, targetSdk 36). It downloads episodes overnight and plays a queue, with a home-screen widget and Android Auto support.

- `spec.md` is the source of truth for behavior. Code comments cite it as `(spec: <section>)`. When the spec and the design canvas disagree, the spec wins.
- Dev plan (19 steps, in 3 phases): https://claude.ai/artifact/6BUMWog1UGwSjbVmZhwmof
- Design canvas: https://claude.ai/artifact/5UbmF3QGHgKpq1CTTcnbKX
- `needtoknow.md` (notes for the user) and `privacy.md` are untracked on purpose. Never commit them.

## Commands

Gradle needs JDK 21 from Android Studio. Use bash syntax:

```bash
export JAVA_HOME="C:/Program Files/Android/openjdk/jdk-21.0.8"
./gradlew -q :app:testDebugUnitTest :app:assembleDebug :app:lintDebug   # full check before committing
./gradlew -q :app:testDebugUnitTest --tests "com.nbdtech.podcastthingy.playback.CarActionsTest"   # one test class
./gradlew --stop -q                                                     # stop the daemon afterwards
```

- Lint writes `app/build/reports/lint-results-debug.html`.
- Unit tests are JVM-only (JUnit 4). `org.json` and `kxml2` are test dependencies that stand in for the Android JSON and XML parsers.
- There are no instrumented tests and no mocking library. The tested code is pure logic: rules objects, parsers, the loudness meter and the audio processor. Logic that needs the repository or a `Player` is verified on the emulator instead.

**Emulator testing (Pixel 6 AVD `Pixel_6_API_36`):**
- adb is at `C:/Users/nir/AppData/Local/Android/Sdk/platform-tools/adb.exe`. Set `MSYS_NO_PATHCONV=1` and `ANDROID_SERIAL=emulator-5554`, because a phone may also be connected over wireless adb.
- Install the build with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
- Inspect the database with `adb shell "run-as com.nbdtech.podcastthingy sqlite3 databases/podcast_thingy.db '<sql>'"`.
- Long-pressing the Settings title opens the debug menu (debug builds only, through `BuildConfig.DEBUG`).
- The AVD uses a Google APIs image, which has only a stub of Android Auto. Android Auto needs the Desktop Head Unit plus a Play Store image or a real phone.
- The emulator is slow: decoding (the loudness estimate) takes 40 s or more on it, but about 6 s on a phone.

## Architecture

**Wiring.** There is no DI framework. `PodcastThingyApp` builds the singletons with `by lazy`: `PodcastRepository`, the prefs stores, `DownloadScheduler`, `QueuePlayer`, `PlaybackConnection`, the importers and `appScope`. Activities, workers, the service and the widget get them through `application as PodcastThingyApp`. `ui/AppNavHost.kt` collects the flows and passes plain values and callbacks down to stateless screen composables. Only Search has a ViewModel.

**Data (`data/`).**
- `PodcastRepository` is the single facade over the Room DAO, OkHttp, the episode files (`filesDir/episodes`) and the covers (`CoverStore`).
- `repository.queue` combines the DB queue with the order stored in `PlaybackPrefs`. The first episode is the current one. `data/queue/QueueEdits` changes the stored order and the played list (Next, Previous, finish, play), and only a new download recalculates it with `QueueOrder`.
- `playerEpisode` is the first item in the queue. The Player, the Mini player, the widget and the car all show it.
- Settings use DataStore (`SettingsPrefs` → `AppSettings`, `PlaybackPrefs`, `NightlyPrefs`).
- Room is at version 8 and uses only `AutoMigration`s, with schemas exported to `app/schemas/`. Any entity change needs the version bumped and a new `AutoMigration` added.

**Background work (`data/download`, `data/loudness`).**
- `DownloadScheduler` is the only place that enqueues WorkManager jobs:
  - `NightlyWorker` reschedules itself.
  - `DownloadWorker` refreshes the feeds and downloads.
  - `LoudnessWorker` measures episodes after they download.
- Pure decision logic lives in `*Rules` / `*Outcome` objects (`DownloadRules`, `NightlyOutcome`, `RestorePlan`, `QueueEdits`, `PlaybackRules`, `CarActions`). These are what the unit tests cover. Keep new decision logic in that style so it stays testable.

**Playback (`playback/`). This is the part that spans the most files.**
- `PlaybackService` is a Media3 `MediaLibraryService`. It owns the `ExoPlayer`, which is built with `NormalizingRenderersFactory` so `NormalizingAudioProcessor` (gain plus `Limiter`) sits in the audio pipeline. The service also saves the position every 5 s and publishes `NowPlaying` for the widget.
- `QueuePlayer` is the one place that puts episodes into a `Player` following the queue rules (play, next, previous, finish). It is shared by the UI (through `PlaybackConnection`'s `MediaController`), the widget, the service itself and the car.
  - Loads are serialized by a mutex.
  - An unmeasured episode gets a quick loudness estimate first. While that runs, `loadingEpisodeId` drives the Play-button spinner.
  - Loudness travels to the service as a media-item metadata extra (`Normalization.LOUDNESS_EXTRA`).
- The session player is wrapped in `QueueRulesPlayer`, a `ForwardingPlayer`. Previous/next from the notification, headset or car follow the app's queue rules instead of a Media3 playlist. The player only ever holds one media item.
- `CarLibrary` is the session callback. It provides:
  - Android Auto browsing (root → Queue → episodes)
  - `onSetMediaItems` and `onPlaybackResumption`
  - the custom actions (skip, speed, not interested), ordered by the Android Auto priority setting
  - auto-play on connect
- `CoverUris` exposes covers through the FileProvider to Android Auto and System UI.

**UI (`ui/`).**
- Screens live in feature packages. Shared pieces are in `ui/common`: `ScreenHeader`, `CoverArt`, `DownloadBanner` and `EpisodeDownloadButton`.
- Icons are in `ui/icons/AppIcons`. Colors are in `ui/theme/Color.kt`; use these tokens, not literal colors.
- The Player is the start destination and shows no bottom bar. Every other screen shows `MiniPlayer` through `WithBottomBar`. Screen transitions are disabled on purpose.
- Every user-visible string is in `res/values/strings.xml`.
- **Temporary debug UI:** code marked `TEMP` (the gain badge on the Player cover, the Player top-bar tap-area helpers) is temporary, kept until the user says to remove it. Leave it alone unless asked.

**Widget (`widget/`).** `PlayerWidget` is a RemoteViews `AppWidgetProvider`. Its button actions use `goAsync()` and a `MediaController`. `WidgetUpdater` redraws it from the app's combined flow.

## Conventions seen in the code

- Comments explain *why* in plain language and often cite the spec. Match that density; KDoc goes on public members.
- Literal numbers become named `const val`s in a `companion object` or a private `companion`.
- Commits are one per dev-plan step or fix, with messages like `Step 17: Android Auto queue and playback` or a plain description of the fix. Never push.
