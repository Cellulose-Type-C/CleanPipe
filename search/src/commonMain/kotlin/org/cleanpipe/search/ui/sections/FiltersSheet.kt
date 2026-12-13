package org.cleanpipe.search.ui.sections

import org.cleanpipe.search.resources.Res
import org.cleanpipe.search.resources.sp_close_filters
import org.cleanpipe.search.resources.sp_filter_music
import org.cleanpipe.search.resources.sp_filter_type
import org.cleanpipe.search.resources.sp_filters
import org.cleanpipe.search.resources.sp_reset
import org.cleanpipe.search.resources.sp_show_results

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.cleanpipe.search.data.ContentFilters
import org.cleanpipe.search.ui.components.FilterChip
import org.cleanpipe.search.ui.components.IconAction
import org.cleanpipe.search.ui.components.filterText
import org.cleanpipe.search.ui.theme.LocalSearchColors
import org.cleanpipe.search.ui.theme.SearchIcons
import org.cleanpipe.ui.components.MotionSpecs
import org.cleanpipe.ui.components.pressScale

/**
 * The filters sheet. Choices are only applied with "Show results", so trying a few options never
 * fires a search for each. Only the result type can be filtered: that is all the extractor offers.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FiltersSheet(
    available: List<String>,
    current: String?,
    onApply: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalSearchColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(current) }

    fun close() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.sheet,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.sheetHandle)
            )
        }
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 4.dp)
            ) {
                Text(
                    stringResource(Res.string.sp_filters),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconAction(SearchIcons.Close, stringResource(Res.string.sp_close_filters), colors.textPrimary, { close() })
            }

            val main = available.filterNot { it.startsWith(ContentFilters.MUSIC_PREFIX) }
            val music = available.filter { it.startsWith(ContentFilters.MUSIC_PREFIX) }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Section(stringResource(Res.string.sp_filter_type)) {
                    FilterChip(filterText(null), pending == null, onClick = { pending = null })
                    main.forEach { filter -> FilterChip(filterText(filter), pending == filter, onClick = { pending = filter }) }
                }
                if (music.isNotEmpty()) {
                    Section(stringResource(Res.string.sp_filter_music)) {
                        music.forEach { filter -> FilterChip(filterText(filter), pending == filter, onClick = { pending = filter }) }
                    }
                }
            }

            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(1.dp).background(colors.divider))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)
            ) {
                SheetButton(
                    stringResource(Res.string.sp_reset),
                    background = colors.chip,
                    textColor = colors.textPrimary,
                    enabled = pending != null,
                    onClick = { pending = null },
                    modifier = Modifier.weight(1f)
                )
                SheetButton(
                    stringResource(Res.string.sp_show_results),
                    background = colors.accent,
                    textColor = colors.onAccent,
                    onClick = {
                        // Start the search right away while the sheet smoothly animates down.
                        onApply(pending)
                        close()
                    },
                    modifier = Modifier.weight(2f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, chips: @Composable () -> Unit) {
    val colors = LocalSearchColors.current
    Column {
        Text(
            title,
            color = colors.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
        )
        // The chips carry their own 4dp touch padding; pull the row out so they line up with the title.
        FlowRow(modifier = Modifier.offset(x = (-4).dp)) { chips() }
    }
}

@Composable
private fun SheetButton(
    label: String,
    background: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val alpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.45f,
        animationSpec = MotionSpecs.stateFade(160),
        label = "sheetBtnAlpha"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .pressScale(interactionSource, pressedScale = 0.95f, enabled = enabled)
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(24.dp))
            .background(background)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Text(label, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
