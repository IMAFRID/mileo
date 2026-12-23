package com.mileo.app.data.local

import androidx.room.TypeConverter
import com.mileo.app.data.model.ExpenseCategory
import com.mileo.app.data.model.FillType
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.VehicleType

/** Room type converters for persisting Mileo domain enums as stable string names. */
class Converters {
  @TypeConverter
  fun fromVehicleType(value: VehicleType): String = value.name

  @TypeConverter
  fun toVehicleType(value: String): VehicleType = VehicleType.valueOf(value)

  @TypeConverter
  fun fromFuelType(value: FuelType): String = value.name

  @TypeConverter
  fun toFuelType(value: String): FuelType = FuelType.valueOf(value)

  @TypeConverter
  fun fromFillType(value: FillType): String = value.name

  @TypeConverter
  fun toFillType(value: String): FillType = FillType.valueOf(value)

  @TypeConverter
  fun fromExpenseCategory(value: ExpenseCategory): String = value.name

  @TypeConverter
  fun toExpenseCategory(value: String): ExpenseCategory = ExpenseCategory.valueOf(value)
}
