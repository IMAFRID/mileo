package com.mileo.app.testing

import android.net.Uri
import com.mileo.app.data.local.entity.ExpenseEntity
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.ServiceReminderEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.repository.CsvExporter
import com.mileo.app.data.repository.MileoRepository
import com.mileo.app.di.OcrCoordinator
import com.mileo.app.domain.engine.MileageEngine
import com.mileo.app.ocr.DispenserOcrResult
import com.mileo.app.ocr.OdometerOcrResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** JUnit4 rule replacing `Dispatchers.Main` with a test dispatcher for ViewModel unit tests. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
  val testDispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
  override fun starting(description: Description) {
    Dispatchers.setMain(testDispatcher)
  }

  override fun finished(description: Description) {
    Dispatchers.resetMain()
  }
}

/** In-memory [MileoRepository] test double mirroring Room repository invariants. */
class FakeMileoRepository(
  initialVehicles: List<VehicleEntity> = emptyList(),
  initialStations: List<FuelStationEntity> = emptyList(),
  initialFuelLogs: List<FuelLogEntity> = emptyList(),
  initialExpenses: List<ExpenseEntity> = emptyList(),
  initialReminders: List<ServiceReminderEntity> = emptyList(),
) : MileoRepository {

  private val vehiclesFlow = MutableStateFlow(initialVehicles)
  private val stationsFlow = MutableStateFlow(initialStations)
  private val fuelLogsFlow = MutableStateFlow(initialFuelLogs)
  private val expensesFlow = MutableStateFlow(initialExpenses)
  private val remindersFlow = MutableStateFlow(initialReminders)

  private var nextVehicleId = (initialVehicles.maxOfOrNull { it.id } ?: 0L) + 1L
  private var nextStationId = (initialStations.maxOfOrNull { it.id } ?: 0L) + 1L
  private var nextLogId = (initialFuelLogs.maxOfOrNull { it.id } ?: 0L) + 1L
  private var nextExpenseId = (initialExpenses.maxOfOrNull { it.id } ?: 0L) + 1L
  private var nextReminderId = (initialReminders.maxOfOrNull { it.id } ?: 0L) + 1L

  fun currentVehicles(): List<VehicleEntity> = vehiclesFlow.value
  fun currentStations(): List<FuelStationEntity> = stationsFlow.value
  fun currentFuelLogs(): List<FuelLogEntity> = fuelLogsFlow.value
  fun currentExpenses(): List<ExpenseEntity> = expensesFlow.value
  fun currentReminders(): List<ServiceReminderEntity> = remindersFlow.value

  override fun observeVehicles(): Flow<List<VehicleEntity>> = vehiclesFlow

  override fun observeStations(): Flow<List<FuelStationEntity>> = stationsFlow

  override fun observeAllFuelLogs(): Flow<List<FuelLogEntity>> = fuelLogsFlow

  override fun observeFuelLogsForVehicle(vehicleId: Long): Flow<List<FuelLogEntity>> =
    fuelLogsFlow.map { logs -> logs.filter { it.vehicleId == vehicleId } }

  override fun observeExpensesForVehicle(vehicleId: Long): Flow<List<ExpenseEntity>> =
    expensesFlow.map { list -> list.filter { it.vehicleId == vehicleId } }

  override fun observeAllExpenses(): Flow<List<ExpenseEntity>> = expensesFlow

  override fun observeRemindersForVehicle(vehicleId: Long): Flow<List<ServiceReminderEntity>> =
    remindersFlow.map { list -> list.filter { it.vehicleId == vehicleId } }

  override fun observeAllReminders(): Flow<List<ServiceReminderEntity>> = remindersFlow

  override suspend fun addVehicle(vehicle: VehicleEntity): Long {
    val id = if (vehicle.id == 0L) nextVehicleId++ else vehicle.id
    val existing = vehiclesFlow.value
    val shouldBeDefault = vehicle.isDefault || existing.isEmpty()
    val updatedExisting = if (shouldBeDefault) existing.map { it.copy(isDefault = false) } else existing
    vehiclesFlow.value = updatedExisting + vehicle.copy(id = id, isDefault = shouldBeDefault)
    return id
  }

  override suspend fun updateVehicle(vehicle: VehicleEntity) {
    val current = vehiclesFlow.value
    val cleared = if (vehicle.isDefault) current.map { it.copy(isDefault = false) } else current
    vehiclesFlow.value = cleared.map { if (it.id == vehicle.id) vehicle else it }
  }

  override suspend fun deleteVehicle(vehicle: VehicleEntity) {
    val remaining = vehiclesFlow.value.filterNot { it.id == vehicle.id }
    vehiclesFlow.value = if (vehicle.isDefault && remaining.isNotEmpty() && remaining.none { it.isDefault }) {
      remaining.mapIndexed { idx, item -> if (idx == 0) item.copy(isDefault = true) else item }
    } else {
      remaining
    }
    fuelLogsFlow.value = fuelLogsFlow.value.filterNot { it.vehicleId == vehicle.id }
    expensesFlow.value = expensesFlow.value.filterNot { it.vehicleId == vehicle.id }
    remindersFlow.value = remindersFlow.value.filterNot { it.vehicleId == vehicle.id }
  }

  override suspend fun setDefaultVehicle(vehicleId: Long) {
    vehiclesFlow.value = vehiclesFlow.value.map { it.copy(isDefault = it.id == vehicleId) }
  }

  override suspend fun upsertStation(station: FuelStationEntity): Long {
    return if (station.id == 0L) {
      val id = nextStationId++
      stationsFlow.value = stationsFlow.value + station.copy(id = id)
      id
    } else {
      stationsFlow.value = stationsFlow.value.map { if (it.id == station.id) station else it }
      station.id
    }
  }

  override suspend fun findOrCreateStation(name: String, brand: String, area: String): Long {
    val trimmed = name.trim()
    val existing = stationsFlow.value.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
    if (existing != null) return existing.id
    return upsertStation(FuelStationEntity(name = trimmed, brand = brand.trim(), area = area.trim()))
  }

  override suspend fun deleteStation(station: FuelStationEntity) {
    stationsFlow.value = stationsFlow.value.filterNot { it.id == station.id }
  }

  override suspend fun addFuelLog(log: FuelLogEntity): Long {
    val id = if (log.id == 0L) nextLogId++ else log.id
    val inserted = log.copy(id = id)
    fuelLogsFlow.value = fuelLogsFlow.value + inserted
    syncVehicleOdometer(inserted.vehicleId, inserted.odometerKm)
    syncStationSnapshot(inserted)
    recalculateVehicleMileages(inserted.vehicleId)
    return id
  }

  override suspend fun updateFuelLog(log: FuelLogEntity) {
    fuelLogsFlow.value = fuelLogsFlow.value.map { if (it.id == log.id) log else it }
    syncVehicleOdometer(log.vehicleId, log.odometerKm)
    syncStationSnapshot(log)
    recalculateVehicleMileages(log.vehicleId)
  }

  override suspend fun deleteFuelLog(logId: Long) {
    val existing = fuelLogsFlow.value.firstOrNull { it.id == logId } ?: return
    fuelLogsFlow.value = fuelLogsFlow.value.filterNot { it.id == logId }
    recalculateVehicleMileages(existing.vehicleId)
  }

  override suspend fun recalculateVehicleMileages(vehicleId: Long) {
    val logs = fuelLogsFlow.value.filter { it.vehicleId == vehicleId }
    if (logs.isEmpty()) return
    val summary = MileageEngine.analyze(logs)
    val byLogId = summary.series.associate { it.logId to it.mileageKmPerL }
    fuelLogsFlow.value = fuelLogsFlow.value.map { log ->
      if (log.vehicleId == vehicleId) {
        log.copy(calculatedMileageKmPerL = byLogId[log.id])
      } else {
        log
      }
    }
  }

  override suspend fun addExpense(expense: ExpenseEntity): Long {
    val id = if (expense.id == 0L) nextExpenseId++ else expense.id
    expensesFlow.value = expensesFlow.value + expense.copy(id = id)
    expense.odometerKm?.let { syncVehicleOdometer(expense.vehicleId, it) }
    return id
  }

  override suspend fun deleteExpense(expenseId: Long) {
    expensesFlow.value = expensesFlow.value.filterNot { it.id == expenseId }
  }

  override suspend fun addReminder(reminder: ServiceReminderEntity): Long {
    val id = if (reminder.id == 0L) nextReminderId++ else reminder.id
    remindersFlow.value = remindersFlow.value + reminder.copy(id = id)
    return id
  }

  override suspend fun updateReminder(reminder: ServiceReminderEntity) {
    remindersFlow.value = remindersFlow.value.map { if (it.id == reminder.id) reminder else it }
  }

  override suspend fun deleteReminder(reminderId: Long) {
    remindersFlow.value = remindersFlow.value.filterNot { it.id == reminderId }
  }

  override suspend fun exportJsonBackup(): String = "{}"

  override suspend fun importJsonBackup(jsonString: String): Result<Int> = Result.success(0)

  override suspend fun exportCsv(): String =
    CsvExporter.export(
      vehicles = vehiclesFlow.value,
      stations = stationsFlow.value,
      logs = fuelLogsFlow.value,
      expenses = expensesFlow.value,
    )

  override suspend fun ensureDemoDataSeeded() = Unit

  private fun syncVehicleOdometer(vehicleId: Long, odometerKm: Double) {
    vehiclesFlow.value = vehiclesFlow.value.map { vehicle ->
      if (vehicle.id == vehicleId && odometerKm > vehicle.currentOdometerKm) {
        vehicle.copy(currentOdometerKm = odometerKm)
      } else {
        vehicle
      }
    }
  }

  private fun syncStationSnapshot(log: FuelLogEntity) {
    val stationId = log.stationId ?: return
    stationsFlow.value = stationsFlow.value.map { station ->
      if (station.id == stationId) {
        station.copy(
          lastPricePerLiter = log.pricePerLiterInr,
          lastDensityKgM3 = log.densityKgM3 ?: station.lastDensityKgM3,
        )
      } else {
        station
      }
    }
  }
}

/** Fake [OcrCoordinator] for deterministic ViewModel OCR unit tests. */
class FakeOcrCoordinator(
  var dispenserResult: DispenserOcrResult = DispenserOcrResult(),
  var odometerResult: OdometerOcrResult = OdometerOcrResult(),
  var shouldThrowOnDispenser: Boolean = false,
  var shouldThrowOnOdometer: Boolean = false,
) : OcrCoordinator {

  override val isAvailable: Boolean = true

  var lastDispenserUri: Uri? = null
  var lastOdometerUri: Uri? = null
  var lastPreviousOdometerKm: Double? = null

  override suspend fun recognizeDispenser(imageUri: Uri): DispenserOcrResult {
    lastDispenserUri = imageUri
    if (shouldThrowOnDispenser) error("Simulated dispenser OCR failure")
    return dispenserResult
  }

  override suspend fun recognizeOdometer(
    imageUri: Uri,
    previousOdometerKm: Double?,
  ): OdometerOcrResult {
    lastOdometerUri = imageUri
    lastPreviousOdometerKm = previousOdometerKm
    if (shouldThrowOnOdometer) error("Simulated odometer OCR failure")
    return odometerResult
  }
}
