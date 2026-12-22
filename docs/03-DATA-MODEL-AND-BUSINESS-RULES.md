# Data Model and Business Rules

## 1. Core entities

The data model must distinguish an observation's required profession from the optional identity of the observed person.

### PersonnelIdentity

A named or otherwise recognized individual. A record is created only when the observer chooses to identify/remember a person.

```text
PersonnelIdentity
-----------------
id: UUID (PK)
displayName: String
profession: Profession
professionDetail: String?
isActive: Boolean
createdAt: Instant
updatedAt: Instant
```

A PersonnelIdentity must have a non-empty display name. Do not create a placeholder identity for anonymous observations.

### PersonnelNameAlias

Stores alternate spellings that have been confirmed by the observer to refer to the same person.

```text
PersonnelNameAlias
------------------
id: UUID (PK)
personnelId: UUID (FK)
rawAlias: String
normalizedAlias: String
createdAt: Instant
```

Aliases are scoped to the associated identity and profession. Keep the original raw alias for traceability. Enforce uniqueness carefully: the same normalized alias may be ambiguous if multiple real people share a name, so do not impose a global unique constraint that blocks legitimate people.

### Observation

```text
Observation
-----------
id: UUID (PK)
personnelId: UUID? (nullable FK)
profession: Profession (required snapshot)
professionDetail: String?
observedNameInput: String? (raw text entered by observer)
observedAt: Instant
moment: WhoMoment
handHygienePerformed: Boolean
method: HandHygieneMethod
glovesUsed: GloveUsage
notes: String?
createdAt: Instant
updatedAt: Instant
```

`personnelId` is nullable. If the observer does not know or does not want to enter a name, save the observation with `personnelId = null` and `observedNameInput = null`. The profession remains mandatory.

Enums:

```kotlin
enum class Profession {
    DOCTOR,
    NURSE,
    STUDENT,
    OTHER
}

enum class WhoMoment {
    BEFORE_PATIENT_CONTACT,
    BEFORE_CLEAN_ASEPTIC_PROCEDURE,
    AFTER_BODY_FLUID_EXPOSURE_RISK,
    AFTER_PATIENT_CONTACT,
    AFTER_PATIENT_SURROUNDINGS
}

enum class HandHygieneMethod {
    ALCOHOL_BASED_HANDRUB,
    SOAP_AND_WATER,
    NOT_APPLICABLE
}

enum class GloveUsage {
    YES,
    NO,
    NOT_APPLICABLE
}
```

Use stable enum converters or persisted codes. Do not rely on enum ordinal values as permanent database identifiers.

## 2. Relationship

A PersonnelIdentity has zero or many linked Observations. An Observation may have no linked PersonnelIdentity. Every Observation has its own required profession snapshot so that anonymous observations and historical reporting remain valid.

Personnel deactivation must not cascade-delete observations. The profession stored on the observation is the profession used for reporting that observation; do not silently rewrite historical profession snapshots when an identity profile changes.

## 3. Compliance calculation

Initial proposed formula:

```text
Compliance (%) =
(compliant opportunities / valid observed opportunities) * 100
```

For the initial model:
- `handHygienePerformed = true` means compliant, provided the method is valid.
- `handHygienePerformed = false` means non-compliant.
- Invalid or incomplete records must be rejected before persistence, not quietly counted.
- If denominator is zero, return a well-defined empty/zero state; never NaN or Infinity.

**Clinical approval required:** the PPI team must confirm that this is the correct operational definition for the hospital's observation and reporting protocol. Do not independently introduce exclusions or change denominators.

## 4. Aggregation

All dashboard and report calculations must call the same domain calculation implementation or shared query specification.

Profession compliance:

```text
sum(compliant observations for profession)
/
sum(valid opportunities for profession)
* 100
```

Moment compliance:

```text
compliant observations for moment
/
valid opportunities for moment
* 100
```

Do not average individual percentages unless a report explicitly asks for an unweighted mean and labels it accordingly.

Method distribution must clearly define its denominator. Recommended initial definition:
- Handrub share = handrub actions / all performed hand hygiene actions.
- Soap-and-water share = soap-and-water actions / all performed hand hygiene actions.

Glove usage distribution denominator should be all observations with a recorded Yes/No glove value; exclude Not Applicable and disclose this rule.

## 5. Validation

- A PersonnelIdentity display name must not be blank.
- Profession must be valid and is required on every Observation.
- Observation may reference an existing PersonnelIdentity or have a null personnelId when the name is unknown/omitted.
- If personnelId is present, the selected identity must exist and be active at the time of recording, unless the observer is explicitly selecting a historical identity under an approved workflow.
- Moment must be one of five valid values.
- Performed = true requires handrub or soap-and-water.
- Performed = false requires NOT_APPLICABLE method.
- Notes have a reasonable maximum length.
- Timestamp must be valid.
- Glove usage must be a valid enum.

## 6. Data retention and deletion

- Date changes never delete data.
- Personnel deactivation preserves history.
- Observation edits update the same ID.
- Any deletion must require confirmation.
- Prefer an undo or soft-delete strategy if practical.
- Do not implement automatic retention cleanup without explicit approval.
- Backup and restore must preserve IDs and relationships.

## 7. Name matching safety

Follow `09-NAME-IDENTITY-AND-MATCHING.md`.

- Store the exact text entered by the observer separately from normalized matching keys.
- Normalize common titles, punctuation, spacing, and case for matching.
- Keep confirmed alternate spellings as aliases.
- Exact normalized alias matches may be offered as a direct candidate, but if more than one identity matches, ask the observer to choose.
- Fuzzy matches are suggestions only and always require explicit confirmation.
- Never auto-merge two identity records based only on similar names.
- Matching must be scoped by profession.
- The observer must always have a simple “Nama tidak diketahui / Lewati nama” path.
