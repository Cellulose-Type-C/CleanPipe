package org.cleanpipe.search.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import org.cleanpipe.search.Search
import org.cleanpipe.search.ui.sections.ResultActions
import org.cleanpipe.search.ui.theme.DEFAULT_ACCENT
import org.cleanpipe.search.ui.theme.SearchScreenTheme
import org.cleanpipe.ui.components.ScrollAwayHeader
import org.cleanpipe.ui.platform.PlatformActivity
import org.cleanpipe.ui.platform.PlatformBackHandler
import org.cleanpipe.ui.platform.PlatformFragment
import org.cleanpipe.ui.platform.PlatformLog
import org.cleanpipe.ui.platform.rememberPlatformContext

/**
 * Multiplatform Search screen composable for non-Fragment hosts (Desktop/Linux).
 */
@Composable
fun SearchTab(
    serviceId: Int,
    initialQuery: String = "",
    activity: PlatformActivity,
    fragment: PlatformFragment,
    onBack: () -> Unit
) {
    val host = Search.host
    val context = rememberPlatformContext()
    val scope = rememberCoroutineScope()
    val viewModel: SearchViewModel = viewModel(key = "search:$serviceId:$initialQuery") {
        SearchViewModel(
            SavedStateHandle(
                mapOf(
                    SearchViewModel.ARG_SERVICE_ID to serviceId,
                    SearchViewModel.ARG_QUERY to initialQuery
                )
            )
        )
    }
    val editing by viewModel.editing.collectAsStateWithLifecycle()
    val submitted by viewModel.submitted.collectAsStateWithLifecycle()

    PlatformBackHandler(enabled = editing && submitted.isNotEmpty()) {
        viewModel.stopEditing()
    }

    val submit: (String) -> Unit = remember(viewModel, host, context, activity) {
        { text ->
            val trimmed = text.trim()
            if (trimmed.isNotEmpty()) {
                val looksLikeLink = trimmed.none(Char::isWhitespace) && '.' in trimmed && '/' in trimmed
                if (!looksLikeLink) {
                    viewModel.search(trimmed)
                } else {
                    scope.launch {
                        val intent = try {
                            host.linkIntent(context, trimmed)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            PlatformLog.w("SearchTab", "Could not resolve $trimmed", e)
                            null
                        }
                        if (intent != null) host.openLinkIntent(activity, intent) else viewModel.search(trimmed)
                    }
                }
            }
        }
    }

    val actions = remember(host, activity, context, viewModel, onBack) {
        ScreenActions(
            back = {
                if (!viewModel.stopEditing()) onBack()
            },
            submit = submit,
            voiceSearch = {},
            loadError = { error -> host.handleLoadError(activity, error) },
            results = ResultActions(
                openVideo = { item -> host.openVideo(context, item) },
                pressVideo = host::prefetchVideo,
                openChannel = { item -> host.openChannel(activity, item.serviceId, item.url, item.name) },
                openChannelUrl = { serviceId, url, name -> host.openChannel(activity, serviceId, url, name) },
                openPlaylist = { item -> host.openPlaylist(activity, item.serviceId, item.url, item.name) },
                subscribed = viewModel::subscribed,
                toggleSubscription = viewModel::toggleSubscription
            )
        )
    }

    SearchScreenTheme(host.preferences.theme, DEFAULT_ACCENT) {
        ScrollAwayHeader(enabled = true) {
            SearchContent(viewModel, voiceSearchAvailable = false, actions, host.videoActions, fragment)
        }
    }
}
