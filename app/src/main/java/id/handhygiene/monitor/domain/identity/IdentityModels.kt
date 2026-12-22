package id.handhygiene.monitor.domain.identity

import id.handhygiene.monitor.domain.model.PersonnelIdentity

enum class MatchType {
    EXACT_DISPLAY_NAME,
    EXACT_ALIAS,
    PREFIX_AUTOCOMPLETE,
    FUZZY
}

data class MatchCandidate(
    val identity: PersonnelIdentity,
    val matchType: MatchType,
    val matchedText: String,
    /** Internal ranking score only; must never be displayed in user-facing UI. */
    val internalScore: Double
)

sealed interface IdentityResolutionResult {
    data object BlankInput : IdentityResolutionResult

    data class ExactMatches(
        val candidates: List<MatchCandidate>
    ) : IdentityResolutionResult

    /** Live search-style suggestions (e.g. typing "dr n" surfaces "dr. Nurhadi"). */
    data class PrefixSuggestions(
        val candidates: List<MatchCandidate>
    ) : IdentityResolutionResult

    data class FuzzySuggestions(
        val candidates: List<MatchCandidate>
    ) : IdentityResolutionResult

    data object NoMatch : IdentityResolutionResult
}
