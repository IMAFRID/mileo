package com.mileo.app.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mileo.app.data.local.entity.ExpenseEntity
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.ServiceReminderEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.AppThemeMode
import com.mileo.app.data.model.CurrencyOption
import com.mileo.app.data.model.EfficiencyUnit
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.PreferencesStore
import com.mileo.app.data.model.UserUnitSettings
import com.mileo.app.data.model.VehicleType
import com.mileo.app.data.repository.MileoRepository
import com.mileo.app.domain.engine.MileageEngine
import com.mileo.app.domain.engine.MileageSeriesPoint
import com.mileo.app.domain.engine.RatedFuelStation
import com.mileo.app.domain.engine.StationRatingEngine
import com.mileo.app.domain.engine.VehicleMileageSummary
import com.mileo.app.ui.components.shareCsvExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Unified reactive UI state backing Home, Analytics, Fuel Pumps, and Garage screens.
 */
data class MileoUiState(
  val isLoading: Boolean = true,
  val vehicles: List<VehicleEntity> = emptyList(),
  val activeVehicle: VehicleEntity? = null,
  val stations: List<FuelStationEntity> = emptyList(),
  val stationsById: Map<Long, FuelStationEntity> = emptyMap(),
  val vehiclesById: Map<Long, VehicleEntity> = emptyMap(),
  val ratedStations: List<RatedFuelStation> = emptyList(),
  val allFuelLogs: List<FuelLogEntity> = emptyList(),
  val activeVehicleLogs: List<FuelLogEntity> = emptyList(),
  val activeVehicleSummary: VehicleMileageSummary = MileageEngine.analyze(emptyList()),
  val vehicleSummariesById: Map<Long, VehicleMileageSummary> = emptyMap(),
  val activeVehicleExpenses: List<ExpenseEntity> = emptyList(),
  val activeVehicleReminders: List<ServiceReminderEntity> = emptyList(),
  val allExpenses: List<ExpenseEntity> = emptyList(),
  val allReminders: List<ServiceReminderEntity> = emptyList(),
  val unitSettings: UserUnitSettings = UserUnitSettings(),
)

private data class CombinedRepositoryData(
  val vehicles: List<VehicleEntity>,
  val stations: List<FuelStationEntity>,
  val allFuelLogs: List<FuelLogEntity>,
  val allExpenses: List<ExpenseEntity>,
  val allReminders: List<ServiceReminderEntity>,
)

/**
 * Shared state holder connecting Room repositories to [MileageEngine] and [StationRatingEngine].
 */
class MileoMainViewModel(
  private val repository: MileoRepository,
  private val preferencesStore: PreferencesStore? = null,
) : ViewModel() {

  private val selectedVehicleId = MutableStateFlow<Long?>(null)

  private val repositoryDataFlow = combine(
    repository.observeVehicles(),
    repository.observeStations(),
    repository.observeAllFuelLogs(),
    repository.observeAllExpenses(),
    repository.observeAllReminders(),
  ) { vehicles, stations, logs, expenses, reminders ->
    CombinedRepositoryData(
      vehicles = vehicles,
      stations = stations,
      allFuelLogs = logs,
      allExpenses = expenses,
      allReminders = reminders,
    )
  }

  val uiState: StateFlow<MileoUiState> = combine(
    repositoryDataFlow,
    selectedVehicleId,
    preferencesStore?.settings ?: MutableStateFlow(UserUnitSettings()),
  ) { data, chosenVehicleId, unitSettings ->
    val activeVehicle = data.vehicles.firstOrNull { it.id == chosenVehicleId }
      ?: data.vehicles.firstOrNull { it.isDefault }
      ?: data.vehicles.firstOrNull()

    val vehiclesById = data.vehicles.associateBy { it.id }
    val stationsById = data.stations.associateBy { it.id }

    val logsByVehicle = data.allFuelLogs.groupBy { it.vehicleId }
    val expensesByVehicle = data.allExpenses.groupBy { it.vehicleId }
    val remindersByVehicle = data.allReminders.groupBy { it.vehicleId }

    // Analyze every vehicle so station ratings reflect performance across the entire garage.
    val vehicleSummariesById = data.vehicles.associate { vehicle ->
      val vLogs = logsByVehicle[vehicle.id].orEmpty()
      val vExpenses = expensesByVehicle[vehicle.id].orEmpty()
      vehicle.id to MileageEngine.analyze(logs = vLogs, expenses = vExpenses)
    }

    val analyzedPointsByLogId: Map<Long, MileageSeriesPoint> = buildMap {
      vehicleSummariesById.values.forEach { summary ->
        summary.series.forEach { point ->
          put(point.logId, point)
        }
      }
    }

    val ratedStations = StationRatingEngine.rateStations(
      stations = data.stations,
      allLogs = data.allFuelLogs,
      analyzedPointsByLogId = analyzedPointsByLogId,
      vehiclesById = vehiclesById,
    )

    val activeId = activeVehicle?.id
    val activeLogs = if (activeId != null) {
      logsByVehicle[activeId].orEmpty().sortedWith(
        compareByDescending<FuelLogEntity> { it.timestampEpochMs }
          .thenByDescending { it.odometerKm }
          .thenByDescending { it.id },
      )
    } else {
      emptyList()
    }
    val activeExpenses = if (activeId != null) {
      expensesByVehicle[activeId].orEmpty().sortedByDescending { it.timestampEpochMs }
    } else {
      emptyList()
    }
    val activeReminders = if (activeId != null) {
      remindersByVehicle[activeId].orEmpty()
    } else {
      emptyList()
    }
    val activeSummary = if (activeId != null) {
      vehicleSummariesById[activeId] ?: MileageEngine.analyze(activeLogs, activeExpenses)
    } else {
      MileageEngine.analyze(emptyList())
    }

    MileoUiState(
      isLoading = false,
      vehicles = data.vehicles,
      activeVehicle = activeVehicle,
      stations = data.stations,
      stationsById = stationsById,
      vehiclesById = vehiclesById,
      ratedStations = ratedStations,
      allFuelLogs = data.allFuelLogs,
      activeVehicleLogs = activeLogs,
      activeVehicleSummary = activeSummary,
      vehicleSummariesById = vehicleSummariesById,
      activeVehicleExpenses = activeExpenses,
      activeVehicleReminders = activeReminders,
      allExpenses = data.allExpenses,
      allReminders = data.allReminders,
      unitSettings = unitSettings,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = MileoUiState(isLoading = true),
  )

  fun selectVehicle(vehicleId: Long) {
    selectedVehicleId.value = vehicleId
  }

  fun addVehicle(
    name: String,
    registrationNumber: String,
    vehicleType: VehicleType,
    fuelType: FuelType,
    tankCapacityLiters: Double,
    currentOdometerKm: Double,
    isDefault: Boolean = false,
  ) {
    viewModelScope.launch {
      val newId = repository.addVehicle(
        VehicleEntity(
          name = name.trim(),
          registrationNumber = registrationNumber.trim().uppercase(),
          vehicleType = vehicleType,
          fuelType = fuelType,
          tankCapacityLiters = tankCapacityLiters.coerceAtLeast(1.0),
          currentOdometerKm = currentOdometerKm.coerceAtLeast(0.0),
          isDefault = isDefault,
        ),
      )
      selectedVehicleId.value = newId
    }
  }

  fun updateVehicle(vehicle: VehicleEntity) {
    viewModelScope.launch {
      repository.updateVehicle(vehicle)
    }
  }

  fun deleteVehicle(vehicle: VehicleEntity) {
    viewModelScope.launch {
      repository.deleteVehicle(vehicle)
      if (selectedVehicleId.value == vehicle.id) {
        selectedVehicleId.value = null
      }
    }
  }

  fun addFuelLog(log: FuelLogEntity) {
    viewModelScope.launch {
      repository.addFuelLog(log)
    }
  }

  fun deleteFuelLog(logId: Long) {
    viewModelScope.launch {
      repository.deleteFuelLog(logId)
    }
  }

  fun upsertStation(station: FuelStationEntity) {
    viewModelScope.launch {
      repository.upsertStation(station)
    }
  }

  fun updateStationUserRating(stationId: Long, rating: Float) {
    viewModelScope.launch {
      val station = uiState.value.stationsById[stationId] ?: return@launch
      repository.upsertStation(
        station.copy(userRating = rating.coerceIn(1f, 5f)),
      )
    }
  }

  fun addExpense(expense: ExpenseEntity) {
    viewModelScope.launch {
      repository.addExpense(expense)
    }
  }

  fun deleteExpense(id: Long) {
    viewModelScope.launch {
      repository.deleteExpense(id)
    }
  }

  fun addReminder(reminder: ServiceReminderEntity) {
    viewModelScope.launch {
      repository.addReminder(reminder)
    }
  }

  fun toggleReminderCompleted(reminder: ServiceReminderEntity) {
    viewModelScope.launch {
      repository.updateReminder(reminder.copy(isCompleted = !reminder.isCompleted))
    }
  }

  fun deleteReminder(id: Long) {
    viewModelScope.launch {
      repository.deleteReminder(id)
    }
  }

  fun updateEfficiencyUnit(unit: EfficiencyUnit) {
    preferencesStore?.updateEfficiencyUnit(unit)
  }

  fun updateCurrency(currency: CurrencyOption) {
    preferencesStore?.updateCurrency(currency)
  }

  fun updateThemeMode(themeMode: AppThemeMode) {
    preferencesStore?.updateThemeMode(themeMode)
  }

  suspend fun exportJsonBackup(): String = withContext(Dispatchers.IO) {
    repository.exportJsonBackup()
  }

  suspend fun importJsonBackup(json: String): Result<Int> = withContext(Dispatchers.IO) {
    repository.importJsonBackup(json)
  }

  /** Returns a suspending CSV export supplier backed by [MileoRepository.exportCsv]. */
  fun exportCsv(): suspend () -> String = {
    repository.exportCsv()
  }

  /** Exports CSV on IO dispatcher and launches the Android `FileProvider` share sheet. */
  fun exportAndShareCsv(
    context: Context,
    onResult: (Result<Unit>) -> Unit = {},
  ) {
    viewModelScope.launch {
      val result = runCatching {
        val csv = withContext(Dispatchers.IO) {
          repository.exportCsv()
        }
        shareCsvExport(context, csv).getOrThrow()
      }
      onResult(result)
    }
  }

  companion object {
    fun factory(
      repository: MileoRepository,
      preferencesStore: PreferencesStore,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        MileoMainViewModel(repository, preferencesStore)
      }
    }
  }
}
