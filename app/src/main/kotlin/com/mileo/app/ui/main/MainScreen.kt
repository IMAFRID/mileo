package com.mileo.app.ui.main

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mileo.app.MileoApplication
import com.mileo.app.data.model.AppThemeMode
import com.mileo.app.data.model.FuelType
import com.mileo.app.ui.analytics.AnalyticsScreen
import com.mileo.app.ui.components.SwiggyBottomNavBar
import com.mileo.app.ui.garage.GarageScreen
import com.mileo.app.ui.home.HomeScreen
import com.mileo.app.ui.pumps.FuelPumpsScreen
import com.mileo.app.ui.state.MileoMainViewModel
import com.mileo.app.ui.state.MileoUiState
import com.mileo.app.ui.theme.MileoTheme
import kotlinx.coroutines.launch

private const val TAB_HOME = 0
private const val TAB_CHARTS = 1
private const val TAB_PUMPS = 2
private const val TAB_GARAGE = 3

/**
 * Root Mileo application shell hosting the 4-tab Swiggy bottom navigation bar
 * (`Home`, `Charts`, `Pumps`, `Garage`) and floating center Scan CTA.
 */
@Composable
fun MileoAppShell(
  onOpenScan: (Long?) -> Unit,
  onViewAllLogs: (Long) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val container = remember(context) { MileoApplication.container(context) }
  val viewModel: MileoMainViewModel = viewModel(
    factory = MileoMainViewModel.factory(container.repository, container.preferencesStore),
  )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val isDarkTheme = when (uiState.unitSettings.themeMode) {
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
  }

  MileoTheme(
    darkTheme = isDarkTheme,
    fuelType = uiState.activeVehicle?.fuelType ?: FuelType.PETROL,
  ) {
    MileoAppShellContent(
      uiState = uiState,
      snackbarHostState = snackbarHostState,
      onOpenScan = { onOpenScan(uiState.activeVehicle?.id) },
      onViewAllLogs = { uiState.activeVehicle?.id?.let(onViewAllLogs) },
      onSelectVehicle = viewModel::selectVehicle,
      onAddVehicle = viewModel::addVehicle,
      onUpdateVehicle = viewModel::updateVehicle,
      onDeleteVehicle = viewModel::deleteVehicle,
      onDeleteFuelLog = viewModel::deleteFuelLog,
      onUpsertStation = viewModel::upsertStation,
      onUpdateStationRating = viewModel::updateStationUserRating,
      onAddExpense = viewModel::addExpense,
      onDeleteExpense = viewModel::deleteExpense,
      onAddReminder = viewModel::addReminder,
      onToggleReminderCompleted = viewModel::toggleReminderCompleted,
      onDeleteReminder = viewModel::deleteReminder,
      onUpdateEfficiencyUnit = viewModel::updateEfficiencyUnit,
      onUpdateCurrency = viewModel::updateCurrency,
      onUpdateThemeMode = viewModel::updateThemeMode,
      onExportJsonBackup = viewModel::exportJsonBackup,
      onImportJsonBackup = viewModel::importJsonBackup,
      onExportCsvClick = {
        viewModel.exportAndShareCsv(context) { result ->
          result.onFailure { err ->
            scope.launch {
              snackbarHostState.showSnackbar(
                err.localizedMessage ?: "Unable to export CSV report",
              )
            }
          }
        }
      },
      modifier = modifier,
    )
  }
}

@Composable
internal fun MileoAppShellContent(
  uiState: MileoUiState,
  snackbarHostState: SnackbarHostState,
  onOpenScan: () -> Unit,
  onViewAllLogs: () -> Unit,
  onSelectVehicle: (Long) -> Unit,
  onAddVehicle: (
    name: String,
    registrationNumber: String,
    vehicleType: com.mileo.app.data.model.VehicleType,
    fuelType: com.mileo.app.data.model.FuelType,
    tankCapacityLiters: Double,
    currentOdometerKm: Double,
    isDefault: Boolean,
  ) -> Unit,
  onUpdateVehicle: (com.mileo.app.data.local.entity.VehicleEntity) -> Unit,
  onDeleteVehicle: (com.mileo.app.data.local.entity.VehicleEntity) -> Unit,
  onDeleteFuelLog: (Long) -> Unit,
  onUpsertStation: (com.mileo.app.data.local.entity.FuelStationEntity) -> Unit,
  onUpdateStationRating: (Long, Float) -> Unit,
  onAddExpense: (com.mileo.app.data.local.entity.ExpenseEntity) -> Unit,
  onDeleteExpense: (Long) -> Unit,
  onAddReminder: (com.mileo.app.data.local.entity.ServiceReminderEntity) -> Unit,
  onToggleReminderCompleted: (com.mileo.app.data.local.entity.ServiceReminderEntity) -> Unit,
  onDeleteReminder: (Long) -> Unit,
  onUpdateEfficiencyUnit: (com.mileo.app.data.model.EfficiencyUnit) -> Unit,
  onUpdateCurrency: (com.mileo.app.data.model.CurrencyOption) -> Unit,
  onUpdateThemeMode: (AppThemeMode) -> Unit,
  onExportJsonBackup: suspend () -> String,
  onImportJsonBackup: suspend (String) -> Result<Int>,
  onExportCsvClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val scope = rememberCoroutineScope()
  var selectedTab by rememberSaveable { mutableIntStateOf(TAB_HOME) }
  var preselectedStationId by remember { mutableStateOf<Long?>(null) }
  var focusRemindersSignal by remember { mutableIntStateOf(0) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = palette.canvas,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    bottomBar = {
      SwiggyBottomNavBar(
        selectedTab = selectedTab,
        onSelectTab = { selectedTab = it },
        onCenterScanClick = onOpenScan,
        fuelType = uiState.activeVehicle?.fuelType ?: FuelType.PETROL,
      )
    },
  ) { innerPadding ->
    val bottomPadding = innerPadding.calculateBottomPadding()

    if (uiState.isLoading) {
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = palette.brandOrange)
      }
    } else {
      Crossfade(
        targetState = selectedTab,
        label = "mileo_tab_crossfade",
      ) { tab ->
        when (tab) {
          TAB_HOME -> HomeScreen(
            uiState = uiState,
            bottomContentPadding = bottomPadding,
            isDarkTheme = palette.isDark,
            onToggleTheme = {
              onUpdateThemeMode(if (palette.isDark) AppThemeMode.LIGHT else AppThemeMode.DARK)
            },
            onSelectVehicle = onSelectVehicle,
            onAddVehicle = onAddVehicle,
            onScanFuelClick = onOpenScan,
            onViewChartsClick = { selectedTab = TAB_CHARTS },
            onSeeAllPumpsClick = { selectedTab = TAB_PUMPS },
            onOpenPumpClick = { stationId ->
              preselectedStationId = stationId
              selectedTab = TAB_PUMPS
            },
            onRemindersClick = {
              focusRemindersSignal += 1
              selectedTab = TAB_GARAGE
            },
            onDeleteFuelLog = onDeleteFuelLog,
            onViewAllLogs = onViewAllLogs,
          )

          TAB_CHARTS -> AnalyticsScreen(
            uiState = uiState,
            bottomContentPadding = bottomPadding,
            onExportCsvClick = onExportCsvClick,
            onShowMessage = { msg ->
              scope.launch { snackbarHostState.showSnackbar(msg) }
            },
          )

          TAB_PUMPS -> FuelPumpsScreen(
            uiState = uiState,
            bottomContentPadding = bottomPadding,
            preselectedStationId = preselectedStationId,
            onClearPreselectedStation = { preselectedStationId = null },
            onUpsertStation = onUpsertStation,
            onUpdateStationRating = onUpdateStationRating,
            onShowMessage = { msg ->
              scope.launch { snackbarHostState.showSnackbar(msg) }
            },
          )

          TAB_GARAGE -> GarageScreen(
            uiState = uiState,
            bottomContentPadding = bottomPadding,
            focusRemindersSignal = focusRemindersSignal,
            onSelectVehicle = onSelectVehicle,
            onAddVehicle = onAddVehicle,
            onUpdateVehicle = onUpdateVehicle,
            onDeleteVehicle = onDeleteVehicle,
            onAddExpense = onAddExpense,
            onDeleteExpense = onDeleteExpense,
            onAddReminder = onAddReminder,
            onToggleReminderCompleted = onToggleReminderCompleted,
            onDeleteReminder = onDeleteReminder,
            onUpdateEfficiencyUnit = onUpdateEfficiencyUnit,
            onUpdateCurrency = onUpdateCurrency,
            onUpdateThemeMode = onUpdateThemeMode,
            onExportJsonBackup = onExportJsonBackup,
            onImportJsonBackup = onImportJsonBackup,
          )
        }
      }
    }
  }
}
