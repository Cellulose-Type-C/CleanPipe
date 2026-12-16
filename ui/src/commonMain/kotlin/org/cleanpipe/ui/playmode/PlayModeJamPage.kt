package org.cleanpipe.ui.playmode

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_back
import org.cleanpipe.ui.resources.ui_close
import org.cleanpipe.ui.resources.ui_jam_added_by
import org.cleanpipe.ui.resources.ui_jam_allow_guest_control
import org.cleanpipe.ui.resources.ui_jam_cancel
import org.cleanpipe.ui.resources.ui_jam_change_server
import org.cleanpipe.ui.resources.ui_jam_connecting
import org.cleanpipe.ui.resources.ui_jam_copy_code
import org.cleanpipe.ui.resources.ui_jam_end
import org.cleanpipe.ui.resources.ui_jam_guests_can_control_label
import org.cleanpipe.ui.resources.ui_jam_guests_view_only
import org.cleanpipe.ui.resources.ui_jam_hide_qr
import org.cleanpipe.ui.resources.ui_jam_host_badge
import org.cleanpipe.ui.resources.ui_jam_join_button
import org.cleanpipe.ui.resources.ui_jam_join_helper
import org.cleanpipe.ui.resources.ui_jam_join_tab
import org.cleanpipe.ui.resources.ui_jam_kick
import org.cleanpipe.ui.resources.ui_jam_leave
import org.cleanpipe.ui.resources.ui_jam_listening_count
import org.cleanpipe.ui.resources.ui_jam_live_on
import org.cleanpipe.ui.resources.ui_jam_move_down
import org.cleanpipe.ui.resources.ui_jam_move_up
import org.cleanpipe.ui.resources.ui_jam_password_hint
import org.cleanpipe.ui.resources.ui_jam_password_optional
import org.cleanpipe.ui.resources.ui_jam_password_protected
import org.cleanpipe.ui.resources.ui_jam_qr_caption
import org.cleanpipe.ui.resources.ui_jam_queue_section
import org.cleanpipe.ui.resources.ui_jam_reconnecting
import org.cleanpipe.ui.resources.ui_jam_reconnecting_in
import org.cleanpipe.ui.resources.ui_jam_rejoin
import org.cleanpipe.ui.resources.ui_jam_rejoin_subtitle
import org.cleanpipe.ui.resources.ui_jam_retry
import org.cleanpipe.ui.resources.ui_jam_room_code
import org.cleanpipe.ui.resources.ui_jam_room_code_hint
import org.cleanpipe.ui.resources.ui_jam_server_hint
import org.cleanpipe.ui.resources.ui_jam_server_url
import org.cleanpipe.ui.resources.ui_jam_share_invite
import org.cleanpipe.ui.resources.ui_jam_show_qr
import org.cleanpipe.ui.resources.ui_jam_start_button
import org.cleanpipe.ui.resources.ui_jam_start_tab
import org.cleanpipe.ui.resources.ui_jam_subtitle
import org.cleanpipe.ui.resources.ui_jam_switch_to_start
import org.cleanpipe.ui.resources.ui_jam_sync_details_title
import org.cleanpipe.ui.resources.ui_jam_synced_badge
import org.cleanpipe.ui.resources.ui_jam_test_server
import org.cleanpipe.ui.resources.ui_jam_testing_server
import org.cleanpipe.ui.resources.ui_jam_use_default_server
import org.cleanpipe.ui.resources.ui_jam_using_default_server
import org.cleanpipe.ui.resources.ui_jam_you_badge
import org.cleanpipe.ui.resources.ui_jam_your_name
import org.cleanpipe.ui.resources.ui_live_jam
import org.cleanpipe.ui.resources.ui_pause
import org.cleanpipe.ui.resources.ui_play
import org.cleanpipe.ui.resources.ui_remove_from_queue
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.stringResource

private val JamBg = Color(0xFF121212)
private val JamHeroIdle = Color(0xFF282019)
private val JamHeroLive = Color(0xFF0E3B23)
private val JamHeroReconnecting = Color(0xFF3A280E)
private val JamTextPrimary = Color(0xFFFFFFFF)
private val JamTextMuted = Color(0xFFB3B3B3)
private val JamCardBg = Color(0xFF1D1D22)
private val JamCardElevated = Color(0xFF25252C)
private val JamFieldBg = Color(0xFF1A1A20)
private val JamFieldFocusedBg = Color(0xFF24242D)
private val JamDividerColor = Color(0x1EFFFFFF)
private val JamLiveGreen = Color(0xFF1ED760)
private val JamReconnectAmber = Color(0xFFF59E0B)
private val JamErrorBg = Color(0xFF311719)
private val JamErrorText = Color(0xFFFCA5A5)
private val JamMiniBarBg = Color(0xFF1F1F24)

private val AvatarPalette = listOf(
    Color(0xFF1ED760),
    Color(0xFF38BDF8),
    Color(0xFFA78BFA),
    Color(0xFFF472B6),
    Color(0xFFFB923C),
    Color(0xFFFACC15),
    Color(0xFF2DD4BF)
)

private val InlineJoinPathRegex = Regex("""^(https?://[^/?#]+(?:/[^?#]*?)?)/join/([A-Za-z0-9]{4,10})(?:[/?#].*)?$""", RegexOption.IGNORE_CASE)
private val InlineDeepLinkCodeRegex = Regex("""[?&]code=([A-Za-z0-9]{4,10})""", RegexOption.IGNORE_CASE)
private val InlineDeepLinkServerRegex = Regex("""[?&]server=([^&#]+)""", RegexOption.IGNORE_CASE)

/**
 * Standalone full-screen Live Jam page hosted in its own Activity (`PlayModeJamActivity`).
 *
 * Uses weighted tonal surfaces and soft elevation shadows (zero borders) across setup, QR room
 * invites, reachability testing, countdown reconnects, sync telemetry, presence avatars, and
 * shared queue provenance/reordering.
 */
@Composable
fun PlayModeJamPage(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color = PlayModeAccent
) {
    val targetHeroTint = when {
        model.jamActive && model.jamReconnecting -> JamHeroReconnecting
        model.jamActive -> JamHeroLive
        else -> JamHeroIdle
    }
    val heroTint by animateColorAsState(
        targetValue = targetHeroTint,
        animationSpec = tween(durationMillis = 420),
        label = "jamHeroTint"
    )
    val backdrop = remember(heroTint) {
        Brush.verticalGradient(
            0.0f to heroTint,
            0.34f to JamBg,
            1.0f to JamBg
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Standalone page top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                val backInteraction = remember { MutableInteractionSource() }
                val backDesc = stringResource(Res.string.ui_back)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .pressScale(backInteraction, pressedScale = 0.9f)
                        .clip(CircleShape)
                        .semantics { contentDescription = backDesc }
                        .clickable(
                            interactionSource = backInteraction,
                            indication = LocalIndication.current,
                            onClickLabel = backDesc,
                            onClick = actions::closeJamSheet
                        )
                ) {
                    Icon(
                        UiIcons.Back,
                        contentDescription = null,
                        tint = JamTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(Res.string.ui_live_jam),
                    color = JamTextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (model.jamActive && model.jamRoomCode.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .shadow(6.dp, CircleShape, clip = false)
                            .clip(CircleShape)
                            .background(JamCardElevated)
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (model.jamReconnecting) JamReconnectAmber else JamLiveGreen
                                )
                        )
                        Text(
                            text = model.jamRoomCode,
                            color = JamTextPrimary,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            // Scrollable main content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = if (model.hasItem) 104.dp else 32.dp)
            ) {
                if (model.jamActive) {
                    ActiveJamContent(model = model, actions = actions, accent = accent)
                } else {
                    SetupJamContent(model = model, actions = actions, accent = accent)
                }
            }
        }

        // Persistent bottom mini-player bar returning to Play Mode
        if (model.hasItem) {
            JamMiniNowPlayingBar(
                model = model,
                onOpenPlayer = actions::close,
                onPlayPause = actions::playPause,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun SetupJamContent(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color
) {
    // Auto-select Start when no invite prefill; auto-switch to Join when opened via cleanpipe://jam
    var joinTab by rememberSaveable { mutableStateOf(model.jamPrefillCode.isNotBlank()) }
    var serverUrl by rememberSaveable {
        mutableStateOf(model.jamPrefillServer.ifBlank { model.jamServerUrl })
    }
    var displayName by rememberSaveable { mutableStateOf(model.jamDisplayName) }
    var roomCode by rememberSaveable { mutableStateOf(model.jamPrefillCode) }
    var password by rememberSaveable { mutableStateOf("") }
    var guestsCanControl by rememberSaveable { mutableStateOf(true) }
    var customServerExpanded by rememberSaveable {
        mutableStateOf(
            model.jamDefaultServerUrl.isBlank() ||
                (model.jamServerUrl.isNotBlank() && model.jamServerUrl != model.jamDefaultServerUrl)
        )
    }
    var serverFieldWasFocused by remember { mutableStateOf(false) }
    var blurCheckTrigger by remember { mutableStateOf(0) }

    LaunchedEffect(model.jamPrefillCode, model.jamPrefillServer) {
        if (model.jamPrefillCode.isNotBlank()) {
            roomCode = model.jamPrefillCode
            joinTab = true
        }
        if (model.jamPrefillServer.isNotBlank()) {
            serverUrl = model.jamPrefillServer
            if (model.jamDefaultServerUrl.isNotBlank() && model.jamPrefillServer != model.jamDefaultServerUrl) {
                customServerExpanded = true
            }
        }
    }
    LaunchedEffect(model.jamServerUrl, model.jamDisplayName, model.jamDefaultServerUrl) {
        if (serverUrl.isBlank() && model.jamServerUrl.isNotBlank()) {
            serverUrl = model.jamServerUrl
        }
        if (displayName.isBlank() && model.jamDisplayName.isNotBlank()) {
            displayName = model.jamDisplayName
        }
        if (model.jamDefaultServerUrl.isBlank()) {
            customServerExpanded = true
        } else if (serverUrl == model.jamDefaultServerUrl && model.jamPrefillServer.isBlank()) {
            customServerExpanded = false
        }
    }

    // If a health check extracted a room code from a pasted invite link, populate it automatically
    LaunchedEffect(model.jamHealthExtractedCode, model.jamHealthNormalizedUrl) {
        val extracted = model.jamHealthExtractedCode
        if (!extracted.isNullOrBlank()) {
            roomCode = extracted
            joinTab = true
            val cleaned = model.jamHealthNormalizedUrl
            if (!cleaned.isNullOrBlank()) {
                serverUrl = cleaned
            }
        }
    }

    // Debounced reachability test on blur of the server URL field
    LaunchedEffect(blurCheckTrigger) {
        if (blurCheckTrigger > 0 && serverUrl.isNotBlank()) {
            delay(350L)
            actions.testJamServer(serverUrl)
        }
    }

    val usingDefaultServer = model.jamDefaultServerUrl.isNotBlank() &&
        !customServerExpanded &&
        serverUrl.trim().equals(model.jamDefaultServerUrl.trim(), ignoreCase = true)

    val effectiveServerUrl = if (usingDefaultServer) model.jamDefaultServerUrl else serverUrl

    // Hero block
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 16.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(54.dp)
                .shadow(10.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(Color(0xFF143822))
        ) {
            Icon(
                PlayModeIcons.Jam,
                contentDescription = null,
                tint = JamLiveGreen,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(Res.string.ui_live_jam),
            color = JamTextPrimary,
            fontSize = 26.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(Res.string.ui_jam_subtitle),
            color = JamTextMuted,
            fontSize = 14.sp,
            lineHeight = 19.sp
        )
    }

    // One-tap Rejoin banner if a previous room was saved
    if (model.jamLastRoomCode.isNotBlank() && !model.jamConnecting) {
        val rejoinInteraction = remember { MutableInteractionSource() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
                .shadow(8.dp, RoundedCornerShape(16.dp), clip = false)
                .pressScale(rejoinInteraction, pressedScale = 0.98f)
                .clip(RoundedCornerShape(16.dp))
                .background(JamCardElevated)
                .clickable(
                    interactionSource = rejoinInteraction,
                    indication = LocalIndication.current,
                    onClick = {
                        roomCode = model.jamLastRoomCode
                        joinTab = true
                        actions.joinJam(effectiveServerUrl, model.jamLastRoomCode, displayName, password)
                    }
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(JamLiveGreen.copy(alpha = 0.18f))
            ) {
                Icon(
                    PlayModeIcons.Replay,
                    contentDescription = null,
                    tint = JamLiveGreen,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.ui_jam_rejoin, model.jamLastRoomCode),
                    color = JamTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(Res.string.ui_jam_rejoin_subtitle),
                    color = JamTextMuted,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(JamLiveGreen)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = stringResource(Res.string.ui_jam_join_tab),
                    color = Color.Black,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    // Start / Join segmented toggle
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(JamCardBg)
            .padding(4.dp)
    ) {
        JamModeTab(
            label = stringResource(Res.string.ui_jam_start_tab),
            selected = !joinTab,
            accent = accent,
            modifier = Modifier.weight(1f),
            onClick = { joinTab = false }
        )
        JamModeTab(
            label = stringResource(Res.string.ui_jam_join_tab),
            selected = joinTab,
            accent = accent,
            modifier = Modifier.weight(1f),
            onClick = { joinTab = true }
        )
    }

    Spacer(Modifier.height(18.dp))

    val fieldColors = TextFieldDefaults.colors(
        focusedTextColor = JamTextPrimary,
        unfocusedTextColor = JamTextPrimary,
        focusedContainerColor = JamFieldFocusedBg,
        unfocusedContainerColor = JamFieldBg,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        focusedLabelColor = accent,
        unfocusedLabelColor = JamTextMuted,
        cursorColor = accent
    )

    if (joinTab) {
        TextField(
            value = roomCode,
            onValueChange = { raw ->
                val split = splitPastedInvite(raw)
                if (split != null) {
                    roomCode = split.first
                    if (!split.second.isNullOrBlank()) {
                        serverUrl = split.second!!
                        if (model.jamDefaultServerUrl.isNotBlank() &&
                            split.second != model.jamDefaultServerUrl
                        ) {
                            customServerExpanded = true
                        }
                    }
                } else {
                    roomCode = raw.take(128)
                }
            },
            label = { Text(stringResource(Res.string.ui_jam_room_code)) },
            placeholder = { Text(stringResource(Res.string.ui_jam_room_code_hint), color = JamTextMuted) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next
            ),
            colors = fieldColors,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
        )
        if (roomCode.isBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(JamCardBg)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.ui_jam_join_helper),
                    color = JamTextMuted,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.ui_jam_switch_to_start),
                    color = JamLiveGreen,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { joinTab = false }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    TextField(
        value = displayName,
        onValueChange = { displayName = it.take(32) },
        label = { Text(stringResource(Res.string.ui_jam_your_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Next
        ),
        colors = fieldColors,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
    )

    Spacer(Modifier.height(12.dp))

    // Server URL section: compact "Using default server" pill with Change link, or typo-proof URI input + Test
    if (usingDefaultServer) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
                .clip(RoundedCornerShape(14.dp))
                .background(JamCardBg)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(JamLiveGreen)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.ui_jam_using_default_server),
                    color = JamTextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (model.jamServerHost.isNotBlank()) {
                    Text(
                        text = model.jamServerHost,
                        color = JamTextMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = stringResource(Res.string.ui_jam_change_server),
                color = JamLiveGreen,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { customServerExpanded = true }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TextField(
                    value = serverUrl,
                    onValueChange = { raw ->
                        actions.clearJamHealthCheck()
                        val split = splitPastedInvite(raw)
                        if (split != null) {
                            roomCode = split.first
                            joinTab = true
                            serverUrl = split.second ?: raw.take(512)
                        } else {
                            serverUrl = raw.take(512)
                        }
                    },
                    label = { Text(stringResource(Res.string.ui_jam_server_url)) },
                    placeholder = { Text(stringResource(Res.string.ui_jam_server_hint), color = JamTextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (serverUrl.isNotBlank()) actions.testJamServer(serverUrl)
                        }
                    ),
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
                        .onFocusChanged { focus ->
                            if (focus.isFocused) {
                                serverFieldWasFocused = true
                            } else if (serverFieldWasFocused) {
                                serverFieldWasFocused = false
                                blurCheckTrigger++
                            }
                        }
                )
                val testInteraction = remember { MutableInteractionSource() }
                val testing = model.jamHealthStatus == PlayModeJamHealthStatus.CHECKING
                val testButtonDesc = stringResource(
                    if (testing) Res.string.ui_jam_testing_server else Res.string.ui_jam_test_server
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(54.dp)
                        .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
                        .pressScale(testInteraction, pressedScale = 0.95f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(JamCardElevated)
                        .semantics { contentDescription = testButtonDesc }
                        .clickable(
                            interactionSource = testInteraction,
                            indication = LocalIndication.current,
                            enabled = !testing && serverUrl.isNotBlank(),
                            onClickLabel = testButtonDesc,
                            onClick = { actions.testJamServer(serverUrl) }
                        )
                        .padding(horizontal = 14.dp)
                ) {
                    if (testing) {
                        CircularProgressIndicator(
                            color = JamLiveGreen,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = stringResource(Res.string.ui_jam_test_server),
                            color = if (serverUrl.isNotBlank()) JamTextPrimary else JamTextMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (model.jamDefaultServerUrl.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(Res.string.ui_jam_use_default_server),
                        color = JamLiveGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                serverUrl = model.jamDefaultServerUrl
                                customServerExpanded = false
                                actions.clearJamHealthCheck()
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Reachability test result pill
            if (model.jamHealthStatus != PlayModeJamHealthStatus.IDLE && !model.jamHealthMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                val isOk = model.jamHealthStatus == PlayModeJamHealthStatus.REACHABLE
                val isChecking = model.jamHealthStatus == PlayModeJamHealthStatus.CHECKING
                val pillBg = when {
                    isOk -> Color(0xFF132E1D)
                    isChecking -> JamCardBg
                    else -> JamErrorBg
                }
                val pillTextColor = when {
                    isOk -> JamLiveGreen
                    isChecking -> JamTextMuted
                    else -> JamErrorText
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(pillBg)
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            color = JamTextMuted,
                            strokeWidth = 1.8.dp,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Icon(
                            if (isOk) UiIcons.Check else PlayModeIcons.Close,
                            contentDescription = null,
                            tint = pillTextColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = model.jamHealthMessage.orEmpty(),
                        color = pillTextColor,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    // Optional friends-only room password field
    val passwordError = model.jamErrorCode == "password_required" || model.jamErrorCode == "wrong_password"
    TextField(
        value = password,
        onValueChange = { password = it.take(64) },
        label = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    PlayModeIcons.Lock,
                    contentDescription = null,
                    tint = if (passwordError) JamReconnectAmber else JamTextMuted,
                    modifier = Modifier.size(13.dp)
                )
                Text(stringResource(Res.string.ui_jam_password_optional))
            }
        },
        placeholder = { Text(stringResource(Res.string.ui_jam_password_hint), color = JamTextMuted) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done
        ),
        colors = fieldColors.copy(
            unfocusedContainerColor = if (passwordError) Color(0xFF2D2212) else JamFieldBg
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
    )

    if (!joinTab) {
        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
                .clip(RoundedCornerShape(14.dp))
                .background(JamCardBg)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = stringResource(Res.string.ui_jam_allow_guest_control),
                color = JamTextPrimary,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = guestsCanControl,
                onCheckedChange = { guestsCanControl = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = JamLiveGreen
                )
            )
        }
    }

    // Specific error surface (room_full, room_not_found, password_required, protocol_mismatch, DNS/TLS/timeout)
    if (!model.jamError.isNullOrBlank()) {
        Spacer(Modifier.height(14.dp))
        JamErrorCard(
            message = model.jamError.orEmpty(),
            errorCode = model.jamErrorCode
        )
    }

    Spacer(Modifier.height(20.dp))

    if (model.jamConnecting) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = {},
                enabled = false,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = JamLiveGreen.copy(alpha = 0.72f),
                    disabledContentColor = Color.Black
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                CircularProgressIndicator(
                    color = Color.Black,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(Res.string.ui_jam_connecting),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            val cancelInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(50.dp)
                    .shadow(6.dp, CircleShape, clip = false)
                    .pressScale(cancelInteraction, pressedScale = 0.95f)
                    .clip(CircleShape)
                    .background(JamCardElevated)
                    .clickable(
                        interactionSource = cancelInteraction,
                        indication = LocalIndication.current,
                        onClick = actions::cancelJamConnect
                    )
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    text = stringResource(Res.string.ui_jam_cancel),
                    color = JamTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp
                )
            }
        }
    } else {
        Button(
            onClick = {
                if (joinTab) {
                    actions.joinJam(effectiveServerUrl, roomCode, displayName, password)
                } else {
                    actions.startJam(effectiveServerUrl, displayName, guestsCanControl, password)
                }
            },
            enabled = !joinTab || roomCode.isNotBlank(),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = JamLiveGreen,
                contentColor = Color.Black,
                disabledContainerColor = JamCardElevated,
                disabledContentColor = JamTextMuted
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .shadow(8.dp, CircleShape, clip = false)
        ) {
            Text(
                text = stringResource(
                    if (joinTab) Res.string.ui_jam_join_button else Res.string.ui_jam_start_button
                ),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActiveJamContent(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color
) {
    // Hosts see the QR code immediately after Start succeeds so friends can scan across the room
    var showQr by rememberSaveable(model.jamRoomCode) { mutableStateOf(model.jamIsHost) }
    var showSyncDetails by remember { mutableStateOf(false) }

    // Live status line: "Live · jam.mydomain.com" or "Reconnecting in 4s…" + Retry
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (model.jamReconnecting) JamReconnectAmber else JamLiveGreen)
        )
        Column(Modifier.weight(1f)) {
            val statusTitle = when {
                model.jamReconnecting && model.jamReconnectCountdownSec > 0 ->
                    stringResource(Res.string.ui_jam_reconnecting_in, model.jamReconnectCountdownSec)
                model.jamReconnecting ->
                    stringResource(Res.string.ui_jam_reconnecting)
                model.jamServerHost.isNotBlank() ->
                    stringResource(Res.string.ui_jam_live_on, model.jamServerHost)
                else ->
                    stringResource(Res.string.ui_live_jam)
            }
            Text(
                text = statusTitle,
                color = JamTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val statusSubtitle = if (model.jamReconnecting && model.jamReconnectAttempt > 0) {
                "${model.jamReconnectAttempt}/${model.jamMaxReconnectAttempts}" +
                    if (model.jamServerHost.isNotBlank()) " · ${model.jamServerHost}" else ""
            } else {
                stringResource(
                    if (model.jamGuestsCanControl) {
                        Res.string.ui_jam_guests_can_control_label
                    } else {
                        Res.string.ui_jam_guests_view_only
                    }
                )
            }
            Text(
                text = statusSubtitle,
                color = JamTextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (model.jamReconnecting) {
            val retryInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .shadow(6.dp, CircleShape, clip = false)
                    .pressScale(retryInteraction, pressedScale = 0.94f)
                    .clip(CircleShape)
                    .background(JamReconnectAmber)
                    .clickable(
                        interactionSource = retryInteraction,
                        indication = LocalIndication.current,
                        onClick = actions::retryJamReconnect
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = stringResource(Res.string.ui_jam_retry),
                    color = Color.Black,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else if (model.jamSyncRttMs >= 0L) {
            val halfRtt = (model.jamSyncRttMs / 2L).coerceAtLeast(1L)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .shadow(4.dp, CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(Color(0xFF143822))
                    .combinedClickable(
                        onClick = { showSyncDetails = true },
                        onLongClick = { showSyncDetails = true }
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(JamLiveGreen)
                )
                Text(
                    text = stringResource(Res.string.ui_jam_synced_badge, halfRtt),
                    color = JamLiveGreen,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (!model.jamError.isNullOrBlank()) {
        Spacer(Modifier.height(12.dp))
        JamErrorCard(message = model.jamError.orEmpty(), errorCode = model.jamErrorCode)
    }

    Spacer(Modifier.height(16.dp))

    // Hero Room Code + Copy + Share + Scannable QR card
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(20.dp), clip = false)
            .clip(RoundedCornerShape(20.dp))
            .background(JamCardBg)
            .padding(20.dp)
    ) {
        if (model.jamPasswordProtected) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(JamCardElevated)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(
                    PlayModeIcons.Lock,
                    contentDescription = null,
                    tint = JamLiveGreen,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = stringResource(Res.string.ui_jam_password_protected),
                    color = JamTextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        Text(
            text = model.jamRoomCode,
            color = JamTextPrimary,
            fontSize = 36.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 6.sp,
            textAlign = TextAlign.Center
        )

        if (model.jamInviteLink.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = model.jamInviteLink,
                color = JamTextMuted,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        AnimatedVisibility(visible = showQr) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 18.dp, bottom = 4.dp)
            ) {
                JamQrCodeCard(
                    content = model.jamInviteLink.ifBlank { model.jamRoomCode },
                    size = 180.dp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(Res.string.ui_jam_qr_caption),
                    color = JamTextMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val copyInteraction = remember { MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .shadow(4.dp, CircleShape, clip = false)
                    .pressScale(copyInteraction, pressedScale = 0.95f)
                    .clip(CircleShape)
                    .background(JamCardElevated)
                    .clickable(
                        interactionSource = copyInteraction,
                        indication = LocalIndication.current,
                        onClickLabel = stringResource(Res.string.ui_jam_copy_code),
                        onClick = actions::copyJamCode
                    )
                    .padding(horizontal = 12.dp)
            ) {
                Icon(
                    PlayModeIcons.Copy,
                    contentDescription = null,
                    tint = JamTextPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(Res.string.ui_jam_copy_code),
                    color = JamTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            val qrInteraction = remember { MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .shadow(4.dp, CircleShape, clip = false)
                    .pressScale(qrInteraction, pressedScale = 0.95f)
                    .clip(CircleShape)
                    .background(JamCardElevated)
                    .clickable(
                        interactionSource = qrInteraction,
                        indication = LocalIndication.current,
                        onClick = { showQr = !showQr }
                    )
                    .padding(horizontal = 12.dp)
            ) {
                Icon(
                    PlayModeIcons.QrCode,
                    contentDescription = null,
                    tint = if (showQr) JamLiveGreen else JamTextPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(if (showQr) Res.string.ui_jam_hide_qr else Res.string.ui_jam_show_qr),
                    color = if (showQr) JamLiveGreen else JamTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Button(
            onClick = actions::shareJamInvite,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = JamLiveGreen,
                contentColor = Color.Black
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .shadow(6.dp, CircleShape, clip = false)
        ) {
            Icon(
                UiIcons.Share,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(Res.string.ui_jam_share_invite),
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp
            )
        }
    }

    Spacer(Modifier.height(22.dp))

    // Presence: "3 listening" + colored initials avatars + host Kick control
    val listenerCount = model.jamParticipants.size.coerceAtLeast(1)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(Res.string.ui_jam_listening_count, listenerCount).uppercase(),
            color = JamTextMuted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.weight(1f)
        )
        // Compact overlapping avatar stack summary
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            model.jamParticipants.take(5).forEach { member ->
                val avatarColor = avatarColorFor(member.name, member.isHost)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .shadow(2.dp, CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(avatarColor)
                ) {
                    Text(
                        text = initialsFor(member.name),
                        color = Color.Black,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        model.jamParticipants.forEach { member ->
            val avatarColor = avatarColorFor(member.name, member.isHost)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
                    .clip(RoundedCornerShape(14.dp))
                    .background(JamCardBg)
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(avatarColor.copy(alpha = 0.22f))
                ) {
                    Text(
                        text = initialsFor(member.name),
                        color = avatarColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = member.name,
                    color = JamTextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (member.isSelf) {
                    JamBadge(
                        text = stringResource(Res.string.ui_jam_you_badge),
                        color = JamTextMuted
                    )
                    Spacer(Modifier.width(6.dp))
                }
                if (member.isHost) {
                    JamBadge(
                        text = stringResource(Res.string.ui_jam_host_badge),
                        color = JamLiveGreen
                    )
                } else if (model.jamIsHost && !member.isSelf) {
                    val kickInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .pressScale(kickInteraction, pressedScale = 0.94f)
                            .clip(CircleShape)
                            .background(JamErrorBg)
                            .clickable(
                                interactionSource = kickInteraction,
                                indication = LocalIndication.current,
                                onClickLabel = stringResource(Res.string.ui_jam_kick),
                                onClick = { actions.kickJamParticipant(member.id) }
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.ui_jam_kick),
                            color = JamErrorText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    // Host-only permission switch
    if (model.jamIsHost) {
        Spacer(Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
                .clip(RoundedCornerShape(14.dp))
                .background(JamCardBg)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = stringResource(Res.string.ui_jam_allow_guest_control),
                color = JamTextPrimary,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = model.jamGuestsCanControl,
                onCheckedChange = actions::setJamGuestsCanControl,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = JamLiveGreen
                )
            )
        }
    }

    // Shared Queue with provenance ("Added by ...") + host/guest reorder & remove controls
    if (model.queue.isNotEmpty()) {
        Spacer(Modifier.height(22.dp))
        Text(
            text = "${stringResource(Res.string.ui_jam_queue_section).uppercase()} · ${model.queue.size}",
            color = JamTextMuted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        )
        Spacer(Modifier.height(10.dp))
        val canManageQueue = model.jamIsHost || model.jamGuestsCanControl
        val moveUpDesc = stringResource(Res.string.ui_jam_move_up)
        val moveDownDesc = stringResource(Res.string.ui_jam_move_down)
        val removeDesc = stringResource(Res.string.ui_remove_from_queue)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            model.queue.forEachIndexed { index, item ->
                val isCurrent = index == model.queueIndex
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isCurrent) JamCardElevated else JamCardBg)
                        .clickable(enabled = canManageQueue && !isCurrent) {
                            actions.selectQueueItem(index)
                        }
                        .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF2B2B33))
                    ) {
                        if (!item.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            color = if (isCurrent) JamLiveGreen else JamTextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.uploader.isNotBlank()) {
                            Text(
                                text = item.uploader,
                                color = JamTextMuted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!item.addedBy.isNullOrBlank()) {
                            Text(
                                text = stringResource(Res.string.ui_jam_added_by, item.addedBy),
                                color = JamLiveGreen.copy(alpha = 0.82f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (canManageQueue && model.queue.size > 1) {
                        if (index > 0) {
                            JamMiniIconButton(
                                icon = PlayModeIcons.ArrowUp,
                                description = moveUpDesc,
                                onClick = { actions.reorderQueueItem(index, index - 1) }
                            )
                        }
                        if (index < model.queue.lastIndex) {
                            JamMiniIconButton(
                                icon = PlayModeIcons.ArrowDown,
                                description = moveDownDesc,
                                onClick = { actions.reorderQueueItem(index, index + 1) }
                            )
                        }
                        if (!isCurrent) {
                            JamMiniIconButton(
                                icon = UiIcons.Remove,
                                description = removeDesc,
                                onClick = { actions.removeQueueItem(index) }
                            )
                        }
                    }
                }
            }
        }
    }

    HorizontalDivider(
        color = JamDividerColor,
        thickness = 0.75.dp,
        modifier = Modifier.padding(vertical = 20.dp)
    )

    // Leave / End button
    val leaveInteraction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, CircleShape, clip = false)
            .pressScale(leaveInteraction, pressedScale = 0.96f)
            .clip(CircleShape)
            .background(JamErrorBg)
            .clickable(
                interactionSource = leaveInteraction,
                indication = LocalIndication.current,
                onClick = {
                    if (model.jamIsHost) actions.endJam() else actions.leaveJam()
                }
            )
            .padding(vertical = 14.dp)
    ) {
        Text(
            text = stringResource(if (model.jamIsHost) Res.string.ui_jam_end else Res.string.ui_jam_leave),
            color = JamErrorText,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }

    if (showSyncDetails) {
        JamSyncDetailsDialog(
            model = model,
            onDismiss = { showSyncDetails = false }
        )
    }
}

@Composable
private fun JamSyncDetailsDialog(
    model: PlayModeUiModel,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(18.dp, RoundedCornerShape(22.dp), clip = false)
                .clip(RoundedCornerShape(22.dp))
                .background(JamCardElevated)
                .padding(22.dp)
        ) {
            Text(
                text = stringResource(Res.string.ui_jam_sync_details_title),
                color = JamTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(14.dp))
            val halfRtt = (model.jamSyncRttMs / 2L).coerceAtLeast(1L)
            SyncMetricRow(label = "Accuracy", value = "±$halfRtt ms")
            SyncMetricRow(label = "Round-trip (RTT)", value = "${model.jamSyncRttMs} ms")
            val sign = if (model.jamSyncOffsetMs >= 0) "+" else ""
            SyncMetricRow(label = "Clock offset", value = "$sign${model.jamSyncOffsetMs} ms")
            if (model.jamServerHost.isNotBlank()) {
                SyncMetricRow(label = "Server", value = model.jamServerHost)
            }
            val protoText = buildString {
                append("v${model.jamProtocolVersion}")
                if (model.jamServerVersion.isNotBlank()) {
                    append(" · ${model.jamServerVersion}")
                }
            }
            SyncMetricRow(label = "Protocol", value = protoText)
            SyncMetricRow(label = "Drift correction", value = "±2% nudge (100–400 ms) · seek (>400 ms)")
            Spacer(Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(Res.string.ui_close),
                        color = JamLiveGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncMetricRow(label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = JamTextMuted,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = JamTextPrimary,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun JamErrorCard(
    message: String,
    errorCode: String?
) {
    val badgeLabel = when (errorCode) {
        "room_full" -> "ROOM FULL"
        "room_not_found" -> "ROOM NOT FOUND"
        "password_required", "wrong_password" -> "PASSWORD REQUIRED"
        "protocol_mismatch" -> "UPDATE NEEDED"
        "rate_limited" -> "RATE LIMITED"
        "cleartext_blocked" -> "HTTPS REQUIRED"
        "kicked" -> "REMOVED"
        else -> null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(14.dp), clip = false)
            .clip(RoundedCornerShape(14.dp))
            .background(JamErrorBg)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (badgeLabel != null) {
            Text(
                text = badgeLabel,
                color = JamErrorText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
            Spacer(Modifier.height(4.dp))
        }
        Text(
            text = message,
            color = JamErrorText,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
    }
}

@Composable
private fun JamMiniIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(32.dp)
            .pressScale(interaction, pressedScale = 0.9f)
            .clip(CircleShape)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = description,
                onClick = onClick
            )
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = JamTextMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun JamModeTab(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(CircleShape)
            .background(if (selected) accent else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = if (selected) PlayModeInk else JamTextPrimary.copy(alpha = 0.8f),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun JamBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun JamMiniNowPlayingBar(
    model: PlayModeUiModel,
    onOpenPlayer: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val playDesc = stringResource(if (model.playing) Res.string.ui_pause else Res.string.ui_play)
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .shadow(12.dp, shape, clip = false)
            .clip(shape)
            .background(JamMiniBarBg)
            .clickable(
                interactionSource = barInteraction,
                indication = LocalIndication.current,
                onClick = onOpenPlayer
            )
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF282828))
        ) {
            if (!model.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = model.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = model.title,
                color = JamTextPrimary,
                fontSize = 13.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (model.uploader.isNotBlank()) {
                Text(
                    text = model.uploader,
                    color = JamTextMuted,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(42.dp)
                .pressScale(playInteraction, pressedScale = 0.9f)
                .clip(CircleShape)
                .semantics { contentDescription = playDesc }
                .clickable(
                    interactionSource = playInteraction,
                    indication = LocalIndication.current,
                    onClickLabel = playDesc,
                    onClick = onPlayPause
                )
        ) {
            Icon(
                if (model.playing) PlayModeIcons.Pause else PlayModeIcons.Play,
                contentDescription = null,
                tint = JamTextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Splits a pasted `https://host/join/CODE` or `cleanpipe://jam?...` string into (roomCode, serverUrl?). */
private fun splitPastedInvite(input: String): Pair<String, String?>? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    val httpMatch = InlineJoinPathRegex.matchEntire(trimmed)
    if (httpMatch != null) {
        val base = httpMatch.groupValues[1].trimEnd('/')
        val code = httpMatch.groupValues[2].uppercase()
        return code to base
    }
    if (trimmed.startsWith("cleanpipe://jam", ignoreCase = true)) {
        val code = InlineDeepLinkCodeRegex.find(trimmed)?.groupValues?.get(1)?.uppercase() ?: return null
        val encodedServer = InlineDeepLinkServerRegex.find(trimmed)?.groupValues?.get(1)
        val server = encodedServer?.let { decodeSimpleUrlComponent(it) }?.takeIf { it.isNotBlank() }
        return code to server
    }
    return null
}

private fun decodeSimpleUrlComponent(value: String): String {
    val out = StringBuilder(value.length)
    var i = 0
    while (i < value.length) {
        val c = value[i]
        if (c == '%' && i + 2 < value.length) {
            val hex = value.substring(i + 1, i + 3).toIntOrNull(16)
            if (hex != null) {
                out.append(hex.toChar())
                i += 3
                continue
            }
        }
        out.append(if (c == '+') ' ' else c)
        i++
    }
    return out.toString()
}

private fun initialsFor(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}

private fun avatarColorFor(name: String, isHost: Boolean): Color {
    if (isHost) return JamLiveGreen
    var hash = 0
    for (ch in name) {
        hash = 31 * hash + ch.code
    }
    val idx = ((hash % AvatarPalette.size) + AvatarPalette.size) % AvatarPalette.size
    return AvatarPalette[idx]
}
