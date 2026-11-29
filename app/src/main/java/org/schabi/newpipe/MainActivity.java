/*
 * Created by Christian Schabesberger on 02.08.16.
 * <p>
 * Copyright (C) Christian Schabesberger 2016 <chris.schabesberger@mailbox.org>
 * DownloadActivity.java is part of NewPipe.
 * <p>
 * NewPipe is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * <p>
 * NewPipe is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * <p>
 * You should have received a copy of the GNU General Public License
 * along with NewPipe.  If not, see <http://www.gnu.org/licenses/>.
 */

package org.schabi.newpipe;

import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.IntentCompat;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentContainerView;
import androidx.fragment.app.FragmentManager;
import androidx.preference.PreferenceManager;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

import org.cleanpipe.channel.ChannelPage;
import org.cleanpipe.home.Home;
import org.cleanpipe.library.Library;
import org.cleanpipe.search.Search;
import org.cleanpipe.subscriptions.Subscriptions;
import org.cleanpipe.upnext.UpNext;
import org.cleanpipe.videopage.PageLayer;
import org.cleanpipe.videopage.VideoPage;
import org.cleanpipe.videopage.VideoPagePlayback;
import org.schabi.newpipe.core.playback.Media3Playback;
import org.schabi.newpipe.databinding.ActivityMainBinding;
import org.schabi.newpipe.databinding.ToolbarLayoutBinding;
import org.schabi.newpipe.download.DownloadFooterHost;
import org.schabi.newpipe.error.ErrorUtil;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.comments.CommentsInfoItem;
import org.schabi.newpipe.fragments.BackPressable;
import org.schabi.newpipe.fragments.detail.VideoDetailFragment;
import org.schabi.newpipe.fragments.list.comments.CommentRepliesFragment;
import org.schabi.newpipe.local.feed.notifications.NotificationWorker;
import org.schabi.newpipe.player.NowPlayingCardController;
import org.schabi.newpipe.player.Player;
import org.schabi.newpipe.player.PlayerType;
import org.schabi.newpipe.player.event.OnKeyDownListener;
import org.schabi.newpipe.player.helper.PlayModeSessionStore;
import org.schabi.newpipe.player.helper.PlayerHolder;
import org.schabi.newpipe.player.playqueue.PlayQueue;
import org.schabi.newpipe.settings.migration.MigrationManager;
import org.schabi.newpipe.util.Constants;
import org.schabi.newpipe.util.DeviceUtils;
import org.schabi.newpipe.util.Localization;
import org.schabi.newpipe.util.NavigationHelper;
import org.schabi.newpipe.util.PermissionHelper;
import org.schabi.newpipe.util.SerializedCache;
import org.schabi.newpipe.util.ServiceHelper;
import org.schabi.newpipe.util.StateSaver;
import org.schabi.newpipe.util.ThemeHelper;
import org.schabi.newpipe.util.external_communication.ShareUtils;
import org.schabi.newpipe.util.image.CoilHelper;
import org.schabi.newpipe.views.FocusAwareCoordinator;
import org.schabi.newpipe.views.FocusOverlayView;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;


public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";
    @SuppressWarnings("ConstantConditions")
    public static final boolean DEBUG = !BuildConfig.BUILD_TYPE.equals("release");

    private ActivityMainBinding mainBinding;
    @Nullable
    private PageLayer videoPageLayer;
    private boolean miniPlayerRoomApplied = false;
    /** How far the footer is slid off the bottom by scrolling: 0 shown, its height hidden. */
    private float footerHide = 0;
    /** The same for the toolbar the older screens use: 0 shown, its height hidden. */
    private float toolbarHide = 0;
    private float pageExpandFraction = 0;
    private android.animation.ValueAnimator barsAnimator;
    /** Top margin of the fragment holder while the toolbar shows (the toolbar's height). */
    private int toolbarRoom;
    private ToolbarLayoutBinding toolbarLayoutBinding;

    private NowPlayingCardController nowPlayingCardController;
    @NonNull
    private NowPlayingCardController.Snapshot nowPlayingSnapshot =
            NowPlayingCardController.Snapshot.HIDDEN;
    private boolean videoPageLayerShown;
    private int cardBottomInset;

    private BroadcastReceiver broadcastReceiver;
    @Nullable
    private BroadcastReceiver nowPlayingReceiver;

    public static final String KEY_IS_IN_BACKGROUND = "is_in_background";

    private SharedPreferences sharedPreferences;
    private SharedPreferences.Editor sharedPrefEditor;
    /*//////////////////////////////////////////////////////////////////////////
    // Activity's LifeCycle
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        if (DEBUG) {
            Log.d(TAG, "onCreate() called with: "
                    + "savedInstanceState = [" + savedInstanceState + "]");
        }

        Localization.migrateAppLanguageSettingIfNecessary(getApplicationContext());
        // CleanPipe is a YouTube-only client. Migrate installations that previously had another
        // NewPipe service selected before any service-dependent UI or theme is created.
        if (ServiceHelper.getSelectedServiceId(this) != ServiceList.YouTube.getServiceId()) {
            ServiceHelper.setSelectedServiceId(this, ServiceList.YouTube.getServiceId());
        }
        ThemeHelper.setDayNightMode(this);
        ThemeHelper.setTheme(this, ServiceHelper.getSelectedServiceId(this));

        // WebViews are created only by the account, ReCaptcha and PoToken flows that need them.

        super.onCreate(savedInstanceState);
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this);
        sharedPrefEditor = sharedPreferences.edit();

        mainBinding = ActivityMainBinding.inflate(getLayoutInflater());
        toolbarLayoutBinding = mainBinding.toolbarLayout;
        setContentView(mainBinding.getRoot());

        // Labeled items with filled/outlined icons mark the selection, so no indicator pill
        mainBinding.bottomNavigation.setItemActiveIndicatorEnabled(false);

        mainBinding.bottomNavigation.setOnItemSelectedListener(item -> {
            showBars();
            return openTab(item.getItemId());
        });
        // Tapping the current tab again goes back to its first screen.
        mainBinding.bottomNavigation.setOnItemReselectedListener(item -> {
            final String tag = tabTag(item.getItemId());
            if (NavigationHelper.MAIN_FRAGMENT_TAG.equals(tag)) {
                NavigationHelper.gotoMainFragment(getSupportFragmentManager());
            } else if (tag != null) {
                getSupportFragmentManager().popBackStackImmediate(tag, 0);
            }
        });

        // Scrolling on to later items slides the footer away; scrolling back (or any navigation)
        // brings it back.
        mainBinding.getRoot().setScrollListener(new FocusAwareCoordinator.ScrollListener() {
            @Override
            public void onScrolled(final int dy) {
                cancelBarsAnimation();
                setBarsHide(footerHide + dy, toolbarHide + dy);
            }

            @Override
            public void onScrollEnded() {
                // Bars never rest half way: they settle on whichever side is closer.
                final float footerHeight = mainBinding.bottomNavigation.getHeight();
                final float toolbarHeight = toolbarLayoutBinding.getRoot().getHeight();
                animateBarsTo(footerHide > footerHeight / 2 ? footerHeight : 0,
                        toolbarHide > toolbarHeight / 2 ? toolbarHeight : 0);
            }
        });
        getSupportFragmentManager().addOnBackStackChangedListener(this::showBars);

        videoPageLayer = VideoPage.INSTANCE.attach(this, mainBinding.videoPageContainer,
                this::onVideoPageLayerChanged);
        DownloadFooterHost.attach(this, mainBinding.downloadFooterContainer);

        setupNowPlayingCard();

        // The new screens bring their own top bar, so the toolbar steps aside while one is shown.
        toolbarRoom = ((ViewGroup.MarginLayoutParams) mainBinding.fragmentHolder.getLayoutParams())
                .topMargin;
        getSupportFragmentManager().registerFragmentLifecycleCallbacks(
                new FragmentManager.FragmentLifecycleCallbacks() {
                    @Override
                    public void onFragmentResumed(@NonNull final FragmentManager fm,
                                                  @NonNull final Fragment fragment) {
                        if (fragment.getId() == R.id.fragment_holder) {
                            setToolbarShown(!hasOwnTopBar(fragment));
                            syncBottomNavigation();
                            updateUpButton();
                        }
                    }
                }, false);
        if (!handlePlaybackScreenIntent(getIntent())) {
            VideoPage.INSTANCE.handleIntent(getIntent());
        }

        if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
            initFragments();
        }

        setSupportActionBar(toolbarLayoutBinding.toolbar);
        if (DeviceUtils.isTv(this)) {
            FocusOverlayView.setupFocusObserver(this);
        }
        openMiniPlayerUponPlayerStarted();

        if (PermissionHelper.checkPostNotificationsPermission(this,
                PermissionHelper.POST_NOTIFICATIONS_REQUEST_CODE)) {
            // Schedule worker for checking for new streams and creating corresponding notifications
            // if this is enabled by the user.
            NotificationWorker.initialize(this);
        }
        if (!DEBUG) {
            showKeepAndroidDialog();
            showApi23RequirementDialog();
        }

        MigrationManager.showUserInfoIfPresent(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        registerNowPlayingReceiver();
        nowPlayingCardController.start();
        sharedPrefEditor.putBoolean(KEY_IS_IN_BACKGROUND, false).apply();
        Log.d(TAG, "App moved to foreground");
    }

    @Override
    protected void onStop() {
        nowPlayingCardController.stop();
        unregisterNowPlayingReceiver();
        super.onStop();
        sharedPrefEditor.putBoolean(KEY_IS_IN_BACKGROUND, true).apply();
        Log.d(TAG, "App moved to background");
    }
    @Override
    protected void onDestroy() {
        super.onDestroy();
        nowPlayingCardController.stop();
        unregisterNowPlayingReceiver();
        if (!isChangingConfigurations()) {
            StateSaver.clearStateFiles();
        }
        if (broadcastReceiver != null) {
            unregisterReceiver(broadcastReceiver);
        }
    }

    @Override
    protected void onResume() {
        // Change the date format to match the selected language on resume
        Localization.initPrettyTime(Localization.resolvePrettyTime());
        super.onResume();

        if (sharedPreferences.getBoolean(Constants.KEY_THEME_CHANGE, false)) {
            if (DEBUG) {
                Log.d(TAG, "Theme has changed, recreating activity...");
            }
            sharedPrefEditor.putBoolean(Constants.KEY_THEME_CHANGE, false).apply();
            ActivityCompat.recreate(this);
        }

        if (sharedPreferences.getBoolean(Constants.KEY_MAIN_PAGE_CHANGE, false)) {
            if (DEBUG) {
                Log.d(TAG, "main page has changed, recreating main fragment...");
            }
            sharedPrefEditor.putBoolean(Constants.KEY_MAIN_PAGE_CHANGE, false).apply();
            NavigationHelper.openMainActivity(this);
        }
    }

    @Override
    protected void onNewIntent(final Intent intent) {
        // BuildConfig.DEBUG, not DEBUG: intents carry urls and queries, and this class is also
        // built into release-optimized variants, such as the continuous ones, where DEBUG is on.
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "onNewIntent() called with: intent = [" + intent + "]");
        }
        if (intent != null) {
            // Return if launched from a launcher (e.g. Nova Launcher, Pixel Launcher ...)
            // to not destroy the already created backstack
            final String action = intent.getAction();
            if ((action != null && action.equals(Intent.ACTION_MAIN))
                    && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
                return;
            }
        }

        super.onNewIntent(intent);
        setIntent(intent);
        if (handlePlaybackScreenIntent(intent) || VideoPage.INSTANCE.handleIntent(intent)) {
            return;
        }
        handleIntent(intent);
    }

    /**
     * Sends a media-session tap for audio to Play mode instead of an empty video page.
     *
     * @param intent the intent that opened or resumed the activity
     * @return whether this intent was the media session's
     */
    private boolean handlePlaybackScreenIntent(@Nullable final Intent intent) {
        if (intent == null || !VideoPage.INSTANCE.getACTION_SHOW_PAGE().equals(intent.getAction())
                || !Media3Playback.INSTANCE.isAudioActive()) {
            return false;
        }
        NavigationHelper.openPlayMode(this);
        return true;
    }

    /**
     * Moves the bottom navigation in step with the video page and leaves room above it for the
     * floating mini player.
     *
     * @param expandFraction 0 while the page is minimized, 1 while it is fully open
     * @param shown          whether the page or the mini player is visible
     */
    private void onVideoPageLayerChanged(final float expandFraction, final boolean shown) {
        pageExpandFraction = expandFraction;
        miniPlayerRoomApplied = shown;
        videoPageLayerShown = shown;
        layoutBars();
    }

    private void setBarsHide(final float footer, final float toolbar) {
        footerHide = Math.max(0, Math.min(mainBinding.bottomNavigation.getHeight(), footer));
        final View toolbarView = toolbarLayoutBinding.getRoot();
        toolbarHide = toolbarView.getVisibility() == View.VISIBLE
                ? Math.max(0, Math.min(toolbarView.getHeight(), toolbar)) : 0;
        layoutBars();
    }

    private void animateBarsTo(final float footer, final float toolbar) {
        cancelBarsAnimation();
        if (footer == footerHide && toolbar == toolbarHide) {
            return;
        }
        final float footerStart = footerHide;
        final float toolbarStart = toolbarHide;
        barsAnimator = android.animation.ValueAnimator.ofFloat(0, 1);
        barsAnimator.setDuration(180);
        barsAnimator.setInterpolator(new androidx.interpolator.view.animation
                .FastOutSlowInInterpolator());
        barsAnimator.addUpdateListener(a -> {
            final float t = (float) a.getAnimatedValue();
            setBarsHide(footerStart + (footer - footerStart) * t,
                    toolbarStart + (toolbar - toolbarStart) * t);
        });
        barsAnimator.start();
    }

    private void cancelBarsAnimation() {
        if (barsAnimator != null) {
            barsAnimator.cancel();
            barsAnimator = null;
        }
    }

    private void showBars() {
        animateBarsTo(0, 0);
    }

    /**
     * Places the footer, the toolbar and the page between them. Only translations change while
     * the bars slide; the page is resized just when the bars start moving or come to rest, so a
     * slide never relayouts the page on every frame.
     */
    private void layoutBars() {
        final View navigation = mainBinding.bottomNavigation;
        final View toolbar = toolbarLayoutBinding.getRoot();
        final View holder = mainBinding.fragmentHolder;
        navigation.setTranslationY(navigation.getHeight() * pageExpandFraction + footerHide);
        toolbar.setTranslationY(-toolbarHide);

        final float density = getResources().getDisplayMetrics().density;
        final boolean toolbarShown = toolbar.getVisibility() == View.VISIBLE;
        final int toolbarHeight = toolbarShown ? toolbarRoom : 0;
        // The video mini player is a corner-floating card rather than a full-width bar, so the
        // page extends to the navigation bar beside it instead of leaving a blank bottom band.
        final int footerHeight = navigation.getHeight();
        final boolean allShown = footerHide == 0 && toolbarHide == 0;
        final boolean allHidden = footerHeight > 0 && footerHide >= footerHeight
                && (!toolbarShown || toolbarHide >= toolbar.getHeight());
        final int top;
        final int bottom;
        if (allShown) {
            top = toolbarHeight;
            bottom = Math.round(64 * density);
            holder.setTranslationY(0);
        } else if (allHidden) {
            top = 0;
            bottom = 0;
            holder.setTranslationY(0);
        } else {
            // Sliding: the page follows the toolbar up and reaches under the footer, so no gap
            // opens at either end.
            top = toolbarHeight;
            bottom = -toolbarHeight;
            holder.setTranslationY(-toolbarHide);
        }
        final ViewGroup.MarginLayoutParams params =
                (ViewGroup.MarginLayoutParams) holder.getLayoutParams();
        if (params.topMargin != top || params.bottomMargin != bottom) {
            params.topMargin = top;
            params.bottomMargin = bottom;
            holder.setLayoutParams(params);
        }
        layoutDownloadFooter(navigation, density);
        layoutNowPlayingCard(navigation, density);
    }

    /**
     * Keeps the download box 8dp above whatever is at the bottom: the part of the footer that
     * shows, and the mini player's card while it floats over the footer.
     *
     * <p>
     * The margin only holds the resting position; the continuous part (the bars sliding away
     * on scroll, the mini player's room while the watch page opens or minimizes) is applied as
     * a translation. Writing the margin on every frame of those animations would relayout the
     * whole view tree per frame, which is felt as jank in exactly those animations.
     * </p>
     *
     * @param navigation the bottom navigation view
     * @param density the display density used to size the gap
     */
    private void layoutDownloadFooter(@NonNull final View navigation, final float density) {
        final int navHeight = navigation.getHeight();
        final int miniRoom = miniPlayerRoomApplied ? Math.round(164 * density) : 0;
        final int baseMargin = navHeight + miniRoom + Math.round(8 * density);
        final View footer = mainBinding.downloadFooterContainer;
        final ViewGroup.MarginLayoutParams params =
                (ViewGroup.MarginLayoutParams) footer.getLayoutParams();
        if (params.bottomMargin != baseMargin) {
            params.bottomMargin = baseMargin;
            footer.setLayoutParams(params);
        }
        final float shownNavigation = Math.max(0, navHeight - navigation.getTranslationY());
        final float miniShown = miniPlayerRoomApplied ? 1 - pageExpandFraction : 0;
        footer.setTranslationY(
                shownNavigation - navHeight - miniRoom * (1 - miniShown));
    }

    /**
     * Places the now-playing card above the bottom navigation and, when it is showing, above
     * the download box. It floats above the watch page too: while the page is minimized it
     * stacks above the mini player, and while the page is fully open it overlays the page's
     * bottom edge. It stays hidden while the legacy player covers the bottom of the screen,
     * or when there is not enough room left.
     *
     * @param navigation the bottom navigation view
     * @param density    the display density used to size the gaps
     */
    private void layoutNowPlayingCard(@NonNull final View navigation, final float density) {
        final View card = mainBinding.nowPlayingCard;
        if (!nowPlayingSnapshot.visible || legacyPlayerShown()) {
            card.setVisibility(View.GONE);
            return;
        }
        final int rootHeight = mainBinding.getRoot().getHeight();
        if (rootHeight == 0) {
            return;
        }
        final int cardHeight = card.getHeight() > 0
                ? card.getHeight() : Math.round(67 * density);
        final float gap = 8 * density;
        final View toolbar = toolbarLayoutBinding.getRoot();
        final float topLimit = (toolbar.getVisibility() == View.VISIBLE
                ? toolbar.getBottom() + toolbar.getTranslationY() : 0) + gap;
        final View footer = mainBinding.downloadFooterContainer;
        final float bottom;
        if (footer.getVisibility() == View.VISIBLE && footer.getHeight() > 0) {
            // The footer moves by translation while bars slide (see layoutDownloadFooter), so
            // its laid-out top alone is not where it is drawn.
            bottom = rootHeight - footer.getTop() - footer.getTranslationY() + gap;
        } else {
            final float shownNavigation =
                    Math.max(0, navigation.getHeight() - navigation.getTranslationY());
            // Dock flush above the bottom navigation; when the video mini player is shown,
            // stack above it (interpolated with the page's expand fraction).
            final float miniShown = miniPlayerRoomApplied ? 1 - pageExpandFraction : 0;
            bottom = Math.max(shownNavigation, cardBottomInset) + 164 * density * miniShown;
        }
        if (rootHeight - bottom - cardHeight < topLimit) {
            card.setVisibility(View.GONE);
            return;
        }
        final ViewGroup.MarginLayoutParams params =
                (ViewGroup.MarginLayoutParams) card.getLayoutParams();
        final int margin = Math.round(bottom);
        if (params.bottomMargin != margin) {
            params.bottomMargin = margin;
            card.setLayoutParams(params);
        }
        card.setVisibility(View.VISIBLE);
    }

    private boolean legacyPlayerShown() {
        final Fragment fragment = getSupportFragmentManager()
                .findFragmentById(R.id.fragment_player_holder);
        return fragment != null
                && BottomSheetBehavior.from(mainBinding.fragmentPlayerHolder).getState()
                != BottomSheetBehavior.STATE_HIDDEN;
    }

    /**
     * Shows or hides the toolbar, giving its room to the fragment holder while it is hidden.
     *
     * @param shown whether the toolbar should be visible
     */
    private void setToolbarShown(final boolean shown) {
        final View toolbar = toolbarLayoutBinding.getRoot();
        if ((toolbar.getVisibility() == View.VISIBLE) == shown) {
            return;
        }
        cancelBarsAnimation();
        toolbarHide = 0;
        toolbar.setVisibility(shown ? View.VISIBLE : View.GONE);
        layoutBars();
    }

    /**
     * Whether a screen draws its own top bar, so the toolbar must not.
     *
     * @param fragment the screen in the fragment holder
     * @return true for the new screens
     */
    private static boolean hasOwnTopBar(final Fragment fragment) {
        return Search.INSTANCE.isSearchScreen(fragment)
                || ChannelPage.INSTANCE.isChannelScreen(fragment)
                || Home.INSTANCE.isHomeScreen(fragment)
                || Home.INSTANCE.isExploreScreen(fragment)
                || Library.INSTANCE.isLibraryScreen(fragment)
                || Subscriptions.INSTANCE.isSubscriptionsScreen(fragment)
                || UpNext.INSTANCE.isUpNextScreen(fragment);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Bottom navigation
    //////////////////////////////////////////////////////////////////////////*/

    /**
     * Switches to a bottom navigation tab, as if the user tapped it.
     *
     * @param itemId the tab's menu item id, such as {@code R.id.bottom_nav_explore}
     */
    public void selectBottomTab(final int itemId) {
        mainBinding.bottomNavigation.setSelectedItemId(itemId);
    }

    private boolean openTab(final int itemId) {
        final FragmentManager fm = getSupportFragmentManager();
        if (itemId == R.id.bottom_nav_play_mode) {
            NavigationHelper.openTab(fm, UpNext.INSTANCE.newScreen(),
                    NavigationHelper.PLAY_MODE_TAB_TAG);
        } else if (itemId == R.id.bottom_nav_home) {
            NavigationHelper.gotoMainFragment(fm);
        } else if (itemId == R.id.bottom_nav_explore) {
            NavigationHelper.openTab(fm, Home.INSTANCE.newExploreScreen(),
                    NavigationHelper.EXPLORE_TAB_TAG);
        } else if (itemId == R.id.bottom_nav_subscriptions) {
            NavigationHelper.openTab(fm, Subscriptions.INSTANCE.newScreen(),
                    NavigationHelper.SUBSCRIPTIONS_TAB_TAG);
        } else if (itemId == R.id.bottom_nav_library) {
            NavigationHelper.openTab(fm, Library.INSTANCE.newScreen(),
                    NavigationHelper.LIBRARY_TAB_TAG);
        } else {
            return false;
        }
        return true;
    }

    @Nullable
    private static String tabTag(final int itemId) {
        if (itemId == R.id.bottom_nav_home) {
            return NavigationHelper.MAIN_FRAGMENT_TAG;
        } else if (itemId == R.id.bottom_nav_explore) {
            return NavigationHelper.EXPLORE_TAB_TAG;
        } else if (itemId == R.id.bottom_nav_subscriptions) {
            return NavigationHelper.SUBSCRIPTIONS_TAB_TAG;
        } else if (itemId == R.id.bottom_nav_play_mode) {
            return NavigationHelper.PLAY_MODE_TAB_TAG;
        } else if (itemId == R.id.bottom_nav_library) {
            return NavigationHelper.LIBRARY_TAB_TAG;
        }
        return null;
    }

    /**
     * The name of the tab the shown screen belongs to: the last tab entry in the back stack.
     *
     * @return a tab's back stack name; Home's when no other tab is open
     */
    @NonNull
    private String currentTabTag() {
        final FragmentManager fm = getSupportFragmentManager();
        for (int i = fm.getBackStackEntryCount() - 1; i >= 0; i--) {
            final String name = fm.getBackStackEntryAt(i).getName();
            if (NavigationHelper.EXPLORE_TAB_TAG.equals(name)
                    || NavigationHelper.SUBSCRIPTIONS_TAB_TAG.equals(name)
                    || NavigationHelper.PLAY_MODE_TAB_TAG.equals(name)
                    || NavigationHelper.LIBRARY_TAB_TAG.equals(name)) {
                return name;
            }
        }
        return NavigationHelper.MAIN_FRAGMENT_TAG;
    }

    /** Marks the tab of the shown screen in the bottom navigation (after Back, for example). */
    private void syncBottomNavigation() {
        final String tag = currentTabTag();
        final int itemId;
        if (NavigationHelper.EXPLORE_TAB_TAG.equals(tag)) {
            itemId = R.id.bottom_nav_explore;
        } else if (NavigationHelper.SUBSCRIPTIONS_TAB_TAG.equals(tag)) {
            itemId = R.id.bottom_nav_subscriptions;
        } else if (NavigationHelper.PLAY_MODE_TAB_TAG.equals(tag)) {
            itemId = R.id.bottom_nav_play_mode;
        } else if (NavigationHelper.LIBRARY_TAB_TAG.equals(tag)) {
            itemId = R.id.bottom_nav_library;
        } else {
            itemId = R.id.bottom_nav_home;
        }
        // Checking the item directly doesn't run the selection listener (no navigation).
        final MenuItem item = mainBinding.bottomNavigation.getMenu().findItem(itemId);
        if (item != null && !item.isChecked()) {
            item.setChecked(true);
        }
    }

    @Override
    public boolean onKeyDown(final int keyCode, final KeyEvent event) {
        final Fragment fragment = getSupportFragmentManager()
                .findFragmentById(R.id.fragment_player_holder);
        if (fragment instanceof OnKeyDownListener
                && !bottomSheetHiddenOrCollapsed()) {
            // Provide keyDown event to fragment which then sends this event
            // to the main player service
            return ((OnKeyDownListener) fragment).onKeyDown(keyCode)
                    || super.onKeyDown(keyCode, event);
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (DEBUG) {
            Log.d(TAG, "onBackPressed() called");
        }

        // The video page answers first: close a panel, leave fullscreen or minimize.
        if (videoPageLayer != null && videoPageLayer.handleBack()) {
            return;
        }

        // In case bottomSheet is not visible on the screen or collapsed we can assume that the user
        // interacts with a fragment inside fragment_holder so all back presses should be
        // handled by it
        if (bottomSheetHiddenOrCollapsed()) {
            final FragmentManager fm = getSupportFragmentManager();
            final Fragment fragment = fm.findFragmentById(R.id.fragment_holder);
            // If current fragment implements BackPressable (i.e. can/wanna handle back press)
            // delegate the back press to it
            if (fragment instanceof BackPressable) {
                if (((BackPressable) fragment).onBackPressed()) {
                    return;
                }
            } else if (fragment instanceof CommentRepliesFragment) {
                // expand DetailsFragment if CommentRepliesFragment was opened
                // to show the top level comments again
                // Expand DetailsFragment if CommentRepliesFragment was opened
                // and no other CommentRepliesFragments are on top of the back stack
                // to show the top level comments again.
                openDetailFragmentFromCommentReplies(fm, false);
            }

        } else {
            final Fragment fragmentPlayer = getSupportFragmentManager()
                    .findFragmentById(R.id.fragment_player_holder);
            // If current fragment implements BackPressable (i.e. can/wanna handle back press)
            // delegate the back press to it
            if (fragmentPlayer instanceof BackPressable) {
                if (!((BackPressable) fragmentPlayer).onBackPressed()) {
                    BottomSheetBehavior.from(mainBinding.fragmentPlayerHolder)
                            .setState(BottomSheetBehavior.STATE_COLLAPSED);
                }
                return;
            }
        }

        if (getSupportFragmentManager().getBackStackEntryCount() == 1) {
            finish();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public void onRequestPermissionsResult(final int requestCode,
                                           @NonNull final String[] permissions,
                                           @NonNull final int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        for (final int i : grantResults) {
            if (i == PackageManager.PERMISSION_DENIED) {
                return;
            }
        }
        switch (requestCode) {
            case PermissionHelper.DOWNLOADS_REQUEST_CODE:
                NavigationHelper.openDownloads(this);
                break;
            case PermissionHelper.DOWNLOAD_DIALOG_REQUEST_CODE:
                final Fragment fragment = getSupportFragmentManager()
                        .findFragmentById(R.id.fragment_player_holder);
                if (fragment instanceof VideoDetailFragment) {
                    ((VideoDetailFragment) fragment).openDownloadDialog();
                }
                break;
            case PermissionHelper.POST_NOTIFICATIONS_REQUEST_CODE:
                NotificationWorker.initialize(this);
                break;
        }
    }

    /**
     * Implement the following diagram behavior for the up button:
     * <pre>
     *              +---------------+
     *              |  Main Screen  +----+
     *              +-------+-------+    |
     *                      |            |
     *                      ▲ Up         | Search Button
     *                      |            |
     *                 +----+-----+      |
     *    +------------+  Search  |◄-----+
     *    |            +----+-----+
     *    |   Open          |
     *    |  something      ▲ Up
     *    |                 |
     *    |    +------------+-------------+
     *    |    |                          |
     *    |    |  Video    <->  Channel   |
     *    +---►|  Channel  <->  Playlist  |
     *         |  Video    <->  ....      |
     *         |                          |
     *         +--------------------------+
     * </pre>
     */
    private void onHomeButtonPressed() {
        final FragmentManager fm = getSupportFragmentManager();
        final Fragment fragment = fm.findFragmentById(R.id.fragment_holder);

        if (fragment instanceof CommentRepliesFragment) {
            // Expand DetailsFragment if CommentRepliesFragment was opened
            // and no other CommentRepliesFragments are on top of the back stack
            // to show the top level comments again.
            openDetailFragmentFromCommentReplies(fm, true);
        } else if (!NavigationHelper.tryGotoSearchFragment(fm)) {
            // If search fragment wasn't found in the backstack go to the main fragment
            NavigationHelper.gotoMainFragment(fm);
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Menu
    //////////////////////////////////////////////////////////////////////////*/

    @Override
    public boolean onCreateOptionsMenu(final Menu menu) {
        if (DEBUG) {
            Log.d(TAG, "onCreateOptionsMenu() called with: menu = [" + menu + "]");
        }
        super.onCreateOptionsMenu(menu);

        // The toolbar's search field belongs to the settings screen; search has its own screen.
        toolbarLayoutBinding.toolbarSearchContainer.getRoot().setVisibility(View.GONE);

        updateUpButton();

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull final MenuItem item) {
        if (DEBUG) {
            Log.d(TAG, "onOptionsItemSelected() called with: item = [" + item + "]");
        }

        if (item.getItemId() == android.R.id.home) {
            onHomeButtonPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Init
    //////////////////////////////////////////////////////////////////////////*/

    private void initFragments() {
        if (DEBUG) {
            Log.d(TAG, "initFragments() called");
        }
        StateSaver.clearStateFiles();
        if (getIntent() != null && getIntent().hasExtra(Constants.KEY_LINK_TYPE)) {
            // When user watch a video inside popup and then tries to open the video in main player
            // while the app is closed he will see a blank fragment on place of kiosk.
            // Let's open it first
            if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
                NavigationHelper.openMainFragment(getSupportFragmentManager());
            }

            handleIntent(getIntent());
        } else {
            NavigationHelper.gotoMainFragment(getSupportFragmentManager());
        }
    }

    /*//////////////////////////////////////////////////////////////////////////
    // Utils
    //////////////////////////////////////////////////////////////////////////*/

    /**
     * Shows the toolbar's up arrow on every screen but a tab's first one.
     */
    private void updateUpButton() {
        final ActionBar actionBar = getSupportActionBar();
        if (actionBar == null) {
            return;
        }
        final FragmentManager fm = getSupportFragmentManager();
        final int count = fm.getBackStackEntryCount();
        final String top = count == 0 ? null : fm.getBackStackEntryAt(count - 1).getName();
        final boolean tabRoot = top == null && count <= 1
                || NavigationHelper.MAIN_FRAGMENT_TAG.equals(top)
                || NavigationHelper.EXPLORE_TAB_TAG.equals(top)
                || NavigationHelper.SUBSCRIPTIONS_TAB_TAG.equals(top)
                || NavigationHelper.PLAY_MODE_TAB_TAG.equals(top)
                || NavigationHelper.LIBRARY_TAB_TAG.equals(top);
        actionBar.setDisplayHomeAsUpEnabled(!tabRoot);
        toolbarLayoutBinding.toolbar.setNavigationOnClickListener(v -> onHomeButtonPressed());
    }

    private void handleIntent(final Intent intent) {
        try {
            // BuildConfig.DEBUG, not DEBUG: intents carry urls and queries, and this class is
            // also built into release-optimized variants, such as the continuous ones.
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "handleIntent() called with: intent = [" + intent + "]");
            }

            if (intent.hasExtra(Constants.KEY_LINK_TYPE)) {
                final String url = intent.getStringExtra(Constants.KEY_URL);
                final int serviceId = intent.getIntExtra(Constants.KEY_SERVICE_ID, 0);
                String title = intent.getStringExtra(Constants.KEY_TITLE);
                if (title == null) {
                    title = "";
                }

                final StreamingService.LinkType linkType = IntentCompat.getSerializableExtra(
                        intent, Constants.KEY_LINK_TYPE, StreamingService.LinkType.class);
                assert linkType != null;
                switch (linkType) {
                    case STREAM:
                        final String intentCacheKey = intent.getStringExtra(
                                Player.PLAY_QUEUE_KEY);
                        final PlayQueue playQueue = intentCacheKey != null
                                ? SerializedCache.getInstance()
                                .take(intentCacheKey, PlayQueue.class)
                                : null;

                        final boolean switchingPlayers = intent.getBooleanExtra(
                                VideoDetailFragment.KEY_SWITCHING_PLAYERS, false);
                        NavigationHelper.openVideoDetailFragment(
                                getApplicationContext(), getSupportFragmentManager(),
                                serviceId, url, title, playQueue, switchingPlayers);
                        break;
                    case CHANNEL:
                        NavigationHelper.openChannelFragment(getSupportFragmentManager(),
                                serviceId, url, title);
                        break;
                    case PLAYLIST:
                        NavigationHelper.openPlaylistFragment(getSupportFragmentManager(),
                                serviceId, url, title);
                        break;
                }
            } else if (intent.hasExtra(Constants.KEY_OPEN_SEARCH)) {
                String searchString = intent.getStringExtra(Constants.KEY_SEARCH_STRING);
                if (searchString == null) {
                    searchString = "";
                }
                final int serviceId = intent.getIntExtra(Constants.KEY_SERVICE_ID, 0);
                NavigationHelper.openSearchFragment(
                        getSupportFragmentManager(),
                        serviceId,
                        searchString);

            } else {
                NavigationHelper.gotoMainFragment(getSupportFragmentManager());
            }
        } catch (final Exception e) {
            ErrorUtil.showUiErrorSnackbar(this, "Handling intent", e);
        }
    }

    private void openMiniPlayerIfMissing() {
        final Fragment fragmentPlayer = getSupportFragmentManager()
                .findFragmentById(R.id.fragment_player_holder);
        if (fragmentPlayer == null) {
            // We still don't have a fragment attached to the activity. It can happen when a user
            // started popup or background players without opening a stream inside the fragment.
            // Adding it in a collapsed state (only mini player will be visible).
            NavigationHelper.showMiniPlayer(getSupportFragmentManager());
        }
    }

    /**
     * Removes the mini player of the old player, without stopping the player. Hiding its sheet
     * would make it stop the player service, so the fragment goes first, and the sheet and the
     * room it kept at the bottom are put back the way they are without a player once it is gone.
     */
    private void removeMiniPlayer() {
        final FragmentManager fm = getSupportFragmentManager();
        final Fragment fragmentPlayer = fm.findFragmentById(R.id.fragment_player_holder);
        if (fragmentPlayer == null) {
            return;
        }
        fm.beginTransaction()
                .remove(fragmentPlayer)
                .runOnCommit(() -> {
                    final BottomSheetBehavior<FragmentContainerView> behavior =
                            BottomSheetBehavior.from(mainBinding.fragmentPlayerHolder);
                    behavior.setPeekHeight(0);
                    behavior.setState(BottomSheetBehavior.STATE_HIDDEN);
                    final View holder = mainBinding.fragmentHolder;
                    holder.setPadding(holder.getPaddingLeft(), holder.getPaddingTop(),
                            holder.getPaddingRight(), 0);
                    // The fragment also moved the bottom navigation when it went away
                    layoutBars();
                })
                .commitAllowingStateLoss();
    }

    /**
     * Shows the mini player of the old player while it plays a video. Play mode has a page of its
     * own, so its player has no mini player, and the one of a player which turns into Play mode
     * goes away.
     */
    private void updateMiniPlayer() {
        final PlayerHolder playerHolder = PlayerHolder.getInstance();
        if (!playerHolder.isPlayerOpen()) {
            return;
        }
        if (playerHolder.getType() == PlayerType.AUDIO) {
            removeMiniPlayer();
        } else {
            openMiniPlayerIfMissing();
        }
    }

    private void openMiniPlayerUponPlayerStarted() {
        if (IntentCompat.getSerializableExtra(getIntent(), Constants.KEY_LINK_TYPE,
                StreamingService.LinkType.class) == StreamingService.LinkType.STREAM) {
            // handleIntent() already takes care of opening video detail fragment
            // due to an intent containing a STREAM link
            return;
        }

        // Listen for each start of the player, which also tells when it changes to or from Play
        // mode, until the activity is destroyed
        broadcastReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(final Context context, final Intent intent) {
                if (Objects.equals(intent.getAction(),
                        VideoDetailFragment.ACTION_PLAYER_STARTED)) {
                    updateMiniPlayer();
                }
            }
        };
        final IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(VideoDetailFragment.ACTION_PLAYER_STARTED);
        // An in-app broadcast: no other app is to wake the mini player of this one.
        ContextCompat.registerReceiver(this, broadcastReceiver, intentFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED);

        if (PlayerHolder.getInstance().isPlayerOpen()) {
            updateMiniPlayer();
        } else {
            // If the PlayerHolder is not bound yet, but the service is running, try to bind to it.
            // Once the connection is established, the ACTION_PLAYER_STARTED will be sent.
            PlayerHolder.getInstance().tryBindIfNeeded(this);
        }
    }

    private void setupNowPlayingCard() {
        nowPlayingCardController = new NowPlayingCardController(this::onNowPlayingChanged);
        mainBinding.nowPlayingCard.setOnClickListener(v -> openPlayModeFromCard());
        mainBinding.nowPlayingPlayPause.setOnClickListener(v -> {
            Media3Playback.INSTANCE.togglePlayPause();
            nowPlayingCardController.refresh();
        });
        mainBinding.nowPlayingClose.setOnClickListener(v -> closePlayModeFromCard());
        ViewCompat.setAccessibilityDelegate(mainBinding.nowPlayingCard,
                new AccessibilityDelegateCompat() {
                    @Override
                    public void onInitializeAccessibilityNodeInfo(
                            @NonNull final View host,
                            @NonNull final AccessibilityNodeInfoCompat info) {
                        super.onInitializeAccessibilityNodeInfo(host, info);
                        info.setClassName(Button.class.getName());
                    }
                });
        mainBinding.nowPlayingCard.addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    if (bottom - top != oldBottom - oldTop
                            || right - left != oldRight - oldLeft) {
                        layoutBars();
                    }
                });
        ViewCompat.setOnApplyWindowInsetsListener(mainBinding.nowPlayingCard,
                (view, insets) -> {
                    final int bottomInset = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()).bottom;
                    if (bottomInset != cardBottomInset) {
                        cardBottomInset = bottomInset;
                        layoutBars();
                    }
                    return insets;
                });
        mainBinding.downloadFooterContainer.addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    if (bottom - top != oldBottom - oldTop) {
                        layoutBars();
                    }
                });
        mainBinding.getRoot().addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    if (bottom - top != oldBottom - oldTop
                            || right - left != oldRight - oldLeft) {
                        layoutBars();
                    }
                });
        BottomSheetBehavior.from(mainBinding.fragmentPlayerHolder)
                .addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
                    @Override
                    public void onStateChanged(@NonNull final View bottomSheet,
                                               final int newState) {
                        layoutBars();
                    }

                    @Override
                    public void onSlide(@NonNull final View bottomSheet,
                                        final float slideOffset) {
                    }
                });
    }

    private void onNowPlayingChanged(@NonNull final NowPlayingCardController.Snapshot snapshot) {
        final boolean visibilityChanged = nowPlayingSnapshot.visible != snapshot.visible;
        nowPlayingSnapshot = snapshot;
        bindNowPlayingCard(snapshot);
        if (visibilityChanged) {
            layoutBars();
        }
    }

    /**
     * Fills the docked bar without relayout work on progress-only updates.
     *
     * @param snapshot the current playback state to display
     */
    private void bindNowPlayingCard(@NonNull final NowPlayingCardController.Snapshot snapshot) {
        final String title;
        if (!snapshot.title.isEmpty()) {
            title = snapshot.title;
        } else if (isPreparing(snapshot.playbackState)) {
            title = getString(R.string.play_mode_now_playing_loading_title);
        } else {
            title = getString(R.string.play_mode_now_playing_untitled);
        }
        mainBinding.nowPlayingTitle.setText(title);
        mainBinding.nowPlayingChannel.setText(snapshot.uploader);
        mainBinding.nowPlayingChannel.setVisibility(snapshot.uploader.isEmpty()
                ? View.GONE : View.VISIBLE);
        mainBinding.nowPlayingCard.setContentDescription(getString(
                R.string.play_mode_now_playing_open,
                title,
                getString(stateLabel(snapshot.playbackState))));

        final String artworkKey = snapshot.itemKey + ":" + snapshot.thumbnailUrl;
        if (!Objects.equals(mainBinding.nowPlayingArtwork.getTag(), artworkKey)) {
            mainBinding.nowPlayingArtwork.setTag(artworkKey);
            CoilHelper.INSTANCE.loadArtwork(mainBinding.nowPlayingArtwork, snapshot.thumbnailUrl);
        }

        final boolean playing = snapshot.playbackState == Player.STATE_PLAYING;
        mainBinding.nowPlayingPlayPause.setImageResource(
                playing ? R.drawable.ic_pause : R.drawable.ic_play_arrow);
        mainBinding.nowPlayingPlayPause.setContentDescription(
                getString(playing ? R.string.pause : R.string.play));
        final int progress = snapshot.durationMs <= 0 ? 0
                : (int) Math.min(1000L, Math.max(0L,
                        snapshot.positionMs * 1000L / snapshot.durationMs));
        mainBinding.nowPlayingProgress.setProgress(progress);
    }

    private void closePlayModeFromCard() {
        VideoPagePlayback.INSTANCE.release();
        Media3Playback.INSTANCE.clearSession(this);
        PlayModeSessionStore.INSTANCE.clear(this);
        nowPlayingCardController.refresh();
    }

    private static boolean isPreparing(final int playbackState) {
        return playbackState == Player.STATE_PREFLIGHT
                || playbackState == Player.STATE_BUFFERING
                || playbackState == Player.STATE_BLOCKED;
    }

    private static int stateLabel(final int playbackState) {
        switch (playbackState) {
            case Player.STATE_PLAYING:
                return R.string.play_mode_now_playing_playing;
            case Player.STATE_BUFFERING:
            case Player.STATE_PREFLIGHT:
            case Player.STATE_BLOCKED:
                return R.string.play_mode_now_playing_buffering;
            case Player.STATE_COMPLETED:
                return R.string.play_mode_now_playing_ended;
            default:
                return R.string.play_mode_now_playing_paused;
        }
    }

    private void openPlayModeFromCard() {
        nowPlayingCardController.refresh();
        if (mainBinding.nowPlayingCard.getVisibility() == View.VISIBLE) {
            NavigationHelper.openPlayMode(this);
        }
    }

    private void registerNowPlayingReceiver() {
        if (nowPlayingReceiver != null) {
            return;
        }
        nowPlayingReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(final Context context, final Intent intent) {
                nowPlayingCardController.refresh();
            }
        };
        final IntentFilter intentFilter =
                new IntentFilter(VideoDetailFragment.ACTION_PLAYER_STARTED);
        ContextCompat.registerReceiver(this, nowPlayingReceiver, intentFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    private void unregisterNowPlayingReceiver() {
        if (nowPlayingReceiver != null) {
            unregisterReceiver(nowPlayingReceiver);
            nowPlayingReceiver = null;
        }
    }

    private void openDetailFragmentFromCommentReplies(
            @NonNull final FragmentManager fm,
            final boolean popBackStack
    ) {
        // obtain the name of the fragment under the replies fragment that's going to be popped
        @Nullable final String fragmentUnderEntryName;
        if (fm.getBackStackEntryCount() < 2) {
            fragmentUnderEntryName = null;
        } else {
            fragmentUnderEntryName = fm.getBackStackEntryAt(fm.getBackStackEntryCount() - 2)
                    .getName();
        }

        // the root comment is the comment for which the user opened the replies page
        @Nullable final CommentRepliesFragment repliesFragment =
                (CommentRepliesFragment) fm.findFragmentByTag(CommentRepliesFragment.TAG);
        @Nullable final CommentsInfoItem rootComment =
                repliesFragment == null ? null : repliesFragment.getCommentsInfoItem();

        // sometimes this function pops the backstack, other times it's handled by the system
        if (popBackStack) {
            fm.popBackStackImmediate();
        }

        // only expand the bottom sheet back if there are no more nested comment replies fragments
        // stacked under the one that is currently being popped
        if (CommentRepliesFragment.TAG.equals(fragmentUnderEntryName)) {
            return;
        }

        final BottomSheetBehavior<FragmentContainerView> behavior = BottomSheetBehavior
                .from(mainBinding.fragmentPlayerHolder);
        // do not return to the comment if the details fragment was closed
        if (behavior.getState() == BottomSheetBehavior.STATE_HIDDEN) {
            return;
        }

        // scroll to the root comment once the bottom sheet expansion animation is finished
        behavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull final View bottomSheet,
                                       final int newState) {
                if (newState == BottomSheetBehavior.STATE_EXPANDED) {
                    final Fragment detailFragment = fm.findFragmentById(
                            R.id.fragment_player_holder);
                    if (detailFragment instanceof VideoDetailFragment && rootComment != null) {
                        // should always be the case
                        ((VideoDetailFragment) detailFragment).scrollToComment(rootComment);
                    }
                    behavior.removeBottomSheetCallback(this);
                }
            }

            @Override
            public void onSlide(@NonNull final View bottomSheet, final float slideOffset) {
                // not needed, listener is removed once the sheet is expanded
            }
        });

        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
    }

    private boolean bottomSheetHiddenOrCollapsed() {
        final BottomSheetBehavior<FrameLayout> bottomSheetBehavior =
                BottomSheetBehavior.from(mainBinding.fragmentPlayerHolder);

        final int sheetState = bottomSheetBehavior.getState();
        return sheetState == BottomSheetBehavior.STATE_HIDDEN
                || sheetState == BottomSheetBehavior.STATE_COLLAPSED;
    }

    private void showKeepAndroidDialog() {
        final var prefs = PreferenceManager.getDefaultSharedPreferences(this);
        final var lastCheckKey = getString(R.string.kao_last_checked_key);
        final var lastCheck = Instant.ofEpochMilli(prefs.getLong(lastCheckKey, 0));
        final var now = Instant.now();

        if (lastCheck.plus(30, ChronoUnit.DAYS).isBefore(now)) {
            final String detailsUrl = getKeepAndroidOpenDetailsUrl();
            final var solutionUrl = "https://github.com/woheller69/FreeDroidWarn#solutions";

            final var dialog = new AlertDialog.Builder(this)
                    .setTitle("Keep Android Open")
                    .setCancelable(false)
                    .setMessage(R.string.kao_dialog_warning)
                    .setPositiveButton(android.R.string.ok, (d, w) -> prefs.edit()
                            .putLong(lastCheckKey, now.toEpochMilli())
                            .apply())
                    .setNeutralButton(R.string.kao_solution, null)
                    .setNegativeButton(R.string.kao_dialog_more_info, null)
                    .show();

            // If we use setNeutralButton/setNegativeButton, dialog will close after pressing the
            // buttons, but we want it to close only when positive button is pressed
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                    .setOnClickListener(v -> ShareUtils.openUrlInBrowser(this, detailsUrl));
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                    .setOnClickListener(v -> ShareUtils.openUrlInBrowser(this, solutionUrl));
        }
    }

    @NonNull
    private static String getKeepAndroidOpenDetailsUrl() {
        final var supportedLanguages = List.of("fr", "de", "ca", "es", "id", "it", "pl",
                "pt", "cs", "sk", "fa", "ar", "tr", "el", "th", "ru", "uk", "ko", "zh", "ja");
        final String kaoBaseUrl = "https://keepandroidopen.org/";
        final var locale = Localization.getAppLocale();
        if (supportedLanguages.contains(locale.getLanguage())) {
            if ("zh".equals(locale.getLanguage())) {
                return kaoBaseUrl + ("TW".equals(locale.getCountry()) ? "zh-TW" : "zh-CN");
            } else {
                return kaoBaseUrl + locale.getLanguage();
            }
        } else {
            return kaoBaseUrl;
        }
    }

    private void showApi23RequirementDialog() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return; // only show dialog on the devices that will stop being supported
        }

        final var prefs = PreferenceManager.getDefaultSharedPreferences(this);
        final var shownKey = getString(R.string.api23_requirement_dialog_shown_key);
        if (prefs.getBoolean(shownKey, false)) {
            return; // dialog was already shown in the past, no need to show it again
        }

        final var dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.api23_requirement_dialog_title)
                .setCancelable(false)
                .setMessage(R.string.api23_requirement_dialog_message)
                .setPositiveButton(android.R.string.ok, (d, w) -> prefs.edit()
                        .putBoolean(shownKey, true)
                        .apply())
                .setNegativeButton(R.string.api23_requirement_dialog_blogpost, null)
                .show();

        // If we use setNegativeButton, dialog will close after pressing the button,
        // but we want it to close only when positive button is pressed
        final var blogpostUrl = "https://newpipe.net/blog/pinned/announcement/drop-android-5/";
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                .setOnClickListener(v -> ShareUtils.openUrlInBrowser(this, blogpostUrl));
    }
}
