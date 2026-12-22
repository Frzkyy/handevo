# Implementation Plan

Implement in small, verifiable phases. Do not generate the entire application in one unreviewed pass.

## Phase 0 — Repository audit and decisions

- Inspect repository and Git status.
- Identify whether an Android project already exists.
- Review current package name, Gradle, min/target SDK, dependencies, and conventions.
- Identify unresolved product and clinical decisions.
- Propose architecture and screen map.
- Do not overwrite existing work.

**Exit criteria:** approved plan and repository audit report.

## Phase 1 — Foundation

- Android project/build configuration.
- Material 3 theme.
- Navigation shell.
- Shared components.
- Room setup and schema export.
- Dependency injection only if justified.
- Basic test infrastructure.

**Exit criteria:** app builds and launches; navigation shell and database tests pass.

## Phase 2 — Personnel

- Personnel list.
- Add/edit.
- Profession selection.
- Search/filter.
- Deactivate/reactivate.
- Tests.

**Exit criteria:** personnel data persists across restart; history is not lost on deactivation.

## Phase 3 — Observation workflow

- Five Moments UI.
- Observation form.
- Validation.
- Save and edit.
- History list.
- Date-based monitoring view.
- Double-submit protection.
- Tests.

**Exit criteria:** all observation rules pass unit and database tests.

## Phase 4 — Dashboard

- Period selection.
- Compliance calculations.
- Moment and profession breakdowns.
- Method and glove statistics.
- Charts.
- Empty states.
- Tests for period boundaries and denominator rules.

**Exit criteria:** dashboard values verified against known test fixtures.

## Phase 5 — Excel reporting

- Report period selection.
- Workbook sheets.
- Formatting.
- Save/share flow.
- File validation.
- Cross-check dashboard and workbook calculations.
- Large and empty report tests.

**Exit criteria:** generated workbooks open and contain correct data.

## Phase 6 — Hardening

- Error handling review.
- Accessibility review.
- Database migration tests.
- Date/time edge cases.
- Performance checks.
- Backup/restore only if approved and fully tested.
- Manual end-to-end test.

**Exit criteria:** no known critical/high-severity defects; all release gates pass.

## Phase 7 — Release preparation

- App icon and metadata.
- Versioning.
- Release build.
- Signing process coordinated with owner.
- Final test report.
- User guide in Indonesian.
- Backup and recovery instructions.

Never access or modify signing keys or credentials without explicit owner authorization.
