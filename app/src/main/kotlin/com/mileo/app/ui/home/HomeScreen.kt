package com.mileo.app.ui.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.DensityGrade
import com.mileo.app.data.model.EfficiencyUnit
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.data.model.UserUnitSettings
import com.mileo.app.data.model.VehicleType
import java.util.Locale
import com.mileo.app.data.remote.LiveWeatherInfo
import com.mileo.app.data.remote.WeatherService
import com.mileo.app.domain.engine.MileageEngine
import com.mileo.app.domain.engine.RatedFuelStation
import com.mileo.app.ui.components.BentoHeroMileageCard
import com.mileo.app.ui.components.DensityBisGauge
import com.mileo.app.ui.components.FuelLogTimelineRow
import com.mileo.app.ui.components.SwiggyFilterPillRow
import com.mileo.app.ui.components.SwiggyStationCard
import com.mileo.app.ui.components.VehicleEditorBottomSheet
import com.mileo.app.ui.components.VehicleHeaderBar
import com.mileo.app.ui.components.VehicleSwitcherBottomSheet
import com.mileo.app.ui.components.formatDateShort
import com.mileo.app.ui.components.formatDateTimeMedium
import com.mileo.app.ui.components.formatDecimal
import com.mileo.app.ui.components.formatGroupedNumber
import com.mileo.app.ui.components.formatYearMonthShort
import com.mileo.app.ui.state.MileoUiState
import com.mileo.app.ui.theme.MileoColors
import com.mileo.app.ui.theme.MileoNumericStyles
import com.mileo.app.ui.theme.MileoTheme
import java.net.URL
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private fun timelineFilterOptions(fuelType: FuelType): List<String> =
  if (fuelType == FuelType.EV) {
    listOf("All", "Full Charge", "Top-Up", "Peak & Drop")
  } else {
    listOf("All", "Full", "Partial", "Peak & Drop")
  }

/**
 * Swiggy-inspired Home Dashboard displaying active vehicle summary, quick insights,
 * top-rated fuel pumps carousel, and interactive fill-up timeline.
 */
@Composable
fun HomeScreen(
  uiState: MileoUiState,
  bottomContentPadding: Dp,
  onSelectVehicle: (Long) -> Unit,
  onAddVehicle: (
    name: String,
    registrationNumber: String,
    vehicleType: VehicleType,
    fuelType: FuelType,
    tankCapacityLiters: Double,
    currentOdometerKm: Double,
    isDefault: Boolean,
  ) -> Unit,
  onScanFuelClick: () -> Unit,
  onViewChartsClick: () -> Unit = {},
  onSeeAllPumpsClick: () -> Unit,
  onOpenPumpClick: (Long) -> Unit,
  onRemindersClick: () -> Unit,
  onDeleteFuelLog: (Long) -> Unit,
  onViewAllLogs: () -> Unit = {},
  isDarkTheme: Boolean = false,
  onToggleTheme: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val context = LocalContext.current
  var showVehicleSwitcher by remember { mutableStateOf(false) }
  var showAddVehicleSheet by remember { mutableStateOf(false) }
  var showWeatherAdvisory by remember { mutableStateOf(false) }
  var liveWeather by remember { mutableStateOf<LiveWeatherInfo?>(null) }
  var selectedLogForDetail by remember { mutableStateOf<FuelLogEntity?>(null) }
  var selectedFilterIndex by rememberSaveable { mutableIntStateOf(0) }

  LaunchedEffect(Unit) {
    WeatherService.fetchCurrentWeather(context).onSuccess { liveWeather = it }
  }

  val activeVehicle = uiState.activeVehicle
  val fuelType = activeVehicle?.fuelType ?: FuelType.PETROL
  val filterOptions = remember(fuelType) { timelineFilterOptions(fuelType) }
  val availableMonths = remember(uiState.activeVehicleLogs) {
    MileageEngine.availableMonths(uiState.activeVehicleLogs).sorted()
  }
  var selectedMonthKey by rememberSaveable(activeVehicle?.id) { mutableStateOf<String?>(null) }
  var userSelectedAll by rememberSaveable(activeVehicle?.id) { mutableStateOf(false) }
  val selectedMonth: YearMonth? = remember(availableMonths, selectedMonthKey, userSelectedAll) {
    if (userSelectedAll) {
      null
    } else {
      selectedMonthKey?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
        ?: availableMonths.lastOrNull()
    }
  }

  val monthLogs = remember(uiState.activeVehicleLogs, selectedMonth) {
    MileageEngine.filterByMonth(uiState.activeVehicleLogs, selectedMonth)
  }

  val monthLogIds = remember(monthLogs) { monthLogs.mapTo(HashSet()) { it.id } }
  val summary = remember(monthLogs, monthLogIds, selectedMonth, uiState.activeVehicleSummary) {
    val full = uiState.activeVehicleSummary
    if (selectedMonth == null) {
      full
    } else {
      val monthSeries = full.series.filter { it.logId in monthLogIds }
      val totalDist = monthSeries.sumOf { it.distanceDeltaKm }
      val totalLitersUsed = monthSeries.sumOf { it.litersUsed }
      val avgKmPerL = if (totalLitersUsed > 0.0) totalDist / totalLitersUsed else 0.0
      val monthSpend = monthLogs.sumOf { it.totalAmountInr.coerceAtLeast(0.0) }
      val costPerKm = if (totalDist > 0.0) monthSpend / totalDist else 0.0
      val peak = monthSeries.maxByOrNull { it.mileageKmPerL }
      val drop = if (monthSeries.size >= 2) {
        monthSeries.minByOrNull { it.mileageKmPerL }?.takeIf { it.mileageKmPerL < (peak?.mileageKmPerL ?: 0.0) }
      } else {
        null
      }
      full.copy(
        averageMileageKmPerL = avgKmPerL,
        latestMileageKmPerL = monthSeries.lastOrNull()?.mileageKmPerL,
        highestPeak = peak,
        lowestDrop = drop,
        totalDistanceKm = totalDist,
        totalFuelSpendInr = monthSpend,
        totalLiters = monthLogs.sumOf { it.liters.coerceAtLeast(0.0) },
        avgCostPerKmInr = costPerKm,
        latestPricePerLiterInr = monthLogs.maxByOrNull { it.timestampEpochMs }?.pricePerLiterInr,
        thisMonthSpendInr = monthSpend,
        series = monthSeries,
      )
    }
  }
  val seriesByLogId = remember(summary.series) {
    summary.series.associateBy { it.logId }
  }
  val peakLogId = summary.highestPeak?.logId
  val dropLogId = summary.lowestDrop?.logId

  val filteredLogs = remember(monthLogs, selectedFilterIndex, peakLogId, dropLogId) {
    when (selectedFilterIndex) {
      1 -> monthLogs.filter { it.fillType == FillType.FULL_TANK }
      2 -> monthLogs.filter { it.fillType == FillType.PARTIAL }
      3 -> monthLogs.filter { it.id == peakLogId || it.id == dropLogId }
      else -> monthLogs
    }
  }

  val pendingRemindersCount = remember(uiState.activeVehicleReminders) {
    uiState.activeVehicleReminders.count { !it.isCompleted }
  }

  val matchingRatedStations = remember(uiState.ratedStations, uiState.allFuelLogs, uiState.vehiclesById, fuelType) {
    val evRegex = Regex("\\b(ev|ather|tata power|zeon|statiq|pulse|grid)\\b")
    val cngRegex = Regex("\\b(cng|igl|mgl|gail|adani)\\b")
    val matched = uiState.ratedStations.filter { rated ->
      val logFuelTypes = uiState.allFuelLogs
        .asSequence()
        .filter { it.stationId == rated.station.id }
        .mapNotNull { uiState.vehiclesById[it.vehicleId]?.fuelType }
        .toSet()
      val hay = "${rated.station.name} ${rated.station.brand}".lowercase()
      val looksEv = evRegex.containsMatchIn(hay)
      val looksCng = cngRegex.containsMatchIn(hay)
      when (fuelType) {
        FuelType.EV -> FuelType.EV in logFuelTypes || looksEv
        FuelType.CNG -> FuelType.CNG in logFuelTypes || looksCng
        else -> !looksEv && !looksCng && (
          logFuelTypes.isEmpty() || logFuelTypes.any { it != FuelType.EV && it != FuelType.CNG }
        )
      }
    }
    matched.ifEmpty { uiState.ratedStations }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(palette.canvas),
  ) {
    val weatherIcon = remember(liveWeather) {
      val code = liveWeather?.weatherCode ?: 0
      when {
        code >= 95 -> Icons.Rounded.Thunderstorm
        code >= 51 -> Icons.Rounded.WaterDrop
        code >= 2 -> Icons.Rounded.Cloud
        else -> Icons.Rounded.WbSunny
      }
    }
    val weatherPillLabel = liveWeather?.let { "${formatDecimal(it.temperatureC, 0)}°C" } ?: "Weather"

    VehicleHeaderBar(
      vehicleName = activeVehicle?.name ?: "Add Your Vehicle",
      regNumber = activeVehicle?.registrationNumber ?: "Tap to setup",
      vehicleTypeLabel = activeVehicle?.vehicleType?.label ?: "Vehicle",
      fuelTypeLabel = activeVehicle?.fuelType?.label ?: "Petrol",
      onSwitchVehicleClick = {
        if (uiState.vehicles.isEmpty()) {
          showAddVehicleSheet = true
        } else {
          showVehicleSwitcher = true
        }
      },
      onAddFuelClick = { showWeatherAdvisory = true },
      rightPillLabel = weatherPillLabel,
      rightPillIcon = weatherIcon,
      rightPillSoftStyle = true,
      isDarkTheme = isDarkTheme,
      onToggleThemeClick = onToggleTheme,
    )

    if (activeVehicle == null && !uiState.isLoading) {
      EmptyGarageHomeState(
        onAddVehicleClick = { showAddVehicleSheet = true },
        modifier = Modifier
          .fillMaxSize()
          .padding(bottom = bottomContentPadding),
      )
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
          top = 16.dp,
          bottom = bottomContentPadding + 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Month-to-Month Selector (matching localhost)
        if (availableMonths.isNotEmpty()) {
          item(key = "month_selector_and_weather") {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
              MonthSelectorBar(
                availableMonths = availableMonths,
                selectedMonth = selectedMonth,
                onSelectMonth = { month ->
                  if (month == null) {
                    userSelectedAll = true
                    selectedMonthKey = null
                  } else {
                    userSelectedAll = false
                    selectedMonthKey = month.toString()
                  }
                },
              )
            }
          }
        }

        // Hero Mileage Card
        item(key = "hero_card") {
          val unitSettings = uiState.unitSettings
          val (avgVal, unitLabel) = UnitFormatter.formatEfficiency(
            summary.averageMileageKmPerL,
            fuelType,
            unitSettings.efficiencyUnit,
          )
          val displayedCostPerDistance = if (unitSettings.efficiencyUnit.isImperialDistance) {
            summary.avgCostPerKmInr / 0.621371
          } else {
            summary.avgCostPerKmInr
          }
          val monthHeroSuffix = selectedMonth?.let {
            java.time.format.DateTimeFormatter.ofPattern("MMM yyyy", Locale.US).format(it).uppercase(Locale.US)
          } ?: "ALL TIME"
          BentoHeroMileageCard(
            heroTitle = when {
              fuelType == FuelType.EV -> "AVG EFFICIENCY • $monthHeroSuffix"
              unitSettings.efficiencyUnit == EfficiencyUnit.L_PER_100KM -> "AVG CONSUMPTION • $monthHeroSuffix"
              else -> "AVG MILEAGE • $monthHeroSuffix"
            },
            spendLabel = selectedMonth?.let {
              "${formatYearMonthShort(it).uppercase(Locale.US)} SPEND"
            } ?: "ALL-TIME SPEND",
            avgMileage = if (summary.averageMileageKmPerL > 0.0) avgVal else "--.-",
            mileageUnit = unitLabel,
            latestMileage = summary.latestMileageKmPerL?.let {
              val (v, u) = UnitFormatter.formatEfficiency(it, fuelType, unitSettings.efficiencyUnit)
              "$v $u"
            },
            peakMileage = summary.highestPeak?.let {
              UnitFormatter.formatEfficiency(it.mileageKmPerL, fuelType, unitSettings.efficiencyUnit).first
            },
            dropMileage = summary.lowestDrop?.let {
              UnitFormatter.formatEfficiency(it.mileageKmPerL, fuelType, unitSettings.efficiencyUnit).first
            },
            costPerKm = if (summary.avgCostPerKmInr > 0.0) {
              UnitFormatter.formatCurrency(displayedCostPerDistance, unitSettings.currency, 2)
            } else {
              "${unitSettings.currency.symbol}--"
            },
            costPerDistanceLabel = if (unitSettings.efficiencyUnit.isImperialDistance) "COST / MI" else "COST / KM",
            scanCtaLabel = "View Charts",
            scanCtaIcon = Icons.Rounded.Insights,
            totalSpendMonth = UnitFormatter.formatCurrency(summary.thisMonthSpendInr, unitSettings.currency, 0),
            onScanFuelClick = onViewChartsClick,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }

        // Quick Insights 3-Column Bento Grid (matching localhost)
        item(key = "quick_insights") {
          QuickInsightsBentoGrid(
            latestPricePerLiter = summary.latestPricePerLiterInr,
            currentOdometerKm = activeVehicle?.currentOdometerKm ?: 0.0,
            fillCount = monthLogs.size,
            fuelType = activeVehicle?.fuelType ?: FuelType.PETROL,
            unitSettings = uiState.unitSettings,
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }

        // Top-Rated Fuel Pumps / Charging Stations (filtered for active vehicle)
        if (matchingRatedStations.isNotEmpty()) {
          item(key = "top_pumps_header") {
            val (stationsTitle, stationsSubtitle) = when (fuelType) {
              FuelType.EV -> "Top EV Charging Hub" to "Ranked by reliability & realized efficiency"
              FuelType.CNG -> "Top CNG Station" to "Ranked by user rating & realized mileage"
              else -> "Top Rated Fuel Pump" to "Ranked by BIS purity & realized mileage"
            }
            SectionHeaderRow(
              title = stationsTitle,
              subtitle = stationsSubtitle,
              actionLabel = "See all",
              onActionClick = onSeeAllPumpsClick,
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }

          item(key = "top_pumps_featured") {
            val topStation = matchingRatedStations.first()
            CompactStationPreviewCard(
              rated = topStation,
              fuelType = fuelType,
              unitSettings = uiState.unitSettings,
              onClick = { onOpenPumpClick(topStation.station.id) },
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            )
          }
        }

        // Recent Fill-Ups Timeline Header + Filter Pills
        item(key = "timeline_header") {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val monthSuffix = selectedMonth?.let { " in ${formatYearMonthShort(it)}" } ?: ""
            SectionHeaderRow(
              title = if (fuelType == FuelType.EV) "Recent Charge Sessions" else "Recent Fill-Ups",
              subtitle = if (fuelType == FuelType.EV) {
                "${monthLogs.size} sessions$monthSuffix · ${activeVehicle?.name.orEmpty()}"
              } else {
                "${monthLogs.size} logs$monthSuffix · ${activeVehicle?.name.orEmpty()}"
              },
              actionLabel = "View All (${uiState.activeVehicleLogs.size}) →",
              onActionClick = onViewAllLogs,
              modifier = Modifier.padding(horizontal = 16.dp),
            )

            SwiggyFilterPillRow(
              options = filterOptions,
              selectedIndex = selectedFilterIndex,
              onSelect = { selectedFilterIndex = it },
            )
          }
        }

        if (filteredLogs.isEmpty()) {
          item(key = "empty_logs") {
            EmptyLogsTimelineCard(
              filterLabel = filterOptions[selectedFilterIndex],
              allFilterLabel = filterOptions.first(),
              fuelType = fuelType,
              onScanClick = onScanFuelClick,
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }
        } else {
          val recentLogs = filteredLogs.take(3)
          items(
            items = recentLogs,
            key = { it.id },
          ) { log ->
            val stationName = log.stationId?.let { uiState.stationsById[it]?.name }
              ?: log.stationNameOverride
              ?: if (fuelType == FuelType.EV) "Charge Session" else "Fuel Stop"
            val computedMileage = seriesByLogId[log.id]?.mileageKmPerL ?: log.calculatedMileageKmPerL
            FuelLogTimelineRow(
              dateLabel = formatDateShort(log.timestampEpochMs),
              stationName = stationName,
              amountInr = log.totalAmountInr,
              liters = log.liters,
              pricePerLiter = log.pricePerLiterInr,
              odometerKm = log.odometerKm,
              densityKgM3 = if (fuelType == FuelType.EV) null else log.densityKgM3,
              mileageKmPerL = computedMileage,
              isFullTank = log.fillType == FillType.FULL_TANK,
              isPeak = log.id == peakLogId,
              isDrop = log.id == dropLogId,
              onClick = { selectedLogForDetail = log },
              fuelType = fuelType,
              unitSettings = uiState.unitSettings,
              modifier = Modifier.padding(horizontal = 16.dp),
            )
          }

          item(key = "view_all_logs_button") {
            androidx.compose.material3.OutlinedButton(
              onClick = onViewAllLogs,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(
                text = "View All Logs (${filteredLogs.size})",
                fontWeight = FontWeight.SemiBold,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }

  if (showWeatherAdvisory) {
    WeatherAdvisoryBottomSheet(
      fuelType = activeVehicle?.fuelType ?: FuelType.PETROL,
      vehicleType = activeVehicle?.vehicleType ?: VehicleType.CAR,
      onDismiss = { showWeatherAdvisory = false },
    )
  }

  if (showVehicleSwitcher) {
    VehicleSwitcherBottomSheet(
      vehicles = uiState.vehicles,
      activeVehicleId = activeVehicle?.id,
      onSelectVehicle = onSelectVehicle,
      onAddVehicleClick = { showAddVehicleSheet = true },
      onDismiss = { showVehicleSwitcher = false },
      unitSettings = uiState.unitSettings,
    )
  }

  if (showAddVehicleSheet) {
    VehicleEditorBottomSheet(
      onSave = onAddVehicle,
      onDismiss = { showAddVehicleSheet = false },
    )
  }

  selectedLogForDetail?.let { detailLog ->
    val station = detailLog.stationId?.let { uiState.stationsById[it] }
    val point = seriesByLogId[detailLog.id]
    FillUpDetailBottomSheet(
      log = detailLog,
      station = station,
      vehicleFuelType = activeVehicle?.fuelType ?: FuelType.PETROL,
      unitSettings = uiState.unitSettings,
      computedMileage = point?.mileageKmPerL ?: detailLog.calculatedMileageKmPerL,
      isPeak = detailLog.id == peakLogId,
      isDrop = detailLog.id == dropLogId,
      onDelete = {
        onDeleteFuelLog(detailLog.id)
        selectedLogForDetail = null
      },
      onDismiss = { selectedLogForDetail = null },
    )
  }
}

@Composable
private fun QuickInsightsBentoGrid(
  latestPricePerLiter: Double?,
  currentOdometerKm: Double,
  fillCount: Int,
  fuelType: FuelType,
  unitSettings: UserUnitSettings,
  modifier: Modifier = Modifier,
) {
  val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
  val priceUnit = UnitFormatter.volumeUnitLabel(fuelType, unitSettings.efficiencyUnit)
  val priceDisplay = latestPricePerLiter?.let {
    val convertedRate = UnitFormatter.convertRatePerUnit(it, fuelType, unitSettings.efficiencyUnit)
    "${UnitFormatter.formatCurrency(convertedRate, unitSettings.currency, 1)}/$priceUnit"
  } ?: "${unitSettings.currency.symbol}--"
  val odoDisplay = "${formatGroupedNumber(UnitFormatter.formatDistance(currentOdometerKm, unitSettings.efficiencyUnit))} $distUnit"
  val countLabel = if (fuelType == FuelType.EV) "CHARGES" else "FILL-UPS"
  val countDisplay = if (fillCount == 1) "1 log" else "$fillCount logs"

  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    CompactBentoTile(
      label = "ODOMETER",
      value = odoDisplay,
      modifier = Modifier.weight(1f),
    )
    CompactBentoTile(
      label = "LAST RATE",
      value = priceDisplay,
      modifier = Modifier.weight(1f),
    )
    CompactBentoTile(
      label = countLabel,
      value = countDisplay,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun CompactBentoTile(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
        color = palette.inkMuted,
        maxLines = 1,
      )
      Text(
        text = value,
        style = MileoNumericStyles.RowAmount.copy(fontSize = 14.sp),
        color = palette.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CompactStationPreviewCard(
  rated: RatedFuelStation,
  fuelType: FuelType,
  unitSettings: UserUnitSettings,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val avgMileageLabel = rated.avgDeliveredMileageKmPerL?.let { avg ->
    val (effVal, effUnit) = UnitFormatter.formatEfficiency(
      kmPerUnit = avg,
      fuelType = fuelType,
      unit = unitSettings.efficiencyUnit,
    )
    "$effVal $effUnit"
  }
  val lastPriceLabel = rated.station.lastPricePerLiter?.let { price ->
    "${UnitFormatter.formatCurrency(price, unitSettings.currency, 1)}/${fuelType.unit}"
  }
  SwiggyStationCard(
    name = rated.station.name,
    brand = rated.station.brand,
    area = rated.station.area,
    ratingScore = rated.compositeScore,
    densityKgM3 = rated.avgDensityKgM3,
    densityGradeLabel = rated.densityGrade.label,
    isPureDensity = rated.densityGrade == DensityGrade.PURE_OPTIMAL,
    isSuspectDensity = rated.densityGrade == DensityGrade.SUSPECT_LOW ||
      rated.densityGrade == DensityGrade.SUSPECT_HIGH,
    avgDeliveredMileage = rated.avgDeliveredMileageKmPerL,
    lastPricePerLiter = rated.station.lastPricePerLiter,
    visitCount = rated.visitCount,
    badgeText = rated.badgeText,
    avgMileageLabel = avgMileageLabel,
    lastPriceLabel = lastPriceLabel,
    fuelType = fuelType,
    unitSettings = unitSettings,
    onClick = onClick,
    modifier = modifier,
  )
}

@Composable
private fun SectionHeaderRow(
  title: String,
  subtitle: String,
  actionLabel: String,
  onActionClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
        color = palette.inkPrimary,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = palette.inkMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    TextButton(onClick = onActionClick) {
      Text(
        text = actionLabel,
        style = MaterialTheme.typography.labelLarge,
        color = palette.brandOrange,
      )
    }
  }
}

@Composable
private fun EmptyLogsTimelineCard(
  filterLabel: String,
  allFilterLabel: String,
  fuelType: FuelType,
  onScanClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(palette.orangeSoftBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.QrCodeScanner,
          contentDescription = null,
          tint = palette.brandOrange,
          modifier = Modifier.size(24.dp),
        )
      }
      Text(
        text = when {
          filterLabel == allFilterLabel && fuelType == FuelType.EV -> "No charge sessions logged yet"
          filterLabel == allFilterLabel -> "No fill-ups logged yet"
          fuelType == FuelType.EV -> "No $filterLabel sessions"
          else -> "No $filterLabel fills"
        },
        style = MaterialTheme.typography.titleMedium,
        color = palette.inkPrimary,
      )
      Text(
        text = when (fuelType) {
          FuelType.EV -> "Scan your EV charger & odometer to calculate real efficiency and charging spend."
          FuelType.CNG -> "Scan your CNG dispenser & odometer to calculate real mileage and track station ratings."
          else -> "Scan your fuel dispenser & odometer to calculate real mileage and pump purity."
        },
        style = MaterialTheme.typography.bodySmall,
        color = palette.inkMuted,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Button(
        onClick = onScanClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = palette.brandOrange,
          contentColor = Color.White,
        ),
      ) {
        Text(if (fuelType == FuelType.EV) "Scan First Charge" else "Scan First Fill-Up")
      }
    }
  }
}

@Composable
private fun EmptyGarageHomeState(
  onAddVehicleClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Box(
    modifier = modifier.padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = palette.surface,
      border = BorderStroke(1.dp, palette.hairline),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(palette.orangeSoftBg),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.DirectionsCar,
            contentDescription = null,
            tint = palette.brandOrange,
            modifier = Modifier.size(32.dp),
          )
        }
        Text(
          text = "Welcome to Mileo",
          style = MaterialTheme.typography.headlineMedium,
          color = palette.inkPrimary,
        )
        Text(
          text = "Add your bike, scooter, car, EV, or CNG vehicle to track real-world efficiency, station ratings, and ownership costs.",
          style = MaterialTheme.typography.bodyMedium,
          color = palette.inkMuted,
        )
        Button(
          onClick = onAddVehicleClick,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.brandOrange,
            contentColor = Color.White,
          ),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Add First Vehicle")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FillUpDetailBottomSheet(
  log: FuelLogEntity,
  station: FuelStationEntity?,
  vehicleFuelType: FuelType,
  computedMileage: Double?,
  isPeak: Boolean,
  isDrop: Boolean,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
  unitSettings: UserUnitSettings = UserUnitSettings(),
) {
  val palette = MileoTheme.palette
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var confirmDelete by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.surface,
    contentColor = palette.inkPrimary,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = station?.name
              ?: log.stationNameOverride
              ?: if (vehicleFuelType == FuelType.EV) "Charging Station" else "Fuel Station",
            style = MaterialTheme.typography.headlineSmall,
            color = palette.inkPrimary,
          )
          Text(
            text = formatDateTimeMedium(log.timestampEpochMs),
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkMuted,
          )
        }
        Surface(
          shape = RoundedCornerShape(50),
          color = if (log.fillType == FillType.FULL_TANK) palette.orangeSoftBg else palette.canvas,
        ) {
          val fillPillText = when {
            vehicleFuelType == FuelType.EV && log.fillType == FillType.FULL_TANK -> "Full Charge"
            vehicleFuelType == FuelType.EV -> "Top-Up"
            else -> log.fillType.label
          }
          Text(
            text = fillPillText,
            style = MaterialTheme.typography.labelMedium,
            color = if (log.fillType == FillType.FULL_TANK) palette.brandOrange else palette.inkSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      // Summary metrics grid (2x2 + Odometer)
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.canvas,
      ) {
        val quantityLabel = when (vehicleFuelType) {
          FuelType.EV -> "ENERGY"
          FuelType.CNG -> "QUANTITY"
          else -> "VOLUME"
        }
        val volValue = UnitFormatter.convertVolume(log.liters, vehicleFuelType, unitSettings.efficiencyUnit)
        val volUnit = UnitFormatter.volumeUnitLabel(vehicleFuelType, unitSettings.efficiencyUnit)
        val rateValue = UnitFormatter.convertRatePerUnit(log.pricePerLiterInr, vehicleFuelType, unitSettings.efficiencyUnit)
        val distVal = UnitFormatter.formatDistance(log.odometerKm, unitSettings.efficiencyUnit)
        val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
        val formattedEfficiency = computedMileage?.let {
          val (v, u) = UnitFormatter.formatEfficiency(it, vehicleFuelType, unitSettings.efficiencyUnit)
          "$v $u"
        } ?: "--"

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            DetailMetricColumn(
              label = "AMOUNT",
              value = UnitFormatter.formatCurrency(log.totalAmountInr, unitSettings.currency, 2),
              modifier = Modifier.weight(1f),
            )
            DetailMetricColumn(
              label = quantityLabel,
              value = "${formatDecimal(volValue, 2)} $volUnit",
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            DetailMetricColumn(
              label = "RATE",
              value = "${UnitFormatter.formatCurrency(rateValue, unitSettings.currency, 2)}/$volUnit",
              modifier = Modifier.weight(1f),
            )
            DetailMetricColumn(
              label = if (vehicleFuelType == FuelType.EV) "EFFICIENCY" else "MILEAGE",
              value = formattedEfficiency,
              valueColor = when {
                isPeak -> MileoColors.EmeraldGreen
                isDrop -> MileoColors.AlertRed
                else -> palette.inkPrimary
              },
              modifier = Modifier.weight(1f),
            )
          }
          DetailMetricColumn(
            label = "ODOMETER",
            value = "${formatGroupedNumber(distVal)} $distUnit",
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      // Captured Photos (Dispenser & Odometer)
      if (!log.dispenserPhotoUri.isNullOrBlank() || !log.odometerPhotoUri.isNullOrBlank()) {
        Text(
          text = "Captured Scan Photos",
          style = MaterialTheme.typography.titleSmall,
          color = palette.inkPrimary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ScanPhotoCard(
            title = if (vehicleFuelType == FuelType.EV) "Charger / Bill" else "Dispenser / Bill",
            photoUri = log.dispenserPhotoUri,
            modifier = Modifier.weight(1f),
          )
          ScanPhotoCard(
            title = "Odometer",
            photoUri = log.odometerPhotoUri,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // BIS Density Gauge
      val minBis = vehicleFuelType.minDensityKgM3
      val maxBis = vehicleFuelType.maxDensityKgM3
      val optMin = vehicleFuelType.optimalMinKgM3
      val optMax = vehicleFuelType.optimalMaxKgM3
      if (minBis != null && maxBis != null && optMin != null && optMax != null) {
        DensityBisGauge(
          densityKgM3 = log.densityKgM3,
          minSpec = minBis,
          maxSpec = maxBis,
          optimalMin = optMin,
          optimalMax = optMax,
        )
      }

      if (log.ocrSummary.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = palette.canvas,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "OCR SUMMARY",
              style = MaterialTheme.typography.labelSmall,
              color = palette.inkMuted,
            )
            Text(
              text = log.ocrSummary,
              style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
              color = palette.inkPrimary,
            )
          }
        }
      }

      if (log.notes.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = palette.canvas,
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "NOTES",
              style = MaterialTheme.typography.labelSmall,
              color = palette.inkMuted,
            )
            Text(
              text = log.notes,
              style = MaterialTheme.typography.bodyMedium,
              color = palette.inkSecondary,
            )
          }
        }
      }

      HorizontalDivider(color = palette.hairline)

      if (confirmDelete) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = { confirmDelete = false },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
          ) {
            Text("Keep Log")
          }
          Button(
            onClick = onDelete,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = MileoColors.AlertRed,
              contentColor = Color.White,
            ),
          ) {
            Text("Confirm Delete")
          }
        }
      } else {
        OutlinedButton(
          onClick = { confirmDelete = true },
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, MileoColors.AlertRed.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = MileoColors.AlertRed),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (vehicleFuelType == FuelType.EV) "Delete Charge Session" else "Delete Fill-Up")
        }
      }
    }
  }
}

@Composable
private fun DetailMetricColumn(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  valueColor: Color = MileoTheme.palette.inkPrimary,
) {
  val palette = MileoTheme.palette
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
      color = palette.inkMuted,
    )
    Text(
      text = value,
      style = MileoNumericStyles.RowAmount.copy(fontSize = 14.sp),
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun ScanPhotoCard(
  title: String,
  photoUri: String?,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = palette.canvas,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column {
      if (!photoUri.isNullOrBlank()) {
        AsyncImage(
          model = photoUri,
          contentDescription = title,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)),
        )
      } else {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(110.dp),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.PhotoCamera,
            contentDescription = null,
            tint = palette.inkMuted,
            modifier = Modifier.size(26.dp),
          )
        }
      }
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = palette.inkSecondary,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      )
    }
  }
}

@Composable
private fun MonthSelectorBar(
  availableMonths: List<YearMonth>,
  selectedMonth: YearMonth?,
  onSelectMonth: (YearMonth?) -> Unit,
) {
  val palette = MileoTheme.palette
  val currentIndex = selectedMonth?.let { availableMonths.indexOf(it) } ?: -1
  val monthFormatter = remember { java.time.format.DateTimeFormatter.ofPattern("MMM yyyy", Locale.US) }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 6.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Surface(
        onClick = {
          if (currentIndex > 0) {
            onSelectMonth(availableMonths[currentIndex - 1])
          } else if (selectedMonth == null && availableMonths.isNotEmpty()) {
            onSelectMonth(availableMonths.last())
          }
        },
        enabled = currentIndex > 0 || (selectedMonth == null && availableMonths.isNotEmpty()),
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.ChevronLeft,
            contentDescription = "Previous month",
            tint = if (currentIndex > 0 || (selectedMonth == null && availableMonths.isNotEmpty())) {
              palette.inkPrimary
            } else {
              palette.inkMuted.copy(alpha = 0.4f)
            },
            modifier = Modifier.size(18.dp),
          )
        }
      }

      LazyRow(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(availableMonths, key = { it.toString() }) { month ->
          val isSelected = selectedMonth == month
          Surface(
            onClick = { onSelectMonth(month) },
            shape = RoundedCornerShape(999.dp),
            color = if (isSelected) palette.orangeSoftBg else Color.Transparent,
            modifier = Modifier.heightIn(min = 36.dp),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Text(
                text = monthFormatter.format(month),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) palette.brandOrange else palette.inkSecondary,
              )
            }
          }
        }

        item(key = "all_months") {
          val isAll = selectedMonth == null
          Surface(
            onClick = { onSelectMonth(null) },
            shape = RoundedCornerShape(999.dp),
            color = if (isAll) palette.orangeSoftBg else Color.Transparent,
            modifier = Modifier.heightIn(min = 36.dp),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
              Text(
                text = "All",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isAll) FontWeight.Bold else FontWeight.Medium,
                color = if (isAll) palette.brandOrange else palette.inkSecondary,
              )
            }
          }
        }
      }

      Surface(
        onClick = {
          if (currentIndex in 0 until availableMonths.lastIndex) {
            onSelectMonth(availableMonths[currentIndex + 1])
          }
        },
        enabled = currentIndex in 0 until availableMonths.lastIndex,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "Next month",
            tint = if (currentIndex in 0 until availableMonths.lastIndex) {
              palette.inkPrimary
            } else {
              palette.inkMuted.copy(alpha = 0.4f)
            },
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeatherAdvisoryBottomSheet(
  fuelType: FuelType,
  vehicleType: VehicleType,
  onDismiss: () -> Unit,
) {
  val palette = MileoTheme.palette
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var weatherSummary by remember { mutableStateOf("Fetching local weather...") }
  var temperatureC by remember { mutableStateOf<Double?>(null) }

  LaunchedEffect(Unit) {
    WeatherService.fetchCurrentWeather(context)
      .onSuccess { info ->
        temperatureC = info.temperatureC
        weatherSummary = "Live (${info.source}): ${formatDecimal(info.temperatureC, 1)}°C • ${info.conditionLabel} • Wind ${formatDecimal(info.windSpeedKmh, 0)} km/h"
      }
      .onFailure { err ->
        weatherSummary = "Offline mode (${err.localizedMessage ?: "network unavailable"}) • Using general tips"
      }
  }

  val tips = remember(fuelType, vehicleType, temperatureC) {
    buildList {
      when (fuelType) {
        FuelType.EV -> {
          add("Keep battery between 20%–80% for daily commutes; pre-condition cabin while plugged in.")
          add("Use regenerative braking in stop-and-go traffic to recover up to 15% range.")
        }
        FuelType.CNG -> {
          add("Check CNG cylinder pressure & spark plugs regularly for smooth idle and peak km/kg.")
          add("Avoid aggressive throttle on steep inclines; switch to petrol briefly if needed.")
        }
        FuelType.DIESEL -> {
          add("Allow 30 seconds of gentle warm-up before high RPMs to protect turbo & DPF.")
          add("Maintain steady highway speeds (65–80 km/h) for optimal diesel thermal efficiency.")
        }
        FuelType.PETROL, FuelType.POWER_PETROL -> {
          add("Check tire pressure weekly; under-inflated tires can drop mileage by 3–5%.")
          add("Avoid idling over 30 seconds at signals; smooth acceleration saves up to 12% fuel.")
        }
      }
      if (temperatureC != null && temperatureC!! >= 32.0) {
        add("High ambient heat (${formatDecimal(temperatureC!!, 1)}°C): park in shade to reduce A/C load & fuel evaporation.")
      } else if (vehicleType == VehicleType.BIKE || vehicleType == VehicleType.SCOOTER) {
        add("Two-wheeler tip: keep chain lubricated and avoid carrying excess pillion/luggage weight.")
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = palette.surface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = palette.orangeSoftBg,
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.WbSunny,
              contentDescription = null,
              tint = palette.brandOrange,
            )
          }
        }
        Column {
          Text(
            text = "Ride & Efficiency Advisory",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = palette.inkPrimary,
          )
          Text(
            text = weatherSummary,
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkSecondary,
          )
        }
      }

      HorizontalDivider(color = palette.hairline)

      tips.forEach { tip ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = palette.canvas,
          border = BorderStroke(1.dp, palette.hairline),
        ) {
          Text(
            text = "• $tip",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.inkPrimary,
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
          )
        }
      }

      Button(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = palette.brandOrange),
      ) {
        Text("Got it", fontWeight = FontWeight.SemiBold)
      }
    }
  }
}
