package com.mileo.app.ui.scan

import android.content.ContextWrapper
import android.net.fakeFileUri
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.DensityGrade
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.VehicleType
import com.mileo.app.di.NoOpOcrCoordinator
import com.mileo.app.ocr.DispenserOcrResult
import com.mileo.app.ocr.OcrConfidence
import com.mileo.app.ocr.OdometerOcrResult
import com.mileo.app.testing.FakeMileoRepository
import com.mileo.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanFillViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val baseTimeMs = 1_770_000_000_000L

  private val meteor = VehicleEntity(
    id = 1L,
    name = "Royal Enfield Meteor 350",
    registrationNumber = "KA 01 MG 4821",
    vehicleType = VehicleType.BIKE,
    fuelType = FuelType.PETROL,
    tankCapacityLiters = 15.0,
    currentOdometerKm = 3245.0,
    isDefault = true,
  )

  private val cngCar = VehicleEntity(
    id = 2L,
    name = "Maruti WagonR CNG",
    registrationNumber = "KA 02 CN 2020",
    vehicleType = VehicleType.CAR,
    fuelType = FuelType.CNG,
    tankCapacityLiters = 12.0,
    currentOdometerKm = 10000.0,
    isDefault = false,
  )

  private val indianOilStation = FuelStationEntity(
    id = 1L,
    name = "IndianOil XP95 - Indiranagar",
    brand = "IndianOil",
    area = "Indiranagar",
  )

  private val shellStation = FuelStationEntity(
    id = 2L,
    name = "Shell V-Power - Koramangala",
    brand = "Shell",
    area = "Koramangala",
  )

  private val baselineFullLog = FuelLogEntity(
    id = 100L,
    vehicleId = meteor.id,
    stationId = indianOilStation.id,
    timestampEpochMs = baseTimeMs - 86_400_000L,
    odometerKm = 3245.0,
    totalAmountInr = 878.80,
    pricePerLiterInr = 109.85,
    liters = 8.00,
    densityKgM3 = 740.6,
    fillType = FillType.FULL_TANK,
  )

  @Test
  fun amountAndPriceAutoCalculateLiters_andEditingVolumeUpdatesAmount() = runTest {
    val repo = FakeMileoRepository(
      initialVehicles = listOf(meteor),
      initialStations = listOf(indianOilStation, shellStation),
    )
    val viewModel = ScanFillViewModel(
      repository = repo,
      ocrCoordinator = NoOpOcrCoordinator,
      initialVehicleId = meteor.id,
    )

    viewModel.onTotalAmountChanged("200")
    viewModel.onPricePerLiterChanged("110")

    val afterAmountAndPrice = viewModel.uiState.value
    assertEquals("200", afterAmountAndPrice.totalAmountText)
    assertEquals("110", afterAmountAndPrice.pricePerLiterText)
    assertEquals("1.82", afterAmountAndPrice.litersText)

    // Editing volume recalculates total amount from price per liter (2.50 * 110 = 275.00)
    viewModel.onLitersChanged("2.50")

    val afterVolumeEdit = viewModel.uiState.value
    assertEquals("2.50", afterVolumeEdit.litersText)
    assertEquals("275.00", afterVolumeEdit.totalAmountText)
  }

  @Test
  fun dispenserOcrAutoFill_populatesFuelFieldsDensityAndMatchesStationBrand() = runTest {
    val repo = FakeMileoRepository(
      initialVehicles = listOf(meteor),
      initialStations = listOf(indianOilStation, shellStation),
      initialFuelLogs = listOf(baselineFullLog),
    )
    val ocr = com.mileo.app.testing.FakeOcrCoordinator(
      dispenserResult = DispenserOcrResult(
        totalAmountInr = 1098.50,
        pricePerLiterInr = 109.85,
        liters = 10.00,
        densityKgM3 = 739.8,
        detectedBrand = "Shell",
        consistencyVerified = true,
        confidence = OcrConfidence.HIGH,
      ),
    )
    val viewModel = ScanFillViewModel(
      repository = repo,
      ocrCoordinator = ocr,
      initialVehicleId = meteor.id,
    )

    val uri = fakeFileUri("/scans/shell_dispenser.jpg")
    viewModel.onDispenserPhotoSelected(ContextWrapper(null), uri)

    val state = viewModel.uiState.first { !it.isDispenserOcrRunning && it.dispenserOcrResult != null }

    assertEquals("file:///scans/shell_dispenser.jpg", state.dispenserPhotoUri)
    assertEquals("1098.50", state.totalAmountText)
    assertEquals("109.85", state.pricePerLiterText)
    assertEquals("10.00", state.litersText)
    assertEquals("739.8", state.densityText)
    assertEquals(DensityGrade.PURE_OPTIMAL, state.densityGrade)
    assertEquals(shellStation.id, state.selectedStationId)
  }

  @Test
  fun odometerOcrAndManualEntry_computeLiveOdometerDeltaAndEstimatedMileage() = runTest {
    val repo = FakeMileoRepository(
      initialVehicles = listOf(meteor),
      initialStations = listOf(indianOilStation, shellStation),
      initialFuelLogs = listOf(baselineFullLog),
    )
    val ocr = com.mileo.app.testing.FakeOcrCoordinator(
      odometerResult = OdometerOcrResult(
        odometerKm = 3645.0,
        candidateReadings = listOf(3645.0),
        confidence = OcrConfidence.HIGH,
      ),
    )
    val viewModel = ScanFillViewModel(
      repository = repo,
      ocrCoordinator = ocr,
      initialVehicleId = meteor.id,
    )

    viewModel.onPricePerLiterChanged("100")
    viewModel.onLitersChanged("10.00")
    viewModel.onOdometerPhotoSelected(ContextWrapper(null), fakeFileUri("/scans/odo_3645.jpg"))

    val afterOcr = viewModel.uiState.first { !it.isOdometerOcrRunning && it.odometerOcrResult != null }
    assertEquals(3245.0, ocr.lastPreviousOdometerKm!!, 0.01)
    assertEquals("3645", afterOcr.odometerText)
    assertEquals(400.0, afterOcr.odometerDeltaKm!!, 0.01)
    assertEquals(40.0, afterOcr.estimatedMileageKmPerL!!, 0.01)
    assertFalse(afterOcr.isEstimatedPartialMileage)

    // Switch to ₹200 @ ₹110/L partial top-up and manually adjust odometer to +72.8 km
    viewModel.selectFillType(FillType.PARTIAL)
    viewModel.onTotalAmountChanged("200")
    viewModel.onPricePerLiterChanged("110")
    viewModel.onOdometerChanged("3317.8")

    val afterManual = viewModel.uiState.value
    assertEquals("1.82", afterManual.litersText)
    assertEquals(72.8, afterManual.odometerDeltaKm!!, 0.01)
    assertEquals(40.0, afterManual.estimatedMileageKmPerL!!, 0.01)
    assertTrue(afterManual.isEstimatedPartialMileage)
  }

  @Test
  fun saveFillUp_persistsFuelLogEntityThroughFakeRepository() = runTest {
    val repo = FakeMileoRepository(
      initialVehicles = listOf(meteor),
      initialStations = listOf(indianOilStation, shellStation),
      initialFuelLogs = listOf(baselineFullLog),
    )
    val ocr = com.mileo.app.testing.FakeOcrCoordinator(
      dispenserResult = DispenserOcrResult(
        totalAmountInr = 200.00,
        pricePerLiterInr = 110.00,
        liters = 1.82,
        densityKgM3 = 742.5,
        detectedBrand = "Shell",
        consistencyVerified = true,
        confidence = OcrConfidence.HIGH,
      ),
    )
    val viewModel = ScanFillViewModel(
      repository = repo,
      ocrCoordinator = ocr,
      initialVehicleId = meteor.id,
    )

    viewModel.onDispenserPhotoSelected(ContextWrapper(null), fakeFileUri("/scans/dispenser.jpg"))
    viewModel.uiState.first { !it.isDispenserOcrRunning && it.dispenserOcrResult != null }

    viewModel.selectFillType(FillType.PARTIAL)
    viewModel.onOdometerChanged("3317.8")
    viewModel.onNotesChanged("Quick ₹200 top-up")

    viewModel.saveFillUp()

    val savedState = viewModel.uiState.value
    assertTrue(savedState.savedSuccessfully)
    assertFalse(savedState.isSaving)
    assertNull(savedState.validationError)

    val persisted = repo.currentFuelLogs().firstOrNull { it.id != baselineFullLog.id }
    assertNotNull(persisted)
    assertEquals(meteor.id, persisted!!.vehicleId)
    assertEquals(shellStation.id, persisted.stationId)
    assertEquals(3317.8, persisted.odometerKm, 0.01)
    assertEquals(200.0, persisted.totalAmountInr, 0.01)
    assertEquals(110.0, persisted.pricePerLiterInr, 0.01)
    assertEquals(1.82, persisted.liters, 0.01)
    assertEquals(742.5, persisted.densityKgM3!!, 0.01)
    assertEquals(FillType.PARTIAL, persisted.fillType)
    assertEquals("Quick ₹200 top-up", persisted.notes)
    assertTrue(persisted.ocrSummary.contains("Shell"))
    assertEquals(3317.8, repo.currentVehicles().first().currentOdometerKm, 0.01)
  }

  @Test
  fun saveFillUp_validatesMissingFieldsAndAllowsNullDensityForCngVehicle() = runTest {
    val repo = FakeMileoRepository(
      initialVehicles = listOf(cngCar),
      initialStations = listOf(indianOilStation),
    )
    val viewModel = ScanFillViewModel(
      repository = repo,
      ocrCoordinator = NoOpOcrCoordinator,
      initialVehicleId = cngCar.id,
    )

    viewModel.saveFillUp()
    assertNotNull(viewModel.uiState.value.validationError)
    assertTrue(repo.currentFuelLogs().isEmpty())

    viewModel.onTotalAmountChanged("450")
    viewModel.onPricePerLiterChanged("90")
    viewModel.onOdometerChanged("10110")
    viewModel.saveFillUp()

    val savedState = viewModel.uiState.value
    assertTrue(savedState.savedSuccessfully)
    assertEquals(DensityGrade.UNKNOWN, savedState.densityGrade)

    val savedLog = repo.currentFuelLogs().single()
    assertNull(savedLog.densityKgM3)
    assertEquals(5.0, savedLog.liters, 0.01)
    assertTrue(savedLog.ocrSummary.contains("kg"))
  }

  @Test
  fun saveFillUp_persistsStationNameOverrideAndMissedPreviousFill_andStationSelectionClearsOverride() = runTest {
    val repo = FakeMileoRepository(
      initialVehicles = listOf(meteor),
      initialStations = listOf(indianOilStation, shellStation),
      initialFuelLogs = listOf(baselineFullLog),
    )
    val viewModel = ScanFillViewModel(
      repository = repo,
      ocrCoordinator = NoOpOcrCoordinator,
      initialVehicleId = meteor.id,
    )

    viewModel.onTotalAmountChanged("500")
    viewModel.onPricePerLiterChanged("100")
    viewModel.onOdometerChanged("3745")
    assertNotNull(viewModel.uiState.value.estimatedMileageKmPerL)

    viewModel.onToggleMissedPreviousFill(true)
    assertNull(viewModel.uiState.value.estimatedMileageKmPerL)

    viewModel.onStationNameOverrideChanged("Highway COCO Pump")
    assertNull(viewModel.uiState.value.selectedStationId)

    // Selecting a DB station chip clears stationNameOverride
    viewModel.selectStation(shellStation.id)
    assertEquals("", viewModel.uiState.value.stationNameOverride)
    assertEquals(shellStation.id, viewModel.uiState.value.selectedStationId)

    // Set manual override again and save
    viewModel.onStationNameOverrideChanged("Highway COCO Pump")
    viewModel.saveFillUp()

    val savedState = viewModel.uiState.value
    assertTrue(savedState.savedSuccessfully)

    val savedLog = repo.currentFuelLogs().first { it.id != baselineFullLog.id }
    assertTrue(savedLog.isMissedPreviousFill)
    assertEquals("Highway COCO Pump", savedLog.stationNameOverride)
    assertNull(savedLog.stationId)
  }
}
