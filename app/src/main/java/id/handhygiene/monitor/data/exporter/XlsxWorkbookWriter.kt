package id.handhygiene.monitor.data.exporter

import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.ComplianceReport
import id.handhygiene.monitor.domain.calculator.TrendPoint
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
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

/**
 * Zero-dependency ECMA-376 SpreadsheetML (.xlsx) writer tailored for hospital reports.
 * Produces valid workbooks readable by Microsoft Excel, LibreOffice Calc, Google Sheets,
 * and Android spreadsheet apps without heavyweight Apache POI/StAX dependencies.
 */
object XlsxWorkbookWriter {

    val REQUIRED_SHEETS = listOf(
        "Ringkasan",
        "Detail Observasi",
        "Rekap Profesi",
        "Rekap Five Moments",
        "Metode dan Sarung Tangan",
        "Grafik"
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
    private const val STYLE_KPI_VALUE_DASH = 21

    data class WorkbookData(
        val records: List<ObservationWithPersonnel>,
        val report: ComplianceReport,
        val timeRange: TimeRange,
        val settings: AppSettings,
        val generatedAt: Instant,
        val zoneId: ZoneId
    )

    private data class RoomSheetSpec(
        val sheetNumber: Int,
        val drawingNumber: Int,
        val momentsChartNumber: Int,
        val trendChartNumber: Int,
        val roomLabel: String,
        val sheetName: String,
        val report: ComplianceReport
    )

    fun write(output: OutputStream, data: WorkbookData) {
        val zip = ZipOutputStream(output, StandardCharsets.UTF_8)

        // Prepare sanitized, unique Excel sheet names for every room present in the report
        val usedNames = REQUIRED_SHEETS.map { it.lowercase() }.toMutableSet()
        val roomSpecs = data.report.byRoom.mapIndexed { idx, roomComp ->
            val sheetName = sanitizeUniqueSheetName("R. ${roomComp.roomLabel}", usedNames)
            val roomReport = ComplianceCalculator.calculateForRoom(
                records = data.records,
                roomLabel = roomComp.roomLabel,
                timeRange = data.timeRange,
                zoneId = data.zoneId
            )
            RoomSheetSpec(
                sheetNumber = 7 + idx,
                drawingNumber = 2 + idx,
                momentsChartNumber = 5 + idx * 2,
                trendChartNumber = 6 + idx * 2,
                roomLabel = roomComp.roomLabel,
                sheetName = sheetName,
                report = roomReport
            )
        }

        val allSheetNames = REQUIRED_SHEETS + roomSpecs.map { it.sheetName }
        val totalSheets = allSheetNames.size
        val totalDrawings = 1 + roomSpecs.size
        val totalCharts = 4 + roomSpecs.size * 2

        writeEntry(zip, "[Content_Types].xml", contentTypesXml(totalSheets, totalDrawings, totalCharts))
        writeEntry(zip, "_rels/.rels", rootRelsXml())
        writeEntry(zip, "xl/workbook.xml", workbookXml(allSheetNames))
        writeEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml(totalSheets))
        writeEntry(zip, "xl/styles.xml", stylesXml())
        writeEntry(zip, "xl/worksheets/sheet1.xml", buildSummarySheet(data))
        writeEntry(zip, "xl/worksheets/sheet2.xml", buildDetailSheet(data))
        writeEntry(zip, "xl/worksheets/sheet3.xml", buildPersonnelSheet(data))
        writeEntry(zip, "xl/worksheets/sheet4.xml", buildMomentsSheet(data))
        writeEntry(zip, "xl/worksheets/sheet5.xml", buildMethodGloveSheet(data))

        // Sheet 6: Overall charts (Total, 5 Momen WHO, Trend, Kepatuhan per Ruangan)
        val trendRows = data.report.trends.ifEmpty {
            listOf(TrendPoint("-", 0, 0))
        }
        val roomChartRows = data.report.byRoom.ifEmpty {
            listOf(
                id.handhygiene.monitor.domain.calculator.RoomCompliance(
                    roomLabel = "-",
                    breakdown = id.handhygiene.monitor.domain.calculator.ComplianceBreakdown(0, 0, 0)
                )
            )
        }
        val trendStartRow = 19
        val trendEndRow = trendStartRow + trendRows.size - 1
        val roomHeaderRow = trendEndRow + 3
        val roomStartRow = roomHeaderRow + 1
        val roomEndRow = roomStartRow + roomChartRows.size - 1

        writeEntry(zip, "xl/worksheets/sheet6.xml", buildChartsDataSheet(data, trendRows, roomChartRows))
        writeEntry(zip, "xl/worksheets/_rels/sheet6.xml.rels", sheetDrawingRelsXml(drawingNumber = 1))
        writeEntry(zip, "xl/drawings/drawing1.xml", drawing1Xml(chartStartRow = roomEndRow + 2))
        writeEntry(zip, "xl/drawings/_rels/drawing1.xml.rels", drawing1RelsXml())
        writeEntry(zip, "xl/charts/chart1.xml", totalBarChartXml(data))
        writeEntry(zip, "xl/charts/chart2.xml", momentsBarChartXml(data.report, "Grafik!", 10, 11, 15, "Kepatuhan 5 Momen WHO (Patuh vs Total)"))
        writeEntry(zip, "xl/charts/chart3.xml", trendLineChartXml(trendRows, "Grafik!", 18, trendStartRow, trendEndRow, "Trend Kepatuhan (%)"))
        writeEntry(zip, "xl/charts/chart4.xml", roomsBarChartXml(roomChartRows, roomHeaderRow, roomStartRow, roomEndRow))

        // Sheets 7..N: Dedicated sheet + native OOXML bar & trend charts per room
        roomSpecs.forEach { spec ->
            val rTrendRows = spec.report.trends.ifEmpty { listOf(TrendPoint("-", 0, 0)) }
            val rTrendHeaderRow = 17
            val rTrendStartRow = 18
            val rTrendEndRow = rTrendStartRow + rTrendRows.size - 1
            val (sheetXml, chartAnchorRow) = buildRoomSheet(data, spec, rTrendRows)
            val sheetPrefix = quoteSheetRef(spec.sheetName)

            writeEntry(zip, "xl/worksheets/sheet${spec.sheetNumber}.xml", sheetXml)
            writeEntry(zip, "xl/worksheets/_rels/sheet${spec.sheetNumber}.xml.rels", sheetDrawingRelsXml(drawingNumber = spec.drawingNumber))
            writeEntry(zip, "xl/drawings/drawing${spec.drawingNumber}.xml", roomDrawingXml(chartAnchorRow, spec.roomLabel))
            writeEntry(
                zip,
                "xl/drawings/_rels/drawing${spec.drawingNumber}.xml.rels",
                roomDrawingRelsXml(spec.momentsChartNumber, spec.trendChartNumber)
            )
            writeEntry(
                zip,
                "xl/charts/chart${spec.momentsChartNumber}.xml",
                momentsBarChartXml(spec.report, sheetPrefix, 9, 10, 14, "5 Momen WHO — ${spec.roomLabel}")
            )
            writeEntry(
                zip,
                "xl/charts/chart${spec.trendChartNumber}.xml",
                trendLineChartXml(rTrendRows, sheetPrefix, rTrendHeaderRow, rTrendStartRow, rTrendEndRow, "Trend Kepatuhan — ${spec.roomLabel}")
            )
        }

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
     * required core worksheet/chart entries, declares all expected sheets in workbook.xml,
     * and that every dynamic worksheet/drawing/chart relationship resolves to an entry.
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
                    "xl/worksheets/sheet5.xml",
                    "xl/worksheets/sheet6.xml",
                    "xl/worksheets/_rels/sheet6.xml.rels",
                    "xl/drawings/drawing1.xml",
                    "xl/drawings/_rels/drawing1.xml.rels",
                    "xl/charts/chart1.xml",
                    "xl/charts/chart2.xml",
                    "xl/charts/chart3.xml",
                    "xl/charts/chart4.xml"
                )
                if (requiredEntries.any { zip.getEntry(it) == null }) return false
                val wbXml = zip.getInputStream(zip.getEntry("xl/workbook.xml"))
                    .bufferedReader(StandardCharsets.UTF_8)
                    .use { it.readText() }
                if (!REQUIRED_SHEETS.all { wbXml.contains("""name="${escapeXml(it)}"""") }) return false

                // Verify every declared sheet relationship target exists in the zip
                val wbRelsXml = zip.getInputStream(zip.getEntry("xl/_rels/workbook.xml.rels"))
                    .bufferedReader(StandardCharsets.UTF_8)
                    .use { it.readText() }
                val targetRegex = Regex("""Target="([^"]+)"""")
                targetRegex.findAll(wbRelsXml).forEach { match ->
                    val target = match.groupValues[1].trimStart('/')
                    if (zip.getEntry("xl/$target") == null) return false
                }

                // Verify XML well-formedness of workbook, rels, and all chart files
                val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
                val entries = zip.entries().toList()
                for (entry in entries) {
                    if (entry.name.endsWith(".xml") || entry.name.endsWith(".rels")) {
                        val content = zip.getInputStream(entry)
                            .bufferedReader(StandardCharsets.UTF_8)
                            .use { it.readText() }
                        dbf.newDocumentBuilder().parse(InputSource(StringReader(content)))
                    }
                }
                true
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
                pctOrDash(overall.complianceRatePercent, STYLE_KPI_VALUE_PCT, STYLE_KPI_VALUE_DASH)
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
                str("Total Tenkes", STYLE_TABLE_HEADER),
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
                    str(row.label, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(row.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(row.breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    pctOrDash(row.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                ),
                height = 19.0
            )
        }
        sheet.addBlankRow()

        // Recapitulation per room (Ruangan)
        sheet.addRow(listOf(str("REKAPITULASI PER RUANGAN", STYLE_SECTION)), height = 22.0, mergeToCol = 5)
        sheet.addRow(
            listOf(
                str("Ruangan", STYLE_TABLE_HEADER),
                str("Total Tenkes", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Tidak Patuh", STYLE_TABLE_HEADER),
                str("Kepatuhan (%)", STYLE_TABLE_HEADER)
            ),
            height = 22.0
        )
        if (data.report.byRoom.isEmpty()) {
            sheet.addRow(
                listOf(
                    str("Belum ada data ruangan", STYLE_TEXT),
                    num(0.0, STYLE_INT),
                    num(0.0, STYLE_INT),
                    num(0.0, STYLE_INT),
                    str("-", STYLE_TEXT_CENTER)
                ),
                height = 19.0
            )
        } else {
            data.report.byRoom.forEachIndexed { idx, rc ->
                val alt = idx % 2 == 1
                sheet.addRow(
                    listOf(
                        str(rc.roomLabel, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                        num(rc.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                        num(rc.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                        num(rc.breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                        pctOrDash(rc.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                    ),
                    height = 19.0
                )
            }
        }
        sheet.addBlankRow()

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
            height = 22.0,
            mergeCols = 4 to 5
        )
        sheet.addRow(
            listOf(
                str("Handrub (alkohol)", STYLE_TEXT),
                num(md.handrubCount.toDouble(), STYLE_INT),
                pctOrDash(md.handrubPercent, STYLE_PERCENT, STYLE_TEXT_CENTER),
                str("Dari ${md.performedTotal} tindakan dilakukan", STYLE_TEXT_WRAP),
                str("", STYLE_TEXT_WRAP)
            ),
            height = 20.0,
            mergeCols = 4 to 5
        )
        sheet.addRow(
            listOf(
                str("Handwash (sabun & air)", STYLE_TEXT_ALT),
                num(md.soapAndWaterCount.toDouble(), STYLE_INT_ALT),
                pctOrDash(md.soapAndWaterPercent, STYLE_PERCENT_ALT, STYLE_TEXT_CENTER_ALT),
                str("Dari ${md.performedTotal} tindakan dilakukan", STYLE_TEXT_WRAP_ALT),
                str("", STYLE_TEXT_WRAP_ALT)
            ),
            height = 20.0,
            mergeCols = 4 to 5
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
            height = 22.0,
            mergeCols = 4 to 5
        )
        sheet.addRow(
            listOf(
                str("Ya", STYLE_TEXT),
                num(gd.yesCount.toDouble(), STYLE_INT),
                pctOrDash(gd.yesPercent, STYLE_PERCENT, STYLE_TEXT_CENTER),
                str("Tidak menggantikan kebersihan tangan", STYLE_TEXT_WRAP),
                str("", STYLE_TEXT_WRAP)
            ),
            height = 20.0,
            mergeCols = 4 to 5
        )
        sheet.addRow(
            listOf(
                str("Tidak", STYLE_TEXT_ALT),
                num(gd.noCount.toDouble(), STYLE_INT_ALT),
                pctOrDash(gd.noPercent, STYLE_PERCENT_ALT, STYLE_TEXT_CENTER_ALT),
                str("-", STYLE_TEXT_WRAP_ALT),
                str("", STYLE_TEXT_WRAP_ALT)
            ),
            height = 20.0,
            mergeCols = 4 to 5
        )
        sheet.addRow(
            listOf(
                str("Tidak Berlaku", STYLE_TEXT),
                num(gd.notApplicableCount.toDouble(), STYLE_INT),
                str("-", STYLE_TEXT_CENTER),
                str("Dikecualikan dari penyebut persentase", STYLE_TEXT_WRAP),
                str("", STYLE_TEXT_WRAP)
            ),
            height = 20.0,
            mergeCols = 4 to 5
        )

        sheet.addBlankRow()
        sheet.addRow(
            listOf(
                str("Catatan: Laporan bersifat anonim (tidak memuat nama tenaga kesehatan maupun data pasien, hanya profesi/pekerjaan). Kepatuhan = tidak ada pilihan [Tidak] pada 5 Momen WHO dan poin 3 (Setelah kontak dengan cairan tubuh pasien) wajib memakai sarung tangan.", STYLE_NOTE)
            ),
            height = 26.0,
            mergeToCol = 5
        )

        return sheet.toXml(landscape = true, fitToWidth = 1)
    }

    // Sheet 2 — Detail Observasi (Anonim — hanya profesi/pekerjaan, tanpa nama)
    // -------------------------------------------------------------------------
    private fun buildDetailSheet(data: WorkbookData): String {
        val widths = listOf(6.0, 12.0, 38.0, 13.0, 9.0, 22.0, 26.0, 30.0, 16.0, 16.0, 20.0, 36.0)
        val sheet = SheetBuilder(colWidths = widths)
        sheet.addRow(listOf(str("DETAIL OBSERVASI KEBERSIHAN TANGAN (ANONIM)", STYLE_TITLE)), height = 26.0, mergeToCol = widths.size)
        sheet.addRow(listOf(str("Periode: ${PeriodBoundaryCalculator.formatPeriodLabel(data.timeRange)}  •  Tanpa nama tenaga kesehatan/pasien (hanya profesi & ruangan)", STYLE_SUBTITLE)), height = 19.0, mergeToCol = widths.size)
        sheet.addBlankRow()

        val headerRowNum = sheet.nextRowNumber()
        sheet.addRow(
            listOf(
                str("No.", STYLE_TABLE_HEADER),
                str("Sesi", STYLE_TABLE_HEADER),
                str("Observation ID", STYLE_TABLE_HEADER),
                str("Tanggal", STYLE_TABLE_HEADER),
                str("Waktu", STYLE_TABLE_HEADER),
                str("Ruangan", STYLE_TABLE_HEADER),
                str("Profesi / Pekerjaan", STYLE_TABLE_HEADER),
                str("WHO Moment", STYLE_TABLE_HEADER),
                str("Status", STYLE_TABLE_HEADER),
                str("Metode", STYLE_TABLE_HEADER),
                str("Sarung Tangan", STYLE_TABLE_HEADER),
                str("Catatan", STYLE_TABLE_HEADER)
            ),
            height = 26.0
        )

        val validRecords = data.records.filter { it.observation.deletedAt == null && it.observation.isValidOpportunity }
        val sessionNumberByKey = LinkedHashMap<java.util.UUID, Int>()
        validRecords.forEachIndexed { idx, row ->
            val alt = idx % 2 == 1
            val obs = row.observation
            val sessionKey = obs.batchId ?: obs.id
            val sessionNum = sessionNumberByKey.getOrPut(sessionKey) { sessionNumberByKey.size + 1 }
            val roomText = obs.room?.trim()?.takeIf { it.isNotEmpty() }
                ?: id.handhygiene.monitor.domain.calculator.EvaluationSession.UNASSIGNED_ROOM_LABEL
            val profText = obs.profession.displayLabel(obs.professionDetail)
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
                    str("Sesi $sessionNum", if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER),
                    str(obs.id.toString(), if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    str(PeriodBoundaryCalculator.formatLocalDate(obs.observedAt, data.zoneId), if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER),
                    str(PeriodBoundaryCalculator.formatLocalTime(obs.observedAt, data.zoneId), if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER),
                    str(roomText, if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP),
                    str(profText, if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP),
                    str("${obs.moment.number}. ${obs.moment.labelId}", if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP),
                    str(if (obs.isCompliant) "Patuh" else "Tidak Patuh", if (obs.isCompliant) STYLE_COMPLIANT else STYLE_NON_COMPLIANT),
                    str(methodText, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    str(gloveText, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER),
                    str(obs.notes.orEmpty(), if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP)
                ),
                height = estimateRowHeight(roomText, profText, obs.notes.orEmpty())
            )
        }

        val lastRow = maxOf(headerRowNum, sheet.nextRowNumber() - 1)
        return sheet.toXml(
            freezeTopRows = headerRowNum,
            autoFilterRef = "A$headerRowNum:L$lastRow",
            landscape = true,
            fitToWidth = 1
        )
    }

    // -------------------------------------------------------------------------
    // Sheet 3 — Rekap Profesi (Anonim — tanpa nama, hanya pekerjaan & rincian)
    // -------------------------------------------------------------------------
    private fun buildPersonnelSheet(data: WorkbookData): String {
        val widths = listOf(6.0, 30.0, 18.0, 14.0, 14.0, 20.0)
        val sheet = SheetBuilder(colWidths = widths)
        sheet.addRow(listOf(str("REKAP KEPATUHAN PER PROFESI (ANONIM)", STYLE_TITLE)), height = 26.0, mergeToCol = widths.size)
        sheet.addRow(listOf(str("Periode: ${PeriodBoundaryCalculator.formatPeriodLabel(data.timeRange)}  •  Laporan bersifat anonim (hanya pekerjaan)", STYLE_SUBTITLE)), height = 19.0, mergeToCol = widths.size)
        sheet.addBlankRow()

        val headerRowNum = sheet.nextRowNumber()
        sheet.addRow(
            listOf(
                str("No.", STYLE_TABLE_HEADER),
                str("Profesi / Pekerjaan", STYLE_TABLE_HEADER),
                str("Total Evaluasi", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Tidak Patuh", STYLE_TABLE_HEADER),
                str("Persentase Kepatuhan", STYLE_TABLE_HEADER)
            ),
            height = 24.0
        )

        val rowsToRender = buildList {
            data.report.byProfession.forEach { p ->
                add(p.label to p.breakdown)
            }
        }

        rowsToRender.forEachIndexed { idx, (label, breakdown) ->
            val alt = idx % 2 == 1
            sheet.addRow(
                listOf(
                    num((idx + 1).toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    str(label, if (alt) STYLE_TEXT_WRAP_ALT else STYLE_TEXT_WRAP),
                    num(breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    pctOrDash(breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                ),
                height = 20.0
            )
        }

        val lastRow = maxOf(headerRowNum, sheet.nextRowNumber() - 1)
        return sheet.toXml(
            freezeTopRows = headerRowNum,
            autoFilterRef = "A$headerRowNum:F$lastRow",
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

        val totalOpportunities = data.report.byMoment.sumOf { it.breakdown.total }
        val totalMomentCompliant = data.report.byMoment.sumOf { it.breakdown.compliant }
        val totalMomentNonCompliant = totalOpportunities - totalMomentCompliant
        val momentOverallRate = if (totalOpportunities == 0) null else (totalMomentCompliant.toDouble() / totalOpportunities.toDouble()) * 100.0
        sheet.addRow(
            listOf(
                str("Total Peluang (5 Momen)", STYLE_KPI_LABEL),
                num(totalOpportunities.toDouble(), STYLE_KPI_VALUE_INT),
                num(totalMomentCompliant.toDouble(), STYLE_KPI_VALUE_INT),
                num(totalMomentNonCompliant.toDouble(), STYLE_KPI_VALUE_INT),
                pctOrDash(momentOverallRate, STYLE_KPI_VALUE_PCT, STYLE_KPI_VALUE_DASH)
            ),
            height = 22.0
        )

        val overall = data.report.overall
        sheet.addRow(
            listOf(
                str("Total Evaluasi Penuh (5/5 Patuh)", STYLE_KPI_LABEL),
                num(overall.total.toDouble(), STYLE_KPI_VALUE_INT),
                num(overall.compliant.toDouble(), STYLE_KPI_VALUE_INT),
                num(overall.nonCompliant.toDouble(), STYLE_KPI_VALUE_INT),
                pctOrDash(overall.complianceRatePercent, STYLE_KPI_VALUE_PCT, STYLE_KPI_VALUE_DASH)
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
                str("Handwash (sabun & air)", STYLE_TEXT_ALT),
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
    // Sheet 6 — Grafik (Native OOXML Bar Charts + Trend Line Chart + Room Chart)
    // -------------------------------------------------------------------------
    private fun buildChartsDataSheet(
        data: WorkbookData,
        trendRows: List<TrendPoint>,
        roomRows: List<id.handhygiene.monitor.domain.calculator.RoomCompliance>
    ): String {
        val widths = listOf(28.0, 16.0, 16.0, 16.0, 14.0, 14.0, 14.0, 14.0, 14.0)
        val sheet = SheetBuilder(colWidths = widths)
        // Row 1
        sheet.addRow(listOf(str("GRAFIK KEPATUHAN KEBERSIHAN TANGAN — HANDEVO", STYLE_TITLE)), height = 26.0, mergeToCol = 9)
        // Row 2
        sheet.addRow(listOf(str("Periode: ${PeriodBoundaryCalculator.formatPeriodLabel(data.timeRange)}  •  Grafik Excel otomatis dari data di bawah", STYLE_SUBTITLE)), height = 19.0, mergeToCol = 9)
        // Row 3
        sheet.addBlankRow()
        // Row 4
        sheet.addRow(listOf(str("A. DATA KEPATUHAN TOTAL", STYLE_SECTION)), height = 21.0, mergeToCol = 3)
        // Row 5
        sheet.addRow(listOf(str("Status", STYLE_TABLE_HEADER), str("Jumlah", STYLE_TABLE_HEADER)), height = 20.0)
        // Row 6 (A6:B6)
        sheet.addRow(listOf(str("Patuh", STYLE_TEXT), num(data.report.overall.compliant.toDouble(), STYLE_INT)), height = 19.0)
        // Row 7 (A7:B7)
        sheet.addRow(listOf(str("Tidak Patuh", STYLE_TEXT_ALT), num(data.report.overall.nonCompliant.toDouble(), STYLE_INT_ALT)), height = 19.0)
        // Row 8
        sheet.addBlankRow()
        // Row 9
        sheet.addRow(listOf(str("B. DATA 5 MOMEN WHO", STYLE_SECTION)), height = 21.0, mergeToCol = 3)
        // Row 10
        sheet.addRow(
            listOf(
                str("Momen", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Total", STYLE_TABLE_HEADER)
            ),
            height = 20.0
        )
        // Rows 11..15 (A11:C15)
        data.report.byMoment.forEachIndexed { idx, mc ->
            val alt = idx % 2 == 1
            sheet.addRow(
                listOf(
                    str(mc.moment.shortLabel, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(mc.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(mc.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT)
                ),
                height = 19.0
            )
        }
        // Row 16
        sheet.addBlankRow()
        // Row 17
        sheet.addRow(listOf(str("C. DATA TREN KEPATUHAN (%)", STYLE_SECTION)), height = 21.0, mergeToCol = 3)
        // Row 18
        sheet.addRow(listOf(str("Periode", STYLE_TABLE_HEADER), str("Kepatuhan (%)", STYLE_TABLE_HEADER)), height = 20.0)
        // Rows 19..(18+T)
        trendRows.forEachIndexed { idx, pt ->
            val alt = idx % 2 == 1
            val rateFraction = (pt.complianceRatePercent ?: 0.0) / 100.0
            sheet.addRow(
                listOf(
                    str(pt.label, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(rateFraction, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT)
                ),
                height = 19.0
            )
        }
        // Blank row
        sheet.addBlankRow()
        // Section D: Per-room compliance table for chart4
        sheet.addRow(listOf(str("D. DATA KEPATUHAN PER RUANGAN", STYLE_SECTION)), height = 21.0, mergeToCol = 4)
        sheet.addRow(
            listOf(
                str("Ruangan", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Total", STYLE_TABLE_HEADER),
                str("Kepatuhan (%)", STYLE_TABLE_HEADER)
            ),
            height = 20.0
        )
        roomRows.forEachIndexed { idx, rc ->
            val alt = idx % 2 == 1
            sheet.addRow(
                listOf(
                    str(rc.roomLabel, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(rc.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(rc.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    pctOrDash(rc.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                ),
                height = 19.0
            )
        }

        return sheet.toXml(
            landscape = true,
            fitToWidth = 1,
            drawingRelId = "rId1"
        )
    }

    // -------------------------------------------------------------------------
    // Dynamic Sheets 7..N — Per-room summary + native OOXML bar & trend charts
    // -------------------------------------------------------------------------
    private fun buildRoomSheet(
        data: WorkbookData,
        spec: RoomSheetSpec,
        trendRows: List<TrendPoint>
    ): Pair<String, Int> {
        val widths = listOf(30.0, 16.0, 16.0, 16.0, 18.0, 14.0, 14.0, 14.0, 14.0)
        val sheet = SheetBuilder(colWidths = widths)
        val r = spec.report

        // Row 1
        sheet.addRow(listOf(str("LAPORAN RUANGAN: ${spec.roomLabel.uppercase()}", STYLE_TITLE)), height = 26.0, mergeToCol = 9)
        // Row 2
        sheet.addRow(listOf(str("Periode: ${PeriodBoundaryCalculator.formatPeriodLabel(data.timeRange)}  •  Anonim (tanpa nama tenkes/pasien)", STYLE_SUBTITLE)), height = 19.0, mergeToCol = 9)
        // Row 3
        sheet.addBlankRow()
        // Row 4
        sheet.addRow(listOf(str("A. RINGKASAN KEPATUHAN RUANGAN", STYLE_SECTION)), height = 21.0, mergeToCol = 5)
        // Row 5
        sheet.addRow(
            listOf(
                str("Total Tenkes (Evaluasi)", STYLE_KPI_LABEL),
                num(r.overall.total.toDouble(), STYLE_KPI_VALUE_INT),
                str("", STYLE_DEFAULT),
                str("Tingkat Kepatuhan (5/5)", STYLE_KPI_LABEL),
                pctOrDash(r.overall.complianceRatePercent, STYLE_KPI_VALUE_PCT, STYLE_KPI_VALUE_DASH)
            ),
            height = 24.0
        )
        // Row 6
        sheet.addRow(
            listOf(
                str("Patuh", STYLE_KPI_LABEL),
                num(r.overall.compliant.toDouble(), STYLE_KPI_VALUE_INT),
                str("", STYLE_DEFAULT),
                str("Tidak Patuh", STYLE_KPI_LABEL),
                num(r.overall.nonCompliant.toDouble(), STYLE_KPI_VALUE_INT)
            ),
            height = 24.0
        )
        // Row 7
        sheet.addBlankRow()
        // Row 8
        sheet.addRow(listOf(str("B. KEPATUHAN 5 MOMEN WHO", STYLE_SECTION)), height = 21.0, mergeToCol = 5)
        // Row 9 (Header for room moments bar chart)
        sheet.addRow(
            listOf(
                str("Momen", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Total", STYLE_TABLE_HEADER),
                str("Tidak Patuh", STYLE_TABLE_HEADER),
                str("Kepatuhan (%)", STYLE_TABLE_HEADER)
            ),
            height = 20.0
        )
        // Rows 10..14 (A10:C14 drive the room's 5-moment bar chart)
        r.byMoment.forEachIndexed { idx, mc ->
            val alt = idx % 2 == 1
            sheet.addRow(
                listOf(
                    str(mc.moment.shortLabel, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(mc.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(mc.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(mc.breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    pctOrDash(mc.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                ),
                height = 19.0
            )
        }
        // Row 15
        sheet.addBlankRow()
        // Row 16
        sheet.addRow(listOf(str("C. TREN KEPATUHAN (%)", STYLE_SECTION)), height = 21.0, mergeToCol = 5)
        // Row 17 (Header for room trend line chart)
        sheet.addRow(
            listOf(
                str("Periode", STYLE_TABLE_HEADER),
                str("Kepatuhan (%)", STYLE_TABLE_HEADER),
                str("Total Evaluasi", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Tidak Patuh", STYLE_TABLE_HEADER)
            ),
            height = 20.0
        )
        // Rows 18..(17+RT)
        trendRows.forEachIndexed { idx, pt ->
            val alt = idx % 2 == 1
            val rateFraction = (pt.complianceRatePercent ?: 0.0) / 100.0
            sheet.addRow(
                listOf(
                    str(pt.label, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(rateFraction, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT),
                    num(pt.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(pt.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num((pt.total - pt.compliant).toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT)
                ),
                height = 19.0
            )
        }
        sheet.addBlankRow()

        // Section D: Professions in this room
        sheet.addRow(listOf(str("D. KEPATUHAN PER PROFESI", STYLE_SECTION)), height = 21.0, mergeToCol = 5)
        sheet.addRow(
            listOf(
                str("Profesi", STYLE_TABLE_HEADER),
                str("Total Tenkes", STYLE_TABLE_HEADER),
                str("Patuh", STYLE_TABLE_HEADER),
                str("Tidak Patuh", STYLE_TABLE_HEADER),
                str("Kepatuhan (%)", STYLE_TABLE_HEADER)
            ),
            height = 20.0
        )
        r.byProfession.forEachIndexed { idx, pc ->
            val alt = idx % 2 == 1
            sheet.addRow(
                listOf(
                    str(pc.label, if (alt) STYLE_TEXT_ALT else STYLE_TEXT),
                    num(pc.breakdown.total.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(pc.breakdown.compliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    num(pc.breakdown.nonCompliant.toDouble(), if (alt) STYLE_INT_ALT else STYLE_INT),
                    pctOrDash(pc.breakdown.complianceRatePercent, if (alt) STYLE_PERCENT_ALT else STYLE_PERCENT, if (alt) STYLE_TEXT_CENTER_ALT else STYLE_TEXT_CENTER)
                ),
                height = 19.0
            )
        }

        val chartAnchorRow = sheet.nextRowNumber() + 2
        val xml = sheet.toXml(
            landscape = true,
            fitToWidth = 1,
            drawingRelId = "rId1"
        )
        return xml to chartAnchorRow
    }

    private fun sheetDrawingRelsXml(drawingNumber: Int): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing$drawingNumber.xml"/>
</Relationships>"""

    private fun drawing1RelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart" Target="../charts/chart1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart" Target="../charts/chart2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart" Target="../charts/chart3.xml"/>
  <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart" Target="../charts/chart4.xml"/>
</Relationships>"""

    private fun roomDrawingRelsXml(momentsChartNumber: Int, trendChartNumber: Int): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart" Target="../charts/chart$momentsChartNumber.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart" Target="../charts/chart$trendChartNumber.xml"/>
</Relationships>"""

    private fun drawing1Xml(chartStartRow: Int): String {
        val r0 = (chartStartRow - 1).coerceAtLeast(1)
        val r1 = r0 + 15
        val r2 = r1 + 2
        val r3 = r2 + 16
        val r4 = r3 + 2
        val r5 = r4 + 16
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing"
          xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
          xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart">
  <xdr:twoCellAnchor>
    <xdr:from><xdr:col>0</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r0</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>
    <xdr:to><xdr:col>4</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r1</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:to>
    <xdr:graphicFrame macro="">
      <xdr:nvGraphicFramePr>
        <xdr:cNvPr id="2" name="Batang Kepatuhan Total"/>
        <xdr:cNvGraphicFramePr/>
      </xdr:nvGraphicFramePr>
      <xdr:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/></xdr:xfrm>
      <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/chart">
        <c:chart r:id="rId1"/>
      </a:graphicData></a:graphic>
    </xdr:graphicFrame>
    <xdr:clientData/>
  </xdr:twoCellAnchor>
  <xdr:twoCellAnchor>
    <xdr:from><xdr:col>4</xdr:col><xdr:colOff>120000</xdr:colOff><xdr:row>$r0</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>
    <xdr:to><xdr:col>9</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r1</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:to>
    <xdr:graphicFrame macro="">
      <xdr:nvGraphicFramePr>
        <xdr:cNvPr id="3" name="Batang 5 Momen WHO"/>
        <xdr:cNvGraphicFramePr/>
      </xdr:nvGraphicFramePr>
      <xdr:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/></xdr:xfrm>
      <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/chart">
        <c:chart r:id="rId2"/>
      </a:graphicData></a:graphic>
    </xdr:graphicFrame>
    <xdr:clientData/>
  </xdr:twoCellAnchor>
  <xdr:twoCellAnchor>
    <xdr:from><xdr:col>0</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r2</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>
    <xdr:to><xdr:col>9</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r3</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:to>
    <xdr:graphicFrame macro="">
      <xdr:nvGraphicFramePr>
        <xdr:cNvPr id="4" name="Trend Kepatuhan"/>
        <xdr:cNvGraphicFramePr/>
      </xdr:nvGraphicFramePr>
      <xdr:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/></xdr:xfrm>
      <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/chart">
        <c:chart r:id="rId3"/>
      </a:graphicData></a:graphic>
    </xdr:graphicFrame>
    <xdr:clientData/>
  </xdr:twoCellAnchor>
  <xdr:twoCellAnchor>
    <xdr:from><xdr:col>0</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r4</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>
    <xdr:to><xdr:col>9</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r5</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:to>
    <xdr:graphicFrame macro="">
      <xdr:nvGraphicFramePr>
        <xdr:cNvPr id="5" name="Kepatuhan per Ruangan"/>
        <xdr:cNvGraphicFramePr/>
      </xdr:nvGraphicFramePr>
      <xdr:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/></xdr:xfrm>
      <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/chart">
        <c:chart r:id="rId4"/>
      </a:graphicData></a:graphic>
    </xdr:graphicFrame>
    <xdr:clientData/>
  </xdr:twoCellAnchor>
</xdr:wsDr>"""
    }

    private fun roomDrawingXml(chartStartRow: Int, roomLabel: String): String {
        val r0 = (chartStartRow - 1).coerceAtLeast(1)
        val r1 = r0 + 15
        val safeRoom = escapeXml(sanitizeXmlText(roomLabel))
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing"
          xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
          xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart">
  <xdr:twoCellAnchor>
    <xdr:from><xdr:col>0</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r0</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>
    <xdr:to><xdr:col>4</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r1</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:to>
    <xdr:graphicFrame macro="">
      <xdr:nvGraphicFramePr>
        <xdr:cNvPr id="2" name="5 Momen - $safeRoom"/>
        <xdr:cNvGraphicFramePr/>
      </xdr:nvGraphicFramePr>
      <xdr:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/></xdr:xfrm>
      <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/chart">
        <c:chart r:id="rId1"/>
      </a:graphicData></a:graphic>
    </xdr:graphicFrame>
    <xdr:clientData/>
  </xdr:twoCellAnchor>
  <xdr:twoCellAnchor>
    <xdr:from><xdr:col>4</xdr:col><xdr:colOff>120000</xdr:colOff><xdr:row>$r0</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>
    <xdr:to><xdr:col>9</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r1</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:to>
    <xdr:graphicFrame macro="">
      <xdr:nvGraphicFramePr>
        <xdr:cNvPr id="3" name="Trend - $safeRoom"/>
        <xdr:cNvGraphicFramePr/>
      </xdr:nvGraphicFramePr>
      <xdr:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/></xdr:xfrm>
      <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/chart">
        <c:chart r:id="rId2"/>
      </a:graphicData></a:graphic>
    </xdr:graphicFrame>
    <xdr:clientData/>
  </xdr:twoCellAnchor>
</xdr:wsDr>"""
    }

    private fun strCacheXml(values: List<String>): String = buildString {
        append("""<c:strCache><c:ptCount val="${values.size}"/>""")
        values.forEachIndexed { i, v ->
            append("""<c:pt idx="$i"><c:v>${escapeXml(sanitizeXmlText(v))}</c:v></c:pt>""")
        }
        append("</c:strCache>")
    }

    private fun numCacheXml(values: List<Double>, formatCode: String = "0"): String = buildString {
        append("""<c:numCache><c:formatCode>$formatCode</c:formatCode><c:ptCount val="${values.size}"/>""")
        values.forEachIndexed { i, v ->
            val safe = if (v.isFinite()) v else 0.0
            append("""<c:pt idx="$i"><c:v>$safe</c:v></c:pt>""")
        }
        append("</c:numCache>")
    }

    private fun totalBarChartXml(data: WorkbookData): String {
        val cats = listOf("Patuh", "Tidak Patuh")
        val vals = listOf(data.report.overall.compliant.toDouble(), data.report.overall.nonCompliant.toDouble())
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<c:chartSpace xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart"
              xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <c:chart>
    <c:title><c:tx><c:rich><a:bodyPr/><a:lstStyle/><a:p><a:pPr><a:defRPr b="1" sz="1200"/></a:pPr><a:r><a:t>Kepatuhan Total</a:t></a:r></a:p></c:rich></c:tx><c:overlay val="0"/></c:title>
    <c:plotArea>
      <c:layout/>
      <c:barChart>
        <c:barDir val="col"/>
        <c:grouping val="clustered"/>
        <c:varyColors val="1"/>
        <c:ser>
          <c:idx val="0"/><c:order val="0"/>
          <c:tx><c:strRef><c:f>Grafik!${'$'}B${'$'}5</c:f>${strCacheXml(listOf("Jumlah"))}</c:strRef></c:tx>
          <c:dPt><c:idx val="0"/><c:spPr><a:solidFill><a:srgbClr val="157347"/></a:solidFill></c:spPr></c:dPt>
          <c:dPt><c:idx val="1"/><c:spPr><a:solidFill><a:srgbClr val="B91C1C"/></a:solidFill></c:spPr></c:dPt>
          <c:cat><c:strRef><c:f>Grafik!${'$'}A${'$'}6:${'$'}A${'$'}7</c:f>${strCacheXml(cats)}</c:strRef></c:cat>
          <c:val><c:numRef><c:f>Grafik!${'$'}B${'$'}6:${'$'}B${'$'}7</c:f>${numCacheXml(vals)}</c:numRef></c:val>
        </c:ser>
        <c:dLbls><c:showLegendKey val="0"/><c:showVal val="1"/><c:showCatName val="0"/><c:showSerName val="0"/><c:showPercent val="0"/></c:dLbls>
        <c:axId val="1001"/><c:axId val="1002"/>
      </c:barChart>
      <c:catAx><c:axId val="1001"/><c:scaling><c:orientation val="minMax"/></c:scaling><c:delete val="0"/><c:axPos val="b"/><c:tickLblPos val="nextTo"/><c:crossAx val="1002"/><c:crosses val="autoZero"/></c:catAx>
      <c:valAx><c:axId val="1002"/><c:scaling><c:orientation val="minMax"/><c:min val="0"/></c:scaling><c:delete val="0"/><c:axPos val="l"/><c:majorGridlines/><c:numFmt formatCode="#,##0" sourceLinked="0"/><c:tickLblPos val="nextTo"/><c:crossAx val="1001"/><c:crosses val="autoZero"/></c:valAx>
    </c:plotArea>
    <c:plotVisOnly val="1"/>
  </c:chart>
</c:chartSpace>"""
    }

    private fun momentsBarChartXml(
        report: ComplianceReport,
        sheetPrefix: String,
        headerRow: Int,
        startRow: Int,
        endRow: Int,
        title: String
    ): String {
        val cats = report.byMoment.map { it.moment.shortLabel }
        val patuhVals = report.byMoment.map { it.breakdown.compliant.toDouble() }
        val totalVals = report.byMoment.map { it.breakdown.total.toDouble() }
        val safeTitle = escapeXml(sanitizeXmlText(title))
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<c:chartSpace xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart"
              xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <c:chart>
    <c:title><c:tx><c:rich><a:bodyPr/><a:lstStyle/><a:p><a:pPr><a:defRPr b="1" sz="1200"/></a:pPr><a:r><a:t>$safeTitle</a:t></a:r></a:p></c:rich></c:tx><c:overlay val="0"/></c:title>
    <c:plotArea>
      <c:layout/>
      <c:barChart>
        <c:barDir val="col"/>
        <c:grouping val="clustered"/>
        <c:ser>
          <c:idx val="0"/><c:order val="0"/>
          <c:tx><c:strRef><c:f>$sheetPrefix${'$'}B${'$'}$headerRow</c:f>${strCacheXml(listOf("Patuh"))}</c:strRef></c:tx>
          <c:spPr><a:solidFill><a:srgbClr val="0F6B6E"/></a:solidFill></c:spPr>
          <c:cat><c:strRef><c:f>$sheetPrefix${'$'}A${'$'}$startRow:${'$'}A${'$'}$endRow</c:f>${strCacheXml(cats)}</c:strRef></c:cat>
          <c:val><c:numRef><c:f>$sheetPrefix${'$'}B${'$'}$startRow:${'$'}B${'$'}$endRow</c:f>${numCacheXml(patuhVals)}</c:numRef></c:val>
        </c:ser>
        <c:ser>
          <c:idx val="1"/><c:order val="1"/>
          <c:tx><c:strRef><c:f>$sheetPrefix${'$'}C${'$'}$headerRow</c:f>${strCacheXml(listOf("Total"))}</c:strRef></c:tx>
          <c:spPr><a:solidFill><a:srgbClr val="94A3B8"/></a:solidFill></c:spPr>
          <c:cat><c:strRef><c:f>$sheetPrefix${'$'}A${'$'}$startRow:${'$'}A${'$'}$endRow</c:f>${strCacheXml(cats)}</c:strRef></c:cat>
          <c:val><c:numRef><c:f>$sheetPrefix${'$'}C${'$'}$startRow:${'$'}C${'$'}$endRow</c:f>${numCacheXml(totalVals)}</c:numRef></c:val>
        </c:ser>
        <c:dLbls><c:showLegendKey val="0"/><c:showVal val="1"/><c:showCatName val="0"/><c:showSerName val="0"/><c:showPercent val="0"/></c:dLbls>
        <c:axId val="2001"/><c:axId val="2002"/>
      </c:barChart>
      <c:catAx><c:axId val="2001"/><c:scaling><c:orientation val="minMax"/></c:scaling><c:delete val="0"/><c:axPos val="b"/><c:tickLblPos val="nextTo"/><c:crossAx val="2002"/><c:crosses val="autoZero"/></c:catAx>
      <c:valAx><c:axId val="2002"/><c:scaling><c:orientation val="minMax"/><c:min val="0"/></c:scaling><c:delete val="0"/><c:axPos val="l"/><c:majorGridlines/><c:numFmt formatCode="#,##0" sourceLinked="0"/><c:tickLblPos val="nextTo"/><c:crossAx val="2001"/><c:crosses val="autoZero"/></c:valAx>
    </c:plotArea>
    <c:legend><c:legendPos val="b"/><c:overlay val="0"/></c:legend>
    <c:plotVisOnly val="1"/>
  </c:chart>
</c:chartSpace>"""
    }

    private fun trendLineChartXml(
        trendRows: List<TrendPoint>,
        sheetPrefix: String,
        headerRow: Int,
        startRow: Int,
        endRow: Int,
        title: String
    ): String {
        val cats = trendRows.map { it.label }
        val vals = trendRows.map { (it.complianceRatePercent ?: 0.0) / 100.0 }
        val safeTitle = escapeXml(sanitizeXmlText(title))
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<c:chartSpace xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart"
              xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <c:chart>
    <c:title><c:tx><c:rich><a:bodyPr/><a:lstStyle/><a:p><a:pPr><a:defRPr b="1" sz="1200"/></a:pPr><a:r><a:t>$safeTitle</a:t></a:r></a:p></c:rich></c:tx><c:overlay val="0"/></c:title>
    <c:plotArea>
      <c:layout/>
      <c:lineChart>
        <c:grouping val="standard"/>
        <c:ser>
          <c:idx val="0"/><c:order val="0"/>
          <c:tx><c:strRef><c:f>$sheetPrefix${'$'}B${'$'}$headerRow</c:f>${strCacheXml(listOf("Kepatuhan (%)"))}</c:strRef></c:tx>
          <c:spPr><a:ln w="28575"><a:solidFill><a:srgbClr val="0F6B6E"/></a:solidFill></a:ln></c:spPr>
          <c:marker><c:symbol val="circle"/><c:size val="7"/></c:marker>
          <c:cat><c:strRef><c:f>$sheetPrefix${'$'}A${'$'}$startRow:${'$'}A${'$'}$endRow</c:f>${strCacheXml(cats)}</c:strRef></c:cat>
          <c:val><c:numRef><c:f>$sheetPrefix${'$'}B${'$'}$startRow:${'$'}B${'$'}$endRow</c:f>${numCacheXml(vals, "0.0%")}</c:numRef></c:val>
        </c:ser>
        <c:dLbls><c:showLegendKey val="0"/><c:showVal val="1"/><c:showCatName val="0"/><c:showSerName val="0"/><c:showPercent val="0"/></c:dLbls>
        <c:smooth val="0"/>
        <c:axId val="3001"/><c:axId val="3002"/>
      </c:lineChart>
      <c:catAx><c:axId val="3001"/><c:scaling><c:orientation val="minMax"/></c:scaling><c:delete val="0"/><c:axPos val="b"/><c:tickLblPos val="nextTo"/><c:crossAx val="3002"/><c:crosses val="autoZero"/></c:catAx>
      <c:valAx><c:axId val="3002"/><c:scaling><c:orientation val="minMax"/><c:min val="0"/><c:max val="1"/></c:scaling><c:delete val="0"/><c:axPos val="l"/><c:majorGridlines/><c:numFmt formatCode="0%" sourceLinked="0"/><c:tickLblPos val="nextTo"/><c:crossAx val="3001"/><c:crosses val="autoZero"/></c:valAx>
    </c:plotArea>
    <c:plotVisOnly val="1"/>
  </c:chart>
</c:chartSpace>"""
    }

    private fun roomsBarChartXml(
        roomRows: List<id.handhygiene.monitor.domain.calculator.RoomCompliance>,
        headerRow: Int,
        startRow: Int,
        endRow: Int
    ): String {
        val cats = roomRows.map { it.roomLabel }
        val patuhVals = roomRows.map { it.breakdown.compliant.toDouble() }
        val totalVals = roomRows.map { it.breakdown.total.toDouble() }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<c:chartSpace xmlns:c="http://schemas.openxmlformats.org/drawingml/2006/chart"
              xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <c:chart>
    <c:title><c:tx><c:rich><a:bodyPr/><a:lstStyle/><a:p><a:pPr><a:defRPr b="1" sz="1200"/></a:pPr><a:r><a:t>Kepatuhan per Ruangan (Patuh vs Total)</a:t></a:r></a:p></c:rich></c:tx><c:overlay val="0"/></c:title>
    <c:plotArea>
      <c:layout/>
      <c:barChart>
        <c:barDir val="col"/>
        <c:grouping val="clustered"/>
        <c:ser>
          <c:idx val="0"/><c:order val="0"/>
          <c:tx><c:strRef><c:f>Grafik!${'$'}B${'$'}$headerRow</c:f>${strCacheXml(listOf("Patuh"))}</c:strRef></c:tx>
          <c:spPr><a:solidFill><a:srgbClr val="157347"/></a:solidFill></c:spPr>
          <c:cat><c:strRef><c:f>Grafik!${'$'}A${'$'}$startRow:${'$'}A${'$'}$endRow</c:f>${strCacheXml(cats)}</c:strRef></c:cat>
          <c:val><c:numRef><c:f>Grafik!${'$'}B${'$'}$startRow:${'$'}B${'$'}$endRow</c:f>${numCacheXml(patuhVals)}</c:numRef></c:val>
        </c:ser>
        <c:ser>
          <c:idx val="1"/><c:order val="1"/>
          <c:tx><c:strRef><c:f>Grafik!${'$'}C${'$'}$headerRow</c:f>${strCacheXml(listOf("Total"))}</c:strRef></c:tx>
          <c:spPr><a:solidFill><a:srgbClr val="94A3B8"/></a:solidFill></c:spPr>
          <c:cat><c:strRef><c:f>Grafik!${'$'}A${'$'}$startRow:${'$'}A${'$'}$endRow</c:f>${strCacheXml(cats)}</c:strRef></c:cat>
          <c:val><c:numRef><c:f>Grafik!${'$'}C${'$'}$startRow:${'$'}C${'$'}$endRow</c:f>${numCacheXml(totalVals)}</c:numRef></c:val>
        </c:ser>
        <c:dLbls><c:showLegendKey val="0"/><c:showVal val="1"/><c:showCatName val="0"/><c:showSerName val="0"/><c:showPercent val="0"/></c:dLbls>
        <c:axId val="4001"/><c:axId val="4002"/>
      </c:barChart>
      <c:catAx><c:axId val="4001"/><c:scaling><c:orientation val="minMax"/></c:scaling><c:delete val="0"/><c:axPos val="b"/><c:tickLblPos val="nextTo"/><c:crossAx val="4002"/><c:crosses val="autoZero"/></c:catAx>
      <c:valAx><c:axId val="4002"/><c:scaling><c:orientation val="minMax"/><c:min val="0"/></c:scaling><c:delete val="0"/><c:axPos val="l"/><c:majorGridlines/><c:numFmt formatCode="#,##0" sourceLinked="0"/><c:tickLblPos val="nextTo"/><c:crossAx val="4001"/><c:crosses val="autoZero"/></c:valAx>
    </c:plotArea>
    <c:legend><c:legendPos val="b"/><c:overlay val="0"/></c:legend>
    <c:plotVisOnly val="1"/>
  </c:chart>
</c:chartSpace>"""
    }

    // -------------------------------------------------------------------------
    // Helpers & OOXML builders
    // -------------------------------------------------------------------------
    private fun estimateRowHeight(vararg texts: String): Double {
        val maxLines = texts.maxOfOrNull { text ->
            if (text.isEmpty()) 1
            else text.split('\n').sumOf { line -> (line.length / 34) + 1 }
        } ?: 1
        return (maxLines.coerceIn(1, 8) * 15.0 + 6.0)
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

        fun addRow(
            cells: List<Cell>,
            height: Double? = null,
            mergeToCol: Int? = null,
            mergeCols: Pair<Int, Int>? = null
        ) {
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
            if (mergeCols != null && mergeCols.second > mergeCols.first) {
                merges.add("${colLetter(mergeCols.first)}$r:${colLetter(mergeCols.second)}$r")
            }
        }

        fun addBlankRow() {
            currentRow++
        }

        fun toXml(
            freezeTopRows: Int = 0,
            autoFilterRef: String? = null,
            landscape: Boolean = true,
            fitToWidth: Int = 1,
            drawingRelId: String? = null
        ): String {
            val sb = StringBuilder(4096)
            sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            val rNs = if (drawingRelId != null) {
                """ xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships""""
            } else ""
            sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"$rNs>""")
            if (fitToWidth > 0) {
                sb.append("""<sheetPr><pageSetUpPr fitToPage="1"/></sheetPr>""")
            }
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
            if (drawingRelId != null) {
                sb.append("""<drawing r:id="$drawingRelId"/>""")
            }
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

    /**
     * Sanitizes a worksheet tab name for Excel OOXML:
     * - Strips forbidden characters: `\ / ? * [ ] :`
     * - Trims whitespace and leading/trailing single quotes
     * - Enforces max length of 31 characters
     * - Ensures case-insensitive uniqueness against [usedNamesLower]
     */
    internal fun sanitizeUniqueSheetName(raw: String, usedNamesLower: MutableSet<String>): String {
        val cleaned = sanitizeXmlText(raw)
            .replace(Regex("""[\\/?*\[\]:]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('\'')
            .ifEmpty { "Ruangan" }

        val base = cleaned.take(31).trimEnd('\'', ' ').ifEmpty { "Ruangan" }
        var candidate = base
        var counter = 2
        while (candidate.lowercase() in usedNamesLower) {
            val suffix = " ($counter)"
            val maxBaseLen = (31 - suffix.length).coerceAtLeast(1)
            candidate = base.take(maxBaseLen).trimEnd('\'', ' ') + suffix
            counter++
        }
        usedNamesLower.add(candidate.lowercase())
        return candidate
    }

    /** Formats a sheet name prefix for Excel chart formulas (always quotes & XML-escapes safely). */
    private fun quoteSheetRef(sheetName: String): String =
        escapeXml("'${sanitizeXmlText(sheetName).replace("'", "''")}'!")

    private fun contentTypesXml(totalSheets: Int, totalDrawings: Int, totalCharts: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..totalSheets) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        for (i in 1..totalDrawings) {
            append("""<Override PartName="/xl/drawings/drawing$i.xml" ContentType="application/vnd.openxmlformats-officedocument.drawing+xml"/>""")
        }
        for (i in 1..totalCharts) {
            append("""<Override PartName="/xl/charts/chart$i.xml" ContentType="application/vnd.openxmlformats-officedocument.drawingml.chart+xml"/>""")
        }
        append("</Types>")
    }

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(sheetNames: List<String>): String {
        val sheets = sheetNames.mapIndexed { idx, name ->
            """<sheet name="${escapeXml(sanitizeXmlText(name))}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
        }.joinToString("")
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>$sheets</sheets>
</workbook>"""
    }

    private fun workbookRelsXml(totalSheets: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..totalSheets) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${totalSheets + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="2">
    <numFmt numFmtId="164" formatCode="#,##0"/>
    <numFmt numFmtId="165" formatCode="0.0%"/>
  </numFmts>
  <fonts count="9">
    <font><sz val="11"/><name val="Calibri"/><color rgb="FF1E293B"/></font>
    <font><b/><sz val="15"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font>
    <font><sz val="11"/><name val="Calibri"/><color rgb="FF0F4C5C"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF0F6B6E"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font>
    <font><b/><sz val="13"/><name val="Calibri"/><color rgb="FF0F4C5C"/></font>
    <font><i/><sz val="10"/><name val="Calibri"/><color rgb="FF475569"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF166534"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF991B1B"/></font>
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
  <cellXfs count="22">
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
    <xf numFmtId="0" fontId="8" fillId="7" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="5" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""
}
