# Reporting and Excel Export Specification

## 1. General

Excel export is a core feature. Output must be a valid `.xlsx` workbook that is readable in Microsoft Excel, LibreOffice Calc, and common Android spreadsheet apps.

Export must not modify source data.

## 2. Export periods

Support:
- Today.
- This week.
- This month.
- This year.
- All time.
- Custom date range.

Use the same date-boundary rules as dashboard filtering.

## 3. Workbook sheets

### Sheet 1 — Ringkasan

Include:
- Report title.
- Reporting period.
- Generated timestamp.
- Total observations/opportunities.
- Compliant count.
- Non-compliant count.
- Overall compliance percentage.
- Compliance by WHO Moment.
- Compliance by profession.
- Handrub and soap-and-water distribution.
- Glove usage distribution.

### Sheet 2 — Detail Observasi

One row per observation:

| Column |
|---|
| No. |
| Observation ID |
| Tanggal |
| Waktu |
| Nama |
| Profesi |
| WHO Moment |
| Hand Hygiene Performed |
| Metode |
| Menggunakan Sarung Tangan |
| Catatan |

### Sheet 3 — Rekap Tenaga Kesehatan

One row per person observed in the selected period:

| Column |
|---|
| No. |
| Nama |
| Profesi |
| Total Observasi |
| Patuh |
| Tidak Patuh |
| Persentase Kepatuhan |

### Sheet 4 — Rekap Five Moments

| Column |
|---|
| WHO Moment |
| Total Opportunities |
| Patuh |
| Tidak Patuh |
| Persentase Kepatuhan |

### Sheet 5 — Metode dan Sarung Tangan

Include:
- Handrub count and percentage.
- Soap-and-water count and percentage.
- Gloves Yes count and percentage.
- Gloves No count and percentage.
- Not Applicable count.

Every percentage must state or clearly imply its denominator. Do not mix denominators.

## 4. Formatting

- Professional title and report period.
- Consistent font family and sizes.
- Clear header styling.
- Appropriate column widths.
- Wrapped long text.
- Frozen header row on detail sheets.
- Filters on detail data.
- Alternating row shading where useful.
- Correct date/time formats.
- Percentage cell formats.
- No clipped headers.
- No accidental scientific notation for IDs.
- Sensible print layout where supported.
- No unnecessary blank sheets.

## 5. Generation and storage

- Read a consistent data snapshot.
- Generate off the main thread.
- Use Android Storage Access Framework for user-selected destinations.
- Support native Android sharing.
- Show progress for longer exports.
- Handle cancellation, low storage, permission denial, and I/O errors.
- Write to a temporary output where possible and only report success after the final file is complete.
- Validate that the XLSX archive can be opened and required sheets exist.

## 6. Calculation consistency

Use the same domain calculation rules as the dashboard. Add tests asserting that exported summary totals and percentages match dashboard calculation outputs for the same date range.

## 7. Test matrix

Test:
- Empty report.
- One observation.
- Multiple observations.
- Multiple personnel and professions.
- All five moments.
- Date range crossing month boundary.
- Date range crossing year boundary.
- Long names and notes.
- Indonesian characters.
- Large report.
- User cancellation.
- Storage failure.
- Open in Excel and LibreOffice.

Do not claim compatibility with an application that has not been tested.
