package org.cleanpipe.app

import android.animation.ValueAnimator
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.IntentCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.PreferenceManager
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Objects
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.cleanpipe.app.core.navigation.AppNavigator
import org.cleanpipe.app.core.navigation.AppTab
import org.cleanpipe.app.core.navigation.MainNavigationHost
import org.cleanpipe.app.core.navigation.RetainedTabNavigator
import org.cleanpipe.app.core.playback.Media3Playback
import org.cleanpipe.app.core.playback.PictureInPicture
import org.cleanpipe.app.databinding.ActivityMainBinding
import org.cleanpipe.app.download.DownloadFooterHost
import org.cleanpipe.app.error.ErrorUtil
import org.cleanpipe.app.local.feed.notifications.NotificationWorker
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.playmode.NowPlayingCardController
import org.cleanpipe.app.playmode.PlayModeSessionStore
import org.cleanpipe.app.settings.migration.MigrationManager
import org.cleanpipe.app.util.DeviceUtils
import org.cleanpipe.app.util.KEY_LINK_TYPE
import org.cleanpipe.app.util.KEY_MAIN_PAGE_CHANGE
import org.cleanpipe.app.util.KEY_OPEN_SEARCH
import org.cleanpipe.app.util.KEY_SEARCH_STRING
import org.cleanpipe.app.util.KEY_SERVICE_ID
import org.cleanpipe.app.util.KEY_THEME_CHANGE
import org.cleanpipe.app.util.KEY_TITLE
import org.cleanpipe.app.util.KEY_URL
import org.cleanpipe.app.util.Localization
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.PermissionHelper
import org.cleanpipe.app.util.ServiceHelper
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.app.util.image.CoilHelper
import org.cleanpipe.app.views.FocusAwareCoordinator
import org.cleanpipe.app.views.FocusOverlayView
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.ServiceList
import org.cleanpipe.extractor.StreamingService
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.ui.components.showInfoBoxDialog
import org.cleanpipe.videopage.PageLayer
import org.cleanpipe.videopage.PictureInPictureMode
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoPagePlayback
import org.cleanpipe.videopage.VideoRequest

/**
 * Android entry point. Navigation is owned by [RetainedTabNavigator], playback by Media3, and
 * screens by their feature modules. No legacy player fragments or global fragment back stack.
 */
class MainActivity : AppCompatActivity(), MainNavigationHost {
    private lateinit var binding: ActivityMainBinding
    private lateinit var tabs: RetainedTabNavigator
    private lateinit var preferences: SharedPreferences
    private lateinit var nowPlaying: NowPlayingCardController
    private var videoPage: PageLayer? = null
    private var footerHide = 0f
    private var toolbarHide = 0f
    private var pageExpandFraction = 0f
    private var barsAnimator: ValueAnimator? = null
    private var toolbarRoom = 0
    private var miniPlayerShown = false
    private var cardBottomInset = 0
    private var nowPlayingSnapshot = NowPlayingCardController.Snapshot.HIDDEN
    private var pipJob: Job? = null

    override lateinit var navigator: AppNavigator
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        Localization.migrateAppLanguageSettingIfNecessary(applicationContext)
        if (ServiceHelper.getSelectedServiceId(this) != ServiceList.YouTube.serviceId) {
            ServiceHelper.setSelectedServiceId(this, ServiceList.YouTube.serviceId)
        }
        ThemeHelper.setDayNightMode(this)
        ThemeHelper.setTheme(this, ServiceHelper.getSelectedServiceId(this))
        super.onCreate(savedInstanceState)
        preferences = PreferenceManager.getDefaultSharedPreferences(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.bottomNavigation.setItemActiveIndicatorEnabled(false)
        binding.bottomNavigation.itemRippleColor = ColorStateList.valueOf(Color.TRANSPARENT)
        toolbarRoom = (binding.fragmentHolder.layoutParams as ViewGroup.MarginLayoutParams).topMargin
        setSupportActionBar(binding.toolbarLayout.toolbar)
        binding.toolbarLayout.toolbar.setNavigationOnClickListener { tabs.handleBack() }
        binding.toolbarLayout.toolbarSearchContainer.root.visibility = View.GONE
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            showBars()
            val tab = tabForItem(item.itemId) ?: return@setOnItemSelectedListener false
            tabs.selectTab(tab)
            true
        }
        binding.bottomNavigation.setOnItemReselectedListener { item ->
            showBars()
            tabForItem(item.itemId)?.let(tabs::reselectTab)
        }
        binding.root.setScrollListener(object : FocusAwareCoordinator.ScrollListener {
            override fun onScrolled(dy: Int) {
                barsAnimator?.cancel()
                setBarsHide(footerHide + dy, toolbarHide + dy)
            }

            override fun onScrollEnded() {
                animateBarsTo(
                    if (footerHide > binding.bottomNavigation.height / 2) binding.bottomNavigation.height.toFloat() else 0f,
                    if (toolbarHide > binding.toolbarLayout.root.height / 2) binding.toolbarLayout.root.height.toFloat() else 0f
                )
            }
        })

        videoPage = VideoPage.attach(this, binding.videoPageContainer, ::onVideoPageLayerChanged)
        DownloadFooterHost.attach(this, binding.downloadFooterContainer)
        navigator = RetainedTabNavigator(this, savedInstanceState, videoPage, ::onNavigationChanged)
        tabs = navigator as RetainedTabNavigator
        setupNowPlaying()
        if (DeviceUtils.isTv(this)) FocusOverlayView.setupFocusObserver(this)
        if (!handlePlaybackScreenIntent(intent)) VideoPage.handleIntent(intent)
        if (intent?.action == PictureInPicture.ACTION_ENTER_PIP) {
            requestPictureInPictureWhenReady()
        } else if (savedInstanceState == null) {
            handleContentIntent(intent)
        }
        if (PermissionHelper.checkPostNotificationsPermission(this, PermissionHelper.POST_NOTIFICATIONS_REQUEST_CODE)) {
            NotificationWorker.initialize(this)
        }
        if (!DEBUG) showKeepAndroidDialog()
        MigrationManager.showUserInfoIfPresent(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        tabs.save(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        nowPlaying.start()
        preferences.edit().putBoolean(KEY_IS_IN_BACKGROUND, false).apply()
    }

    override fun onResume() {
        Localization.initPrettyTime(Localization.resolvePrettyTime())
        super.onResume()
        if (preferences.getBoolean(KEY_THEME_CHANGE, false)) {
            preferences.edit().putBoolean(KEY_THEME_CHANGE, false).apply()
            ActivityCompat.recreate(this)
        } else if (preferences.getBoolean(KEY_MAIN_PAGE_CHANGE, false)) {
            preferences.edit().putBoolean(KEY_MAIN_PAGE_CHANGE, false).apply()
            recreate()
        }
    }

    override fun onStop() {
        nowPlaying.stop()
        super.onStop()
        preferences.edit().putBoolean(KEY_IS_IN_BACKGROUND, true).apply()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        // PiP reparents this activity's video surface: drop the page controls while it is small.
        PictureInPictureMode.setActive(isInPictureInPictureMode)
    }

    override fun onDestroy() {
        PictureInPictureMode.setActive(false)
        barsAnimator?.cancel()
        pipJob?.cancel()
        nowPlaying.stop()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) return
        if (!handlePlaybackScreenIntent(intent) && !VideoPage.handleIntent(intent)) {
            if (intent.action == PictureInPicture.ACTION_ENTER_PIP) {
                requestPictureInPictureWhenReady()
            } else {
                handleContentIntent(intent)
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.any { it == PackageManager.PERMISSION_DENIED }) return
        when (requestCode) {
            PermissionHelper.DOWNLOADS_REQUEST_CODE -> NavigationHelper.openDownloads(this)
            PermissionHelper.POST_NOTIFICATIONS_REQUEST_CODE -> NotificationWorker.initialize(this)
        }
    }

    private fun onNavigationChanged(tab: AppTab, canGoBack: Boolean) {
        binding.bottomNavigation.menu.findItem(itemForTab(tab)).isChecked = true
        setToolbarShown(canGoBack && tabs.currentScreen()?.let(::hasOwnTopBar) == false)
        supportActionBar?.setDisplayHomeAsUpEnabled(canGoBack)
        showBars()
    }

    private fun requestPictureInPictureWhenReady() {
        pipJob?.cancel()
        Media3Playback.startObserving()
        pipJob = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                Media3Playback.state.filter { PictureInPicture.canEnterNow() }.first()
                if (PictureInPicture.enter(this@MainActivity)) {
                    // The request is one-shot. Keeping the collector alive would re-enter PiP
                    // the next time the activity is restarted while video playback is still ready.
                    pipJob?.cancel()
                }
            }
        }
    }

    private fun handlePlaybackScreenIntent(intent: Intent?): Boolean {
        if (intent?.action != VideoPage.ACTION_SHOW_PAGE ||
            intent.getBooleanExtra(VideoPage.EXTRA_OPEN_VIDEO_PAGE, false) ||
            !Media3Playback.isAudioActive()
        ) {
            return false
        }
        NavigationHelper.openPlayMode(this)
        return true
    }

    private fun handleContentIntent(intent: Intent?) {
        intent ?: return
        try {
            if (intent.hasExtra(KEY_OPEN_SEARCH)) {
                // MainActivity is exported, so the claimed service must really exist;
                // internal callers pass valid ids.
                val serviceId = intent.getIntExtra(KEY_SERVICE_ID, -1)
                runCatching { NewPipe.getService(serviceId) }.getOrNull() ?: return
                navigator.openSearch(
                    this,
                    serviceId,
                    intent.getStringExtra(KEY_SEARCH_STRING).orEmpty()
                )
                return
            }
            if (!intent.hasExtra(KEY_LINK_TYPE)) return
            val url = intent.getStringExtra(KEY_URL) ?: return
            val title = intent.getStringExtra(KEY_TITLE).orEmpty()
            // The claimed service and link type are not trusted: re-derive both from the
            // URL, as RouterActivity does, or any app could point this exported activity
            // at an arbitrary server's content. Internal callers pass already-validated
            // (service, url, type) triples, so this changes nothing for them.
            val service = runCatching { NewPipe.getServiceByUrl(url) }.getOrNull() ?: return
            val claimedType = IntentCompat.getSerializableExtra(
                intent,
                KEY_LINK_TYPE,
                StreamingService.LinkType::class.java
            )
            if (service.getLinkTypeByUrl(url) != claimedType) return
            val serviceId = service.serviceId
            when (claimedType) {
                StreamingService.LinkType.STREAM -> VideoPage.open(
                    this,
                    VideoRequest(serviceId, url, title, null, null, null, null, -1, -1)
                )

                StreamingService.LinkType.CHANNEL -> navigator.openChannel(this, serviceId, url, title)

                StreamingService.LinkType.PLAYLIST -> navigator.openPlaylist(this, serviceId, url, title)

                else -> Unit
            }
        } catch (error: Exception) {
            ErrorUtil.showUiErrorSnackbar(this, "Opening content", error)
        }
    }

    private fun tabForItem(itemId: Int): AppTab? = when (itemId) {
        R.id.bottom_nav_home -> AppTab.HOME
        R.id.bottom_nav_explore -> AppTab.EXPLORE
        R.id.bottom_nav_subscriptions -> AppTab.SUBSCRIPTIONS
        R.id.bottom_nav_play_mode -> AppTab.UP_NEXT
        R.id.bottom_nav_library -> AppTab.LIBRARY
        else -> null
    }

    private fun itemForTab(tab: AppTab): Int = when (tab) {
        AppTab.HOME -> R.id.bottom_nav_home
        AppTab.EXPLORE -> R.id.bottom_nav_explore
        AppTab.SUBSCRIPTIONS -> R.id.bottom_nav_subscriptions
        AppTab.UP_NEXT -> R.id.bottom_nav_play_mode
        AppTab.LIBRARY -> R.id.bottom_nav_library
    }

    private fun setupNowPlaying() {
        nowPlaying = NowPlayingCardController(::onNowPlayingChanged)
        binding.nowPlayingCard.setOnClickListener {
            if (nowPlayingSnapshot.visible) NavigationHelper.openPlayMode(this)
        }
        binding.nowPlayingPlayPause.setOnClickListener {
            Media3Playback.togglePlayPause()
            nowPlaying.refresh()
        }
        binding.nowPlayingClose.setOnClickListener {
            VideoPagePlayback.release()
            Media3Playback.clearSession(this)
            PlayModeSessionStore.clear(this)
            nowPlaying.refresh()
        }
        ViewCompat.setAccessibilityDelegate(
            binding.nowPlayingCard,
            object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            }
        )
        ViewCompat.setOnApplyWindowInsetsListener(binding.nowPlayingCard) { _, insets ->
            cardBottomInset = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            layoutBars()
            insets
        }
        listOf(binding.root, binding.nowPlayingCard, binding.downloadFooterContainer).forEach { view ->
            view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> layoutBars() }
        }
    }

    private fun onNowPlayingChanged(snapshot: NowPlayingCardController.Snapshot) {
        val changed = nowPlayingSnapshot.visible != snapshot.visible
        nowPlayingSnapshot = snapshot
        bindNowPlaying(snapshot)
        if (changed) layoutBars()
    }

    private fun bindNowPlaying(snapshot: NowPlayingCardController.Snapshot) {
        val title = snapshot.title.ifEmpty {
            getString(
                if (isPreparing(snapshot.playbackState)) {
                    R.string.play_mode_now_playing_loading_title
                } else {
                    R.string.play_mode_now_playing_untitled
                }
            )
        }
        binding.nowPlayingTitle.text = title
        binding.nowPlayingChannel.text = snapshot.uploader
        binding.nowPlayingChannel.isVisible = snapshot.uploader.isNotEmpty()
        binding.nowPlayingCard.contentDescription = getString(
            R.string.play_mode_now_playing_open,
            title,
            getString(stateLabel(snapshot.playbackState))
        )
        val artworkKey = "${snapshot.itemKey}:${snapshot.thumbnailUrl}"
        if (!Objects.equals(binding.nowPlayingArtwork.tag, artworkKey)) {
            binding.nowPlayingArtwork.tag = artworkKey
            CoilHelper.loadArtwork(binding.nowPlayingArtwork, snapshot.thumbnailUrl)
        }
        val playing = snapshot.playbackState == androidx.media3.common.Player.STATE_READY &&
            org.cleanpipe.app.core.playback.Media3Playback.state.value.playing
        binding.nowPlayingPlayPause.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow)
        binding.nowPlayingPlayPause.contentDescription = getString(if (playing) R.string.pause else R.string.play)
        binding.nowPlayingProgress.progress = if (snapshot.durationMs <= 0) {
            0
        } else {
            (snapshot.positionMs * 1000 / snapshot.durationMs).toInt().coerceIn(0, 1000)
        }
    }

    private fun onVideoPageLayerChanged(expandFraction: Float, shown: Boolean) {
        pageExpandFraction = expandFraction
        miniPlayerShown = shown
        layoutBars()
    }

    private fun setBarsHide(footer: Float, toolbar: Float) {
        footerHide = footer.coerceIn(0f, binding.bottomNavigation.height.toFloat())
        toolbarHide = if (binding.toolbarLayout.root.isVisible) {
            toolbar.coerceIn(0f, binding.toolbarLayout.root.height.toFloat())
        } else {
            0f
        }
        layoutBars()
    }

    private fun showBars() = animateBarsTo(0f, 0f)

    private fun animateBarsTo(footer: Float, toolbar: Float) {
        barsAnimator?.cancel()
        if (footer == footerHide && toolbar == toolbarHide) return
        val startFooter = footerHide
        val startToolbar = toolbarHide
        barsAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220
            interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
            addUpdateListener {
                val fraction = it.animatedValue as Float
                setBarsHide(
                    startFooter + (footer - startFooter) * fraction,
                    startToolbar + (toolbar - startToolbar) * fraction
                )
            }
            start()
        }
    }

    private fun layoutBars() {
        val navigation = binding.bottomNavigation
        val toolbar = binding.toolbarLayout.root
        val density = resources.displayMetrics.density
        navigation.translationY = navigation.height * pageExpandFraction + footerHide
        toolbar.translationY = -toolbarHide
        val navHideShift = if (navigation.height > 0) footerHide.coerceIn(0f, navigation.height.toFloat()) else 0f
        videoPage?.setMiniBottomOffsetPx(navHideShift)
        val toolbarHeight = if (toolbar.isVisible) toolbarRoom else 0
        binding.fragmentHolder.translationY = if (toolbar.isVisible) -toolbarHide else 0f
        (binding.fragmentHolder.layoutParams as ViewGroup.MarginLayoutParams).apply {
            if (topMargin != toolbarHeight || bottomMargin != 0) {
                topMargin = toolbarHeight
                bottomMargin = 0
                binding.fragmentHolder.layoutParams = this
            }
        }
        val miniRoom = if (miniPlayerShown) (164 * density).toInt() else 0
        (binding.downloadFooterContainer.layoutParams as ViewGroup.MarginLayoutParams).apply {
            val margin = navigation.height + miniRoom + (8 * density).toInt()
            if (bottomMargin != margin) {
                bottomMargin = margin
                binding.downloadFooterContainer.layoutParams = this
            }
        }
        val shownNavigation = (navigation.height - navigation.translationY).coerceAtLeast(0f)
        val miniFraction = if (miniPlayerShown) 1 - pageExpandFraction else 0f
        binding.downloadFooterContainer.translationY =
            (navigation.height - shownNavigation) + miniRoom * (1 - miniFraction)

        val card = binding.nowPlayingCard
        val snapshotVisible = nowPlayingSnapshot.visible
        if (!snapshotVisible || binding.root.height == 0) {
            card.isVisible = false
            return
        }
        val cardHeight = if (card.height > 0) card.height else (67 * density).toInt()
        val gap = 8 * density
        val topLimit = (if (toolbar.isVisible) toolbar.bottom + toolbar.translationY else 0f) + gap
        val footer = binding.downloadFooterContainer
        val bottom = if (footer.isVisible && footer.height > 0) {
            binding.root.height - footer.top - footer.translationY + gap
        } else {
            shownNavigation.coerceAtLeast(cardBottomInset.toFloat()) + 164 * density * miniFraction
        }
        if (binding.root.height - bottom - cardHeight < topLimit) {
            card.isVisible = false
            return
        }
        // Position with GPU translationY instead of mutating bottomMargin on every scroll/morph frame.
        val cardParams = card.layoutParams as ViewGroup.MarginLayoutParams
        if (cardParams.bottomMargin != 0) {
            cardParams.bottomMargin = 0
            card.layoutParams = cardParams
        }
        card.translationY = -bottom
        card.isVisible = true
    }

    private fun setToolbarShown(shown: Boolean) {
        if (binding.toolbarLayout.root.isVisible == shown) return
        barsAnimator?.cancel()
        toolbarHide = 0f
        binding.toolbarLayout.root.isVisible = shown
        layoutBars()
    }

    private fun showKeepAndroidDialog() {
        val lastCheckKey = getString(R.string.kao_last_checked_key)
        val lastCheck = Instant.ofEpochMilli(preferences.getLong(lastCheckKey, 0))
        val now = Instant.now()
        if (lastCheck.plus(30, ChronoUnit.DAYS).isAfter(now)) return
        showInfoBoxDialog(
            context = this,
            theme = uiTheme(this),
            title = "Keep Android Open",
            message = getString(R.string.kao_dialog_warning),
            primaryLabel = getString(android.R.string.ok),
            onPrimary = {
                preferences.edit().putLong(lastCheckKey, now.toEpochMilli()).apply()
            },
            doodle = InfoboxDoodle.INFO,
            secondaryLabel = getString(R.string.kao_dialog_more_info),
            onSecondary = {
                ShareUtils.openUrlInBrowser(this, "https://keepandroidopen.org/")
            },
            neutralLabel = getString(R.string.kao_solution),
            onNeutral = {
                ShareUtils.openUrlInBrowser(
                    this,
                    "https://github.com/woheller69/FreeDroidWarn#solutions"
                )
            },
            dismissOnSecondary = false,
            dismissOnNeutral = false,
            dismissible = false
        )
    }

    companion object {
        const val KEY_IS_IN_BACKGROUND = "is_in_background"

        @JvmField
        val DEBUG = BuildConfig.BUILD_TYPE != "release"

        private fun hasOwnTopBar(fragment: androidx.fragment.app.Fragment): Boolean = org.cleanpipe.search.Search.isSearchScreen(fragment) ||
            org.cleanpipe.channel.ChannelPage.isChannelScreen(fragment) ||
            org.cleanpipe.home.Home.isHomeScreen(fragment) ||
            org.cleanpipe.home.Home.isExploreScreen(fragment) ||
            org.cleanpipe.library.Library.isLibraryScreen(fragment) ||
            org.cleanpipe.subscriptions.Subscriptions.isSubscriptionsScreen(fragment) ||
            org.cleanpipe.upnext.UpNext.isUpNextScreen(fragment) ||
            org.cleanpipe.app.librarypage.RemotePlaylistFragment.isScreen(fragment)

        private fun isPreparing(state: Int) = state == androidx.media3.common.Player.STATE_BUFFERING

        private fun stateLabel(state: Int): Int = when (state) {
            androidx.media3.common.Player.STATE_READY ->
                if (Media3Playback.state.value.playing) {
                    R.string.play_mode_now_playing_playing
                } else {
                    R.string.play_mode_now_playing_paused
                }

            androidx.media3.common.Player.STATE_BUFFERING -> R.string.play_mode_now_playing_buffering

            androidx.media3.common.Player.STATE_ENDED -> R.string.play_mode_now_playing_ended

            else -> R.string.play_mode_now_playing_paused
        }
    }
}
