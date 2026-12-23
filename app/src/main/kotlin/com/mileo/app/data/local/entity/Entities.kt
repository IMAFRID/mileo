package com.mileo.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mileo.app.data.model.ExpenseCategory
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.VehicleType

/** Registered vehicle tracked in the Mileo garage. */
@Entity(tableName = "vehicles")
data class VehicleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val registrationNumber: String,
  val vehicleType: VehicleType,
  val fuelType: FuelType,
  val tankCapacityLiters: Double,
  val currentOdometerKm: Double,
  val accentColorHex: Long = 0xFFFF5200,
  val isDefault: Boolean = false,
  val createdAtEpochMs: Long = System.currentTimeMillis(),
)

/** Fuel pump / station metadata and latest observed price & density readings. */
@Entity(tableName = "fuel_stations")
data class FuelStationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val brand: String,
  val area: String,
  val lastPricePerLiter: Double? = null,
  val lastDensityKgM3: Double? = null,
  val userRating: Float? = null,
  val notes: String = "",
  val createdAtEpochMs: Long = System.currentTimeMillis(),
)

/** Individual refuel transaction with optional BIS density, OCR summary, and photo URIs. */
@Entity(
  tableName = "fuel_logs",
  foreignKeys = [
    ForeignKey(
      entity = VehicleEntity::class,
      parentColumns = ["id"],
      childColumns = ["vehicleId"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = FuelStationEntity::class,
      parentColumns = ["id"],
      childColumns = ["stationId"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index("vehicleId"),
    Index("stationId"),
    Index("timestampEpochMs"),
  ],
)
data class FuelLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val vehicleId: Long,
  val stationId: Long?,
  val timestampEpochMs: Long,
  val odometerKm: Double,
  val totalAmountInr: Double,
  val pricePerLiterInr: Double,
  val liters: Double,
  val densityKgM3: Double? = null,
  val fillType: FillType = FillType.PARTIAL,
  val calculatedMileageKmPerL: Double? = null,
  val dispenserPhotoUri: String? = null,
  val odometerPhotoUri: String? = null,
  val ocrSummary: String = "",
  val notes: String = "",
  val isMissedPreviousFill: Boolean = false,
  val stationNameOverride: String? = null,
)

/** Non-fuel ownership or maintenance expense linked to a vehicle. */
@Entity(
  tableName = "expenses",
  foreignKeys = [
    ForeignKey(
      entity = VehicleEntity::class,
      parentColumns = ["id"],
      childColumns = ["vehicleId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index("vehicleId"),
    Index("timestampEpochMs"),
  ],
)
data class ExpenseEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val vehicleId: Long,
  val category: ExpenseCategory,
  val title: String,
  val amountInr: Double,
  val odometerKm: Double? = null,
  val timestampEpochMs: Long,
  val notes: String = "",
)

/** Scheduled odometer-based or date-based service reminder for a vehicle. */
@Entity(
  tableName = "service_reminders",
  foreignKeys = [
    ForeignKey(
      entity = VehicleEntity::class,
      parentColumns = ["id"],
      childColumns = ["vehicleId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index("vehicleId")],
)
data class ServiceReminderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val vehicleId: Long,
  val title: String,
  val dueOdometerKm: Double? = null,
  val dueDateEpochMs: Long? = null,
  val startOdometerKm: Double? = null,
  val intervalKm: Double? = null,
  val isCompleted: Boolean = false,
  val notes: String = "",
)
