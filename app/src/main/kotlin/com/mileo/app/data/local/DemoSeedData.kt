package com.mileo.app.data.local

import androidx.room.withTransaction
import com.mileo.app.data.local.entity.ExpenseEntity
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.ServiceReminderEntity
import com.mileo.app.data.local.entity.VehicleEntity
import com.mileo.app.data.model.ExpenseCategory
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.VehicleType
import com.mileo.app.domain.engine.MileageEngine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Populates realistic Indian vehicle, station, refuel, expense, and reminder demo data on first
 * launch when the database is empty.
 */
object DemoSeedData {

  private const val HOUR_MS = 3_600_000L
  private const val DAY_MS = 86_400_000L

  private val seedMutex = Mutex()

  suspend fun seedIfEmpty(db: MileoDatabase, nowEpochMs: Long = System.currentTimeMillis()) {
    seedMutex.withLock {
      if (db.vehicleDao().getAllOnce().isNotEmpty()) {
        repairDemoSeedIfNeeded(db, nowEpochMs)
        return
      }

      db.withTransaction {
        if (db.vehicleDao().getAllOnce().isNotEmpty()) return@withTransaction

        val stationDao = db.fuelStationDao()
        val vehicleDao = db.vehicleDao()
        val fuelLogDao = db.fuelLogDao()
        val expenseDao = db.expenseDao()
        val reminderDao = db.serviceReminderDao()

        val indianOilId =
          stationDao.insert(
            FuelStationEntity(
              name = "IndianOil XP95 - Indiranagar",
              brand = "IndianOil",
              area = "Indiranagar 100ft Rd, Bengaluru",
              lastPricePerLiter = 103.10,
              lastDensityKgM3 = 743.0,
              userRating = 4.5f,
              notes = "Consistent digital dispenser & XP95 nozzle",
              createdAtEpochMs = nowEpochMs - 60 * DAY_MS,
            ),
          )
        val shellId =
          stationDao.insert(
            FuelStationEntity(
              name = "Shell V-Power - Koramangala",
              brand = "Shell",
              area = "Koramangala 80ft Rd, Bengaluru",
              lastPricePerLiter = 109.85,
              lastDensityKgM3 = 739.8,
              userRating = 4.8f,
              notes = "Cleanest purity & highest highway km/L",
              createdAtEpochMs = nowEpochMs - 60 * DAY_MS,
            ),
          )
        val bpclId =
          stationDao.insert(
            FuelStationEntity(
              name = "BPCL Pure For Sure - HSR",
              brand = "BPCL",
              area = "HSR Layout Sector 2, Bengaluru",
              lastPricePerLiter = 103.50,
              lastDensityKgM3 = 747.5,
              userRating = 4.2f,
              notes = "Reliable automated pump for daily commutes",
              createdAtEpochMs = nowEpochMs - 60 * DAY_MS,
            ),
          )
        val highwayId =
          stationDao.insert(
            FuelStationEntity(
              name = "Highway Fuel Point - Outer Ring",
              brand = "Independent",
              area = "Outer Ring Rd Bellandur, Bengaluru",
              lastPricePerLiter = 102.90,
              lastDensityKgM3 = 768.9,
              userRating = 2.6f,
              notes = "High density readings & noticeably lower mileage",
              createdAtEpochMs = nowEpochMs - 60 * DAY_MS,
            ),
          )

        val atherGridId =
          stationDao.insert(
            FuelStationEntity(
              name = "Ather Grid - Indiranagar",
              brand = "Ather Grid",
              area = "Indiranagar 100ft Rd, Bengaluru",
              lastPricePerLiter = 17.50,
              lastDensityKgM3 = null,
              userRating = 4.9f,
              notes = "Fast Grid • 3.3 kW reliable dock",
              createdAtEpochMs = nowEpochMs - 45 * DAY_MS,
            ),
          )
        val gailCngId =
          stationDao.insert(
            FuelStationEntity(
              name = "GAIL Gas CNG - HSR",
              brand = "GAIL",
              area = "HSR Layout Sector 2, Bengaluru",
              lastPricePerLiter = 82.90,
              lastDensityKgM3 = null,
              userRating = 4.7f,
              notes = "High pressure dispenser, fast fill",
              createdAtEpochMs = nowEpochMs - 40 * DAY_MS,
            ),
          )

        val meteorId =
          vehicleDao.insert(
            VehicleEntity(
              name = "Royal Enfield Meteor 350",
              registrationNumber = "KA 01 MG 4821",
              vehicleType = VehicleType.BIKE,
              fuelType = FuelType.PETROL,
              tankCapacityLiters = 15.0,
              currentOdometerKm = 3245.0,
              accentColorHex = 0xFFFF5200,
              isDefault = true,
              createdAtEpochMs = nowEpochMs - 60 * DAY_MS,
            ),
          )

        val i20Id =
          vehicleDao.insert(
            VehicleEntity(
              name = "Hyundai i20 Sportz",
              registrationNumber = "KA 05 NC 9012",
              vehicleType = VehicleType.CAR,
              fuelType = FuelType.DIESEL,
              tankCapacityLiters = 37.0,
              currentOdometerKm = 19532.0,
              accentColorHex = 0xFF1D4ED8,
              isDefault = false,
              createdAtEpochMs = nowEpochMs - 55 * DAY_MS,
            ),
          )
        val atherId =
          vehicleDao.insert(
            VehicleEntity(
              name = "Ather 450X Gen 3",
              registrationNumber = "KA 03 EV 2026",
              vehicleType = VehicleType.SCOOTER,
              fuelType = FuelType.EV,
              tankCapacityLiters = 3.7,
              currentOdometerKm = 6420.0,
              accentColorHex = 0xFF059669,
              isDefault = false,
              createdAtEpochMs = nowEpochMs - 40 * DAY_MS,
            ),
          )
        val wagonRId =
          vehicleDao.insert(
            VehicleEntity(
              name = "Maruti WagonR S-CNG",
              registrationNumber = "KA 02 CG 7788",
              vehicleType = VehicleType.CAR,
              fuelType = FuelType.CNG,
              tankCapacityLiters = 10.0,
              currentOdometerKm = 41250.0,
              accentColorHex = 0xFF0284C7,
              isDefault = false,
              createdAtEpochMs = nowEpochMs - 35 * DAY_MS,
            ),
          )

        val meteorLogs =
          listOf(
            FuelLogEntity(
              vehicleId = meteorId,
              stationId = indianOilId,
              timestampEpochMs = nowEpochMs - 56 * DAY_MS,
              odometerKm = 1420.0,
              totalAmountInr = 977.17,
              pricePerLiterInr = 102.86,
              liters = 9.50,
              densityKgM3 = 742.5,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹977.17 | 9.50 L | ₹102.86/L | 742.5 kg/m³",
              notes = "Morning full-tank baseline",
            ),
            FuelLogEntity(
              vehicleId = meteorId,
              stationId = bpclId,
              timestampEpochMs = nowEpochMs - 45 * DAY_MS,
              odometerKm = 1790.0,
              totalAmountInr = 993.60,
              pricePerLiterInr = 103.50,
              liters = 9.60,
              densityKgM3 = 748.2,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹993.60 | 9.60 L | ₹103.50/L | 748.2 kg/m³",
              notes = "City commute tank-up",
            ),
            FuelLogEntity(
              vehicleId = meteorId,
              stationId = shellId,
              timestampEpochMs = nowEpochMs - 34 * DAY_MS,
              odometerKm = 2216.0,
              totalAmountInr = 1099.00,
              pricePerLiterInr = 109.90,
              liters = 10.00,
              densityKgM3 = 736.4,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹1099.00 | 10.00 L | ₹109.90/L | 736.4 kg/m³",
              notes = "Nandi Hills weekend run — crisp throttle & peak mileage",
            ),
            FuelLogEntity(
              vehicleId = meteorId,
              stationId = bpclId,
              timestampEpochMs = nowEpochMs - 23 * DAY_MS,
              odometerKm = 2285.0,
              totalAmountInr = 200.00,
              pricePerLiterInr = 103.63,
              liters = 1.93,
              densityKgM3 = 746.0,
              fillType = FillType.PARTIAL,
              ocrSummary = "AMT ₹200.00 | 1.93 L | ₹103.63/L | 746.0 kg/m³",
              notes = "Quick ₹200 partial top-up before office rush",
            ),
            FuelLogEntity(
              vehicleId = meteorId,
              stationId = indianOilId,
              timestampEpochMs = nowEpochMs - 15 * DAY_MS,
              odometerKm = 2645.0,
              totalAmountInr = 948.52,
              pricePerLiterInr = 103.10,
              liters = 9.20,
              densityKgM3 = 743.0,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹948.52 | 9.20 L | ₹103.10/L | 743.0 kg/m³",
              notes = "XP95 full tank closing partial span",
            ),
            FuelLogEntity(
              vehicleId = meteorId,
              stationId = highwayId,
              timestampEpochMs = nowEpochMs - 7 * DAY_MS,
              odometerKm = 2913.0,
              totalAmountInr = 1029.00,
              pricePerLiterInr = 102.90,
              liters = 10.00,
              densityKgM3 = 768.9,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹1029.00 | 10.00 L | ₹102.90/L | 768.9 kg/m³",
              notes = "High density reading; mild engine knocking & sharp mileage drop",
            ),
            FuelLogEntity(
              vehicleId = meteorId,
              stationId = shellId,
              timestampEpochMs = nowEpochMs - 4 * HOUR_MS,
              odometerKm = 3245.0,
              totalAmountInr = 878.80,
              pricePerLiterInr = 109.85,
              liters = 8.00,
              densityKgM3 = 740.6,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹878.80 | 8.00 L | ₹109.85/L | 740.6 kg/m³",
              notes = "Switched back to Shell V-Power — efficiency recovered immediately",
            ),
          )

        val i20Logs =
          listOf(
            FuelLogEntity(
              vehicleId = i20Id,
              stationId = indianOilId,
              timestampEpochMs = nowEpochMs - 48 * DAY_MS,
              odometerKm = 18200.0,
              totalAmountInr = 2578.80,
              pricePerLiterInr = 92.10,
              liters = 28.00,
              densityKgM3 = 826.5,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹2578.80 | 28.00 L | ₹92.10/L | 826.5 kg/m³",
              notes = "Baseline Diesel tank-up before Mysuru expressway trip",
            ),
            FuelLogEntity(
              vehicleId = i20Id,
              stationId = bpclId,
              timestampEpochMs = nowEpochMs - 31 * DAY_MS,
              odometerKm = 18648.0,
              totalAmountInr = 2595.60,
              pricePerLiterInr = 92.70,
              liters = 28.00,
              densityKgM3 = 829.0,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹2595.60 | 28.00 L | ₹92.70/L | 829.0 kg/m³",
              notes = "Mixed city AC + ring road driving",
            ),
            FuelLogEntity(
              vehicleId = i20Id,
              stationId = highwayId,
              timestampEpochMs = nowEpochMs - 14 * DAY_MS,
              odometerKm = 19010.0,
              totalAmountInr = 2541.00,
              pricePerLiterInr = 92.40,
              liters = 27.50,
              densityKgM3 = 842.2,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹2541.00 | 27.50 L | ₹92.40/L | 842.2 kg/m³",
              notes = "Higher-end Diesel density in warm highway traffic",
            ),
            FuelLogEntity(
              vehicleId = i20Id,
              stationId = shellId,
              timestampEpochMs = nowEpochMs - 2 * HOUR_MS,
              odometerKm = 19532.0,
              totalAmountInr = 2743.40,
              pricePerLiterInr = 94.60,
              liters = 29.00,
              densityKgM3 = 827.8,
              fillType = FillType.FULL_TANK,
              ocrSummary = "AMT ₹2743.40 | 29.00 L | ₹94.60/L | 827.8 kg/m³",
              notes = "Smooth highway cruise with optimal Diesel density",
            ),
          )

        insertAndCalculateLogs(fuelLogDao, meteorId, meteorLogs)
        insertAndCalculateLogs(fuelLogDao, i20Id, i20Logs)

        val atherLogs = listOf(
          FuelLogEntity(
            vehicleId = atherId,
            stationId = atherGridId,
            timestampEpochMs = nowEpochMs - 10 * DAY_MS,
            odometerKm = 6315.0,
            totalAmountInr = 49.0,
            pricePerLiterInr = 14.0,
            liters = 3.5,
            densityKgM3 = null,
            fillType = FillType.FULL_TANK,
            ocrSummary = "AMT ₹49.00 | 3.50 kWh | ₹14.00/kWh",
            notes = "Home charger 20% to 100%",
          ),
          FuelLogEntity(
            vehicleId = atherId,
            stationId = atherGridId,
            timestampEpochMs = nowEpochMs - 2 * DAY_MS,
            odometerKm = 6420.0,
            totalAmountInr = 64.75,
            pricePerLiterInr = 17.50,
            liters = 3.7,
            densityKgM3 = null,
            fillType = FillType.FULL_TANK,
            ocrSummary = "AMT ₹64.75 | 3.70 kWh | ₹17.50/kWh",
            notes = "Ather Grid Indiranagar top-up",
          ),
        )
        insertAndCalculateLogs(fuelLogDao, atherId, atherLogs)

        val wagonRLogs = listOf(
          FuelLogEntity(
            vehicleId = wagonRId,
            stationId = gailCngId,
            timestampEpochMs = nowEpochMs - 12 * DAY_MS,
            odometerKm = 40992.0,
            totalAmountInr = 620.0,
            pricePerLiterInr = 82.67,
            liters = 7.5,
            densityKgM3 = null,
            fillType = FillType.FULL_TANK,
            ocrSummary = "AMT ₹620.00 | 7.50 kg | ₹82.67/kg",
            notes = "Morning high-pressure fill",
          ),
          FuelLogEntity(
            vehicleId = wagonRId,
            stationId = gailCngId,
            timestampEpochMs = nowEpochMs - 3 * DAY_MS,
            odometerKm = 41250.0,
            totalAmountInr = 680.0,
            pricePerLiterInr = 82.93,
            liters = 8.2,
            densityKgM3 = null,
            fillType = FillType.FULL_TANK,
            ocrSummary = "AMT ₹680.00 | 8.20 kg | ₹82.93/kg",
            notes = "Smooth ORR commute",
          ),
        )
        insertAndCalculateLogs(fuelLogDao, wagonRId, wagonRLogs)

        // Expenses
        expenseDao.insert(
          ExpenseEntity(
            vehicleId = meteorId,
            category = ExpenseCategory.SERVICE,
            title = "3,000 km Chain Clean & Oil Top-Up",
            amountInr = 1450.0,
            odometerKm = 3010.0,
            timestampEpochMs = nowEpochMs - 5 * DAY_MS,
            notes = "Royal Enfield authorised service centre, Indiranagar",
          ),
        )
        expenseDao.insert(
          ExpenseEntity(
            vehicleId = meteorId,
            category = ExpenseCategory.PUC,
            title = "Emission PUC Renewal",
            amountInr = 120.0,
            odometerKm = 2650.0,
            timestampEpochMs = nowEpochMs - 14 * DAY_MS,
            notes = "Valid for 12 months",
          ),
        )
        expenseDao.insert(
          ExpenseEntity(
            vehicleId = meteorId,
            category = ExpenseCategory.WASH,
            title = "Foam Wash & Wax Polish",
            amountInr = 350.0,
            odometerKm = 3200.0,
            timestampEpochMs = nowEpochMs - 1 * DAY_MS,
            notes = "Post-rain detailing",
          ),
        )
        expenseDao.insert(
          ExpenseEntity(
            vehicleId = i20Id,
            category = ExpenseCategory.INSURANCE,
            title = "Comprehensive Zero-Dep Insurance",
            amountInr = 14250.0,
            odometerKm = 18300.0,
            timestampEpochMs = nowEpochMs - 40 * DAY_MS,
            notes = "Annual policy renewal with RSA",
          ),
        )
        expenseDao.insert(
          ExpenseEntity(
            vehicleId = i20Id,
            category = ExpenseCategory.TOLL,
            title = "FASTag Recharge (Mysuru Expressway)",
            amountInr = 600.0,
            odometerKm = 19100.0,
            timestampEpochMs = nowEpochMs - 10 * DAY_MS,
            notes = "Weekend highway toll top-up",
          ),
        )

        // Service reminders
        reminderDao.insert(
          ServiceReminderEntity(
            vehicleId = meteorId,
            title = "Second Free Periodic Service",
            dueOdometerKm = 5000.0,
            dueDateEpochMs = nowEpochMs + 45 * DAY_MS,
            startOdometerKm = 2000.0,
            intervalKm = 3000.0,
            isCompleted = false,
            notes = "Engine oil + oil filter + tappet check",
          ),
        )
        reminderDao.insert(
          ServiceReminderEntity(
            vehicleId = meteorId,
            title = "Chain Slack & Brake Pad Check",
            dueOdometerKm = 3500.0,
            dueDateEpochMs = nowEpochMs + 12 * DAY_MS,
            startOdometerKm = 2500.0,
            intervalKm = 1000.0,
            isCompleted = false,
            notes = "Inspect rear pad wear before monsoon ride",
          ),
        )
        reminderDao.insert(
          ServiceReminderEntity(
            vehicleId = i20Id,
            title = "20,000 km Periodic Maintenance",
            dueOdometerKm = 20000.0,
            dueDateEpochMs = nowEpochMs + 20 * DAY_MS,
            startOdometerKm = 15000.0,
            intervalKm = 5000.0,
            isCompleted = false,
            notes = "Synthetic diesel oil, fuel filter, wheel alignment",
          ),
        )
        reminderDao.insert(
          ServiceReminderEntity(
            vehicleId = i20Id,
            title = "PUC Certificate Renewal",
            dueOdometerKm = null,
            dueDateEpochMs = nowEpochMs + 60 * DAY_MS,
            isCompleted = false,
            notes = "Keep digital copy in DigiLocker",
          ),
        )
        reminderDao.insert(
          ServiceReminderEntity(
            vehicleId = atherId,
            title = "Belt Drive & Brake Pad Check",
            dueOdometerKm = 7500.0,
            dueDateEpochMs = nowEpochMs + 30 * DAY_MS,
            startOdometerKm = 5000.0,
            intervalKm = 2500.0,
            isCompleted = false,
            notes = "EV drivetrain belt tension & regen brake inspection",
          ),
        )
        reminderDao.insert(
          ServiceReminderEntity(
            vehicleId = wagonRId,
            title = "CNG Cylinder Hydro-Test & Spark Plugs",
            dueOdometerKm = 45000.0,
            dueDateEpochMs = nowEpochMs + 90 * DAY_MS,
            startOdometerKm = 35000.0,
            intervalKm = 10000.0,
            isCompleted = false,
            notes = "Check CNG high-pressure line & valve seal",
          ),
        )
      }
    }
  }

  private suspend fun repairDemoSeedIfNeeded(db: MileoDatabase, nowEpochMs: Long) {
    db.withTransaction {
      val vehicles = db.vehicleDao().getAllOnce()
      val i20 = vehicles.firstOrNull {
        it.name == "Hyundai i20 Sportz" && it.fuelType == FuelType.DIESEL
      }
      if (i20 != null) {
        val logs = db.fuelLogDao().getByVehicleOnce(i20.id)
        val hasBadDensity = logs.any { (it.densityKgM3 ?: 900.0) < 800.0 }
        if (hasBadDensity) {
          val dieselDensities = listOf(826.5, 829.0, 842.2, 827.8)
          val dieselRates = listOf(92.10, 92.70, 92.40, 94.60)
          logs.sortedBy { it.odometerKm }.forEachIndexed { idx, log ->
            val d = dieselDensities.getOrElse(idx) { 828.0 }
            val r = dieselRates.getOrElse(idx) { 93.20 }
            val amt = kotlin.math.round(log.liters * r * 100.0) / 100.0
            db.fuelLogDao().update(
              log.copy(
                densityKgM3 = d,
                pricePerLiterInr = r,
                totalAmountInr = amt,
              ),
            )
          }
        }
      }
      val stationDao = db.fuelStationDao()
      val stations = stationDao.getAllOnce()
      stations.firstOrNull { it.name == "Ather Grid - Indiranagar" && it.brand == "Ather" }?.let { st ->
        stationDao.update(st.copy(brand = "Ather Grid"))
      }
      val ather = vehicles.firstOrNull { it.name == "Ather 450X Gen 3" && it.fuelType == FuelType.EV }
      if (ather != null && db.serviceReminderDao().getByVehicleOnce(ather.id).isEmpty()) {
        db.serviceReminderDao().insert(
          ServiceReminderEntity(
            vehicleId = ather.id,
            title = "Belt Drive & Brake Pad Check",
            dueOdometerKm = 7500.0,
            dueDateEpochMs = nowEpochMs + 30 * DAY_MS,
            startOdometerKm = 5000.0,
            intervalKm = 2500.0,
            isCompleted = false,
            notes = "EV drivetrain belt tension & regen brake inspection",
          ),
        )
      }
      val wagonR = vehicles.firstOrNull { it.name == "Maruti WagonR S-CNG" && it.fuelType == FuelType.CNG }
      if (wagonR != null && db.serviceReminderDao().getByVehicleOnce(wagonR.id).isEmpty()) {
        db.serviceReminderDao().insert(
          ServiceReminderEntity(
            vehicleId = wagonR.id,
            title = "CNG Cylinder Hydro-Test & Spark Plugs",
            dueOdometerKm = 45000.0,
            dueDateEpochMs = nowEpochMs + 90 * DAY_MS,
            startOdometerKm = 35000.0,
            intervalKm = 10000.0,
            isCompleted = false,
            notes = "Check CNG high-pressure line & valve seal",
          ),
        )
      }
    }
  }

  private suspend fun insertAndCalculateLogs(
    fuelLogDao: com.mileo.app.data.local.dao.FuelLogDao,
    vehicleId: Long,
    logs: List<FuelLogEntity>,
  ) {
    for (log in logs) {
      fuelLogDao.insert(log)
    }
    val persisted = fuelLogDao.getByVehicleOnce(vehicleId)
    val summary = MileageEngine.analyze(persisted)
    val mileageByLogId = summary.series.associate { it.logId to it.mileageKmPerL }
    for (existing in persisted) {
      val computed = mileageByLogId[existing.id]
      if (existing.calculatedMileageKmPerL != computed) {
        fuelLogDao.update(existing.copy(calculatedMileageKmPerL = computed))
      }
    }
  }
}
