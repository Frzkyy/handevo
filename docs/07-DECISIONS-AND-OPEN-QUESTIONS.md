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

- Date: 2026-12-23
  - Decision: UX & Availability revisions (`v1.1.0`, Room schema v2) requested by repository owner:
    - Added accessible **Donut/Pie charts** (Compliance, Method, Gloves) and **Trend Line + Area chart** to the Dashboard.
    - Upgraded Name Matching with **search-as-you-type prefix autocomplete** (`"dr n"` → `"dr. Nurhadi"`), while preventing partial prefixes from polluting `personnel_name_aliases`.
    - Upgraded Monitoring Step 3 to a **multi-moment WHO checklist** (`Pilih semua` / `Hapus semua`, atomic batch save linked via `batch_id`, preserving 1-row-per-opportunity invariant). Unchecked moments default to Non-Compliant (5-rule evaluation), with an explicit toggle to omit unchecked moments if desired.
    - Relabeled `HandHygieneMethod.NOT_APPLICABLE` to **`Tidak ada`** and enforced: ≥1 moment checked requires Handrub or Sabun dan air; 0 moments checked allows blank / `[Tidak ada]`.
    - Added mandatory pre-save **Recapitulation Confirmation Dialog** showing every checked/unchecked item before writing to SQLite.
    - Strengthened Availability: enabled SQLite **WAL mode**, explicit `MIGRATION_1_2` (no destructive migration), and **full offline JSON Backup & non-destructive Restore** with SHA-256 checksum verification + database health status in Settings.
  - Approved by: Repository owner.
  - Affected requirements: `01-PRODUCT-REQUIREMENTS.md`, `03-DATA-MODEL-AND-BUSINESS-RULES.md`, `04-UI-UX-SPECIFICATION.md`, `09-NAME-IDENTITY-AND-MATCHING.md`.
  - Database migration impact: Room schema v1 → v2 adds nullable `batch_id` column and `index_observations_batch_id`.
  - Test impact: 27/27 unit tests passing (including `BackupCodecTest`, prefix autocomplete tests, and multi-moment validation tests).

- Date: 2026-12-23
  - Decision: Branding update (`Handevo`, `v1.4.0`, `versionCode: 5`) and strict **5/5 session compliance rule**:
    - App display name changed to **Handevo** (`Hand Evaluation`).
    - About dialog updated: author **Said Fairuz Zacky**, initial purpose **Untuk RSUD Indrasari Rengat**, current version and build number.
    - Fixed ×5 inflation in Dashboard, Monitoring today counter, History summary, and Excel summary by grouping rows sharing a `batch_id` into one `EvaluationSession` (1 recorded evaluation = 1 count, not 5).
    - Strict compliance rule for batch evaluations: **Patuh (Compliant) ONLY when 5/5 WHO Moments are complied with**. `4/5`, `3/5`, `2/5`, `1/5`, or `0/5` — regardless of hand sanitizer or gloves — is **Tidak Patuh (Non-Compliant)**.
    - Legacy single-row observations without `batch_id` remain supported via individual `isCompliant`.
  - Approved by: Repository owner (Said Fairuz Zacky).
  - Affected requirements: `01-PRODUCT-REQUIREMENTS.md`, `03-DATA-MODEL-AND-BUSINESS-RULES.md`, `04-UI-UX-SPECIFICATION.md`, `05-REPORTING-AND-EXCEL.md`.
  - Database migration impact: None (remains Room schema v2; uses existing `batch_id`).
  - Test impact: Added `strictFiveOfFiveBatchRuleCountsOneSessionNotFive` in `ComplianceAndDatesTest`.

- Date: 2026-12-23
  - Decision: Release polish `v2.0.0` (`versionCode: 6`):
    - Renamed Dashboard KPI label `Total Peluang` → `Total Tenkes`.
    - Removed the hospital-specific purpose line from the About dialog (`Handevo`, version, and `Said Fairuz Zacky` only).
  - Approved by: Repository owner (Said Fairuz Zacky).
  - Database migration impact: None (remains Room schema v2).
  - Test impact: 29/29 unit tests passing.

- Date: 2026-12-24
  - Decision: Clinical rule & UI revision `v2.1.0` (`versionCode: 7`):
    - **Dashboard (Beranda):** Removed Handrub/Soap & Gloves chart sections; replaced all Pie/Donut charts with **vertical labeled Bar Charts** side-by-side with **Trend Line Charts**.
    - **Professions:** Removed `Mahasiswa` (`STUDENT`) from active UI selectors (kept enum value solely for safe decoding of legacy records). Made `professionDetail` **mandatory** whenever `Profesi Lainnya` (`OTHER`) is selected (e.g., `Apoteker`, `CS`, `Labor`), with case-insensitive detailed breakdown in both **Laporan** screen and **Excel Sheet 1 (`Ringkasan`)**.
    - **Monitoring Form (Step 3 revised):** Replaced multi-checkbox + global method/gloves with per-moment selection:
      - M1, M2, M4, M5: `Handwash` / `Handrub` / `Tidak`.
      - M3 (`Setelah risiko cairan tubuh`): `Handwash` / `Handrub` / `Tidak` **AND mandatory** `Sarung tangan` / `Tidak`.
      - Compliance rule: moment is **Patuh** when method is `Handwash` or `Handrub` (not `Tidak`) AND (for M3) gloves = `YES`. Overall session is **Patuh** only when all 5/5 moments are compliant.
    - **Reports UI:** Added the same **Bar Chart + Trend Chart** cards (Total & 5 Momen WHO) and **Profesi Lainnya** sub-profession breakdown directly inside the **Laporan** tab.
  - Approved by: Repository owner (Said Fairuz Zacky).
  - Database migration impact: None (remains Room schema v2; existing columns store per-moment method, gloves, and `profession_detail`).
  - Test impact: Updated `ComplianceAndDatesTest`, `ObservationValidatorTest`, and `XlsxWorkbookWriterTest` to verify M3 mandatory glove compliance, `Profesi Lainnya` mandatory detail & breakdown, and removed `Mahasiswa` from active reports.

- Date: 2026-12-24
  - Decision: Draft/Commit workflow, anonymous Excel reports, and password-gated Debug reset (`v2.2.0`, `versionCode: 8`, Room schema v3):
    - Added dedicated `draft_evaluations` table (`MIGRATION_2_3`, non-destructive) so unsubmitted drafts are **explicitly excluded** from Dashboard charts, Reports, and Excel exports.
    - Manual **`Simpan Draft`** button only (no auto-save), allowing partial evaluations to be paused and resumed in **Riwayat** (`BELUM DISUBMIT • X/5`).
    - **`Submit & Kunci Data`** validates all 5 moments + M3 gloves + `Profesi Lainnya` detail, shows final lock warning in Recap dialog, promotes draft atomically into `observations`, and removes the draft. Committed records in **Riwayat** are locked/read-only (no Edit/Delete buttons).
    - **Anonymous Excel Report**: removed observed personnel `Nama` column & observer name from Excel sheets (`Detail Observasi` and Sheet 3 renamed **`Rekap Profesi`**); reports show professions/sub-professions only.
    - **Debug mode reset**: discreet small button at bottom of **Pengaturan**, gated by password `handevo2026` + final confirmation dialog, permanently clears all tables inside one Room transaction (explicitly requested and approved by owner).
    - Backup format bumped to `v2` (includes `drafts`; backward-compatible with `v1`).
  - Approved by: Repository owner (Said Fairuz Zacky).
  - Database migration impact: Room schema v2 → v3 adds `draft_evaluations` table and indices on `observed_at_epoch_ms` and `updated_at_epoch_ms`.
  - Test impact: Updated `XlsxWorkbookWriterTest` (asserts no personnel/observer names appear) and `BackupCodecTest` (draft round-trip).

- Date: 2026-12-24
  - Decision: UX polish & native Excel charts (`v2.3.0`, `versionCode: 9`):
    - **Catat & Riwayat buttons:** Renamed to **`Simpan Sementara`** (larger primary button, safe default, editable in Riwayat using the exact same form) and **`Finalisasi`** (smaller secondary button).
    - **Finalisasi safety warning:** Added mandatory acknowledgement checkbox inside the Finalisasi confirmation dialog; the confirm button stays disabled until explicitly checked.
    - **Reports vs Excel charts:** Removed all charts from the in-app **Laporan** screen and added **3 native OOXML Excel charts** on a dedicated **`Grafik`** sheet inside the `.xlsx` export (*Kepatuhan Total* bar chart, *5 Momen WHO* clustered bar chart, and *Trend Kepatuhan (%)* line chart with cached values).
  - Approved by: Repository owner (Said Fairuz Zacky).
  - Database migration impact: None (remains Room schema v3).
  - Test impact: Extended `XlsxWorkbookWriterTest` to validate all 6 sheets, native chart XML files, and cell reference syntax.

- Date: 2026-12-24
  - Decision: Per-room (`Ruangan`) monitoring, dashboard filter, and per-room Excel sheets & charts (`v2.4.0`, `versionCode: 10`, Room schema v4):
    - **Database:** Added nullable `room` column (+ index `index_observations_room`) on `observations` and nullable `room` column on `draft_evaluations` via non-destructive `MIGRATION_3_4`. Legacy rows with `room == null` display as `"Belum diisi"` and sort last.
    - **Backup codec:** Bumped format version to `v3` (backward-compatible with `v1`/`v2`), persisting `room` on both observations and drafts.
    - **Recording (`Catat`):** Added step **2. Ruangan** (free-text + dynamic quick-pick chips from previously used rooms, no hardcoded rooms). Optional in `Simpan Sementara`, **mandatory upon `Finalisasi`** (`ValidationError.RoomRequired`). Displayed in recap confirmation dialog and **Riwayat** cards/search.
    - **Beranda (Dashboard):** Added room filter chips (**`Semua`** + rooms from finalized evaluations) scoping KPIs, bar/trend charts, and profession breakdown. When **`Semua`** is selected, displays a **`Kepatuhan per Ruangan`** summary breakdown.
    - **Excel report (`.xlsx`, still 1 workbook, anonymous):**
      - `Ringkasan` adds **`REKAPITULASI PER RUANGAN`**.
      - `Detail Observasi` adds **`Ruangan`** column (remains anonymous, `A..K`).
      - `Grafik` adds Section D and a 4th native OOXML bar chart (*Kepatuhan per Ruangan*).
      - Adds **1 dynamic sheet per room** (tab name sanitized `≤31` chars, deduplicated, forbidden characters stripped) containing that room's KPI, 5 Momen WHO, Profesi, Rincian Profesi Lainnya, **plus 2 native OOXML charts** (*5 Momen WHO* bar chart and *Trend Kepatuhan* line chart) scoped to that room.
  - Approved by: Repository owner (Said Fairuz Zacky).
  - Database migration impact: Room schema v3 → v4 (`MIGRATION_3_4`).
  - Test impact: Added room tests in `ComplianceAndDatesTest`, `ObservationValidatorTest`, `BackupCodecTest`, and `XlsxWorkbookWriterTest`.
- 2026-12-24
  - Decision: Quick-pick for `Profesi Lainnya` detail and per-moment clear button (`v2.5.0`, `versionCode: 11`).
    - Chips list distinct `profession_detail` values from finalized, non-deleted observations.
    - **`Batal`** clears one moment's method (and gloves on M3) without touching other moments.
  - Approved by: Repository owner.
  - Database migration impact: None.
  - Test impact: No tests added; not yet built or run.

