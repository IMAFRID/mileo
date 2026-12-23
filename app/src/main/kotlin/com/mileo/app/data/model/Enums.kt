package com.mileo.app.data.model

/** Supported vehicle categories in Mileo. */
enum class VehicleType(val label: String) {
  BIKE("Bike"),
  SCOOTER("Scooter"),
  CAR("Car"),
  SUV("SUV"),
  HYBRID("Hybrid"),
}

/**
 * Supported fuel types with BIS (Bureau of Indian Standards) density bounds (kg/m³ at 15°C).
 * Optimal ranges represent clean, high-consistency fuel windows within BIS specifications.
 */
enum class FuelType(
  val label: String,
  val unit: String,
  val minDensityKgM3: Double?,
  val maxDensityKgM3: Double?,
  val optimalMinKgM3: Double?,
  val optimalMaxKgM3: Double?,
) {
  PETROL("Petrol", "L", 720.0, 775.0, 732.0, 755.0),
  POWER_PETROL("Power Petrol", "L", 720.0, 775.0, 735.0, 758.0),
  DIESEL("Diesel", "L", 810.0, 845.0, 820.0, 838.0),
  CNG("CNG", "kg", null, null, null, null),
  EV("EV", "kWh", null, null, null, null),
  ;

  /** Efficiency unit corresponding to this fuel type. */
  val mileageUnit: String
    get() = when (this) {
      EV -> "km/kWh"
      CNG -> "km/kg"
      PETROL, POWER_PETROL, DIESEL -> "km/L"
    }
}

/** Indicates whether a fuel stop filled the tank to auto-cutoff or was a partial top-up. */
enum class FillType(val label: String) {
  FULL_TANK("Full Tank"),
  PARTIAL("Partial Fill"),
}

/** Fuel purity / BIS density classification for a reading or station average. */
enum class DensityGrade(val label: String) {
  PURE_OPTIMAL("Pure • Optimal"),
  ACCEPTABLE("Within BIS Spec"),
  SUSPECT_LOW("Low Density Alert"),
  SUSPECT_HIGH("High Density Alert"),
  UNKNOWN("No Density Logged"),
}

/** Non-fuel vehicle ownership expense categories. */
enum class ExpenseCategory(val label: String) {
  SERVICE("Service"),
  INSURANCE("Insurance"),
  PUC("PUC"),
  TYRES("Tyres"),
  TOLL("Tolls"),
  ACCESSORIES("Accessories"),
  WASH("Wash"),
  OTHER("Other"),
}
