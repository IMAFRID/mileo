package com.mileo.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.mileo.app.data.model.FuelType

/**
 * Swiggy-inspired Design Language System color tokens for Mileo.
 */
object MileoColors {
  // Brand & Accent
  val BrandOrange = Color(0xFFFF5200)
  val WarmAmber = Color(0xFFFC8019)
  val OrangeSoftBg = Color(0xFFFFF1E8)

  // Light Surfaces & Canvas
  val CanvasLight = Color(0xFFF4F5F8)
  val SurfaceWhite = Color(0xFFFFFFFF)
  val InkDark = Color(0xFF02060C)
  val InkSecondary = Color(0xFF3D4152)
  val InkMuted = Color(0xFF676A6D)
  val Hairline = Color(0xFFE9EBF0)

  // Semantic Status & Badges
  val EmeraldGreen = Color(0xFF1BA672)
  val EmeraldSoftBg = Color(0xFFE8F7F1)
  val AlertRed = Color(0xFFE53935)
  val AlertRedSoftBg = Color(0xFFFDECEC)
  val StarGold = Color(0xFFFFB300)

  // Dark Mode Variants
  val CanvasDark = Color(0xFF0E1014)
  val SurfaceDark = Color(0xFF181B22)
  val SurfaceElevatedDark = Color(0xFF21252F)
  val InkLight = Color(0xFFF5F6FA)
  val InkSecondaryDark = Color(0xFFC2C7D4)
  val InkMutedDark = Color(0xFF8E95A5)
  val HairlineDark = Color(0xFF292E3A)
  val OrangeSoftBgDark = Color(0xFF2E1A12)
  val EmeraldSoftBgDark = Color(0xFF102B22)
  val AlertRedSoftBgDark = Color(0xFF2F1718)
}

/**
 * Adaptive semantic palette resolved via [MileoTheme] for light and dark surfaces.
 */
@Immutable
data class MileoPalette(
  val isDark: Boolean,
  val brandOrange: Color,
  val warmAmber: Color,
  val orangeSoftBg: Color,
  val canvas: Color,
  val surface: Color,
  val surfaceElevated: Color,
  val inkPrimary: Color,
  val inkSecondary: Color,
  val inkMuted: Color,
  val hairline: Color,
  val emerald: Color,
  val emeraldSoftBg: Color,
  val alertRed: Color,
  val alertRedSoftBg: Color,
  val starGold: Color,
  val tooltipBg: Color,
  val tooltipText: Color,
)

internal val LightMileoPalette = MileoPalette(
  isDark = false,
  brandOrange = MileoColors.BrandOrange,
  warmAmber = MileoColors.WarmAmber,
  orangeSoftBg = MileoColors.OrangeSoftBg,
  canvas = MileoColors.CanvasLight,
  surface = MileoColors.SurfaceWhite,
  surfaceElevated = MileoColors.SurfaceWhite,
  inkPrimary = MileoColors.InkDark,
  inkSecondary = MileoColors.InkSecondary,
  inkMuted = MileoColors.InkMuted,
  hairline = MileoColors.Hairline,
  emerald = MileoColors.EmeraldGreen,
  emeraldSoftBg = MileoColors.EmeraldSoftBg,
  alertRed = MileoColors.AlertRed,
  alertRedSoftBg = MileoColors.AlertRedSoftBg,
  starGold = MileoColors.StarGold,
  tooltipBg = MileoColors.InkDark,
  tooltipText = MileoColors.SurfaceWhite,
)

internal val DarkMileoPalette = MileoPalette(
  isDark = true,
  brandOrange = MileoColors.BrandOrange,
  warmAmber = MileoColors.WarmAmber,
  orangeSoftBg = MileoColors.OrangeSoftBgDark,
  canvas = MileoColors.CanvasDark,
  surface = MileoColors.SurfaceDark,
  surfaceElevated = MileoColors.SurfaceElevatedDark,
  inkPrimary = MileoColors.InkLight,
  inkSecondary = MileoColors.InkSecondaryDark,
  inkMuted = MileoColors.InkMutedDark,
  hairline = MileoColors.HairlineDark,
  emerald = MileoColors.EmeraldGreen,
  emeraldSoftBg = MileoColors.EmeraldSoftBgDark,
  alertRed = MileoColors.AlertRed,
  alertRedSoftBg = MileoColors.AlertRedSoftBgDark,
  starGold = MileoColors.StarGold,
  tooltipBg = MileoColors.SurfaceElevatedDark,
  tooltipText = MileoColors.InkLight,
)

val LocalMileoPalette = staticCompositionLocalOf { LightMileoPalette }

/**
 * Resolves a fuel-type-aware [MileoPalette] so switching active vehicles dynamically themes the app.
 */
fun paletteForFuelType(fuelType: FuelType, darkTheme: Boolean): MileoPalette {
  val base = if (darkTheme) DarkMileoPalette else LightMileoPalette
  return when (fuelType) {
    FuelType.PETROL, FuelType.POWER_PETROL -> base
    FuelType.DIESEL -> base.copy(
      brandOrange = if (darkTheme) Color(0xFF2563EB) else Color(0xFF1D4ED8),
      warmAmber = if (darkTheme) Color(0xFF3B82F6) else Color(0xFF3B82F6),
      orangeSoftBg = if (darkTheme) Color(0xFF111E3E) else Color(0xFFEFF6FF),
    )
    FuelType.EV -> base.copy(
      brandOrange = if (darkTheme) Color(0xFF047857) else Color(0xFF047857),
      warmAmber = if (darkTheme) Color(0xFF059669) else Color(0xFF10B981),
      orangeSoftBg = if (darkTheme) Color(0xFF0D2B22) else Color(0xFFECFDF5),
    )
    FuelType.CNG -> base.copy(
      brandOrange = Color(0xFF0369A1),
      warmAmber = if (darkTheme) Color(0xFF0284C7) else Color(0xFF0EA5E9),
      orangeSoftBg = if (darkTheme) Color(0xFF0E293D) else Color(0xFFE0F2FE),
      canvas = if (darkTheme) Color(0xFF08131B) else Color(0xFFEBF6FC),
      surface = if (darkTheme) Color(0xFF10202C) else MileoColors.SurfaceWhite,
      surfaceElevated = if (darkTheme) Color(0xFF172B3A) else MileoColors.SurfaceWhite,
      hairline = if (darkTheme) Color(0xFF213B4E) else Color(0xFFD2E8F5),
    )
  }
}
