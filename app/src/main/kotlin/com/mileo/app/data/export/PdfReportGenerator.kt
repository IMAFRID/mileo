package com.mileo.app.data.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.data.model.UserUnitSettings
import com.mileo.app.domain.engine.MileageSeriesPoint
import com.mileo.app.domain.engine.VehicleMileageSummary
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Generates branded, 100% offline A4 PDF vehicle reports using [PdfDocument]. */
object PdfReportGenerator {

  private const val PAGE_WIDTH = 595
  private const val PAGE_HEIGHT = 842
  private const val MARGIN = 28f
  private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2

  private val dateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US).withZone(ZoneId.systemDefault())

  fun generateVehicleReportPdf(
    context: Context,
    vehicle: VehicleEntity,
    summary: VehicleMileageSummary,
    logs: List<FuelLogEntity>,
    stationsById: Map<Long, FuelStationEntity>,
    settings: UserUnitSettings,
  ): File {
    val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val outputFile = File(exportsDir, "mileo_report.pdf")

    val document = PdfDocument()
    try {
      val accentColor = when (vehicle.fuelType) {
        FuelType.EV -> Color.parseColor("#00A86B")
        FuelType.CNG -> Color.parseColor("#00897B")
        FuelType.DIESEL -> Color.parseColor("#2E5BFF")
        else -> Color.parseColor("#FF5200")
      }

      var pageNumber = 1
      var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
      var page = document.startPage(pageInfo)
      var canvas = page.canvas

      val seriesByLogId = summary.series.associateBy { it.logId }

      var y = drawHeaderBanner(canvas, vehicle, accentColor)
      y = drawKpiCards(canvas, y + 16f, vehicle, summary, settings)
      y = drawTableHeader(canvas, y + 20f, accentColor, vehicle.fuelType)

      val sortedLogs = logs.sortedByDescending { it.timestampEpochMs }
      val rowHeight = 22f
      val footerTop = PAGE_HEIGHT - 34f

      sortedLogs.forEachIndexed { index, log ->
        if (y + rowHeight > footerTop) {
          drawFooter(canvas, pageNumber)
          document.finishPage(page)

          pageNumber++
          pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
          page = document.startPage(pageInfo)
          canvas = page.canvas
          y = drawTableHeader(canvas, MARGIN, accentColor, vehicle.fuelType)
        }

        drawTableRow(
          canvas = canvas,
          y = y,
          rowHeight = rowHeight,
          isAlternate = index % 2 == 1,
          log = log,
          vehicle = vehicle,
          stationsById = stationsById,
          settings = settings,
          seriesByLogId = seriesByLogId,
        )
        y += rowHeight
      }

      drawFooter(canvas, pageNumber)
      document.finishPage(page)

      FileOutputStream(outputFile).use { out ->
        document.writeTo(out)
      }
    } finally {
      document.close()
    }

    return outputFile
  }

  private fun drawHeaderBanner(
    canvas: Canvas,
    vehicle: VehicleEntity,
    accentColor: Int,
  ): Float {
    val bannerHeight = 96f
    val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), bannerHeight, bannerPaint)

    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 11f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      letterSpacing = 0.08f
    }
    canvas.drawText("MILEO • VEHICLE REPORT", MARGIN, 28f, brandPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 20f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText(vehicle.name, MARGIN, 54f, titlePaint)

    val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(230, 255, 255, 255)
      textSize = 10.5f
    }
    val regPart = vehicle.registrationNumber.ifBlank { "No Reg #" }
    val exportDate = dateFormatter.format(Instant.now())
    canvas.drawText(
      "$regPart  •  ${vehicle.fuelType.label}  •  Exported $exportDate",
      MARGIN,
      76f,
      subtitlePaint,
    )

    return bannerHeight
  }

  private fun drawKpiCards(
    canvas: Canvas,
    startY: Float,
    vehicle: VehicleEntity,
    summary: VehicleMileageSummary,
    settings: UserUnitSettings,
  ): Float {
    val cardGap = 8f
    val cardWidth = (CONTENT_WIDTH - cardGap * 3) / 4f
    val cardHeight = 56f

    val avgPair = UnitFormatter.formatEfficiency(
      summary.averageMileageKmPerL,
      vehicle.fuelType,
      settings.efficiencyUnit,
    )
    val peakPair = summary.highestPeak?.let {
      UnitFormatter.formatEfficiency(it.mileageKmPerL, vehicle.fuelType, settings.efficiencyUnit)
    } ?: ("--" to avgPair.second)
    val dropPair = summary.lowestDrop?.let {
      UnitFormatter.formatEfficiency(it.mileageKmPerL, vehicle.fuelType, settings.efficiencyUnit)
    } ?: ("--" to avgPair.second)
    val totalSpend = UnitFormatter.formatCurrency(summary.totalFuelSpendInr, settings.currency)

    val spendLabel = when (vehicle.fuelType) {
      FuelType.EV -> "CHARGING SPEND"
      FuelType.CNG -> "CNG SPEND"
      else -> "FUEL SPEND"
    }
    val cards = listOf(
      "AVG EFFICIENCY" to "${avgPair.first} ${avgPair.second}",
      "PEAK" to "${peakPair.first} ${peakPair.second}",
      "DROP" to "${dropPair.first} ${dropPair.second}",
      spendLabel to totalSpend,
    )

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5F6F8") }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#E2E5EA")
      style = Paint.Style.STROKE
      strokeWidth = 1f
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#6B7280")
      textSize = 8f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#111827")
      textSize = 12f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    cards.forEachIndexed { index, (label, value) ->
      val left = MARGIN + index * (cardWidth + cardGap)
      val rect = RectF(left, startY, left + cardWidth, startY + cardHeight)
      canvas.drawRoundRect(rect, 6f, 6f, bgPaint)
      canvas.drawRoundRect(rect, 6f, 6f, borderPaint)
      canvas.drawText(label, left + 8f, startY + 20f, labelPaint)
      canvas.drawText(value, left + 8f, startY + 41f, valuePaint)
    }

    return startY + cardHeight
  }

  private fun drawTableHeader(
    canvas: Canvas,
    startY: Float,
    accentColor: Int,
    fuelType: FuelType,
  ): Float {
    val headerHeight = 24f
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    canvas.drawRect(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + headerHeight, bgPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 8.5f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    val includeDensity = fuelType.minDensityKgM3 != null
    val quantityHeader = when (fuelType) {
      FuelType.EV -> "ENERGY"
      FuelType.CNG -> "MASS"
      else -> "VOLUME"
    }
    val cols = columnOffsets(includeDensity)
    val titles = buildList {
      add("DATE")
      add("STATION")
      add("ODOMETER")
      add(quantityHeader)
      add("COST")
      add("EFFICIENCY")
      if (includeDensity) add("DENSITY")
    }
    titles.forEachIndexed { i, title ->
      canvas.drawText(title, cols[i], startY + 15.5f, textPaint)
    }

    return startY + headerHeight
  }

  private fun drawTableRow(
    canvas: Canvas,
    y: Float,
    rowHeight: Float,
    isAlternate: Boolean,
    log: FuelLogEntity,
    vehicle: VehicleEntity,
    stationsById: Map<Long, FuelStationEntity>,
    settings: UserUnitSettings,
    seriesByLogId: Map<Long, MileageSeriesPoint>,
  ) {
    if (isAlternate) {
      val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F9FAFB") }
      canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowHeight, bgPaint)
    }

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#1F2937")
      textSize = 8.5f
    }

    val dateStr = dateFormatter.format(Instant.ofEpochMilli(log.timestampEpochMs))
    val stationName = log.stationNameOverride
      ?: log.stationId?.let { stationsById[it]?.name }
      ?: "-"
    val distVal = UnitFormatter.formatDistance(log.odometerKm, settings.efficiencyUnit)
    val distUnit = UnitFormatter.distanceUnitLabel(settings.efficiencyUnit)
    val odoStr = String.format(Locale.US, "%.0f %s", distVal, distUnit)
    val volUnit = when (vehicle.fuelType) {
      FuelType.EV -> "kWh"
      FuelType.CNG -> "kg"
      else -> "L"
    }
    val volStr = String.format(Locale.US, "%.1f %s", log.liters, volUnit)
    val costStr = UnitFormatter.formatCurrency(log.totalAmountInr, settings.currency)
    val mileageKmPerL = seriesByLogId[log.id]?.mileageKmPerL ?: log.calculatedMileageKmPerL
    val effStr = mileageKmPerL?.let {
      val (v, u) = UnitFormatter.formatEfficiency(it, vehicle.fuelType, settings.efficiencyUnit)
      "$v $u"
    } ?: "--"

    val includeDensity = vehicle.fuelType.minDensityKgM3 != null
    val cols = columnOffsets(includeDensity)
    val values = buildList {
      add(dateStr)
      add(stationName.take(if (includeDensity) 18 else 22))
      add(odoStr)
      add(volStr)
      add(costStr)
      add(effStr)
      if (includeDensity) {
        val densityStr = log.densityKgM3?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
        add(densityStr)
      }
    }
    values.forEachIndexed { i, value ->
      canvas.drawText(value, cols[i], y + 14.5f, textPaint)
    }
  }

  private fun drawFooter(canvas: Canvas, pageNumber: Int) {
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#9CA3AF")
      textSize = 8f
    }
    canvas.drawText("Generated offline by Mileo", MARGIN, PAGE_HEIGHT - 16f, footerPaint)
    canvas.drawText("Page $pageNumber", PAGE_WIDTH - MARGIN - 36f, PAGE_HEIGHT - 16f, footerPaint)
  }

  private fun columnOffsets(includeDensity: Boolean): List<Float> =
    if (includeDensity) {
      listOf(
        MARGIN + 4f,
        MARGIN + 72f,
        MARGIN + 178f,
        MARGIN + 248f,
        MARGIN + 308f,
        MARGIN + 372f,
        MARGIN + 458f,
      )
    } else {
      listOf(
        MARGIN + 4f,
        MARGIN + 80f,
        MARGIN + 210f,
        MARGIN + 292f,
        MARGIN + 370f,
        MARGIN + 448f,
      )
    }
}
