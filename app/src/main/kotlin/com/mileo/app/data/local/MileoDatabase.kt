package com.mileo.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.mileo.app.data.local.dao.ExpenseDao
import com.mileo.app.data.local.dao.FuelLogDao
import com.mileo.app.data.local.dao.FuelStationDao
import com.mileo.app.data.local.dao.ServiceReminderDao
import com.mileo.app.data.local.dao.VehicleDao
import com.mileo.app.data.local.entity.ExpenseEntity
import com.mileo.app.data.local.entity.FuelLogEntity
import com.mileo.app.data.local.entity.FuelStationEntity
import com.mileo.app.data.local.entity.ServiceReminderEntity
import com.mileo.app.data.local.entity.VehicleEntity

/** Central Room database for Mileo's garage, fuel logs, stations, expenses, and reminders. */
@Database(
  entities = [
    VehicleEntity::class,
    FuelStationEntity::class,
    FuelLogEntity::class,
    ExpenseEntity::class,
    ServiceReminderEntity::class,
  ],
  version = 3,
  exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MileoDatabase : RoomDatabase() {
  abstract fun vehicleDao(): VehicleDao
  abstract fun fuelStationDao(): FuelStationDao
  abstract fun fuelLogDao(): FuelLogDao
  abstract fun expenseDao(): ExpenseDao
  abstract fun serviceReminderDao(): ServiceReminderDao

  companion object {
    private const val DATABASE_NAME = "mileo.db"

    @Volatile
    private var INSTANCE: MileoDatabase? = null

    fun getInstance(context: Context): MileoDatabase =
      INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          MileoDatabase::class.java,
          DATABASE_NAME,
        )
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }

    suspend fun seedDemoDataIfEmpty(db: MileoDatabase) {
      DemoSeedData.seedIfEmpty(db)
    }
  }
}
