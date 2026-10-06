# CleanPipe: handoff notes

Last updated 2026-10-06 (end of the design/search session). Written for the next agent picking up this work.

## Project

- **What:** CleanPipe, a YouTube-only fork of NewPipe (Android). The user is redesigning it into a
  modern, YouTube-like app.
- **Repo:** `/home/shid/Projects/CleanPipe-dev/NewPipe-dev`. This is the only working copy.
  - `NewPipe-dev/NewPipe-dev/` (nested) is an old 17 Sep copy. It is excluded via
    `.git/info/exclude`. Don't touch it.
  - `/home/shid/Projects/CleanPipe (3)/` is empty.
- **Git:**
  - `git init` was done on 2026-10-05, on branch `dev`.
  - One commit, tagged `snapshot-before-new-player-page`, holds the state before the rewrite.
  - **Everything since is uncommitted.** Commit only when the user asks.
  - Stay on `dev`. On any other branch the debug build gets a different app id
    (`.debug.<branch>`) and installs as a second app without the user's data.
- **User's direction:** stop patching the old "clanky" code. Write new code for the video page
  and player, and don't depend on the old player/detail classes.
  - The user is also building a "CleanPipeExtractor" to replace NewPipeExtractor later.
  - The data seam for that swap is `StreamRepository` / `CommentsRepository` in the new module.

## Where things stand (read this first)

- **Git:** `dev`. Commits: `e0819c3` (notes), `824524f` (`:search`), `fc661a9` (`:videopage`), `4fa6a3e`
  (snapshot). The Home + Library build (below) is uncommitted until the user asks.
- **Workflow the user wants:** *design first, logic and patches later.* Designs are made as private Design
  canvases (links below), reviewed by the user (they comment on boards), then built as brand-new code that
  replaces the old NewPipe screens ([[new-code-replaces-old]]), never patched onto them.
- **Built and installed, not yet verified on the phone:** `:videopage` (video page + mini player, perf pass
  done, user said it "feels better") and `:search` (committed, installed).
- **Built (2026-10-06), not yet verified on the phone:** Home and Library as new modules, the 4-tab footer,
  drawer removed (see "Home and Library: built" below).
- **Built (2026-10-06), not yet verified on the phone:** Subscriptions as module `:subscriptions` (see "Subscriptions: built").
- **Designed, not built:** Explore. The Explore tab shows the old default kiosk (`DefaultKioskFragment`) until it is built.
- **Pending decisions / next steps:**
  1. User reviews the Subscriptions canvas.
  2. Settings: fix the settings *logic* first (what options CleanPipe really needs), then redesign the page.
  3. Explore's channel strip "All" should open the Subscriptions channel list (not yet designed on the
     Explore canvas).
  4. Build Explore and Subscriptions (designed); the user picks the order.
  5. Older gaps: rotation flash, Play mode/popup/background on the new engine, cold start time, unit
     tests. ("Play all" queues now exist on the new engine.)
- **Gradle:** run one Gradle command at a time (a second daemon made a build take 25 min instead of 1 min).
  Release-style builds also run lint, which is very slow here: skip `-x lintVitalAnalyzeContinuous
  -x lintVitalReportContinuous -x lintVitalContinuous`.

## How to build, install and test

```bash
cd /home/shid/Projects/CleanPipe-dev/NewPipe-dev
./gradlew :app:assembleDebug -q        # 2–15 min.
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- **What the build runs:** `preDebugBuild` runs `formatKtlint`, `runCheckstyle` (Java:
  unused imports, full Javadoc `@param` tags), `runKtlint` and `checkDependenciesOrder`. All
  must pass.
- **Version catalog:** every section of `gradle/libs.versions.toml` must be sorted
  alphabetically (checked by the build).
- **Faster check:** `./gradlew :videopage:compileDebugKotlin` compiles only the new module.
  ktlint/checkstyle only run on `:app`.
- **Debug package:** `org.schabi.newpipe.debug`.
- **Phone:**
  - Samsung A02, Android 12, 720×1600, adb serial `R9ZR8018DLD`.
  - It is often disconnected. The user says "connected" when it's back.
- **Screen coordinates (Home screen):**
  - The search box is around (357, 882). Tapping it shows "Recent searches".
  - `adb shell input text` has been unreliable. Tapping a recent search ("kurzgesagt" at about
    (225, 850)) works better.
  - Take screenshots with `adb exec-out screencap -p`, then shrink to 40% with `magick`.
- **The user often stops on-device automation midway** (they test in parallel). Keep device runs
  short, report what you saw, and don't fight for the phone.

## Design reference

- **Canvas** ("CleanPipe Video Page", private Design artifact):
  https://claude.ai/artifact/6u1Dk8NHUrxiy79SptTSvY
- **Row 1, the video page:**
  - Loading, with skeletons and an instant preview.
  - Loaded.
  - Scrolled, with the player pinned.
  - Comments as Reddit-style threads.
- **Row 2, the mini player:**
  - Drag-down transition.
  - Floating card (**chosen**).
  - Full-width bar (rejected).
  - Swipe to close.
- The user downloaded the artboards as zips to `~/Downloads/download*`. They are identical to the
  canvas.
- **Decisions the user made:**
  - Title on its own line above the channel row (avatar · name / subscribers · bell ·
    Subscribe).
  - No minimize-arrow button.
  - Subtitles / speed / quality pills at the top right of the video.
  - Compact control strip under the video: ⏪10 ▶ 10⏩ in the center, time on the left,
    fullscreen on the right.
  - Comments threaded Reddit-style, with collapsible thread lines.
  - Floating rounded mini-player card above the bottom nav.
  - Swiping the card sideways closes playback.
  - Back on the full page minimizes it.

## Search design (approved 2026-10-06)

- Canvas "CleanPipe Search": https://claude.ai/artifact/Sbz1XC8RfSPDTJ9p14ygT7
- Screens: recent searches, suggestions, results, filters sheet, loading, no results.
- **Compact results chosen** (168×94 thumbnail on the left) over full-width cards.
- **Built (2026-10-06) as module `:search`** (`org.cleanpipe.search`, no dependency on `:app`). The old
  `SearchFragment`, its suggestion adapter and its layouts are deleted.
  - `Search.install(AppSearchHost)` in `App.kt`. `NavigationHelper.openSearchFragment` shows
    `Search.newScreen()` (still tagged `SEARCH_FRAGMENT_TAG`).
  - `MainActivity` hides the toolbar (and its top margin) while a search screen is resumed, via
    FragmentLifecycleCallbacks. The bottom nav stays visible, so the mini player keeps its usual
    place (the design had no nav).
  - Files: `SearchHost` (prefs, history, subscriptions, navigation, video menu = old InfoItemDialog,
    link detection, reCAPTCHA); `data/SearchRepository` (the only extractor seam);
    `ui/SearchViewModel`; `ui/SearchScreen` (Fragment + Back callback + voice search);
    `ui/sections/*` (TopBar, Suggestions, ResultRows (compact), Results (chips, paging, states),
    FiltersSheet).
  - The extractor has only content filters (all/videos/channels/playlists + music_*). No upload
    date, duration or sort filters, so the sheet has Type and YouTube Music only.
  - Not yet verified on the device.

## Home and Library: built (2026-10-06)

- **Modules** (none depends on `:app`):
  - `:ui` (`org.cleanpipe.ui`): what the new screens share. `theme/Theme.kt` (`UiTheme` LIGHT/DARK/BLACK,
    `UiColors`, `UiScreenTheme`, `themeAccent`), `theme/UiIcons`, `VideoItem` (one video model for every
    list), `VideoActions` (open, playAll, prefetch, background, popup, queue, save, download, watched,
    channel), `Formats` (counts, durations, "2 hours ago", views), `ComposeScreen` (Fragment base),
    `components/` (VideoThumbnail, VideoCard = Home's full-width card, VideoRow = compact, VideoTile =
    shelf, skeletons, EmptyState, InfoBanner, ProgressLine, ScreenTopBar, OverflowMenu, SectionHeader,
    LinkRow, dialogs), `menu/VideoMenuSheet` (design board 7), `feed/SubscriptionFeed` (shared with the
    future Subscriptions tab), `onlineFlow`, `shareText`. **`:search` does not use `:ui` yet** (it has its
    own copies of theme/icons/rows; migrate it later).
  - `:home` (`org.cleanpipe.home`): `Home.install/newScreen/isHomeScreen`, `HomeHost`, `HomeScreen`,
    `HomeViewModel` (states Starting / FeedOff / NoChannels / Loading / Feed with Offline or UpdateFailed
    banner), `HomeContent` (top bar tucks away on scroll, pull to refresh, design boards 1-7).
  - `:library` (`org.cleanpipe.library`): `Library.install/newScreen/historyScreen/watchLaterScreen/
    playlistScreen/isLibraryScreen`, `LibraryHost` (+ `WatchHistory`, `Playlists`, `PlaylistSummary`,
    `HistoryEntry`), `LibraryScreen` (History and Watch later shelves, playlists incl. bookmarked YouTube
    ones, then Downloads / Settings / About), `HistoryScreen` (by day, search, remove, clear),
    `PlaylistScreen` (Watch later and own playlists: Play all, Shuffle, rename, delete, remove watched,
    clear, share link, use as cover, remove entry).
- **App side:** `newui/` (`AppVideoActions`, `AppSubscriptionFeed` on FeedDatabaseManager +
  FeedEventManager + FeedLoadService, `VideoItems.kt` conversions + `uiTheme`), `homepage/AppHomeHost`,
  `librarypage/AppLibraryHost`; installed in `App.kt`.
- **"Subscriptions on Home"** reuses the existing pref `show_subscriptions_on_home` (default off).
- **Video page queue:** `VideoPage.openQueue` / `enqueue` (PlaybackEngine `queue`): Play all, Shuffle,
  tapping a playlist entry and the menu's "Add to queue" play in order; opening anything else ends the
  queue. The page's "Up next" still shows related videos, not the queue.
- **Navigation:** `MainActivity` has 4 tabs (Home, Explore, Subscriptions, Library); every tab sits on
  top of Home in the back stack (`NavigationHelper.openTab`, tags `*_TAB_TAG`); reselecting a tab returns
  to its first screen; the footer selection follows Back (`syncBottomNavigation`). The toolbar hides on
  Search, Home and Library screens (`hasOwnTopBar`). **Drawer removed** (layouts deleted).
- **Deleted old code:** `MainFragment`, `BookmarkFragment`, `StatisticsPlaylistFragment`,
  `LocalPlaylistFragment`(+ViewModel), `BaseLocalListFragment`, their layouts, `Tab.getFragment`,
  `TabsManager.getHomeTabs`, drawer layouts.
- **Left out on purpose:** "Download all" on Watch later / playlists (no batch download exists);
  playlist reordering (drag); the "Show playlists on Home" setting no longer does anything (settings
  pass).

## Subscriptions: built (2026-10-06)

- **Module `:subscriptions`** (`org.cleanpipe.subscriptions`, no dependency on `:app`): `Subscriptions.install/newScreen/
  channelsScreen/importScreen/groupScreen/isSubscriptionsScreen`, `SubscriptionsHost`. Screens: feed with a channel-profile
  strip (red ring = unwatched upload from the last 3 days that the user hasn't passed by opening the channel; "All"
  and the people icon open the list), updating card, empty state; Channels list (filter, sort, group chips, bell, options
  sheet with Open / Notify / Groups / Share / Unsubscribe); group editor (new/edit/delete, discard prompt); Import and
  export (YouTube export, CleanPipe backup, channel link = follow one channel, export).
- **App side:** `subscriptionspage/AppSubscriptionsHost` (groups = old `feed_group` tables, import/export = old workers).
  The backup JSON now also carries groups (`SubscriptionData.groups`, restored by `SubscriptionImportWorker`).
- **Deleted old code:** `SubscriptionFragment/ViewModel`, `SubscriptionsImportFragment`, `FeedFragment/ViewModel/State`,
  group dialogs and Groupie items, their layouts, `NavigationHelper.openFeedFragment/openSubscriptionsImportFragment`.
  Kept for the settings pass: `SubscriptionsImportExportHelper` + `ImportConfirmationDialog` (Backup settings page).
- **Not verified on the device.** Group feeds (a feed per group) no longer exist; the feed is all channels.

## Home / Explore / Library designs (2026-10-06)

- Home canvas: https://claude.ai/artifact/BniAcY7grv7JpCqmgAWk9r. Library canvas: https://claude.ai/artifact/Nng9jGuVUwSs2u4xasaqPJ.
- Home is clean: only subscription videos, only if "Subscriptions on Home" is on in Settings. The channel
  strip, Continue watching, Trending, channel groups and Customize move to a new **Explore** tab.
- Footer becomes Home / Explore / Subscriptions / Library. **The drawer (sidebar) is removed.** Settings,
  Downloads and About move to the bottom of Library.
- Library boards approved: 1 Library, 3 History, 4 Watch later, 6 a playlist. Rejected as redundant and
  removed: end of page, Playlists grid, empty state, New playlist sheet. **Settings is not approved**
  ("generic"): fix the settings logic first, then redesign the page.
- Explore canvas = rows 8-10 of the Home canvas: channel strip, Continue watching, Trending, Customize
  Explore (no "Latest" chip, that is Home's feed).
- Subscriptions canvas: https://claude.ai/artifact/LBdh7QGsqBzqYHVWo2SGND. Boards: feed, updating, channels
  list (bell + more per channel), channel options, new group, empty, import/export. The feed starts with a
  **channel-profile strip** (All + avatars with red rings for new videos), like YouTube. The user rejected
  group chips there (groups stay in the channels list / channel options). The feed always works; the
  "Subscriptions on Home" setting only mirrors it onto Home. Awaiting the user's review.

## Architecture of the new code: module `:videopage`

- **Package:** `org.cleanpipe.videopage`, Kotlin + Compose + **Media3 1.11.1**.
- **Isolation:** the module has **no dependency on `:app`**. The app plugs in through
  `VideoPageHost`.

| File | Role |
|---|---|
| `VideoPage.kt` | Public API: `install(host)`, `attach(activity, container, listener): PageLayer`, `open(context, request)`, `prefetch()`, `handleIntent()` (action `ACTION_SHOW_PAGE`, used by the notification). |
| `VideoPageHost.kt` | What the app provides: OkHttp client, user agent, notification icon, `VideoPagePreferences`, `SubscriptionGateway`, `WatchHistoryGateway`, `mainScreenIntent`, channel/download/playlist/Play mode/popup hooks, `onPlaybackStarting` (stops the old player), `handleLoadError` (reCAPTCHA). |
| `VideoRequest.kt` | Parcelable request carrying preview data; `VideoRequest.of(StreamInfoItem)`. |
| `data/StreamRepository.kt` | Loads StreamInfo; requests for the same video share one call (prefetch); 30-minute cache. |
| `data/Comments.kt` | `CommentsRepository` (pages and replies) and `CommentThreading`, which nests YouTube's flat replies by their leading "@mention" (max depth 3). |
| `data/Channel.kt`, `Images.kt`, `Formats.kt` | Sub-channel rule (as in the old app), picking image sizes, compact counts, durations, dates. |
| `playback/PlaybackEngine.kt` | Singleton owning the ExoPlayer: `play`, `changeQuality(null = Auto)`, speed, captions (attaches only the preferred subtitle track; turning CC on rebuilds the source in place), `setVideoTrackEnabled` (background audio), `warmUp`, `release`. Also: resume and progress saving through the host, one retry with fresh links on 403/410, autoplay next on ENDED. |
| `playback/StreamSelector.kt` | Picks video/audio/subtitles and the quality list. Ported rules: preferred resolution or the closest below, preferred container, supported itags, video-only + best audio. |
| `playback/MediaSourceBuilder.kt` | Plan → Media3 MediaSource: progressive/DASH/HLS, YouTube generated DASH manifests (progressive, OTF, ended live), live streams, sideloaded subtitles via `SubtitleExtractor`. Own `SimpleCache` in `videopage-media`. |
| `playback/YoutubeDataSource.kt` | Wraps the OkHttp data source for `/videoplayback`: POST body `x\0`, `&rn=`, `&range=`, web/visionOS headers. |
| `playback/YoutubeLiveManifestParser.kt` | Live DASH fix (availabilityStartTime = 0). |
| `playback/PlaybackService.kt` | `MediaSessionService` around the engine's player: notification, lock screen. Its session activity opens the main screen with `ACTION_SHOW_PAGE`. |
| `ui/VideoPageOverlay.kt` | Implements `PageLayer`: adds a `ComposeView` to the app container; handles lifecycle (video track off in onStop, dismiss on finish), orientation/fullscreen, the action handlers, and player warm-up on idle. |
| `ui/PageLayer.kt` | **The page and mini player as one layer.** `expansion` goes from 0 (mini) to 1 (full). Animated values are read only in layout/draw lambdas (no recomposition per frame). The video is laid out at full size and scaled with `graphicsLayer` (TextureView). Gestures: drag the video down to minimize, drag the card up or tap it to expand, swipe the card sideways to dismiss. Also `WindowChrome` (status bar, fullscreen). |
| `ui/PageBody.kt` | Control strip + LazyColumn (info card, comments teaser, sticky Up next) + comments/description sheets. Kept composed while minimized and moved off-screen. |
| `ui/PageController.kt`, `PageBackHandler.kt` | Process-wide mode (`HIDDEN` / `MINI` / `EXPANDED`), show requests, fullscreen flag, and the Back registry with priorities (sheet > fullscreen > minimize). |
| `ui/VideoPageViewModel.kt` | Details, comments (pages, replies, collapse), subscription, autoplay; follows the engine when it auto-advances; `close()`. |
| `ui/sections/*` | `PlayerArea` (video, captions, pills and menus, seek bar, double-tap seek, fullscreen overlay, `compact` mode), `ControlStrip`, `InfoCard`, `CommentsTeaser`, `CommentsSheet`, `DescriptionSheet`, `UpNext`, `MiniPlayerBar`, `Sheet`, `SeekBar`. |
| `ui/theme/*` | Colors from the design (dark / black / light, accent taken from the app theme) and icons (the design's SVG paths as ImageVectors). |
| `res/values/strings.xml` | All UI strings (`vp_*`). |

### App-side integration (old code touched)

- **Build files:** `settings.gradle.kts` (`include(":videopage")`), root `build.gradle.kts`
  (plugin alias `android.module`), `gradle/libs.versions.toml` (media3, lifecycle-runtime-compose,
  coroutines-android), `app/build.gradle.kts` (`implementation(projects.videopage)`).
- **`app/.../videopage/AppVideoPageHost.kt`:** the host implementation. Uses
  SubscriptionManager, HistoryRecordManager, settings keys, DownloadDialog, PlaylistDialog,
  NavigationHelper, ThemeHelper and ReCaptchaActivity.
- **`App.kt`:** `VideoPage.install(AppVideoPageHost(this))`.
- **`MainActivity.java`:**
  - Attaches the layer to the new `@id/video_page_container` (a FrameLayout with 24dp elevation
    in `activity_main.xml`).
  - Calls `videoPageLayer.handleBack()` first in `onBackPressed`.
  - Calls `VideoPage.handleIntent` in `onCreate` and `onNewIntent`.
  - `onVideoPageLayerChanged` slides the bottom nav (`translationY = height * fraction`) and sets
    `fragment_holder`'s bottom margin to 136dp while the page or mini player is shown (64dp
    otherwise).
- **`NavigationHelper.java`:** `openVideoDetailFragment` / `openVideoDetail` now open the new
  page. Added `openVideoPage(Context, StreamInfoItem)` for instant previews. A handed-over play
  queue's recovery position is used as the start position.
- **`BaseListFragment.java` and `FeedFragment.kt`:** call `openVideoPage(..., item)`.
- **`ListHelper.java`:** added public `getPreferredResolution(context)`.
- **Still present but no longer used by the video page:** the old `VideoDetailFragment`, the old
  player (ExoPlayer 2.19, `PlayerService`) and the `fragment_player_holder` bottom sheet. Play
  mode, popup and the background player still run on the old player.

## Current status (2026-10-06)

- **Builds:** the full `:app:assembleDebug` passes, including ktlint and checkstyle.
- **Installed on the phone:** the build with the smooth-transition rewrite (TextureView, no
  per-frame recomposition, PageBody kept alive, open starts after the first frame, player warm-up).
- **Not yet verified on device:**
  - Whether the open/minimize transition is now smooth. The user reported the previous build
    "transition is not smooth, both while opening a video and minimising it".
  - Mini player tap/drag/swipe.
  - Notification and background audio.
  - Fullscreen and rotation.
  - Subtitles, quality and speed.
  - Autoplay next.
  - Resume.
  - Threaded comments on real data.
- **Last attempt to measure:** `dumpsys gfxinfo <pkg>` reported 0 frames, and the screenshots
  showed the app still on Home. The scripted tap on the search box didn't open search that time,
  so no video was opened. Retry with `dumpsys gfxinfo <pkg> framestats` after confirming each
  step with a screenshot.
- **Fixed earlier this session:** a crash on opening a video. `VideoPageActivity` built action
  handlers using `viewModel::` before `onCreate`. That activity has since been removed in favor of
  the overlay layer.

## Performance pass (2026-10-06, after the status above)

- Verified by the user on the phone: "feels better now" (transition and player). Not measured with gfxinfo.
- Changes: `PlaybackEngine.play` selects streams and builds the MediaSource on `Dispatchers.Default`
  (only `setMediaSource`/`prepare` on main); `PageLayer` fades body/mini bar with
  `CompositingStrategy.ModulateAlpha`, reuses one `Paint`, and draws the blur shadow only for
  expansion < 0.5; `StreamSelector` prefers MP4/H.264 over WebM/VP9 at the same resolution unless the
  user set a container (the old dedupe depended on extractor order); precompiled regexes.
- Release-like build: `:app:assembleContinuous` (debug-signed, minified, id `.continuous`). It needed
  `matchingFallbacks += "release"` (added in `app/build.gradle.kts`). Lint makes it very slow and
  swap-heavy on this machine: skip with `-x lintVitalAnalyzeContinuous -x lintVitalReportContinuous
  -x lintVitalContinuous`. Not built successfully yet.
- The debug build runs Compose much slower than release; judge smoothness on a release-like build
  when possible.

## Known gaps / next steps

1. Verify the transitions and the mini player on the device. Tune spring/thresholds in
   `PageLayer.kt` (`FLING_VELOCITY`, the 0.7/0.3 fractions, stiffness 420).
2. `MainActivity` has no `configChanges`, so rotation recreates it (and the overlay). Expect a
   brief flash entering/leaving fullscreen. Consider handling orientation in place.
3. Playlist "play all" queues aren't carried into the new page: it plays one video and then Up
   next.
4. Play mode, popup and background still use the old player. The plan is to rebuild them on the
   new engine and then delete the old player and `VideoDetailFragment`.
5. **Performance plan from the last session:** cold start was 8.3 s for the debug build vs 1 s for
   NewPipe release. Causes: debug dex/JIT, ACRA and WorkManager on startup, Stetho/LeakCanary, and
   `new WebView(this)` in `MainActivity.onCreate`. Fix order: lazy WebView, defer ACRA and
   WorkManager, add a baseline profile, then measure again.
6. No unit tests yet. `StreamSelector`, `CommentThreading`, `Formats` and `Timestamps` (in
   `RichText.kt`) are pure and easy to test.

## History

- Previous session transcript (UI redesign, Play mode fixes, the original plan):
  `/home/shid/.claude/projects/-home-shid-Projects/89dc630a-ae38-4e5e-bdb8-d8f7b8a1407c.jsonl`
- This session (module, design canvas, mini player):
  `/home/shid/.claude/projects/-home-shid-Projects/9d1dbe51-d002-463d-bc9f-3d050d5ed563.jsonl`
