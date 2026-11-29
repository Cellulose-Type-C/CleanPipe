package org.cleanpipe.desktop.data

import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.cleanpipe.ui.CountryFilterMode
import org.cleanpipe.ui.CountryLocationController
import org.cleanpipe.ui.CountryLocationState
import org.cleanpipe.ui.CountryOption
import org.cleanpipe.ui.countryFlagEmoji
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeService

/**
 * Coordinates Desktop's content country and location-accuracy preferences across settings,
 * CleanPipeExtractor, metadata caches, and Compose UI controllers (`:home`, `:search`, `:videopage`).
 */
internal class DesktopCountryLocationManager(
    private val settings: DesktopSettingsStore,
    private val onClearCaches: () -> Unit
) : CountryLocationController {

    private val _countryState = MutableStateFlow(buildState())
    override val countryState: StateFlow<CountryLocationState> = _countryState.asStateFlow()

    override fun setEnabled(enabled: Boolean) {
        if (settings.current.countryPickerEnabled == enabled) return
        settings.update { it.copy(countryPickerEnabled = enabled) }
        refreshStateAndExtractor(clearCaches = true)
    }

    override fun selectCountry(codeOrNullForSystem: String?) {
        val nextValue = codeOrNullForSystem
            ?.trim()
            ?.uppercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
            ?: SYSTEM_KEY
        if (settings.current.contentCountry.equals(nextValue, ignoreCase = true)) {
            refreshStateAndExtractor(clearCaches = false)
            return
        }
        settings.update { it.copy(contentCountry = nextValue) }
        refreshStateAndExtractor(clearCaches = true)
    }

    override fun setCountryFilterMode(mode: CountryFilterMode) {
        if (settings.current.countryFilterMode == mode.prefValue) return
        settings.update { it.copy(countryFilterMode = mode.prefValue) }
        refreshStateAndExtractor(clearCaches = false)
    }

    override fun setMatchLanguage(enabled: Boolean) {
        if (settings.current.countryMatchLanguage == enabled) return
        settings.update { it.copy(countryMatchLanguage = enabled) }
        refreshStateAndExtractor(clearCaches = true)
    }

    override fun setAnonymousSearch(enabled: Boolean) {
        if (settings.current.countryAnonymousSearch == enabled) return
        settings.update { it.copy(countryAnonymousSearch = enabled) }
        refreshStateAndExtractor(clearCaches = true)
    }

    fun syncFromSettings(clearCaches: Boolean = false) {
        refreshStateAndExtractor(clearCaches = clearCaches)
    }

    private fun refreshStateAndExtractor(clearCaches: Boolean) {
        val state = buildState()
        val loc = Localization.fromLocalizationCode(settings.current.contentLanguage)
            .orElse(Localization.DEFAULT)
        val country = ContentCountry(state.effectiveCode)
        NewPipe.setupLocalization(loc, country)
        YoutubeService.setMatchLanguageToCountry(state.matchLanguage)
        YoutubeService.setAnonymousCountrySearch(state.anonymousSearch)
        if (clearCaches) {
            onClearCaches()
            YoutubeService.clearVisitorDataCache()
        }
        _countryState.value = state
    }

    private fun buildState(): CountryLocationState {
        val current = settings.current
        val storedCountry = current.contentCountry.trim()
        val selectedCode = storedCountry
            .takeIf { it.isNotEmpty() && !it.equals(SYSTEM_KEY, ignoreCase = true) }
            ?.uppercase(Locale.ROOT)
        val systemCountryCode = Locale.getDefault().country
            .takeIf { it.length == 2 }
            ?.uppercase(Locale.ROOT)
            ?: ContentCountry.DEFAULT.countryCode
        val effectiveCode = selectedCode ?: systemCountryCode
        val displayLocale = Locale.getDefault()

        return CountryLocationState(
            enabled = current.countryPickerEnabled,
            selectedCode = selectedCode,
            effectiveCode = effectiveCode,
            displayName = countryDisplayName(effectiveCode, displayLocale),
            flagEmoji = countryFlagEmoji(effectiveCode),
            mode = CountryFilterMode.fromPref(current.countryFilterMode),
            matchLanguage = current.countryMatchLanguage,
            anonymousSearch = current.countryAnonymousSearch,
            options = buildOptions(systemCountryCode, displayLocale)
        )
    }

    private fun buildOptions(systemCountryCode: String, displayLocale: Locale): List<CountryOption> {
        val supported = runCatching {
            ServiceList.YouTube.supportedCountries.map { it.countryCode.uppercase(Locale.ROOT) }
        }.getOrDefault(emptyList())
        val systemOption = CountryOption(
            code = systemCountryCode,
            name = countryDisplayName(systemCountryCode, displayLocale),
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
        const val SYSTEM_KEY = "SYSTEM"
    }
}
