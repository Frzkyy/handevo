# Technical Architecture

## 1. Recommended stack

| Layer | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose |
| Design system | Material 3 |
| Architecture | MVVM + Repository |
| Persistence | Room / SQLite |
| Async | Kotlin Coroutines |
| Reactive state | Flow / StateFlow |
| Dependency injection | Hilt (optional if project scale justifies it) |
| Navigation | Navigation Compose |
| Charts | Vico or another maintained Compose-compatible chart library |
| XLSX | Select a maintained Android-compatible XLSX library after compatibility and license review |
| Date/time | `java.time` |
| Tests | JUnit, AndroidX Test, Compose UI Test |

Do not add a library solely because it is listed here. Verify current maintenance, Android compatibility, license, transitive dependencies, and output quality first. The XLSX library decision must be tested with actual workbooks.

## 2. Layer responsibilities

### Presentation
- Compose screens and reusable UI.
- ViewModels.
- UI state and one-off events.
- Navigation.

### Domain
- Domain models.
- Validation.
- Compliance calculation.
- Period-boundary logic.
- Use cases.

### Data
- Room entities and DAOs.
- Repository implementations.
- Database migrations.
- Report data retrieval.
- XLSX generation.

Business rules and statistics must not live inside Composable functions.

## 3. Suggested project structure

```text
app/src/main/java/<package>/
├── data/
│   ├── local/
│   │   ├── database/
│   │   ├── dao/
│   │   └── entity/
│   ├── repository/
│   └── exporter/
├── domain/
│   ├── model/
│   ├── usecase/
│   ├── calculator/
│   └── time/
├── presentation/
│   ├── dashboard/
│   ├── monitoring/
│   ├── personnel/
│   ├── history/
│   ├── reports/
│   └── settings/
├── navigation/
├── ui/
│   ├── components/
│   └── theme/
└── util/
```

Adapt package names and existing repository structure after inspection.

## 4. Data flow

```text
Compose Screen
    ↓ user action
ViewModel
    ↓ invokes
Domain Use Case
    ↓ uses
Repository Interface
    ↓ implemented by
Room Repository / DAO
    ↓
SQLite Database
```

For reports:

```text
Selected reporting period
    ↓
Report query / repository
    ↓
Shared domain calculations
    ↓
Workbook builder
    ↓
Temporary XLSX file
    ↓ validate file
Storage Access Framework / share sheet
```

## 5. Date and time strategy

- Store observation timestamps as UTC epoch milliseconds or another single documented representation.
- Convert to the configured local time zone for display and date filtering.
- Use half-open time intervals `[start, end)` for queries to avoid boundary overlap.
- Define week start explicitly; use Monday as the initial default unless the hospital specifies otherwise.
- Custom ranges must include the selected start date and end date in local calendar terms.
- Do not derive a local date by truncating UTC timestamps.
- Refresh the current-date view on app resume and when a date boundary is detected while active.

## 6. Database migration

- Use Room schema export and version control.
- Every schema change requires a migration.
- Test migrations from previous released schema versions.
- Never use destructive migration in production.
- Preserve historical observations and personnel relationships.
- Include migration tests in release verification.

## 7. Dependency policy

Before adding a dependency, document:
- Why it is needed.
- Whether Android and the selected min SDK are supported.
- Whether it is actively maintained.
- License compatibility.
- APK size and transitive dependency impact.
- Whether an existing dependency or platform API can do the job.

## 8. Performance

- Use database queries and aggregation rather than loading unbounded histories into UI memory.
- Paginate or constrain large observation history lists.
- Run export generation off the main thread.
- Avoid unnecessary recomposition.
- Keep chart rendering responsive for long date ranges.
- Do not sacrifice correctness for micro-optimizations.
