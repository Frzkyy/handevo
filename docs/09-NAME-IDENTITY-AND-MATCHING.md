# Optional Person Name and Identity Matching

## 1. Purpose

Observers may not know the name of the person being observed. Therefore:

- Profession is mandatory for every observation.
- Person name is optional.
- An observation can be saved without a name.
- When a name is supplied, the application should help the observer recognize a previously recorded person despite common typing differences.

This feature must be invisible in its technical complexity. The observer should not need to understand normalization, aliases, or fuzzy matching.

## 2. User-facing behavior

The monitoring form must show:

**Profesi (wajib)**
Select Dokter, Perawat, Mahasiswa, or Profesi Lainnya.

**Nama orang (opsional)**
Helper: “Tidak tahu namanya? Lewati saja.”

When the observer types a name:
- Search saved identities in the selected profession.
- Show exact normalized matches first.
- Show possible fuzzy matches separately with wording such as “Mungkin orang yang sama?”
- Each suggestion displays the saved display name and profession.
- The observer must tap a suggestion to confirm it is the same person.
- Provide “Bukan orang ini” / “Catat sebagai orang baru”.
- Provide a clear “Lewati nama” action at all times.

Do not display technical terms, percentages, match scores, or algorithm names.

## 3. Normalization pipeline

Keep both the original input and normalized search key. Never replace the raw input with normalized text.

Suggested deterministic normalization:

1. Unicode normalize (NFKC).
2. Trim leading/trailing whitespace.
3. Convert to lowercase using locale-independent rules.
4. Remove or standardize punctuation and repeated whitespace.
5. Normalize common professional titles as prefixes, for example:
   - `dr`, `dr.`, `dokter` → title token `doctor`
   - `ns`, `ners` should only be normalized if the hospital confirms the local title convention.
6. Remove recognized title tokens from the name comparison key, while retaining profession as a separate required field.
7. Normalize whitespace between remaining name tokens.

Examples that should produce the same normalized name key, when profession is Dokter:

- `dr. Nadin`
- `Dr.Nadin`
- `dokter nadin`
- `NADIN`

Expected normalized name key: `nadin`.

Do not blindly remove arbitrary words. Maintain a small, explicit, testable title dictionary. Do not remove a token if it could be part of the person's actual name without a clear title-prefix rule.

## 4. Matching stages

Use a conservative multi-stage process:

### Stage A — Exact normalized match

Compare the normalized input against:
- The person's normalized display name.
- All confirmed normalized aliases.

Restrict candidates to the selected profession.

If exactly one identity matches, present it as the clear suggested match and ask for confirmation before linking the observation.

If multiple identities match, show all candidates and require the observer to choose. Never select the first record automatically.

### Stage B — Fuzzy candidate suggestions

If no exact match exists, rank possible candidates within the same profession using a combination of:
- Jaro-Winkler similarity for short personal names and prefix/typing variations.
- Levenshtein edit distance as a secondary signal for small spelling errors.
- Token comparison for multi-word names, if implemented.

Do not treat a fuzzy score as proof of identity. Thresholds must be calibrated with representative Indonesian names and real observer typing examples. Do not invent a universal threshold and automatically merge identities.

Fuzzy matches are suggestions only. The observer must explicitly confirm “Ya, orang ini”.

### Stage C — New identity or anonymous observation

If no suggestion is correct:
- If the observer knows the name and chooses “Catat sebagai orang baru”, create a new identity and save the entered name as its initial display name/alias.
- If the observer does not know the name, choose “Lewati nama” and save the observation with a null personnel identity.
- Do not create repeated placeholder identities named “Unknown”, “Tidak diketahui”, or “Anonymous”.

## 5. Alias learning

When the observer confirms that an entered variant belongs to an existing identity:
- Save the raw variant as a confirmed alias.
- Save its normalized alias key.
- Associate it with the selected identity.
- Avoid inserting duplicate aliases for the same identity and normalized key.
- Preserve the original raw alias for audit/debugging where appropriate.

This makes future matching easier without requiring the observer to maintain a dictionary.

## 6. Data integrity and safety

- Profession is a required matching scope and is stored on every observation as a snapshot.
- Identity linkage is optional.
- Never auto-merge identities based solely on fuzzy similarity.
- Never merge two existing identities automatically.
- If two people share the same name and profession, keep them as separate identities and ask the observer to choose.
- Do not use patient information, room numbers, or other sensitive patient data as matching attributes.
- Provide a way to correct a mistaken identity link, with confirmation and appropriate audit behavior.
- Identity edits must not rewrite the raw name text stored on past observations.
- Historical observation profession snapshots must not silently change when an identity profile is edited.

## 7. Suggested implementation modules

Keep matching logic modular and independently testable:

```text
domain/
└── identity/
    ├── NameNormalizer.kt
    ├── NameMatcher.kt
    ├── MatchCandidate.kt
    ├── NameAlias.kt
    └── IdentityResolutionResult.kt
```

Suggested interfaces:

```kotlin
interface NameNormalizer {
    fun normalize(input: String, profession: Profession): NormalizedName
}

interface NameMatcher {
    suspend fun findCandidates(
        input: String,
        profession: Profession
    ): IdentityResolutionResult
}
```

The implementation may use pure Kotlin algorithms or a small maintained library. Do not add a large dependency for a simple matching task without justification.

## 8. UX language

Use Indonesian, simple wording:

- “Nama orang (opsional)”
- “Tidak tahu namanya? Lewati saja.”
- “Mungkin orang yang sama?”
- “Ya, orang ini”
- “Bukan orang ini”
- “Catat sebagai orang baru”
- “Lewati nama”

Never show:
- “Jaro-Winkler”
- “Levenshtein”
- “Fuzzy threshold”
- “Entity resolution”
- Raw match percentages

## 9. Required tests

Normalization:
- `dr. Nadin` equals `Dr.Nadin`.
- `dokter nadin` equals `NADIN` for the Doctor profession.
- Extra spaces and punctuation are handled.
- Unicode normalization is handled.
- Actual name tokens are not accidentally removed.
- Similar names with different spelling are not treated as exact matches.

Matching:
- Exact alias match within the same profession.
- Same name in different professions does not cross-match.
- Multiple exact candidates require user choice.
- Fuzzy candidate requires explicit confirmation.
- No candidate permits creating a new identity or saving anonymously.
- Confirming a variant stores an alias.
- Anonymous observation saves with null identity and required profession.
- A fuzzy match never silently links or merges identities.

## 10. Performance

The initial registry is small (approximately eight people), so a straightforward in-memory candidate comparison after a profession-scoped database query is sufficient. Keep the module scalable and testable, but do not introduce a search server or complex indexing system prematurely. SQLite FTS is not required for this small fuzzy-name matching use case.
