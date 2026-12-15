package org.cleanpipe.ui.playmode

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.components.pressScale
import org.cleanpipe.ui.resources.Res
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
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.stringResource

private val JamSheetBg = Color(0xFF141210)
private val JamSheetHandle = Color(0xFF5D564F)
private val JamTextPrimary = Color(0xFFF6F3EE)
private val JamTextMuted = Color(0xFFA39B92)
private val JamCardBg = Color(0x12FFFFFF)
private val JamBorderHairline = Color(0x1FFFFFFF)
private val JamBorderSubtle = Color(0x33FFFFFF)
private val JamLiveGreen = Color(0xFF22C55E)
private val JamErrorBg = Color(0x29EF4444)
private val JamErrorText = Color(0xFFFCA5A5)

/**
 * Spotify-inspired Play Mode Live Jam modal bottom sheet.
 *
 * When idle, lets the user start a new Jam room or join via 6-character code / invite link over
 * their configured Jam server. When connected, displays the live room code, Share Invite & Copy
 * Code actions, real-time participant list, host playback-control permission toggle, and
 * Leave / End controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayModeJamSheet(
    model: PlayModeUiModel,
    actions: PlayModeActions,
    accent: Color,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = JamSheetBg,
        contentColor = JamTextPrimary,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(JamSheetHandle)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
        ) {
            if (model.jamActive) {
                ActiveJamContent(model = model, actions = actions, accent = accent)
            } else {
                SetupJamContent(model = model, actions = actions, accent = accent)
            }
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

    // Header
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f))
                .border(0.75.dp, accent.copy(alpha = 0.45f), CircleShape)
        ) {
            Icon(
                PlayModeIcons.Jam,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.ui_live_jam),
                color = JamTextPrimary,
                fontSize = 18.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(Res.string.ui_jam_subtitle),
                color = JamTextMuted,
                fontSize = 12.5.sp,
                lineHeight = 16.sp
            )
        }
    }

    Spacer(Modifier.height(16.dp))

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

    Spacer(Modifier.height(14.dp))

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = JamTextPrimary,
        unfocusedTextColor = JamTextPrimary,
        focusedBorderColor = accent.copy(alpha = 0.7f),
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
        Spacer(Modifier.height(10.dp))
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

    Spacer(Modifier.height(10.dp))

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
        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(JamCardBg)
                .border(0.75.dp, JamBorderHairline, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(Res.string.ui_jam_allow_guest_control),
                color = JamTextPrimary,
                fontSize = 13.5.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = guestsCanControl,
                onCheckedChange = { guestsCanControl = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PlayModeInk,
                    checkedTrackColor = accent
                )
            )
        }
    }

    if (!model.jamError.isNullOrBlank()) {
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(JamErrorBg)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = model.jamError.orEmpty(),
                color = JamErrorText,
                fontSize = 12.5.sp,
                lineHeight = 17.sp
            )
        }
    }

    Spacer(Modifier.height(16.dp))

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
            containerColor = accent,
            contentColor = PlayModeInk
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        if (model.jamConnecting) {
            CircularProgressIndicator(
                color = PlayModeInk,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(Res.string.ui_jam_connecting),
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp
            )
        } else {
            Text(
                text = stringResource(
                    if (joinTab) Res.string.ui_jam_join_button else Res.string.ui_jam_start_button
                ),
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp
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
    // Live room header + room code card
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (model.jamReconnecting) Color(0xFFF59E0B) else JamLiveGreen)
        )
        Text(
            text = stringResource(
                if (model.jamReconnecting) Res.string.ui_jam_reconnecting else Res.string.ui_live_jam
            ),
            color = JamTextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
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
            fontSize = 11.5.sp
        )
    }

    Spacer(Modifier.height(14.dp))

    // Prominent Room Code & Share Invite card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(JamCardBg)
            .border(0.75.dp, JamBorderSubtle, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = model.jamRoomCode,
                    color = JamTextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 3.sp
                )
                if (model.jamServerUrl.isNotBlank()) {
                    Text(
                        text = model.jamServerUrl,
                        color = JamTextMuted,
                        fontSize = 11.5.sp,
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
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.75.dp, JamBorderSubtle, CircleShape)
                    .clickable(
                        interactionSource = copyInteraction,
                        indication = LocalIndication.current,
                        onClickLabel = stringResource(Res.string.ui_jam_copy_code),
                        onClick = actions::copyJamCode
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp)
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
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = actions::shareJamInvite,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = PlayModeInk
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
        ) {
            Icon(
                UiIcons.Share,
                contentDescription = null,
                tint = PlayModeInk,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(Res.string.ui_jam_share_invite),
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
        }
    }

    Spacer(Modifier.height(16.dp))

    // Listening together participant list
    Text(
        text = "${stringResource(Res.string.ui_jam_listening_together).uppercase()} · ${model.jamParticipants.size}",
        color = JamTextMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp
    )
    Spacer(Modifier.height(8.dp))
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        model.jamParticipants.forEach { member ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(JamCardBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            if (member.isHost) accent.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.1f)
                        )
                ) {
                    Text(
                        text = member.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        color = if (member.isHost) accent else JamTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = member.name,
                    color = JamTextPrimary,
                    fontSize = 14.sp,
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
                        color = accent
                    )
                }
            }
        }
    }

    // Host-only permission switch
    if (model.jamIsHost) {
        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(JamCardBg)
                .border(0.75.dp, JamBorderHairline, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(Res.string.ui_jam_allow_guest_control),
                color = JamTextPrimary,
                fontSize = 13.5.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = model.jamGuestsCanControl,
                onCheckedChange = actions::setJamGuestsCanControl,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PlayModeInk,
                    checkedTrackColor = accent
                )
            )
        }
    }

    HorizontalDivider(
        color = JamBorderHairline,
        thickness = 0.75.dp,
        modifier = Modifier.padding(vertical = 16.dp)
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
            .border(0.75.dp, JamErrorText.copy(alpha = 0.35f), CircleShape)
            .clickable(
                interactionSource = leaveInteraction,
                indication = LocalIndication.current,
                onClick = {
                    if (model.jamIsHost) actions.endJam() else actions.leaveJam()
                }
            )
            .padding(vertical = 13.dp)
    ) {
        Text(
            text = stringResource(if (model.jamIsHost) Res.string.ui_jam_end else Res.string.ui_jam_leave),
            color = JamErrorText,
            fontSize = 14.sp,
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
            .padding(vertical = 9.dp)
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
