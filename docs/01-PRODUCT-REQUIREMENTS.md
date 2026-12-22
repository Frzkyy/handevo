# Product Requirements — Hand Hygiene Monitor

## 1. Product overview

Hand Hygiene Monitor is an offline-first Android application for recording, reviewing, analyzing, and reporting hand hygiene observations among healthcare personnel in a hospital.

Primary users are observers who may not be comfortable with complex smartphone interfaces. The application must therefore be easy to learn, forgiving of mistakes, readable, and reliable.

## 2. Goals

- Record observations quickly and accurately.
- Manage a dynamic list of personnel.
- Preserve historical records.
- Show understandable daily and historical statistics.
- Export professional XLSX reports.
- Work without internet access.
- Protect monitoring data from accidental loss and unauthorized access.

## 3. Non-goals for the initial release

Unless explicitly approved, do not implement:

- Multi-hospital tenancy.
- Cloud synchronization.
- Multiple observer accounts.
- Patient records or patient identifiers.
- Hospital information-system integration.
- AI-based clinical recommendations.
- Payroll, scheduling, or unrelated hospital workflows.

## 4. Personnel management

Personnel/identity management must support named people when their identity is known, but a name is never required to save an observation.

For a named person identity:

| Field | Requirement |
|---|---|
| ID | UUID, immutable |
| Display name | Optional; can be unknown |
| Profession | Required when creating a named identity |
| Profession detail | Optional; useful when profession is Other |
| Active status | Active / Inactive |
| Created timestamp | Required |
| Updated timestamp | Required |

Required operations: add, edit, search, filter, view, deactivate, reactivate. Personnel must not be hardcoded to eight entries. Deactivation must preserve all historical observations.

**Observation requirement:** Profession is mandatory for every observation. Person name is optional. If the observer does not know the person's name, they must be able to select the profession and save without entering a name. Do not create a fake person such as “Unknown” or “Anonymous” in the personnel registry for every such observation. See `09-NAME-IDENTITY-AND-MATCHING.md`.

## 5. Observation recording

Each observation represents one hand hygiene opportunity, records a mandatory profession, may optionally link to a known person identity, and is associated with exactly one WHO Moment.

Required fields:

| Field | Requirement |
|---|---|
| Observation ID | UUID |
| Profession | Required |
| Person identity/name | Optional |
| Observation timestamp | Required; stored consistently |
| WHO Moment | Required; one of 1–5 |
| Hand hygiene performed | Yes / No |
| Method | Handrub / Soap and water / Not applicable when not performed |
| Gloves used | Yes / No / Not applicable |
| Notes | Optional |

Rules:

- Multiple observations per person per day are allowed.
- Anonymous observations with profession but no name/person identity are valid.
- If a name is entered, normalize and search for possible existing identities using the workflow in `09-NAME-IDENTITY-AND-MATCHING.md`.
- Never automatically merge people based only on fuzzy similarity.
- A person can have observations for different moments on the same day.
- If hand hygiene was performed, a method is required.
- If not performed, method is Not applicable and the opportunity is non-compliant.
- Glove usage is an independent observation field. Gloves do not replace hand hygiene.
- Preserve the original timestamp.
- Editing updates the existing record; it must not create a duplicate.
- Deleting an observation, if supported, requires clear confirmation and must be auditable in the UI. Consider soft-delete or an explicit undo pattern; do not silently remove data.

## 6. WHO Five Moments

Use these categories and descriptions:

1. **Before touching a patient** — before physical contact with a patient.
2. **Before clean/aseptic procedure** — before performing a clean or aseptic procedure.
3. **After body fluid exposure risk** — after potential exposure to body fluids.
4. **After touching a patient** — after physical contact with a patient.
5. **After touching patient surroundings** — after contact with the patient's immediate surroundings.

These are the WHO Five Moments for Hand Hygiene, not five sequential steps of handwashing. The hospital PPI team must validate the exact local observation protocol and wording before production use.

## 7. Daily monitoring and history

- Default monitoring date is the current local date.
- User can navigate to previous dates and inspect historical observations.
- New dates naturally show zero observations.
- No midnight job is required to clear data.
- The application must never delete observations when the date changes.
- If the app stays open across midnight, the active daily view should refresh when the date changes or when the app resumes.
- Handle device restart and time-zone changes predictably.
- Initial expected time zone is Asia/Jakarta, but use a documented date/time strategy rather than hardcoding timestamps incorrectly.

## 8. Dashboard

Required period filters:

- Today
- This week
- This month
- This year
- All time
- Custom date range

Required metrics:

- Total valid opportunities.
- Compliant observations.
- Non-compliant observations.
- Overall compliance percentage.
- Compliance by WHO Moment.
- Compliance by profession.
- Hand hygiene method distribution.
- Glove usage distribution.
- Daily/weekly/monthly trends as appropriate to selected range.

Use actual database records only. Empty periods must show a clear empty state and must not cause division-by-zero errors.

## 9. Excel export

Export XLSX reports for a selected day, week, month, year, all time, or custom date range. See `05-REPORTING-AND-EXCEL.md` for detailed workbook requirements.

## 10. Reliability and security

- Offline operation is mandatory.
- No patient identifiers.
- No telemetry or external transmission by default.
- Database writes must be confirmed before success feedback.
- Export must not modify source records.
- Handle storage and permission errors.
- Optional app lock may be implemented after core requirements and must not block normal operation unexpectedly.
- Backup/restore is desirable but must be designed carefully and tested before release.

## 11. Acceptance criteria

- Personnel identities can be managed dynamically, while unnamed observations remain valid.
- Profession is mandatory and person name is optional for every observation.
- Name variants are safely matched or suggested without silently merging different people.
- All five WHO Moments can be recorded.
- Method and glove fields are captured.
- Multiple observations per person per day work.
- Records persist after restart.
- Date navigation and automatic daily view switching work without data deletion.
- All dashboard filters return correct results.
- Dashboard and Excel use identical calculation rules.
- XLSX contains all required sheets and opens in common spreadsheet software.
- Core functions work offline.
- UI is usable by a non-technical senior user.
- No known critical or high-severity data-integrity defects remain.
