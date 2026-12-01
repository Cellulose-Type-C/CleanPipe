# CleanPipe legacy replacement and efficiency plan

> Planning baseline: static source review of the `web-safari` tree on 2026-11-14.
> This is an implementation plan, not a claim that its phases have been completed.
> No builds or tests were run while preparing it.

## Current implementation status (2026-11-30)

The source review below is the original baseline. The working tree has since implemented a
large part of Phase 3 and Phase 5; nothing is committed. Verified state:

- **Playback is Media3-only.** All eight ExoPlayer 2 dependencies, their version-catalog aliases,
  the ProGuard keep rule, and every `com.google.android.exoplayer2` import are gone. The legacy
  `Player`, `PlayerService`, `PlayerHolder`, `VideoDetailFragment`, media-browser/media-session,
  old player UI and player settings tree were deleted; `PlaybackService` (Media3
  `MediaSessionService`) is the only media service. Watch, Play Mode, Up Next, Now Playing,
  notifications and PiP share one player and one queue.
- **Shell/navigation is Kotlin and per-tab.** Java `MainActivity` was replaced by a Kotlin
  `MainActivity` plus `AppNavigator`, typed `AppRoute`s and `RetainedTabNavigator`, which keeps
  one retained fragment host and an independent detail back stack per bottom-nav tab. Search
  Cancel restores prior results or pops only the Search screen.
- **Popup is native PiP.** `PictureInPicture.kt` enters PiP from the shared player with a real
  video aspect ratio and defers until video state is ready. `SYSTEM_ALERT_WINDOW`, the overlay
  permission flow, `MediaButtonReceiver` and stale Android Auto metadata/manifest exposure were
  removed. External media-client support is intentionally removed (product decision), not
  silently left half-wired.
- **Channel-tab deep links were repaired:** `RouterActivity` loads the tab's first page before
  constructing the queue, so the Media3 queue is no longer empty.
- **Verification:** `:app:assembleDebug` and focused unit tests pass; the debug APK installs and
  launches without a fatal error. Visual runtime smoke tests remain blocked because the test
  device's secure lock screen cannot be dismissed over ADB.

Still outstanding, deliberately not hidden:

- Playlist/channel **continuation past the loaded page** is not implemented in the new Media3
  queue. The compatibility queue classes are now pure data carriers: their orphaned Rx
  `fetch()`/observer machinery, Rx event bus and `PlayQueueEvent` were deleted, and only
  `isComplete()`/continuation tokens remain. Queues are bounded to the items loaded up front.
  Channel-tab deep links load their first page before building the queue, so they are no longer
  empty.
- **Settings remains XML/Java.** The shared Compose `SettingsHomeScreen` is a stub with no-op
  category clicks and is not reachable from Android. Replacing the 11 preference screens needs a
  typed catalog, an Android action bridge and the backup/upgrade gate before any deletion.
- **RxJava is still used in ~55 app source files** (DAOs, feed, dialogs, account helpers). Giga
  downloads (~32 files) and Java `RouterActivity` remain. These are phase 2/4/6/7 work, not
  claimed as migrated.
- Bridge/StateSaver were removed. Fragments/dialogs/activities now use standard `Bundle`
  state saving directly, and the Bridge/StateSaver dependencies and legacy plugin were dropped.
- Playback now performs a bounded retry for transient I/O failures (timeout/reset/EOF) from the
  last position, and an unexpected `MediaSessionService` teardown preserves the queue and player
  so the session can be recreated instead of killing playback. The popup/PiP helper is defensive
  against finishing activities and system refusals.
- User-data files, preference keys, migrations, backup/restore, account and Studio fallback were
  preserved throughout; no second user-data store was introduced.

## 1. Objective

Replace the remaining NewPipe Java/XML/RxJava/ExoPlayer 2 implementation with small,
Kotlin-first components without losing user data or changing the app's working YouTube
behavior. The result should be easier to maintain, use less main-thread work, avoid
duplicate playback and caching systems, and have clear ownership of networking,
persistence, navigation, and background work.

The goal is **not** to rewrite working code merely because it is Java or old. Room,
OkHttp, Media3, WorkManager, Android services, SAF, and the Compose UI toolkit are part
of the target architecture. They should not be replaced with custom alternatives.

## 2. Non-negotiable constraints

1. Work inside the sibling `CleanPipe` and `CleanPipeExtractor` repositories.
2. Never modify the original CleanPipeExtractor or NewPipe development copies.
3. Preserve the signed-in YouTube Studio fallback end to end. Keep its account session,
   SAPISID authentication, PoToken behavior, and QuickJS solver available throughout the
   migration. Changes to these paths require focused signed-in regression checks.
4. Preserve subscriptions, groups, history, search history, playlists, bookmarks, resume
   positions, settings, downloads, and account data. Add migrations; do not start a second
   user-data store or silently reset existing state.
5. Keep the app releasable after each small migration step. Delete old code only after its
   callers have moved and its replacement has passed the relevant acceptance gate.
6. Do not mix feature redesigns (Shorts, visual polish, new recommendations) into legacy
   removal commits. First preserve behavior; add features later.
7. Builds and tests require the user's request under the repository instructions. When
   authorized, run only one Gradle command at a time.
8. No git commits, dependency upgrades, or application-ID changes are implied by this plan.

## 3. Current legacy inventory

The current app has 417 production source files in `:app` (255 Java, 162 Kotlin). The
following are the **10 active legacy areas** to address. File counts indicate scope, not
that every file should be deleted.

| Area | Current scope | Target result |
|---|---|---|
| Legacy player | `player/`: 82 files, 41 with direct ExoPlayer 2 imports | One Media3 playback core and one media-session/notification implementation |
| Old video detail | `VideoDetailFragment` and detail/related/comments fragments | Existing Compose video page only |
| Remote playlists | XML `PlaylistFragment`, BaseList, RecyclerView/Rx pagination | Compose remote playlist screen with suspend/Flow repository |
| Settings | 37 files; 13 XML preference screens plus settings search/config UI | Compose settings backed by typed preference repositories |
| App shell/routing | Java `MainActivity`, `RouterActivity`, static `NavigationHelper` | Kotlin shell with explicit routes and intent handling |
| Downloads | 24 Giga files + 13 stream/post-processing files | Kotlin download coordinator using Media3/OkHttp/SAF and explicit post-processing |
| Feed/background work | 14 files using service/Rx/Room pipelines | Structured-concurrency feed repository and WorkManager jobs |
| Reactive persistence | 71 app files import Rx/Rx bridges; 60 outside `player/` | Room DAOs and repositories expose suspend/Flow |
| WebView flows | Startup warm-up, ReCaptcha, login, PoToken | Purpose-scoped, lazily created WebViews; no eager startup instance |
| Errors/debugging | ACRA all builds; LeakCanary debug; stale Stetho catalog | Explicit, minimal crash reporting and debug-only diagnostics |

Confirmed removal candidates include `BlankFragment`, `download/LoadingDialog`, unused
download menus and instance layouts, the stale About manifest entry, unused search-chip
colors and kiosk icon helper, unused checksum and playback-session code, and 13 local
row-holder variants unreachable from the current playlist-append dialog. These are a small
cleanup, not the main modernization effort.

## 4. Target architecture

### 4.1 Modules and dependency direction

Retain the existing independent Compose feature modules. Introduce shared infrastructure
only where it removes actual duplication.

```text
:app
  ├─ Android entry points, dependency composition, permissions
  ├─ :core:navigation       typed route/intent contracts
  ├─ :core:data             Room, migrations, local preference storage
  ├─ :core:network          shared OkHttp/extractor initialization and metadata cache
  ├─ :core:playback         Media3 engine, queue, session, progress
  ├─ :core:downloads        download domain/coordinator/storage/post-processing
  ├─ :core:background       WorkManager scheduling and feed synchronization
  └─ feature modules
       :home :search :subscriptions :library :channel :videopage
       :upnext :playlist :settings :ui
```

`core:*` names are proposed boundaries, not a requirement to create every module at once.
Start with packages in `:app` and extract a module only when more than one feature needs
the API. Feature modules must not depend on `:app`. `core` modules must not depend on
features. UI modules never own Android services, direct WebView creation, or raw intents.

### 4.2 Standard feature pattern

Each feature has:

- a Compose screen and an Android entry-point adapter;
- a `ViewModel` exposing one immutable UI state and accepting explicit user actions;
- a repository interface owned by the feature or a shared core domain;
- suspend functions for one-shot work and `Flow` for observed state;
- bounded pagination with explicit loading/error/end states;
- stable, immutable list models keyed by durable IDs;
- no extractor objects stored in Compose state longer than necessary;
- no static activity, context, service, or fragment references.

Prefer constructor injection with an app-level composition root. Do not add Hilt/Koin and a
second service-locator system during this migration. Existing `*Host` interfaces are the
initial anti-corruption boundary: move reusable host operations into core repositories,
then remove the host method when it becomes a thin pass-through.

### 4.3 Data ownership

Use one authoritative owner per capability:

| Capability | Owner |
|---|---|
| Extractor initialization, account-aware requests | Network/extractor gateway |
| Stream metadata and in-flight deduplication | Shared metadata repository |
| History, subscriptions, playlists, resume state | Room repositories |
| Preferences and typed settings | Preference repositories |
| Current queue and playback state | Playback core |
| Active/finished download state | Download repository |
| Feed synchronization | Feed repository + scheduler |
| Account credentials and Studio fallback | Existing account/extractor subsystem |

Do not duplicate `InfoCache`, `StreamRepository`, Home feed JSON, and playback metadata
into another global cache. Consolidate deliberately and bound every cache.

### 4.4 Efficiency requirements

- No database, extractor, JSON bulk serialization, WebView setup, or media-source building
  on the main thread. WebView objects must still be created/used on their required Android
  thread, but only when needed and without blocking another thread waiting for them.
- Use structured concurrency, cancellation, and lifecycle-aware collection. No unscoped
  `GlobalScope` work for UI, downloads, or feed updates.
- Use a bounded metadata cache with request coalescing and freshness based on media-link
  expiry, not only a fixed one-hour TTL.
- Share one OkHttp client and connection pool. Use separate, appropriately sized HTTP and
  Coil disk caches so thumbnails do not evict player scripts/API responses.
- Do not write streamed media through a second disk cache by default. Downloads own their
  storage writes; playback keeps only intentionally configured buffers/caches.
- Batch Room writes, avoid unchanged entity upserts, write progress at pause/seek/stop and
  at a throttled playback cadence, and avoid invalidating broad Library queries on each tick.
- Preserve immutable list keys, leaf-level progress reads, and draw/layout-only animation
  updates already present in the Compose code.
- Benchmark optimized `continuous`/release-like builds, not debug-only performance.

## 5. Delivery sequence

Each phase below is independently reviewable. A phase may require several commits, but no
commit should combine unrelated subsystem rewrites.

### Phase 0 — Baseline, compatibility, and safety net

**Work**

1. Record a source/dependency inventory and current build variants. Verify the local
   extractor substitution points to `CleanPipeExtractor-WEB-SAFARI`.
2. Create a manual compatibility matrix covering anonymous/signed-in playback, Studio
   fallback, age restriction, bot check, Play Mode, popup, background, queue, live,
   subtitles, downloads, imports/exports, deep links, and process recreation.
3. Add focused tests before changing logic:
   - `StreamSelector`, `MediaSourceBuilder` policy, `CommentThreading`, formats/timestamps;
   - PlayQueue operations, resume/progress rules, preference migrations;
   - Room migration tests from every supported schema version;
   - download filename/SAF/resume/post-processing policy;
   - deep-link classification and settings import/export round trips.
4. Capture baseline cold/warm start, memory, playback start, rebuffer count, network request
   count, feed refresh time, and list frame behavior on the same device/build variant.
5. Remove only grep-verified dead files/resources and stale dependencies in small commits.
   Re-audit after each removal; do not assume an XML resource is unused from its name.

**Exit gate**

- Existing behavior and baseline measurements documented.
- Data migrations have rollback/export coverage.
- Dead-code removal introduces no behavior changes.
- Signed-in Studio fallback still passes its focused smoke test when tests are authorized.

### Phase 1 — Establish core boundaries without replacing features

**Work**

1. Convert the app composition root incrementally to Kotlin. Keep `App` startup ordering
   explicit: settings migrations → extractor → account/token setup → remote config →
   background warm-up → feature installation.
2. Introduce `ExtractorGateway` and `MetadataRepository` interfaces around the existing
   extractor. Initially delegate to `ExtractorHelper`/`InfoCache`; do not change network
   behavior yet.
3. Introduce Kotlin `AppNavigator` contracts for Home, Explore, Search, Channel, Playlist,
   Video, Library, Downloads, Settings, and About. Initially delegate to
   `NavigationHelper` so behavior remains identical.
4. Introduce typed preference accessors around existing SharedPreferences keys. Keep the
   same keys and defaults until migrations are separately tested.
5. Introduce `CoroutineDispatchers` and application scopes with SupervisorJob and explicit
   IO/Default/Main usage. Do not leak these scopes into feature ViewModels.
6. Remove eager `new WebView(this)` from `MainActivity`; initialize ReCaptcha/login/PoToken
   WebViews only on demand. Do not change account/token semantics as part of this step.

**Delete/reduce afterward**

- Static navigation pass-throughs and duplicated preference reads where replaced.
- Eager startup WebView creation and obsolete initialization comments.
- No player, Room, or extractor deletion in this phase.

**Exit gate**

- Feature modules still have no `:app` dependency.
- All current navigation routes work, including external links and process recreation.
- Cold start is no worse than baseline; no WebView is constructed merely to open Home.

### Phase 2 — Replace persistence and reactive infrastructure

Perform this before rewriting Settings/feed so they do not inherit another temporary layer.

**Work**

1. Define Kotlin repository APIs for history/search history, local/remote playlists,
   subscriptions/groups, feed state, likes/reactions, and playback progress.
2. Convert DAO APIs to `suspend` and `Flow`, one aggregate at a time. Use Room transactions
   for multi-table writes. Preserve schema and IDs unless a measured schema improvement is
   separately justified.
3. Add coroutine repository adapters around legacy managers initially; move logic into the
   repository only after its callers use the adapter.
4. Migrate host bridges and feature ViewModels from `Single`/`Flowable`/`Completable` and
   Rx-coroutine conversion to native suspend/Flow.
5. Move reaction and cached-feed data out of unbounded SharedPreferences maps/JSON when
   appropriate. Add explicit Room entities/migrations and retain one-time import cleanup.
6. Keep account credentials out of general preference repositories and backups. Preserve
   the Keystore-backed account implementation and signed-in Studio flow.
7. Replace Bridge/StateSaver usage with standard SavedInstanceState, `SavedStateHandle`,
   parcelable navigation arguments, and durable repositories. Do not serialize extractor
   graphs or entire queues into instance state.

**Delete/reduce afterward**

- `HistoryRecordManager`, playlist/subscription managers, and Rx DAO variants only after
  every caller has moved.
- RxJava/RxAndroid/RxBinding/Room-Rx/Work-Rx dependencies when imports reach zero.
- Bridge/StateSaver runtime and kapt processor when no active Fragment/Activity uses them.
- Obsolete local holder variants after old list/dialog callers are removed.

**Exit gate**

- Existing user data survives upgrades and backup/restore round trips.
- No Rx imports remain in migrated domains; all observation is cancelled with lifecycle.
- Library no longer re-queries wholesale on every playback progress write.
- No second source of truth exists for any user data.

### Phase 3 — Unify playback on Media3 (highest priority)

This is the largest risk and should be delivered in small, reversible increments. Do not
start by deleting `Player.java` or `VideoDetailFragment`.

#### 3A. Extract a shared playback domain

1. Reuse the Media3 `PlaybackEngine` in `:videopage` as the starting implementation, but
   extract the engine, queue, stream selection, source building, and progress persistence
   into `:core:playback` so video, Play Mode, Up Next, and background modes share them.
2. Define typed models: `PlaybackRequest`, `QueueItem`, `PlaybackMode` (WATCH/AUDIO/PIP),
   `PlaybackState`, `QueueSnapshot`, `ProgressUpdate`, and `PlaybackError`.
3. Port queue behavior to a Kotlin `PlaybackQueue` with stable item IDs and atomic
   append/next/remove/move/reorder/clear operations. Preserve Play All, Shuffle,
   enqueue/enqueue-next, playlist/channel queues, autoplay, and saved Play Mode sessions.
4. Convert saved sessions to a versioned, compact JSON or Room representation. Import old
   sessions once. Save on a throttled background writer and on lifecycle transitions, never
   serialize the entire queue on the main thread for every seek/state event.
5. Make one coordinator responsible for audio focus, noisy handling, playback mode, current
   queue, media session, and cross-mode handoff. Eliminate dual-engine mutual-exclusion
   workarounds only after the old engine has no callers.

#### 3B. Preserve extraction and stream behavior

1. Route both metadata and playback through the shared metadata/extractor gateway with
   request coalescing and bounded freshness.
2. Port and test legacy-only behavior: timestamp seeking, live/ended-live/OTF handling,
   DASH/HLS/progressive sources, Safari HLS headers, range/POST requirements, quality/codec
   preferences, caption selection, 401/403/404/410 recovery, and client-specific user agents.
3. Keep the signed-in WEB_SAFARI and Studio fallback chain intact. Test anonymous and
   signed-in paths independently; never replace fallback extraction with a generic Media3
   network retry.
4. Refresh expiring links proactively where safe, coalesce recovery, preserve position and
   queue, and apply an overall extraction deadline. Avoid repeated full `StreamInfo` loads
   for quality changes and every retry.
5. Use one playback buffer/cache policy. Remove the legacy 64 MiB media cache with the old
   player; do not introduce equivalent write-through streaming churn in the new engine.

#### 3C. Migrate Play Mode and background audio

1. Bind the existing Compose `PlayModeView` to a new `PlayModeViewModel` backed by the
   shared Media3 queue/engine.
2. Replace `PlayModeActivity.java` with a thin Kotlin activity (or a Compose destination)
   that only handles lifecycle, permission/result contracts, and navigation.
3. Replace `PlayerService` with the Media3 `MediaSessionService` from the shared playback
   core. Consolidate notification and lock-screen controls with Media3 rather than keeping
   parallel `NotificationPlayerUi`/`MediaSessionPlayerUi` implementations.
4. Move Up Next to the shared `StateFlow<QueueSnapshot>`; remove its PlayerService binding.
5. Recreate Now Playing from the same state; remove broadcast-based
   `NowPlayingCardController` when the Compose shell can observe playback directly.
6. Preserve screen-off audio, Bluetooth/headset controls, audio focus, notification actions,
   queue recovery, lyrics, progress, and play/pause state.

**Working-tree status (`:app:compileDebugJavaWithJavac` passes; runtime not verified):**

- 3C.1 done: `PlayModeViewModel` drives the existing Compose screen from the shared
  `VideoPagePlayback` player/snapshot flows, including session save/restore and the one-time
  legacy `PlayModeSessionStore` import.
- 3C.2 done: `PlayModeActivity` is now a thin Kotlin host (lifecycle, lyrics/playlist contracts,
  navigation) for the shared engine; the Java activity is removed.
- 3C.3 done: Media3's `PlaybackService`/`MediaSessionService` is the sole media service. The legacy
  `PlayerService` and its manifest declaration are deleted. Notification and headset
  previous/next are advertised by a `ForwardingPlayer` and move the shared queue.
- 3C.4 done: `AppUpNextHost` reads the shared `StateFlow<Media3Playback.State>` and delegates
  queue actions to Media3; no `PlayerService` binding.
- 3C.5 done: `NowPlayingCardController` observes the shared state through
  `PlaybackStateObserver`; the broadcast remains only as a harmless refresh nudge. MainActivity
  still maps shared state to its legacy `Player.STATE_*` card labels until the Compose shell
  consumes playback state directly.
- 3C.6 partial: screen-off/audio-focus/headset behavior comes from the Media3 session; queue
  recovery, lyrics and progress are preserved. Restored queues start paused without falling back
  to watch-history positions. Shared-queue order, shuffle/unshuffle, repeat, enqueue-next and
  notification repeat/shuffle controls are owned by the engine. Session title and position are
  retained, and stale legacy saves are rejected during handoff. Remote playlist/channel
  continuations beyond the loaded page are not yet implemented. Notification queue actions and
  process-death recovery still need runtime verification. Playback uses a stream-specific client
  without the metadata client's whole-call timeout, audio-only selection is applied when a queue
  source is built, and an idle failed item retries with fresh metadata from its last position.

#### 3D. Replace popup with Android PiP — implemented

Per the existing project decision, use Android Picture-in-Picture rather than porting the
custom `WindowManager` overlay. `PictureInPicture.kt` now requests PiP from any caller, defers
until the shared player has a usable video size/state, uses the real aspect ratio, and reuses the
same Media3 player. `SYSTEM_ALERT_WINDOW`, the overlay-permission helper and popup UI are gone.

1. Add an activity/activity mode that can enter PiP using the shared playback session.
2. Implement aspect ratio, source-rect hints, remote actions, lifecycle behavior, and return
   to the full video page. Do not create another player for PiP.
3. Route all popup actions through the new mode. Preserve current user-facing behavior or
   document unavoidable platform differences.
4. Remove the overlay-permission flow and `PopupPlayerUi` only when no popup caller remains.

#### 3E. External media clients — removed (product decision)

Android Auto/TV/D-pad media-browser support was removed: the media-browser package,
package validator and car metadata were deleted, and no `MediaLibraryService` replacement was
added. External media clients can no longer browse the library; app playback, notifications and
headset controls are unaffected. Reintroducing Auto would be a separate product decision.

- If Auto is retained: expose the shared queue through the Media3 `MediaLibraryService`
  with an explicit caller allowlist and read-only repository APIs.
- If Auto is removed: remove its manifest exposure, media-browser implementation,
  package validator, and associated tests/documentation together.
- If legacy MAIN enqueue remains supported, redirect it to the shared watch player rather
  than the old ExoPlayer 2 MAIN mode.

#### 3F. Remove the old video page and player — implemented

The legacy player/detail/UI tree, ExoPlayer 2 dependencies and obsolete player settings are
deleted; all playback routes go through the Compose video page and the shared Media3 engine.
The original checklist is retained below as the verification record.

1. Redirect old `openVideoDetailFragment`, `playOnMainPlayer`, and collapsed-player routes
   to the existing Compose video page/shared engine.
2. Remove `fragment_player_holder`, old bottom-sheet behavior, old player broadcasts, and
   `VideoDetailFragment` after confirming there is no legacy collapsed/MAIN entry point.
3. Remove old detail comments/related/description fragments only after confirming the
   Compose video page covers their current callers.
4. Remove `Player`, `PlayerService`, `PlayerHolder`, old player UIs, playback resolvers,
   media-source manager, old queue classes, notification/media-browser code, and obsolete
   player settings after call-site verification.
5. Remove all eight ExoPlayer 2 dependencies when no production/test source imports
   `com.google.android.exoplayer2`.

**Exit gate**

- Only `androidx.media3` playback remains; ExoPlayer 2 dependencies/imports are zero.
- Watch, Play Mode, background, PiP, queue, Up Next, notification, and process recovery all
  use the same queue/session.
- Signed-in Studio, WEB_SAFARI HLS, age-restricted and bot-check scenarios pass.
- No regression in playback start, rebuffering, memory, battery, or session-save jank.

### Phase 4 — Replace remaining XML screens and list infrastructure

#### 4A. Remote playlists

1. Add `:playlist` with Compose list/header/actions and a `PlaylistViewModel`.
2. Implement initial load, continuation, bookmark/unbookmark, Play All/Shuffle, enqueue,
   download, share, video/channel navigation, and error/offline states using repositories.
3. Map extractor items to immutable UI rows; paginate with one active request and durable
   continuation state, not RecyclerView position restoration tricks.
4. Redirect Search, Channel, Library bookmarks, MainActivity, and RouterActivity routes.
5. Delete `PlaylistFragment`, `BaseListInfoFragment`/`BaseListFragment` when unused,
   `InfoListAdapter`, irrelevant holders, playlist XML/menu resources, and pagination views.

#### 4B. Dialogs and local rows

1. Replace `PlaylistDialog`/`PlaylistCreationDialog`/`PlaylistAppendDialog` and old
   `InfoItemDialog` with Compose sheets using the existing `:ui` design system.
2. Reuse one video-action repository for modern menus; do not retain an enum whose only
   purpose is to recreate a legacy dialog.
3. Delete `LocalItemListAdapter` and all holder variants after Compose playlist selection
   reaches feature parity. Remove Groupie if its player chapter usage is already gone.

#### 4C. Settings

1. Define a settings catalog grouped by user purpose: Appearance, Content/Privacy, Playback,
  Downloads, Subscriptions/Notifications, History/Data, Account, Backup, Advanced/Debug.
2. Build Compose screens using typed preference repositories from Phase 2. Preserve every
   supported key, default, dependency, migration, and backup behavior.
3. Implement settings search from a typed catalog rather than parsing XML at runtime.
4. Replace notification configuration and custom duration/action controls with Compose
   equivalents. Keep notification/channel permission handling explicit.
5. Rebuild backup/restore around versioned JSON preferences + validated Room export. Retain
   a bounded, allow-listed importer for older backups until its support window ends; never
   broaden Java deserialization.
6. Remove 13 preference XML screens, preference-search parser/fuzzy adapter, old settings
   fragments/custom views, and unused RecyclerView/preference dependencies after migration.

**Exit gate**

- No active XML content or settings screens remain.
- RecyclerView/ViewPager/Groupie/Markwon/Preference dependencies remain only if justified
  by a deliberately retained Android surface; otherwise remove them.
- All previous settings and playlist actions remain reachable and behaviorally compatible.

### Phase 5 — Replace shell, navigation, and external routing — partially implemented

The Kotlin shell, retained per-tab hosts, typed routes and video overlay are in place. The
Compose shell and `DeepLinkHandler` conversion of `RouterActivity` remain outstanding.

1. Implement a Kotlin `MainActivity` with a Compose shell and a single navigation back stack
   per tab. Preserve Home/Explore/Subscriptions/Library state without fragment recreation.
2. Host the existing video overlay during transition; integrate it into navigation only when
   gesture/player surface continuity can be preserved. Avoid a second navigation framework.
3. Model routes as sealed typed destinations. Pass IDs/URLs and small preview models, not
   large serialized extractor objects.
4. Replace `RouterActivity` and `FetcherService` with a thin Kotlin intent entry point and a
   suspend-based `DeepLinkHandler`. Reuse the same route parser as in-app navigation.
5. Preserve YouTube URL variants, text shares, timestamps, playlist/channel/search intents,
   downloads, playlist-add, ReCaptcha handoff, and caller-safe exported components.
6. Replace static `NavigationHelper` and activity lookups with navigator dependencies.
7. Handle orientation/process recreation with durable navigation/playback state. Avoid
   configChanges as a substitute for correct state restoration.
8. Remove old manifest declarations, compatibility aliases only after an upgrade-path
   review, old layout containers, Fragment/Bridge navigation, and `MainActivity.java`.

**Exit gate**

- Back/reselect/tab/deep-link/process-death behavior is covered by tests.
- No duplicate fragment/activity back stacks or duplicate fetching on navigation.
- Cold/warm start and tab switching are no worse than the Phase 0 baseline.

### Phase 6 — Modernize downloads and file processing

Do not replace proven muxers merely to make them Kotlin. Isolate them behind a tested API,
then replace individual components only when beneficial.

1. Define `DownloadRepository`, `DownloadRequest`, `DownloadProgress`, `DownloadRecord`,
   and `DownloadScheduler` contracts.
2. Store active/finished missions and resume metadata in Room rather than the separate Giga
   SQLite store. Migrate old missions and preserve files, names, selections, and states.
3. Implement downloads with bounded coroutine workers, Media3/OkHttp data sources, explicit
   connect/read/total timeouts, cancellation, retry classification, and SAF writes.
4. Support sequential/parallel byte ranges only where server semantics permit. Use atomic
   temporary files, resume validation, free-space checks, network constraints, and accurate
   notifications. Do not hold a global service lock during network I/O.
5. Keep the Compose DownloadSheet/Footer/Activity and connect them to the new repository.
6. Put MP4/WebM/Ogg/subtitle conversion behind `MediaPostProcessor`. Add byte-level fixture
   tests before replacing the Java stream muxers. Use Media3 Transformer only for formats
   it actually supports correctly; do not assume it replaces every existing muxer.
7. Preserve download estimated sizes, audio/video/subtitle choices, SAF directory settings,
   open/share behavior, and failure recovery.
8. Remove Giga mission/service/store classes and old stream IO only after active downloads
   are migrated or deliberately finalized with an explanatory upgrade path.

**Exit gate**

- Old `downloads.db` is no longer needed after migration.
- Pause/resume/cancel/retry/process death/network change work without corrupt files.
- Download writes and mission JSON parsing never block the main thread.
- No duplicate active download engine remains.

### Phase 7 — Modernize feed, notifications, and startup work

1. Implement a `FeedRepository` with bounded structured-concurrency channel fetching,
   request coalescing, incremental Room writes, deduplication, offline/error state, and
   cancellation. Preserve group/channel semantics and current notification rules.
2. Replace `FeedLoadService` and Rx event bus with explicit refresh triggers and observable
   repository state. Use WorkManager for periodic/deferrable work and a foreground service
   only for user-visible long refreshes that Android requires.
3. Convert `NotificationWorker` to `CoroutineWorker` and batch notification decisions.
   Avoid waking the app for unchanged subscriptions or disabled notifications.
4. Retain coroutine import/export workers but route them through the new repositories and
   versioned backup contracts.
5. Schedule periodic jobs from one scheduler, not Activity recreation. Respect metered
   networks, background restrictions, permissions, and user settings.
6. Initialize noncritical remote config, connection warm-up, diagnostics, and caches lazily
   or in bounded background tasks. Keep account/extractor initialization order correct.
7. Avoid feed refresh during resource-constrained playback only when measurements show
   contention; do not introduce arbitrary global playback/feed locks.

**Exit gate**

- Feed refresh, notifications, imports, and exports survive process death and cancellation.
- No duplicate jobs after rotation/relaunch; no Rx event bus remains.
- Network/request count and refresh duration are no worse than baseline.

### Phase 8 — Simplify errors, WebViews, and diagnostics

1. Keep one typed application error model mapping extraction/network/database/download
   failures to retryable/user-actionable states. Avoid passing legacy `ErrorInfo` across
   every new module.
2. Replace ACRA only if a smaller local crash handler provides the required uncaught-
   exception capture, redaction, report export, and process-safe behavior. Do not silently
   drop crash diagnostics. Keep reporting opt-in/private and remove embedded addresses from
   generic components.
3. Keep ReCaptcha, login, and PoToken WebViews separate and purpose-scoped. Enforce host and
   scheme allowlists, disable unneeded file/content access, redact cookies/tokens, and
   release instances on completion.
4. Do not rewrite the signed-in account/Studio path as part of general error cleanup.
   Preserve credential separation, Keystore storage, host-scoped cookies, and token caches.
5. Keep LeakCanary and detailed logging debug-only. Gate debug initialization explicitly,
   avoid per-frame/network sensitive logs, and remove stale Stetho catalog entries.
6. Add structured performance breadcrumbs without collecting watch history or account data.
7. Remove old ErrorActivity/ErrorUtil/ErrorInfo only after every current entry point has an
   equivalent error destination and report action.

**Exit gate**

- No startup WebView, no sensitive release logs, no exported accidental error surface.
- Crash reports and user-facing recovery still work in optimized builds.
- Anonymous and signed-in extraction behavior remains intact.

### Phase 9 — Final dependency and source cleanup

Only after the relevant phases pass their gates:

1. Verify zero references to ExoPlayer 2, old player package, old detail fragment,
   BaseList/InfoList, old settings registry, Giga, Bridge/StateSaver, and Rx packages.
2. Remove unused Gradle artifacts: ExoPlayer 2, RxJava/RxAndroid/RxBinding, Room/Work Rx,
   Groupie, Bridge/StateSaver and kapt, old Preference/RecyclerView/ViewPager libraries,
   Markwon, Stetho catalog entries, and unused file-picker bridges.
3. Remove obsolete layouts, menus, drawables, string keys, notification actions, manifest
   components, ProGuard keep rules, test fixtures, and compatibility aliases.
4. Remove redundant caches, preference files, session formats, and old DBs only after a
   successful migration and backup safeguard.
5. Reconcile `old_codes.md`, `old-codes.md`, `PROJECT_SUMMARY.md`, and this plan with the
   actual final architecture. Do not leave old file counts presented as current facts.
6. Consider `:shared`/`:desktopApp`/`:iosApp` removal or application-ID migration only as
   separately approved product decisions. They are not prerequisites for removing the old
   Android player and screens.

## 6. Workstream dependency map

```text
Phase 0 safety net
   └─ Phase 1 boundaries
       └─ Phase 2 suspend/Flow data
           ├─ Phase 3 unified Media3 playback ───────────────┐
           ├─ Phase 4 Compose playlists/dialogs/settings     │
           ├─ Phase 6 downloads (independent after core)     │
           └─ Phase 7 feed/workers                            │
               └─ Phase 5 final shell/navigation <────────────┘
                   └─ Phase 8 diagnostics finalization
                       └─ Phase 9 final deletion/dependency audit
```

Phases 3, 4, 6, and 7 can proceed in separate focused branches once their core interfaces
are stable, but should not all change the same host classes concurrently. Playback is the
highest-value migration; Settings and remote playlists are the clearest old UI migrations.

## 7. Testing and acceptance matrix

Run builds/tests only when the user authorizes them. At that point, use a combination of
JVM tests, Room tests, Compose tests, manifest/deep-link tests, and real-device smoke tests.

### Required for every phase

- Compile affected modules and run their focused tests before broader tests.
- Verify migration from the previous app version with populated user data.
- Exercise rotation, background/foreground, process recreation, offline, slow network, and
  error retry where relevant.
- Check anonymous playback and the signed-in Studio fallback after any extractor, account,
  playback, network, WebView, or preference change.
- Remove only files with zero semantic callers; XML string references and manifest aliases
  must be checked in addition to source imports.

### Playback matrix

- VOD up to supported quality, progressive/DASH/HLS, live/ended live, age-restricted content,
  captions, speed, quality switching, seek/timestamp links, resume, autoplay and queue edit.
- Play All/Shuffle, append/next/remove/move/reorder, saved session restore, screen-off audio,
  headset disconnect, Bluetooth controls, notification actions, PiP enter/exit, and app revisit.
- 401/403/404/410 link expiry, bot check, account expiry, Studio fallback, network switch,
  and low-memory process recovery.

### Data/UI matrix

- Remote/local playlist pagination and actions; search/channel/bookmark/deep-link entry.
- Every Settings key/default/migration and backup from an older supported version.
- Subscription groups/import/export, history removal/clear, reactions, Watch Later, and resume.
- Downloads with SAF, insufficient storage, cancellation, retry, process death, open/share,
  media conversion, subtitles, and upgrade with unfinished missions.

### Performance acceptance

Compare the same optimized build, device, content, and network against Phase 0:

- No regression in cold/warm start, tab switching, video start, or frame jank.
- No duplicate extraction for router → video-page handoff.
- No main-thread disk/network/bulk JSON work in traces.
- No dual playback engine/cache and no continuously hot legacy player service.
- Bounded memory/cache growth during a long playback and browsing session.
- Reduced redundant Room invalidations and background network work.

## 8. Efficiency backlog after structural migration

These optimizations should follow profiling, not be assumed beneficial:

1. Share metadata and in-flight extraction across router, pages, and playback.
2. Refresh JS player by URL/hash; prepare QuickJS updates off the critical playback path.
3. Bound total extraction time and avoid unnecessary fallback requests while retaining Studio.
4. Preload the next queue item and defer subtitles so neither blocks first playback.
5. Avoid write-through streaming caches and duplicate thumbnail/API disk caches.
6. Batch metadata and progress writes; load channel progress in batches, not per row.
7. Choose thumbnail variants based on display size and network policy.
8. Use Coil's own bounded disk cache and size images from actual constraints.
9. Skip metered warm-up/feed work when not useful and honor user data preferences.
10. Add baseline profiles and startup tracing only after the architecture stabilizes.

The existing `smoothness-and-reliability.md` contains additional measured/static findings
and implementation status. Re-check each item against current source before applying it;
do not repeat fixes already marked complete.

## 9. Recommended implementation batches

To keep the work manageable, use this order of small, reviewable batches:

1. **Safety batch:** compatibility tests, data export/migration tests, dead resource cleanup.
2. **Foundation batch:** Kotlin composition root, navigator/gateway/preference interfaces,
   lazy WebView, shared dispatcher/scope policy.
3. **Data batch:** Room suspend/Flow repositories and hosts; remove Rx domain by domain.
4. **Playback batch A:** shared Media3 queue/session, versioned saved state, Up Next.
5. **Playback batch B:** Play Mode/background/notifications, then Android PiP.
6. **Playback deletion batch:** old detail/MAIN/player/ExoPlayer 2 and their resources.
7. **UI deletion batch:** Compose remote playlist and dialogs, then BaseList/holders/Groupie.
8. **Settings batch:** Compose catalog/screens/search/backup, then XML preference removal.
9. **Downloads batch:** Room-backed coordinator/workers, SAF/post-processing compatibility.
10. **Feed/startup batch:** coroutine feed/work scheduler, lazy startup, cache policy.
11. **Shell batch:** Kotlin navigation/deep links, preserved tab state, final manifest cleanup.
12. **Final batch:** error/diagnostics consolidation, zero-reference audit, docs and benchmarks.

## 10. Definition of done

The modernization is complete only when all of the following are true:

- No active Java/XML content screens or Settings screens remain.
- Play Mode, watch, background, and PiP share one Media3 engine, queue, and media session.
- Old `VideoDetailFragment`, ExoPlayer 2, Giga, BaseList/InfoList, Bridge/StateSaver, and
  unintended RxJava dependencies are gone, or explicitly documented as retained exceptions.
- Room and backup migrations preserve all supported user data and old downloads/sessions.
- External links, notifications, process recreation, downloads, feed updates, and account
  flows have regression coverage.
- The signed-in Studio fallback and WEB_SAFARI playback still work.
- Performance is measured against baseline and shows no user-visible regression.
- Documentation describes the new source of truth for each subsystem, with obsolete legacy
  maps marked historical rather than current.
                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                