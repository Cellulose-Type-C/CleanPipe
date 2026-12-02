package org.cleanpipe.app

import android.app.IntentService
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.whenStarted
import androidx.preference.PreferenceManager
import java.io.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.core.playback.queue.ChannelTabPlayQueue
import org.cleanpipe.app.core.playback.queue.PlayQueue
import org.cleanpipe.app.core.playback.queue.PlaylistPlayQueue
import org.cleanpipe.app.core.playback.queue.SinglePlayQueue
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.download.DownloadDialogLauncher
import org.cleanpipe.app.error.ErrorInfo
import org.cleanpipe.app.error.ErrorUtil
import org.cleanpipe.app.error.ReCaptchaActivity
import org.cleanpipe.app.error.UserAction
import org.cleanpipe.app.local.dialog.AddToPlaylistSheet
import org.cleanpipe.app.playmode.PlayerHelper
import org.cleanpipe.app.settings.SettingsDialogs
import org.cleanpipe.app.util.ChannelTabHelper
import org.cleanpipe.app.util.DeviceUtils
import org.cleanpipe.app.util.ExtractorHelper
import org.cleanpipe.app.util.KEY_SERVICE_ID
import org.cleanpipe.app.util.NavigationHelper
import org.cleanpipe.app.util.PermissionHelper
import org.cleanpipe.app.util.ThemeHelper
import org.cleanpipe.app.util.external_communication.ShareUtils
import org.cleanpipe.app.util.toVideoRequests
import org.cleanpipe.app.util.urlfinder.UrlFinder
import org.cleanpipe.app.views.FocusOverlayView
import org.cleanpipe.extractor.Info
import org.cleanpipe.extractor.NewPipe
import org.cleanpipe.extractor.StreamingService
import org.cleanpipe.extractor.StreamingService.LinkType
import org.cleanpipe.extractor.StreamingService.ServiceInfo.MediaCapability.AUDIO
import org.cleanpipe.extractor.StreamingService.ServiceInfo.MediaCapability.VIDEO
import org.cleanpipe.extractor.channel.ChannelInfo
import org.cleanpipe.extractor.exceptions.ExtractionException
import org.cleanpipe.extractor.playlist.PlaylistInfo
import org.cleanpipe.extractor.stream.StreamInfo
import org.cleanpipe.extractor.stream.StreamInfoItem
import org.cleanpipe.ui.components.AndroidInfoDialogHandle
import org.cleanpipe.ui.components.InfoboxDoodle
import org.cleanpipe.videopage.VideoPage
import org.cleanpipe.videopage.VideoPagePlayback

/**
 * Get the url from the intent and open it in the chosen preferred player.
 */
class RouterActivity : AppCompatActivity() {
    @Volatile
    private var activityDestroyed = false

    protected var currentServiceId = -1
    protected var currentLinkType: LinkType? = null
    protected var selectedRadioPosition = -1
    protected var selectedPreviously = -1
    protected var currentUrl: String? = null
    private var currentService: StreamingService? = null
    private var selectionIsDownload = false
    private var selectionIsAddToPlaylist = false
    private var alertDialogChoice: AlertDialog? = null
    private var unsupportedUrlDialog: AndroidInfoDialogHandle? = null
    private var dismissListener: FragmentManager.FragmentLifecycleCallbacks? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setDayNightMode(this)
        setTheme(
            if (ThemeHelper.isLightThemeSelected(this)) {
                R.style.RouterActivityThemeLight
            } else {
                R.style.RouterActivityThemeDark
            }
        )
        ThemeHelper.applyAccent(this)

        // Pass-through touch events to background activities
        // so that our transparent window won't lock UI in the mean time
        // network request is underway before showing AddToPlaylistSheet or DownloadDialog
        window.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        )

        val params = window.attributes
        params.alpha = 0f
        window.attributes = params

        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            currentServiceId = savedInstanceState.getInt(KEY_SERVICE_ID, -1)
            val linkType = savedInstanceState.getString(KEY_LINK_TYPE)
            currentLinkType = linkType?.let { LinkType.valueOf(it) }
            selectedRadioPosition = savedInstanceState.getInt(KEY_RADIO_POSITION, -1)
            currentUrl = savedInstanceState.getString(KEY_URL)
        }

        val fm = supportFragmentManager
        if (dismissListener == null) {
            dismissListener = object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentDestroyed(fm: FragmentManager, f: Fragment) {
                    super.onFragmentDestroyed(fm, f)
                    if (f is DialogFragment && fm.fragments.isEmpty()) {
                        finish()
                    }
                }
            }
        }
        dismissListener?.let { fm.registerFragmentLifecycleCallbacks(it, false) }

        if (currentUrl.isNullOrEmpty()) {
            currentUrl = getUrl(intent)

            if (currentUrl.isNullOrEmpty()) {
                handleText()
                finish()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        alertDialogChoice?.dismiss()
        unsupportedUrlDialog?.dismiss()
        unsupportedUrlDialog = null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SERVICE_ID, currentServiceId)
        outState.putString(KEY_LINK_TYPE, currentLinkType?.name)
        outState.putInt(KEY_RADIO_POSITION, selectedRadioPosition)
        outState.putString(KEY_URL, currentUrl)
    }

    override fun onStart() {
        super.onStart()
        val url = currentUrl
        if (supportFragmentManager.fragments.isEmpty() && !url.isNullOrEmpty()) {
            handleUrl(url)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        dismissListener?.let { supportFragmentManager.unregisterFragmentLifecycleCallbacks(it) }
        activityDestroyed = true
    }

    override fun finish() {
        // allow the activity to recreate in case orientation changes
        if (!isChangingConfigurations) {
            super.finish()
        }
    }

    private fun handleUrl(url: String) {
        lifecycleScope.launch {
            try {
                val isUrlSupported = withContext(Dispatchers.IO) {
                    if (currentServiceId == -1) {
                        val service = NewPipe.getServiceByUrl(url)
                        currentService = service
                        currentServiceId = service.serviceId
                        currentLinkType = service.getLinkTypeByUrl(url)
                        currentUrl = url
                    } else {
                        currentService = NewPipe.getService(currentServiceId)
                    }
                    currentLinkType != LinkType.NONE
                }
                if (activityDestroyed) return@launch
                if (isUrlSupported) {
                    onSuccess()
                } else {
                    showUnsupportedUrlDialog(url)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: ExtractionException) {
                if (!activityDestroyed) {
                    showUnsupportedUrlDialog(url)
                }
            } catch (throwable: Throwable) {
                handleError(
                    this@RouterActivity,
                    ErrorInfo(
                        throwable,
                        UserAction.SHARE_TO_NEWPIPE,
                        "Getting service from url: $url",
                        null,
                        url
                    )
                )
            }
        }
    }

    protected fun showUnsupportedUrlDialog(url: String) {
        val context = getThemeWrapperContext()
        unsupportedUrlDialog = SettingsDialogs.showThreeButtonBox(
            context,
            getString(R.string.unsupported_url),
            getString(R.string.unsupported_url_dialog_message),
            getString(R.string.open_in_browser),
            { ShareUtils.openUrlInBrowser(this, url) },
            getString(R.string.share),
            { ShareUtils.shareText(this, "", url) },
            getString(R.string.cancel),
            { },
            InfoboxDoodle.CAUTION,
            true,
            true,
            this::finish
        )
    }

    protected fun onSuccess() {
        val service = currentService ?: return
        val linkType = currentLinkType ?: return
        val preferences = PreferenceManager.getDefaultSharedPreferences(this)

        val choiceChecker = ChoiceAvailabilityChecker(
            getChoicesForService(service, linkType),
            preferences.getString(
                getString(R.string.preferred_open_action_key),
                getString(R.string.preferred_open_action_default)
            ) ?: getString(R.string.preferred_open_action_default)
        )

        // Check for non-player related choices
        if (choiceChecker.isAvailableAndSelected(
                R.string.show_info_key,
                R.string.download_key,
                R.string.add_to_playlist_key
            )
        ) {
            handleChoice(choiceChecker.selectedChoiceKey)
            return
        }

        // Check if the choice is player related
        if (choiceChecker.isAvailableAndSelected(
                R.string.video_player_key,
                R.string.background_player_key,
                R.string.popup_player_key,
                R.string.enqueue_key
            )
        ) {
            val selectedChoice = choiceChecker.selectedChoiceKey

            val isExtVideoEnabled = preferences.getBoolean(
                getString(R.string.use_external_video_player_key),
                false
            )
            val isExtAudioEnabled = preferences.getBoolean(
                getString(R.string.use_external_audio_player_key),
                false
            )
            val isVideoPlayerSelected =
                selectedChoice == getString(R.string.video_player_key) ||
                    selectedChoice == getString(R.string.popup_player_key)
            val isAudioPlayerSelected =
                selectedChoice == getString(R.string.background_player_key)
            val isEnqueueSelected =
                selectedChoice == getString(R.string.enqueue_key)

            if (linkType != LinkType.STREAM &&
                (
                    (isExtAudioEnabled && isAudioPlayerSelected) ||
                        (isExtVideoEnabled && isVideoPlayerSelected)
                    )
            ) {
                Toast.makeText(
                    this,
                    R.string.external_player_unsupported_link_type,
                    Toast.LENGTH_LONG
                ).show()
                handleChoice(getString(R.string.show_info_key))
                return
            }

            val capabilities = service.serviceInfo.mediaCapabilities
            if ((isVideoPlayerSelected && capabilities.contains(VIDEO)) ||
                (isAudioPlayerSelected && capabilities.contains(AUDIO)) ||
                (isEnqueueSelected && (capabilities.contains(VIDEO) || capabilities.contains(AUDIO)))
            ) {
                handleChoice(selectedChoice)
            } else {
                handleChoice(getString(R.string.show_info_key))
            }
            return
        }

        // Default / Ask always
        val availableChoices = choiceChecker.availableChoices
        when (availableChoices.size) {
            1 -> handleChoice(availableChoices[0].key)
            0 -> handleChoice(getString(R.string.show_info_key))
            else -> showDialog(availableChoices)
        }
    }

    internal inner class ChoiceAvailabilityChecker(
        val availableChoices: List<AdapterChoiceItem>,
        val selectedChoiceKey: String
    ) {
        fun isAvailableAndSelected(@StringRes vararg wantedKeys: Int): Boolean = wantedKeys.any { isAvailableAndSelected(it) }

        fun isAvailableAndSelected(@StringRes wantedKey: Int): Boolean {
            val wanted = getString(wantedKey)
            if (selectedChoiceKey != wanted) {
                return false
            }
            return availableChoices.any { it.key == wanted }
        }
    }

    private fun showDialog(choices: List<AdapterChoiceItem>) {
        val preferences = PreferenceManager.getDefaultSharedPreferences(this)

        val themeWrapperContext = getThemeWrapperContext()
        val density = themeWrapperContext.resources.displayMetrics.density
        val horizontalPadding = (24 * density).toInt()
        val verticalPadding = (12 * density).toInt()
        val iconPadding = (16 * density).toInt()

        val radioGroup = RadioGroup(themeWrapperContext).apply {
            orientation = RadioGroup.VERTICAL
            setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
        }
        val scrollView = ScrollView(themeWrapperContext).apply {
            addView(radioGroup)
        }

        val dialogButtonsClickListener = DialogInterface.OnClickListener { _, which ->
            val indexOfChild = radioGroup.indexOfChild(
                radioGroup.findViewById(radioGroup.checkedRadioButtonId)
            )
            val choice = choices[indexOfChild]

            handleChoice(choice.key)

            if (which == DialogInterface.BUTTON_POSITIVE) {
                preferences.edit()
                    .putString(getString(R.string.preferred_open_action_key), choice.key)
                    .apply()
            }
        }

        val dialog = AlertDialog.Builder(themeWrapperContext)
            .setTitle(R.string.preferred_open_action_share_menu_title)
            .setView(scrollView)
            .setCancelable(true)
            .setNegativeButton(R.string.just_once, dialogButtonsClickListener)
            .setPositiveButton(R.string.always, dialogButtonsClickListener)
            .setOnDismissListener {
                if (!selectionIsDownload && !selectionIsAddToPlaylist) {
                    finish()
                }
            }
            .create()
        alertDialogChoice = dialog

        dialog.setOnShowListener {
            setDialogButtonsState(dialog, radioGroup.checkedRadioButtonId != -1)
        }

        radioGroup.setOnCheckedChangeListener { _, _ ->
            setDialogButtonsState(dialog, true)
        }
        val radioButtonsClickListener = View.OnClickListener { v ->
            val indexOfChild = radioGroup.indexOfChild(v)
            if (indexOfChild == -1) {
                return@OnClickListener
            }

            selectedPreviously = selectedRadioPosition
            selectedRadioPosition = indexOfChild

            if (selectedPreviously == selectedRadioPosition) {
                handleChoice(choices[selectedRadioPosition].key)
            }
        }

        var id = 12345
        for (item in choices) {
            val radioButton = RadioButton(themeWrapperContext).apply {
                text = item.description
                setCompoundDrawablesRelativeWithIntrinsicBounds(
                    AppCompatResources.getDrawable(themeWrapperContext, item.icon),
                    null,
                    null,
                    null
                )
                compoundDrawablePadding = iconPadding
                setPadding(0, verticalPadding, 0, verticalPadding)
                isChecked = false
                this.id = id++
                layoutParams = RadioGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener(radioButtonsClickListener)
            }
            radioGroup.addView(radioButton)
        }

        if (selectedRadioPosition == -1) {
            val lastSelectedPlayer = preferences.getString(
                getString(R.string.preferred_open_action_last_selected_key),
                null
            )
            if (!lastSelectedPlayer.isNullOrEmpty()) {
                val idx = choices.indexOfFirst { it.key == lastSelectedPlayer }
                if (idx != -1) {
                    selectedRadioPosition = idx
                }
            }
        }

        selectedRadioPosition = selectedRadioPosition.coerceIn(-1, choices.size - 1)
        if (selectedRadioPosition != -1) {
            (radioGroup.getChildAt(selectedRadioPosition) as RadioButton).isChecked = true
        }
        selectedPreviously = selectedRadioPosition

        dialog.show()

        if (DeviceUtils.isTv(this)) {
            FocusOverlayView.setupFocusObserver(dialog)
        }
    }

    private fun getChoicesForService(
        service: StreamingService,
        linkType: LinkType
    ): List<AdapterChoiceItem> {
        val showInfo = AdapterChoiceItem(
            getString(R.string.show_info_key),
            getString(R.string.show_info),
            R.drawable.ic_info_outline
        )
        val videoPlayer = AdapterChoiceItem(
            getString(R.string.video_player_key),
            getString(R.string.video_player),
            R.drawable.ic_play_arrow
        )
        val backgroundPlayer = AdapterChoiceItem(
            getString(R.string.background_player_key),
            getString(R.string.play_mode_action),
            R.drawable.ic_headset
        )
        val popupPlayer = AdapterChoiceItem(
            getString(R.string.popup_player_key),
            getString(R.string.popup_player),
            R.drawable.ic_picture_in_picture
        )

        val returnedItems = ArrayList<AdapterChoiceItem>()
        returnedItems.add(showInfo) // Always present

        val capabilities = service.serviceInfo.mediaCapabilities

        if (linkType == LinkType.STREAM || linkType == LinkType.PLAYLIST) {
            if (capabilities.contains(VIDEO)) {
                returnedItems.add(videoPlayer)
                returnedItems.add(popupPlayer)
            }
            if (capabilities.contains(AUDIO)) {
                returnedItems.add(backgroundPlayer)
            }

            if (VideoPagePlayback.snapshot.value.items.isNotEmpty()) {
                returnedItems.add(
                    AdapterChoiceItem(
                        getString(R.string.enqueue_key),
                        getString(R.string.enqueue_stream),
                        R.drawable.ic_add
                    )
                )
            }

            if (linkType == LinkType.STREAM) {
                returnedItems.add(
                    AdapterChoiceItem(
                        getString(R.string.download_key),
                        getString(R.string.download),
                        R.drawable.ic_file_download
                    )
                )
                returnedItems.add(
                    AdapterChoiceItem(
                        getString(R.string.add_to_playlist_key),
                        getString(R.string.add_to_playlist),
                        R.drawable.ic_playlist_add
                    )
                )
            }
        } else {
            val preferences = PreferenceManager.getDefaultSharedPreferences(this)
            val isExtVideoEnabled = preferences.getBoolean(
                getString(R.string.use_external_video_player_key),
                false
            )
            val isExtAudioEnabled = preferences.getBoolean(
                getString(R.string.use_external_audio_player_key),
                false
            )

            if (capabilities.contains(VIDEO) && !isExtVideoEnabled) {
                returnedItems.add(videoPlayer)
                returnedItems.add(popupPlayer)
            }
            if (capabilities.contains(AUDIO) && !isExtAudioEnabled) {
                returnedItems.add(backgroundPlayer)
            }
        }

        return returnedItems
    }

    protected fun getThemeWrapperContext(): Context = ContextThemeWrapper(
        this,
        if (ThemeHelper.isLightThemeSelected(this)) R.style.LightTheme else R.style.DarkTheme
    )

    private fun setDialogButtonsState(dialog: AlertDialog, state: Boolean) {
        val negativeButton = dialog.getButton(DialogInterface.BUTTON_NEGATIVE) ?: return
        val positiveButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE) ?: return
        negativeButton.isEnabled = state
        positiveButton.isEnabled = state
    }

    private fun handleText() {
        val searchString = intent.getStringExtra(Intent.EXTRA_TEXT)
        val serviceId = intent.getIntExtra(KEY_SERVICE_ID, 0)
        val intent = Intent(getThemeWrapperContext(), MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
        NavigationHelper.openSearch(getThemeWrapperContext(), serviceId, searchString)
    }

    private fun handleChoice(selectedChoiceKey: String) {
        val validChoicesList = resources.getStringArray(R.array.preferred_open_action_values_list)
        if (selectedChoiceKey in validChoicesList) {
            PreferenceManager.getDefaultSharedPreferences(this).edit()
                .putString(
                    getString(R.string.preferred_open_action_last_selected_key),
                    selectedChoiceKey
                )
                .apply()
        }

        if (selectedChoiceKey == getString(R.string.download_key)) {
            selectionIsDownload = true
            if (PermissionHelper.checkStoragePermissions(
                    this,
                    PermissionHelper.DOWNLOAD_DIALOG_REQUEST_CODE
                )
            ) {
                openDownloadDialog()
            }
            return
        }

        if (selectedChoiceKey == getString(R.string.add_to_playlist_key)) {
            selectionIsAddToPlaylist = true
            openAddToPlaylistDialog()
            return
        }

        val url = currentUrl ?: return
        if (selectedChoiceKey == getString(R.string.show_info_key) ||
            canHandleChoiceLikeShowInfo(selectedChoiceKey)
        ) {
            lifecycleScope.launch {
                try {
                    val intent = withContext(Dispatchers.IO) {
                        NavigationHelper.getIntentByLink(this@RouterActivity, url)
                    }
                    if (!activityDestroyed) {
                        startActivity(intent)
                        finish()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    handleError(
                        this@RouterActivity,
                        ErrorInfo(
                            throwable,
                            UserAction.SHARE_TO_NEWPIPE,
                            "Starting info activity: $url",
                            null,
                            url
                        )
                    )
                }
            }
            return
        }

        val service = currentService ?: return
        val linkType = currentLinkType ?: return
        val intent = Intent(this, FetcherService::class.java).apply {
            putExtra(
                FetcherService.KEY_CHOICE,
                Choice(service.serviceId, linkType, url, selectedChoiceKey)
            )
        }
        startService(intent)

        finish()
    }

    private fun canHandleChoiceLikeShowInfo(selectedChoiceKey: String): Boolean {
        if (selectedChoiceKey != getString(R.string.video_player_key)) {
            return false
        }
        if (!PlayerHelper.isAutoplayAllowedByUser(getThemeWrapperContext())) {
            return false
        }
        val isExtVideoEnabled = PreferenceManager.getDefaultSharedPreferences(this)
            .getBoolean(getString(R.string.use_external_video_player_key), false)
        if (isExtVideoEnabled) {
            return false
        }
        return !VideoPagePlayback.snapshot.value.audioMode
    }

    private fun openAddToPlaylistDialog() {
        val url = currentUrl ?: return
        val serviceId = currentServiceId
        lifecycleScope.launch {
            val waitToast = Toast.makeText(
                this@RouterActivity,
                getString(R.string.processing_may_take_a_moment),
                Toast.LENGTH_LONG
            ).also { it.show() }
            try {
                val info = withContext(Dispatchers.IO) {
                    ExtractorHelper.getStreamInfo(serviceId, url, false)
                }
                waitToast.cancel()
                whenStarted {
                    AddToPlaylistSheet.show(this@RouterActivity, listOf(StreamEntity(info)))
                }
            } catch (cancelled: CancellationException) {
                waitToast.cancel()
                throw cancelled
            } catch (throwable: Throwable) {
                waitToast.cancel()
                whenStarted {
                    handleError(
                        this@RouterActivity,
                        ErrorInfo(
                            throwable,
                            UserAction.REQUESTED_STREAM,
                            "Tried to add $url to a playlist",
                            serviceId,
                            url
                        )
                    )
                }
            }
        }
    }

    private fun openDownloadDialog() {
        val url = currentUrl ?: return
        val serviceId = currentServiceId
        lifecycleScope.launch {
            whenStarted {
                DownloadDialogLauncher.show(this@RouterActivity, serviceId, url)
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.any { it == PackageManager.PERMISSION_DENIED }) {
            finish()
            return
        }
        if (requestCode == PermissionHelper.DOWNLOAD_DIALOG_REQUEST_CODE) {
            openDownloadDialog()
        }
    }

    internal class AdapterChoiceItem(
        val key: String,
        val description: String,
        @param:DrawableRes val icon: Int
    )

    class Choice(
        val serviceId: Int,
        val linkType: LinkType,
        val url: String,
        val playerChoice: String
    ) : Serializable {
        override fun toString(): String = "$serviceId:$url > $linkType ::: $playerChoice"
    }

    class FetcherService : IntentService(FetcherService::class.java.simpleName) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        override fun onCreate() {
            super.onCreate()
            startForeground(ID, createNotification().build())
        }

        @Deprecated("Deprecated in Java")
        override fun onHandleIntent(intent: Intent?) {
            if (intent == null) return
            val playerChoice =
                IntentCompat.getSerializableExtra(intent, KEY_CHOICE, Choice::class.java) ?: return
            handleChoice(playerChoice)
        }

        private fun handleChoice(choice: Choice) {
            val userAction = when (choice.linkType) {
                LinkType.STREAM -> UserAction.REQUESTED_STREAM
                LinkType.CHANNEL -> UserAction.REQUESTED_CHANNEL
                LinkType.PLAYLIST -> UserAction.REQUESTED_PLAYLIST
                else -> return
            }
            scope.launch {
                try {
                    val info: Info = withContext(Dispatchers.IO) {
                        when (choice.linkType) {
                            LinkType.STREAM -> ExtractorHelper.getStreamInfo(
                                choice.serviceId,
                                choice.url,
                                false
                            )

                            LinkType.CHANNEL -> ExtractorHelper.getChannelInfo(
                                choice.serviceId,
                                choice.url,
                                false
                            )

                            LinkType.PLAYLIST -> ExtractorHelper.getPlaylistInfo(
                                choice.serviceId,
                                choice.url,
                                false
                            )

                            else -> error("Unsupported linkType: ${choice.linkType}")
                        }
                    }
                    handleInfoResult(choice, info)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    handleError(
                        this@FetcherService,
                        ErrorInfo(
                            throwable,
                            userAction,
                            "${choice.url} opened with ${choice.playerChoice}",
                            choice.serviceId,
                            choice.url
                        )
                    )
                }
            }
        }

        private suspend fun handleInfoResult(choice: Choice, info: Info) {
            val videoPlayerKey = getString(R.string.video_player_key)
            val backgroundPlayerKey = getString(R.string.background_player_key)

            val preferences = PreferenceManager.getDefaultSharedPreferences(this)
            val isExtVideoEnabled = preferences.getBoolean(
                getString(R.string.use_external_video_player_key),
                false
            )
            val isExtAudioEnabled = preferences.getBoolean(
                getString(R.string.use_external_audio_player_key),
                false
            )

            val playQueue: PlayQueue = when (info) {
                is StreamInfo -> {
                    if (choice.playerChoice == backgroundPlayerKey && isExtAudioEnabled) {
                        NavigationHelper.playOnExternalAudioPlayer(this, info)
                        return
                    } else if (choice.playerChoice == videoPlayerKey && isExtVideoEnabled) {
                        NavigationHelper.playOnExternalVideoPlayer(this, info)
                        return
                    }
                    SinglePlayQueue(info)
                }

                is ChannelInfo -> {
                    val tab = info.tabs.firstOrNull { ChannelTabHelper.isStreamsTab(it) } ?: return
                    val serviceId = info.serviceId
                    val tabInfo = try {
                        withContext(Dispatchers.IO) {
                            ExtractorHelper.getChannelTab(serviceId, tab, false)
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (throwable: Throwable) {
                        handleError(
                            this,
                            ErrorInfo(
                                throwable,
                                UserAction.REQUESTED_CHANNEL,
                                tab.url,
                                serviceId,
                                choice.url
                            )
                        )
                        return
                    }
                    val streams = tabInfo.relatedItems.filterIsInstance<StreamInfoItem>()
                    ChannelTabPlayQueue(serviceId, tab, tabInfo.nextPage, streams, 0)
                }

                is PlaylistInfo -> PlaylistPlayQueue(info)

                else -> return
            }
            dispatchQueue(choice, playQueue)
        }

        private fun dispatchQueue(choice: Choice, playQueue: PlayQueue) {
            when (choice.playerChoice) {
                getString(R.string.video_player_key) -> VideoPage.openQueue(
                    this,
                    playQueue.toVideoRequests(),
                    playQueue.index
                )

                getString(R.string.background_player_key) ->
                    NavigationHelper.playInPlayMode(this, playQueue, true)

                getString(R.string.popup_player_key) ->
                    NavigationHelper.playOnPopupPlayer(this, playQueue, true)

                getString(R.string.enqueue_key) ->
                    NavigationHelper.enqueueOnPlayer(this, playQueue)
            }
        }

        override fun onDestroy() {
            super.onDestroy()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            scope.cancel()
        }

        private fun createNotification(): NotificationCompat.Builder = NotificationCompat.Builder(this, getString(R.string.notification_channel_id))
            .setOngoing(true)
            .setSmallIcon(R.drawable.ic_newpipe_triangle_white)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentTitle(
                getString(R.string.preferred_player_fetcher_notification_title)
            )
            .setContentText(
                getString(R.string.preferred_player_fetcher_notification_message)
            )

        companion object {
            const val KEY_CHOICE = "key_choice"
            private const val ID = 456
        }
    }

    private fun getUrl(intent: Intent): String? = when {
        intent.data != null -> intent.data.toString()

        intent.getStringExtra(Intent.EXTRA_TEXT) != null ->
            UrlFinder.firstUrlFromInput(intent.getStringExtra(Intent.EXTRA_TEXT))

        else -> null
    }

    companion object {
        private const val KEY_SERVICE_ID = "currentServiceId"
        private const val KEY_LINK_TYPE = "currentLinkType"
        private const val KEY_RADIO_POSITION = "selectedRadioPosition"
        private const val KEY_URL = "currentUrl"

        private fun handleError(context: Context, errorInfo: ErrorInfo) {
            if (errorInfo.recaptchaUrl != null) {
                Toast.makeText(context, R.string.recaptcha_request_toast, Toast.LENGTH_LONG).show()
                val intent = Intent(context, ReCaptchaActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(ReCaptchaActivity.RECAPTCHA_URL_EXTRA, errorInfo.recaptchaUrl)
                }
                context.startActivity(intent)
            } else if (errorInfo.isReportable) {
                ErrorUtil.createNotification(context, errorInfo)
            } else {
                Toast.makeText(context, errorInfo.getMessage(context), Toast.LENGTH_LONG).show()
            }

            if (context is RouterActivity) {
                context.finish()
            }
        }
    }
}
