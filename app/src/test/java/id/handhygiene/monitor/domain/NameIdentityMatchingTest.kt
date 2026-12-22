package id.handhygiene.monitor.domain

import id.handhygiene.monitor.domain.identity.DefaultNameNormalizer
import id.handhygiene.monitor.domain.identity.IdentityCandidateSource
import id.handhygiene.monitor.domain.identity.IdentityResolutionResult
import id.handhygiene.monitor.domain.identity.MatchType
import id.handhygiene.monitor.domain.identity.PureKotlinNameMatcher
import id.handhygiene.monitor.domain.model.PersonnelIdentity
import id.handhygiene.monitor.domain.model.PersonnelNameAlias
import id.handhygiene.monitor.domain.model.Profession
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.UUID

class NameIdentityMatchingTest {

    private val normalizer = DefaultNameNormalizer()
    private val now = Instant.parse("2026-12-21T03:00:00Z")

    private fun person(
        name: String,
        profession: Profession,
        isActive: Boolean = true
    ): PersonnelIdentity = PersonnelIdentity(
        id = UUID.randomUUID(),
        displayName = name,
        normalizedName = normalizer.normalize(name, profession).normalizedKey,
        profession = profession,
        isActive = isActive,
        createdAt = now,
        updatedAt = now
    )

    private fun alias(person: PersonnelIdentity, raw: String): PersonnelNameAlias = PersonnelNameAlias(
        id = UUID.randomUUID(),
        personnelId = person.id,
        rawAlias = raw,
        normalizedAlias = normalizer.normalize(raw, person.profession).normalizedKey,
        createdAt = now
    )

    @Test
    fun doctorTitleVariantsNormalizeToSameKey() {
        val variants = listOf("dr. Nadin", "Dr.Nadin", "dokter nadin", "NADIN", "  Dr.   Nadin. ")
        val keys = variants.map { normalizer.normalize(it, Profession.DOCTOR).normalizedKey }.toSet()
        assertEquals(setOf("nadin"), keys)
    }

    @Test
    fun nonDoctorDoesNotStripDoctorTitleOrArbitraryWords() {
        assertEquals("dr nadin", normalizer.normalize("dr. Nadin", Profession.NURSE).normalizedKey)
        // Actual name token must not be removed when it's the only token.
        assertEquals("dokter", normalizer.normalize("dokter", Profession.DOCTOR).normalizedKey)
    }

    @Test
    fun unicodeAndPunctuationAreNormalized() {
        // Fullwidth latin letters NFKC normalize to ASCII
        val result = normalizer.normalize("Ｄｒ．　Ｎａｄｉｎ!", Profession.DOCTOR)
        assertEquals("nadin", result.normalizedKey)
    }

    @Test
    fun professionScopingPreventsCrossProfessionMatches() = runTest {
        val doctorNadin = person("dr. Nadin", Profession.DOCTOR)
        val matcher = PureKotlinNameMatcher(normalizer) { prof ->
            if (prof == Profession.DOCTOR) {
                listOf(IdentityCandidateSource(doctorNadin, emptyList()))
            } else emptyList()
        }

        val nurseQuery = matcher.findCandidates("Nadin", Profession.NURSE)
        assertTrue(nurseQuery is IdentityResolutionResult.NoMatch)

        val doctorQuery = matcher.findCandidates("dokter nadin", Profession.DOCTOR)
        assertTrue(doctorQuery is IdentityResolutionResult.ExactMatches)
        val exact = doctorQuery as IdentityResolutionResult.ExactMatches
        assertEquals(1, exact.candidates.size)
        assertEquals(doctorNadin.id, exact.candidates.first().identity.id)
    }

    @Test
    fun exactAliasMatchIsReturnedWithinSameProfession() = runTest {
        val drSiti = person("dr. Siti Rahma", Profession.DOCTOR)
        val sources = listOf(IdentityCandidateSource(drSiti, listOf(alias(drSiti, "dokter rahma"))))
        val matcher = PureKotlinNameMatcher(normalizer) { sources }

        val result = matcher.findCandidates("dr. Rahma", Profession.DOCTOR)
        assertTrue(result is IdentityResolutionResult.ExactMatches)
        val match = (result as IdentityResolutionResult.ExactMatches).candidates.single()
        assertEquals(drSiti.id, match.identity.id)
        assertEquals(MatchType.EXACT_ALIAS, match.matchType)
    }

    @Test
    fun multipleExactMatchesRequireUserChoice() = runTest {
        val budi1 = person("Budi Santoso", Profession.NURSE)
        val budi2 = person("Budi Santoso", Profession.NURSE)
        val matcher = PureKotlinNameMatcher(normalizer) {
            listOf(
                IdentityCandidateSource(budi1, emptyList()),
                IdentityCandidateSource(budi2, emptyList())
            )
        }

        val result = matcher.findCandidates("budi santoso", Profession.NURSE)
        assertTrue(result is IdentityResolutionResult.ExactMatches)
        assertEquals(2, (result as IdentityResolutionResult.ExactMatches).candidates.size)
    }

    @Test
    fun fuzzySuggestionNeverReturnsAsExactMatch() = runTest {
        val drNadin = person("dr. Nadin", Profession.DOCTOR)
        val matcher = PureKotlinNameMatcher(normalizer) {
            listOf(IdentityCandidateSource(drNadin, emptyList()))
        }

        val result = matcher.findCandidates("dr. Nadn", Profession.DOCTOR)
        assertTrue(result is IdentityResolutionResult.FuzzySuggestions)
        val candidate = (result as IdentityResolutionResult.FuzzySuggestions).candidates.first()
        assertEquals(MatchType.FUZZY, candidate.matchType)
        assertEquals(drNadin.id, candidate.identity.id)
    }

    @Test
    fun blankInputReturnsBlankInputResult() = runTest {
        val matcher = PureKotlinNameMatcher(normalizer) { emptyList() }
        assertTrue(matcher.findCandidates("   ", Profession.NURSE) is IdentityResolutionResult.BlankInput)
    }

    @Test
    fun prefixAutocompleteFindsDrNurhadiWhenTypingDrN() = runTest {
        val drNurhadi = person("dr. Nurhadi", Profession.DOCTOR)
        val drNadia = person("dr. Nadia Putri", Profession.DOCTOR)
        val matcher = PureKotlinNameMatcher(normalizer) {
            listOf(
                IdentityCandidateSource(drNurhadi, emptyList()),
                IdentityCandidateSource(drNadia, emptyList())
            )
        }

        val result = matcher.findCandidates("dr n", Profession.DOCTOR)
        assertTrue(result is IdentityResolutionResult.PrefixSuggestions)
        val candidates = (result as IdentityResolutionResult.PrefixSuggestions).candidates
        assertEquals(2, candidates.size)
        assertTrue(candidates.all { it.matchType == MatchType.PREFIX_AUTOCOMPLETE })
        assertTrue(candidates.any { it.identity.id == drNurhadi.id })
    }

    @Test
    fun inactivePersonnelExcludedFromActiveSuggestions() = runTest {
        val inactive = person("dr. Lama", Profession.DOCTOR, isActive = false)
        val matcher = PureKotlinNameMatcher(normalizer) {
            listOf(IdentityCandidateSource(inactive, emptyList()))
        }
        assertTrue(matcher.findCandidates("dr. Lama", Profession.DOCTOR) is IdentityResolutionResult.NoMatch)
    }
}
