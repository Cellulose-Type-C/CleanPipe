package org.cleanpipe.home.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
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
import org.cleanpipe.ui.CountryLocationState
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
        val notice: Notice?,
        val filteredOutCount: Int = 0
    ) : HomeUiState

    /** Homeplays is on, but the chosen searches found nothing (or strict country filter hid all). */
    data class Empty(val filteredOutCount: Int = 0) : HomeUiState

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

    /** Homeplays is enabled, but neither saved topics nor watch-history queries are available. */
    data object NeedsSetup : FeedState

    data class Loading(val progress: Float?) : FeedState

    @Immutable
    data class Loaded(
        val videos: List<VideoItem>,
        val refreshing: Boolean,
        val more: More,
        val notice: Notice?,
        val filteredOutCount: Int = 0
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
internal class HomeViewModel : ViewModel() {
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
    val country: StateFlow<CountryLocationState> = host.country.countryState

    val state: StateFlow<HomeUiState> = combine(settings, feedState) { current, feed ->
        when {
            current == null -> HomeUiState.Starting
            !current.enabled -> HomeUiState.Off(
                enabled = false,
                hasSavedInterests = current.selections.isNotEmpty(),
                legacy = current.legacySubscriptionsOnHome && !current.legacyNoticeDismissed
            )
            !current.configured && (feed is FeedState.NeedsSetup || (!current.adaptive && feed is FeedState.Hidden)) -> HomeUiState.Off(
                enabled = true,
                hasSavedInterests = false,
                legacy = false
            )
            else -> when (feed) {
                FeedState.Hidden, FeedState.NeedsSetup -> HomeUiState.Starting
                is FeedState.Loading -> HomeUiState.Loading(feed.progress)
                FeedState.Failed -> HomeUiState.Failed
                is FeedState.Loaded -> if (feed.videos.isEmpty()) {
                    HomeUiState.Empty(feed.filteredOutCount)
                } else {
                    HomeUiState.Feed(
                        feed.videos,
                        feed.refreshing,
                        feed.more,
                        feed.notice,
                        feed.filteredOutCount
                    )
                }
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        HomeUiState.Starting
    )

    init {
        viewModelScope.launch {
            onlineFlow(host.context).collect { online = it }
        }
        // Turning Homeplays off elsewhere (the settings screen) must stop requests too.
        viewModelScope.launch {
            settings.filterNotNull().collect { current ->
                if (!current.enabled) {
                    cancelLoads()
                    feedKey = null
                    lastSavedAt = null
                    activeQueries = emptyList()
                    moreByQuery = emptyMap()
                    feedState.value = FeedState.Hidden
                }
            }
        }
        viewModelScope.launch {
            host.country.countryState
                .map { countryCacheKey(it) }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    val current = settings.value ?: return@collect
                    if (!current.enabled) return@collect
                    moreByQuery = emptyMap()
                    load(current, useCache = false, onlyIfStale = false)
                }
        }
    }

    /** Called when Home becomes visible; keeps the list stable unless the saved feed is old. */
    fun onShown() {
        viewModelScope.launch {
            val current = settings.filterNotNull().first()
            if (!current.enabled) return@launch
            load(current, useCache = true, onlyIfStale = true)
        }
    }

    /** Pull to refresh and Retry. */
    fun refresh() {
        val current = settings.value ?: return
        if (!current.enabled) return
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
        val generation = loadGeneration
        feedState.value = shown.copy(more = More.LOADING)
        moreJob = viewModelScope.launch {
            val pages = fetch(queries) { host.homeplays.loadMore(it) }
            if (generation != loadGeneration) return@launch
            val succeeded = pages.filterNotNull()
            val latest = feedState.value as? FeedState.Loaded ?: return@launch
            if (succeeded.isEmpty()) {
                feedState.value = latest.copy(more = More.FAILED)
                return@launch
            }
            moreByQuery = moreByQuery + queries.zip(pages).associate { (query, page) ->
                // A page without videos would ask for itself again; stop that query instead.
                query to (page?.hasMore == true && page.videos.isNotEmpty())
            }
            val merged = merge(latest.videos, succeeded.map { it.videos })
            // A page can consist entirely of videos already shown; as long as any query still
            // has pages, the More footer must stay, or the rest of the feed becomes unreachable.
            val more = if (moreByQuery.values.any { it }) More.AVAILABLE else More.NONE
            val filtered = latest.filteredOutCount + succeeded.sumOf { it.filteredOutCount }
            val next = latest.copy(
                videos = merged,
                more = more,
                notice = null,
                filteredOutCount = filtered
            )
            feedState.value = next
            saveCache(
                next.videos,
                feedKey ?: cacheKey(current.selections, countryKey = countryCacheKey(host.country.countryState.value))
            )
        }
    }

    /** Whether Homeplays is on, for the survey's edit mode. */
    fun startSetup() {
        surveyState.value = SurveyState()
    }

    fun turnOn() {
        host.setHomeplaysEnabled(true)
        viewModelScope.launch {
            val current = settings.filterNotNull().filter { it.enabled }.first()
            load(current, useCache = true, onlyIfStale = false)
        }
    }

    fun editInterests() {
        val current = settings.value ?: return
        if (current.selections.isEmpty()) {
            surveyState.value = SurveyState(editing = true)
        } else {
            surveyState.value = SurveyState(
                step = STEP_REVIEW,
                paths = current.selections.map(::selectionToPath),
                editing = true
            )
        }
    }

    fun useSavedInterests() {
        host.setHomeplaysEnabled(true)
        viewModelScope.launch {
            val current = settings.filterNotNull().filter { it.enabled }.first()
            load(current, useCache = true, onlyIfStale = false)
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
        val previousLoad = loadJob
        val previousMore = moreJob
        if (!onlyIfStale) {
            previousLoad?.cancel()
            previousMore?.cancel()
        }
        val previousKey = feedKey
        viewModelScope.launch {
            if (!onlyIfStale) {
                loadJob = coroutineContext[Job]
            }
            val adaptiveQueries = if (current.adaptive) {
                withContext(Dispatchers.IO) { host.adaptive.normallyWatchedQueries() }
            } else {
                emptyList()
            }
            if (!current.configured && adaptiveQueries.isEmpty()) {
                if (onlyIfStale) {
                    previousLoad?.cancel()
                    previousMore?.cancel()
                }
                feedKey = null
                lastSavedAt = null
                feedState.value = FeedState.NeedsSetup
                return@launch
            }
            val key = cacheKey(
                current.selections,
                adaptiveQueries,
                countryKey = countryCacheKey(host.country.countryState.value)
            )
            if (onlyIfStale && previousKey == key && (previousLoad?.isActive == true || previousMore?.isActive == true)) {
                return@launch
            }
            if (onlyIfStale) {
                previousLoad?.cancel()
                previousMore?.cancel()
                loadJob = coroutineContext[Job]
            }
            feedKey = key
            // Parsing the cached JSON is real work, so it stays off the main thread.
            val cache = if (useCache) withContext(Dispatchers.IO) { host.homeplaysCache() }?.takeIf { it.key == key } else null
            val previous = (feedState.value as? FeedState.Loaded)?.takeIf { previousKey == key }
            val cachedNotice = cache?.takeIf { !online }?.let { Notice.Offline(it.savedAt) }
            val stale = cache == null || Duration.between(cache.savedAt, Instant.now()) > CACHE_STALE
            val willFetch = !(onlyIfStale && !stale)
            if (cache != null) {
                lastSavedAt = cache.savedAt
                feedState.value = FeedState.Loaded(
                    videos = cache.videos,
                    refreshing = willFetch,
                    more = More.NONE,
                    notice = cachedNotice
                )
            } else if (previous != null && previous.videos.isNotEmpty()) {
                // A refresh keeps the shown list in place while the searches run.
                feedState.value = previous.copy(refreshing = true, notice = null)
            } else {
                lastSavedAt = null
                feedState.value = FeedState.Loading(null)
            }
            if (!willFetch) return@launch
            // Claim the generation in the same coroutine that fetches: no separate job can be
            // launched after a cancellation and publish a stale result.
            val generation = ++loadGeneration
            fetchFeed(current, key, adaptiveQueries, generation)
        }
    }

    private suspend fun fetchFeed(
        current: HomeplaysSettings,
        key: String,
        adaptiveQueries: List<String>,
        generation: Int
    ) {
        val queries = chooseQueries(current, adaptiveQueries)
        if (queries.isEmpty()) {
            feedState.value = if (current.configured || adaptiveQueries.isNotEmpty()) {
                FeedState.Failed
            } else {
                FeedState.NeedsSetup
            }
            return
        }
        activeQueries = queries
        val pages = fetch(queries) { host.homeplays.load(it) }
        if (generation != loadGeneration) return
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
            return
        }
        val merged = merge(emptyList(), succeeded.map { it.videos })
        val filteredOut = succeeded.sumOf { it.filteredOutCount }
        val more = if (moreByQuery.values.any { it }) More.AVAILABLE else More.NONE
        lastSavedAt = Instant.now()
        saveCache(merged, key)
        feedState.value = FeedState.Loaded(
            videos = merged,
            refreshing = false,
            more = more,
            notice = if (pages.any { it == null }) Notice.RefreshFailed else null,
            filteredOutCount = filteredOut
        )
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

    private fun chooseQueries(
        current: HomeplaysSettings,
        adaptiveQueries: List<String>
    ): List<String> {
        val explicit = current.selections.mapNotNull { it.customPhrase?.takeIf(String::isNotBlank) }.distinct()
        val generated = current.selections.flatMap { it.queries() }.distinct() - explicit.toSet()
        val selectionPool = (explicit + generated).distinct()

        val adaptivePool = if (current.adaptive) adaptiveQueries else emptyList()

        if (selectionPool.isEmpty()) {
            if (adaptivePool.isEmpty()) return emptyList()
            val start = queryCursor++ % adaptivePool.size
            val rotated = adaptivePool.drop(start) + adaptivePool.take(start)
            return rotated.take(MAX_QUERIES)
        }

        if (adaptivePool.isEmpty()) {
            val start = queryCursor++ % selectionPool.size
            val rotated = selectionPool.drop(start) + selectionPool.take(start)
            return (explicit + rotated).distinct().take(MAX_QUERIES)
        }

        // Both available: interleave what you normally watch with selected topics
        val adaptiveStart = (queryCursor++) % adaptivePool.size
        val rotatedAdaptive = adaptivePool.drop(adaptiveStart) + adaptivePool.take(adaptiveStart)

        val selectionStart = (queryCursor++) % selectionPool.size
        val rotatedSelection = selectionPool.drop(selectionStart) + selectionPool.take(selectionStart)

        val interleaved = mutableListOf<String>()
        val aIter = rotatedAdaptive.iterator()
        val sIter = rotatedSelection.iterator()
        while (interleaved.size < MAX_QUERIES && (aIter.hasNext() || sIter.hasNext())) {
            if (aIter.hasNext()) interleaved.add(aIter.next())
            if (interleaved.size < MAX_QUERIES && sIter.hasNext()) interleaved.add(sIter.next())
        }
        return interleaved.distinct().take(MAX_QUERIES)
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

    private suspend fun saveCache(videos: List<VideoItem>, key: String) {
        if (videos.isEmpty()) return
        val bounded = videos.take(MAX_CACHED_VIDEOS)
        // Serializing the whole feed to JSON stays off the main thread too.
        withContext(Dispatchers.IO) {
            host.saveHomeplaysCache(HomeplaysCache(bounded, lastSavedAt ?: Instant.now(), key))
        }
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

    private fun countryCacheKey(country: CountryLocationState): String =
        "${country.enabled}|${country.effectiveCode}|${country.mode.prefValue}|${country.matchLanguage}|${country.anonymousSearch}"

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
