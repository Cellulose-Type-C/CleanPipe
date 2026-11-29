package org.cleanpipe.ui

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * How strictly video feeds and search results should enforce the chosen content country.
 */
enum class CountryFilterMode(val prefValue: String) {
    /** Passes YouTube's {@code gl} parameter only. */
    STANDARD("standard"),

    /** Keeps all results and ranks creators from the chosen country first. */
    PREFER_LOCAL("prefer"),

    /** Keeps videos verified (or strongly matched) as belonging to the chosen country. */
    STRICT_LOCAL("strict");

    companion object {
        fun fromPref(value: String?): CountryFilterMode =
            entries.firstOrNull { it.prefValue == value } ?: STRICT_LOCAL
    }
}

/** One selectable country entry in the country picker sheet. */
@Immutable
data class CountryOption(
    val code: String,
    val name: String,
    val flagEmoji: String,
    val isSystem: Boolean = false
)

/** Snapshot of the active content country and location accuracy preferences. */
@Immutable
data class CountryLocationState(
    val enabled: Boolean = false,
    /** Null when following the device system locale; otherwise the explicit ISO-3166 alpha-2 code. */
    val selectedCode: String?,
    val effectiveCode: String,
    val displayName: String,
    val flagEmoji: String,
    val mode: CountryFilterMode = CountryFilterMode.STRICT_LOCAL,
    val matchLanguage: Boolean = true,
    val anonymousSearch: Boolean = true,
    val options: List<CountryOption> = emptyList()
) {
    companion object {
        val DEFAULT = CountryLocationState(
            enabled = false,
            selectedCode = null,
            effectiveCode = "GB",
            displayName = "United Kingdom",
            flagEmoji = countryFlagEmoji("GB")
        )
    }
}

/** Result of ranking or filtering a page of items for the active country. */
@Immutable
data class CountryFilterResult<T>(
    val items: List<T>,
    val filteredOutCount: Int = 0,
    val verifiedCount: Int = 0
)

/** Shared contract allowing feature modules (:home, :search) to read and change location state. */
interface CountryLocationController {
    val countryState: StateFlow<CountryLocationState>
    fun setEnabled(enabled: Boolean) {}
    fun selectCountry(codeOrNullForSystem: String?)
    fun setCountryFilterMode(mode: CountryFilterMode)
    fun setMatchLanguage(enabled: Boolean)
    fun setAnonymousSearch(enabled: Boolean)

    object NoOp : CountryLocationController {
        override val countryState: StateFlow<CountryLocationState> =
            MutableStateFlow(CountryLocationState.DEFAULT)

        override fun setEnabled(enabled: Boolean) = Unit
        override fun selectCountry(codeOrNullForSystem: String?) = Unit
        override fun setCountryFilterMode(mode: CountryFilterMode) = Unit
        override fun setMatchLanguage(enabled: Boolean) = Unit
        override fun setAnonymousSearch(enabled: Boolean) = Unit
    }
}

/** Converts an uppercase ISO-3166 alpha-2 country code to its regional-indicator flag emoji. */
fun countryFlagEmoji(countryCode: String): String {
    if (countryCode.length != 2) return "\uD83C\uDF10"
    val first = countryCode[0].uppercaseChar()
    val second = countryCode[1].uppercaseChar()
    if (first !in 'A'..'Z' || second !in 'A'..'Z') return "\uD83C\uDF10"
    return regionalIndicator(first) + regionalIndicator(second)
}

private fun regionalIndicator(letter: Char): String {
    val codePoint = 0x1F1E6 + (letter - 'A')
    val offset = codePoint - 0x10000
    val high = ((offset ushr 10) + 0xD800).toChar()
    val low = ((offset and 0x3FF) + 0xDC00).toChar()
    return "$high$low"
}
