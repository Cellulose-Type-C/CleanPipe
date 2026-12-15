package org.cleanpipe.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.ui.resources.Res
import org.cleanpipe.ui.resources.ui_back
import org.cleanpipe.ui.resources.ui_more
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.jetbrains.compose.resources.stringResource

/**
 * The 56dp bar at the top of a screen. With [onBack] it starts with a back arrow and a 20sp title
 * (a sub-page); without, the title is a 22sp page name (a tab).
 */
@Composable
fun ScreenTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = if (onBack != null) 4.dp else 16.dp, end = 4.dp)
    ) {
        if (onBack != null) {
            IconAction(UiIcons.Back, stringResource(Res.string.ui_back), colors.textPrimary, onBack)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            title,
            color = colors.textPrimary,
            fontSize = if (onBack != null) 20.sp else 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = if (onBack != null) 0.sp else (-0.2).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        actions()
    }
}

/** One entry of an [OverflowMenu]. */
class MenuItem(val label: String, val onClick: () -> Unit)

/** The ⋮ button of a top bar, opening a small menu of [items]. */
@Composable
fun OverflowMenu(
    items: List<MenuItem>,
    modifier: Modifier = Modifier,
    doodle: InfoboxDoodle? = InfoboxDoodle.INFO,
    menuTitle: String? = null
) {
    if (items.isEmpty()) return
    val colors = LocalUiColors.current
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconAction(UiIcons.More, stringResource(Res.string.ui_more), colors.textPrimary, { open = true }, iconSize = 22.dp)
        CleanDropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            title = menuTitle,
            doodle = doodle
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.label, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                    onClick = {
                        open = false
                        item.onClick()
                    }
                )
            }
        }
    }
}

/** A section title in a scrolling page, with an optional count after it and actions at the end. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    count: String? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp)
    ) {
        Text(
            title,
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            modifier = Modifier.semantics { heading() }
        )
        if (count != null) {
            Spacer(Modifier.width(8.dp))
            Text(count, color = colors.textSecondary, fontSize = 13.sp, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/**
 * A row that leads somewhere else: an icon in a soft circle, a title with an optional line under
 * it, and a chevron.
 */
@Composable
fun LinkRow(icon: ImageVector, title: String, onClick: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = null) {
    val colors = LocalUiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .heightIn(min = 60.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.chip)
        ) {
            Icon(icon, contentDescription = null, tint = colors.textPrimary.copy(alpha = 0.80f), modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (subtitle != null) {
                Text(subtitle, color = colors.textSecondary, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 2)
            }
        }
        Icon(UiIcons.Chevron, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(20.dp))
    }
}

/** A 1dp line between groups. */
@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalUiColors.current.divider))
}
