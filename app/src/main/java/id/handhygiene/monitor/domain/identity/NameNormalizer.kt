package id.handhygiene.monitor.domain.identity

import id.handhygiene.monitor.domain.model.Profession
import java.text.Normalizer
import java.util.Locale

data class NormalizedName(
    val rawInput: String,
    val normalizedKey: String,
    val extractedTitle: String? = null
)

interface NameNormalizer {
    fun normalize(input: String, profession: Profession): NormalizedName
}

/**
 * Deterministic normalization pipeline per `docs/09-NAME-IDENTITY-AND-MATCHING.md`:
 * 1. Unicode NFKC normalization
 * 2. Trim whitespace
 * 3. Locale-independent lowercase
 * 4. Standardize punctuation & repeated whitespace
 * 5. Strip only explicit, profession-scoped title prefixes (never arbitrary words)
 * 6. Normalize remaining whitespace between tokens
 */
class DefaultNameNormalizer : NameNormalizer {

    override fun normalize(input: String, profession: Profession): NormalizedName {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return NormalizedName(rawInput = input, normalizedKey = "", extractedTitle = null)
        }

        // Step 1: NFKC normalize
        val nfkc = Normalizer.normalize(trimmed, Normalizer.Form.NFKC)
        // Step 3: locale-independent lowercase
        val lower = nfkc.lowercase(Locale.ROOT)
        // Step 4: turn punctuation separators (.,;:/-_ etc.) into spaces, strip apostrophes/quotes
        val cleaned = lower
            .replace(Regex("['\"`’‘]"), "")
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (cleaned.isEmpty()) {
            return NormalizedName(rawInput = input, normalizedKey = "", extractedTitle = null)
        }

        val tokens = cleaned.split(" ").toMutableList()
        var extractedTitle: String? = null

        // Step 5–6: strip explicit title prefixes only when at least one name token remains
        val titlePrefixes = titleDictionaryFor(profession)
        while (tokens.size > 1 && tokens.first() in titlePrefixes) {
            if (extractedTitle == null) {
                extractedTitle = titlePrefixes[tokens.first()]
            }
            tokens.removeAt(0)
        }

        return NormalizedName(
            rawInput = trimmed,
            normalizedKey = tokens.joinToString(" "),
            extractedTitle = extractedTitle
        )
    }

    private fun titleDictionaryFor(profession: Profession): Map<String, String> = when (profession) {
        Profession.DOCTOR -> mapOf(
            "dr" to "doctor",
            "dokter" to "doctor",
            "drg" to "dentist"
        )
        // Only strip explicit confirmed nursing/student titles? Per spec 09, keep `ns`/`ners`
        // out until confirmed by hospital PPI to avoid over-stripping real names.
        Profession.NURSE -> emptyMap()
        Profession.STUDENT -> emptyMap()
        Profession.OTHER -> emptyMap()
    }
}
