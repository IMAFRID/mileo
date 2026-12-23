package com.mileo.app.ui.logs

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mileo.app.MileoApplication
import com.mileo.app.data.local.entity.FuelLogEntity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import com.mileo.app.data.model.AppThemeMode
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.ui.components.FuelLogTimelineRow
import com.mileo.app.ui.components.SwiggyFilterPillRow
import com.mileo.app.ui.components.formatDateShort
import com.mileo.app.ui.home.FillUpDetailBottomSheet
import com.mileo.app.ui.state.MileoMainViewModel
import com.mileo.app.ui.theme.MileoTheme

private fun allLogsFilterOptions(fuelType: FuelType): List<String> =
  if (fuelType == FuelType.EV) {
    listOf("All Sessions", "Full Charge", "Top-Up", "Peak & Drop")
  } else {
    listOf("All Fills", "Full Tank", "Partial", "Peak & Drop")
  }

/** Full-screen searchable & filterable log history for a single vehicle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllLogsScreen(
  vehicleId: Long,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val container = remember(context) { MileoApplication.container(context) }
  val viewModel: MileoMainViewModel = viewModel(
    factory = MileoMainViewModel.factory(container.repository, container.preferencesStore),
  )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val vehicle = uiState.vehiclesById[vehicleId]
  val fuelType = vehicle?.fuelType ?: FuelType.PETROL
  val filterOptions = remember(fuelType) { allLogsFilterOptions(fuelType) }
  val summary = uiState.vehicleSummariesById[vehicleId]
  val seriesByLogId = remember(summary) {
    summary?.series?.associateBy { it.logId }.orEmpty()
  }
  val peakLogId = summary?.highestPeak?.logId
  val dropLogId = summary?.lowestDrop?.logId

  val vehicleLogs = remember(uiState.allFuelLogs, vehicleId) {
    uiState.allFuelLogs
      .filter { it.vehicleId == vehicleId }
      .sortedWith(
        compareByDescending<FuelLogEntity> { it.timestampEpochMs }
          .thenByDescending { it.odometerKm }
          .thenByDescending { it.id },
      )
  }

  var searchQuery by remember { mutableStateOf("") }
  var selectedFilterIndex by remember { mutableIntStateOf(0) }
  var selectedLogForDetail by remember { mutableStateOf<FuelLogEntity?>(null) }

  val filteredLogs = remember(vehicleLogs, searchQuery, selectedFilterIndex, uiState.stationsById, fuelType, peakLogId, dropLogId) {
    val query = searchQuery.trim().lowercase()
    vehicleLogs.filter { log ->
      val matchesFilter = when (selectedFilterIndex) {
        1 -> log.fillType == FillType.FULL_TANK
        2 -> log.fillType == FillType.PARTIAL
        3 -> log.id == peakLogId || log.id == dropLogId
        else -> true
      }
      if (!matchesFilter) return@filter false
      if (query.isEmpty()) return@filter true

      val station = log.stationId?.let { uiState.stationsById[it] }
      val stationName = station?.name
        ?: log.stationNameOverride
        ?: if (fuelType == FuelType.EV) "Charge Session" else "Fuel Stop"
      val dateText = formatDateShort(log.timestampEpochMs)
      stationName.lowercase().contains(query) ||
        station?.brand?.lowercase()?.contains(query) == true ||
        station?.area?.lowercase()?.contains(query) == true ||
        log.notes.lowercase().contains(query) ||
        log.odometerKm.toInt().toString().contains(query) ||
        dateText.lowercase().contains(query)
    }
  }

  val isDarkTheme = when (uiState.unitSettings.themeMode) {
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
  }

  MileoTheme(darkTheme = isDarkTheme, fuelType = fuelType) {
    val palette = MileoTheme.palette
    Scaffold(
      modifier = modifier.fillMaxSize(),
      containerColor = palette.canvas,
      topBar = {
        TopAppBar(
          title = {
            Column {
              Text(
                text = vehicle?.name ?: "All Logs",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "${filteredLogs.size} of ${vehicleLogs.size} logs",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary,
              )
            }
          },
          navigationIcon = {
            IconButton(onClick = onBack) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
              )
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = palette.surface,
            titleContentColor = palette.inkPrimary,
          ),
        )
      },
    ) { innerPadding ->
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = {
            Text(
              if (fuelType == FuelType.EV) {
                "Search charger, date, or notes…"
              } else {
                "Search station, date, or notes…"
              },
            )
          },
          leadingIcon = {
            Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
          },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(imageVector = Icons.Rounded.Close, contentDescription = "Clear search")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        )

        SwiggyFilterPillRow(
          options = filterOptions,
          selectedIndex = selectedFilterIndex,
          onSelect = { selectedFilterIndex = it },
          modifier = Modifier.padding(bottom = 8.dp),
        )

        if (filteredLogs.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(32.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "No matching logs found.",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.inkSecondary,
            )
          }
        } else {
          val navBottomPad = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
              start = 16.dp,
              end = 16.dp,
              top = 8.dp,
              bottom = navBottomPad + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(
              items = filteredLogs,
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
              )
            }
          }
        }
      }
    }

    selectedLogForDetail?.let { log ->
      val station = log.stationId?.let { uiState.stationsById[it] }
      val computedMileage = seriesByLogId[log.id]?.mileageKmPerL ?: log.calculatedMileageKmPerL
      FillUpDetailBottomSheet(
        log = log,
        station = station,
        computedMileage = computedMileage,
        vehicleFuelType = fuelType,
        unitSettings = uiState.unitSettings,
        isPeak = log.id == peakLogId,
        isDrop = log.id == dropLogId,
        onDismiss = { selectedLogForDetail = null },
        onDelete = {
          viewModel.deleteFuelLog(log.id)
          selectedLogForDetail = null
        },
      )
    }
  }
}
