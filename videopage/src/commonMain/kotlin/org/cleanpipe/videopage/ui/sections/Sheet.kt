package org.cleanpipe.videopage.ui.sections

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.cleanpipe.videopage.resources.Res
import org.cleanpipe.videopage.resources.vp_close
import org.cleanpipe.videopage.ui.theme.LocalPageColors
import org.cleanpipe.videopage.ui.theme.PageIcons
import org.jetbrains.compose.resources.stringResource

/**
 * A panel that covers the page below the player (the video keeps playing above it). Its header
 * can be dragged or flicked down to dismiss smoothly on the GPU.
 */
@Composable
internal fun PageSheet(
    title: String,
    subtitle: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalPageColors.current
    val dragOffset = remember { Animatable(0f) }
    var sheetHeight by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val dismissDistance = with(LocalDensity.current) { 96.dp.toPx() }
    val dismissVelocity = with(LocalDensity.current) { 800.dp.toPx() }

    Column(
        modifier
            .fillMaxSize()
            .onSizeChanged { sheetHeight = it.height.toFloat() }
            .graphicsLayer {
                translationY = dragOffset.value
            }
            .shadow(16.dp, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(colors.sheet)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    val tracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = { tracker.resetTracking() },
                        onVerticalDrag = { change, delta ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            scope.launch { dragOffset.snapTo((dragOffset.value + delta).coerceAtLeast(0f)) }
                        },
                        onDragEnd = {
                            val vy = tracker.calculateVelocity().y
                            val shouldDismiss = dragOffset.value > dismissDistance || vy > dismissVelocity
                            if (shouldDismiss) {
                                scope.launch {
                                    val target = sheetHeight.takeIf { it > 0f } ?: (dismissDistance * 4f)
                                    dragOffset.animateTo(
                                        target,
                                        animationSpec = spring(dampingRatio = 0.92f, stiffness = 520f),
                                        initialVelocity = vy.coerceAtLeast(0f)
                                    )
                                    onClose()
                                }
                            } else {
                                scope.launch {
                                    dragOffset.animateTo(
                                        0f,
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
                                        initialVelocity = vy
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffset.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 500f))
                            }
                        }
                    )
                }
                .drawBehind {
                    drawLine(colors.divider, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
                }
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.threadLine)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
            ) {
                Text(title, color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (subtitle != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(subtitle, color = colors.textSecondary, fontSize = 14.sp)
                }
                Spacer(Modifier.weight(1f))
                StripIconButton(PageIcons.Close, stringResource(Res.string.vp_close), onClick = onClose)
            }
            Spacer(Modifier.height(4.dp))
        }
        content()
    }
}
