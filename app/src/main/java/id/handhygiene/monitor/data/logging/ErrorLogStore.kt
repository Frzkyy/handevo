package id.handhygiene.monitor.data.logging

import android.content.Context
import id.handhygiene.monitor.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ErrorLogEntry(
    val timestamp: String,
    val source: String,
    val message: String,
    val stackTrace: String
)

/**
 * Persistent local error & crash log store for Debug Mode diagnostics.
 * - 100% offline, stored inside app-private `filesDir/logs/handevo_error.log`.
 * - Bounded size (max [MAX_ENTRIES] entries) so logs can never exhaust storage.
 * - Thread-safe and never throws back to callers.
 */
class ErrorLogStore(context: Context) {

    private val logFile = File(File(context.filesDir, "logs"), "handevo_error.log")
    private val lock = Any()
    private val timeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun installUncaughtExceptionHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            record(source = "CRASH (${thread.name})", throwable = throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun record(source: String, throwable: Throwable, detail: String? = null) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val msg = buildString {
            if (!detail.isNullOrBlank()) {
                append(detail.trim())
                append(" — ")
            }
            append(throwable::class.java.simpleName)
            if (!throwable.message.isNullOrBlank()) {
                append(": ")
                append(throwable.message)
            }
        }
        appendEntry(source = source, message = msg, stackTrace = sw.toString().trim())
    }

    fun recordMessage(source: String, message: String) {
        appendEntry(source = source, message = message.trim(), stackTrace = "")
    }

    fun readEntries(): List<ErrorLogEntry> = synchronized(lock) {
        if (!logFile.exists()) return emptyList()
        runCatching {
            val raw = logFile.readText(StandardCharsets.UTF_8)
            raw.split(ENTRY_SEPARATOR)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .mapNotNull { block -> parseEntry(block) }
                .reversed() // newest first
        }.getOrDefault(emptyList())
    }

    fun readFullText(): String = synchronized(lock) {
        val entries = readEntries()
        if (entries.isEmpty()) return ""
        buildString {
            appendLine("=== HANDEVO ERROR LOG ===")
            appendLine("Versi: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
            appendLine("Total entri: ${entries.size}")
            appendLine()
            entries.forEachIndexed { idx, e ->
                appendLine("#${idx + 1} [${e.timestamp}] ${e.source}")
                appendLine("Pesan: ${e.message}")
                if (e.stackTrace.isNotBlank()) {
                    appendLine(e.stackTrace)
                }
                appendLine("----------------------------------------")
            }
        }
    }

    fun clear() = synchronized(lock) {
        runCatching {
            if (logFile.exists()) logFile.delete()
        }
    }

    private fun appendEntry(source: String, message: String, stackTrace: String) = synchronized(lock) {
        runCatching {
            logFile.parentFile?.mkdirs()
            val stamp = Instant.now().atZone(ZoneId.systemDefault()).format(timeFmt)
            val trimmedTrace = stackTrace.take(MAX_TRACE_CHARS)
            val serialized = buildString {
                appendLine("TIME: $stamp")
                appendLine("SOURCE: ${source.replace("\n", " ")}")
                appendLine("MESSAGE: ${message.replace("\n", " ")}")
                if (trimmedTrace.isNotBlank()) {
                    appendLine("TRACE:")
                    appendLine(trimmedTrace)
                }
            }.trim()

            val existing = if (logFile.exists()) {
                logFile.readText(StandardCharsets.UTF_8)
                    .split(ENTRY_SEPARATOR)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            } else {
                emptyList()
            }
            val updated = (existing + serialized).takeLast(MAX_ENTRIES)
            logFile.writeText(updated.joinToString("\n$ENTRY_SEPARATOR\n") + "\n", StandardCharsets.UTF_8)
        }
    }

    private fun parseEntry(block: String): ErrorLogEntry? {
        val lines = block.lines()
        val time = lines.firstOrNull { it.startsWith("TIME: ") }?.removePrefix("TIME: ")?.trim().orEmpty()
        val source = lines.firstOrNull { it.startsWith("SOURCE: ") }?.removePrefix("SOURCE: ")?.trim().orEmpty()
        val msg = lines.firstOrNull { it.startsWith("MESSAGE: ") }?.removePrefix("MESSAGE: ")?.trim().orEmpty()
        val traceIdx = lines.indexOfFirst { it == "TRACE:" }
        val trace = if (traceIdx >= 0 && traceIdx + 1 < lines.size) {
            lines.subList(traceIdx + 1, lines.size).joinToString("\n").trim()
        } else ""
        if (time.isEmpty() && source.isEmpty() && msg.isEmpty()) return null
        return ErrorLogEntry(
            timestamp = time,
            source = source.ifEmpty { "App" },
            message = msg,
            stackTrace = trace
        )
    }

    companion object {
        private const val ENTRY_SEPARATOR = "===HANDEVO_LOG_ENTRY==="
        private const val MAX_ENTRIES = 80
        private const val MAX_TRACE_CHARS = 3500
    }
}
