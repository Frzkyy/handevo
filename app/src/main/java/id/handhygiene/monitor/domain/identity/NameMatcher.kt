package id.handhygiene.monitor.domain.identity

import id.handhygiene.monitor.domain.model.PersonnelIdentity
import id.handhygiene.monitor.domain.model.PersonnelNameAlias
import id.handhygiene.monitor.domain.model.Profession
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

interface NameMatcher {
    suspend fun findCandidates(
        input: String,
        profession: Profession
    ): IdentityResolutionResult
}

data class IdentityCandidateSource(
    val identity: PersonnelIdentity,
    val aliases: List<PersonnelNameAlias>
)

/**
 * Pure Kotlin conservative name matcher per `docs/09-NAME-IDENTITY-AND-MATCHING.md`,
 * enhanced with search-as-you-type prefix autocomplete (e.g. "dr n" -> "dr. Nurhadi").
 * - Always scoped by [Profession].
 * - Never auto-merges or silently selects an identity.
 * - Stage A: exact normalized display name or confirmed alias match.
 * - Stage B: prefix / token-prefix autocomplete suggestions.
 * - Stage C: fuzzy suggestion ranked with Jaro-Winkler + Levenshtein + token overlap.
 */
class PureKotlinNameMatcher(
    private val normalizer: NameNormalizer,
    private val loadByProfession: suspend (Profession) -> List<IdentityCandidateSource>
) : NameMatcher {

    override suspend fun findCandidates(
        input: String,
        profession: Profession
    ): IdentityResolutionResult {
        val rawTrimmed = input.trim()
        if (rawTrimmed.isEmpty()) return IdentityResolutionResult.BlankInput

        val normalized = normalizer.normalize(rawTrimmed, profession)
        val query = normalized.normalizedKey
        val rawLower = rawTrimmed.lowercase(Locale.ROOT)
            .replace(Regex("['\"`’‘]"), "")
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (query.isBlank() && rawLower.isBlank()) return IdentityResolutionResult.BlankInput

        val pool = loadByProfession(profession)
            .filter { it.identity.profession == profession && it.identity.isActive }

        if (pool.isEmpty()) return IdentityResolutionResult.NoMatch

        // Stage A: Exact normalized matches (display name or confirmed alias)
        val exactMatches = mutableListOf<MatchCandidate>()
        if (query.isNotBlank()) {
            for (source in pool) {
                when {
                    source.identity.normalizedName == query -> {
                        exactMatches.add(
                            MatchCandidate(
                                identity = source.identity,
                                matchType = MatchType.EXACT_DISPLAY_NAME,
                                matchedText = source.identity.displayName,
                                internalScore = 1.0
                            )
                        )
                    }
                    else -> {
                        val aliasMatch = source.aliases.firstOrNull { it.normalizedAlias == query }
                        if (aliasMatch != null) {
                            exactMatches.add(
                                MatchCandidate(
                                    identity = source.identity,
                                    matchType = MatchType.EXACT_ALIAS,
                                    matchedText = aliasMatch.rawAlias,
                                    internalScore = 1.0
                                )
                            )
                        }
                    }
                }
            }
        }

        if (exactMatches.isNotEmpty()) {
            return IdentityResolutionResult.ExactMatches(
                candidates = exactMatches.sortedBy { it.identity.displayName.lowercase(Locale.ROOT) }
            )
        }

        // Stage B: Live prefix / token-prefix autocomplete (e.g. "dr n" -> "dr. Nurhadi")
        val prefixMatches = mutableListOf<MatchCandidate>()
        for (source in pool) {
            val rawDisplayLower = source.identity.displayName.lowercase(Locale.ROOT)
                .replace(Regex("['\"`’‘]"), "")
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val normKey = source.identity.normalizedName
            val normTokens = normKey.split(" ").filter { it.isNotBlank() }
            val aliasKeys = source.aliases.map { it.normalizedAlias }

            val prefixScore = when {
                query.isNotBlank() && normKey.startsWith(query) -> 0.98
                rawLower.isNotBlank() && rawDisplayLower.startsWith(rawLower) -> 0.96
                query.isNotBlank() && aliasKeys.any { it.startsWith(query) } -> 0.95
                query.isNotBlank() && normTokens.any { it.startsWith(query) } -> 0.92
                query.length >= 2 && normKey.contains(query) -> 0.88
                rawLower.length >= 2 && rawDisplayLower.contains(rawLower) -> 0.86
                else -> 0.0
            }

            if (prefixScore > 0.0) {
                prefixMatches.add(
                    MatchCandidate(
                        identity = source.identity,
                        matchType = MatchType.PREFIX_AUTOCOMPLETE,
                        matchedText = source.identity.displayName,
                        internalScore = prefixScore
                    )
                )
            }
        }

        if (prefixMatches.isNotEmpty()) {
            return IdentityResolutionResult.PrefixSuggestions(
                candidates = prefixMatches
                    .sortedWith(
                        compareByDescending<MatchCandidate> { it.internalScore }
                            .thenBy { it.identity.displayName.lowercase(Locale.ROOT) }
                    )
                    .take(MAX_AUTOCOMPLETE_SUGGESTIONS)
            )
        }

        // Stage C: Fuzzy suggestions (require explicit human confirmation)
        val fuzzyMatches = mutableListOf<MatchCandidate>()
        if (query.length >= 2) {
            for (source in pool) {
                val targets = buildList {
                    add(source.identity.normalizedName to source.identity.displayName)
                    source.aliases.forEach { add(it.normalizedAlias to it.rawAlias) }
                }

                var bestScore = 0.0
                var bestText = source.identity.displayName

                for ((targetKey, displayText) in targets) {
                    if (targetKey.isBlank()) continue
                    val score = similarityScore(query, targetKey)
                    if (score > bestScore) {
                        bestScore = score
                        bestText = displayText
                    }
                }

                val threshold = if (query.length <= 4) SHORT_NAME_THRESHOLD else DEFAULT_FUZZY_THRESHOLD
                if (bestScore >= threshold) {
                    fuzzyMatches.add(
                        MatchCandidate(
                            identity = source.identity,
                            matchType = MatchType.FUZZY,
                            matchedText = bestText,
                            internalScore = bestScore
                        )
                    )
                }
            }
        }

        return if (fuzzyMatches.isNotEmpty()) {
            IdentityResolutionResult.FuzzySuggestions(
                candidates = fuzzyMatches
                    .sortedWith(
                        compareByDescending<MatchCandidate> { it.internalScore }
                            .thenBy { it.identity.displayName.lowercase(Locale.ROOT) }
                    )
                    .take(MAX_FUZZY_SUGGESTIONS)
            )
        } else {
            IdentityResolutionResult.NoMatch
        }
    }

    internal fun similarityScore(a: String, b: String): Double {
        if (a == b) return 1.0
        val jw = jaroWinkler(a, b)
        val maxLen = max(a.length, b.length).coerceAtLeast(1)
        val levSim = 1.0 - (levenshtein(a, b).toDouble() / maxLen)
        val tokenSim = tokenOverlap(a, b)
        return max(
            0.65 * jw + 0.35 * levSim,
            tokenSim * 0.90
        )
    }

    internal fun tokenOverlap(a: String, b: String): Double {
        val tokensA = a.split(" ").filter { it.length >= 2 }.toSet()
        val tokensB = b.split(" ").filter { it.length >= 2 }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val shared = tokensA.intersect(tokensB).size
        if (shared == 0) return 0.0
        return shared.toDouble() / min(tokensA.size, tokensB.size)
    }

    internal fun jaroWinkler(s1: String, s2: String): Double {
        if (s1 == s2) return 1.0
        val len1 = s1.length
        val len2 = s2.length
        if (len1 == 0 || len2 == 0) return 0.0

        val matchDistance = max(0, max(len1, len2) / 2 - 1)
        val s1Matches = BooleanArray(len1)
        val s2Matches = BooleanArray(len2)
        var matches = 0

        for (i in 0 until len1) {
            val start = max(0, i - matchDistance)
            val end = min(i + matchDistance + 1, len2)
            for (j in start until end) {
                if (s2Matches[j]) continue
                if (s1[i] != s2[j]) continue
                s1Matches[i] = true
                s2Matches[j] = true
                matches++
                break
            }
        }
        if (matches == 0) return 0.0

        var transpositions = 0
        var k = 0
        for (i in 0 until len1) {
            if (!s1Matches[i]) continue
            while (!s2Matches[k]) k++
            if (s1[i] != s2[k]) transpositions++
            k++
        }

        val m = matches.toDouble()
        val jaro = (m / len1 + m / len2 + (m - transpositions / 2.0) / m) / 3.0

        var prefix = 0
        val maxPrefix = min(4, min(len1, len2))
        for (i in 0 until maxPrefix) {
            if (s1[i] == s2[i]) prefix++ else break
        }
        return jaro + prefix * 0.1 * (1.0 - jaro)
    }

    internal fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)

        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    companion object {
        private const val DEFAULT_FUZZY_THRESHOLD = 0.78
        private const val SHORT_NAME_THRESHOLD = 0.80
        private const val MAX_FUZZY_SUGGESTIONS = 5
        private const val MAX_AUTOCOMPLETE_SUGGESTIONS = 8
    }
}
