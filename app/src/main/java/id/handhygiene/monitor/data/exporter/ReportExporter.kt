package id.handhygiene.monitor.data.exporter

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.model.AppSettings
import id.handhygiene.monitor.domain.model.TimeRange
import id.handhygiene.monitor.domain.repository.ObservationRepository
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import id.handhygiene.monitor.domain.time.TimeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID

data class GeneratedExportFile(
    val file: File,
    val fileName: String,
    val shareUri: Uri,
    val rowCount: Int
)

/**
 * Coordinates snapshot reading, off-main-thread XLSX generation, archive validation,
 * and Storage Access Framework (SAF) writing or share URI exposure.
 */
class ReportExporter(
    private val context: Context,
    private val observationRepository: ObservationRepository,
    private val timeProvider: TimeProvider
) {
    suspend fun generateTempReport(
        timeRange: TimeRange,
        settings: AppSettings
    ): GeneratedExportFile = withContext(Dispatchers.IO) {
        val zoneId = PeriodBoundaryCalculator.safeZoneId(settings.timeZoneId)
        val generatedAt = timeProvider.now()
        val records = observationRepository.getInRangeSnapshot(timeRange)
        val report = ComplianceCalculator.calculate(records, timeRange, zoneId)

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Clean up stale cached exports older than 2 hours.
        val cutoff = timeProvider.now().toEpochMilli() - 2L * 60 * 60 * 1000
        exportsDir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }

        val fileStamp = generatedAt.atZone(zoneId).format(PeriodBoundaryCalculator.FILE_TIMESTAMP_FORMATTER)
        val uniqueSuffix = UUID.randomUUID().toString().take(6)
        val displayFileName = "Laporan_Kebersihan_Tangan_${fileStamp}.xlsx"
        val cacheFileName = "Laporan_Kebersihan_Tangan_${fileStamp}_${uniqueSuffix}.xlsx"
        val tempFile = File(exportsDir, "tmp_${UUID.randomUUID()}.xlsx")

        try {
            XlsxWorkbookWriter.writeAndValidate(
                file = tempFile,
                data = XlsxWorkbookWriter.WorkbookData(
                    records = records,
                    report = report,
                    timeRange = timeRange,
                    settings = settings,
                    generatedAt = generatedAt,
                    zoneId = zoneId
                )
            )
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }

        val finalFile = File(exportsDir, cacheFileName)
        val moved = tempFile.renameTo(finalFile)
        val targetFile = if (moved) finalFile else tempFile

        if (!XlsxWorkbookWriter.validateWorkbookFile(targetFile)) {
            targetFile.delete()
            throw IllegalStateException("File Excel tidak valid setelah pembuatan.")
        }

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )

        GeneratedExportFile(
            file = targetFile,
            fileName = displayFileName,
            shareUri = shareUri,
            rowCount = report.overall.total
        )
    }

    suspend fun writeReportToUri(
        destinationUri: Uri,
        timeRange: TimeRange,
        settings: AppSettings
    ): GeneratedExportFile = withContext(Dispatchers.IO) {
        val generated = generateTempReport(timeRange, settings)
        val resolver = context.contentResolver
        val stream = resolver.openOutputStream(destinationUri, "wt")
            ?: throw IllegalStateException("Tidak dapat membuka lokasi penyimpanan yang dipilih.")
        stream.use { out ->
            FileInputStream(generated.file).use { input ->
                input.copyTo(out)
            }
            out.flush()
        }
        generated
    }

    fun suggestedFileName(settings: AppSettings): String {
        val zoneId = PeriodBoundaryCalculator.safeZoneId(settings.timeZoneId)
        val stamp = timeProvider.now().atZone(zoneId).format(PeriodBoundaryCalculator.FILE_TIMESTAMP_FORMATTER)
        return "Laporan_Kebersihan_Tangan_${stamp}.xlsx"
    }

    companion object {
        const val XLSX_MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }
}
