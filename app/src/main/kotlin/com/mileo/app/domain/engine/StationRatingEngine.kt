package com.mileo.app.domain.engine

import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.DensityGrade
import com.mileo.app.data.model.FuelType
import kotlin.math.abs
import kotlin.math.roundToInt

/** Ranked fuel station evaluation combining BIS density compliance, delivered mileage, and user rating. */
data class RatedFuelStation(
  val station: FuelStationEntity,
  val compositeScore: Double,
  val densityGrade: DensityGrade,
  val avgDensityKgM3: Double?,
  val avgDeliveredMileageKmPerL: Double?,
  val mileageVsOverallPercent: Double?,
  val visitCount: Int,
  val totalSpendInr: Double,
  val lastVisitedEpochMs: Long?,
  val badgeText: String,
  val recommendationNote: String,
)

/**
 * Pure-Kotlin BIS density & station ranking engine.
 *
 * Ranks fuel stations on a 1.0–5.0 composite scale weighted by:
 * - **45%** BIS fuel density conformance
 * - **40%** Realized mileage vs each vehicle's overall average
 * - **15%** User station rating
 */
object StationRatingEngine {

  private const val WEIGHT_DENSITY = 0.45
  private const val WEIGHT_MILEAGE = 0.40
  private const val WEIGHT_USER_RATING = 0.15

  fun evaluateDensityGrade(densityKgM3: Double?, fuelType: FuelType): DensityGrade {
    val minBis = fuelType.minDensityKgM3
    val maxBis = fuelType.maxDensityKgM3
    if (densityKgM3 == null || minBis == null || maxBis == null) {
      return DensityGrade.UNKNOWN
    }
    if (densityKgM3 < minBis) return DensityGrade.SUSPECT_LOW
    if (densityKgM3 > maxBis) return DensityGrade.SUSPECT_HIGH

    val optMin = fuelType.optimalMinKgM3
    val optMax = fuelType.optimalMaxKgM3
    if (optMin != null && optMax != null && densityKgM3 in optMin..optMax) {
      return DensityGrade.PURE_OPTIMAL
    }
    return DensityGrade.ACCEPTABLE
  }

  fun rateStations(
    stations: List<FuelStationEntity>,
    allLogs: List<FuelLogEntity>,
    analyzedPointsByLogId: Map<Long, MileageSeriesPoint>,
    vehiclesById: Map<Long, VehicleEntity>,
  ): List<RatedFuelStation> {
    if (stations.isEmpty()) return emptyList()

    val vehicleAvgById = computeVehicleAverages(allLogs, analyzedPointsByLogId)
    val logsByStationId = allLogs.groupBy { it.stationId }

    return stations
      .map { station ->
        val stationLogs = logsByStationId[station.id].orEmpty()
        val visitCount = stationLogs.size
        val totalSpendInr = stationLogs.sumOf { it.totalAmountInr.coerceAtLeast(0.0) }
        val lastVisitedEpochMs = stationLogs.maxOfOrNull { it.timestampEpochMs }

        val dominantFuelType = resolveDominantFuelType(stationLogs, vehiclesById)
        val loggedDensities = stationLogs
          .filter { log ->
            val logFuel = vehiclesById[log.vehicleId]?.fuelType
            logFuel == null || logFuel == dominantFuelType ||
              (logFuel in listOf(FuelType.PETROL, FuelType.POWER_PETROL) &&
                dominantFuelType in listOf(FuelType.PETROL, FuelType.POWER_PETROL))
          }
          .mapNotNull { it.densityKgM3 }
        val avgDensityKgM3 =
          if (loggedDensities.isNotEmpty()) loggedDensities.average() else station.lastDensityKgM3

        val densityGrade = evaluateDensityGrade(avgDensityKgM3, dominantFuelType)

        val stationPoints = stationLogs.mapNotNull { analyzedPointsByLogId[it.id] }
        val avgDeliveredMileageKmPerL =
          if (stationPoints.isNotEmpty()) stationPoints.map { it.mileageKmPerL }.average() else null

        val relativeDeltas =
          stationLogs.mapNotNull { log ->
            val point = analyzedPointsByLogId[log.id] ?: return@mapNotNull null
            val vehicleAvg = vehicleAvgById[log.vehicleId] ?: return@mapNotNull null
            if (vehicleAvg <= 0.0) return@mapNotNull null
            ((point.mileageKmPerL - vehicleAvg) / vehicleAvg) * 100.0
          }
        val mileageVsOverallPercent =
          if (relativeDeltas.isNotEmpty()) relativeDeltas.average() else null

        val densityScore = scoreDensity(avgDensityKgM3, dominantFuelType, densityGrade)
        val mileageScore = scoreMileage(mileageVsOverallPercent)
        val userScore = station.userRating?.toDouble()?.coerceIn(1.0, 5.0) ?: 3.5

        val supportsDensity = dominantFuelType.minDensityKgM3 != null
        val rawComposite = if (supportsDensity) {
          densityScore * WEIGHT_DENSITY +
            mileageScore * WEIGHT_MILEAGE +
            userScore * WEIGHT_USER_RATING
        } else if (mileageVsOverallPercent != null) {
          mileageScore * 0.65 + userScore * 0.35
        } else {
          userScore
        }
        val compositeScore = (rawComposite.coerceIn(1.0, 5.0) * 100.0).roundToInt() / 100.0

        val (badgeText, recommendationNote) =
          buildMessaging(
            dominantFuelType = dominantFuelType,
            compositeScore = compositeScore,
            densityGrade = densityGrade,
            avgDensityKgM3 = avgDensityKgM3,
            mileageVsOverallPercent = mileageVsOverallPercent,
            visitCount = visitCount,
          )

        RatedFuelStation(
          station = station,
          compositeScore = compositeScore,
          densityGrade = densityGrade,
          avgDensityKgM3 = avgDensityKgM3,
          avgDeliveredMileageKmPerL = avgDeliveredMileageKmPerL,
          mileageVsOverallPercent = mileageVsOverallPercent,
          visitCount = visitCount,
          totalSpendInr = totalSpendInr,
          lastVisitedEpochMs = lastVisitedEpochMs,
          badgeText = badgeText,
          recommendationNote = recommendationNote,
        )
      }
      .sortedWith(
        compareByDescending<RatedFuelStation> { it.compositeScore }
          .thenByDescending { it.visitCount }
          .thenBy { it.station.name },
      )
  }

  private fun computeVehicleAverages(
    allLogs: List<FuelLogEntity>,
    analyzedPointsByLogId: Map<Long, MileageSeriesPoint>,
  ): Map<Long, Double> =
    allLogs
      .groupBy { it.vehicleId }
      .mapValues { (_, logs) ->
        val points = logs.mapNotNull { analyzedPointsByLogId[it.id] }
        val totalLiters = points.sumOf { it.litersUsed }
        if (totalLiters > 0.0) {
          points.sumOf { it.distanceDeltaKm } / totalLiters
        } else {
          0.0
        }
      }

  private fun resolveDominantFuelType(
    stationLogs: List<FuelLogEntity>,
    vehiclesById: Map<Long, VehicleEntity>,
  ): FuelType {
    val fuelTypes = stationLogs.mapNotNull { vehiclesById[it.vehicleId]?.fuelType }
    if (fuelTypes.isEmpty()) return FuelType.PETROL
    return fuelTypes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: FuelType.PETROL
  }

  private fun scoreDensity(
    density: Double?,
    fuelType: FuelType,
    grade: DensityGrade,
  ): Double {
    if (density == null) return 3.0
    return when (grade) {
      DensityGrade.PURE_OPTIMAL -> {
        val optMin = fuelType.optimalMinKgM3 ?: return 4.8
        val optMax = fuelType.optimalMaxKgM3 ?: return 4.8
        val mid = (optMin + optMax) / 2.0
        val halfWidth = ((optMax - optMin) / 2.0).coerceAtLeast(1.0)
        val closeness = 1.0 - (abs(density - mid) / halfWidth).coerceIn(0.0, 1.0)
        4.6 + 0.4 * closeness
      }
      DensityGrade.ACCEPTABLE -> {
        val minBis = fuelType.minDensityKgM3 ?: return 3.5
        val maxBis = fuelType.maxDensityKgM3 ?: return 3.5
        val optMin = fuelType.optimalMinKgM3 ?: minBis
        val optMax = fuelType.optimalMaxKgM3 ?: maxBis
        val marginRatio =
          if (density < optMin) {
            val span = (optMin - minBis).coerceAtLeast(1.0)
            1.0 - ((optMin - density) / span).coerceIn(0.0, 1.0)
          } else {
            val span = (maxBis - optMax).coerceAtLeast(1.0)
            1.0 - ((density - optMax) / span).coerceIn(0.0, 1.0)
          }
        3.1 + 1.1 * marginRatio
      }
      DensityGrade.SUSPECT_LOW,
      DensityGrade.SUSPECT_HIGH,
      -> 1.3
      DensityGrade.UNKNOWN -> 3.0
    }
  }

  private fun scoreMileage(mileageVsOverallPercent: Double?): Double {
    if (mileageVsOverallPercent == null) return 3.2
    // 0% variance -> 3.8, +12% -> 5.0, -28% -> 1.0
    return (3.8 + (mileageVsOverallPercent / 10.0)).coerceIn(1.0, 5.0)
  }

  private fun buildMessaging(
    dominantFuelType: FuelType,
    compositeScore: Double,
    densityGrade: DensityGrade,
    avgDensityKgM3: Double?,
    mileageVsOverallPercent: Double?,
    visitCount: Int,
  ): Pair<String, String> {
    if (dominantFuelType.minDensityKgM3 == null) {
      val noun = if (dominantFuelType == FuelType.EV) "charging hub" else "CNG station"
      if (visitCount == 0) {
        return "New Station" to "Log a ${if (dominantFuelType == FuelType.EV) "charge session" else "CNG fill"} here to track realized efficiency."
      }
      if (mileageVsOverallPercent != null && mileageVsOverallPercent <= -15.0) {
        val pct = abs(mileageVsOverallPercent).roundToInt()
        return "Low Yield" to "Delivered $pct% lower efficiency than your vehicle average at this $noun."
      }
      if (compositeScore >= 4.45) {
        return "Top Performer" to "Reliable $noun delivering strong real-world ${dominantFuelType.mileageUnit} efficiency."
      }
      return "Verified" to "Consistent ${if (dominantFuelType == FuelType.EV) "charging" else "CNG"} history recorded at this $noun."
    }

    if (visitCount == 0 && avgDensityKgM3 == null) {
      return "New Station" to "Log a refuel here to measure BIS density and realized mileage."
    }

    if (densityGrade == DensityGrade.SUSPECT_LOW || densityGrade == DensityGrade.SUSPECT_HIGH) {
      val alert =
        if (densityGrade == DensityGrade.SUSPECT_LOW) "below BIS minimum" else "above BIS maximum"
      return "Density Alert" to
        "Measured fuel density is $alert — verify pump hydrometer before full fills."
    }

    if (mileageVsOverallPercent != null && mileageVsOverallPercent <= -15.0) {
      val pct = abs(mileageVsOverallPercent).roundToInt()
      return "Low Yield" to
        "Delivered $pct% lower mileage than your vehicle average; watch fuel quality."
    }

    if (compositeScore >= 4.45 && densityGrade == DensityGrade.PURE_OPTIMAL) {
      return "Top Performer" to
        "Optimal BIS density and consistently strong real-world km/L performance."
    }

    if (densityGrade == DensityGrade.PURE_OPTIMAL) {
      return "BIS Pure" to "Fuel density sits cleanly inside the optimal BIS purity window."
    }

    if (densityGrade == DensityGrade.ACCEPTABLE) {
      return "Within BIS" to
        "Density is within BIS limits, though slightly outside the ideal purity sweet spot."
    }

    return "Verified" to "Consistent refuel history recorded; log dispenser density to refine score."
  }
}
