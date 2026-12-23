package com.mileo.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitFormatterTest {

  @Test
  fun formatEfficiency_evMetricAndImperial() {
    val metric = UnitFormatter.formatEfficiency(6.5, FuelType.EV, EfficiencyUnit.KM_PER_L)
    assertEquals("6.5" to "km/kWh", metric)

    val imperial = UnitFormatter.formatEfficiency(10.0, FuelType.EV, EfficiencyUnit.MPG_US)
    assertEquals("6.2" to "mi/kWh", imperial)
  }

  @Test
  fun formatEfficiency_cngMetricAndImperial() {
    val metric = UnitFormatter.formatEfficiency(22.0, FuelType.CNG, EfficiencyUnit.KM_PER_L)
    assertEquals("22.0" to "km/kg", metric)

    val imperial = UnitFormatter.formatEfficiency(20.0, FuelType.CNG, EfficiencyUnit.MPG_UK)
    assertEquals("12.4" to "mi/kg", imperial)
  }

  @Test
  fun formatEfficiency_liquidMpgUsAndLPer100Km() {
    val mpgUs = UnitFormatter.formatEfficiency(15.0, FuelType.PETROL, EfficiencyUnit.MPG_US)
    assertEquals("35.3" to "mpg", mpgUs)

    val lPer100 = UnitFormatter.formatEfficiency(15.0, FuelType.DIESEL, EfficiencyUnit.L_PER_100KM)
    assertEquals("6.7" to "L/100km", lPer100)
  }

  @Test
  fun formatEfficiency_zeroOrNegativeReturnsPlaceholder() {
    val zero = UnitFormatter.formatEfficiency(0.0, FuelType.PETROL, EfficiencyUnit.L_PER_100KM)
    assertEquals("--" to "L/100km", zero)
  }

  @Test
  fun formatDistance_andLabel() {
    assertEquals("km", UnitFormatter.distanceUnitLabel(EfficiencyUnit.KM_PER_L))
    assertEquals("mi", UnitFormatter.distanceUnitLabel(EfficiencyUnit.MPG_US))
    assertEquals(100.0, UnitFormatter.formatDistance(100.0, EfficiencyUnit.KM_PER_L), 0.001)
    assertEquals(62.1371, UnitFormatter.formatDistance(100.0, EfficiencyUnit.MPG_US), 0.001)
  }

  @Test
  fun formatCurrency_formatsSymbolsAndDecimals() {
    assertEquals("₹1,250", UnitFormatter.formatCurrency(1250.0, CurrencyOption.INR))
    assertEquals("$45.50", UnitFormatter.formatCurrency(45.5, CurrencyOption.USD, decimals = 2))
    assertEquals("-€12", UnitFormatter.formatCurrency(-12.0, CurrencyOption.EUR))
    assertEquals("AED 500", UnitFormatter.formatCurrency(500.0, CurrencyOption.AED))
  }
}
