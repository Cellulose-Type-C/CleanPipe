package org.cleanpipe.search.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.util.Log
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.cleanpipe.search.R
import org.cleanpipe.search.Search
import org.cleanpipe.search.ui.sections.ResultActions
import org.cleanpipe.search.ui.theme.DEFAULT_ACCENT
import org.cleanpipe.search.ui.theme.SearchScreenTheme
import org.cleanpipe.ui.components.ScrollAwayHeader

/**
 * The search screen, as a fragment so it takes part in the app's back stack: opening a channel
 * from the results and pressing Back returns to the same results.
 */
class SearchScreen : Fragment() {

    private val viewModel: SearchViewModel by viewModels()
    private var linkJob: Job? = null

    /** While typing over earlier results, Back returns to them instead of leaving the screen. */
    private val backToResults = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            viewModel.stopEditing()
        }
    }

    private val voiceSearch = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::submit)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val host = Search.host
        val accent = themeAccent()
        val voiceAvailable = voiceIntent().resolveActivity(requireContext().packageManager) != null
        val actions = ScreenActions(
            back = ::leave,
            submit = ::submit,
            voiceSearch = { runCatching { voiceSearch.launch(voiceIntent()) } },
            loadError = { error -> activity?.let { host.handleLoadError(it, error) } },
            results = ResultActions(
                openVideo = { item -> host.openVideo(requireContext(), item) },
                pressVideo = host::prefetchVideo,
                openChannel = { item -> host.openChannel(requireActivity(), item.serviceId, item.url, item.name) },
                openChannelUrl = { serviceId, url, name -> host.openChannel(requireActivity(), serviceId, url, name) },
                openPlaylist = { item -> host.openPlaylist(requireActivity(), item.serviceId, item.url, item.name) },
                subscribed = viewModel::subscribed,
                toggleSubscription = viewModel::toggleSubscription
            )
        )
        return ComposeView(requireContext()).apply {
            id = R.id.sp_screen_root
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                // Scrolling results slides the search bar and the app's footer away.
                Box(Modifier.nestedScroll(rememberNestedScrollInteropConnection())) {
                    SearchScreenTheme(host.preferences.theme, accent) {
                        ScrollAwayHeader(enabled = true) {
                            SearchContent(viewModel, voiceAvailable, actions, host.videoActions, this@SearchScreen)
                        }
                    }
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backToResults)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.editing, viewModel.submitted) { editing, submitted -> editing && submitted.isNotEmpty() }
                    .collect { backToResults.isEnabled = it }
            }
        }
    }

    /**
     * Searches [text], unless it is a link the app can open itself (a pasted video URL, for
     * example), which then opens directly.
     */
    private fun submit(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        linkJob?.cancel()
        if (!looksLikeLink(trimmed)) {
            viewModel.search(trimmed)
            return
        }
        linkJob = viewLifecycleOwner.lifecycleScope.launch {
            val intent = try {
                Search.host.linkIntent(requireContext(), trimmed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not resolve $trimmed", e)
                null
            }
            if (intent != null) startActivity(intent) else viewModel.search(trimmed)
        }
    }

    /** Leaves typing back to the results, or closes only this Search screen. */
    private fun leave() {
        if (viewModel.stopEditing()) return
        // Do not use Activity.onBackPressed(): an expanded video page would consume it first.
        parentFragmentManager.popBackStack()
    }

    private fun voiceIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)

    /** The app's accent color from its theme, falling back to CleanPipe red. */
    private fun themeAccent(): Color {
        val value = TypedValue()
        return if (requireContext().theme.resolveAttribute(androidx.appcompat.R.attr.colorAccent, value, true) &&
            value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT
        ) {
            Color(value.data)
        } else {
            DEFAULT_ACCENT
        }
    }

    companion object {
        private const val TAG = "SearchScreen"

        internal fun newInstance(serviceId: Int, query: String) = SearchScreen().apply {
            arguments = Bundle().apply {
                putInt(SearchViewModel.ARG_SERVICE_ID, serviceId)
                putString(SearchViewModel.ARG_QUERY, query)
            }
        }

        /**
         * Only text that could be a link is handed to the app to check, so an ordinary search
         * never waits for that round trip.
         */
        private fun looksLikeLink(text: String): Boolean =
            text.none(Char::isWhitespace) && '.' in text && '/' in text
    }
}
