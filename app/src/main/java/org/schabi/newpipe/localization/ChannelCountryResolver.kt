package org.schabi.newpipe.localization

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.CountryFilterResult
import org.cleanpipe.ui.VideoItem
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/**
 * Resolves and caches YouTube channels' home countries (from their About panel), supplies
 * country-scoped query qualifiers for search/Homeplays, and ranks or filters results so videos
 * come primarily from the chosen country.
 */
class ChannelCountryResolver private constructor(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val memoryCache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun filterAndRankVideos(
        items: List<VideoItem>,
        targetCountryCode: String,
        mode: CountryFilterMode
    ): CountryFilterResult<VideoItem> = filterAndRankByChannel(
        items = items,
        targetCountryCode = targetCountryCode,
        mode = mode,
        channelUrlOf = { it.channelUrl },
        textOf = { "${it.title} ${it.channelName}" }
    )

    suspend fun filterAndRankSearchItems(
        items: List<InfoItem>,
        targetCountryCode: String,
        mode: CountryFilterMode
    ): CountryFilterResult<InfoItem> = filterAndRankByChannel(
        items = items,
        targetCountryCode = targetCountryCode,
        mode = mode,
        channelUrlOf = ::channelUrlOf,
        textOf = { infoItemText(it) }
    )

    suspend fun filterAndRankStreamItems(
        items: List<StreamInfoItem>,
        targetCountryCode: String,
        mode: CountryFilterMode
    ): CountryFilterResult<StreamInfoItem> = filterAndRankByChannel(
        items = items,
        targetCountryCode = targetCountryCode,
        mode = mode,
        channelUrlOf = { it.uploaderUrl },
        textOf = { "${it.name} ${it.uploaderName.orEmpty()}" }
    )

    /** Resolves countries once for a batch of items and ranks/filters them according to [mode]. */
    suspend fun <T> filterAndRankByChannel(
        items: List<T>,
        targetCountryCode: String,
        mode: CountryFilterMode,
        channelUrlOf: (T) -> String?,
        textOf: (T) -> String
    ): CountryFilterResult<T> {
        if (items.isEmpty() || mode == CountryFilterMode.STANDARD) {
            return CountryFilterResult(items = items)
        }
        val target = targetCountryCode.uppercase(Locale.ROOT)
        val channelUrls = items.mapNotNull { channelUrlOf(it)?.takeIf(String::isNotBlank) }.distinct()
        val resolved = resolveChannelCountries(channelUrls)
        return applyMode(items, target, mode, channelUrlOf, textOf, resolved)
    }

    /**
     * Resolves channel countries once across grouped shelves, applying [mode] per shelf and
     * returning the surviving groups alongside the total filtered-out count.
     */
    suspend fun <G, C> filterAndRankGroupedChannels(
        groups: List<G>,
        targetCountryCode: String,
        mode: CountryFilterMode,
        channelsOf: (G) -> List<C>,
        channelUrlOf: (C) -> String?,
        textOf: (C) -> String,
        rebuildGroup: (G, List<C>) -> G
    ): CountryFilterResult<G> {
        if (groups.isEmpty() || mode == CountryFilterMode.STANDARD) {
            return CountryFilterResult(items = groups)
        }
        val target = targetCountryCode.uppercase(Locale.ROOT)
        val channelUrls = groups.flatMap(channelsOf)
            .mapNotNull { channelUrlOf(it)?.takeIf(String::isNotBlank) }
            .distinct()
        val resolved = resolveChannelCountries(channelUrls)

        var filteredOut = 0
        var verified = 0
        val outGroups = buildList {
            for (group in groups) {
                val res = applyMode(channelsOf(group), target, mode, channelUrlOf, textOf, resolved)
                filteredOut += res.filteredOutCount
                verified += res.verifiedCount
                if (res.items.isNotEmpty()) {
                    add(rebuildGroup(group, res.items))
                }
            }
        }
        return CountryFilterResult(items = outGroups, filteredOutCount = filteredOut, verifiedCount = verified)
    }

    private fun <T> applyMode(
        items: List<T>,
        target: String,
        mode: CountryFilterMode,
        channelUrlOf: (T) -> String?,
        textOf: (T) -> String,
        resolved: Map<String, String?>
    ): CountryFilterResult<T> {
        var verifiedCount = 0
        val qualifiers = qualifiersForFiltering(target)
        val scored = items.mapIndexed { index, item ->
            val url = channelUrlOf(item)?.let(::normalizeChannelKey)
            val resolvedCountry = if (url != null) resolved[url] else null
            val text = textOf(item)
            val scriptMatch = matchesCountrySignals(text, target, qualifiers)
            val tier = when {
                resolvedCountry == target -> {
                    verifiedCount++
                    TIER_EXACT
                }

                resolvedCountry == null && scriptMatch == SignalMatch.EXCLUSIVE -> TIER_SCRIPT_EXCLUSIVE

                resolvedCountry == null && scriptMatch == SignalMatch.STRONG -> TIER_SCRIPT_STRONG

                resolvedCountry == null -> TIER_UNKNOWN

                else -> TIER_MISMATCH
            }
            ScoredItem(item, index, tier)
        }

        if (mode == CountryFilterMode.PREFER_LOCAL) {
            val ranked = scored
                .sortedWith(compareBy<ScoredItem<T>>({ it.tier }, { it.index }))
                .map { it.item }
            return CountryFilterResult(items = ranked, filteredOutCount = 0, verifiedCount = verifiedCount)
        }

        // STRICT_LOCAL: keep only items confirmed from the target country, or matching a
        // country-exclusive script when the creator left About -> Country blank. Any confirmed
        // foreign country or unverified generic-script channel is excluded.
        val strictKept = scored
            .filter { it.tier <= TIER_SCRIPT_EXCLUSIVE }
            .sortedWith(compareBy<ScoredItem<T>>({ it.tier }, { it.index }))
            .map { it.item }
        return CountryFilterResult(
            items = strictKept,
            filteredOutCount = (items.size - strictKept.size).coerceAtLeast(0),
            verifiedCount = verifiedCount
        )
    }

    private suspend fun resolveChannelCountries(urls: List<String>): Map<String, String?> = withContext(Dispatchers.IO) {
        if (urls.isEmpty()) return@withContext emptyMap()
        val results = ConcurrentHashMap<String, String>()
        val missing = mutableListOf<String>()
        val now = System.currentTimeMillis()

        for (rawUrl in urls) {
            val key = normalizeChannelKey(rawUrl)
            val cached = readCached(key, now)
            if (cached != null) {
                results[key] = cached.countryCode ?: NONE_MARKER
            } else {
                missing += rawUrl
            }
        }

        if (missing.isNotEmpty()) {
            val toFetch = missing.take(MAX_CHANNELS_PER_BATCH)
            val semaphore = Semaphore(MAX_CONCURRENT_LOOKUPS)
            withTimeoutOrNull(BATCH_TIMEOUT_MS) {
                coroutineScope {
                    toFetch.map { channelUrl ->
                        async {
                            semaphore.withPermit {
                                val key = normalizeChannelKey(channelUrl)
                                when (val outcome = fetchChannelCountryCode(channelUrl)) {
                                    is CountryLookupResult.Resolved -> {
                                        writeCached(key, outcome.code, System.currentTimeMillis())
                                        results[key] = outcome.code
                                    }

                                    CountryLookupResult.NoCountry -> {
                                        writeCached(key, null, System.currentTimeMillis())
                                        results[key] = NONE_MARKER
                                    }

                                    // Don't persist timeouts or transient errors as NONE_MARKER.
                                    CountryLookupResult.Failed -> results[key] = NONE_MARKER
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
        }

        buildMap {
            for (rawUrl in urls) {
                val key = normalizeChannelKey(rawUrl)
                val value = results[key]
                put(key, if (value == null || value == NONE_MARKER) null else value)
            }
        }
    }

    private sealed interface CountryLookupResult {
        data class Resolved(val code: String) : CountryLookupResult
        data object NoCountry : CountryLookupResult
        data object Failed : CountryLookupResult
    }

    private suspend fun fetchChannelCountryCode(channelUrl: String): CountryLookupResult {
        return withTimeoutOrNull(PER_CHANNEL_TIMEOUT_MS) {
            try {
                val about = ChannelInfo.getAbout(ServiceList.YouTube, channelUrl)
                val code = normalizeCountryNameToCode(about?.country)
                if (code != null) {
                    CountryLookupResult.Resolved(code)
                } else {
                    CountryLookupResult.NoCountry
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                CountryLookupResult.Failed
            }
        } ?: CountryLookupResult.Failed
    }

    private fun readCached(key: String, nowMs: Long): CacheEntry? {
        memoryCache[key]?.let { entry ->
            if (entry.expiresAtMs > nowMs) return entry
            memoryCache.remove(key)
        }
        val raw = prefs.getString(key, null) ?: return null
        val sep = raw.indexOf('|')
        if (sep <= 0) return null
        val codePart = raw.substring(0, sep)
        val expiresAt = raw.substring(sep + 1).toLongOrNull() ?: return null
        if (expiresAt <= nowMs) {
            prefs.edit { remove(key) }
            return null
        }
        val entry = CacheEntry(if (codePart == NONE_MARKER) null else codePart, expiresAt)
        memoryCache[key] = entry
        return entry
    }

    private fun writeCached(key: String, countryCode: String?, nowMs: Long) {
        val ttl = if (countryCode != null) FOUND_TTL_MS else MISSING_TTL_MS
        val entry = CacheEntry(countryCode, nowMs + ttl)
        memoryCache[key] = entry
        prefs.edit {
            putString(key, (countryCode ?: NONE_MARKER) + "|" + entry.expiresAtMs)
        }
    }

    private fun channelUrlOf(item: InfoItem): String? = when (item) {
        is StreamInfoItem -> item.uploaderUrl
        is ChannelInfoItem -> item.url
        is PlaylistInfoItem -> item.uploaderUrl
        else -> null
    }

    private fun infoItemText(item: InfoItem): String = when (item) {
        is StreamInfoItem -> "${item.name} ${item.uploaderName.orEmpty()}"
        is ChannelInfoItem -> "${item.name} ${item.description.orEmpty()}"
        is PlaylistInfoItem -> "${item.name} ${item.uploaderName.orEmpty()}"
        else -> item.name.orEmpty()
    }

    private fun normalizeChannelKey(url: String): String = url.substringBefore('?').substringBefore('#').trimEnd('/')

    private enum class SignalMatch { NONE, STRONG, EXCLUSIVE }

    private fun matchesCountrySignals(
        text: String,
        countryCode: String,
        qualifiers: List<String>
    ): SignalMatch {
        if (text.isBlank()) return SignalMatch.NONE
        val scriptMatch = when (countryCode) {
            "JP" -> if (containsBlock(text, 0x3040..0x30FF)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "KR" -> if (containsBlock(text, 0xAC00..0xD7AF, 0x1100..0x11FF)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "TH" -> if (containsBlock(text, 0x0E00..0x0E7F)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "IL" -> if (containsBlock(text, 0x0590..0x05FF)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "GR" -> if (containsBlock(text, 0x0370..0x03FF)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "GE" -> if (containsBlock(text, 0x10A0..0x10FF)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "AM" -> if (containsBlock(text, 0x0530..0x058F)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "KH" -> if (containsBlock(text, 0x1780..0x17FF)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "LA" -> if (containsBlock(text, 0x0E80..0x0EFF)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "LK" -> if (containsBlock(text, 0x0D80..0x0DFF)) SignalMatch.EXCLUSIVE else SignalMatch.NONE

            "IN" -> if (containsBlock(text, 0x0900..0x0D7F)) SignalMatch.STRONG else SignalMatch.NONE

            "BD" -> if (containsBlock(text, 0x0980..0x09FF)) SignalMatch.STRONG else SignalMatch.NONE

            "NP" -> if (containsBlock(text, 0x0900..0x097F)) SignalMatch.STRONG else SignalMatch.NONE

            "TW", "HK" -> if (containsBlock(text, 0x4E00..0x9FFF)) SignalMatch.STRONG else SignalMatch.NONE

            "RU", "UA", "BY", "KZ", "BG", "RS", "MK" ->
                if (containsBlock(text, 0x0400..0x04FF)) SignalMatch.STRONG else SignalMatch.NONE

            "SA", "EG", "AE", "IQ", "JO", "KW", "LB", "LY", "MA", "OM", "QA", "TN", "YE", "DZ", "BH", "PK" ->
                if (containsBlock(text, 0x0600..0x06FF)) SignalMatch.STRONG else SignalMatch.NONE

            else -> SignalMatch.NONE
        }
        if (scriptMatch != SignalMatch.NONE) return scriptMatch

        val lower = text.lowercase(Locale.ROOT)
        for (qualifier in qualifiers) {
            if (qualifier.length >= 4 && lower.contains(qualifier.lowercase(Locale.ROOT))) {
                return SignalMatch.STRONG
            }
        }
        return SignalMatch.NONE
    }

    private fun qualifiersForFiltering(countryCode: String): List<String> = buildList {
        addAll(COUNTRY_SEARCH_QUALIFIERS[countryCode].orEmpty())
        runCatching {
            Locale.Builder().setRegion(countryCode).build().getDisplayCountry(Locale.ENGLISH)
        }.getOrNull()?.takeIf { it.isNotBlank() }?.let(::add)
    }

    private fun containsBlock(text: String, vararg ranges: IntRange): Boolean {
        for (ch in text) {
            val code = ch.code
            for (range in ranges) {
                if (code in range) return true
            }
        }
        return false
    }

    private data class CacheEntry(val countryCode: String?, val expiresAtMs: Long)
    private data class ScoredItem<T>(val item: T, val index: Int, val tier: Int)

    companion object {
        private const val PREFS_NAME = "channel_country_cache"
        private const val NONE_MARKER = "NONE"
        private const val FOUND_TTL_MS = 30L * 24L * 60L * 60L * 1000L
        private const val MISSING_TTL_MS = 7L * 24L * 60L * 60L * 1000L
        private const val MAX_CHANNELS_PER_BATCH = 60
        private const val MAX_CONCURRENT_LOOKUPS = 10
        private const val PER_CHANNEL_TIMEOUT_MS = 3_000L
        private const val BATCH_TIMEOUT_MS = 9_000L

        private const val TIER_EXACT = 0
        private const val TIER_SCRIPT_EXCLUSIVE = 1
        private const val TIER_SCRIPT_STRONG = 2
        private const val TIER_UNKNOWN = 3
        private const val TIER_MISMATCH = 4

        @Volatile
        private var instance: ChannelCountryResolver? = null

        @JvmStatic
        fun getInstance(context: Context): ChannelCountryResolver = instance ?: synchronized(this) {
            instance ?: ChannelCountryResolver(context).also { instance = it }
        }

        private val COUNTRY_SEARCH_QUALIFIERS: Map<String, List<String>> = mapOf(
            "AE" to listOf("الامارات", "UAE"),
            "AR" to listOf("Argentina"),
            "AT" to listOf("Österreich", "Austria"),
            "AU" to listOf("Australia"),
            "BE" to listOf("België", "Belgium"),
            "BG" to listOf("България", "Bulgaria"),
            "BR" to listOf("Brasil", "Brazil"),
            "CA" to listOf("Canada"),
            "CH" to listOf("Schweiz", "Switzerland"),
            "CL" to listOf("Chile"),
            "CO" to listOf("Colombia"),
            "CZ" to listOf("Česko", "Czech"),
            "DE" to listOf("Deutschland", "Deutsch", "Germany"),
            "DK" to listOf("Danmark", "Dansk", "Denmark"),
            "EG" to listOf("مصر", "Egypt"),
            "ES" to listOf("España", "Spain"),
            "FI" to listOf("Suomi", "Finland"),
            "FR" to listOf("France", "français"),
            "GB" to listOf("UK", "British"),
            "GR" to listOf("Ελλάδα", "Greece"),
            "HK" to listOf("香港", "Hong Kong"),
            "HU" to listOf("Magyar", "Hungary"),
            "ID" to listOf("Indonesia"),
            "IE" to listOf("Ireland"),
            "IL" to listOf("ישראל", "Israel"),
            "IN" to listOf("India", "Hindi"),
            "IT" to listOf("Italia", "Italiano"),
            "JP" to listOf("日本", "Japan"),
            "KR" to listOf("한국", "Korea"),
            "MX" to listOf("México", "Mexico"),
            "MY" to listOf("Malaysia"),
            "NG" to listOf("Nigeria"),
            "NL" to listOf("Nederland", "Nederlandse", "Dutch"),
            "NO" to listOf("Norge", "Norsk", "Norway"),
            "NZ" to listOf("New Zealand"),
            "PE" to listOf("Perú", "Peru"),
            "PH" to listOf("Philippines", "Pinoy"),
            "PK" to listOf("Pakistan"),
            "PL" to listOf("Polska", "Polski", "Poland"),
            "PT" to listOf("Portugal"),
            "RO" to listOf("România", "Romania"),
            "RS" to listOf("Србија", "Serbia"),
            "RU" to listOf("Россия", "Russia"),
            "SA" to listOf("السعودية", "Saudi"),
            "SE" to listOf("Sverige", "Svenska", "Sweden"),
            "SG" to listOf("Singapore"),
            "TH" to listOf("ไทย", "Thailand"),
            "TR" to listOf("Türkiye", "Türkçe", "Turkey"),
            "TW" to listOf("台灣", "Taiwan"),
            "UA" to listOf("Україна", "Ukraine"),
            "US" to listOf("USA", "America"),
            "VN" to listOf("Việt Nam", "Vietnam"),
            "ZA" to listOf("South Africa")
        )

        /**
         * Query terms used to bias YouTube search toward the chosen country when a plain search
         * from a different IP returns global/home-IP results instead.
         */
        fun searchQualifiersFor(countryCode: String, displayName: String): List<String> {
            val upper = countryCode.uppercase(Locale.ROOT)
            val configured = COUNTRY_SEARCH_QUALIFIERS[upper].orEmpty()
            val englishName = runCatching {
                Locale.Builder().setRegion(upper).build().getDisplayCountry(Locale.ENGLISH)
            }.getOrNull()?.takeIf { it.isNotBlank() }
            return (configured + listOfNotNull(displayName.takeIf { it.isNotBlank() }, englishName))
                .distinct()
        }

        private val ENGLISH_COUNTRY_TO_CODE: Map<String, String> by lazy {
            buildMap {
                for (code in Locale.getISOCountries()) {
                    val english = runCatching {
                        Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH)
                    }.getOrDefault("")
                    if (english.isNotBlank()) {
                        put(normalizeName(english), code.uppercase(Locale.ROOT))
                    }
                }
                val aliases = mapOf(
                    "united states" to "US",
                    "united states of america" to "US",
                    "united kingdom" to "GB",
                    "great britain" to "GB",
                    "the netherlands" to "NL",
                    "south korea" to "KR",
                    "korea" to "KR",
                    "republic of korea" to "KR",
                    "russia" to "RU",
                    "russian federation" to "RU",
                    "turkey" to "TR",
                    "türkiye" to "TR",
                    "turkiye" to "TR",
                    "czechia" to "CZ",
                    "czech republic" to "CZ",
                    "taiwan" to "TW",
                    "hong kong" to "HK",
                    "vietnam" to "VN",
                    "viet nam" to "VN",
                    "bosnia & herzegovina" to "BA",
                    "bosnia and herzegovina" to "BA",
                    "north macedonia" to "MK",
                    "macedonia" to "MK",
                    "ivory coast" to "CI",
                    "côte d'ivoire" to "CI",
                    "congo - kinshasa" to "CD",
                    "congo - brazzaville" to "CG",
                    "united arab emirates" to "AE",
                    "uae" to "AE",
                    "palestine" to "PS",
                    "laos" to "LA",
                    "myanmar (burma)" to "MM"
                )
                for ((name, code) in aliases) {
                    put(normalizeName(name), code)
                }
            }
        }

        internal fun normalizeCountryNameToCode(rawCountry: String?): String? {
            val cleaned = rawCountry?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (cleaned.length == 2 && cleaned.all { it in 'A'..'Z' || it in 'a'..'z' }) {
                return cleaned.uppercase(Locale.ROOT)
            }
            return ENGLISH_COUNTRY_TO_CODE[normalizeName(cleaned)]
        }

        private fun normalizeName(value: String): String = value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
    }
}
