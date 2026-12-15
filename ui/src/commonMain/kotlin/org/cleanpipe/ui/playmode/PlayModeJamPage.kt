package org.cleanpipe.ui.playmode

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_back
import org.cleanpipe.ui.resources.ui_jam_allow_guest_control
import org.cleanpipe.ui.resources.ui_jam_connecting
import org.cleanpipe.ui.resources.ui_jam_copy_code
import org.cleanpipe.ui.resources.ui_jam_end
import org.cleanpipe.ui.resources.ui_jam_guests_can_control_label
import org.cleanpipe.ui.resources.ui_jam_guests_view_only
import org.cleanpipe.ui.resources.ui_jam_host_badge
import org.cleanpipe.ui.resources.ui_jam_join_button
import org.cleanpipe.ui.resources.ui_jam_join_tab
import org.cleanpipe.ui.resources.ui_jam_leave
import org.cleanpipe.ui.resources.ui_jam_listening_together
import org.cleanpipe.ui.resources.ui_jam_reconnecting
import org.cleanpipe.ui.resources.ui_jam_room_code
import org.cleanpipe.ui.resources.ui_jam_room_code_hint
import org.cleanpipe.ui.resources.ui_jam_server_hint
import org.cleanpipe.ui.resources.ui_jam_server_url
import org.cleanpipe.ui.resources.ui_jam_share_invite
import org.cleanpipe.ui.resources.ui_jam_start_button
import org.cleanpipe.ui.resources.ui_jam_start_tab
import org.cleanpipe.ui.resources.ui_jam_subtitle
import org.cleanpipe.ui.resources.ui_jam_you_badge
import org.cleanpipe.ui.resources.ui_jam_your_name
import org.cleanpipe.ui.resources.ui_live_jam
import org.cleanpipe.ui.resources.ui_pause
import org.cleanpipe.ui.resources.ui_play
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.stringResource

private val JamBg = Color(0xFF121212)
private val JamHeroIdle = Color(0xFF282019)
private val JamHeroLive = Color(0xFF0E3B23)
private val JamHeroReconnecting = Color(0xFF3A280E)
private val JamTextPrimary = Color(0xFFFFFFFF)
private val JamTextMuted = Color(0xFFB3B3B3)
private val JamCardBg = Color(0x14FFFFFF)
private val JamBorderHairline = Color(0x22FFFFFF)
private val JamBorderSubtle = Color(0x36FFFFFF)
private val JamLiveGreen = Color(0xFF1ED760)
private val JamReconnectAmber = Color(0xFFF59E0B)
private val JamErrorBg = Color(0x29EF4444)
private val JamErrorText = Color(0xFFFCA5A5)
private val JamMiniBarBg = Color(0xF51F1F1F)

/**
 * Standalone full-screen Live Jam page hosted in its own Activity (`PlayModeJamActivity`).
 *
 * Keeps Live Jam completely out of the Now Playing player screen while providing a dedicated,
 * mobile-friendly view to start or join a synchronized listening room, copy/share the room invite,
 * manage guest playback controls, and see everyone listening together.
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
                if (model.jamActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.28f))
                            .border(0.75.dp, JamBorderHairline, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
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
                    .padding(top = 8.dp, bottom = if (model.hasTrack) 96.dp else 28.dp)
            ) {
                if (model.jamActive) {
                    ActiveJamContent(model = model, actions = actions, accent = accent)
                } else {
                    SetupJamContent(model = model, actions = actions, accent = accent)
                }
            }
        }

        // Persistent bottom mini-player bar returning to Play Mode
        if (model.hasTrack) {
            JamMiniNowPlayingBar(
                model = model,
                onOpenPlayer = actions::close,
                onPlayPause = actions::playPause,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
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
    var joinTab by rememberSaveable { mutableStateOf(model.jamPrefillCode.isNotBlank()) }
    var serverUrl by rememberSaveable {
        mutableStateOf(model.jamPrefillServer.ifBlank { model.jamServerUrl })
    }
    var displayName by rememberSaveable { mutableStateOf(model.jamDisplayName) }
    var roomCode by rememberSaveable { mutableStateOf(model.jamPrefillCode) }
    var guestsCanControl by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(model.jamPrefillCode, model.jamPrefillServer) {
        if (model.jamPrefillCode.isNotBlank()) {
            roomCode = model.jamPrefillCode
            joinTab = true
        }
        if (model.jamPrefillServer.isNotBlank()) {
            serverUrl = model.jamPrefillServer
        }
    }
    LaunchedEffect(model.jamServerUrl, model.jamDisplayName) {
        if (serverUrl.isBlank() && model.jamServerUrl.isNotBlank()) {
            serverUrl = model.jamServerUrl
        }
        if (displayName.isBlank() && model.jamDisplayName.isNotBlank()) {
            displayName = model.jamDisplayName
        }
    }

    // Hero block
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 18.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(JamLiveGreen.copy(alpha = 0.16f))
                .border(0.75.dp, JamLiveGreen.copy(alpha = 0.45f), CircleShape)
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

    // Start / Join segmented toggle
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(JamCardBg)
            .border(0.75.dp, JamBorderHairline, CircleShape)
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

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = JamTextPrimary,
        unfocusedTextColor = JamTextPrimary,
        focusedBorderColor = accent.copy(alpha = 0.8f),
        unfocusedBorderColor = JamBorderSubtle,
        focusedLabelColor = accent,
        unfocusedLabelColor = JamTextMuted,
        cursorColor = accent
    )

    if (joinTab) {
        OutlinedTextField(
            value = roomCode,
            onValueChange = { roomCode = it },
            label = { Text(stringResource(Res.string.ui_jam_room_code)) },
            placeholder = { Text(stringResource(Res.string.ui_jam_room_code_hint), color = JamTextMuted) },
            singleLine = true,
            colors = fieldColors,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
    }

    OutlinedTextField(
        value = displayName,
        onValueChange = { displayName = it.take(32) },
        label = { Text(stringResource(Res.string.ui_jam_your_name)) },
        singleLine = true,
        colors = fieldColors,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(Modifier.height(12.dp))

    OutlinedTextField(
        value = serverUrl,
        onValueChange = { serverUrl = it },
        label = { Text(stringResource(Res.string.ui_jam_server_url)) },
        placeholder = { Text(stringResource(Res.string.ui_jam_server_hint), color = JamTextMuted) },
        singleLine = true,
        colors = fieldColors,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    )

    if (!joinTab) {
        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(JamCardBg)
                .border(0.75.dp, JamBorderHairline, RoundedCornerShape(12.dp))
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

    if (!model.jamError.isNullOrBlank()) {
        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(JamErrorBg)
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Text(
                text = model.jamError.orEmpty(),
                color = JamErrorText,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }

    Spacer(Modifier.height(20.dp))

    Button(
        onClick = {
            if (joinTab) {
                actions.joinJam(serverUrl, roomCode, displayName)
            } else {
                actions.startJam(serverUrl, displayName, guestsCanControl)
            }
        },
        enabled = !model.jamConnecting && (!joinTab || roomCode.isNotBlank()),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = JamLiveGreen,
            contentColor = Color.Black
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        if (model.jamConnecting) {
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
        } else {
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

@Composable
private fun ActiveJamContent(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color
) {
    // Live room status row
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
        Text(
            text = stringResource(
                if (model.jamReconnecting) Res.string.ui_jam_reconnecting else Res.string.ui_live_jam
            ),
            color = JamTextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(
                if (model.jamGuestsCanControl) {
                    Res.string.ui_jam_guests_can_control_label
                } else {
                    Res.string.ui_jam_guests_view_only
                }
            ),
            color = JamTextMuted,
            fontSize = 12.sp
        )
    }

    Spacer(Modifier.height(16.dp))

    // Prominent Room Code & Share Invite card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(JamCardBg)
            .border(0.75.dp, JamBorderSubtle, RoundedCornerShape(16.dp))
            .padding(18.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = model.jamRoomCode,
                    color = JamTextPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 4.sp
                )
                if (model.jamServerUrl.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = model.jamServerUrl,
                        color = JamTextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val copyInteraction = remember { MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .pressScale(copyInteraction, pressedScale = 0.94f)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
                    .border(0.75.dp, JamBorderSubtle, CircleShape)
                    .clickable(
                        interactionSource = copyInteraction,
                        indication = LocalIndication.current,
                        onClickLabel = stringResource(Res.string.ui_jam_copy_code),
                        onClick = actions::copyJamCode
                    )
                    .padding(horizontal = 13.dp, vertical = 8.dp)
            ) {
                Icon(
                    PlayModeIcons.Copy,
                    contentDescription = null,
                    tint = JamTextPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(Res.string.ui_jam_copy_code),
                    color = JamTextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(14.dp))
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

    // Listening together participant list
    Text(
        text = "${stringResource(Res.string.ui_jam_listening_together).uppercase()} · ${model.jamParticipants.size}",
        color = JamTextMuted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp
    )
    Spacer(Modifier.height(10.dp))
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        model.jamParticipants.forEach { member ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(JamCardBg)
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (member.isHost) JamLiveGreen.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.1f)
                        )
                ) {
                    Text(
                        text = member.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        color = if (member.isHost) JamLiveGreen else JamTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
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
                .clip(RoundedCornerShape(12.dp))
                .background(JamCardBg)
                .border(0.75.dp, JamBorderHairline, RoundedCornerShape(12.dp))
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

    HorizontalDivider(
        color = JamBorderHairline,
        thickness = 0.75.dp,
        modifier = Modifier.padding(vertical = 20.dp)
    )

    // Leave / End button
    val leaveInteraction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(leaveInteraction, pressedScale = 0.96f)
            .clip(CircleShape)
            .background(JamErrorBg)
            .border(0.75.dp, JamErrorText.copy(alpha = 0.38f), CircleShape)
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
            .background(color.copy(alpha = 0.16f))
            .border(0.6.dp, color.copy(alpha = 0.45f), CircleShape)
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
    val shape = RoundedCornerShape(10.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(JamMiniBarBg)
            .border(0.75.dp, JamBorderHairline, shape)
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
                .clip(RoundedCornerShape(4.dp))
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
