package com.mileo.app.ui.components

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

private val indiaLocale: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()

private val shortDateFormatter: DateTimeFormatter =
  DateTimeFormatter.ofPattern("dd MMM", Locale.US).withZone(ZoneId.systemDefault())

private val mediumDateTimeFormatter: DateTimeFormatter =
  DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.US).withZone(ZoneId.systemDefault())

private val monthShortFormatter: DateTimeFormatter =
  DateTimeFormatter.ofPattern("MMM yy", Locale.US)

/** Formats a numeric value with fixed decimal places using US locale for tabular alignment. */
fun formatDecimal(value: Double, decimals: Int = 1): String =
  String.format(Locale.US, "%.${decimals}f", value)

/** Formats a whole number with grouping separators (e.g., `19,532`). */
fun formatGroupedNumber(value: Double): String =
  NumberFormat.getIntegerInstance(indiaLocale).format(round(value).toLong())

/** Formats INR currency with Indian comma grouping (e.g., `₹14,250` or `₹200.00`). */
fun formatInr(amount: Double, decimals: Int = 0): String {
  val formatter = NumberFormat.getNumberInstance(indiaLocale).apply {
    minimumFractionDigits = decimals
    maximumFractionDigits = decimals
  }
  return "₹${formatter.format(amount)}"
}

/** Formats an epoch timestamp as a compact chart/timeline label (e.g., `22 Dec`). */
fun formatDateShort(epochMs: Long): String =
  shortDateFormatter.format(Instant.ofEpochMilli(epochMs))

/** Formats an epoch timestamp as a readable date & time string. */
fun formatDateTimeMedium(epochMs: Long): String =
  mediumDateTimeFormatter.format(Instant.ofEpochMilli(epochMs))

/** Formats a [YearMonth] as a short bar chart label (e.g., `Dec 26`). */
fun formatYearMonthShort(month: YearMonth): String =
  month.format(monthShortFormatter)

/** Formats a due date relative to today (e.g., `Due today`, `In 12 days`, `3 days overdue`). */
fun formatDueDateCountdown(
  dueEpochMs: Long,
  nowEpochMs: Long = System.currentTimeMillis(),
): String {
  val zone = ZoneId.systemDefault()
  val today = Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDate()
  val dueDate = Instant.ofEpochMilli(dueEpochMs).atZone(zone).toLocalDate()
  val days = ChronoUnit.DAYS.between(today, dueDate)
  return when {
    days == 0L -> "Due today"
    days == 1L -> "Due tomorrow"
    days > 1L -> "In $days days"
    days == -1L -> "1 day overdue"
    else -> "${abs(days)} days overdue"
  }
}

/** Returns local [LocalDate] for an epoch millis value. */
fun epochMsToLocalDate(epochMs: Long): LocalDate =
  Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()

/**
 * Writes [csvContent] to `cacheDir/exports/mileo_export.csv` and opens the Android share sheet
 * via `FileProvider` (`Intent.ACTION_SEND`).
 */
fun shareCsvExport(context: Context, csvContent: String): Result<Unit> = runCatching {
  val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
  val exportFile = File(exportDir, "mileo_export.csv")
  exportFile.writeText(csvContent, Charsets.UTF_8)

  val uri = FileProvider.getUriForFile(
    context,
    "${context.packageName}.fileprovider",
    exportFile,
  )

  val sendIntent = Intent(Intent.ACTION_SEND).apply {
    type = "text/csv"
    putExtra(Intent.EXTRA_STREAM, uri)
    putExtra(Intent.EXTRA_SUBJECT, "Mileo Fuel & Expense Report")
    putExtra(Intent.EXTRA_TEXT, "Exported fuel logs, pump density ratings, and expenses from Mileo.")
    clipData = ClipData.newRawUri("mileo_export.csv", uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  }

  val chooser = Intent.createChooser(sendIntent, "Share Mileo CSV Report").apply {
    if (context !is Activity) {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }
  context.startActivity(chooser)
}

/**
 * Copies external gallery URIs into `filesDir/scans/` so saved fill-up thumbnails remain readable
 * across app restarts without temporary photo-picker permission expiration.
 */
fun persistScanUriIfNeeded(context: Context, sourceUri: Uri): Uri {
  val ownAuthority = "${context.packageName}.fileprovider"
  if (sourceUri.authority == ownAuthority || sourceUri.scheme == "file") {
    return sourceUri
  }
  return runCatching {
    val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
    val destFile = File(scansDir, "scan_${System.currentTimeMillis()}.jpg")
    context.contentResolver.openInputStream(sourceUri)?.use { input ->
      destFile.outputStream().use { output ->
        input.copyTo(output)
      }
    } ?: return sourceUri

    FileProvider.getUriForFile(context, ownAuthority, destFile)
  }.getOrDefault(sourceUri)
}
