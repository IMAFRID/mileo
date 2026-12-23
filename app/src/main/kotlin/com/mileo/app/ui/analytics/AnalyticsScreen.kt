package com.mileo.app.ui.analytics

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.core.content.FileProvider
import com.mileo.app.MileoApplication
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mileo.app.data.export.PdfReportGenerator
import com.mileo.app.data.model.CurrencyOption
import com.mileo.app.data.model.EfficiencyUnit
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.data.model.UserUnitSettings
import com.mileo.app.domain.engine.MileageEngine
import com.mileo.app.domain.engine.MileageSeriesPoint
import com.mileo.app.ui.components.ChartPointUi
import com.mileo.app.ui.components.FuelPriceTrendChart
import com.mileo.app.ui.components.MileageTrendChart
import com.mileo.app.ui.components.SpendBreakdownPointUi
import com.mileo.app.ui.components.StackedMonthlySpendChart
import com.mileo.app.ui.components.SwiggyFilterPillRow
import com.mileo.app.ui.components.formatDateShort
import com.mileo.app.ui.components.formatDecimal
import com.mileo.app.ui.components.formatYearMonthShort
import com.mileo.app.ui.state.MileoUiState
import com.mileo.app.ui.theme.MileoColors
import com.mileo.app.ui.theme.MileoNumericStyles
import com.mileo.app.ui.theme.MileoTheme
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

private val TimeframeOptions = listOf("1M", "3M", "6M", "All Time")
private const val DAY_MS = 86_400_000L

/**
 * Interactive analytics screen with timeframe filters, mileage Peak/Drop chart & comparison,
 * fuel price trend, monthly spend bar chart, Fuelio-style trip estimator, and CSV export.
 */
@Composable
fun AnalyticsScreen(
  uiState: MileoUiState,
  bottomContentPadding: Dp,
  onExportCsvClick: () -> Unit,
  onShowMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  var selectedTimeframeIndex by rememberSaveable { mutableIntStateOf(3) }
  var tripDistanceText by rememberSaveable { mutableStateOf("150") }
  var exportStatusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

  val activeVehicle = uiState.activeVehicle
  val fuelType = activeVehicle?.fuelType ?: FuelType.PETROL
  val unitSettings = uiState.unitSettings
  val fallbackStopName = if (fuelType == FuelType.EV) "Charge Session" else "Fuel Stop"
  val invertPeakDrop = unitSettings.efficiencyUnit == EfficiencyUnit.L_PER_100KM &&
    fuelType.minDensityKgM3 != null
  val (_, efficiencyUnitLabel) = UnitFormatter.formatEfficiency(
    kmPerUnit = 0.0,
    fuelType = fuelType,
    unit = unitSettings.efficiencyUnit,
  )

  val cutoffEpochMs = remember(selectedTimeframeIndex, activeVehicle?.id, uiState.activeVehicleLogs.size) {
    val now = System.currentTimeMillis()
    when (selectedTimeframeIndex) {
      0 -> now - 30L * DAY_MS
      1 -> now - 90L * DAY_MS
      2 -> now - 180L * DAY_MS
      else -> 0L
    }
  }

  val filteredLogs = remember(uiState.activeVehicleLogs, cutoffEpochMs) {
    if (cutoffEpochMs == 0L) {
      uiState.activeVehicleLogs
    } else {
      uiState.activeVehicleLogs.filter { it.timestampEpochMs >= cutoffEpochMs }
    }
  }

  val filteredExpenses = remember(uiState.activeVehicleExpenses, cutoffEpochMs) {
    if (cutoffEpochMs == 0L) {
      uiState.activeVehicleExpenses
    } else {
      uiState.activeVehicleExpenses.filter { it.timestampEpochMs >= cutoffEpochMs }
    }
  }

  val timeframeSummary = remember(
    uiState.activeVehicleSummary,
    filteredLogs,
    cutoffEpochMs,
    selectedTimeframeIndex,
  ) {
    val full = uiState.activeVehicleSummary
    if (selectedTimeframeIndex == 3 || cutoffEpochMs == 0L) {
      full
    } else {
      val slicedRaw = full.series.filter { it.timestampEpochMs >= cutoffEpochMs }
      val maxPt = slicedRaw.maxByOrNull { it.mileageKmPerL }
      val minPt = if (slicedRaw.size >= 2) {
        slicedRaw.minByOrNull { it.mileageKmPerL }?.takeIf { it.mileageKmPerL < (maxPt?.mileageKmPerL ?: 0.0) }
      } else {
        null
      }
      val flaggedSeries = slicedRaw.map { pt ->
        pt.copy(
          isHighestPeak = maxPt != null && pt.logId == maxPt.logId,
          isLowestDrop = minPt != null && pt.logId == minPt.logId,
        )
      }
      val totalDist = flaggedSeries.sumOf { it.distanceDeltaKm }
      val totalLiters = flaggedSeries.sumOf { it.litersUsed }
      val avgKmPerL = if (totalLiters > 0.0) totalDist / totalLiters else 0.0
      full.copy(
        averageMileageKmPerL = avgKmPerL,
        latestMileageKmPerL = flaggedSeries.lastOrNull()?.mileageKmPerL,
        highestPeak = flaggedSeries.firstOrNull { it.isHighestPeak },
        lowestDrop = flaggedSeries.firstOrNull { it.isLowestDrop },
        totalDistanceKm = totalDist,
        totalFuelSpendInr = filteredLogs.sumOf { it.totalAmountInr.coerceAtLeast(0.0) },
        totalLiters = filteredLogs.sumOf { it.liters.coerceAtLeast(0.0) },
        latestPricePerLiterInr = filteredLogs.maxByOrNull { it.timestampEpochMs }?.pricePerLiterInr,
        series = flaggedSeries,
      )
    }
  }

  val logsById = remember(uiState.activeVehicleLogs) {
    uiState.activeVehicleLogs.associateBy { it.id }
  }

  val mileageChartPoints = remember(
    timeframeSummary.series,
    uiState.stationsById,
    logsById,
    fuelType,
    fallbackStopName,
    unitSettings.efficiencyUnit,
  ) {
    timeframeSummary.series.map { pt ->
      val stationName = pt.stationId?.let { uiState.stationsById[it]?.name }
        ?: logsById[pt.logId]?.stationNameOverride
        ?: fallbackStopName
      val convertedValue = UnitFormatter.convertEfficiency(
        kmPerUnit = pt.mileageKmPerL,
        fuelType = fuelType,
        unit = unitSettings.efficiencyUnit,
      )
      ChartPointUi(
        label = formatDateShort(pt.timestampEpochMs),
        value = convertedValue,
        subtitle = stationName,
        isHighestPeak = pt.isHighestPeak,
        isLowestDrop = pt.isLowestDrop,
      )
    }
  }

  val averageChartValue = remember(
    timeframeSummary.averageMileageKmPerL,
    fuelType,
    unitSettings.efficiencyUnit,
  ) {
    UnitFormatter.convertEfficiency(
      kmPerUnit = timeframeSummary.averageMileageKmPerL,
      fuelType = fuelType,
      unit = unitSettings.efficiencyUnit,
    )
  }

  val ascendingLogs = remember(filteredLogs) {
    filteredLogs.sortedWith(compareBy({ it.timestampEpochMs }, { it.odometerKm }))
  }

  val priceUnitLabel = UnitFormatter.volumeUnitLabel(fuelType, unitSettings.efficiencyUnit)
  val priceChartPoints = remember(ascendingLogs, uiState.stationsById, fallbackStopName, fuelType, unitSettings.efficiencyUnit) {
    ascendingLogs.map { log ->
      val stationName = log.stationId?.let { uiState.stationsById[it]?.name }
        ?: log.stationNameOverride
        ?: fallbackStopName
      val convertedRate = UnitFormatter.convertRatePerUnit(
        pricePerLiterInr = log.pricePerLiterInr,
        fuelType = fuelType,
        unit = unitSettings.efficiencyUnit,
      )
      ChartPointUi(
        label = formatDateShort(log.timestampEpochMs),
        value = convertedRate,
        subtitle = stationName,
      )
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(palette.canvas),
  ) {
    // Top Header
    Surface(color = palette.surface) {
      Column {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Charts & Insights",
              style = MaterialTheme.typography.headlineMedium,
              color = palette.inkPrimary,
            )
            Text(
              text = activeVehicle?.let { "${it.name} · ${it.registrationNumber}" }
                ?: "Select a vehicle to inspect charts",
              style = MaterialTheme.typography.bodySmall,
              color = palette.inkMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          IconButton(onClick = onExportCsvClick) {
            Icon(
              imageVector = Icons.Rounded.FileDownload,
              contentDescription = "Export CSV",
              tint = palette.brandOrange,
            )
          }
        }
        HorizontalDivider(color = palette.hairline)
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(
        top = 14.dp,
        bottom = bottomContentPadding + 20.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item(key = "timeframe_pills") {
        SwiggyFilterPillRow(
          options = TimeframeOptions,
          selectedIndex = selectedTimeframeIndex,
          onSelect = { selectedTimeframeIndex = it },
        )
      }

      // Mileage Trend Chart
      item(key = "mileage_chart") {
        MileageTrendChart(
          points = mileageChartPoints,
          averageValue = averageChartValue,
          unitLabel = efficiencyUnitLabel,
          fuelType = fuelType,
          invertPeakDropForLowerIsBetter = invertPeakDrop,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }

      // Peak vs Drop Side-by-Side Comparison Cards (only when both Peak & Drop exist)
      if (timeframeSummary.highestPeak != null && timeframeSummary.lowestDrop != null) {
        item(key = "peak_vs_drop") {
          PeakVsDropComparisonRow(
            peak = timeframeSummary.highestPeak,
            drop = timeframeSummary.lowestDrop,
            averageMileage = timeframeSummary.averageMileageKmPerL,
            fuelType = fuelType,
            efficiencyUnit = unitSettings.efficiencyUnit,
            stationsById = uiState.stationsById,
            logsById = logsById,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      // Fuel Price Trend + Min/Max Price Alerts
      item(key = "price_chart") {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          FuelPriceTrendChart(
            points = priceChartPoints,
            currency = unitSettings.currency,
            fuelUnit = priceUnitLabel,
          )

          if (ascendingLogs.size >= 2) {
            val minLog = ascendingLogs.minByOrNull { it.pricePerLiterInr }
            val maxLog = ascendingLogs.maxByOrNull { it.pricePerLiterInr }
            if (minLog != null && maxLog != null) {
              val minRateConverted = UnitFormatter.convertRatePerUnit(
                minLog.pricePerLiterInr,
                fuelType,
                unitSettings.efficiencyUnit,
              )
              val maxRateConverted = UnitFormatter.convertRatePerUnit(
                maxLog.pricePerLiterInr,
                fuelType,
                unitSettings.efficiencyUnit,
              )
              PriceAlertsStrip(
                minPrice = minRateConverted,
                minStation = minLog.stationId?.let { uiState.stationsById[it]?.name }
                  ?: minLog.stationNameOverride
                  ?: "Lowest",
                maxPrice = maxRateConverted,
                maxStation = maxLog.stationId?.let { uiState.stationsById[it]?.name }
                  ?: maxLog.stationNameOverride
                  ?: "Highest",
                currency = unitSettings.currency,
                fuelUnit = priceUnitLabel,
              )
            }
          }
        }
      }

      // Stacked Monthly Spend Bar Chart (Fuel + Maintenance Expenses)
      item(key = "monthly_spend") {
        val stackedSpendBars = remember(filteredLogs, filteredExpenses) {
          MileageEngine.monthlyBreakdown(filteredLogs, filteredExpenses).map { item ->
            SpendBreakdownPointUi(
              label = formatYearMonthShort(item.yearMonth),
              fuelAmount = item.fuelSpendInr,
              serviceAmount = item.expenseSpendInr,
              totalAmount = item.totalSpendInr,
            )
          }
        }
        StackedMonthlySpendChart(
          bars = stackedSpendBars,
          currency = unitSettings.currency,
          fuelType = fuelType,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }

      // Trip Cost Estimator Card
      item(key = "trip_estimator") {
        val defaultPrice = when (fuelType) {
          FuelType.EV -> 15.0
          FuelType.CNG -> 85.0
          else -> 103.5
        }
        TripCostEstimatorCard(
          distanceText = tripDistanceText,
          onDistanceChanged = { raw ->
            var seenDot = false
            tripDistanceText = buildString {
              raw.forEach { ch ->
                if (ch.isDigit()) {
                  append(ch)
                } else if (ch == '.' && !seenDot) {
                  seenDot = true
                  append(ch)
                }
              }
            }
          },
          onPresetSelect = { tripDistanceText = it },
          avgMileageKmPerL = uiState.activeVehicleSummary.averageMileageKmPerL,
          latestPricePerLiter = uiState.activeVehicleSummary.latestPricePerLiterInr ?: defaultPrice,
          fuelType = fuelType,
          unitSettings = unitSettings,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }

      // Export CSV Report Card
      item(key = "export_csv") {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        ExportCsvReportCard(
          activeVehicleName = activeVehicle?.name,
          logCount = uiState.allFuelLogs.size,
          expenseCount = uiState.allExpenses.size,
          statusMessage = exportStatusMessage,
          onExportClick = onExportCsvClick,
          onDownloadPdfClick = {
            val vehicle = uiState.activeVehicle
            if (vehicle == null) {
              val msg = "Select a vehicle first to export a PDF report."
              exportStatusMessage = true to msg
              onShowMessage(msg)
              return@ExportCsvReportCard
            }
            scope.launch {
              exportStatusMessage = null
              runCatching {
                val pdfFile = withContext(Dispatchers.IO) {
                  PdfReportGenerator.generateVehicleReportPdf(
                    context = context,
                    vehicle = vehicle,
                    summary = uiState.activeVehicleSummary,
                    logs = uiState.activeVehicleLogs,
                    stationsById = uiState.stationsById,
                    settings = uiState.unitSettings,
                  )
                }
                val uri = FileProvider.getUriForFile(
                  context,
                  "${context.packageName}.fileprovider",
                  pdfFile,
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                  type = "application/pdf"
                  putExtra(Intent.EXTRA_STREAM, uri)
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Mileo PDF Report"))
              }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to generate PDF report."
                exportStatusMessage = true to msg
                onShowMessage(msg)
              }
            }
          },
          onJsonBackupClick = {
            scope.launch {
              exportStatusMessage = null
              runCatching {
                val json = withContext(Dispatchers.IO) {
                  MileoApplication.container(context).repository.exportJsonBackup()
                }
                val file = withContext(Dispatchers.IO) {
                  File(context.cacheDir, "mileo_backup.json").apply { writeText(json) }
                }
                val uri = FileProvider.getUriForFile(
                  context,
                  "${context.packageName}.fileprovider",
                  file,
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                  type = "application/json"
                  putExtra(Intent.EXTRA_STREAM, uri)
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Mileo JSON Backup"))
              }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to export JSON backup."
                exportStatusMessage = true to msg
                onShowMessage(msg)
              }
            }
          },
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }
    }
  }
}

@Composable
private fun PeakVsDropComparisonRow(
  peak: MileageSeriesPoint?,
  drop: MileageSeriesPoint?,
  averageMileage: Double,
  fuelType: FuelType,
  efficiencyUnit: EfficiencyUnit,
  stationsById: Map<Long, com.mileo.app.data.local.entity.FuelStationEntity>,
  logsById: Map<Long, com.mileo.app.data.local.entity.FuelLogEntity>,
  modifier: Modifier = Modifier,
) {
  val isLowerBetter = efficiencyUnit == EfficiencyUnit.L_PER_100KM &&
    fuelType.minDensityKgM3 != null
  val fallbackStopName = if (fuelType == FuelType.EV) "Charge Session" else "Fuel Stop"

  fun computeDeltaPercent(pointMileageKmPerL: Double): Double {
    if (averageMileage <= 0.0 || pointMileageKmPerL <= 0.0) return 0.0
    return if (isLowerBetter) {
      val avgL100 = 100.0 / averageMileage
      val pointL100 = 100.0 / pointMileageKmPerL
      ((pointL100 - avgL100) / avgL100) * 100.0
    } else {
      ((pointMileageKmPerL - averageMileage) / averageMileage) * 100.0
    }
  }

  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (peak != null) {
      val stationName = peak.stationId?.let { stationsById[it]?.name }
        ?: logsById[peak.logId]?.stationNameOverride
        ?: fallbackStopName
      PeakDropBentoCard(
        isPeak = true,
        isLowerBetter = isLowerBetter,
        mileage = peak.mileageKmPerL,
        deltaPercent = computeDeltaPercent(peak.mileageKmPerL),
        fuelType = fuelType,
        efficiencyUnit = efficiencyUnit,
        stationName = stationName,
        densityKgM3 = peak.densityKgM3,
        dateLabel = formatDateShort(peak.timestampEpochMs),
        modifier = Modifier.weight(1f),
      )
    }
    if (drop != null) {
      val stationName = drop.stationId?.let { stationsById[it]?.name }
        ?: logsById[drop.logId]?.stationNameOverride
        ?: fallbackStopName
      PeakDropBentoCard(
        isPeak = false,
        isLowerBetter = isLowerBetter,
        mileage = drop.mileageKmPerL,
        deltaPercent = computeDeltaPercent(drop.mileageKmPerL),
        fuelType = fuelType,
        efficiencyUnit = efficiencyUnit,
        stationName = stationName,
        densityKgM3 = drop.densityKgM3,
        dateLabel = formatDateShort(drop.timestampEpochMs),
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun PeakDropBentoCard(
  isPeak: Boolean,
  isLowerBetter: Boolean,
  mileage: Double,
  deltaPercent: Double,
  fuelType: FuelType,
  efficiencyUnit: EfficiencyUnit,
  stationName: String,
  densityKgM3: Double?,
  dateLabel: String,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val accentColor = if (isPeak) MileoColors.EmeraldGreen else MileoColors.AlertRed
  val softBg = if (isPeak) palette.emeraldSoftBg else palette.alertRedSoftBg
  val badgeTitle = when {
    isPeak && isLowerBetter -> "BEST"
    isPeak -> "HIGHEST PEAK"
    isLowerBetter -> "WORST"
    else -> "LOWEST DROP"
  }
  val trendIcon = when {
    isLowerBetter && isPeak -> Icons.AutoMirrored.Rounded.TrendingDown
    isLowerBetter && !isPeak -> Icons.AutoMirrored.Rounded.TrendingUp
    isPeak -> Icons.AutoMirrored.Rounded.TrendingUp
    else -> Icons.AutoMirrored.Rounded.TrendingDown
  }
  val (formattedMileage, unitLabel) = UnitFormatter.formatEfficiency(
    kmPerUnit = mileage,
    fuelType = fuelType,
    unit = efficiencyUnit,
  )

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(18.dp),
    color = palette.surface,
    border = BorderStroke(1.25.dp, accentColor.copy(alpha = 0.4f)),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(softBg),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = trendIcon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(14.dp),
          )
        }
        Text(
          text = badgeTitle,
          style = MaterialTheme.typography.labelSmall,
          color = accentColor,
        )
      }

      Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = formattedMileage,
          style = MileoNumericStyles.BentoMetric.copy(fontSize = 24.sp),
          color = palette.inkPrimary,
        )
        Text(
          text = unitLabel,
          style = MaterialTheme.typography.labelMedium,
          color = palette.inkMuted,
          modifier = Modifier.padding(bottom = 3.dp),
        )
      }

      Surface(
        shape = RoundedCornerShape(6.dp),
        color = softBg,
      ) {
        val sign = if (deltaPercent >= 0) "+" else "-"
        Text(
          text = "$sign${formatDecimal(abs(deltaPercent), 1)}% vs avg",
          style = MileoNumericStyles.BadgeNumber,
          color = accentColor,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        )
      }

      Text(
        text = stationName,
        style = MaterialTheme.typography.labelLarge,
        color = palette.inkPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      Text(
        text = buildString {
          append(dateLabel)
          if (densityKgM3 != null) {
            append(" · ${formatDecimal(densityKgM3, 1)} kg/m³")
          }
        },
        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
        color = palette.inkMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun PriceAlertsStrip(
  minPrice: Double,
  minStation: String,
  maxPrice: Double,
  maxStation: String,
  currency: CurrencyOption,
  fuelUnit: String,
) {
  val palette = MileoTheme.palette
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      modifier = Modifier.weight(1f),
      shape = RoundedCornerShape(14.dp),
      color = palette.emeraldSoftBg,
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = "CHEAPEST RATE",
          style = MaterialTheme.typography.labelSmall,
          color = MileoColors.EmeraldGreen,
        )
        Text(
          text = "${UnitFormatter.formatCurrency(minPrice, currency, 2)}/$fuelUnit",
          style = MileoNumericStyles.RowAmount,
          color = MileoColors.EmeraldGreen,
        )
        Text(
          text = minStation,
          style = MaterialTheme.typography.bodySmall,
          color = palette.inkSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Surface(
      modifier = Modifier.weight(1f),
      shape = RoundedCornerShape(14.dp),
      color = palette.alertRedSoftBg,
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = "PEAK RATE",
          style = MaterialTheme.typography.labelSmall,
          color = MileoColors.AlertRed,
        )
        Text(
          text = "${UnitFormatter.formatCurrency(maxPrice, currency, 2)}/$fuelUnit",
          style = MileoNumericStyles.RowAmount,
          color = MileoColors.AlertRed,
        )
        Text(
          text = maxStation,
          style = MaterialTheme.typography.bodySmall,
          color = palette.inkSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun TripCostEstimatorCard(
  distanceText: String,
  onDistanceChanged: (String) -> Unit,
  onPresetSelect: (String) -> Unit,
  avgMileageKmPerL: Double,
  latestPricePerLiter: Double,
  fuelType: FuelType,
  unitSettings: UserUnitSettings,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val distanceUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
  val enteredDistance = distanceText.toDoubleOrNull() ?: 0.0
  val distanceKm = remember(enteredDistance, unitSettings.efficiencyUnit) {
    if (unitSettings.efficiencyUnit.isImperialDistance) {
      enteredDistance / 0.621371
    } else {
      enteredDistance
    }
  }
  val estimate = remember(distanceKm, avgMileageKmPerL, latestPricePerLiter) {
    MileageEngine.estimateTripCost(
      distanceKm = distanceKm,
      mileageKmPerL = avgMileageKmPerL,
      pricePerLiterInr = latestPricePerLiter,
    )
  }
  val (avgEffStr, effUnitStr) = UnitFormatter.formatEfficiency(
    kmPerUnit = avgMileageKmPerL,
    fuelType = fuelType,
    unit = unitSettings.efficiencyUnit,
  )
  val convertedRate = UnitFormatter.convertRatePerUnit(latestPricePerLiter, fuelType, unitSettings.efficiencyUnit)
  val tripVolUnit = UnitFormatter.volumeUnitLabel(fuelType, unitSettings.efficiencyUnit)
  val neededConverted = UnitFormatter.convertVolume(estimate.litersNeeded, fuelType, unitSettings.efficiencyUnit)
  val rateLabel = UnitFormatter.formatCurrency(convertedRate, unitSettings.currency, 2)

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.orangeSoftBg),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Calculate,
            contentDescription = null,
            tint = palette.brandOrange,
            modifier = Modifier.size(20.dp),
          )
        }
        Column {
          Text(
            text = "Trip Cost Estimator",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = palette.inkPrimary,
          )
          Text(
            text = if (avgMileageKmPerL > 0.0) {
              "Using $avgEffStr $effUnitStr all-time avg @ $rateLabel/$tripVolUnit"
            } else {
              "Log 2 ${if (fuelType == FuelType.EV) "charging sessions" else "fill-ups"} to compute average efficiency"
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = palette.inkMuted,
          )
        }
      }

      OutlinedTextField(
        value = distanceText,
        onValueChange = onDistanceChanged,
        label = { Text("Planned Trip Distance ($distanceUnit)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf("50", "150", "300", "500").forEach { preset ->
          val active = distanceText == preset
          Surface(
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 40.dp)
              .clip(RoundedCornerShape(50))
              .clickable { onPresetSelect(preset) },
            shape = RoundedCornerShape(50),
            color = if (active) palette.orangeSoftBg else palette.canvas,
            border = BorderStroke(1.dp, if (active) palette.brandOrange else palette.hairline),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp, horizontal = 6.dp),
            ) {
              Text(
                text = "$preset $distanceUnit",
                style = MaterialTheme.typography.labelMedium,
                color = if (active) palette.brandOrange else palette.inkSecondary,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
          color = palette.canvas,
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = when (fuelType) {
                FuelType.EV -> "ENERGY NEEDED"
                FuelType.CNG -> "CNG NEEDED"
                else -> "FUEL NEEDED"
              },
              style = MaterialTheme.typography.labelSmall,
              color = palette.inkMuted,
            )
            Text(
              text = if (neededConverted > 0.0) {
                "${formatDecimal(neededConverted, 2)} $tripVolUnit"
              } else {
                "--"
              },
              style = MileoNumericStyles.BentoMetric,
              color = palette.inkPrimary,
            )
          }
        }

        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
          color = palette.orangeSoftBg,
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = "ESTIMATED COST",
              style = MaterialTheme.typography.labelSmall,
              color = palette.brandOrange,
            )
            val costDecimals = if (estimate.estimatedCostInr in 0.01..99.99) 2 else 0
            Text(
              text = if (estimate.estimatedCostInr > 0.0) {
                UnitFormatter.formatCurrency(estimate.estimatedCostInr, unitSettings.currency, costDecimals)
              } else {
                "${unitSettings.currency.symbol.trim()}--"
              },
              style = MileoNumericStyles.BentoMetric,
              color = palette.brandOrange,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ExportCsvReportCard(
  activeVehicleName: String?,
  logCount: Int,
  expenseCount: Int,
  statusMessage: Pair<Boolean, String>?,
  onExportClick: () -> Unit,
  onDownloadPdfClick: () -> Unit,
  onJsonBackupClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Export & Backup",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = palette.inkPrimary,
      )
      Text(
        text = "CSV & JSON Backup include all vehicles ($logCount logs, $expenseCount expenses). PDF Report covers ${activeVehicleName ?: "the active vehicle"}.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.inkMuted,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onExportClick,
          modifier = Modifier
            .weight(1f)
            .height(48.dp),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.brandOrange,
            contentColor = Color.White,
          ),
        ) {
          Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Export CSV",
            style = MaterialTheme.typography.labelLarge,
          )
        }
        OutlinedButton(
          onClick = onDownloadPdfClick,
          modifier = Modifier
            .weight(1f)
            .height(48.dp),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text(
            text = "Download PDF",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
      Spacer(modifier = Modifier.height(2.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
      ) {
        OutlinedButton(
          onClick = onJsonBackupClick,
          modifier = Modifier
            .weight(1f)
            .height(48.dp),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.FileDownload,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "JSON Backup",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
      statusMessage?.let { (isError, msg) ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (isError) palette.alertRedSoftBg else palette.emeraldSoftBg,
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) palette.alertRed else palette.emerald,
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }
    }
  }
}
