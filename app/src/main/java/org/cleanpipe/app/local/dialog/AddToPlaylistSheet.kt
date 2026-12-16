package org.cleanpipe.app.local.dialog

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.BundleCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.cleanpipe.app.NewPipeDatabase
import org.cleanpipe.app.R
import org.cleanpipe.app.database.playlist.PlaylistDuplicatesEntry
import org.cleanpipe.app.database.playlist.model.PlaylistEntity
import org.cleanpipe.app.database.stream.model.StreamEntity
import org.cleanpipe.app.local.playlist.LocalPlaylistManager
import org.cleanpipe.app.newui.uiTheme
import org.cleanpipe.app.util.Localization
import org.cleanpipe.ui.components.ActionPill
import org.cleanpipe.ui.components.Divider
import org.cleanpipe.ui.components.InfoBoxPillButton
import org.cleanpipe.ui.components.PlaylistCover
import org.cleanpipe.ui.resources.Res as UiRes
import org.cleanpipe.ui.resources.ui_back
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.UiScreenTheme
import org.cleanpipe.ui.theme.themeAccent

/**
 * Material 3 Compose bottom sheet for adding one or more streams to an existing local playlist
 * or creating a new local playlist. Replaces legacy PlaylistDialog, PlaylistAppendDialog, and
 * PlaylistCreationDialog.
 */
class AddToPlaylistSheet : BottomSheetDialogFragment() {
    private var streamEntities: List<StreamEntity> = emptyList()

    @Suppress("UNCHECKED_CAST")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, com.google.android.material.R.style.ThemeOverlay_Material3_BottomSheetDialog)
        streamEntities = savedInstanceState?.let {
            BundleCompat.getSerializable(it, KEY_STREAMS, ArrayList::class.java) as? List<StreamEntity>
        } ?: arguments?.let {
            BundleCompat.getSerializable(it, KEY_STREAMS, ArrayList::class.java) as? List<StreamEntity>
        } ?: emptyList()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putSerializable(KEY_STREAMS, ArrayList(streamEntities))
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        if (streamEntities.isEmpty()) {
            dismissAllowingStateLoss()
        }
        return ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                UiScreenTheme(uiTheme(context), themeAccent(context)) {
                    AddToPlaylistContent(
                        streams = streamEntities,
                        onDismiss = ::dismissAllowingStateLoss
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "cleanpipeAddToPlaylist"
        private const val KEY_STREAMS = "streamEntities"

        @JvmStatic
        fun show(activity: FragmentActivity, streams: List<StreamEntity>) {
            if (!activity.isFinishing && !activity.isDestroyed) {
                show(activity.supportFragmentManager, streams)
            }
        }

        @JvmStatic
        fun show(fragment: Fragment, streams: List<StreamEntity>) {
            if (fragment.isAdded && fragment.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                show(fragment.childFragmentManager, streams)
            }
        }

        @JvmStatic
        fun show(manager: FragmentManager, streams: List<StreamEntity>) {
            if (streams.isEmpty()) return
            if (!manager.isStateSaved && manager.findFragmentByTag(TAG) == null) {
                AddToPlaylistSheet().apply {
                    arguments = Bundle().apply {
                        putSerializable(KEY_STREAMS, ArrayList(streams))
                    }
                }.showNow(manager, TAG)
            }
        }
    }
}

private sealed interface PlaylistLoadState {
    data object Loading : PlaylistLoadState
    data class Loaded(val playlists: List<PlaylistDuplicatesEntry>) : PlaylistLoadState
}

@Composable
private fun AddToPlaylistContent(
    streams: List<StreamEntity>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val colors = LocalUiColors.current
    val scope = rememberCoroutineScope()
    val manager = remember(appContext) { LocalPlaylistManager(NewPipeDatabase.getInstance(appContext)) }

    val firstUrl = streams.firstOrNull()?.url.orEmpty()
    val loadState by remember(firstUrl) {
        manager.getPlaylistDuplicates(firstUrl)
            .map<List<PlaylistDuplicatesEntry>, PlaylistLoadState> { PlaylistLoadState.Loaded(it) }
            .catch { emit(PlaylistLoadState.Loaded(emptyList())) }
    }.collectAsStateWithLifecycle(initialValue = PlaylistLoadState.Loading)

    var showCreate by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val playlists = (loadState as? PlaylistLoadState.Loaded)?.playlists.orEmpty()
    val isCreating = showCreate || (loadState is PlaylistLoadState.Loaded && playlists.isEmpty())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.sheet, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .navigationBarsPadding()
            .padding(bottom = 16.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 10.dp, bottom = 8.dp)
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.sheetHandle)
                .align(Alignment.CenterHorizontally)
        )

        if (isCreating) {
            CreatePlaylistSection(
                canGoBack = playlists.isNotEmpty(),
                busy = busy,
                onBack = { showCreate = false },
                onCancel = onDismiss,
                onCreate = { name ->
                    if (busy || streams.isEmpty()) return@CreatePlaylistSection
                    busy = true
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            manager.createPlaylist(name, streams)
                        }
                        Toast.makeText(appContext, R.string.playlist_creation_success, Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    text = stringResource(R.string.add_to_playlist),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                ActionPill(
                    label = stringResource(R.string.create_playlist),
                    icon = UiIcons.Plus,
                    primary = false,
                    onClick = { showCreate = true }
                )
            }

            if (playlists.any { it.timesStreamIsContained > 0 }) {
                Text(
                    text = stringResource(R.string.duplicate_in_playlist),
                    color = colors.textSecondary,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }

            Divider(Modifier.padding(top = 4.dp))

            when (loadState) {
                PlaylistLoadState.Loading -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp)
                    }
                }

                is PlaylistLoadState.Loaded -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                    ) {
                        items(playlists, key = { it.uid }) { playlist ->
                            PlaylistPickerRow(
                                context = context,
                                playlist = playlist,
                                enabled = !busy,
                                onClick = {
                                    if (busy || streams.isEmpty()) return@PlaylistPickerRow
                                    busy = true
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            manager.appendToPlaylist(playlist.uid, streams)
                                            if (playlist.thumbnailStreamId == PlaylistEntity.DEFAULT_THUMBNAIL_ID) {
                                                manager.changePlaylistThumbnail(
                                                    playlist.uid,
                                                    streams.first().uid,
                                                    false
                                                )
                                            }
                                        }
                                        val msg = if (playlist.timesStreamIsContained > 0) {
                                            appContext.getString(
                                                R.string.playlist_add_stream_success_duplicate,
                                                playlist.timesStreamIsContained
                                            )
                                        } else {
                                            appContext.getString(R.string.playlist_add_stream_success)
                                        }
                                        Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistPickerRow(
    context: Context,
    playlist: PlaylistDuplicatesEntry,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalUiColors.current
    val countText = remember(playlist.streamCount) {
        Localization.localizeStreamCount(context, playlist.streamCount)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        PlaylistCover(
            thumbnailUrl = playlist.thumbnailUrl,
            modifier = Modifier.size(width = 72.dp, height = 44.dp),
            corner = 8.dp,
            strip = 3.dp,
            stripInset = 6.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.orderingName.orEmpty(),
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = countText,
                color = colors.textSecondary,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (playlist.timesStreamIsContained > 0) {
            Icon(
                imageVector = UiIcons.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun CreatePlaylistSection(
    canGoBack: Boolean,
    busy: Boolean,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    onCreate: (String) -> Unit
) {
    val colors = LocalUiColors.current
    var name by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = stringResource(R.string.create_playlist),
            color = colors.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(14.dp))
        val fieldShape = RoundedCornerShape(14.dp)
        TextField(
            value = name,
            onValueChange = { name = it },
            placeholder = { Text(stringResource(R.string.name), color = colors.textTertiary) },
            singleLine = true,
            enabled = !busy,
            shape = fieldShape,
            colors = TextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedContainerColor = colors.card,
                unfocusedContainerColor = colors.card,
                disabledContainerColor = colors.card,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                cursorColor = colors.accent
            ),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onCreate(trimmed)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(3.dp, fieldShape, clip = false)
                .focusRequester(focusRequester)
        )
        Spacer(Modifier.height(16.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            InfoBoxPillButton(
                label = if (canGoBack) {
                    org.jetbrains.compose.resources.stringResource(UiRes.string.ui_back)
                } else {
                    stringResource(R.string.cancel)
                },
                onClick = if (canGoBack) onBack else onCancel,
                emphasized = false,
                enabled = !busy,
                modifier = Modifier.weight(1f)
            )
            InfoBoxPillButton(
                label = stringResource(R.string.create),
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onCreate(trimmed)
                },
                emphasized = true,
                enabled = !busy && name.trim().isNotEmpty(),
                modifier = Modifier.weight(1f)
            )
        }
    }
}
