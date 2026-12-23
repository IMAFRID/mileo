package com.mileo.app.data.repository

import androidx.room.withTransaction
import com.mileo.app.data.local.MileoDatabase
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Single source of truth for vehicles, fuel logs, stations, expenses, reminders, and CSV export. */
interface MileoRepository {
  fun observeVehicles(): Flow<List<VehicleEntity>>
  fun observeStations(): Flow<List<FuelStationEntity>>
  fun observeAllFuelLogs(): Flow<List<FuelLogEntity>>
  fun observeFuelLogsForVehicle(vehicleId: Long): Flow<List<FuelLogEntity>>
  fun observeExpensesForVehicle(vehicleId: Long): Flow<List<ExpenseEntity>>
  fun observeAllExpenses(): Flow<List<ExpenseEntity>>
  fun observeRemindersForVehicle(vehicleId: Long): Flow<List<ServiceReminderEntity>>
  fun observeAllReminders(): Flow<List<ServiceReminderEntity>>

  suspend fun addVehicle(vehicle: VehicleEntity): Long
  suspend fun updateVehicle(vehicle: VehicleEntity)
  suspend fun deleteVehicle(vehicle: VehicleEntity)
  suspend fun setDefaultVehicle(vehicleId: Long)

  suspend fun upsertStation(station: FuelStationEntity): Long
  suspend fun findOrCreateStation(name: String, brand: String = "", area: String = ""): Long
  suspend fun deleteStation(station: FuelStationEntity)

  suspend fun addFuelLog(log: FuelLogEntity): Long
  suspend fun updateFuelLog(log: FuelLogEntity)
  suspend fun deleteFuelLog(logId: Long)
  suspend fun recalculateVehicleMileages(vehicleId: Long)

  suspend fun addExpense(expense: ExpenseEntity): Long
  suspend fun deleteExpense(expenseId: Long)

  suspend fun addReminder(reminder: ServiceReminderEntity): Long
  suspend fun updateReminder(reminder: ServiceReminderEntity)
  suspend fun deleteReminder(reminderId: Long)

  suspend fun exportCsv(): String
  suspend fun exportJsonBackup(): String
  suspend fun importJsonBackup(jsonString: String): Result<Int>
  suspend fun ensureDemoDataSeeded()
}

/** Room-backed implementation of [MileoRepository]. */
class RoomMileoRepository(
  private val db: MileoDatabase,
) : MileoRepository {

  private val vehicleDao = db.vehicleDao()
  private val stationDao = db.fuelStationDao()
  private val fuelLogDao = db.fuelLogDao()
  private val expenseDao = db.expenseDao()
  private val reminderDao = db.serviceReminderDao()

  override fun observeVehicles(): Flow<List<VehicleEntity>> = vehicleDao.observeAll()

  override fun observeStations(): Flow<List<FuelStationEntity>> = stationDao.observeAll()

  override fun observeAllFuelLogs(): Flow<List<FuelLogEntity>> = fuelLogDao.observeAll()

  override fun observeFuelLogsForVehicle(vehicleId: Long): Flow<List<FuelLogEntity>> =
    fuelLogDao.observeByVehicle(vehicleId)

  override fun observeExpensesForVehicle(vehicleId: Long): Flow<List<ExpenseEntity>> =
    expenseDao.observeByVehicle(vehicleId)

  override fun observeAllExpenses(): Flow<List<ExpenseEntity>> = expenseDao.observeAll()

  override fun observeRemindersForVehicle(vehicleId: Long): Flow<List<ServiceReminderEntity>> =
    reminderDao.observeByVehicle(vehicleId)

  override fun observeAllReminders(): Flow<List<ServiceReminderEntity>> = reminderDao.observeAll()

  override suspend fun addVehicle(vehicle: VehicleEntity): Long =
    db.withTransaction {
      val existing = vehicleDao.getAllOnce()
      val shouldBeDefault = vehicle.isDefault || existing.isEmpty()
      if (shouldBeDefault) {
        vehicleDao.clearDefaultFlags()
      }
      vehicleDao.insert(vehicle.copy(isDefault = shouldBeDefault))
    }

  override suspend fun exportJsonBackup(): String {
    val vehicles = vehicleDao.getAllOnce()
    val stations = stationDao.getAllOnce()
    val logs = fuelLogDao.getAllOnce()
    val expenses = expenseDao.observeAll().first()
    val reminders = reminderDao.observeAll().first()

    val root = buildJsonObject {
      put("schemaVersion", 2)
      put("exportedAtEpochMs", System.currentTimeMillis())
      put(
        "vehicles",
        buildJsonArray {
          vehicles.forEach { v ->
            add(
              buildJsonObject {
                put("id", v.id)
                put("name", v.name)
                put("registrationNumber", v.registrationNumber)
                put("vehicleType", v.vehicleType.name)
                put("fuelType", v.fuelType.name)
                put("tankCapacityLiters", v.tankCapacityLiters)
                put("currentOdometerKm", v.currentOdometerKm)
                put("accentColorHex", v.accentColorHex)
                put("isDefault", v.isDefault)
                put("createdAtEpochMs", v.createdAtEpochMs)
              },
            )
          }
        },
      )
      put(
        "stations",
        buildJsonArray {
          stations.forEach { s ->
            add(
              buildJsonObject {
                put("id", s.id)
                put("name", s.name)
                put("brand", s.brand)
                put("area", s.area)
                put("lastPricePerLiter", s.lastPricePerLiter)
                put("lastDensityKgM3", s.lastDensityKgM3)
                put("userRating", s.userRating)
                put("notes", s.notes)
                put("createdAtEpochMs", s.createdAtEpochMs)
              },
            )
          }
        },
      )
      put(
        "fuelLogs",
        buildJsonArray {
          logs.forEach { l ->
            add(
              buildJsonObject {
                put("id", l.id)
                put("vehicleId", l.vehicleId)
                put("stationId", l.stationId)
                put("timestampEpochMs", l.timestampEpochMs)
                put("odometerKm", l.odometerKm)
                put("totalAmountInr", l.totalAmountInr)
                put("pricePerLiterInr", l.pricePerLiterInr)
                put("liters", l.liters)
                put("densityKgM3", l.densityKgM3)
                put("fillType", l.fillType.name)
                put("calculatedMileageKmPerL", l.calculatedMileageKmPerL)
                put("dispenserPhotoUri", l.dispenserPhotoUri)
                put("odometerPhotoUri", l.odometerPhotoUri)
                put("ocrSummary", l.ocrSummary)
                put("notes", l.notes)
                put("isMissedPreviousFill", l.isMissedPreviousFill)
                put("stationNameOverride", l.stationNameOverride)
              },
            )
          }
        },
      )
      put(
        "expenses",
        buildJsonArray {
          expenses.forEach { e ->
            add(
              buildJsonObject {
                put("id", e.id)
                put("vehicleId", e.vehicleId)
                put("category", e.category.name)
                put("title", e.title)
                put("amountInr", e.amountInr)
                put("odometerKm", e.odometerKm)
                put("timestampEpochMs", e.timestampEpochMs)
                put("notes", e.notes)
              },
            )
          }
        },
      )
      put(
        "reminders",
        buildJsonArray {
          reminders.forEach { r ->
            add(
              buildJsonObject {
                put("id", r.id)
                put("vehicleId", r.vehicleId)
                put("title", r.title)
                put("dueOdometerKm", r.dueOdometerKm)
                put("dueDateEpochMs", r.dueDateEpochMs)
                put("startOdometerKm", r.startOdometerKm)
                put("intervalKm", r.intervalKm)
                put("isCompleted", r.isCompleted)
                put("notes", r.notes)
              },
            )
          }
        },
      )
    }

    return Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), root)
  }

  override suspend fun importJsonBackup(jsonString: String): Result<Int> = runCatching {
    val root = Json.parseToJsonElement(jsonString).jsonObject
    val vehiclesJson = root["vehicles"]?.jsonArray ?: emptyList()
    val stationsJson = root["stations"]?.jsonArray ?: emptyList()
    val logsJson = root["fuelLogs"]?.jsonArray ?: emptyList()
    val expensesJson = root["expenses"]?.jsonArray ?: emptyList()
    val remindersJson = root["reminders"]?.jsonArray ?: emptyList()

    db.withTransaction {
      val vehicleIdMap = mutableMapOf<Long, Long>()
      val stationIdMap = mutableMapOf<Long, Long>()

      if (vehiclesJson.any { it.jsonObject["isDefault"]?.jsonPrimitive?.booleanOrNull == true }) {
        vehicleDao.clearDefaultFlags()
      }
      var hasMarkedDefault = false
      val existingVehicles = vehicleDao.getAllOnce()

      vehiclesJson.forEach { element ->
        val obj = element.jsonObject
        val oldId = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L
        val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
        val reg = obj["registrationNumber"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val matchedExisting = existingVehicles.firstOrNull {
          it.name.equals(name, ignoreCase = true) &&
            it.registrationNumber.equals(reg, ignoreCase = true)
        }
        val wantDefault = obj["isDefault"]?.jsonPrimitive?.booleanOrNull ?: false
        val useDefault = wantDefault && !hasMarkedDefault
        if (useDefault) hasMarkedDefault = true

        if (matchedExisting != null) {
          if (oldId != 0L) vehicleIdMap[oldId] = matchedExisting.id
          return@forEach
        }

        val entity = VehicleEntity(
          id = 0L,
          name = name,
          registrationNumber = reg,
          vehicleType = obj["vehicleType"]?.jsonPrimitive?.contentOrNull
            ?.let { runCatching { VehicleType.valueOf(it) }.getOrNull() } ?: VehicleType.CAR,
          fuelType = obj["fuelType"]?.jsonPrimitive?.contentOrNull
            ?.let { runCatching { FuelType.valueOf(it) }.getOrNull() } ?: FuelType.PETROL,
          tankCapacityLiters = obj["tankCapacityLiters"]?.jsonPrimitive?.doubleOrNull ?: 45.0,
          currentOdometerKm = obj["currentOdometerKm"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
          accentColorHex = obj["accentColorHex"]?.jsonPrimitive?.longOrNull ?: 0xFFFF5200L,
          isDefault = useDefault,
          createdAtEpochMs = obj["createdAtEpochMs"]?.jsonPrimitive?.longOrNull
            ?: System.currentTimeMillis(),
        )
        val newId = vehicleDao.insert(entity)
        if (oldId != 0L) vehicleIdMap[oldId] = newId
      }

      val existingStations = stationDao.getAllOnce()
      stationsJson.forEach { element ->
        val obj = element.jsonObject
        val oldId = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L
        val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
        val normKey = normalizeStationKey(name)
        val matchedStation = existingStations.firstOrNull {
          normalizeStationKey(it.name) == normKey
        }
        if (matchedStation != null) {
          if (oldId != 0L) stationIdMap[oldId] = matchedStation.id
          return@forEach
        }
        val entity = FuelStationEntity(
          id = 0L,
          name = name,
          brand = obj["brand"]?.jsonPrimitive?.contentOrNull.orEmpty(),
          area = obj["area"]?.jsonPrimitive?.contentOrNull.orEmpty(),
          lastPricePerLiter = obj["lastPricePerLiter"]?.jsonPrimitive?.doubleOrNull,
          lastDensityKgM3 = obj["lastDensityKgM3"]?.jsonPrimitive?.doubleOrNull,
          userRating = obj["userRating"]?.jsonPrimitive?.floatOrNull,
          notes = obj["notes"]?.jsonPrimitive?.contentOrNull.orEmpty(),
          createdAtEpochMs = obj["createdAtEpochMs"]?.jsonPrimitive?.longOrNull
            ?: System.currentTimeMillis(),
        )
        val newId = stationDao.insert(entity)
        if (oldId != 0L) stationIdMap[oldId] = newId
      }

      var importedLogsCount = 0
      logsJson.forEach { element ->
        val obj = element.jsonObject
        val oldVehicleId = obj["vehicleId"]?.jsonPrimitive?.longOrNull ?: return@forEach
        val mappedVehicleId = vehicleIdMap[oldVehicleId] ?: return@forEach
        val oldStationId = obj["stationId"]?.jsonPrimitive?.longOrNull
        val mappedStationId = oldStationId?.let { stationIdMap[it] }

        val entity = FuelLogEntity(
          id = 0L,
          vehicleId = mappedVehicleId,
          stationId = mappedStationId,
          timestampEpochMs = obj["timestampEpochMs"]?.jsonPrimitive?.longOrNull
            ?: System.currentTimeMillis(),
          odometerKm = obj["odometerKm"]?.jsonPrimitive?.doubleOrNull ?: return@forEach,
          totalAmountInr = obj["totalAmountInr"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
          pricePerLiterInr = obj["pricePerLiterInr"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
          liters = obj["liters"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
          densityKgM3 = obj["densityKgM3"]?.jsonPrimitive?.doubleOrNull,
          fillType = obj["fillType"]?.jsonPrimitive?.contentOrNull
            ?.let { runCatching { FillType.valueOf(it) }.getOrNull() } ?: FillType.FULL_TANK,
          calculatedMileageKmPerL = obj["calculatedMileageKmPerL"]?.jsonPrimitive?.doubleOrNull,
          dispenserPhotoUri = obj["dispenserPhotoUri"]?.jsonPrimitive?.contentOrNull,
          odometerPhotoUri = obj["odometerPhotoUri"]?.jsonPrimitive?.contentOrNull,
          ocrSummary = obj["ocrSummary"]?.jsonPrimitive?.contentOrNull.orEmpty(),
          notes = obj["notes"]?.jsonPrimitive?.contentOrNull.orEmpty(),
          isMissedPreviousFill = obj["isMissedPreviousFill"]?.jsonPrimitive?.booleanOrNull ?: false,
          stationNameOverride = obj["stationNameOverride"]?.jsonPrimitive?.contentOrNull,
        )
        fuelLogDao.insert(entity)
        importedLogsCount++
      }

      expensesJson.forEach { element ->
        val obj = element.jsonObject
        val oldVehicleId = obj["vehicleId"]?.jsonPrimitive?.longOrNull ?: return@forEach
        val mappedVehicleId = vehicleIdMap[oldVehicleId] ?: return@forEach
        val entity = ExpenseEntity(
          id = 0L,
          vehicleId = mappedVehicleId,
          category = obj["category"]?.jsonPrimitive?.contentOrNull
            ?.let { runCatching { ExpenseCategory.valueOf(it) }.getOrNull() }
            ?: ExpenseCategory.OTHER,
          title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@forEach,
          amountInr = obj["amountInr"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
          odometerKm = obj["odometerKm"]?.jsonPrimitive?.doubleOrNull,
          timestampEpochMs = obj["timestampEpochMs"]?.jsonPrimitive?.longOrNull
            ?: System.currentTimeMillis(),
          notes = obj["notes"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
        expenseDao.insert(entity)
      }

      remindersJson.forEach { element ->
        val obj = element.jsonObject
        val oldVehicleId = obj["vehicleId"]?.jsonPrimitive?.longOrNull ?: return@forEach
        val mappedVehicleId = vehicleIdMap[oldVehicleId] ?: return@forEach
        val entity = ServiceReminderEntity(
          id = 0L,
          vehicleId = mappedVehicleId,
          title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@forEach,
          dueOdometerKm = obj["dueOdometerKm"]?.jsonPrimitive?.doubleOrNull,
          dueDateEpochMs = obj["dueDateEpochMs"]?.jsonPrimitive?.longOrNull,
          startOdometerKm = obj["startOdometerKm"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
          intervalKm = obj["intervalKm"]?.jsonPrimitive?.doubleOrNull ?: 5000.0,
          isCompleted = obj["isCompleted"]?.jsonPrimitive?.booleanOrNull ?: false,
          notes = obj["notes"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
        reminderDao.insert(entity)
      }

      vehicleIdMap.values.distinct().forEach { vId ->
        recalculateVehicleMileagesInternal(vId)
      }

      importedLogsCount
    }
  }

  override suspend fun updateVehicle(vehicle: VehicleEntity) {
    db.withTransaction {
      if (vehicle.isDefault) {
        vehicleDao.clearDefaultFlags()
      }
      vehicleDao.update(vehicle)
    }
  }

  override suspend fun deleteVehicle(vehicle: VehicleEntity) {
    db.withTransaction {
      vehicleDao.delete(vehicle)
      if (vehicle.isDefault) {
        val remaining = vehicleDao.getAllOnce()
        remaining.firstOrNull()?.let { vehicleDao.setDefault(it.id) }
      }
    }
  }

  override suspend fun setDefaultVehicle(vehicleId: Long) {
    db.withTransaction {
      vehicleDao.clearDefaultFlags()
      vehicleDao.setDefault(vehicleId)
    }
  }

  override suspend fun upsertStation(station: FuelStationEntity): Long =
    db.withTransaction {
      if (station.id == 0L) {
        val normKey = normalizeStationKey(station.name.trim())
        val existing = stationDao.findByName(station.name.trim())
          ?: stationDao.getAllOnce().firstOrNull { normalizeStationKey(it.name) == normKey }
        if (existing != null) {
          existing.id
        } else {
          stationDao.insert(station)
        }
      } else {
        stationDao.update(station)
        station.id
      }
    }

  override suspend fun findOrCreateStation(
    name: String,
    brand: String,
    area: String,
  ): Long =
    db.withTransaction {
      val trimmed = name.trim()
      val normalizedKey = normalizeStationKey(trimmed)
      val existing = stationDao.findByName(trimmed)
        ?: stationDao.getAllOnce().firstOrNull { normalizeStationKey(it.name) == normalizedKey }
      if (existing != null) {
        existing.id
      } else {
        stationDao.insert(
          FuelStationEntity(
            name = trimmed,
            brand = brand.trim(),
            area = area.trim(),
          ),
        )
      }
    }

  private fun normalizeStationKey(raw: String): String =
    raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

  override suspend fun deleteStation(station: FuelStationEntity) {
    stationDao.delete(station)
  }

  override suspend fun addFuelLog(log: FuelLogEntity): Long =
    db.withTransaction {
      val insertedId = fuelLogDao.insert(log)
      syncVehicleOdometer(log.vehicleId, log.odometerKm)
      syncStationSnapshot(log)
      recalculateVehicleMileagesInternal(log.vehicleId)
      insertedId
    }

  override suspend fun updateFuelLog(log: FuelLogEntity) {
    db.withTransaction {
      fuelLogDao.update(log)
      syncVehicleOdometer(log.vehicleId, log.odometerKm)
      syncStationSnapshot(log)
      recalculateVehicleMileagesInternal(log.vehicleId)
    }
  }

  override suspend fun deleteFuelLog(logId: Long) {
    db.withTransaction {
      val existing = fuelLogDao.getById(logId) ?: return@withTransaction
      fuelLogDao.deleteById(logId)
      recalculateVehicleMileagesInternal(existing.vehicleId)
    }
  }

  override suspend fun recalculateVehicleMileages(vehicleId: Long) {
    db.withTransaction {
      recalculateVehicleMileagesInternal(vehicleId)
    }
  }

  override suspend fun addExpense(expense: ExpenseEntity): Long =
    db.withTransaction {
      val id = expenseDao.insert(expense)
      expense.odometerKm?.let { syncVehicleOdometer(expense.vehicleId, it) }
      id
    }

  override suspend fun deleteExpense(expenseId: Long) {
    expenseDao.deleteById(expenseId)
  }

  override suspend fun addReminder(reminder: ServiceReminderEntity): Long =
    reminderDao.insert(reminder)

  override suspend fun updateReminder(reminder: ServiceReminderEntity) {
    reminderDao.update(reminder)
  }

  override suspend fun deleteReminder(reminderId: Long) {
    reminderDao.deleteById(reminderId)
  }

  override suspend fun exportCsv(): String {
    val vehicles = vehicleDao.getAllOnce()
    val stations = stationDao.getAllOnce()
    val logs = fuelLogDao.getAllOnce()
    val expenses = expenseDao.getAllOnce()
    return CsvExporter.export(
      vehicles = vehicles,
      stations = stations,
      logs = logs,
      expenses = expenses,
    )
  }

  override suspend fun ensureDemoDataSeeded() {
    MileoDatabase.seedDemoDataIfEmpty(db)
  }

  private suspend fun syncVehicleOdometer(vehicleId: Long, odometerKm: Double) {
    val vehicle = vehicleDao.getById(vehicleId) ?: return
    if (odometerKm > vehicle.currentOdometerKm) {
      vehicleDao.update(vehicle.copy(currentOdometerKm = odometerKm))
    }
  }

  private suspend fun syncStationSnapshot(log: FuelLogEntity) {
    val stationId = log.stationId ?: return
    val station = stationDao.getById(stationId) ?: return
    stationDao.update(
      station.copy(
        lastPricePerLiter = log.pricePerLiterInr,
        lastDensityKgM3 = log.densityKgM3 ?: station.lastDensityKgM3,
      ),
    )
  }

  private suspend fun recalculateVehicleMileagesInternal(vehicleId: Long) {
    val logs = fuelLogDao.getByVehicleOnce(vehicleId)
    if (logs.isEmpty()) return
    val summary = MileageEngine.analyze(logs)
    val mileageByLogId = summary.series.associate { it.logId to it.mileageKmPerL }
    for (existing in logs) {
      val updatedMileage = mileageByLogId[existing.id]
      if (existing.calculatedMileageKmPerL != updatedMileage) {
        fuelLogDao.update(existing.copy(calculatedMileageKmPerL = updatedMileage))
      }
    }
  }
}

/** Pure-Kotlin RFC-4180 CSV exporter for Mileo fuel logs, stations, and expenses. */
object CsvExporter {

  private val dateTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ISO_LOCAL_DATE_TIME.withZone(ZoneId.systemDefault())

  fun export(
    vehicles: List<VehicleEntity>,
    stations: List<FuelStationEntity>,
    logs: List<FuelLogEntity>,
    expenses: List<ExpenseEntity>,
  ): String {
    val vehiclesById = vehicles.associateBy { it.id }
    val stationsById = stations.associateBy { it.id }
    val sb = StringBuilder()

    // Section 1: Fuel Logs
    sb.appendLine("# FUEL LOGS")
    sb.appendLine(
      "Log ID,DateTime,Vehicle,Registration,Station,Area,Fill Type,Odometer (km)," +
        "Liters,Price/L (INR),Total (INR),Density (kg/m3),Mileage (km/L),Notes",
    )
    logs
      .sortedByDescending { it.timestampEpochMs }
      .forEach { log ->
        val vehicle = vehiclesById[log.vehicleId]
        val station = log.stationId?.let { stationsById[it] }
        sb.appendLine(
          listOf(
            log.id.toString(),
            formatTimestamp(log.timestampEpochMs),
            vehicle?.name ?: "Vehicle #${log.vehicleId}",
            vehicle?.registrationNumber.orEmpty(),
            station?.name.orEmpty(),
            station?.area.orEmpty(),
            log.fillType.label,
            formatNumber(log.odometerKm, 1),
            formatNumber(log.liters, 2),
            formatNumber(log.pricePerLiterInr, 2),
            formatNumber(log.totalAmountInr, 2),
            log.densityKgM3?.let { formatNumber(it, 1) }.orEmpty(),
            log.calculatedMileageKmPerL?.let { formatNumber(it, 2) }.orEmpty(),
            log.notes,
          ).joinToString(",") { escapeCsv(it) },
        )
      }

    sb.appendLine()

    // Section 2: Fuel Stations
    sb.appendLine("# FUEL STATIONS")
    sb.appendLine("Station ID,Name,Brand,Area,Last Price/L (INR),Last Density (kg/m3),User Rating,Notes")
    stations.forEach { station ->
      sb.appendLine(
        listOf(
          station.id.toString(),
          station.name,
          station.brand,
          station.area,
          station.lastPricePerLiter?.let { formatNumber(it, 2) }.orEmpty(),
          station.lastDensityKgM3?.let { formatNumber(it, 1) }.orEmpty(),
          station.userRating?.let { formatNumber(it.toDouble(), 1) }.orEmpty(),
          station.notes,
        ).joinToString(",") { escapeCsv(it) },
      )
    }

    sb.appendLine()

    // Section 3: Expenses
    sb.appendLine("# EXPENSES")
    sb.appendLine("Expense ID,DateTime,Vehicle,Registration,Category,Title,Amount (INR),Odometer (km),Notes")
    expenses
      .sortedByDescending { it.timestampEpochMs }
      .forEach { expense ->
        val vehicle = vehiclesById[expense.vehicleId]
        sb.appendLine(
          listOf(
            expense.id.toString(),
            formatTimestamp(expense.timestampEpochMs),
            vehicle?.name ?: "Vehicle #${expense.vehicleId}",
            vehicle?.registrationNumber.orEmpty(),
            expense.category.label,
            expense.title,
            formatNumber(expense.amountInr, 2),
            expense.odometerKm?.let { formatNumber(it, 1) }.orEmpty(),
            expense.notes,
          ).joinToString(",") { escapeCsv(it) },
        )
      }

    return sb.toString()
  }

  private fun formatTimestamp(epochMs: Long): String =
    dateTimeFormatter.format(Instant.ofEpochMilli(epochMs))

  private fun formatNumber(value: Double, decimals: Int): String =
    String.format(Locale.US, "%.${decimals}f", value)

  private fun escapeCsv(raw: String): String {
    val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
    if (!needsQuotes) return raw
    return "\"${raw.replace("\"", "\"\"")}\""
  }
}
