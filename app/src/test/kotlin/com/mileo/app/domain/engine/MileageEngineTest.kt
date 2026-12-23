package com.mileo.app.domain.engine

import com.mileo.app.data.local.entity.ExpenseEntity
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.model.ExpenseCategory
import com.mileo.app.data.model.FillType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MileageEngineTest {

  private val baseTimeMs = 1_770_000_000_000L
  private val dayMs = 86_400_000L

  @Test
  fun analyze_emptyLogs_returnsZeroSummary() {
    val summary = MileageEngine.analyze(logs = emptyList(), nowEpochMs = baseTimeMs)
    assertEquals(0.0, summary.averageMileageKmPerL, 0.001)
    assertNull(summary.latestMileageKmPerL)
    assertNull(summary.highestPeak)
    assertNull(summary.lowestDrop)
    assertEquals(0.0, summary.totalDistanceKm, 0.001)
    assertTrue(summary.series.isEmpty())
  }

  @Test
  fun analyze_fullTankSpanWithIntermediatePartial_accumulatesLitersExactly() {
    val logs = listOf(
      FuelLogEntity(
        id = 1,
        vehicleId = 1,
        stationId = 1,
        timestampEpochMs = baseTimeMs - 10 * dayMs,
        odometerKm = 1000.0,
        totalAmountInr = 1000.0,
        pricePerLiterInr = 100.0,
        liters = 10.0,
        fillType = FillType.FULL_TANK,
      ),
      FuelLogEntity(
        id = 2,
        vehicleId = 1,
        stationId = 1,
        timestampEpochMs = baseTimeMs - 5 * dayMs,
        odometerKm = 1150.0,
        totalAmountInr = 200.0,
        pricePerLiterInr = 100.0,
        liters = 2.0,
        fillType = FillType.PARTIAL,
      ),
      FuelLogEntity(
        id = 3,
        vehicleId = 1,
        stationId = 2,
        timestampEpochMs = baseTimeMs,
        odometerKm = 1400.0,
        totalAmountInr = 800.0,
        pricePerLiterInr = 100.0,
        liters = 8.0,
        fillType = FillType.FULL_TANK,
      ),
    )

    val summary = MileageEngine.analyze(logs, nowEpochMs = baseTimeMs)
    assertEquals(1, summary.series.size)
    val point = summary.series.first()
    assertEquals(400.0, point.distanceDeltaKm, 0.001)
    assertEquals(10.0, point.litersUsed, 0.001)
    assertEquals(40.0, point.mileageKmPerL, 0.001)
    assertFalse(point.isEstimatedPartial)
    assertTrue(point.isHighestPeak)
    assertFalse(point.isLowestDrop)
    assertNull(summary.lowestDrop)
    assertEquals(40.0, summary.averageMileageKmPerL, 0.001)
  }

  @Test
  fun analyze_consecutivePartialFills_computesEstimatedPointsAndFlagsPeakAndDrop() {
    val logs = listOf(
      FuelLogEntity(
        id = 10,
        vehicleId = 1,
        stationId = 1,
        timestampEpochMs = baseTimeMs - 6 * dayMs,
        odometerKm = 2000.0,
        totalAmountInr = 200.0,
        pricePerLiterInr = 110.0,
        liters = 1.82,
        fillType = FillType.PARTIAL,
      ),
      FuelLogEntity(
        id = 11,
        vehicleId = 1,
        stationId = 2,
        timestampEpochMs = baseTimeMs - 3 * dayMs,
        odometerKm = 2080.0,
        totalAmountInr = 200.0,
        pricePerLiterInr = 110.0,
        liters = 2.0,
        fillType = FillType.PARTIAL,
      ),
      FuelLogEntity(
        id = 12,
        vehicleId = 1,
        stationId = 3,
        timestampEpochMs = baseTimeMs,
        odometerKm = 2134.0,
        totalAmountInr = 200.0,
        pricePerLiterInr = 110.0,
        liters = 2.0,
        fillType = FillType.PARTIAL,
      ),
    )

    val summary = MileageEngine.analyze(logs, nowEpochMs = baseTimeMs)
    assertEquals(2, summary.series.size)
    assertTrue(summary.series.all { it.isEstimatedPartial })
    assertEquals(40.0, summary.series[0].mileageKmPerL, 0.001)
    assertEquals(27.0, summary.series[1].mileageKmPerL, 0.001)
    assertEquals(11L, summary.highestPeak?.logId)
    assertEquals(12L, summary.lowestDrop?.logId)
  }

  @Test
  fun analyze_meteorDemoPattern_identifies42Point6PeakAnd26Point8Drop() {
    val logs = listOf(
      FuelLogEntity(1, 1, 1, baseTimeMs - 56 * dayMs, 1420.0, 977.17, 102.86, 9.50, 742.5, FillType.FULL_TANK),
      FuelLogEntity(2, 1, 3, baseTimeMs - 45 * dayMs, 1790.0, 993.60, 103.50, 9.60, 748.2, FillType.FULL_TANK),
      FuelLogEntity(3, 1, 2, baseTimeMs - 34 * dayMs, 2216.0, 1099.00, 109.90, 10.00, 736.4, FillType.FULL_TANK),
      FuelLogEntity(4, 1, 3, baseTimeMs - 23 * dayMs, 2285.0, 200.00, 103.63, 1.93, 746.0, FillType.PARTIAL),
      FuelLogEntity(5, 1, 1, baseTimeMs - 15 * dayMs, 2645.0, 948.52, 103.10, 9.20, 743.0, FillType.FULL_TANK),
      FuelLogEntity(6, 1, 4, baseTimeMs - 7 * dayMs, 2913.0, 1029.00, 102.90, 10.00, 768.9, FillType.FULL_TANK),
      FuelLogEntity(7, 1, 2, baseTimeMs, 3245.0, 878.80, 109.85, 8.00, 740.6, FillType.FULL_TANK),
    )
    val expenses = listOf(
      ExpenseEntity(
        id = 1,
        vehicleId = 1,
        category = ExpenseCategory.SERVICE,
        title = "Service",
        amountInr = 1450.0,
        timestampEpochMs = baseTimeMs,
      ),
    )

    val summary = MileageEngine.analyze(logs, expenses, nowEpochMs = baseTimeMs)
    assertEquals(5, summary.series.size)
    assertNotNull(summary.highestPeak)
    assertNotNull(summary.lowestDrop)
    assertEquals(42.6, summary.highestPeak!!.mileageKmPerL, 0.01)
    assertEquals(26.8, summary.lowestDrop!!.mileageKmPerL, 0.01)
    assertEquals(1825.0, summary.totalDistanceKm, 0.01)
    assertTrue(summary.totalCostPerKmInr > summary.avgCostPerKmInr)
  }

  @Test
  fun estimateTripCost_computesLitersAndInr() {
    val estimate = MileageEngine.estimateTripCost(
      distanceKm = 250.0,
      mileageKmPerL = 40.0,
      pricePerLiterInr = 104.0,
    )
    assertEquals(6.25, estimate.litersNeeded, 0.001)
    assertEquals(650.0, estimate.estimatedCostInr, 0.001)
  }

  @Test
  fun analyze_singleFillUp_returnsZeroDistanceAndEmptySeries() {
    val single = listOf(
      FuelLogEntity(
        id = 1L,
        vehicleId = 1L,
        stationId = 1L,
        timestampEpochMs = baseTimeMs,
        odometerKm = 1420.0,
        totalAmountInr = 200.0,
        pricePerLiterInr = 110.0,
        liters = 1.82,
        fillType = FillType.PARTIAL,
      ),
    )

    val summary = MileageEngine.analyze(single, nowEpochMs = baseTimeMs)
    assertTrue(summary.series.isEmpty())
    assertEquals(0.0, summary.totalDistanceKm, 0.001)
    assertEquals(0.0, summary.averageMileageKmPerL, 0.001)
    assertNull(summary.latestMileageKmPerL)
    assertNull(summary.highestPeak)
    assertNull(summary.lowestDrop)
    assertEquals(200.0, summary.totalFuelSpendInr, 0.001)
    assertEquals(1.82, summary.totalLiters, 0.001)
    assertEquals(110.0, summary.latestPricePerLiterInr!!, 0.001)
    assertEquals(0.0, summary.avgCostPerKmInr, 0.001)
    assertEquals(0.0, summary.totalCostPerKmInr, 0.001)
  }

  @Test
  fun analyze_200InrAt110PerLiterPartialTopUpsAfterFullTank_calculatesTrailingEstimates() {
    val logs = listOf(
      FuelLogEntity(1L, 1L, 1L, baseTimeMs - 10 * dayMs, 1000.0, 1100.0, 110.0, 10.0, 742.0, FillType.FULL_TANK),
      FuelLogEntity(2L, 1L, 1L, baseTimeMs - 5 * dayMs, 1072.8, 200.0, 110.0, 1.82, 743.0, FillType.PARTIAL),
      FuelLogEntity(3L, 1L, 2L, baseTimeMs, 1145.6, 200.0, 110.0, 1.82, 744.0, FillType.PARTIAL),
    )

    val summary = MileageEngine.analyze(logs, nowEpochMs = baseTimeMs)
    assertEquals(2, summary.series.size)
    assertTrue(summary.series.all { it.isEstimatedPartial })
    assertEquals(40.0, summary.series[0].mileageKmPerL, 0.01)
    assertEquals(40.0, summary.series[1].mileageKmPerL, 0.01)
    assertEquals(40.0, summary.averageMileageKmPerL, 0.01)
    assertNotNull(summary.highestPeak)
    assertNull(summary.lowestDrop)
  }

  @Test
  fun analyze_partialsBeforeFirstFullTankAnchor_doNotDistortFirstFullSpan() {
    val logs = listOf(
      FuelLogEntity(1L, 1L, 1L, baseTimeMs - 15 * dayMs, 1000.0, 200.0, 110.0, 1.82, fillType = FillType.PARTIAL),
      FuelLogEntity(2L, 1L, 1L, baseTimeMs - 10 * dayMs, 1080.0, 220.0, 110.0, 2.00, fillType = FillType.PARTIAL),
      FuelLogEntity(3L, 1L, 1L, baseTimeMs - 5 * dayMs, 1200.0, 1100.0, 110.0, 10.00, fillType = FillType.FULL_TANK),
      FuelLogEntity(4L, 1L, 2L, baseTimeMs, 1600.0, 1100.0, 110.0, 10.00, fillType = FillType.FULL_TANK),
    )

    val summary = MileageEngine.analyze(logs, nowEpochMs = baseTimeMs)
    assertEquals(2, summary.series.size)
    // First point is estimated partial at 1080 km (80 / 2.0 = 40.0)
    assertEquals(2L, summary.series[0].logId)
    assertTrue(summary.series[0].isEstimatedPartial)
    assertEquals(40.0, summary.series[0].mileageKmPerL, 0.01)
    // Second point is exact full span 1200 -> 1600 (400 / 10.0 = 40.0)
    assertEquals(4L, summary.series[1].logId)
    assertFalse(summary.series[1].isEstimatedPartial)
    assertEquals(40.0, summary.series[1].mileageKmPerL, 0.01)
  }

  @Test
  fun estimateTripCost_nonPositiveInputs_returnsZerosSafely() {
    val zeroDist = MileageEngine.estimateTripCost(distanceKm = 0.0, mileageKmPerL = 40.0, pricePerLiterInr = 110.0)
    assertEquals(0.0, zeroDist.litersNeeded, 0.001)
    assertEquals(0.0, zeroDist.estimatedCostInr, 0.001)

    val zeroMileage = MileageEngine.estimateTripCost(distanceKm = 100.0, mileageKmPerL = 0.0, pricePerLiterInr = 110.0)
    assertEquals(0.0, zeroMileage.litersNeeded, 0.001)
    assertEquals(0.0, zeroMileage.estimatedCostInr, 0.001)
  }

  @Test
  fun analyze_isMissedPreviousFill_breaksSpanAndPreservesSpendAndLiters() {
    val logs = listOf(
      FuelLogEntity(1L, 1L, 1L, baseTimeMs - 20 * dayMs, 1000.0, 1000.0, 100.0, 10.0, fillType = FillType.FULL_TANK),
      FuelLogEntity(2L, 1L, 1L, baseTimeMs - 15 * dayMs, 1400.0, 1000.0, 100.0, 10.0, fillType = FillType.FULL_TANK),
      // Missed a fill between 1400 and 2200 -> should break span and NOT emit point for log 3
      FuelLogEntity(
        id = 3L,
        vehicleId = 1L,
        stationId = 1L,
        timestampEpochMs = baseTimeMs - 10 * dayMs,
        odometerKm = 2200.0,
        totalAmountInr = 1200.0,
        pricePerLiterInr = 100.0,
        liters = 12.0,
        fillType = FillType.FULL_TANK,
        isMissedPreviousFill = true,
      ),
      // Next full tank at 2600 uses log 3 as new anchor: 400 / 10 = 40.0
      FuelLogEntity(4L, 1L, 1L, baseTimeMs, 2600.0, 1000.0, 100.0, 10.0, fillType = FillType.FULL_TANK),
    )

    val summary = MileageEngine.analyze(logs, nowEpochMs = baseTimeMs)
    assertEquals(2, summary.series.size)
    assertEquals(listOf(2L, 4L), summary.series.map { it.logId })
    assertEquals(40.0, summary.series[0].mileageKmPerL, 0.01)
    assertEquals(40.0, summary.series[1].mileageKmPerL, 0.01)
    // All 4 logs' spend and liters must still be included
    assertEquals(4200.0, summary.totalFuelSpendInr, 0.01)
    assertEquals(42.0, summary.totalLiters, 0.01)
  }

  @Test
  fun monthlyBreakdown_and_monthFilters_aggregateChronologically() {
    val logs = listOf(
      FuelLogEntity(1L, 1L, 1L, baseTimeMs - 40 * dayMs, 1000.0, 1000.0, 100.0, 10.0, fillType = FillType.FULL_TANK),
      FuelLogEntity(2L, 1L, 1L, baseTimeMs - 60_000L, 1400.0, 1500.0, 100.0, 15.0, fillType = FillType.FULL_TANK),
      FuelLogEntity(3L, 1L, 1L, baseTimeMs, 1800.0, 500.0, 100.0, 5.0, fillType = FillType.PARTIAL),
    )
    val expenses = listOf(
      ExpenseEntity(1L, 1L, ExpenseCategory.SERVICE, "Oil", 800.0, 1400.0, baseTimeMs),
    )

    val breakdown = MileageEngine.monthlyBreakdown(logs, expenses)
    assertEquals(2, breakdown.size)
    assertTrue(breakdown[0].yearMonth.isBefore(breakdown[1].yearMonth))
    assertEquals(1000.0, breakdown[0].fuelSpendInr, 0.01)
    assertEquals(0.0, breakdown[0].expenseSpendInr, 0.01)
    assertEquals(2000.0, breakdown[1].fuelSpendInr, 0.01)
    assertEquals(800.0, breakdown[1].expenseSpendInr, 0.01)
    assertEquals(2800.0, breakdown[1].totalSpendInr, 0.01)

    val months = MileageEngine.availableMonths(logs)
    assertEquals(2, months.size)
    assertTrue(months[0].isAfter(months[1]))
    assertEquals(2, MileageEngine.filterByMonth(logs, months[0]).size)
    assertEquals(3, MileageEngine.filterByMonth(logs, null).size)
  }
}
