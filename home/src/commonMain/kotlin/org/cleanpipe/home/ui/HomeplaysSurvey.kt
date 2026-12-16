package org.cleanpipe.home.ui

import org.cleanpipe.home.resources.Res
import org.cleanpipe.home.resources.hm_homeplays_reset
import org.cleanpipe.home.resources.hm_survey_add_another
import org.cleanpipe.home.resources.hm_survey_all_areas
import org.cleanpipe.home.resources.hm_survey_all_topics
import org.cleanpipe.home.resources.hm_survey_create
import org.cleanpipe.home.resources.hm_survey_custom_hint
import org.cleanpipe.home.resources.hm_survey_custom_note
import org.cleanpipe.home.resources.hm_survey_custom_title
import org.cleanpipe.home.resources.hm_survey_more
import org.cleanpipe.home.resources.hm_survey_next
import org.cleanpipe.home.resources.hm_survey_no_match
import org.cleanpipe.home.resources.hm_survey_other_hint
import org.cleanpipe.home.resources.hm_survey_remove
import org.cleanpipe.home.resources.hm_survey_reset_confirm
import org.cleanpipe.home.resources.hm_survey_reset_confirm_message
import org.cleanpipe.home.resources.hm_survey_reset_confirm_title
import org.cleanpipe.home.resources.hm_survey_review
import org.cleanpipe.home.resources.hm_survey_review_action
import org.cleanpipe.home.resources.hm_survey_review_empty
import org.cleanpipe.home.resources.hm_survey_review_message
import org.cleanpipe.home.resources.hm_survey_review_title
import org.cleanpipe.home.resources.hm_survey_save
import org.cleanpipe.home.resources.hm_survey_search
import org.cleanpipe.home.resources.hm_survey_step
import org.cleanpipe.home.resources.hm_survey_step1_message
import org.cleanpipe.home.resources.hm_survey_step1_title
import org.cleanpipe.home.resources.hm_survey_step2_message
import org.cleanpipe.home.resources.hm_survey_step3_all_message
import org.cleanpipe.home.resources.hm_survey_step3_message
import org.cleanpipe.home.resources.hm_survey_step3_title
import org.cleanpipe.home.resources.hm_survey_title
import org.cleanpipe.ui.resources.Res as UiRes
import org.cleanpipe.ui.resources.ui_back
import org.cleanpipe.ui.resources.ui_cancel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cleanpipe.home.HomeplaysTopics
import org.cleanpipe.home.labels
import org.cleanpipe.ui.components.ConfirmDialog
import org.cleanpipe.ui.components.IconAction
import org.cleanpipe.ui.components.TextAction
import org.cleanpipe.ui.theme.LocalUiColors
import org.cleanpipe.ui.theme.UiIcons
import org.cleanpipe.ui.theme.colorfulPageBackground

/** The three-step Homeplays survey and its review. */
@Composable
internal fun HomeplaysSurveyContent(
    survey: SurveyState,
    actions: HomeActions,
    modifier: Modifier = Modifier
) {
    val colors = LocalUiColors.current
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(colors.page)) {
        SurveyHeader(survey, actions)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            when (survey.step) {
                STEP_BROAD -> BroadStep(survey, actions)
                STEP_AREA -> AreaStep(survey, actions)
                STEP_TOPIC -> TopicStep(survey, actions)
                else -> ReviewStep(survey, actions)
            }
            Spacer(Modifier.height(24.dp))
        }
        SurveyFooter(
            survey = survey,
            actions = actions,
            onReset = { confirmReset = true }
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = stringResource(Res.string.hm_survey_reset_confirm_title),
            message = stringResource(Res.string.hm_survey_reset_confirm_message),
            confirmLabel = stringResource(Res.string.hm_survey_reset_confirm),
            onConfirm = actions.resetInterests,
            onDismiss = { confirmReset = false }
        )
    }
}

@Composable
private fun SurveyHeader(survey: SurveyState, actions: HomeActions) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(start = 4.dp, end = 8.dp)
    ) {
        if (survey.step > STEP_BROAD || survey.draft.broadId.isNotEmpty() || survey.paths.isNotEmpty()) {
            IconAction(
                UiIcons.Back,
                stringResource(UiRes.string.ui_back),
                colors.textPrimary,
                actions.survey.back
            )
        }
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(
                stringResource(Res.string.hm_survey_title),
                color = colors.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                when (survey.step) {
                    STEP_BROAD -> stringResource(Res.string.hm_survey_step, 1)
                    STEP_AREA -> stringResource(Res.string.hm_survey_step, 2)
                    STEP_TOPIC -> stringResource(Res.string.hm_survey_step, 3)
                    else -> stringResource(Res.string.hm_survey_review)
                },
                color = colors.textSecondary,
                fontSize = 12.5.sp,
                maxLines = 1
            )
        }
        TextAction(stringResource(UiRes.string.ui_cancel), actions.survey.cancel)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BroadStep(survey: SurveyState, actions: HomeActions) {
    StepTitle(
        title = stringResource(Res.string.hm_survey_step1_title),
        message = stringResource(Res.string.hm_survey_step1_message)
    )
    SurveySearchField(survey.search, actions.survey.search)
    Spacer(Modifier.height(12.dp))
    val query = survey.search.trim()
    val visible = if (query.isEmpty()) {
        if (survey.expanded) HomeplaysTopics.all else HomeplaysTopics.firstPage
    } else {
        HomeplaysTopics.all.filter { it.label.contains(query, ignoreCase = true) }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        visible.forEach { broad ->
            Chip(
                label = broad.label,
                selected = broad.id == survey.broadId,
                role = Role.RadioButton,
                onClick = { actions.survey.selectBroad(broad.id) }
            )
        }
        if (query.isEmpty() && !survey.expanded && HomeplaysTopics.all.size > HomeplaysTopics.firstPage.size) {
            MoreChip(actions.survey.moreInterests)
        }
    }
    if (visible.isEmpty()) {
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(Res.string.hm_survey_no_match),
            color = LocalUiColors.current.textSecondary,
            fontSize = 14.sp
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AreaStep(survey: SurveyState, actions: HomeActions) {
    val broad = survey.broad ?: return
    StepTitle(
        title = broad.label,
        message = stringResource(Res.string.hm_survey_step2_message)
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Chip(
            label = stringResource(Res.string.hm_survey_all_areas),
            selected = survey.draft.areaIds.isEmpty(),
            role = Role.RadioButton,
            onClick = actions.survey.allAreas
        )
        broad.areas.forEach { area ->
            Chip(
                label = area.label,
                selected = area.id in survey.draft.areaIds,
                role = Role.Checkbox,
                onClick = { actions.survey.toggleArea(area.id) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicStep(survey: SurveyState, actions: HomeActions) {
    val broad = survey.broad ?: return
    val custom = survey.broadId == SOMETHING_ELSE
    StepTitle(
        title = if (custom) {
            stringResource(Res.string.hm_survey_custom_title)
        } else {
            stringResource(Res.string.hm_survey_step3_title)
        },
        message = when {
            custom -> stringResource(Res.string.hm_survey_custom_note)
            survey.draft.areaIds.isEmpty() -> stringResource(Res.string.hm_survey_step3_all_message)
            else -> stringResource(Res.string.hm_survey_step3_message)
        }
    )
    if (!custom) {
        val areas = broad.areas.filter { survey.draft.areaIds.isEmpty() || it.id in survey.draft.areaIds }
        areas.forEach { area ->
            if (survey.draft.areaIds.isNotEmpty()) {
                Text(
                    area.label,
                    color = LocalUiColors.current.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Chip(
                    label = stringResource(Res.string.hm_survey_all_topics),
                    selected = survey.draft.topics[area.id].isNullOrEmpty(),
                    role = Role.RadioButton,
                    onClick = { actions.survey.allTopics(area.id) }
                )
                area.topics.forEach { topic ->
                    Chip(
                        label = topic.label,
                        selected = survey.draft.topics[area.id].orEmpty().contains(topic.id),
                        role = Role.Checkbox,
                        onClick = { actions.survey.toggleTopic(area.id, topic.id) }
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    PhraseField(
        value = survey.draft.phrase,
        label = if (custom) {
            stringResource(Res.string.hm_survey_custom_hint)
        } else {
            stringResource(Res.string.hm_survey_other_hint)
        },
        onValue = actions.survey.phrase
    )
}

@Composable
private fun ReviewStep(survey: SurveyState, actions: HomeActions) {
    StepTitle(
        title = stringResource(Res.string.hm_survey_review_title),
        message = stringResource(Res.string.hm_survey_review_message)
    )
    if (survey.paths.isEmpty()) {
        Text(
            stringResource(Res.string.hm_survey_review_empty),
            color = LocalUiColors.current.textSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 16.dp)
        )
        return
    }
    survey.paths.forEachIndexed { index, path ->
        ReviewPathRow(
            labels = path.toSelection().labels(),
            remove = { actions.survey.removePath(index) }
        )
    }
}

@Composable
private fun ReviewPathRow(labels: List<String>, remove: () -> Unit) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.card)
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                labels.firstOrNull().orEmpty(),
                color = colors.textPrimary,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val detail = labels.drop(1).joinToString(" · ")
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconAction(
            UiIcons.Close,
            stringResource(Res.string.hm_survey_remove, labels.firstOrNull().orEmpty()),
            colors.textSecondary,
            remove
        )
    }
}

@Composable
private fun SurveyFooter(survey: SurveyState, actions: HomeActions, onReset: () -> Unit) {
    val colors = LocalUiColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.page)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
    ) {
        if (survey.isReview) {
            PrimaryButton(
                label = if (survey.editing) {
                    stringResource(Res.string.hm_survey_save)
                } else {
                    stringResource(Res.string.hm_survey_create)
                },
                enabled = survey.paths.isNotEmpty(),
                onClick = actions.survey.confirm
            )
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextAction(stringResource(Res.string.hm_survey_add_another), actions.survey.addAnother)
            }
            if (survey.editing) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(Res.string.hm_homeplays_reset),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(role = Role.Button, onClick = onReset)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        } else {
            PrimaryButton(
                label = if (survey.step == STEP_TOPIC) {
                    stringResource(Res.string.hm_survey_review_action)
                } else {
                    stringResource(Res.string.hm_survey_next)
                },
                enabled = survey.canContinue,
                onClick = actions.survey.next
            )
        }
    }
}

@Composable
private fun StepTitle(title: String, message: String) {
    val colors = LocalUiColors.current
    Spacer(Modifier.height(8.dp))
    Text(
        title,
        color = colors.textPrimary,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() }
    )
    Spacer(Modifier.height(6.dp))
    Text(message, color = colors.textSecondary, fontSize = 14.sp, lineHeight = 20.sp)
    Spacer(Modifier.height(16.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chip(label: String, selected: Boolean, role: Role, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    val background = if (selected) colors.accent else colors.chip
    val content = if (selected) colors.onAccent else colors.chipText
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(background)
            .then(
                if (role == Role.RadioButton) {
                    Modifier.selectable(selected = selected, role = role, onClick = onClick)
                } else {
                    Modifier.toggleable(value = selected, role = role, onValueChange = { onClick() })
                }
            )
            .padding(horizontal = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (selected) Icon(UiIcons.Check, contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
            Text(
                label,
                color = content,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MoreChip(onClick: () -> Unit) {
    val colors = LocalUiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .height(38.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp)
    ) {
        Icon(UiIcons.Plus, contentDescription = null, tint = colors.link, modifier = Modifier.size(15.dp))
        Text(
            stringResource(Res.string.hm_survey_more),
            color = colors.link,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun PrimaryButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalUiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(if (enabled) colors.accent else colors.chip)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Text(
            label,
            color = if (enabled) colors.onAccent else colors.textTertiary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun SurveySearchField(value: String, onValue: (String) -> Unit) {
    val colors = LocalUiColors.current
    val shape = RoundedCornerShape(14.dp)
    TextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        placeholder = {
            Text(stringResource(Res.string.hm_survey_search), color = colors.textSecondary)
        },
        leadingIcon = {
            Icon(UiIcons.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        },
        shape = shape,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Search),
        colors = surveyFieldColors(),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, shape, clip = false)
    )
}

@Composable
private fun PhraseField(value: String, label: String, onValue: (String) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    TextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        label = { Text(label) },
        shape = shape,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        colors = surveyFieldColors(),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, shape, clip = false)
    )
}

@Composable
private fun surveyFieldColors() = TextFieldDefaults.colors(
    focusedTextColor = LocalUiColors.current.textPrimary,
    unfocusedTextColor = LocalUiColors.current.textPrimary,
    focusedContainerColor = LocalUiColors.current.card,
    unfocusedContainerColor = LocalUiColors.current.card,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    cursorColor = LocalUiColors.current.accent,
    focusedLabelColor = LocalUiColors.current.accent,
    unfocusedLabelColor = LocalUiColors.current.textSecondary
)
