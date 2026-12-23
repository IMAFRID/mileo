package com.mileo.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.mileo.app.data.model.FuelType

private val LightColorScheme = lightColorScheme(
  primary = MileoColors.BrandOrange,
  onPrimary = Color.White,
  primaryContainer = MileoColors.OrangeSoftBg,
  onPrimaryContainer = MileoColors.BrandOrange,
  secondary = MileoColors.WarmAmber,
  onSecondary = Color.White,
  secondaryContainer = MileoColors.OrangeSoftBg,
  onSecondaryContainer = MileoColors.InkDark,
  tertiary = MileoColors.EmeraldGreen,
  onTertiary = Color.White,
  tertiaryContainer = MileoColors.EmeraldSoftBg,
  onTertiaryContainer = MileoColors.EmeraldGreen,
  background = MileoColors.CanvasLight,
  onBackground = MileoColors.InkDark,
  surface = MileoColors.SurfaceWhite,
  onSurface = MileoColors.InkDark,
  surfaceVariant = MileoColors.CanvasLight,
  onSurfaceVariant = MileoColors.InkSecondary,
  outline = MileoColors.Hairline,
  outlineVariant = MileoColors.Hairline,
  error = MileoColors.AlertRed,
  onError = Color.White,
  errorContainer = MileoColors.AlertRedSoftBg,
  onErrorContainer = MileoColors.AlertRed,
)

private val DarkColorScheme = darkColorScheme(
  primary = MileoColors.BrandOrange,
  onPrimary = Color.White,
  primaryContainer = MileoColors.OrangeSoftBgDark,
  onPrimaryContainer = MileoColors.WarmAmber,
  secondary = MileoColors.WarmAmber,
  onSecondary = MileoColors.InkDark,
  secondaryContainer = MileoColors.SurfaceElevatedDark,
  onSecondaryContainer = MileoColors.InkLight,
  tertiary = MileoColors.EmeraldGreen,
  onTertiary = Color.White,
  tertiaryContainer = MileoColors.EmeraldSoftBgDark,
  onTertiaryContainer = MileoColors.EmeraldGreen,
  background = MileoColors.CanvasDark,
  onBackground = MileoColors.InkLight,
  surface = MileoColors.SurfaceDark,
  onSurface = MileoColors.InkLight,
  surfaceVariant = MileoColors.SurfaceElevatedDark,
  onSurfaceVariant = MileoColors.InkSecondaryDark,
  outline = MileoColors.HairlineDark,
  outlineVariant = MileoColors.HairlineDark,
  error = MileoColors.AlertRed,
  onError = Color.White,
  errorContainer = MileoColors.AlertRedSoftBgDark,
  onErrorContainer = MileoColors.AlertRed,
)

/**
 * Builds a Material 3 [ColorScheme] aligned with [paletteForFuelType].
 */
fun colorSchemeForFuelType(fuelType: FuelType, darkTheme: Boolean): ColorScheme {
  val palette = paletteForFuelType(fuelType, darkTheme)
  return if (darkTheme) {
    DarkColorScheme.copy(
      primary = palette.brandOrange,
      primaryContainer = palette.orangeSoftBg,
      onPrimaryContainer = palette.warmAmber,
      secondary = palette.warmAmber,
      background = palette.canvas,
      surface = palette.surface,
      surfaceVariant = palette.surfaceElevated,
    )
  } else {
    LightColorScheme.copy(
      primary = palette.brandOrange,
      primaryContainer = palette.orangeSoftBg,
      onPrimaryContainer = palette.brandOrange,
      secondary = palette.warmAmber,
      secondaryContainer = palette.orangeSoftBg,
      background = palette.canvas,
      surface = palette.surface,
      surfaceVariant = palette.canvas,
    )
  }
}

object MileoTheme {
  val palette: MileoPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalMileoPalette.current
}

@Composable
fun MileoTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  fuelType: FuelType = FuelType.PETROL,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    else -> colorSchemeForFuelType(fuelType, darkTheme)
  }

  val palette = paletteForFuelType(fuelType, darkTheme)
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !darkTheme
      controller.isAppearanceLightNavigationBars = !darkTheme
    }
  }

  CompositionLocalProvider(LocalMileoPalette provides palette) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = MileoTypography,
      content = content,
    )
  }
}
