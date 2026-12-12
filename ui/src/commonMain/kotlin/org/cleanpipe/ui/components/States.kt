package org.cleanpipe.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.theme.LibronFontFamily
import org.cleanpipe.ui.theme.LocalUiColors

/**
 * A whole-page message: a large icon in a soft circle, a title, a line of explanation, then a main
 * button and an optional quieter link under it.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    primaryLabel: String? = null,
    onPrimary: () -> Unit = {},
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {}
) {
    val colors = LocalUiColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(start = 32.dp, end = 32.dp, bottom = 32.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(colors.card)
                .border(1.dp, colors.divider.copy(alpha = 0.7f), CircleShape)
        ) {
            Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(
            title,
            color = colors.textPrimary,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(message, fontFamily = LibronFontFamily, color = colors.textSecondary, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
        if (primaryLabel != null) {
            Spacer(Modifier.height(24.dp))
            val primaryInteraction = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 320.dp)
                    .pressScale(primaryInteraction, pressedScale = 0.96f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.accent)
                    .clickable(
                        interactionSource = primaryInteraction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onPrimary
                    )
            ) {
                Text(primaryLabel, color = colors.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        if (secondaryLabel != null) {
            Spacer(Modifier.height(8.dp))
            TextAction(secondaryLabel, onSecondary, fontSize = 15)
        }
    }
}

/** A weighted, rounded inline infobox with a doodle or icon badge, text, and optional pill action. */
@Composable
fun InfoBanner(
    icon: ImageVector,
    title: String,
    message: String?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    doodle: InfoboxDoodle? = null
) {
    val colors = LocalUiColors.current
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (doodle != null) {
                InfoboxDoodleArt(kind = doodle, modifier = Modifier.size(38.dp))
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f))
                ) {
                    Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (message != null) {
                    Text(
                        message,
                        fontFamily = LibronFontFamily,
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        maxLines = 2
                    )
                }
            }
            if (actionLabel != null) {
                val actionInteraction = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .pressScale(actionInteraction, pressedScale = 0.94f)
                        .clip(RoundedCornerShape(50))
                        .background(colors.chip)
                        .clickable(
                            interactionSource = actionInteraction,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = onAction
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(actionLabel, color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

/**
 * The thin line under a top bar while something updates: it fills up when [progress] is known
 * and runs back and forth when it is null.
 */
@Composable
fun ProgressLine(progress: Float?, modifier: Modifier = Modifier) {
    val colors = LocalUiColors.current
    if (progress == null) {
        LinearProgressIndicator(
            color = colors.accent,
            trackColor = colors.card,
            strokeCap = StrokeCap.Butt,
            gapSize = 0.dp,
            modifier = modifier.fillMaxWidth().height(2.dp)
        )
    } else {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = colors.accent,
            trackColor = colors.card,
            strokeCap = StrokeCap.Butt,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = modifier.fillMaxWidth().height(2.dp)
        )
    }
}
