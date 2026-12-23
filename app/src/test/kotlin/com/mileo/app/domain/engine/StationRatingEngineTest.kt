package com.mileo.app.domain.engine

import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.DensityGrade
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.VehicleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StationRatingEngineTest {

  @Test
  fun evaluateDensityGrade_classifiesBisRangesCorrectly() {
    assertEquals(DensityGrade.PURE_OPTIMAL, StationRatingEngine.evaluateDensityGrade(742.0, FuelType.PETROL))
    assertEquals(DensityGrade.ACCEPTABLE, StationRatingEngine.evaluateDensityGrade(768.9, FuelType.PETROL))
    assertEquals(DensityGrade.SUSPECT_LOW, StationRatingEngine.evaluateDensityGrade(715.0, FuelType.PETROL))
    assertEquals(DensityGrade.SUSPECT_HIGH, StationRatingEngine.evaluateDensityGrade(780.0, FuelType.PETROL))
    assertEquals(DensityGrade.PURE_OPTIMAL, StationRatingEngine.evaluateDensityGrade(828.0, FuelType.DIESEL))
    assertEquals(DensityGrade.UNKNOWN, StationRatingEngine.evaluateDensityGrade(null, FuelType.PETROL))
    assertEquals(DensityGrade.UNKNOWN, StationRatingEngine.evaluateDensityGrade(740.0, FuelType.CNG))
  }

  @Test
  fun rateStations_ranksOptimalHighMileageStationFirstAndLowYieldLast() {
    val vehicle = VehicleEntity(
      id = 1L,
      name = "Meteor 350",
      registrationNumber = "KA 01 MG 4821",
      vehicleType = VehicleType.BIKE,
      fuelType = FuelType.PETROL,
      tankCapacityLiters = 15.0,
      currentOdometerKm = 3000.0,
    )
    val shell = FuelStationEntity(id = 1L, name = "Shell V-Power", brand = "Shell", area = "Koramangala", userRating = 4.8f)
    val highway = FuelStationEntity(id = 2L, name = "Highway Point", brand = "Ind", area = "ORR", userRating = 2.5f)

    val now = 1_770_000_000_000L
    val day = 86_400_000L
    val logs = listOf(
      FuelLogEntity(1L, 1L, 1L, now - 20 * day, 1000.0, 1000.0, 109.9, 9.1, 740.0, FillType.FULL_TANK),
      FuelLogEntity(2L, 1L, 1L, now - 10 * day, 1426.0, 1099.0, 109.9, 10.0, 738.0, FillType.FULL_TANK),
      FuelLogEntity(3L, 1L, 2L, now - 1 * day, 1694.0, 1029.0, 102.9, 10.0, 768.9, FillType.FULL_TANK),
    )

    val summary = MileageEngine.analyze(logs, nowEpochMs = now)
    val pointsByLogId = summary.series.associateBy { it.logId }

    val ranked = StationRatingEngine.rateStations(
      stations = listOf(highway, shell),
      allLogs = logs,
      analyzedPointsByLogId = pointsByLogId,
      vehiclesById = mapOf(vehicle.id to vehicle),
    )

    assertEquals(2, ranked.size)
    assertEquals("Shell V-Power", ranked.first().station.name)
    assertEquals(DensityGrade.PURE_OPTIMAL, ranked.first().densityGrade)
    assertEquals("Highway Point", ranked.last().station.name)
    assertTrue(ranked.first().compositeScore > ranked.last().compositeScore)
  }

  @Test
  fun evaluateDensityGrade_coversPowerPetrolAndDieselBoundaries() {
    assertEquals(DensityGrade.PURE_OPTIMAL, StationRatingEngine.evaluateDensityGrade(735.0, FuelType.POWER_PETROL))
    assertEquals(DensityGrade.ACCEPTABLE, StationRatingEngine.evaluateDensityGrade(725.0, FuelType.POWER_PETROL))
    assertEquals(DensityGrade.SUSPECT_HIGH, StationRatingEngine.evaluateDensityGrade(776.0, FuelType.POWER_PETROL))

    assertEquals(DensityGrade.SUSPECT_LOW, StationRatingEngine.evaluateDensityGrade(809.9, FuelType.DIESEL))
    assertEquals(DensityGrade.ACCEPTABLE, StationRatingEngine.evaluateDensityGrade(815.0, FuelType.DIESEL))
    assertEquals(DensityGrade.PURE_OPTIMAL, StationRatingEngine.evaluateDensityGrade(830.0, FuelType.DIESEL))
    assertEquals(DensityGrade.SUSPECT_HIGH, StationRatingEngine.evaluateDensityGrade(845.1, FuelType.DIESEL))
  }

  @Test
  fun rateStations_cngVehicleWithNullDensity_returnsUnknownDensityAndValidScore() {
    val cngVehicle = VehicleEntity(
      id = 10L,
      name = "WagonR CNG",
      registrationNumber = "DL 01 CN 7788",
      vehicleType = VehicleType.CAR,
      fuelType = FuelType.CNG,
      tankCapacityLiters = 12.0,
      currentOdometerKm = 10400.0,
    )
    val cngPump = FuelStationEntity(
      id = 10L,
      name = "IGL CNG Station",
      brand = "IGL",
      area = "Indraprastha",
      lastPricePerLiter = 76.5,
      lastDensityKgM3 = null,
      userRating = 4.2f,
    )

    val now = 1_770_000_000_000L
    val day = 86_400_000L
    val logs = listOf(
      FuelLogEntity(1L, 10L, 10L, now - 5 * day, 10000.0, 765.0, 76.5, 10.0, null, FillType.FULL_TANK),
      FuelLogEntity(2L, 10L, 10L, now, 10260.0, 765.0, 76.5, 10.0, null, FillType.FULL_TANK),
    )

    val summary = MileageEngine.analyze(logs, nowEpochMs = now)
    val ranked = StationRatingEngine.rateStations(
      stations = listOf(cngPump),
      allLogs = logs,
      analyzedPointsByLogId = summary.series.associateBy { it.logId },
      vehiclesById = mapOf(cngVehicle.id to cngVehicle),
    )

    assertEquals(1, ranked.size)
    val rated = ranked.single()
    assertEquals(DensityGrade.UNKNOWN, rated.densityGrade)
    assertEquals(null, rated.avgDensityKgM3)
    assertEquals(26.0, rated.avgDeliveredMileageKmPerL!!, 0.01)
    assertTrue(rated.compositeScore in 1.0..5.0)
    assertEquals("Verified", rated.badgeText)
  }

  @Test
  fun rateStations_unvisitedAndSuspectAndLowYieldStations_emitExpectedBadges() {
    val vehicle = VehicleEntity(
      id = 1L,
      name = "Meteor 350",
      registrationNumber = "KA 01 MG 4821",
      vehicleType = VehicleType.BIKE,
      fuelType = FuelType.PETROL,
      tankCapacityLiters = 15.0,
      currentOdometerKm = 2000.0,
    )
    val unvisited = FuelStationEntity(id = 1L, name = "Fresh Pump", brand = "BPCL", area = "HSR")
    val suspectPump = FuelStationEntity(id = 2L, name = "Adulterated Pump", brand = "Ind", area = "Road", userRating = 3.0f)
    val lowYieldPump = FuelStationEntity(id = 3L, name = "Weak Yield Pump", brand = "HPCL", area = "Ring", userRating = 3.5f)
    val topPump = FuelStationEntity(id = 4L, name = "Top Pump", brand = "Shell", area = "City", userRating = 4.9f)

    val now = 1_770_000_000_000L
    val day = 86_400_000L
    val logs = listOf(
      FuelLogEntity(1L, 1L, 4L, now - 30 * day, 1000.0, 1000.0, 100.0, 10.0, 742.0, FillType.FULL_TANK),
      FuelLogEntity(2L, 1L, 4L, now - 20 * day, 1500.0, 1000.0, 100.0, 10.0, 742.0, FillType.FULL_TANK),
      FuelLogEntity(3L, 1L, 2L, now - 10 * day, 1850.0, 1000.0, 100.0, 10.0, 710.0, FillType.FULL_TANK),
      FuelLogEntity(4L, 1L, 3L, now, 2090.0, 1000.0, 100.0, 10.0, 765.0, FillType.FULL_TANK),
    )

    val summary = MileageEngine.analyze(logs, nowEpochMs = now)
    val ranked = StationRatingEngine.rateStations(
      stations = listOf(unvisited, suspectPump, lowYieldPump, topPump),
      allLogs = logs,
      analyzedPointsByLogId = summary.series.associateBy { it.logId },
      vehiclesById = mapOf(vehicle.id to vehicle),
    )

    val byId = ranked.associateBy { it.station.id }
    assertEquals("New Station", byId[1L]!!.badgeText)
    assertEquals("Density Alert", byId[2L]!!.badgeText)
    assertEquals("Low Yield", byId[3L]!!.badgeText)
    assertEquals("Top Performer", byId[4L]!!.badgeText)
    assertTrue(StationRatingEngine.rateStations(emptyList(), logs, emptyMap(), emptyMap()).isEmpty())
  }

  @Test
  fun fuelTypeEv_hasKwhUnitsAndUnknownDensity() {
    assertEquals("kWh", FuelType.EV.unit)
    assertEquals("km/kWh", FuelType.EV.mileageUnit)
    assertEquals("km/kg", FuelType.CNG.mileageUnit)
    assertEquals("km/L", FuelType.PETROL.mileageUnit)
    assertEquals(DensityGrade.UNKNOWN, StationRatingEngine.evaluateDensityGrade(740.0, FuelType.EV))
  }
}
