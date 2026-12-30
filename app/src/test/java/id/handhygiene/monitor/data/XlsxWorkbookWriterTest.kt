package id.handhygiene.monitor.data

import id.handhygiene.monitor.data.exporter.XlsxWorkbookWriter
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.model.AppSettings
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Observation
import id.handhygiene.monitor.domain.model.ObservationWithPersonnel
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.ReportPeriodType
import id.handhygiene.monitor.domain.model.WhoMoment
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

class XlsxWorkbookWriterTest {

    private val jakarta = ZoneId.of("Asia/Jakarta")

    private fun validateAllXmlEntries(file: File) {
        assertTrue("Workbook validation failed", XlsxWorkbookWriter.validateWorkbookFile(file))
        val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        ZipFile(file).use { zip ->
            val entries = zip.entries().toList()
            for (entry in entries) {
                if (entry.name.endsWith(".xml") || entry.name.endsWith(".rels")) {
                    val xml = zip.getInputStream(entry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                    val builder = dbf.newDocumentBuilder()
                    builder.parse(InputSource(StringReader(xml)))
                }
            }
        }
    }

    @Test
    fun emptyReportCreatesValidFiveSheetWorkbook() {
        val temp = File.createTempFile("hh_empty_", ".xlsx")
        try {
            val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.THIS_MONTH, LocalDate.of(2026, 12, 21), jakarta)
            val report = ComplianceCalculator.calculate(emptyList(), range, jakarta)
            XlsxWorkbookWriter.writeAndValidate(
                temp,
                XlsxWorkbookWriter.WorkbookData(
                    records = emptyList(),
                    report = report,
                    timeRange = range,
                    settings = AppSettings(hospitalName = "RS Harapan Sehat", unitName = "IGD", observerName = "Tim PPI"),
                    generatedAt = Instant.parse("2026-12-21T05:00:00Z"),
                    zoneId = jakarta
                )
            )
            validateAllXmlEntries(temp)
        } finally {
            temp.delete()
        }
    }

    @Test
    fun populatedReportWithIndonesianCharsAndXmlSpecialCharsMatchesDomainCalculations() {
        val temp = File.createTempFile("hh_full_", ".xlsx")
        try {
            val drId = UUID.randomUUID()
            val obsTime = Instant.parse("2026-12-21T04:15:00Z")
            val records = listOf(
                ObservationWithPersonnel(
                    observation = Observation(
                        id = UUID.randomUUID(),
                        personnelId = drId,
                        profession = Profession.DOCTOR,
                        room = "IGD & ICU",
                        observedNameInput = "dr. Nadin",
                        observedAt = obsTime,
                        moment = WhoMoment.BEFORE_PATIENT_CONTACT,
                        handHygienePerformed = true,
                        method = HandHygieneMethod.ALCOHOL_BASED_HANDRUB,
                        glovesUsed = GloveUsage.NO,
                        notes = "Catatan dengan karakter <khusus> & \"tanda petik\" — rapi",
                        createdAt = obsTime,
                        updatedAt = obsTime
                    ),
                    personnelDisplayName = "dr. Nadin",
                    personnelIsActive = true
                ),
                ObservationWithPersonnel(
                    observation = Observation(
                        id = UUID.randomUUID(),
                        personnelId = null,
                        profession = Profession.OTHER,
                        professionDetail = "CS",
                        room = "ICU / Bedah: [A] Ruang Isolasi Panjang",
                        observedAt = obsTime.plusSeconds(120),
                        moment = WhoMoment.AFTER_BODY_FLUID_EXPOSURE_RISK,
                        handHygienePerformed = false,
                        method = HandHygieneMethod.NOT_APPLICABLE,
                        glovesUsed = GloveUsage.NO,
                        notes = "Lupa cuci tangan dan sarung tangan",
                        createdAt = obsTime,
                        updatedAt = obsTime
                    ),
                    personnelDisplayName = null,
                    personnelIsActive = null
                )
            )

            val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.THIS_MONTH, LocalDate.of(2026, 12, 21), jakarta)
            val report = ComplianceCalculator.calculate(records, range, jakarta)
            XlsxWorkbookWriter.writeAndValidate(
                temp,
                XlsxWorkbookWriter.WorkbookData(
                    records = records,
                    report = report,
                    timeRange = range,
                    settings = AppSettings(hospitalName = "RS Contoh & Anak", unitName = "Ruang Melati", observerName = "Pengamat A"),
                    generatedAt = obsTime,
                    zoneId = jakarta
                )
            )

            validateAllXmlEntries(temp)

            // Verify detail sheet includes both observation UUIDs exactly once and summary matches 50%
            ZipFile(temp).use { zip ->
                val detailXml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet2.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                records.forEach { rec ->
                    val count = detailXml.split(rec.observation.id.toString()).size - 1
                    assertEquals("Observation ID should appear exactly once", 1, count)
                }
                assertTrue(detailXml.contains("&lt;khusus&gt; &amp; &quot;tanda petik&quot;"))
                // Report MUST be anonymous: personnel name and observer name must NOT appear.
                assertTrue("Detail sheet must NOT contain personnel name", !detailXml.contains("dr. Nadin"))
                assertTrue("Detail sheet must contain Ruangan header", detailXml.contains(">Ruangan<"))
                assertTrue("Detail sheet must contain Sesi header", detailXml.contains(">Sesi<"))
                assertTrue("Detail sheet must contain Sesi 1", detailXml.contains(">Sesi 1<"))
                assertTrue("Detail sheet must contain room IGD & ICU", detailXml.contains(">IGD &amp; ICU<"))

                val sheet3Xml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet3.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("Sheet 3 must NOT contain personnel name", !sheet3Xml.contains("dr. Nadin"))
                assertTrue("Sheet 3 must contain profession CS detail", sheet3Xml.contains("CS"))

                val summaryXml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("Summary must contain 0.5 for 50% compliance", summaryXml.contains("<v>0.5</v>"))
                assertTrue("Summary must contain hospital name", summaryXml.contains("RS Contoh &amp; Anak"))
                assertTrue("Summary must NOT contain observer name", !summaryXml.contains("Pengamat A"))
                assertTrue("Summary must not group custom professions separately", !summaryXml.contains("RINCIAN PROFESI LAINNYA"))
                assertTrue("Summary must include CS sub-profession", summaryXml.contains(">CS<"))
                assertTrue("Summary must include room recapitulation", summaryXml.contains("REKAPITULASI PER RUANGAN"))

                // Verify native Excel OOXML charts exist and use valid `$` cell references
                val chart1 = zip.getInputStream(zip.getEntry("xl/charts/chart1.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("chart1 must reference Grafik!\$A\$6:\$A\$7", chart1.contains("Grafik!\$A\$6:\$A\$7"))
                assertTrue("chart1 must not contain escaped backslash", !chart1.contains("\\\$"))

                val chart2 = zip.getInputStream(zip.getEntry("xl/charts/chart2.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("chart2 must reference Grafik!\$A\$11:\$A\$15", chart2.contains("Grafik!\$A\$11:\$A\$15"))

                val chart3 = zip.getInputStream(zip.getEntry("xl/charts/chart3.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("chart3 must reference Trend Kepatuhan", chart3.contains("Trend Kepatuhan"))
                assertTrue("chart3 must not contain escaped backslash", !chart3.contains("\\\$"))

                val chart4 = zip.getInputStream(zip.getEntry("xl/charts/chart4.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("chart4 must reference Kepatuhan per Ruangan", chart4.contains("Kepatuhan per Ruangan"))
                assertTrue("chart4 must not contain escaped backslash", !chart4.contains("\\\$"))

                // Verify dynamic per-room sheets (7 & 8) and their charts (5..8)
                val wbXml = zip.getInputStream(zip.getEntry("xl/workbook.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("Workbook must declare R. IGD & ICU sheet", wbXml.contains("""name="R. IGD &amp; ICU""""))
                assertTrue("Workbook must sanitize room sheet name", !wbXml.contains("ICU / Bedah: [A]"))
                assertTrue("Room sheet 7 must exist", zip.getEntry("xl/worksheets/sheet7.xml") != null)
                assertTrue("Room sheet 8 must exist", zip.getEntry("xl/worksheets/sheet8.xml") != null)
                assertTrue("Room chart 5 must exist", zip.getEntry("xl/charts/chart5.xml") != null)
                assertTrue("Room chart 8 must exist", zip.getEntry("xl/charts/chart8.xml") != null)
                val chart5 = zip.getInputStream(zip.getEntry("xl/charts/chart5.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("Room chart5 must not contain escaped backslash", !chart5.contains("\\\$"))
                val chart7 = zip.getInputStream(zip.getEntry("xl/charts/chart7.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("Room chart7 (R. IGD & ICU) must XML-escape ampersand in sheet ref", chart7.contains("&amp;"))

                val momentsXml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet4.xml"))
                    .bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                assertTrue("Sheet 4 must show Total Peluang (5 Momen)", momentsXml.contains("Total Peluang (5 Momen)"))
                assertTrue("Sheet 4 must show Total Evaluasi Penuh", momentsXml.contains("Total Evaluasi Penuh (5/5 Patuh)"))
            }
        } finally {
            temp.delete()
        }
    }
}
