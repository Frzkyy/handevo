package id.handhygiene.monitor.data.exporter

import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.ComplianceReport
import id.handhygiene.monitor.domain.model.AppSettings
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.ObservationWithPersonnel
import id.handhygiene.monitor.domain.model.TimeRange
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Zero-dependency ECMA-376 SpreadsheetML (.xlsx) writer tailored for hospital reports.
 * Produces valid workbooks readable by Microsoft Excel, LibreOffice Calc, Google Sheets,
 * and Android spreadsheet apps without heavyweight Apache POI/StAX dependencies.
 */
object XlsxWorkbookWriter {

    val REQUIRED_SHEETS = listOf(
        "Ringkasan",
        "Detail Observasi",
        "Rekap Tenaga Kesehatan",
        "Rekap Five Moments",
        "Metode dan Sarung Tangan"
    )

    // Style indices matching xl/styles.xml below
    private const val STYLE_DEFAULT = 0
    private const val STYLE_TITLE = 1
    private const val STYLE_SUBTITLE = 2
    private const val STYLE_SECTION = 3
    private const val STYLE_TABLE_HEADER = 4
    private const val STYLE_TEXT = 5
    private const val STYLE_TEXT_ALT = 6
    private const val STYLE_TEXT_WRAP = 7
    private const val STYLE_TEXT_WRAP_ALT = 8
    private const val STYLE_INT = 9
    private const val STYLE_INT_ALT = 10
    private const val STYLE_PERCENT = 11
    private const val STYLE_PERCENT_ALT = 12
    private const val STYLE_KPI_LABEL = 13
    private const val STYLE_KPI_VALUE_INT = 14
    private const val STYLE_KPI_VALUE_PCT = 15
    private const val STYLE_NOTE = 16
    private const val STYLE_TEXT_CENTER = 17
    private const val STYLE_TEXT_CENTER_ALT = 18
    private const val STYLE_COMPLIANT = 19
    private const val STYLE_NON_COMPLIANT = 20

    data class WorkbookData(
        val records: List<ObservationWithPersonnel>,
        val report: ComplianceReport,
        val timeRange: TimeRange,
        val settings: AppSettings,
        val generatedAt: Instant,
        val zoneId: ZoneId
    )

    fun write(output: OutputStream, data: WorkbookData) {
        val zip = ZipOutputStream(output, StandardCharsets.UTF_8)
        writeEntry(zip, "[Content_Types].xml", contentTypesXml())
        writeEntry(zip, "_rels/.rels", rootRelsXml())
        writeEntry(zip, "xl/workbook.xml", workbookXml())
        writeEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml())
        writeEntry(zip, "xl/styles.xml", stylesXml())
        writeEntry(zip, "xl/worksheets/sheet1.xml", buildSummarySheet(data))
        writeEntry(zip, "xl/worksheets/sheet2.xml", buildDetailSheet(data))
        writeEntry(zip, "xl/worksheets/sheet3.xml", buildPersonnelSheet(data))
        writeEntry(zip, "xl/worksheets/sheet4.xml", buildMomentsSheet(data))
        writeEntry(zip, "xl/worksheets/sheet5.xml", buildMethodGloveSheet(data))
        zip.finish()
        zip.flush()
    }

    fun writeToBytes(data: WorkbookData): ByteArray {
        val baos = ByteArrayOutputStream()
        write(baos, data)
        return baos.toByteArray()
    }

    /**
     * Verifies that the generated XLSX archive is readable, non-empty, contains all
     * required worksheet entries, and declares all 5 expected sheet names in workbook.xml.
     */
    fun validateWorkbookFile(file: File): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        return runCatching {
            ZipFile(file).use { zip ->
                val requiredEntries = listOf(
                    "[Content_Types].xml",
                    "_rels/.rels",
                    "xl/workbook.xml",
                    "xl/_rels/workbook.xml.rels",
                    "xl/styles.xml",
                    "xl/worksheets/sheet1.xml",
                    "xl/worksheets/sheet2.xml",
                    "xl/worksheets/sheet3.xml",
                    "xl/worksheets/sheet4.xml",
                    "xl/worksheets/sheet5.xml"
                )
                if (requiredEntries.any { zip.getEntry(it) == null }) return false
                val wbXml = zip.getInputStream(zip.getEntry("xl/workbook.xml"))
                    .bufferedReader(StandardCharsets.UTF_8)
                    .use { it.readText() }
                REQUIRED_SHEETS.all { wbXml.contains("""name="${escapeXml(it)}"""") }
            }
        }.getOrDefault(false)
    }

    fun writeAndValidate(file: File, data: WorkbookData) {
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { fos ->
            write(fos, data)
            fos.fd.sync()
        }
        if (!validateWorkbookFile(file)) {
            file.delete()
            throw IllegalStateException("Validasi arsip XLSX gagal.")
        }
    }

    // -------------------------------------------------------------------------
    // Sheet 1 — Ringkasan
    // -------------------------------------------------------------------------
    private fun buildSummarySheet(data: WorkbookData): String {
        val sheet = SheetBuilder(colWidths = listOf(34.0, 18.0, 16.0, 16.0, 18.0))
        sheet.addRow(listOf(str("LAPORAN KEPATUHAN KEBERSIHAN TANGAN — HANDEVO", STYLE_TITLE)), height = 28.0, mergeToCol = 5)
        val periodText = "Periode: ${PeriodBoundaryCalculator.formatPeriodLabel(data.timeRange)} (${data.timeRange.periodType.labelId})"
        sheet.addRow(listOf(str(periodText, STYLE_SUBTITLE)), height = 20.0, mergeToCol = 5)

        val metaParts = buildList {
            if (data.settings.hospitalName.isNotBlank()) add("RS: ${data.settings.hospitalName}")
            if (data.settings.unitName.isNotBlank()) add("Unit: ${data.settings.unitName}")
            if (data.settings.observerName.isNotBlank()) add("Pengamat: ${data.settings.observerName}")
        }
        if (metaParts.isNotEmpty()) {
            sheet.addRow(listOf(str(metaParts.joinToString("  |  "), STYLE_NOTE)), height = 18.0, mergeToCol = 5)
        }
        sheet.addRow(
            listOf(
                str(
                    "Dibuat: ${PeriodBoundaryCalculator.formatLocalDateTime(data.generatedAt, data.zoneId)} (${data.zoneId.id})",
                    STYLE_NOTE
                )
            ),
            height = 18.0,
            mergeToCol = 5
        )
        sheet.addBlankRow()

        // KPI Summary
        sheet.addRow(listOf(str("RINGKASAN UTAMA", STYLE_SECTION)), height = 22.0, mergeToCol = 5)
        val overall = data.report.overall
        sheet.addRow(
            listOf(
                str("Total Tenkes (Evaluasi)", STYLE_KPI_LABEL),
                num(overall.total.toDouble(), STYLE_KPI_VALUE_INT),
                str("", STYLE_DEFAULT),
                str("Tingkat Kepatuhan (5/5)", STYLE_KPI_LABEL),
                pctOrDash(overall.complianceRatePercent, STYLE_KPI_VALUE_PCT, STYLE_TEXT_CENTER)
            ),
            height = 24.0
        )
        sheet.addRow(
            listOf(
                str("Patuh", STYLE_KPI_LABEL),
                num(overall.compliant.toDouble(), STYLE_KPI_VALUE_INT),
                str("", STYLE_DEFAULT),
                str("Tidak Patuh", STYLE_KPI_LABEL),
                num(overall.nonCompliant.toDouble(), STYLE_KPI_VALUE_INT)
            ),
            height = 24.0
        )
        sheet.addBlankRow()

        // By WHO Moment
        sheet.addRow(listOf(str("KEPATUHAN PER WHO FIVE MOMENTS", STYLE_SECTION)), height = 22.0, mergeToCol = 5)
        sheet.addRow(
            listOf(
                str("WHO Moment", STYLE_TABLE_HEADER),
                str("Total Peluang", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Tidak Patuh", STYLE_TABLE_HEADER),
                str("Kepatuhan (%)", STYLE_TABLE_HEADER)
            ),
            height = 22.0
        )
        data.report.byMoment.forEachIndexed { idx, row ->
            val alt = idx % 2 == 1
            sheet.addRow(
                listOf(
                    str("${row.moment.number}. ${row.moment.labelId}", if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(row.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    pctOrDash(row.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                ),
                height = 19.0
            )
        }
        sheet.addBlankRow()

        // By Profession
        sheet.addRow(listOf(str("KEPATUHAN PER PROFESI", STYLE_SECTION)), height = 22.0, mergeToCol = 5)
        sheet.addRow(
            listOf(
                str("Profesi", STYLE_TABLE_HEADER),
                str("Total Peluang", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Tidak Patuh", STYLE_TABLE_HEADER),
                str("Kepatuhan (%)", STYLE_TABLE_HEADER)
            ),
            height = 22.0
        )
        data.report.byProfession.forEachIndexed { idx, row ->
            val alt = idx % 2 == 1
            sheet.addRow(
                listOf(
                    str(row.profession.labelId, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(row.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    pctOrDash(row.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                ),
                height = 19.0
            )
        }
        sheet.addBlankRow()

        // Detailed breakdown of Profesi Lainnya (Apoteker, CS, Labor, etc.)
        if (data.report.otherProfessionDetails.isNotEmpty()) {
            sheet.addRow(listOf(str("RINCIAN PROFESI LAINNYA", STYLE_SECTION)), height = 22.0, mergeToCol = 5)
            sheet.addRow(
                listOf(
                    str("Jenis Profesi Lainnya", STYLE_TABLE_HEADER),
                    str("Total Tenkes", STYLE_TABLE_HEADER),
                    str("Patuh", STYLE_TABLE_HEADER),
                    str("Tidak Patuh", STYLE_TABLE_HEADER),
                    str("Kepatuhan (%)", STYLE_TABLE_HEADER)
                ),
                height = 22.0
            )
            data.report.otherProfessionDetails.forEachIndexed { idx, detail ->
                val alt = idx % 2 == 1
                sheet.addRow(
                    listOf(
                        str(detail.detailLabel, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                        num(detail.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                        num(detail.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                        num(detail.breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                        pctOrDash(detail.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                    ),
                    height = 19.0
                )
            }
            sheet.addBlankRow()
        }

        // Method & Gloves
        val md = data.report.methodDistribution
        sheet.addRow(listOf(str("DISTRIBUSI METODE (PENYEBUT: TINDAKAN DILAKUKAN = ${md.performedTotal})", STYLE_SECTION)), height = 22.0, mergeToCol = 5)
        sheet.addRow(
            listOf(
                str("Kategori", STYLE_TABLE_HEADER),
                str("Jumlah", STYLE_TABLE_HEADER),
                str("Persentase", STYLE_TABLE_HEADER),
                str("Keterangan", STYLE_TABLE_HEADER),
                str("", STYLE_TABLE_HEADER)
            ),
            height = 22.0
        )
        sheet.addRow(
            listOf(
                str("Handrub (alkohol)", STYLE_TEXT),
                num(md.handrubCount.toDouble(), STYLE_INT),
                pctOrDash(md.handrubPercent, STYLE_PERCENT, STYLE_TEXT_CENTER),
                str("Dari ${md.performedTotal} tindakan dilakukan", STYLE_NOTE)
            ),
            height = 19.0
        )
        sheet.addRow(
            listOf(
                str("Sabun dan air", STYLE_TEXT_ALT),
                num(md.soapAndWaterCount.toDouble(), STYLE_INT_ALT),
                pctOrDash(md.soapAndWaterPercent, STYLE_PERCENT_ALT, STYLE_TEXT_CENTER_ALT),
                str("Dari ${md.performedTotal} tindakan dilakukan", STYLE_NOTE)
            ),
            height = 19.0
        )
        sheet.addBlankRow()

        val gd = data.report.gloveDistribution
        sheet.addRow(listOf(str("PENGGUNAAN SARUNG TANGAN (PENYEBUT: YA + TIDAK = ${gd.applicableTotal})", STYLE_SECTION)), height = 22.0, mergeToCol = 5)
        sheet.addRow(
            listOf(
                str("Status Sarung Tangan", STYLE_TABLE_HEADER),
                str("Jumlah", STYLE_TABLE_HEADER),
                str("Persentase", STYLE_TABLE_HEADER),
                str("Catatan", STYLE_TABLE_HEADER),
                str("", STYLE_TABLE_HEADER)
            ),
            height = 22.0
        )
        sheet.addRow(
            listOf(
                str("Ya", STYLE_TEXT),
                num(gd.yesCount.toDouble(), STYLE_INT),
                pctOrDash(gd.yesPercent, STYLE_PERCENT, STYLE_TEXT_CENTER),
                str("Tidak menggantikan kebersihan tangan", STYLE_NOTE)
            ),
            height = 19.0
        )
        sheet.addRow(
            listOf(
                str("Tidak", STYLE_TEXT_ALT),
                num(gd.noCount.toDouble(), STYLE_INT_ALT),
                pctOrDash(gd.noPercent, STYLE_PERCENT_ALT, STYLE_TEXT_CENTER_ALT),
                str("", STYLE_NOTE)
            ),
            height = 19.0
        )
        sheet.addRow(
            listOf(
                str("Tidak Berlaku", STYLE_TEXT),
                num(gd.notApplicableCount.toDouble(), STYLE_INT),
                str("-", STYLE_TEXT_CENTER),
                str("Dikecualikan dari penyebut persentase", STYLE_NOTE)
            ),
            height = 19.0
        )

        sheet.addBlankRow()
        sheet.addRow(
            listOf(
                str("Catatan: Tidak ada data identitas pasien yang dikumpulkan. Kepatuhan = tidak ada pilihan [Tidak] pada 5 Momen WHO dan poin 3 (Setelah risiko cairan tubuh) wajib memakai sarung tangan.", STYLE_NOTE)
            ),
            height = 26.0,
            mergeToCol = 5
        )

        return sheet.toXml(landscape = true, fitToWidth = 1)
    }

    // -------------------------------------------------------------------------
    // Sheet 2 — Detail Observasi
    // -------------------------------------------------------------------------
    private fun buildDetailSheet(data: WorkbookData): String {
        val widths = listOf(6.0, 38.0, 13.0, 9.0, 24.0, 18.0, 30.0, 16.0, 20.0, 20.0, 36.0)
        val sheet = SheetBuilder(colWidths = widths)
        sheet.addRow(listOf(str("DETAIL OBSERVASI KEBERSIHAN TANGAN", STYLE_TITLE)), height = 26.0, mergeToCol = widths.size)
        sheet.addRow(listOf(str("Periode: ${PeriodBoundaryCalculator.formatPeriodLabel(data.timeRange)}", STYLE_SUBTITLE)), height = 19.0, mergeToCol = widths.size)
        sheet.addBlankRow()

        val headerRowNum = sheet.nextRowNumber()
        sheet.addRow(
            listOf(
                str("No.", STYLE_TABLE_HEADER),
                str("Observation ID", STYLE_TABLE_HEADER),
                str("Tanggal", STYLE_TABLE_HEADER),
                str("Waktu", STYLE_TABLE_HEADER),
                str("Nama", STYLE_TABLE_HEADER),
                str("Profesi", STYLE_TABLE_HEADER),
                str("WHO Moment", STYLE_TABLE_HEADER),
                str("Dilakukan", STYLE_TABLE_HEADER),
                str("Metode", STYLE_TABLE_HEADER),
                str("Sarung Tangan", STYLE_TABLE_HEADER),
                str("Catatan", STYLE_TABLE_HEADER)
            ),
            height = 26.0
        )

        val validRecords = data.records.filter { it.observation.deletedAt == null && it.observation.isValidOpportunity }
        validRecords.forEachIndexed { idx, row ->
            val alt = idx % 2 == 1
            val obs = row.observation
            val name = row.resolvedDisplayName ?: "Tanpa nama"
            val profText = if (!obs.professionDetail.isNullOrBlank()) {
                "${obs.profession.labelId} (${obs.professionDetail})"
            } else {
                obs.profession.labelId
            }
            val methodText = when (obs.method) {
                HandHygieneMethod.ALCOHOL_BASED_HANDRUB -> "Handrub"
                HandHygieneMethod.SOAP_AND_WATER -> "Handwash"
                HandHygieneMethod.NOT_APPLICABLE -> "Tidak"
            }
            val gloveText = when (obs.glovesUsed) {
                GloveUsage.YES -> "Sarung tangan"
                GloveUsage.NO -> "Tidak"
                GloveUsage.NOT_APPLICABLE -> "Tidak Berlaku"
            }
            sheet.addRow(
                listOf(
                    num((idx + 1).toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    str(obs.id.toString(), if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    str(PeriodBoundaryCalculator.formatLocalDate(obs.observedAt, data.zoneId), if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER),
                    str(PeriodBoundaryCalculator.formatLocalTime(obs.observedAt, data.zoneId), if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER),
                    str(name, if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP),
                    str(profText, if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP),
                    str("${obs.moment.number}. ${obs.moment.labelId}", if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP),
                    str(if (obs.isCompliant) "Patuh" else "Tidak Patuh", if (obs.isCompliant) STYLE_COMPLIANT else STYLE_NON_COMPLIANT),
                    str(methodText, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    str(gloveText, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER),
                    str(obs.notes.orEmpty(), if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP)
                ),
                height = estimateRowHeight(name, obs.notes.orEmpty())
            )
        }

        val lastRow = maxOf(headerRowNum, sheet.nextRowNumber() - 1)
        return sheet.toXml(
            freezeTopRows = headerRowNum,
            autoFilterRef = "A$headerRowNum:K$lastRow",
            landscape = true,
            fitToWidth = 1
        )
    }

    // -------------------------------------------------------------------------
    // Sheet 3 — Rekap Tenaga Kesehatan
    // -------------------------------------------------------------------------
    private fun buildPersonnelSheet(data: WorkbookData): String {
        val widths = listOf(6.0, 28.0, 20.0, 16.0, 14.0, 14.0, 20.0)
        val sheet = SheetBuilder(colWidths = widths)
        sheet.addRow(listOf(str("REKAP TENAGA KESEHATAN", STYLE_TITLE)), height = 26.0, mergeToCol = widths.size)
        sheet.addRow(listOf(str("Periode: ${PeriodBoundaryCalculator.formatPeriodLabel(data.timeRange)}", STYLE_SUBTITLE)), height = 19.0, mergeToCol = widths.size)
        sheet.addBlankRow()

        val headerRowNum = sheet.nextRowNumber()
        sheet.addRow(
            listOf(
                str("No.", STYLE_TABLE_HEADER),
                str("Nama", STYLE_TABLE_HEADER),
                str("Profesi", STYLE_TABLE_HEADER),
                str("Total Observasi", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Tidak Patuh", STYLE_TABLE_HEADER),
                str("Persentase Kepatuhan", STYLE_TABLE_HEADER)
            ),
            height = 24.0
        )

        data.report.byPersonnel.forEachIndexed { idx, row ->
            val alt = idx % 2 == 1
            val profText = if (!row.professionDetail.isNullOrBlank()) {
                "${row.profession.labelId} (${row.professionDetail})"
            } else {
                row.profession.labelId
            }
            sheet.addRow(
                listOf(
                    num((idx + 1).toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    str(row.displayName, if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP),
                    str(profText, if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP),
                    num(row.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    pctOrDash(row.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                ),
                height = 20.0
            )
        }

        val lastRow = maxOf(headerRowNum, sheet.nextRowNumber() - 1)
        return sheet.toXml(
            freezeTopRows = headerRowNum,
            autoFilterRef = "A$headerRowNum:G$lastRow",
            landscape = true,
            fitToWidth = 1
        )
    }

    // -------------------------------------------------------------------------
    // Sheet 4 — Rekap Five Moments
    // -------------------------------------------------------------------------
    private fun buildMomentsSheet(data: WorkbookData): String {
        val widths = listOf(38.0, 18.0, 14.0, 14.0, 22.0)
        val sheet = SheetBuilder(colWidths = widths)
        sheet.addRow(listOf(str("REKAP WHO FIVE MOMENTS", STYLE_TITLE)), height = 26.0, mergeToCol = widths.size)
        sheet.addRow(listOf(str("Periode: ${PeriodBoundaryCalculator.formatPeriodLabel(data.timeRange)}", STYLE_SUBTITLE)), height = 19.0, mergeToCol = widths.size)
        sheet.addBlankRow()

        val headerRowNum = sheet.nextRowNumber()
        sheet.addRow(
            listOf(
                str("WHO Moment", STYLE_TABLE_HEADER),
                str("Total Opportunities", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Tidak Patuh", STYLE_TABLE_HEADER),
                str("Persentase Kepatuhan", STYLE_TABLE_HEADER)
            ),
            height = 24.0
        )

        data.report.byMoment.forEachIndexed { idx, row ->
            val alt = idx % 2 == 1
            sheet.addRow(
                listOf(
                    str("${row.moment.number}. ${row.moment.labelId}", if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(row.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    pctOrDash(row.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                ),
                height = 20.0
            )
        }

        val overall = data.report.overall
        sheet.addRow(
            listOf(
                str("Total Keseluruhan", STYLE_KPI_LABEL),
                num(overall.total.toDouble(), STYLE_KPI_VALUE_INT),
                num(overall.compliant.toDouble(), STYLE_KPI_VALUE_INT),
                num(overall.nonCompliant.toDouble(), STYLE_KPI_VALUE_INT),
                pctOrDash(overall.complianceRatePercent, STYLE_KPI_VALUE_PCT, STYLE_TEXT_CENTER)
            ),
            height = 22.0
        )

        return sheet.toXml(freezeTopRows = headerRowNum, landscape = true, fitToWidth = 1)
    }

    // -------------------------------------------------------------------------
    // Sheet 5 — Metode dan Sarung Tangan
    // -------------------------------------------------------------------------
    private fun buildMethodGloveSheet(data: WorkbookData): String {
        val widths = listOf(30.0, 14.0, 18.0, 42.0)
        val sheet = SheetBuilder(colWidths = widths)
        sheet.addRow(listOf(str("METODE KEBERSIHAN TANGAN & SARUNG TANGAN", STYLE_TITLE)), height = 26.0, mergeToCol = widths.size)
        sheet.addRow(listOf(str("Periode: ${PeriodBoundaryCalculator.formatPeriodLabel(data.timeRange)}", STYLE_SUBTITLE)), height = 19.0, mergeToCol = widths.size)
        sheet.addBlankRow()

        val md = data.report.methodDistribution
        sheet.addRow(listOf(str("A. DISTRIBUSI METODE KEBERSIHAN TANGAN", STYLE_SECTION)), height = 22.0, mergeToCol = widths.size)
        sheet.addRow(
            listOf(
                str("Metode", STYLE_TABLE_HEADER),
                str("Jumlah", STYLE_TABLE_HEADER),
                str("Persentase", STYLE_TABLE_HEADER),
                str("Penyebut / Keterangan", STYLE_TABLE_HEADER)
            ),
            height = 24.0
        )
        sheet.addRow(
            listOf(
                str("Handrub (alkohol)", STYLE_TEXT),
                num(md.handrubCount.toDouble(), STYLE_INT),
                pctOrDash(md.handrubPercent, STYLE_PERCENT, STYLE_TEXT_CENTER),
                str("Penyebut: seluruh tindakan dilakukan (${md.performedTotal})", STYLE_TEXT_WRAP)
            ),
            height = 20.0
        )
        sheet.addRow(
            listOf(
                str("Sabun dan air", STYLE_TEXT_ALT),
                num(md.soapAndWaterCount.toDouble(), STYLE_INT_ALT),
                pctOrDash(md.soapAndWaterPercent, STYLE_PERCENT_ALT, STYLE_TEXT_CENTER_ALT),
                str("Penyebut: seluruh tindakan dilakukan (${md.performedTotal})", STYLE_TEXT_WRAP_ALT)
            ),
            height = 20.0
        )
        sheet.addRow(
            listOf(
                str("Tidak ada (tidak dilakukan)", STYLE_TEXT),
                num(md.notApplicableCount.toDouble(), STYLE_INT),
                str("-", STYLE_TEXT_CENTER),
                str("Tidak termasuk penyebut distribusi metode", STYLE_TEXT_WRAP)
            ),
            height = 20.0
        )

        sheet.addBlankRow()

        val gd = data.report.gloveDistribution
        sheet.addRow(listOf(str("B. DISTRIBUSI PENGGUNAAN SARUNG TANGAN", STYLE_SECTION)), height = 22.0, mergeToCol = widths.size)
        sheet.addRow(
            listOf(
                str("Status Sarung Tangan", STYLE_TABLE_HEADER),
                str("Jumlah", STYLE_TABLE_HEADER),
                str("Persentase", STYLE_TABLE_HEADER),
                str("Penyebut / Keterangan", STYLE_TABLE_HEADER)
            ),
            height = 24.0
        )
        sheet.addRow(
            listOf(
                str("Ya", STYLE_TEXT),
                num(gd.yesCount.toDouble(), STYLE_INT),
                pctOrDash(gd.yesPercent, STYLE_PERCENT, STYLE_TEXT_CENTER),
                str("Penyebut: Ya + Tidak (${gd.applicableTotal}). Sarung tangan tidak menggantikan kebersihan tangan.", STYLE_TEXT_WRAP)
            ),
            height = 28.0
        )
        sheet.addRow(
            listOf(
                str("Tidak", STYLE_TEXT_ALT),
                num(gd.noCount.toDouble(), STYLE_INT_ALT),
                pctOrDash(gd.noPercent, STYLE_PERCENT_ALT, STYLE_TEXT_CENTER_ALT),
                str("Penyebut: Ya + Tidak (${gd.applicableTotal})", STYLE_TEXT_WRAP_ALT)
            ),
            height = 20.0
        )
        sheet.addRow(
            listOf(
                str("Tidak Berlaku", STYLE_TEXT),
                num(gd.notApplicableCount.toDouble(), STYLE_INT),
                str("-", STYLE_TEXT_CENTER),
                str("Dikecualikan dari penyebut persentase sarung tangan", STYLE_TEXT_WRAP)
            ),
            height = 20.0
        )

        sheet.addBlankRow()
        sheet.addRow(
            listOf(
                str(
                    "Catatan konsistensi: Seluruh angka di atas dihitung menggunakan aturan domain yang sama dengan layar Ringkasan (ComplianceCalculator).",
                    STYLE_NOTE
                )
            ),
            height = 22.0,
            mergeToCol = widths.size
        )

        return sheet.toXml(landscape = true, fitToWidth = 1)
    }

    // -------------------------------------------------------------------------
    // Helpers & OOXML builders
    // -------------------------------------------------------------------------
    private fun estimateRowHeight(vararg texts: String): Double {
        val maxLen = texts.maxOfOrNull { it.length } ?: 0
        val lines = (maxLen / 34) + 1
        return (lines.coerceIn(1, 6) * 15.0 + 6.0)
    }

    private fun str(value: String, style: Int): Cell = Cell.Str(value, style)
    private fun num(value: Double, style: Int): Cell = Cell.Num(value, style)
    private fun pctOrDash(percent: Double?, percentStyle: Int, dashStyle: Int): Cell =
        if (percent == null) Cell.Str("-", dashStyle) else Cell.Num(percent / 100.0, percentStyle)

    private sealed class Cell(val style: Int) {
        class Str(val value: String, style: Int) : Cell(style)
        class Num(val value: Double, style: Int) : Cell(style)
    }

    private class RowData(val rowNum: Int, val cells: List<Cell>, val height: Double?)

    private class SheetBuilder(private val colWidths: List<Double>) {
        private val rows = mutableListOf<RowData>()
        private val merges = mutableListOf<String>()
        private var currentRow = 1

        fun nextRowNumber(): Int = currentRow

        fun addRow(cells: List<Cell>, height: Double? = null, mergeToCol: Int? = null) {
            val r = currentRow++
            val rowCells = if (mergeToCol != null && cells.size < mergeToCol) {
                cells + List(mergeToCol - cells.size) { Cell.Str("", cells.first().style) }
            } else {
                cells
            }
            rows.add(RowData(r, rowCells, height))
            if (mergeToCol != null && mergeToCol > 1) {
                merges.add("A$r:${colLetter(mergeToCol)}$r")
            }
        }

        fun addBlankRow() {
            currentRow++
        }

        fun toXml(
            freezeTopRows: Int = 0,
            autoFilterRef: String? = null,
            landscape: Boolean = true,
            fitToWidth: Int = 1
        ): String {
            val sb = StringBuilder(4096)
            sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            sb.append("""<sheetViews><sheetView workbookViewId="0">""")
            if (freezeTopRows > 0) {
                sb.append("""<pane ySplit="$freezeTopRows" topLeftCell="A${freezeTopRows + 1}" activePane="bottomLeft" state="frozen"/>""")
            }
            sb.append("""</sheetView></sheetViews>""")
            sb.append("""<sheetFormatPr defaultRowHeight="18"/>""")
            if (colWidths.isNotEmpty()) {
                sb.append("<cols>")
                colWidths.forEachIndexed { idx, w ->
                    val col = idx + 1
                    sb.append("""<col min="$col" max="$col" width="$w" customWidth="1"/>""")
                }
                sb.append("</cols>")
            }
            sb.append("<sheetData>")
            for (row in rows) {
                val htAttr = if (row.height != null) """ ht="${row.height}" customHeight="1"""" else ""
                sb.append("""<row r="${row.rowNum}"$htAttr>""")
                row.cells.forEachIndexed { cIdx, cell ->
                    val ref = "${colLetter(cIdx + 1)}${row.rowNum}"
                    when (cell) {
                        is Cell.Str -> {
                            val escaped = escapeXml(sanitizeXmlText(cell.value))
                            sb.append("""<c r="$ref" s="${cell.style}" t="inlineStr"><is><t xml:space="preserve">$escaped</t></is></c>""")
                        }
                        is Cell.Num -> {
                            val safe = if (cell.value.isFinite()) cell.value else 0.0
                            sb.append("""<c r="$ref" s="${cell.style}"><v>$safe</v></c>""")
                        }
                    }
                }
                sb.append("</row>")
            }
            sb.append("</sheetData>")
            if (autoFilterRef != null) {
                sb.append("""<autoFilter ref="$autoFilterRef"/>""")
            }
            if (merges.isNotEmpty()) {
                sb.append("""<mergeCells count="${merges.size}">""")
                merges.forEach { sb.append("""<mergeCell ref="$it"/>""") }
                sb.append("</mergeCells>")
            }
            sb.append("""<pageMargins left="0.4" right="0.4" top="0.5" bottom="0.5" header="0.25" footer="0.25"/>""")
            val orientation = if (landscape) "landscape" else "portrait"
            sb.append("""<pageSetup orientation="$orientation" fitToWidth="$fitToWidth" fitToHeight="0"/>""")
            sb.append("</worksheet>")
            return sb.toString()
        }
    }

    private fun colLetter(indexOneBased: Int): String {
        var n = indexOneBased
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A' + rem))
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun sanitizeXmlText(input: String): String =
        input.filter { ch ->
            ch == '\t' || ch == '\n' || ch == '\r' ||
                (ch.code in 0x20..0xD7FF) || (ch.code in 0xE000..0xFFFD)
        }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, content: String) {
        val entry = ZipEntry(name)
        zip.putNextEntry(entry)
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet4.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet5.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(): String {
        val sheets = REQUIRED_SHEETS.mapIndexed { idx, name ->
            """<sheet name="${escapeXml(name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
        }.joinToString("")
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>$sheets</sheets>
</workbook>"""
    }

    private fun workbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/>
  <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet4.xml"/>
  <Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet5.xml"/>
  <Relationship Id="rId6" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="2">
    <numFmt numFmtId="164" formatCode="#,##0"/>
    <numFmt numFmtId="165" formatCode="0.0%"/>
  </numFmts>
  <fonts count="8">
    <font><sz val="11"/><name val="Calibri"/><color rgb="FF1E293B"/></font>
    <font><b/><sz val="15"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font>
    <font><sz val="11"/><name val="Calibri"/><color rgb="FF0F4C5C"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF0F6B6E"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font>
    <font><b/><sz val="13"/><name val="Calibri"/><color rgb="FF0F4C5C"/></font>
    <font><i/><sz val="10"/><name val="Calibri"/><color rgb="FF475569"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF166534"/></font>
  </fonts>
  <fills count="8">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F6B6E"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE6F4F1"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD9ECE9"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDCFCE7"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFEE2E2"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="21">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment vertical="center" indent="1"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment vertical="center" indent="1"/></xf>
    <xf numFmtId="0" fontId="3" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" indent="1"/></xf>
    <xf numFmtId="0" fontId="4" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="0" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="164" fontId="5" fillId="5" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="165" fontId="5" fillId="5" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="6" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="7" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="7" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""
}
