package com.mileo.app.data.model

import android.content.Context
import android.content.SharedPreferences
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/** Global app appearance theme mode. */
enum class AppThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark"),
}

/** Global efficiency display unit options. */
enum class EfficiencyUnit(
  val label: String,
  val shortUnit: String,
  val chipLabel: String,
  val isImperialDistance: Boolean,
) {
  KM_PER_L("Metric (km/L)", "km/L", "km/L", false),
  MPG_US("US (mi/gal)", "mpg", "US mpg", true),
  MPG_UK("UK (mi/gal)", "mpg", "UK mpg", true),
  L_PER_100KM("L/100km", "L/100km", "L/100km", false),
}

/** Global currency display options. */
enum class CurrencyOption(
  val code: String,
  val symbol: String,
  val displayName: String,
) {
  INR("INR", "₹", "Indian Rupee (₹)"),
  USD("USD", "$", "US Dollar ($)"),
  EUR("EUR", "€", "Euro (€)"),
  GBP("GBP", "£", "British Pound (£)"),
  AED("AED", "AED ", "UAE Dirham"),
  SGD("SGD", "S$", "Singapore Dollar (S$)"),
}

/** Persisted user unit, currency, and theme preferences. */
data class UserUnitSettings(
  val efficiencyUnit: EfficiencyUnit = EfficiencyUnit.KM_PER_L,
  val currency: CurrencyOption = CurrencyOption.INR,
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
)

/** Formats efficiency, distance, and currency values according to [UserUnitSettings]. */
object UnitFormatter {

  private const val KM_TO_MILES = 0.621371
  private const val KM_PER_L_TO_MPG_US = 2.35215
  private const val KM_PER_L_TO_MPG_UK = 2.82481
  private const val LITERS_TO_US_GAL = 0.264172
  private const val LITERS_TO_UK_GAL = 0.219969

  fun convertEfficiency(
    kmPerUnit: Double,
    fuelType: FuelType,
    unit: EfficiencyUnit,
  ): Double {
    if (kmPerUnit <= 0.0 || !kmPerUnit.isFinite()) return 0.0
    return when (fuelType) {
      FuelType.EV, FuelType.CNG -> if (unit.isImperialDistance) kmPerUnit * KM_TO_MILES else kmPerUnit
      else -> when (unit) {
        EfficiencyUnit.KM_PER_L -> kmPerUnit
        EfficiencyUnit.MPG_US -> kmPerUnit * KM_PER_L_TO_MPG_US
        EfficiencyUnit.MPG_UK -> kmPerUnit * KM_PER_L_TO_MPG_UK
        EfficiencyUnit.L_PER_100KM -> 100.0 / kmPerUnit
      }
    }
  }

  fun efficiencyUnitLabel(fuelType: FuelType, unit: EfficiencyUnit): String =
    when (fuelType) {
      FuelType.EV -> if (unit.isImperialDistance) "mi/kWh" else "km/kWh"
      FuelType.CNG -> if (unit.isImperialDistance) "mi/kg" else "km/kg"
      else -> unit.shortUnit
    }

  fun volumeUnitLabel(fuelType: FuelType, unit: EfficiencyUnit): String =
    when (fuelType) {
      FuelType.EV -> "kWh"
      FuelType.CNG -> "kg"
      else -> if (unit.isImperialDistance) "gal" else "L"
    }

  fun convertVolume(liters: Double, fuelType: FuelType, unit: EfficiencyUnit): Double =
    when (fuelType) {
      FuelType.EV, FuelType.CNG -> liters
      else -> when (unit) {
        EfficiencyUnit.MPG_US -> liters * LITERS_TO_US_GAL
        EfficiencyUnit.MPG_UK -> liters * LITERS_TO_UK_GAL
        else -> liters
      }
    }

  fun convertRatePerUnit(pricePerLiterInr: Double, fuelType: FuelType, unit: EfficiencyUnit): Double =
    when (fuelType) {
      FuelType.EV, FuelType.CNG -> pricePerLiterInr
      else -> when (unit) {
        EfficiencyUnit.MPG_US -> pricePerLiterInr / LITERS_TO_US_GAL
        EfficiencyUnit.MPG_UK -> pricePerLiterInr / LITERS_TO_UK_GAL
        else -> pricePerLiterInr
      }
    }

  fun distanceToKm(displayDistance: Double, unit: EfficiencyUnit): Double =
    if (unit.isImperialDistance) displayDistance / KM_TO_MILES else displayDistance

  fun formatEfficiency(
    kmPerUnit: Double,
    fuelType: FuelType,
    unit: EfficiencyUnit,
  ): Pair<String, String> {
    val label = efficiencyUnitLabel(fuelType, unit)
    if (kmPerUnit <= 0.0 || !kmPerUnit.isFinite()) {
      return "--" to label
    }
    return String.format(Locale.US, "%.1f", convertEfficiency(kmPerUnit, fuelType, unit)) to label
  }

  fun distanceUnitLabel(unit: EfficiencyUnit): String =
    if (unit.isImperialDistance) "mi" else "km"

  fun formatDistance(km: Double, unit: EfficiencyUnit): Double =
    if (unit.isImperialDistance) km * KM_TO_MILES else km

  fun formatCurrency(
    amount: Double,
    currency: CurrencyOption,
    decimals: Int = 0,
  ): String {
    val safeDecimals = decimals.coerceAtLeast(0)
    val sign = if (amount < 0) "-" else ""
    val formatted = String.format(Locale.US, "%,.${safeDecimals}f", abs(amount))
    return "$sign${currency.symbol}$formatted"
  }
}

/**
 * [SharedPreferences]-backed store for [UserUnitSettings] exposing a reactive [StateFlow].
 */
class PreferencesStore(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _settings = MutableStateFlow(readSettings())
  val settings: StateFlow<UserUnitSettings> = _settings.asStateFlow()

  fun updateEfficiencyUnit(unit: EfficiencyUnit) {
    prefs.edit().putString(KEY_EFFICIENCY_UNIT, unit.name).apply()
    _settings.value = _settings.value.copy(efficiencyUnit = unit)
  }

  fun updateCurrency(currency: CurrencyOption) {
    prefs.edit().putString(KEY_CURRENCY, currency.name).apply()
    _settings.value = _settings.value.copy(currency = currency)
  }

  fun updateThemeMode(themeMode: AppThemeMode) {
    prefs.edit().putString(KEY_THEME_MODE, themeMode.name).apply()
    _settings.value = _settings.value.copy(themeMode = themeMode)
  }

  private fun readSettings(): UserUnitSettings {
    val unitName = prefs.getString(KEY_EFFICIENCY_UNIT, null)
    val currencyName = prefs.getString(KEY_CURRENCY, null)
    val themeName = prefs.getString(KEY_THEME_MODE, null)
    val unit = EfficiencyUnit.entries.firstOrNull { it.name == unitName } ?: EfficiencyUnit.KM_PER_L
    val currency = CurrencyOption.entries.firstOrNull { it.name == currencyName } ?: CurrencyOption.INR
    val theme = AppThemeMode.entries.firstOrNull { it.name == themeName } ?: AppThemeMode.SYSTEM
    return UserUnitSettings(efficiencyUnit = unit, currency = currency, themeMode = theme)
  }

  private companion object {
    const val PREFS_NAME = "mileo_user_preferences"
    const val KEY_EFFICIENCY_UNIT = "efficiency_unit"
    const val KEY_CURRENCY = "currency_option"
    const val KEY_THEME_MODE = "theme_mode"
  }
}
