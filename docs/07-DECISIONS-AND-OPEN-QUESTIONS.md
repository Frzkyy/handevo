# Decisions and Open Questions

Keep this document updated. Do not silently resolve clinical or product ambiguities.

## Confirmed baseline decisions

| Topic | Current decision |
|---|---|
| Platform | Android |
| App mode | Offline-first |
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Database | Room / SQLite |
| Personnel count | Dynamic; initially around eight |
| Observation profession | Required on every observation |
| Observed person's name | Optional; anonymous observations allowed |
| Name matching | Normalization + aliases + fuzzy suggestions with explicit human confirmation |
| Observation model | One row per observed opportunity |
| WHO Moments | Five categories |
| Daily reset | Date-filtered view only; never delete history |
| Reporting | XLSX workbook |
| Patient identifiers | Must not be collected |
| Initial UI language | Indonesian |

## Open questions requiring owner/stakeholder confirmation

The following remain open for hospital/PPI validation before clinical production use. Interim engineering defaults are recorded in the change log below so development can proceed without blocking.

1. **Single device or multiple devices?** Initial design assumes one primary device. Multi-device synchronization is out of scope.
2. **Clinical compliance definition:** Confirm with PPI whether every recorded opportunity is the denominator and whether any exclusions apply.
3. **Glove field:** Confirm whether Not Applicable is needed, or whether the hospital requires strictly Yes/No.
4. **Observation editing/deletion:** Who is allowed to edit or delete records? Is an audit trail required?
5. **Report identity:** Does the report need hospital name, unit/ward, observer name, or official logo?
6. **Reporting week:** Confirm whether the week starts Monday.
7. **Time zone:** Asia/Jakarta is the initial expected setting; confirm actual hospital location and policy.
8. **Backup:** Is manual encrypted backup/restore required for the first release?
9. **App lock:** Is PIN or biometric protection required by hospital policy?
10. **Excel layout:** Does the hospital have an existing official report template that must be followed?
11. **Profession changes:** If a person changes role or is recorded under a different profession, should this create a separate identity or update the person's profile? Historical observations must retain their recorded profession snapshot.
12. **Name matching ambiguity:** Confirm whether observers should be allowed to select an existing person from suggestions or always create/confirm identities manually. Baseline design uses suggestions and explicit confirmation.

## Change record

- Date: 2026-12-21
  - Decision: Interim technical & product baseline delegated by repository owner (`"intinya semua di kamu"`):
    - Package name / `applicationId`: `id.handhygiene.monitor`.
    - SDK levels: `minSdk = 26` (native `java.time`), `compileSdk = 35`, `targetSdk = 35`.
    - Dependency injection: lightweight manual `AppContainer` instead of Hilt (keeps build fast, dependencies minimal, APK smaller).
    - Charts: accessible custom Jetpack Compose / Material 3 visual charts (zero extra chart dependency).
    - XLSX export: pure-Kotlin zero-dependency ECMA-376 SpreadsheetML (`.xlsx`) writer using `ZipOutputStream` + XML escaping (avoids heavyweight Apache POI / StAX issues on Android, full styling/freeze-pane/filter/print support).
    - Week start: Monday (`DayOfWeek.MONDAY`). Default time zone: `Asia/Jakarta` (configurable in Settings).
    - Glove usage: `YES`, `NO`, `NOT_APPLICABLE` (matching spec).
    - Observation deletion: confirmation dialog + soft-delete (`deletedAt`) with Undo snackbar (no hard delete).
    - Report identity: optional hospital name, unit/ward, and observer name configurable in Settings and rendered on the Excel summary sheet.
    - App lock & encrypted backup/restore: deferred as post-core hardening items.
  - Approved by: Repository owner (delegated technical & interim defaults; clinical/PPI validation still required before hospital production use).
  - Reason: Unblock Phase 1–5 implementation with minimal, maintainable, offline-first architecture.
  - Affected requirements: `02-ARCHITECTURE.md`, `03-DATA-MODEL-AND-BUSINESS-RULES.md`, `05-REPORTING-AND-EXCEL.md`.
  - Database migration impact: Initial Room schema version 1 includes `deletedAt` nullable column on `observations` for soft-delete/undo.
  - Test impact: Add unit tests for `NameNormalizer`, `NameMatcher`, compliance calculations, period boundaries, and XLSX archive/XML integrity; Room DAO tests.
