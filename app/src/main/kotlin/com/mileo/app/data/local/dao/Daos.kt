package com.mileo.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.mileo.app.data.local.entity.ExpenseEntity
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.ServiceReminderEntity
import com.mileo.app.data.local.entity.VehicleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VehicleDao {
  @Query("SELECT * FROM vehicles ORDER BY isDefault DESC, createdAtEpochMs ASC")
  fun observeAll(): Flow<List<VehicleEntity>>

  @Query("SELECT * FROM vehicles ORDER BY isDefault DESC, createdAtEpochMs ASC")
  suspend fun getAllOnce(): List<VehicleEntity>

  @Query("SELECT * FROM vehicles WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): VehicleEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(vehicle: VehicleEntity): Long

  @Update
  suspend fun update(vehicle: VehicleEntity)

  @Delete
  suspend fun delete(vehicle: VehicleEntity)

  @Query("UPDATE vehicles SET isDefault = 0")
  suspend fun clearDefaultFlags()

  @Query("UPDATE vehicles SET isDefault = 1 WHERE id = :id")
  suspend fun setDefault(id: Long)
}

@Dao
interface FuelStationDao {
  @Query("SELECT * FROM fuel_stations ORDER BY name ASC")
  fun observeAll(): Flow<List<FuelStationEntity>>

  @Query("SELECT * FROM fuel_stations ORDER BY name ASC")
  suspend fun getAllOnce(): List<FuelStationEntity>

  @Query("SELECT * FROM fuel_stations WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): FuelStationEntity?

  @Query("SELECT * FROM fuel_stations WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
  suspend fun findByName(name: String): FuelStationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(station: FuelStationEntity): Long

  @Update
  suspend fun update(station: FuelStationEntity)

  @Delete
  suspend fun delete(station: FuelStationEntity)
}

@Dao
interface FuelLogDao {
  @Query("SELECT * FROM fuel_logs ORDER BY timestampEpochMs DESC, odometerKm DESC")
  fun observeAll(): Flow<List<FuelLogEntity>>

  @Query("SELECT * FROM fuel_logs WHERE vehicleId = :vehicleId ORDER BY odometerKm ASC, timestampEpochMs ASC")
  fun observeByVehicle(vehicleId: Long): Flow<List<FuelLogEntity>>

  @Query("SELECT * FROM fuel_logs WHERE vehicleId = :vehicleId ORDER BY odometerKm ASC, timestampEpochMs ASC")
  suspend fun getByVehicleOnce(vehicleId: Long): List<FuelLogEntity>

  @Query("SELECT * FROM fuel_logs ORDER BY timestampEpochMs DESC, odometerKm DESC")
  suspend fun getAllOnce(): List<FuelLogEntity>

  @Query("SELECT * FROM fuel_logs WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): FuelLogEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(log: FuelLogEntity): Long

  @Update
  suspend fun update(log: FuelLogEntity)

  @Query("DELETE FROM fuel_logs WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface ExpenseDao {
  @Query("SELECT * FROM expenses WHERE vehicleId = :vehicleId ORDER BY timestampEpochMs DESC")
  fun observeByVehicle(vehicleId: Long): Flow<List<ExpenseEntity>>

  @Query("SELECT * FROM expenses ORDER BY timestampEpochMs DESC")
  fun observeAll(): Flow<List<ExpenseEntity>>

  @Query("SELECT * FROM expenses ORDER BY timestampEpochMs DESC")
  suspend fun getAllOnce(): List<ExpenseEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(expense: ExpenseEntity): Long

  @Query("DELETE FROM expenses WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface ServiceReminderDao {
  @Query(
    "SELECT * FROM service_reminders WHERE vehicleId = :vehicleId " +
      "ORDER BY isCompleted ASC, dueDateEpochMs ASC, dueOdometerKm ASC"
  )
  fun observeByVehicle(vehicleId: Long): Flow<List<ServiceReminderEntity>>

  @Query("SELECT * FROM service_reminders WHERE vehicleId = :vehicleId")
  suspend fun getByVehicleOnce(vehicleId: Long): List<ServiceReminderEntity>

  @Query(
    "SELECT * FROM service_reminders ORDER BY isCompleted ASC, dueDateEpochMs ASC, dueOdometerKm ASC"
  )
  fun observeAll(): Flow<List<ServiceReminderEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(reminder: ServiceReminderEntity): Long

  @Update
  suspend fun update(reminder: ServiceReminderEntity)

  @Query("DELETE FROM service_reminders WHERE id = :id")
  suspend fun deleteById(id: Long)
}
