package com.kclab.kcplayer.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

data class LogEntry(
    val timestamp: String,
    val level: String,
    val tag: String,
    val message: String
)

object AppLogger {
    private const val MAX_LOGS = 250
    private val entries = CopyOnWriteArrayList<LogEntry>()
    private var logFile: File? = null
    private var crashFile: File? = null
    private var installed = false

    const val DEVELOPER_EMAIL = "sujeetgautamspace@gmail.com"
    const val GITHUB_REPO_URL = "https://github.com/sujeetg563/KC-Player"
    const val GITHUB_ISSUES_URL = "https://github.com/sujeetg563/KC-Player/issues"
    const val GITHUB_NEW_ISSUE_URL = "https://github.com/sujeetg563/KC-Player/issues/new/choose"
    const val GITHUB_RELEASES_URL = "https://github.com/sujeetg563/KC-Player/releases/latest"
    const val DONATE_URL = "https://razorpay.me/@sujeetgautamspace"

    fun installGlobalCrashHandler(context: Context) {
        val appCtx = context.applicationContext
        val dir = File(appCtx.filesDir, "logs").apply { if (!exists()) mkdirs() }
        logFile = File(dir, "runtime.log")
        crashFile = File(dir, "last_crash.log")

        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val crashText = buildString {
                    appendLine("=== KC PLAYER CRASH REPORT ===")
                    appendLine("Time: $stamp")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
                    appendLine("Thread: ${thread.name}")
                    appendLine(sw.toString())
                }
                crashFile?.writeText(crashText)
                log("CRASH", "UncaughtException", throwable.message ?: throwable.javaClass.simpleName)
            } catch (_: Exception) {
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    fun log(level: String, tag: String, message: String) {
        val normLevel = level.trim().uppercase(Locale.US)
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        if (normLevel == "ERROR" || normLevel == "CRASH") {
            entries.add(0, LogEntry(stamp, normLevel, tag, message))
            while (entries.size > MAX_LOGS) {
                runCatching { entries.removeAt(entries.size - 1) }
            }
        }
        runCatching {
            logFile?.appendText("[$stamp][$normLevel][$tag] $message\n")
            if ((logFile?.length() ?: 0L) > 512_000L) {
                val lines = logFile?.readLines()?.takeLast(300).orEmpty()
                logFile?.writeText(lines.joinToString("\n") + "\n")
            }
        }
    }

    fun getLogs(): List<LogEntry> = entries.filter {
        it.level.equals("ERROR", ignoreCase = true) || it.level.equals("CRASH", ignoreCase = true)
    }

    fun getLastCrashReport(): String = runCatching {
        crashFile?.takeIf { it.exists() }?.readText().orEmpty()
    }.getOrDefault("")

    fun buildFullReportText(): String = buildString {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        appendLine("=== KC PLAYER ERROR & CRASH DIAGNOSTIC REPORT ===")
        val appVer = com.kclab.kcplayer.BuildConfig.VERSION_NAME
        appendLine("App Version: KC Player v$appVer (${com.kclab.kcplayer.BuildConfig.VERSION_CODE})")
        appendLine("Generated: $stamp")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
        appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("ABI: ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}")
        appendLine()

        val crash = getLastCrashReport()
        appendLine("=== LAST CRASH STACKTRACE ===")
        if (crash.isNotBlank()) {
            appendLine(crash.trim())
        } else {
            appendLine("No uncaught crash recorded.")
        }
        appendLine()

        appendLine("=== RECENT ERROR & EXCEPTION LOGS ===")
        val snapshot = getLogs()
        if (snapshot.isNotEmpty()) {
            snapshot.take(120).forEach { e ->
                appendLine("[${e.timestamp}][${e.level}][${e.tag}] ${e.message}")
            }
        } else {
            val diskLines = runCatching {
                logFile?.takeIf { it.exists() }?.readLines()?.takeLast(120).orEmpty()
            }.getOrDefault(emptyList())
            if (diskLines.isNotEmpty()) {
                diskLines.forEach { appendLine(it) }
            } else {
                appendLine("No runtime errors or crashes logged in current session.")
            }
        }
    }

    fun clearAll() {
        entries.clear()
        runCatching { logFile?.writeText("") }
        runCatching { crashFile?.delete() }
    }

    fun buildCrashEmailIntent(): Intent {
        val hasCrash = getLastCrashReport().isNotBlank()
        val errorCount = getLogs().size
        val appVer = com.kclab.kcplayer.BuildConfig.VERSION_NAME
        val subject = if (hasCrash) {
            "KC Player v$appVer Crash & Error Report (${Build.MODEL})"
        } else if (errorCount > 0) {
            "KC Player v$appVer Error Report ($errorCount errors - ${Build.MODEL})"
        } else {
            "KC Player v$appVer Bug & Diagnostic Report (${Build.MODEL})"
        }
        val body = buildFullReportText().take(8000)
        return Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse(
                "mailto:$DEVELOPER_EMAIL?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
            )
            putExtra(Intent.EXTRA_EMAIL, arrayOf(DEVELOPER_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildGitHubBugReportIntent(): Intent {
        val hasCrash = getLastCrashReport().isNotBlank()
        val errorCount = getLogs().size
        val appVer = com.kclab.kcplayer.BuildConfig.VERSION_NAME
        val title = when {
            hasCrash -> "[Crash] KC Player v$appVer (${Build.MODEL})"
            errorCount > 0 -> "[Bug] KC Player v$appVer ($errorCount errors - ${Build.MODEL})"
            else -> "[Bug] KC Player v$appVer (${Build.MODEL})"
        }
        val reportBody = buildString {
            appendLine("### Describe the bug")
            appendLine("Please describe what happened and how to reproduce it.")
            appendLine()
            appendLine("### Diagnostic Info")
            appendLine("```")
            appendLine(buildFullReportText().take(3200).trim())
            appendLine("```")
        }
        val issueUri = Uri.parse("$GITHUB_REPO_URL/issues/new").buildUpon()
            .appendQueryParameter("labels", "bug")
            .appendQueryParameter("title", title)
            .appendQueryParameter("body", reportBody)
            .build()
        return Intent(Intent.ACTION_VIEW, issueUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
