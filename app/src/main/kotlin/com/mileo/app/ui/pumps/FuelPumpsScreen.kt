package com.mileo.app.ui.pumps

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.DensityGrade
import com.mileo.app.data.model.EfficiencyUnit
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.data.model.UserUnitSettings
import com.mileo.app.data.remote.NearbyOsmStation
import com.mileo.app.data.remote.OverpassNearbyService
import com.mileo.app.domain.engine.RatedFuelStation
import com.mileo.app.ui.components.AddStationDialog
import com.mileo.app.ui.components.DensityBisGauge
import com.mileo.app.ui.components.SwiggyFilterPillRow
import com.mileo.app.ui.components.SwiggyStationCard
import com.mileo.app.ui.components.formatDateShort
import com.mileo.app.ui.components.formatDecimal
import com.mileo.app.ui.state.MileoUiState
import com.mileo.app.ui.theme.MileoColors
import com.mileo.app.ui.theme.MileoNumericStyles
import com.mileo.app.ui.theme.MileoTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private fun pumpFilterOptions(fuelType: FuelType): List<String> = when (fuelType) {
  FuelType.EV -> listOf("Top Rated", "Best Efficiency", "Most Visited", "Low Score")
  FuelType.CNG -> listOf("Top Rated", "Best Mileage", "Most Visited", "Low Score")
  FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL ->
    listOf("Top Rated", "Pure Density", "Best Mileage", "Suspect")
}

/**
 * Swiggy restaurant-list-style Fuel Pumps ranking screen with search, density/mileage filters,
 * interactive 1–5 star rating bottom sheet, and quick station creation.
 */
@Composable
fun FuelPumpsScreen(
  uiState: MileoUiState,
  bottomContentPadding: Dp,
  preselectedStationId: Long?,
  onClearPreselectedStation: () -> Unit,
  onUpsertStation: (FuelStationEntity) -> Unit,
  onUpdateStationRating: (stationId: Long, rating: Float) -> Unit,
  onShowMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val unitSettings = uiState.unitSettings
  val activeFuelType = uiState.activeVehicle?.fuelType ?: FuelType.PETROL
  val supportsDensity = activeFuelType.minDensityKgM3 != null
  val filterOptions = remember(activeFuelType) { pumpFilterOptions(activeFuelType) }
  val activeEfficiencyUnitLabel = UnitFormatter.formatEfficiency(
    kmPerUnit = 0.0,
    fuelType = activeFuelType,
    unit = unitSettings.efficiencyUnit,
  ).second

  var searchQuery by rememberSaveable { mutableStateOf("") }
  var selectedFilterIndex by rememberSaveable(activeFuelType) { mutableIntStateOf(0) }
  var selectedStationIdForSheet by remember { mutableStateOf<Long?>(null) }
  var showAddPumpDialog by remember { mutableStateOf(false) }

  var showNearbySection by rememberSaveable { mutableStateOf(false) }
  var isNearbyLoading by remember { mutableStateOf(false) }
  var nearbyStations by remember { mutableStateOf<List<NearbyOsmStation>>(emptyList()) }
  var nearbyError by remember { mutableStateOf<String?>(null) }
  var nearbyLocationLabel by remember { mutableStateOf<String?>(null) }
  var nearbyIsFallbackLocation by remember { mutableStateOf(false) }
  var manualPlaceQuery by rememberSaveable { mutableStateOf("") }
  var customLatLon by remember { mutableStateOf<Pair<Double, Double>?>(null) }
  var hasPromptedLocationPermission by rememberSaveable { mutableStateOf(false) }
  var addedOsmIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

  fun loadOsmStations(overrideCoords: Pair<Double, Double>? = customLatLon, overrideLabel: String? = null) {
    showNearbySection = true
    if (isNearbyLoading) return
    scope.launch {
      isNearbyLoading = true
      nearbyError = null
      val resolved = if (overrideCoords != null) {
        com.mileo.app.data.remote.ResolvedCoordinates(
          latitude = overrideCoords.first,
          longitude = overrideCoords.second,
          isDefaultFallback = false,
          sourceLabel = overrideLabel ?: "Custom Area",
        )
      } else {
        OverpassNearbyService.resolveDeviceCoordinatesDetailed(context)
      }
      nearbyLocationLabel = resolved.sourceLabel
      nearbyIsFallbackLocation = resolved.isDefaultFallback
      OverpassNearbyService.fetchNearbyStations(
        latitude = resolved.latitude,
        longitude = resolved.longitude,
        fuelType = activeFuelType,
      )
        .onSuccess { list ->
          nearbyStations = list
          isNearbyLoading = false
        }
        .onFailure { err ->
          nearbyError = err.localizedMessage ?: "Unable to load nearby stations from OpenStreetMap"
          isNearbyLoading = false
        }
    }
  }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { _ ->
    customLatLon = null
    loadOsmStations(overrideCoords = null)
  }

  fun fetchNearbyOsm(forceDeviceGps: Boolean = false) {
    showNearbySection = true
    if (forceDeviceGps) {
      customLatLon = null
    }
    if (!OverpassNearbyService.hasLocationPermission(context) && !hasPromptedLocationPermission && customLatLon == null) {
      hasPromptedLocationPermission = true
      locationPermissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        ),
      )
      return
    }
    loadOsmStations()
  }

  fun searchManualOsmPlace() {
    val q = manualPlaceQuery.trim()
    if (q.isBlank() || isNearbyLoading) return
    scope.launch {
      isNearbyLoading = true
      nearbyError = null
      OverpassNearbyService.geocodePlace(q)
        .onSuccess { resolved ->
          customLatLon = resolved.latitude to resolved.longitude
          isNearbyLoading = false
          loadOsmStations(
            overrideCoords = resolved.latitude to resolved.longitude,
            overrideLabel = resolved.sourceLabel,
          )
        }
        .onFailure { err ->
          nearbyError = err.localizedMessage ?: "Couldn't find \"$q\""
          isNearbyLoading = false
        }
    }
  }

  LaunchedEffect(preselectedStationId) {
    if (preselectedStationId != null) {
      selectedStationIdForSheet = preselectedStationId
      onClearPreselectedStation()
    }
  }

  val powertrainStations = remember(uiState.ratedStations, uiState.allFuelLogs, uiState.vehiclesById, activeFuelType) {
    val evRegex = Regex("\\b(ev|ather|tata power|zeon|statiq|pulse|bescom|chargegrid|grid)\\b")
    val cngRegex = Regex("\\b(cng|igl|mgl|gail|adani)\\b")
    uiState.ratedStations.filter { rated ->
      val logFuelTypes = uiState.allFuelLogs
        .asSequence()
        .filter { it.stationId == rated.station.id }
        .mapNotNull { uiState.vehiclesById[it.vehicleId]?.fuelType }
        .toSet()
      val hay = "${rated.station.name} ${rated.station.brand} ${rated.station.notes}".lowercase()
      val looksEv = evRegex.containsMatchIn(hay)
      val looksCng = cngRegex.containsMatchIn(hay)
      when (activeFuelType) {
        FuelType.EV -> FuelType.EV in logFuelTypes || looksEv
        FuelType.CNG -> FuelType.CNG in logFuelTypes || looksCng
        else -> !looksEv && !looksCng && (
          logFuelTypes.isEmpty() || logFuelTypes.any { it != FuelType.EV && it != FuelType.CNG }
        )
      }
    }
  }

  val filteredStations = remember(powertrainStations, searchQuery, selectedFilterIndex, supportsDensity) {
    val q = searchQuery.trim()
    val searched = if (q.isBlank()) {
      powertrainStations
    } else {
      powertrainStations.filter { rated ->
        rated.station.name.contains(q, ignoreCase = true) ||
          rated.station.brand.contains(q, ignoreCase = true) ||
          rated.station.area.contains(q, ignoreCase = true)
      }
    }

    if (supportsDensity) {
      when (selectedFilterIndex) {
        1 -> searched.filter { it.densityGrade == DensityGrade.PURE_OPTIMAL }
        2 -> searched
          .filter { it.avgDeliveredMileageKmPerL != null }
          .sortedByDescending { it.avgDeliveredMileageKmPerL }
        3 -> searched.filter {
          it.densityGrade == DensityGrade.SUSPECT_LOW ||
            it.densityGrade == DensityGrade.SUSPECT_HIGH ||
            (it.mileageVsOverallPercent != null && it.mileageVsOverallPercent <= -15.0)
        }
        else -> searched
      }
    } else {
      when (selectedFilterIndex) {
        1 -> searched
          .filter { it.avgDeliveredMileageKmPerL != null }
          .sortedByDescending { it.avgDeliveredMileageKmPerL }
        2 -> searched.sortedByDescending { it.visitCount }
        3 -> searched.filter {
          it.compositeScore < 3.5 ||
            (it.mileageVsOverallPercent != null && it.mileageVsOverallPercent <= -15.0)
        }
        else -> searched
      }
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(palette.canvas),
  ) {
    // Top Header + Search Bar
    Surface(color = palette.surface) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(bottom = 12.dp),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Text(
              text = when (activeFuelType) {
                FuelType.EV -> "EV Chargers"
                FuelType.CNG -> "CNG Stations"
                else -> "Fuel Pumps"
              },
              style = MaterialTheme.typography.headlineMedium,
              color = palette.inkPrimary,
            )
            Text(
              text = when (activeFuelType) {
                FuelType.EV -> "${powertrainStations.size} chargers ranked by reliability & $activeEfficiencyUnitLabel"
                FuelType.CNG -> "${powertrainStations.size} stations ranked by rating & $activeEfficiencyUnitLabel"
                else -> "${powertrainStations.size} pumps ranked by BIS purity & $activeEfficiencyUnitLabel"
              },
              style = MaterialTheme.typography.bodySmall,
              color = palette.inkMuted,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 42.dp)
                .clip(RoundedCornerShape(50))
                .clickable { fetchNearbyOsm() },
              shape = RoundedCornerShape(50),
              color = if (showNearbySection) palette.orangeSoftBg else palette.canvas,
              border = BorderStroke(
                width = 1.dp,
                color = if (showNearbySection) palette.brandOrange else palette.hairline,
              ),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                if (isNearbyLoading) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = palette.brandOrange,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.NearMe,
                    contentDescription = "Find nearby stations via OpenStreetMap",
                    tint = palette.brandOrange,
                    modifier = Modifier.size(16.dp),
                  )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Nearby (OSM)",
                  style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                  color = palette.brandOrange,
                  maxLines = 1,
                  softWrap = false,
                )
              }
            }

            Button(
              onClick = { showAddPumpDialog = true },
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 42.dp),
              shape = RoundedCornerShape(50),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = palette.brandOrange,
                contentColor = Color.White,
              ),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = when (activeFuelType) {
                  FuelType.EV -> "Add Charger"
                  FuelType.CNG -> "Add CNG"
                  else -> "Add Pump"
                },
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = {
            Text(
              when (activeFuelType) {
                FuelType.EV -> "Search Ather Grid, Tata Power, Zeon..."
                FuelType.CNG -> "Search MGL, IGL, GAIL, Indiranagar..."
                else -> "Search IndianOil, Shell, Indiranagar..."
              },
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = palette.inkMuted,
            )
          },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Clear search",
                  tint = palette.inkMuted,
                )
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        )
      }
    }

    HorizontalDivider(color = palette.hairline)

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(
        top = 14.dp,
        bottom = bottomContentPadding + 20.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item(key = "pump_filters") {
        SwiggyFilterPillRow(
          options = filterOptions,
          selectedIndex = selectedFilterIndex.coerceIn(0, filterOptions.lastIndex),
          onSelect = { selectedFilterIndex = it },
        )
      }

      item(key = "nearby_osm_section") {
        AnimatedVisibility(visible = showNearbySection) {
          NearbyOsmStationsSection(
            stations = nearbyStations,
            isLoading = isNearbyLoading,
            errorMessage = nearbyError,
            locationLabel = nearbyLocationLabel,
            isFallbackLocation = nearbyIsFallbackLocation,
            manualPlaceQuery = manualPlaceQuery,
            onManualPlaceQueryChange = { manualPlaceQuery = it },
            onSearchPlace = { searchManualOsmPlace() },
            existingStations = uiState.stations,
            addedOsmIds = addedOsmIds,
            efficiencyUnit = unitSettings.efficiencyUnit,
            onRefresh = { fetchNearbyOsm(forceDeviceGps = true) },
            onClose = { showNearbySection = false },
            onAddStation = { osm ->
              val resolvedArea = osm.areaLabel.ifBlank {
                "${osm.connectorSummary} (${formatDecimal(osm.latitude, 3)}, ${formatDecimal(osm.longitude, 3)})"
              }
              onUpsertStation(
                FuelStationEntity(
                  name = osm.name,
                  brand = osm.brand,
                  area = resolvedArea,
                  notes = if (osm.isEvCharger) {
                    "EV charger (${osm.connectorSummary}) via OpenStreetMap"
                  } else {
                    "Fuel station (${osm.connectorSummary}) via OpenStreetMap"
                  },
                ),
              )
              addedOsmIds = addedOsmIds + osm.id
              onShowMessage("Added ${osm.name}")
            },
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }

      if (filteredStations.isEmpty()) {
        item(key = "empty_pumps") {
          EmptyPumpsCard(
            filterLabel = filterOptions[selectedFilterIndex.coerceIn(0, filterOptions.lastIndex)],
            fuelType = activeFuelType,
            efficiencyUnitLabel = activeEfficiencyUnitLabel,
            onAddPumpClick = { showAddPumpDialog = true },
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      } else {
        items(
          items = filteredStations,
          key = { it.station.id },
        ) { rated ->
          val stationFuelType = remember(
            uiState.allFuelLogs,
            uiState.vehiclesById,
            activeFuelType,
            rated.station.id,
          ) {
            uiState.allFuelLogs
              .asSequence()
              .filter { it.stationId == rated.station.id }
              .mapNotNull { uiState.vehiclesById[it.vehicleId]?.fuelType }
              .groupingBy { it }
              .eachCount()
              .maxByOrNull { it.value }
              ?.key ?: activeFuelType
          }
          val avgMileageLabel = rated.avgDeliveredMileageKmPerL?.let { avg ->
            val (effVal, effUnit) = UnitFormatter.formatEfficiency(
              kmPerUnit = avg,
              fuelType = stationFuelType,
              unit = unitSettings.efficiencyUnit,
            )
            "$effVal $effUnit"
          }
          val lastPriceLabel = rated.station.lastPricePerLiter?.let { price ->
            "${UnitFormatter.formatCurrency(price, unitSettings.currency, 1)}/${stationFuelType.unit}"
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
            fuelType = stationFuelType,
            unitSettings = unitSettings,
            onClick = { selectedStationIdForSheet = rated.station.id },
            modifier = Modifier.padding(horizontal = 16.dp),
          )
        }
      }
    }
  }

  val activeDetailStation = remember(selectedStationIdForSheet, uiState.ratedStations) {
    selectedStationIdForSheet?.let { sid ->
      uiState.ratedStations.firstOrNull { it.station.id == sid }
    }
  }

  activeDetailStation?.let { rated ->
    val stationLogs = remember(uiState.allFuelLogs, rated.station.id) {
      uiState.allFuelLogs
        .filter { it.stationId == rated.station.id }
        .sortedByDescending { it.timestampEpochMs }
    }
    val dominantFuelType = remember(stationLogs, uiState.vehiclesById, uiState.activeVehicle) {
      stationLogs
        .mapNotNull { uiState.vehiclesById[it.vehicleId]?.fuelType }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key ?: uiState.activeVehicle?.fuelType ?: FuelType.PETROL
    }

    StationDetailBottomSheet(
      rated = rated,
      stationLogs = stationLogs,
      vehiclesById = uiState.vehiclesById,
      dominantFuelType = dominantFuelType,
      unitSettings = unitSettings,
      onRateStation = { rating -> onUpdateStationRating(rated.station.id, rating) },
      onDismiss = { selectedStationIdForSheet = null },
    )
  }

  if (showAddPumpDialog) {
    AddStationDialog(
      fuelType = activeFuelType,
      onSave = { name, brand, area, notes ->
        onUpsertStation(
          FuelStationEntity(
            name = name,
            brand = brand,
            area = area,
            notes = notes,
          ),
        )
      },
      onDismiss = { showAddPumpDialog = false },
    )
  }
}

@Composable
private fun NearbyOsmStationsSection(
  stations: List<NearbyOsmStation>,
  isLoading: Boolean,
  errorMessage: String?,
  locationLabel: String?,
  isFallbackLocation: Boolean,
  manualPlaceQuery: String,
  onManualPlaceQueryChange: (String) -> Unit,
  onSearchPlace: () -> Unit,
  existingStations: List<FuelStationEntity>,
  addedOsmIds: Set<Long>,
  efficiencyUnit: EfficiencyUnit,
  onRefresh: () -> Unit,
  onClose: () -> Unit,
  onAddStation: (NearbyOsmStation) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.brandOrange.copy(alpha = 0.35f)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .size(34.dp)
              .clip(RoundedCornerShape(9.dp))
              .background(palette.orangeSoftBg),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.NearMe,
              contentDescription = null,
              tint = palette.brandOrange,
              modifier = Modifier.size(18.dp),
            )
          }
          Column {
            Text(
              text = "Nearby via OpenStreetMap",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = palette.inkPrimary,
            )
            Text(
              text = when {
                isLoading -> "Searching OpenStreetMap within 4 km..."
                errorMessage != null -> "Couldn't reach OpenStreetMap"
                else -> buildString {
                  append("${stations.size} found")
                  locationLabel?.let { append(" · $it") }
                }
              },
              style = MaterialTheme.typography.bodySmall,
              color = if (isFallbackLocation) palette.brandOrange else palette.inkMuted,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onRefresh, enabled = !isLoading) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "Use device GPS / refresh",
              tint = palette.brandOrange,
              modifier = Modifier.size(19.dp),
            )
          }
          IconButton(onClick = onClose) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Hide nearby stations",
              tint = palette.inkMuted,
              modifier = Modifier.size(19.dp),
            )
          }
        }
      }

      // Search any city, locality, or PIN code if GPS isn't available or user wants another area
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = manualPlaceQuery,
          onValueChange = onManualPlaceQueryChange,
          placeholder = {
            Text(
              "City, area or PIN code...",
              style = MaterialTheme.typography.bodySmall,
            )
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { onSearchPlace() }),
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
        )
        Button(
          onClick = onSearchPlace,
          enabled = !isLoading && manualPlaceQuery.isNotBlank(),
          modifier = Modifier.heightIn(min = 48.dp),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = palette.brandOrange,
            contentColor = Color.White,
          ),
        ) {
          Text("Find", maxLines = 1, softWrap = false)
        }
      }

      when {
        isLoading -> {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.2.dp,
              color = palette.brandOrange,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "Loading nearby pumps & EV chargers...",
              style = MaterialTheme.typography.bodySmall,
              color = palette.inkMuted,
            )
          }
        }

        errorMessage != null -> {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.alertRedSoftBg,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = palette.alertRed,
                modifier = Modifier
                  .weight(1f)
                  .padding(end = 8.dp),
              )
              OutlinedButton(
                onClick = onRefresh,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              ) {
                Text("Retry", style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }

        stations.isEmpty() -> {
          Text(
            text = "No nearby stations returned by OpenStreetMap for this radius.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkMuted,
          )
        }

        else -> {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            stations.forEach { osm ->
              val alreadyAdded = osm.id in addedOsmIds || existingStations.any {
                it.name.equals(osm.name, ignoreCase = true)
              }
              val distanceLabel = if (efficiencyUnit.isImperialDistance) {
                val miles = UnitFormatter.formatDistance(osm.distanceMeters / 1000.0, efficiencyUnit)
                "${formatDecimal(miles, 2)} mi"
              } else if (osm.distanceMeters >= 1000) {
                "${formatDecimal(osm.distanceMeters / 1000.0, 1)} km"
              } else {
                "${osm.distanceMeters} m"
              }

              Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.canvas,
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    modifier = Modifier
                      .weight(1f)
                      .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Box(
                      modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                          if (osm.isEvCharger) palette.emeraldSoftBg else palette.orangeSoftBg,
                        ),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = if (osm.isEvCharger) {
                          Icons.Rounded.EvStation
                        } else {
                          Icons.Rounded.LocalGasStation
                        },
                        contentDescription = null,
                        tint = if (osm.isEvCharger) MileoColors.EmeraldGreen else palette.brandOrange,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                    Column {
                      Text(
                        text = osm.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = "${osm.brand} · ${osm.connectorSummary} · $distanceLabel",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }

                  if (alreadyAdded) {
                    Surface(
                      shape = RoundedCornerShape(50),
                      color = palette.emeraldSoftBg,
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.Check,
                          contentDescription = null,
                          tint = MileoColors.EmeraldGreen,
                          modifier = Modifier.size(14.dp),
                        )
                        Text(
                          text = "Added",
                          style = MaterialTheme.typography.labelMedium,
                          color = MileoColors.EmeraldGreen,
                        )
                      }
                    }
                  } else {
                    Button(
                      onClick = { onAddStation(osm) },
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                      colors = ButtonDefaults.buttonColors(
                        containerColor = palette.brandOrange,
                        contentColor = Color.White,
                      ),
                    ) {
                      Text(
                        text = "+ Add",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyPumpsCard(
  filterLabel: String,
  fuelType: FuelType,
  efficiencyUnitLabel: String,
  onAddPumpClick: () -> Unit,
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
        .padding(24.dp),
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
          imageVector = if (fuelType == FuelType.EV) Icons.Rounded.EvStation else Icons.Rounded.LocalGasStation,
          contentDescription = null,
          tint = palette.brandOrange,
        )
      }
      Text(
        text = if (fuelType == FuelType.EV) {
          "No matching chargers for \"$filterLabel\""
        } else {
          "No matching stations for \"$filterLabel\""
        },
        style = MaterialTheme.typography.titleMedium,
        color = palette.inkPrimary,
      )
      Text(
        text = when (fuelType) {
          FuelType.EV -> "Try another filter or add a charging station to track reliability and $efficiencyUnitLabel."
          FuelType.CNG -> "Try another filter or add a CNG station to track ratings and $efficiencyUnitLabel."
          else -> "Try another filter or add a new fuel pump to track its BIS density and $efficiencyUnitLabel."
        },
        style = MaterialTheme.typography.bodySmall,
        color = palette.inkMuted,
      )
      Button(
        onClick = onAddPumpClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = palette.brandOrange,
          contentColor = Color.White,
        ),
      ) {
        Text(
          when (fuelType) {
            FuelType.EV -> "Add Charger"
            FuelType.CNG -> "Add CNG Station"
            else -> "Add Fuel Pump"
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationDetailBottomSheet(
  rated: RatedFuelStation,
  stationLogs: List<FuelLogEntity>,
  vehiclesById: Map<Long, VehicleEntity>,
  dominantFuelType: FuelType,
  unitSettings: UserUnitSettings,
  onRateStation: (Float) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = MileoTheme.palette
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val currentStars = (rated.station.userRating ?: 0f).roundToInt().coerceIn(0, 5)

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
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = palette.orangeSoftBg,
          ) {
            Text(
              text = "${rated.station.brand.uppercase()} · ${rated.badgeText}",
              style = MaterialTheme.typography.labelSmall,
              color = palette.brandOrange,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = rated.station.name,
            style = MaterialTheme.typography.headlineSmall,
            color = palette.inkPrimary,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.LocationOn,
              contentDescription = null,
              tint = palette.inkMuted,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = rated.station.area,
              style = MaterialTheme.typography.bodySmall,
              color = palette.inkMuted,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = when {
            rated.compositeScore >= 4.0 -> palette.emeraldSoftBg
            rated.compositeScore >= 3.0 -> palette.orangeSoftBg
            else -> palette.alertRedSoftBg
          },
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "${formatDecimal(rated.compositeScore, 1)} ★",
              style = MileoNumericStyles.RowAmount,
              color = when {
                rated.compositeScore >= 4.0 -> MileoColors.EmeraldGreen
                rated.compositeScore >= 3.0 -> palette.brandOrange
                else -> MileoColors.AlertRed
              },
            )
            Text(
              text = "Score",
              style = MaterialTheme.typography.labelSmall,
              color = palette.inkMuted,
            )
          }
        }
      }

      Text(
        text = rated.recommendationNote,
        style = MaterialTheme.typography.bodyMedium,
        color = palette.inkSecondary,
      )

      // BIS Density Gauge
      val minBis = dominantFuelType.minDensityKgM3
      val maxBis = dominantFuelType.maxDensityKgM3
      val optMin = dominantFuelType.optimalMinKgM3
      val optMax = dominantFuelType.optimalMaxKgM3
      if (minBis != null && maxBis != null && optMin != null && optMax != null) {
        DensityBisGauge(
          densityKgM3 = rated.avgDensityKgM3,
          minSpec = minBis,
          maxSpec = maxBis,
          optimalMin = optMin,
          optimalMax = optMax,
        )
      }

      // Mileage & Visit Stats Row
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
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = if (dominantFuelType == FuelType.EV) "DELIVERED EFFICIENCY" else "DELIVERED MILEAGE",
              style = MaterialTheme.typography.labelSmall,
              color = palette.inkMuted,
            )
            val deliveredLabel = rated.avgDeliveredMileageKmPerL?.let { avg ->
              val (effVal, effUnit) = UnitFormatter.formatEfficiency(
                kmPerUnit = avg,
                fuelType = dominantFuelType,
                unit = unitSettings.efficiencyUnit,
              )
              "$effVal $effUnit"
            } ?: "--"
            Text(
              text = deliveredLabel,
              style = MileoNumericStyles.RowAmount,
              color = palette.inkPrimary,
            )
            rated.mileageVsOverallPercent?.let { delta ->
              val sign = if (delta >= 0) "+" else "-"
              val color = if (delta >= 0) MileoColors.EmeraldGreen else MileoColors.AlertRed
              Text(
                text = "$sign${formatDecimal(abs(delta), 1)}% vs vehicle avg",
                style = MaterialTheme.typography.labelSmall,
                color = color,
              )
            }
          }
        }

        Surface(
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
          color = palette.canvas,
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = "TOTAL SPENT",
              style = MaterialTheme.typography.labelSmall,
              color = palette.inkMuted,
            )
            Text(
              text = UnitFormatter.formatCurrency(rated.totalSpendInr, unitSettings.currency, 0),
              style = MileoNumericStyles.RowAmount,
              color = palette.inkPrimary,
            )
            Text(
              text = "${rated.visitCount} ${if (rated.visitCount == 1) "visit" else "visits"} logged",
              style = MaterialTheme.typography.labelSmall,
              color = palette.inkMuted,
            )
          }
        }
      }

      // Interactive 1-5 Star User Rating Selector
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.canvas,
        border = BorderStroke(1.dp, palette.hairline),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = when (dominantFuelType) {
              FuelType.EV -> "Rate This Charger (Speed, Uptime & Service)"
              FuelType.CNG -> "Rate This Station (Pressure & Service)"
              else -> "Rate This Pump (Nozzle Accuracy & Service)"
            },
            style = MaterialTheme.typography.labelLarge,
            color = palette.inkPrimary,
          )
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            (1..5).forEach { star ->
              val filled = star <= currentStars
              IconButton(onClick = { onRateStation(star.toFloat()) }) {
                Icon(
                  imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                  contentDescription = "Rate $star stars",
                  tint = if (filled) MileoColors.StarGold else palette.inkMuted,
                  modifier = Modifier.size(32.dp),
                )
              }
            }
          }
          Text(
            text = if (rated.station.userRating != null) {
              "Your rating: ${formatDecimal(rated.station.userRating.toDouble(), 1)} / 5.0"
            } else {
              when (dominantFuelType) {
                FuelType.EV -> "Tap a star to save your charger rating"
                FuelType.CNG -> "Tap a star to save your station rating"
                else -> "Tap a star to save your pump rating"
              }
            },
            style = MaterialTheme.typography.bodySmall,
            color = palette.inkMuted,
          )
        }
      }

      // Recent Fill-Ups at this station
      Text(
        text = if (dominantFuelType == FuelType.EV) "Recent Charge Sessions Here" else "Recent Fill-Ups Here",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = palette.inkPrimary,
      )

      if (stationLogs.isEmpty()) {
        Text(
          text = when (dominantFuelType) {
            FuelType.EV -> "No charge sessions logged at this charger yet."
            FuelType.CNG -> "No fill-ups logged at this CNG station yet."
            else -> "No fill-ups logged at this pump yet."
          },
          style = MaterialTheme.typography.bodySmall,
          color = palette.inkMuted,
        )
      } else {
        stationLogs.take(6).forEach { log ->
          val logVehicle = vehiclesById[log.vehicleId]
          val vehicleName = logVehicle?.name ?: "Vehicle"
          val logFuelType = logVehicle?.fuelType ?: dominantFuelType
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.canvas,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${formatDateShort(log.timestampEpochMs)} · $vehicleName",
                  style = MaterialTheme.typography.labelLarge,
                  color = palette.inkPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = buildString {
                    val rateStr = UnitFormatter.formatCurrency(log.pricePerLiterInr, unitSettings.currency, 2)
                    append("${formatDecimal(log.liters, 2)} ${logFuelType.unit} @ $rateStr/${logFuelType.unit}")
                    log.densityKgM3?.let { append(" · ${formatDecimal(it, 1)} kg/m³") }
                  },
                  style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                  color = palette.inkMuted,
                )
              }

              Column(horizontalAlignment = Alignment.End) {
                Text(
                  text = UnitFormatter.formatCurrency(log.totalAmountInr, unitSettings.currency, 0),
                  style = MileoNumericStyles.RowAmount,
                  color = palette.inkPrimary,
                )
                log.calculatedMileageKmPerL?.let { kmPerL ->
                  val (effVal, effUnit) = UnitFormatter.formatEfficiency(
                    kmPerUnit = kmPerL,
                    fuelType = logFuelType,
                    unit = unitSettings.efficiencyUnit,
                  )
                  Text(
                    text = "$effVal $effUnit",
                    style = MaterialTheme.typography.labelSmall,
                    color = MileoColors.EmeraldGreen,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
