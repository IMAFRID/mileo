package com.mileo.app.domain.engine

import com.mileo.app.data.local.entity.ExpenseEntity
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.model.FillType
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Single computed fuel-efficiency data point derived from a [FuelLogEntity].
 *
 * @property isEstimatedPartial True when computed from an unclosed partial fill rather than a
 *   full-tank-to-full-tank span.
 * @property isHighestPeak True for the single highest mileage point in the analyzed series.
 * @property isLowestDrop True for the single lowest mileage point when at least two distinct
 *   mileage readings exist.
 */
data class MileageSeriesPoint(
  val logId: Long,
  val timestampEpochMs: Long,
  val odometerKm: Double,
  val distanceDeltaKm: Double,
  val litersUsed: Double,
  val mileageKmPerL: Double,
  val pricePerLiterInr: Double,
  val totalAmountInr: Double,
  val densityKgM3: Double?,
  val stationId: Long?,
  val isEstimatedPartial: Boolean,
  val isHighestPeak: Boolean,
  val isLowestDrop: Boolean,
)

/** Aggregated fuel efficiency and cost-of-ownership metrics for a single vehicle. */
data class VehicleMileageSummary(
  val averageMileageKmPerL: Double,
  val latestMileageKmPerL: Double?,
  val highestPeak: MileageSeriesPoint?,
  val lowestDrop: MileageSeriesPoint?,
  val totalDistanceKm: Double,
  val totalFuelSpendInr: Double,
  val totalLiters: Double,
  val avgCostPerKmInr: Double,
  val latestPricePerLiterInr: Double?,
  val thisMonthSpendInr: Double,
  val totalExpenseSpendInr: Double,
  val totalCostPerKmInr: Double,
  val series: List<MileageSeriesPoint>,
)

/** Estimated fuel quantity and INR outlay for a planned trip. */
data class TripCostEstimate(
  val distanceKm: Double,
  val mileageKmPerL: Double,
  val pricePerLiterInr: Double,
  val litersNeeded: Double,
  val estimatedCostInr: Double,
)

/** Monthly fuel and non-fuel ownership spend breakdown. */
data class MonthlySpendBreakdown(
  val monthLabel: String,
  val yearMonth: YearMonth,
  val fuelSpendInr: Double,
  val expenseSpendInr: Double,
  val totalSpendInr: Double,
)

/**
 * Pure-Kotlin fuel efficiency and ownership cost calculation engine.
 *
 * Calculation rules:
 * 1. Logs are sorted ascending by `odometerKm`, then `timestampEpochMs`, then `id`.
 * 2. **Full-tank spans (exact):** Between two consecutive [FillType.FULL_TANK] logs, any
 *    intermediate [FillType.PARTIAL] fill liters are accumulated. When the closing
 *    [FillType.FULL_TANK] arrives, `mileage = (currentOdo - anchorOdo) / (accumulatedPartialLiters + currentLiters)`
 *    with `isEstimatedPartial = false`.
 * 3. **Unclosed partial fills (estimated):** For [FillType.PARTIAL] fills that are not yet closed
 *    by a subsequent [FillType.FULL_TANK] span (including trailing partials after the last full
 *    tank, or users who exclusively log partial fills), if `deltaOdo = currentOdo - previousLogOdo > 0`
 *    and `current.liters > 0`, a segment estimate `deltaOdo / current.liters` is emitted with
 *    `isEstimatedPartial = true`.
 * 4. **Peak & Drop flags:** Within the resulting series, the single maximum point is flagged
 *    `isHighestPeak = true`. When `series.size >= 2` and `min < max`, the single minimum point
 *    is flagged `isLowestDrop = true`.
 */
object MileageEngine {

  fun analyze(
    logs: List<FuelLogEntity>,
    expenses: List<ExpenseEntity> = emptyList(),
    nowEpochMs: Long = System.currentTimeMillis(),
  ): VehicleMileageSummary {
    val totalExpenseSpendInr = expenses.sumOf { it.amountInr.coerceAtLeast(0.0) }
    val zone = ZoneId.systemDefault()
    val currentMonth = YearMonth.from(Instant.ofEpochMilli(nowEpochMs).atZone(zone))
    val thisMonthExpenses = expenses
      .filter { isInMonth(it.timestampEpochMs, currentMonth, zone) }
      .sumOf { it.amountInr.coerceAtLeast(0.0) }

    if (logs.isEmpty()) {
      return VehicleMileageSummary(
        averageMileageKmPerL = 0.0,
        latestMileageKmPerL = null,
        highestPeak = null,
        lowestDrop = null,
        totalDistanceKm = 0.0,
        totalFuelSpendInr = 0.0,
        totalLiters = 0.0,
        avgCostPerKmInr = 0.0,
        latestPricePerLiterInr = null,
        thisMonthSpendInr = thisMonthExpenses,
        totalExpenseSpendInr = totalExpenseSpendInr,
        totalCostPerKmInr = 0.0,
        series = emptyList(),
      )
    }

    val sorted = logs.sortedWith(
      compareBy<FuelLogEntity> { it.odometerKm }
        .thenBy { it.timestampEpochMs }
        .thenBy { it.id },
    )

    val rawPoints = buildRawSeries(sorted)
    val flaggedSeries = flagPeakAndDrop(rawPoints)

    val totalDistanceKm = if (sorted.size >= 2) {
      (sorted.last().odometerKm - sorted.first().odometerKm).coerceAtLeast(0.0)
    } else {
      0.0
    }
    val totalFuelSpendInr = sorted.sumOf { it.totalAmountInr.coerceAtLeast(0.0) }
    val totalLiters = sorted.sumOf { it.liters.coerceAtLeast(0.0) }
    val thisMonthFuel = sorted
      .filter { isInMonth(it.timestampEpochMs, currentMonth, zone) }
      .sumOf { it.totalAmountInr.coerceAtLeast(0.0) }

    val coveredDistance = flaggedSeries.sumOf { it.distanceDeltaKm }
    val coveredLiters = flaggedSeries.sumOf { it.litersUsed }
    val averageMileageKmPerL = if (coveredLiters > 0.0) coveredDistance / coveredLiters else 0.0

    val avgCostPerKmInr = if (totalDistanceKm > 0.0) totalFuelSpendInr / totalDistanceKm else 0.0
    val totalCostPerKmInr = if (totalDistanceKm > 0.0) {
      (totalFuelSpendInr + totalExpenseSpendInr) / totalDistanceKm
    } else {
      0.0
    }

    return VehicleMileageSummary(
      averageMileageKmPerL = averageMileageKmPerL,
      latestMileageKmPerL = flaggedSeries.lastOrNull()?.mileageKmPerL,
      highestPeak = flaggedSeries.firstOrNull { it.isHighestPeak },
      lowestDrop = flaggedSeries.firstOrNull { it.isLowestDrop },
      totalDistanceKm = totalDistanceKm,
      totalFuelSpendInr = totalFuelSpendInr,
      totalLiters = totalLiters,
      avgCostPerKmInr = avgCostPerKmInr,
      latestPricePerLiterInr = sorted.lastOrNull()?.pricePerLiterInr,
      thisMonthSpendInr = thisMonthFuel + thisMonthExpenses,
      totalExpenseSpendInr = totalExpenseSpendInr,
      totalCostPerKmInr = totalCostPerKmInr,
      series = flaggedSeries,
    )
  }

  fun estimateTripCost(
    distanceKm: Double,
    mileageKmPerL: Double,
    pricePerLiterInr: Double,
  ): TripCostEstimate {
    if (distanceKm <= 0.0 || mileageKmPerL <= 0.0 || pricePerLiterInr < 0.0) {
      return TripCostEstimate(
        distanceKm = distanceKm.coerceAtLeast(0.0),
        mileageKmPerL = mileageKmPerL.coerceAtLeast(0.0),
        pricePerLiterInr = pricePerLiterInr.coerceAtLeast(0.0),
        litersNeeded = 0.0,
        estimatedCostInr = 0.0,
      )
    }
    val litersNeeded = distanceKm / mileageKmPerL
    val estimatedCostInr = litersNeeded * pricePerLiterInr
    return TripCostEstimate(
      distanceKm = distanceKm,
      mileageKmPerL = mileageKmPerL,
      pricePerLiterInr = pricePerLiterInr,
      litersNeeded = litersNeeded,
      estimatedCostInr = estimatedCostInr,
    )
  }

  /** Aggregates fuel and expense spend per calendar month, sorted chronologically. */
  fun monthlyBreakdown(
    logs: List<FuelLogEntity>,
    expenses: List<ExpenseEntity>,
  ): List<MonthlySpendBreakdown> {
    if (logs.isEmpty() && expenses.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val labelFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

    val fuelByMonth = logs.groupBy {
      YearMonth.from(Instant.ofEpochMilli(it.timestampEpochMs).atZone(zone))
    }
    val expenseByMonth = expenses.groupBy {
      YearMonth.from(Instant.ofEpochMilli(it.timestampEpochMs).atZone(zone))
    }

    val allMonths = (fuelByMonth.keys + expenseByMonth.keys).toSortedSet()
    return allMonths.map { ym ->
      val fuelSpend = fuelByMonth[ym]?.sumOf { it.totalAmountInr.coerceAtLeast(0.0) } ?: 0.0
      val expenseSpend = expenseByMonth[ym]?.sumOf { it.amountInr.coerceAtLeast(0.0) } ?: 0.0
      MonthlySpendBreakdown(
        monthLabel = ym.format(labelFormatter),
        yearMonth = ym,
        fuelSpendInr = fuelSpend,
        expenseSpendInr = expenseSpend,
        totalSpendInr = fuelSpend + expenseSpend,
      )
    }
  }

  /** Returns distinct months present in [logs], sorted descending (most recent first). */
  fun availableMonths(logs: List<FuelLogEntity>): List<YearMonth> {
    val zone = ZoneId.systemDefault()
    return logs
      .map { YearMonth.from(Instant.ofEpochMilli(it.timestampEpochMs).atZone(zone)) }
      .distinct()
      .sortedDescending()
  }

  /** Filters [logs] to those falling within [yearMonth], or returns all [logs] if null. */
  fun filterByMonth(logs: List<FuelLogEntity>, yearMonth: YearMonth?): List<FuelLogEntity> {
    if (yearMonth == null) return logs
    val zone = ZoneId.systemDefault()
    return logs.filter { isInMonth(it.timestampEpochMs, yearMonth, zone) }
  }

  private fun buildRawSeries(sorted: List<FuelLogEntity>): List<MileageSeriesPoint> {
    val points = mutableListOf<MileageSeriesPoint>()
    var fullAnchor: FuelLogEntity? = null
    val pendingPartials = mutableListOf<Pair<Int, FuelLogEntity>>()

    sorted.forEachIndexed { index, log ->
      if (log.isMissedPreviousFill) {
        if (pendingPartials.isNotEmpty()) {
          emitEstimatedPartials(pendingPartials, sorted, points)
          pendingPartials.clear()
        }
        fullAnchor = if (log.fillType == FillType.FULL_TANK) log else null
        return@forEachIndexed
      }
      if (log.fillType == FillType.FULL_TANK) {
        val anchor = fullAnchor
        if (anchor != null) {
          val spanDistance = log.odometerKm - anchor.odometerKm
          val spanLiters =
            pendingPartials.sumOf { it.second.liters.coerceAtLeast(0.0) } +
              log.liters.coerceAtLeast(0.0)
          if (spanDistance > 0.0 && spanLiters > 0.0) {
            points.add(
              toPoint(
                log = log,
                distanceDeltaKm = spanDistance,
                litersUsed = spanLiters,
                isEstimatedPartial = false,
              ),
            )
          }
          pendingPartials.clear()
        } else if (pendingPartials.isNotEmpty()) {
          // Partials logged before the very first full-tank anchor have no closing full span.
          emitEstimatedPartials(pendingPartials, sorted, points)
          pendingPartials.clear()
        }
        fullAnchor = log
      } else {
        pendingPartials.add(index to log)
      }
    }

    if (pendingPartials.isNotEmpty()) {
      emitEstimatedPartials(pendingPartials, sorted, points)
    }

    return points.sortedWith(
      compareBy<MileageSeriesPoint> { it.odometerKm }
        .thenBy { it.timestampEpochMs }
        .thenBy { it.logId },
    )
  }

  private fun emitEstimatedPartials(
    pendingPartials: List<Pair<Int, FuelLogEntity>>,
    sorted: List<FuelLogEntity>,
    out: MutableList<MileageSeriesPoint>,
  ) {
    for ((index, partial) in pendingPartials) {
      val previous = sorted.getOrNull(index - 1) ?: continue
      val deltaOdo = partial.odometerKm - previous.odometerKm
      if (deltaOdo > 0.0 && partial.liters > 0.0) {
        out.add(
          toPoint(
            log = partial,
            distanceDeltaKm = deltaOdo,
            litersUsed = partial.liters,
            isEstimatedPartial = true,
          ),
        )
      }
    }
  }

  private fun toPoint(
    log: FuelLogEntity,
    distanceDeltaKm: Double,
    litersUsed: Double,
    isEstimatedPartial: Boolean,
  ): MileageSeriesPoint =
    MileageSeriesPoint(
      logId = log.id,
      timestampEpochMs = log.timestampEpochMs,
      odometerKm = log.odometerKm,
      distanceDeltaKm = distanceDeltaKm,
      litersUsed = litersUsed,
      mileageKmPerL = distanceDeltaKm / litersUsed,
      pricePerLiterInr = log.pricePerLiterInr,
      totalAmountInr = log.totalAmountInr,
      densityKgM3 = log.densityKgM3,
      stationId = log.stationId,
      isEstimatedPartial = isEstimatedPartial,
      isHighestPeak = false,
      isLowestDrop = false,
    )

  private fun flagPeakAndDrop(points: List<MileageSeriesPoint>): List<MileageSeriesPoint> {
    if (points.isEmpty()) return points

    var maxIndex = 0
    var minIndex = 0
    for (i in 1 until points.size) {
      val curr = points[i]
      val currentMax = points[maxIndex]
      if (curr.mileageKmPerL > currentMax.mileageKmPerL ||
        (curr.mileageKmPerL == currentMax.mileageKmPerL && curr.timestampEpochMs > currentMax.timestampEpochMs)
      ) {
        maxIndex = i
      }
      val currentMin = points[minIndex]
      if (curr.mileageKmPerL < currentMin.mileageKmPerL ||
        (curr.mileageKmPerL == currentMin.mileageKmPerL && curr.timestampEpochMs > currentMin.timestampEpochMs)
      ) {
        minIndex = i
      }
    }

    val hasDistinctDrop =
      points.size >= 2 && points[minIndex].mileageKmPerL < points[maxIndex].mileageKmPerL

    return points.mapIndexed { index, point ->
      point.copy(
        isHighestPeak = index == maxIndex,
        isLowestDrop = hasDistinctDrop && index == minIndex,
      )
    }
  }

  private fun isInMonth(epochMs: Long, targetMonth: YearMonth, zone: ZoneId): Boolean {
    val month = YearMonth.from(Instant.ofEpochMilli(epochMs).atZone(zone))
    return month == targetMonth
  }
}
