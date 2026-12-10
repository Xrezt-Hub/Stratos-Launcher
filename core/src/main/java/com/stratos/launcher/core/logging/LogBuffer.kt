package com.stratos.launcher.core.logging

import com.stratos.launcher.core.model.CrashReport
import com.stratos.launcher.core.model.LogEntry
import com.stratos.launcher.core.model.LogLevel
import com.stratos.launcher.core.storage.LauncherPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LogBuffer @Inject constructor(
    private val paths: LauncherPaths
) {
    private val maxEntries = 2500
    private val lock = Any()
    private val backing = ArrayDeque<LogEntry>(maxEntries)
    private val formatter = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    private val _lastCrash = MutableStateFlow<CrashReport?>(null)
    val lastCrash: StateFlow<CrashReport?> = _lastCrash.asStateFlow()

    fun append(level: LogLevel, tag: String, message: String) {
        val entry = LogEntry(
            timestampMs = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message
        )
        synchronized(lock) {
            if (backing.size >= maxEntries) {
                backing.removeFirst()
            }
            backing.addLast(entry)
            _entries.value = backing.toList()
            runCatching {
                paths.latestLogFile().appendText(formatLine(entry) + "\n")
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            backing.clear()
            _entries.value = emptyList()
            _lastCrash.value = null
            runCatching { paths.latestLogFile().writeText("") }
        }
    }

    fun recordCrash(report: CrashReport) {
        _lastCrash.value = report
        append(LogLevel.FATAL, "CrashDetector", "Process exited (${report.exitCode}): ${report.summary}")
    }

    fun exportAsText(): String = synchronized(lock) {
        backing.joinToString("\n") { formatLine(it) }
    }

    private fun formatLine(entry: LogEntry): String {
        val time = formatter.format(Date(entry.timestampMs))
        return "[$time] [${entry.level.name}/${entry.tag}] ${entry.message}"
    }
}
