package org.schabi.newpipe.localization

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.CountryLocationController
import org.cleanpipe.ui.CountryLocationState
import org.cleanpipe.ui.CountryOption
import org.cleanpipe.ui.countryFlagEmoji
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.util.InfoCache
import org.schabi.newpipe.util.Localization

/**
 * Coordinates the app's content country and location-accuracy preferences across Settings,
 * CleanPipeExtractor, InfoCache, and Compose UI controllers (:home, :search).
 */
class CountryLocationManager private constructor(context: Context) : CountryLocationController {
    private val app = context.applicationContext
    private val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(app)

    private val countryKey = app.getString(R.string.content_country_key)
    private val systemKey = app.getString(R.string.default_localization_key)
    private val enabledKey = app.getString(R.string.country_picker_enabled_key)
    private val modeKey = app.getString(R.string.country_filter_mode_key)
    private val modeDefault = app.getString(R.string.country_filter_mode_default)
    private val matchLanguageKey = app.getString(R.string.country_match_language_key)
    private val anonymousSearchKey = app.getString(R.string.country_anonymous_search_key)

    private val _countryState = MutableStateFlow(buildState())
    override val countryState: StateFlow<CountryLocationState> = _countryState.asStateFlow()

    override fun setEnabled(enabled: Boolean) {
        val previous = prefs.getBoolean(enabledKey, true)
        if (previous == enabled) return
        prefs.edit { putBoolean(enabledKey, enabled) }
        refreshStateAndExtractor(clearCaches = true)
    }

    override fun selectCountry(codeOrNullForSystem: String?) {
        val nextValue = codeOrNullForSystem
            ?.trim()
            ?.uppercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
            ?: systemKey
        val previous = prefs.getString(countryKey, systemKey)
        if (previous == nextValue) {
            refreshStateAndExtractor(clearCaches = false)
            return
        }
        prefs.edit { putString(countryKey, nextValue) }
        refreshStateAndExtractor(clearCaches = true)
    }

    override fun setCountryFilterMode(mode: CountryFilterMode) {
        val previous = prefs.getString(modeKey, modeDefault)
        if (previous == mode.prefValue) return
        prefs.edit { putString(modeKey, mode.prefValue) }
        refreshStateAndExtractor(clearCaches = false)
    }

    override fun setMatchLanguage(enabled: Boolean) {
        val previous = prefs.getBoolean(matchLanguageKey, true)
        if (previous == enabled) return
        prefs.edit { putBoolean(matchLanguageKey, enabled) }
        refreshStateAndExtractor(clearCaches = true)
    }

    override fun setAnonymousSearch(enabled: Boolean) {
        val previous = prefs.getBoolean(anonymousSearchKey, true)
        if (previous == enabled) return
        prefs.edit { putBoolean(anonymousSearchKey, enabled) }
        refreshStateAndExtractor(clearCaches = true)
    }

    fun onPreferencesChanged(clearCaches: Boolean = true) {
        refreshStateAndExtractor(clearCaches = clearCaches)
    }

    private fun refreshStateAndExtractor(clearCaches: Boolean) {
        val state = buildState()
        val loc = Localization.getPreferredLocalization(app)
        val country = ContentCountry(state.effectiveCode)
        NewPipe.setupLocalization(loc, country)
        YoutubeService.setMatchLanguageToCountry(state.matchLanguage)
        YoutubeService.setAnonymousCountrySearch(state.anonymousSearch)
        if (clearCaches) {
            InfoCache.getInstance().clearCache()
            YoutubeService.clearVisitorDataCache()
        }
        _countryState.value = state
    }

    private fun buildState(): CountryLocationState {
        val enabled = prefs.getBoolean(enabledKey, true)
        val storedCountry = prefs.getString(countryKey, systemKey).orEmpty()
        val selectedCode = storedCountry
            .takeIf { it.isNotEmpty() && it != systemKey }
            ?.uppercase(Locale.ROOT)
        val systemCountryCode = Locale.getDefault().country
            .takeIf { it.length == 2 }
            ?.uppercase(Locale.ROOT)
            ?: ContentCountry.DEFAULT.countryCode
        val effectiveCode = selectedCode ?: systemCountryCode
        val displayLocale = Locale.getDefault()
        val displayName = countryDisplayName(effectiveCode, displayLocale)
        val mode = CountryFilterMode.fromPref(prefs.getString(modeKey, modeDefault))
        val matchLanguage = prefs.getBoolean(matchLanguageKey, true)
        val anonymousSearch = prefs.getBoolean(anonymousSearchKey, true)

        return CountryLocationState(
            enabled = enabled,
            selectedCode = selectedCode,
            effectiveCode = effectiveCode,
            displayName = displayName,
            flagEmoji = countryFlagEmoji(effectiveCode),
            mode = mode,
            matchLanguage = matchLanguage,
            anonymousSearch = anonymousSearch,
            options = buildOptions(systemCountryCode, displayLocale)
        )
    }

    private fun buildOptions(systemCountryCode: String, displayLocale: Locale): List<CountryOption> {
        val supported = runCatching {
            ServiceList.YouTube.supportedCountries.map { it.countryCode.uppercase(Locale.ROOT) }
        }.getOrDefault(emptyList())
        val systemName = countryDisplayName(systemCountryCode, displayLocale)
        val systemOption = CountryOption(
            code = systemCountryCode,
            name = systemName,
            flagEmoji = countryFlagEmoji(systemCountryCode),
            isSystem = true
        )
        val entries = supported
            .distinct()
            .map { code ->
                CountryOption(
                    code = code,
                    name = countryDisplayName(code, displayLocale),
                    flagEmoji = countryFlagEmoji(code),
                    isSystem = false
                )
            }
            .sortedBy { it.name.lowercase(displayLocale) }
        return listOf(systemOption) + entries
    }

    private fun countryDisplayName(code: String, locale: Locale): String {
        val name = runCatching {
            Locale.Builder().setRegion(code).build().getDisplayCountry(locale)
        }.getOrDefault("")
        return name.ifBlank { code }
    }

    companion object {
        @Volatile
        private var instance: CountryLocationManager? = null

        @JvmStatic
        fun getInstance(context: Context): CountryLocationManager = instance ?: synchronized(this) {
            instance ?: CountryLocationManager(context).also { instance = it }
        }

        @JvmStatic
        fun syncFromPreferences(context: Context) {
            getInstance(context).refreshStateAndExtractor(clearCaches = false)
        }
    }
}
