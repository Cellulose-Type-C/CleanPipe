package org.cleanpipe.home.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import org.cleanpipe.home.Home
import org.cleanpipe.home.HomeplaysCache
import org.cleanpipe.home.HomeplaysPage
import org.cleanpipe.home.HomeplaysSelection
import org.cleanpipe.home.HomeplaysSettings
import org.cleanpipe.home.HomeplaysTopics
import org.cleanpipe.home.MAX_PHRASE_LENGTH
import org.cleanpipe.home.cacheKey
import org.cleanpipe.home.cleanHomeplaysPhrase
import org.cleanpipe.home.queries
import org.cleanpipe.ui.VideoItem
import org.cleanpipe.ui.onlineFlow

/** What Home shows. */
internal sealed interface HomeUiState {
    /** The settings aren't read yet. */
    data object Starting : HomeUiState

    /**
     * Homeplays is off; [enabled] may be true when the setting was turned on before the survey.
     * [hasSavedInterests] offers the saved choices, [legacy] explains the move.
     */
    data class Off(
        val enabled: Boolean,
        val hasSavedInterests: Boolean,
        val legacy: Boolean
    ) : HomeUiState

    /** The first Homeplays videos are on their way. */
    data class Loading(val progress: Float?) : HomeUiState

    data class Feed(
        val videos: List<VideoItem>,
        /** Set while a refresh is running above a feed which is still shown. */
        val refreshing: Boolean,
        val more: More,
        val notice: Notice?
    ) : HomeUiState

    /** Homeplays is on, but the chosen searches found nothing. */
    data object Empty : HomeUiState

    /** Homeplays is on, but the first load failed and there is no saved feed. */
    data object Failed : HomeUiState
}

/** A banner above the feed. */
internal sealed interface Notice {
    /** No connection; the feed shows what was stored at [savedAt]. */
    data class Offline(val savedAt: Instant?) : Notice

    /** The last refresh failed while saved videos were still shown. */
    data object RefreshFailed : Notice
}

/** The feed as the view model keeps it, before the settings decide what Home shows. */
private sealed interface FeedState {
    data object Hidden : FeedState

    data class Loading(val progress: Float?) : FeedState

    @Immutable
    data class Loaded(
        val videos: List<VideoItem>,
        val refreshing: Boolean,
        val more: More,
        val notice: Notice?
    ) : FeedState

    data object Failed : FeedState
}

/** One broad interest on its way through the survey. */
@Immutable
internal data class SurveyPath(
    val broadId: String = "",
    val areaIds: Set<String> = emptySet(),
    val topics: Map<String, Set<String>> = emptyMap(),
    val phrase: String = ""
) {
    fun toSelection(): HomeplaysSelection = HomeplaysSelection(
        broadId = broadId,
        areaIds = areaIds,
        topics = topics,
        customPhrase = cleanHomeplaysPhrase(phrase).takeIf { it.isNotEmpty() }
    )
}

/** The survey draft. It lives in the view model, so it survives rotation but not leaving Home. */
@Immutable
internal data class SurveyState(
    val step: Int = STEP_BROAD,
    val paths: List<SurveyPath> = emptyList(),
    val draft: SurveyPath = SurveyPath(),
    val search: String = "",
    val expanded: Boolean = false,
    val editing: Boolean = false
) {
    val broadId: String get() = draft.broadId
    val broad get() = HomeplaysTopics.byId(draft.broadId)
    val isReview: Boolean get() = step == STEP_REVIEW

    /** Whether the current step has enough to move on. */
    val canContinue: Boolean
        get() = when (step) {
            STEP_BROAD -> draft.broadId.isNotEmpty()
            STEP_AREA -> true
            STEP_TOPIC -> if (draft.broadId == SOMETHING_ELSE) {
                cleanHomeplaysPhrase(draft.phrase).isNotEmpty()
            } else {
                true
            }
            else -> paths.isNotEmpty()
        }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val host = Home.host

    private val feedState = MutableStateFlow<FeedState>(FeedState.Hidden)
    private val surveyState = MutableStateFlow<SurveyState?>(null)

    private var feedKey: String? = null
    private var lastSavedAt: Instant? = null
    private var activeQueries: List<String> = emptyList()
    private var moreByQuery: Map<String, Boolean> = emptyMap()
    private var loadJob: Job? = null
    private var moreJob: Job? = null
    private var loadGeneration = 0
    private var queryCursor = 0
    private var online = true

    private val settings = host.homeplaysSettings()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val survey: StateFlow<SurveyState?> = surveyState

    val state: StateFlow<HomeUiState> = combine(settings, feedState) { current, feed ->
        when {
            current == null -> HomeUiState.Starting
            !current.enabled -> HomeUiState.Off(
                enabled = false,
                hasSavedInterests = current.selections.isNotEmpty(),
                legacy = current.legacySubscriptionsOnHome && !current.legacyNoticeDismissed
            )
            current.selections.isEmpty() -> HomeUiState.Off(
                enabled = true,
                hasSavedInterests = false,
                legacy = false
            )
            else -> when (feed) {
                FeedState.Hidden, is FeedState.Loading -> HomeUiState.Loading(
                    (feed as? FeedState.Loading)?.progress
                )
                FeedState.Failed -> HomeUiState.Failed
                is FeedState.Loaded -> if (feed.videos.isEmpty()) {
                    HomeUiState.Empty
                } else {
                    HomeUiState.Feed(feed.videos, feed.refreshing, feed.more, feed.notice)
                }
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        HomeUiState.Starting
    )

    init {
        viewModelScope.launch {
            onlineFlow(application).collect { online = it }
        }
        // Turning Homeplays off elsewhere (the settings screen) must stop requests too.
        viewModelScope.launch {
            settings.filterNotNull().collect { current ->
                if (!current.enabled || current.selections.isEmpty()) {
                    cancelLoads()
                    feedKey = null
                    lastSavedAt = null
                    activeQueries = emptyList()
                    moreByQuery = emptyMap()
                    feedState.value = FeedState.Hidden
                }
            }
        }
    }

    /** Called when Home becomes visible; keeps the list stable unless the saved feed is old. */
    fun onShown() {
        viewModelScope.launch {
            val current = settings.filterNotNull().first()
            if (!current.enabled || current.selections.isEmpty()) return@launch
            val key = current.selections.cacheKey()
            if (feedKey == key && (loadJob?.isActive == true || moreJob?.isActive == true)) return@launch
            val shown = feedState.value as? FeedState.Loaded
            if (shown != null && feedKey == key) {
                val savedAt = lastSavedAt
                if (savedAt == null || Duration.between(savedAt, Instant.now()) > CACHE_STALE) {
                    refresh()
                }
                return@launch
            }
            load(current, useCache = true, onlyIfStale = true)
        }
    }

    /** Pull to refresh and Retry. */
    fun refresh() {
        val current = settings.value ?: return
        if (!current.enabled || current.selections.isEmpty()) return
        load(current, useCache = false, onlyIfStale = false)
    }

    fun loadMore() {
        val current = settings.value ?: return
        val shown = feedState.value as? FeedState.Loaded ?: return
        if (shown.more != More.AVAILABLE && shown.more != More.FAILED) return
        if (moreJob?.isActive == true) return
        val queries = moreByQuery.filterValues { it }.keys.toList().ifEmpty {
            activeQueries.filter { moreByQuery[it] == true }
        }
        if (queries.isEmpty()) {
            feedState.value = shown.copy(more = More.NONE)
            return
        }
        feedState.value = shown.copy(more = More.LOADING)
        moreJob = viewModelScope.launch {
            val pages = fetch(queries) { host.homeplays.loadMore(it) }
            val succeeded = pages.filterNotNull()
            if (succeeded.isEmpty()) {
                feedState.value = shown.copy(more = More.FAILED)
                return@launch
            }
            val latest = feedState.value as? FeedState.Loaded ?: return@launch
            moreByQuery = moreByQuery + queries.zip(pages).associate { (query, page) ->
                // A page without videos would ask for itself again; stop that query instead.
                query to (page?.hasMore == true && page.videos.isNotEmpty())
            }
            val merged = merge(latest.videos, succeeded.map { it.videos })
            val added = merged.size > latest.videos.size
            val more = if (added && moreByQuery.values.any { it }) More.AVAILABLE else More.NONE
            val next = latest.copy(videos = merged, more = more, notice = null)
            feedState.value = next
            saveCache(next.videos, feedKey ?: current.selections.cacheKey())
        }
    }

    /** Whether Homeplays is on, for the survey's edit mode. */
    fun startSetup() {
        surveyState.value = SurveyState()
    }

    fun editInterests() {
        val current = settings.value ?: return
        surveyState.value = SurveyState(
            step = STEP_REVIEW,
            paths = current.selections.map(::selectionToPath),
            editing = true
        )
    }

    fun useSavedInterests() {
        host.setHomeplaysEnabled(true)
        viewModelScope.launch {
            val current = settings.filterNotNull().filter { it.enabled }.first()
            if (current.selections.isNotEmpty()) load(current, useCache = true, onlyIfStale = false)
        }
    }

    fun turnOff() {
        host.setHomeplaysEnabled(false)
        cancelLoads()
        feedKey = null
        lastSavedAt = null
        activeQueries = emptyList()
        moreByQuery = emptyMap()
        feedState.value = FeedState.Hidden
    }

    fun resetInterests() {
        host.resetHomeplays()
        cancelLoads()
        surveyState.value = null
        feedKey = null
        lastSavedAt = null
        activeQueries = emptyList()
        moreByQuery = emptyMap()
        feedState.value = FeedState.Hidden
    }

    fun dismissLegacyNotice() = host.dismissLegacyHomeplaysNotice()

    // Survey

    fun surveySelectBroad(id: String) {
        surveyState.update { survey ->
            if (survey == null) return@update null
            survey.copy(draft = SurveyPath(broadId = id))
        }
    }

    fun surveySearch(text: String) {
        surveyState.update { it?.copy(search = text) }
    }

    fun surveyShowMore() {
        surveyState.update { it?.copy(expanded = true) }
    }

    fun surveyToggleArea(id: String) {
        surveyState.update { survey ->
            if (survey == null) return@update null
            val selected = survey.draft.areaIds
            val areas = if (id in selected) selected - id else selected + id
            survey.copy(
                draft = survey.draft.copy(
                    areaIds = areas,
                    topics = survey.draft.topics - (if (id in selected) id else "")
                )
            )
        }
    }

    fun surveyAllAreas() {
        surveyState.update { survey ->
            survey?.copy(draft = survey.draft.copy(areaIds = emptySet(), topics = emptyMap()))
        }
    }

    fun surveyToggleTopic(areaId: String, topicId: String) {
        surveyState.update { survey ->
            if (survey == null) return@update null
            val chosen = survey.draft.topics[areaId].orEmpty()
            val topics = if (topicId in chosen) chosen - topicId else chosen + topicId
            val all = survey.draft.topics.toMutableMap()
            if (topics.isEmpty()) all.remove(areaId) else all[areaId] = topics
            survey.copy(draft = survey.draft.copy(topics = all))
        }
    }

    fun surveyAllTopics(areaId: String) {
        surveyState.update { survey ->
            if (survey == null) return@update null
            survey.copy(draft = survey.draft.copy(topics = survey.draft.topics - areaId))
        }
    }

    fun surveyPhrase(text: String) {
        surveyState.update {
            it?.copy(draft = it.draft.copy(phrase = text.take(MAX_PHRASE_LENGTH)))
        }
    }

    fun surveyNext() {
        surveyState.update { survey ->
            if (survey == null || !survey.canContinue) return@update survey
            when (survey.step) {
                STEP_BROAD -> survey.copy(
                    step = if (survey.broadId == SOMETHING_ELSE) STEP_TOPIC else STEP_AREA
                )
                STEP_AREA -> survey.copy(step = STEP_TOPIC)
                STEP_TOPIC -> survey.copy(
                    step = STEP_REVIEW,
                    paths = survey.paths + survey.draft,
                    draft = SurveyPath()
                )
                else -> survey
            }
        }
    }

    fun surveyBack() {
        surveyState.update { survey ->
            if (survey == null) return@update null
            when (survey.step) {
                STEP_BROAD -> when {
                    survey.draft.broadId.isNotEmpty() -> survey.copy(draft = SurveyPath())
                    survey.paths.isNotEmpty() -> survey.copy(step = STEP_REVIEW)
                    else -> survey
                }
                STEP_AREA -> survey.copy(step = STEP_BROAD)
                STEP_TOPIC -> survey.copy(
                    step = if (survey.broadId == SOMETHING_ELSE) STEP_BROAD else STEP_AREA
                )
                STEP_REVIEW -> if (survey.paths.isNotEmpty()) {
                    survey.copy(
                        step = STEP_TOPIC,
                        draft = survey.paths.last(),
                        paths = survey.paths.dropLast(1)
                    )
                } else {
                    survey
                }
                else -> survey
            }
        }
    }

    fun surveyAddAnother() {
        surveyState.update { survey ->
            survey?.copy(step = STEP_BROAD, draft = SurveyPath())
        }
    }

    fun surveyRemovePath(index: Int) {
        surveyState.update { survey ->
            if (survey == null || index !in survey.paths.indices) return@update survey
            survey.copy(paths = survey.paths.filterIndexed { i, _ -> i != index })
        }
    }

    fun surveyCancel() {
        surveyState.value = null
    }

    fun surveyConfirm() {
        val survey = surveyState.value ?: return
        val selections = survey.paths.mapNotNull(::selectionOrNull)
        if (selections.isEmpty()) return
        val current = settings.value ?: return
        // Editing while Homeplays is off saves the choices without turning the feed on.
        val updated = current.copy(
            enabled = if (survey.editing) current.enabled else true,
            selections = selections
        )
        host.saveHomeplays(updated)
        surveyState.value = null
        if (!updated.enabled) return
        feedKey = null
        feedState.value = FeedState.Loading(null)
        load(updated, useCache = false, onlyIfStale = false)
    }

    // Loading

    private fun load(current: HomeplaysSettings, useCache: Boolean, onlyIfStale: Boolean) {
        cancelLoads()
        val previousKey = feedKey
        val key = current.selections.cacheKey()
        feedKey = key
        val cache = if (useCache) host.homeplaysCache()?.takeIf { it.key == key } else null
        val previous = (feedState.value as? FeedState.Loaded)?.takeIf { previousKey == key }
        val cachedNotice = cache?.takeIf { !online }?.let { Notice.Offline(it.savedAt) }
        if (cache != null) {
            lastSavedAt = cache.savedAt
            feedState.value = FeedState.Loaded(cache.videos, refreshing = false, more = More.NONE, notice = cachedNotice)
        } else if (previous != null && previous.videos.isNotEmpty()) {
            // A refresh keeps the shown list in place while the searches run.
            feedState.value = previous.copy(refreshing = true, notice = null)
        } else {
            lastSavedAt = null
            feedState.value = FeedState.Loading(null)
        }
        val stale = cache == null || Duration.between(cache.savedAt, Instant.now()) > CACHE_STALE
        if (onlyIfStale && !stale) return
        if (cache != null) {
            feedState.value = FeedState.Loaded(cache.videos, refreshing = true, more = More.NONE, notice = cachedNotice)
        }
        fetchFeed(current, key)
    }

    private fun fetchFeed(current: HomeplaysSettings, key: String) {
        val queries = chooseQueries(current.selections)
        if (queries.isEmpty()) {
            feedState.value = FeedState.Failed
            return
        }
        activeQueries = queries
        val generation = ++loadGeneration
        loadJob = viewModelScope.launch {
            val pages = fetch(queries) { host.homeplays.load(it) }
            if (generation != loadGeneration) return@launch
            moreByQuery = queries.zip(pages).associate { (query, page) -> query to (page?.hasMore == true) }
            val succeeded = pages.filterNotNull()
            val shown = feedState.value as? FeedState.Loaded
            val backup = shown?.videos.orEmpty()
            if (succeeded.isEmpty()) {
                if (backup.isNotEmpty()) {
                    feedState.value = shown!!.copy(
                        refreshing = false,
                        notice = if (online) Notice.RefreshFailed else Notice.Offline(lastSavedAt)
                    )
                } else {
                    feedState.value = FeedState.Failed
                }
                return@launch
            }
            val merged = merge(emptyList(), succeeded.map { it.videos })
            val more = if (moreByQuery.values.any { it }) More.AVAILABLE else More.NONE
            lastSavedAt = Instant.now()
            saveCache(merged, key)
            feedState.value = FeedState.Loaded(
                videos = merged,
                refreshing = false,
                more = more,
                notice = if (pages.any { it == null }) Notice.RefreshFailed else null
            )
        }
    }

    private suspend fun fetch(
        queries: List<String>,
        request: suspend (String) -> HomeplaysPage
    ): List<HomeplaysPage?> = coroutineScope {
        val gate = Semaphore(MAX_PARALLEL)
        queries.map { query ->
            async {
                gate.withPermit {
                    try {
                        withTimeout(REQUEST_TIMEOUT_MS) { request(query) }
                    } catch (e: TimeoutCancellationException) {
                        null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                }
            }
        }.awaitAll()
    }

    private fun chooseQueries(selections: List<HomeplaysSelection>): List<String> {
        val explicit = selections.mapNotNull { it.customPhrase?.takeIf(String::isNotBlank) }.distinct()
        val generated = selections.flatMap { it.queries() }.distinct() - explicit.toSet()
        if (generated.isEmpty()) return explicit.take(MAX_QUERIES)
        val start = queryCursor++ % generated.size
        val rotated = generated.drop(start) + generated.take(start)
        return (explicit + rotated).distinct().take(MAX_QUERIES)
    }

    /** Round-robin over the query pages, without duplicates or a run of one channel. */
    private fun merge(existing: List<VideoItem>, pages: List<List<VideoItem>>): List<VideoItem> {
        val seen = existing.map { videoKey(it) }.toMutableSet()
        val perChannel = existing.groupingBy { channelKey(it) }.eachCount().toMutableMap()
        val merged = existing.toMutableList()
        val indices = IntArray(pages.size)
        var added = true
        while (added) {
            added = false
            for (i in pages.indices) {
                val page = pages[i]
                while (indices[i] < page.size) {
                    val video = page[indices[i]++]
                    if (!seen.add(videoKey(video))) continue
                    val channel = channelKey(video)
                    if (channel.isNotEmpty() && (perChannel[channel] ?: 0) >= MAX_PER_CHANNEL) continue
                    perChannel[channel] = (perChannel[channel] ?: 0) + 1
                    merged += video
                    added = true
                    break
                }
            }
        }
        return merged
    }

    private fun videoKey(video: VideoItem): String {
        val url = video.url.substringBefore('#')
        val canonical = if (url.contains("v=")) {
            url.substringBefore('?') + "?v=" + url.substringAfter("v=").substringBefore('&')
        } else {
            url
        }
        return video.serviceId.toString() + "|" + canonical
    }

    private fun channelKey(video: VideoItem): String = video.channelUrl ?: video.channelName

    private fun saveCache(videos: List<VideoItem>, key: String) {
        if (videos.isEmpty()) return
        val bounded = videos.take(MAX_CACHED_VIDEOS)
        host.saveHomeplaysCache(HomeplaysCache(bounded, lastSavedAt ?: Instant.now(), key))
    }

    private fun cancelLoads() {
        loadGeneration++
        loadJob?.cancel()
        moreJob?.cancel()
        loadJob = null
        moreJob = null
    }

    private fun selectionToPath(selection: HomeplaysSelection): SurveyPath = SurveyPath(
        broadId = selection.broadId,
        areaIds = selection.areaIds,
        topics = selection.topics,
        phrase = selection.customPhrase.orEmpty()
    )

    private fun selectionOrNull(path: SurveyPath): HomeplaysSelection? {
        if (path.broadId.isEmpty()) return null
        if (path.broadId == SOMETHING_ELSE) {
            if (cleanHomeplaysPhrase(path.phrase).isEmpty()) return null
        }
        return path.toSelection()
    }

    private fun MutableStateFlow<SurveyState?>.update(transform: (SurveyState?) -> SurveyState?) {
        value = transform(value)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val CACHE_STALE_MINUTES = 60L
        const val MAX_QUERIES = 4
        const val MAX_PARALLEL = 2
        const val MAX_PER_CHANNEL = 2
        const val MAX_CACHED_VIDEOS = 80
        const val REQUEST_TIMEOUT_MS = 15_000L
        val CACHE_STALE: Duration = Duration.ofMinutes(CACHE_STALE_MINUTES)
    }
}

internal const val STEP_BROAD = 1
internal const val STEP_AREA = 2
internal const val STEP_TOPIC = 3
internal const val STEP_REVIEW = 4
internal const val SOMETHING_ELSE = "something-else"
