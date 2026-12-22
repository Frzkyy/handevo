# Test Plan

## 1. Test levels

- Domain unit tests.
- Room DAO and migration tests.
- Repository tests.
- ViewModel tests.
- Compose UI tests.
- Export/workbook tests.
- Manual end-to-end tests.

## 2. Critical scenarios

### Personnel
- Add valid personnel.
- Reject blank name.
- Edit personnel.
- Deactivate and reactivate.
- Confirm deactivation does not remove observations.
- Search and filter.

### Observation
- Save observation with profession and no name/person identity.
- Reject observation with no profession.
- Save observation with a recognized named identity.
- Save each of the five moments.
- Reject missing personnel.
- Reject missing moment.
- Reject performed=true with no valid method.
- Save not performed with Not Applicable method.
- Save multiple observations for one person on one date.
- Edit an observation without duplicate creation.
- Verify glove usage does not affect compliance result.

### Dates
- Today with no records.
- Switch to previous day.
- Cross midnight while app remains open.
- Reopen app after midnight.
- Week/month/year boundary.
- Time-zone change behavior.
- Verify old records remain present.

### Statistics
- Zero denominator.
- 100% compliance.
- 0% compliance.
- Mixed compliant and non-compliant.
- Different professions.
- Each WHO Moment separately.
- Method distribution denominator.
- Glove distribution denominator.
- Custom date range inclusivity.

### Excel
- All required worksheets exist.
- All records included exactly once.
- Summary matches domain calculations.
- Long strings wrap and remain readable.
- Indonesian characters render correctly.
- Empty report is valid.
- File opens in supported spreadsheet applications.
- Storage failure does not report success.
- Cancelled export does not leave a misleading final file.

## 3. Release gates

- No known critical or high-severity defects.
- All critical automated tests pass.
- Build succeeds.
- Database migrations tested.
- Excel output validated.
- Primary workflows manually tested on a real Android device.
- Accessibility and usability review completed.
- Known limitations documented.

### Name normalization and identity matching
- `dr. Nadin`, `Dr.Nadin`, `dokter nadin`, and `NADIN` normalize to the same comparison key for Doctor.
- Profession scoping prevents cross-profession matches.
- Exact duplicate names belonging to different people require explicit selection.
- Fuzzy suggestions never auto-link or merge identities.
- Confirmed alternate spelling is stored as an alias.
- Unknown name can be skipped without creating a placeholder person.
- Original entered spelling is preserved where applicable.
