package org.cleanpipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
            modifier = Modifier.size(88.dp)
        ) {
            Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(40.dp))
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
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.accent)
                    .clickable(role = Role.Button, onClick = onPrimary)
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

/** A quiet rounded banner with an icon, two lines of text and an optional action on the right. */
@Composable
fun InfoBanner(
    icon: ImageVector,
    title: String,
    message: String?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.card)
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .height(if (message == null) 44.dp else 48.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.textPrimary, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (message != null) {
                Text(message, fontFamily = LibronFontFamily, color = colors.textSecondary, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 1)
            }
        }
        if (actionLabel != null) TextAction(actionLabel, onAction)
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
