package com.mileo.app.ui.state

import com.mileo.app.data.local.entity.ExpenseEntity
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.ServiceReminderEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.DensityGrade
import com.mileo.app.data.model.ExpenseCategory
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.VehicleType
import com.mileo.app.testing.FakeMileoRepository
import com.mileo.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MileoMainViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val baseTimeMs = 1_770_000_000_000L
  private val dayMs = 86_400_000L

  private val meteor = VehicleEntity(
    id = 1L,
    name = "Royal Enfield Meteor 350",
    registrationNumber = "KA 01 MG 4821",
    vehicleType = VehicleType.BIKE,
    fuelType = FuelType.PETROL,
    tankCapacityLiters = 15.0,
    currentOdometerKm = 1820.0,
    isDefault = true,
  )

  private val i20 = VehicleEntity(
    id = 2L,
    name = "Hyundai i20 Sportz",
    registrationNumber = "KA 05 NC 9012",
    vehicleType = VehicleType.CAR,
    fuelType = FuelType.PETROL,
    tankCapacityLiters = 37.0,
    currentOdometerKm = 18648.0,
    isDefault = false,
  )

  private val shellStation = FuelStationEntity(
    id = 10L,
    name = "Shell V-Power",
    brand = "Shell",
    area = "Koramangala",
    lastPricePerLiter = 109.85,
    lastDensityKgM3 = 739.8,
    userRating = 4.8f,
  )

  private val highwayStation = FuelStationEntity(
    id = 11L,
    name = "Highway Point",
    brand = "Independent",
    area = "ORR",
    lastPricePerLiter = 102.90,
    lastDensityKgM3 = 768.9,
    userRating = 2.5f,
  )

  private val sampleLogs = listOf(
    FuelLogEntity(1L, 1L, 10L, baseTimeMs - 20 * dayMs, 1000.0, 1000.0, 109.85, 9.10, 740.0, FillType.FULL_TANK),
    FuelLogEntity(2L, 1L, 10L, baseTimeMs - 10 * dayMs, 1420.0, 1098.5, 109.85, 10.00, 739.5, FillType.FULL_TANK),
    FuelLogEntity(3L, 1L, 11L, baseTimeMs - 2 * dayMs, 1820.0, 1029.0, 102.90, 10.00, 768.9, FillType.FULL_TANK),
    FuelLogEntity(4L, 2L, 10L, baseTimeMs - 15 * dayMs, 18200.0, 2880.0, 102.86, 28.00, 743.1, FillType.FULL_TANK),
    FuelLogEntity(5L, 2L, 10L, baseTimeMs - 5 * dayMs, 18648.0, 3075.8, 109.85, 28.00, 739.8, FillType.FULL_TANK),
  )

  private val sampleExpenses = listOf(
    ExpenseEntity(1L, 1L, ExpenseCategory.SERVICE, "Chain Clean", 1450.0, 1800.0, baseTimeMs - 3 * dayMs),
    ExpenseEntity(2L, 2L, ExpenseCategory.TOLL, "FASTag", 600.0, 18500.0, baseTimeMs - 4 * dayMs),
  )

  private val sampleReminders = listOf(
    ServiceReminderEntity(1L, 1L, "Periodic Service", dueOdometerKm = 3500.0, isCompleted = false),
    ServiceReminderEntity(2L, 2L, "Wheel Alignment", dueOdometerKm = 20000.0, isCompleted = false),
  )

  private fun createPopulatedRepo(): FakeMileoRepository = FakeMileoRepository(
    initialVehicles = listOf(meteor, i20),
    initialStations = listOf(highwayStation, shellStation),
    initialFuelLogs = sampleLogs,
    initialExpenses = sampleExpenses,
    initialReminders = sampleReminders,
  )

  @Test
  fun uiState_initiallyLoading_thenResolvesDefaultVehicleSummariesAndStationRatings() = runTest {
    val repo = createPopulatedRepo()
    val viewModel = MileoMainViewModel(repo)

    assertTrue(viewModel.uiState.value.isLoading)

    val loaded = viewModel.uiState.first { !it.isLoading }
    assertFalse(loaded.isLoading)
    assertEquals(meteor.id, loaded.activeVehicle?.id)
    assertEquals(listOf(3L, 2L, 1L), loaded.activeVehicleLogs.map { it.id })
    assertEquals(820.0, loaded.activeVehicleSummary.totalDistanceKm, 0.01)
    assertEquals(41.0, loaded.activeVehicleSummary.averageMileageKmPerL, 0.01)
    assertEquals(1, loaded.activeVehicleExpenses.size)
    assertEquals(1, loaded.activeVehicleReminders.size)

    assertEquals(2, loaded.ratedStations.size)
    assertEquals("Shell V-Power", loaded.ratedStations.first().station.name)
    assertEquals(DensityGrade.PURE_OPTIMAL, loaded.ratedStations.first().densityGrade)
  }

  @Test
  fun selectVehicle_switchesActiveLogsSummaryExpensesAndReminders() = runTest {
    val viewModel = MileoMainViewModel(createPopulatedRepo())
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.uiState.collect()
    }

    viewModel.selectVehicle(i20.id)

    val state = viewModel.uiState.first { !it.isLoading && it.activeVehicle?.id == i20.id }
    assertEquals(listOf(5L, 4L), state.activeVehicleLogs.map { it.id })
    assertEquals(448.0, state.activeVehicleSummary.totalDistanceKm, 0.01)
    assertEquals(16.0, state.activeVehicleSummary.averageMileageKmPerL, 0.01)
    assertEquals(listOf(2L), state.activeVehicleExpenses.map { it.id })
    assertEquals(listOf(2L), state.activeVehicleReminders.map { it.id })
  }

  @Test
  fun addVehicle_andDeleteVehicle_updatesSelectionAndRepository() = runTest {
    val repo = createPopulatedRepo()
    val viewModel = MileoMainViewModel(repo)
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.uiState.collect()
    }

    viewModel.addVehicle(
      name = "  Honda Activa 6G ",
      registrationNumber = " ka 03 ab 1234 ",
      vehicleType = VehicleType.SCOOTER,
      fuelType = FuelType.PETROL,
      tankCapacityLiters = 5.3,
      currentOdometerKm = 950.0,
      isDefault = false,
    )

    val afterAdd = viewModel.uiState.first { !it.isLoading && it.vehicles.size == 3 }
    val added = afterAdd.activeVehicle
    assertNotNull(added)
    assertEquals("Honda Activa 6G", added!!.name)
    assertEquals("KA 03 AB 1234", added.registrationNumber)

    viewModel.deleteVehicle(added)

    val afterDelete = viewModel.uiState.first { !it.isLoading && it.vehicles.size == 2 }
    assertEquals(meteor.id, afterDelete.activeVehicle?.id)
  }

  @Test
  fun updateStationUserRating_clampsRatingAndPersistsInRepository() = runTest {
    val repo = createPopulatedRepo()
    val viewModel = MileoMainViewModel(repo)
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.uiState.collect()
    }
    viewModel.uiState.first { !it.isLoading }

    viewModel.updateStationUserRating(highwayStation.id, 9.5f)

    val updated = repo.currentStations().first { it.id == highwayStation.id }
    assertEquals(5.0f, updated.userRating!!, 0.001f)
  }

  @Test
  fun toggleReminderCompleted_andDeleteFuelLog_updatesStateAndRepository() = runTest {
    val repo = createPopulatedRepo()
    val viewModel = MileoMainViewModel(repo)
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      viewModel.uiState.collect()
    }
    val initial = viewModel.uiState.first { !it.isLoading }
    val reminder = initial.activeVehicleReminders.first()
    assertFalse(reminder.isCompleted)

    viewModel.toggleReminderCompleted(reminder)
    assertTrue(repo.currentReminders().first { it.id == reminder.id }.isCompleted)

    viewModel.deleteFuelLog(3L)
    val afterLogDelete = viewModel.uiState.first { it.activeVehicleLogs.size == 2 }
    assertEquals(420.0, afterLogDelete.activeVehicleSummary.totalDistanceKm, 0.01)
  }

  @Test
  fun exportCsv_containsFuelLogsStationsAndExpensesSections() = runTest {
    val viewModel = MileoMainViewModel(createPopulatedRepo())
    val csv = viewModel.exportCsv().invoke()

    assertTrue(csv.contains("# FUEL LOGS"))
    assertTrue(csv.contains("# FUEL STATIONS"))
    assertTrue(csv.contains("# EXPENSES"))
    assertTrue(csv.contains("Royal Enfield Meteor 350"))
    assertTrue(csv.contains("Shell V-Power"))
    assertTrue(csv.contains("Chain Clean"))
  }
}
