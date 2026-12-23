package com.mileo.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.EvStation
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ElectricScooter
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.data.model.UserUnitSettings
import com.mileo.app.ui.theme.MileoColors
import com.mileo.app.ui.theme.MileoNumericStyles
import com.mileo.app.ui.theme.MileoTheme
import java.util.Locale

@Composable
private fun rememberBouncyScale(interactionSource: MutableInteractionSource): Float {
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed) 0.965f else 1f,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioMediumBouncy,
      stiffness = Spring.StiffnessMedium,
    ),
    label = "bouncy_scale",
  )
  return scale
}

/**
 * Swiggy-inspired top vehicle selector bar with pin icon, vehicle switcher, reg/fuel badges, and quick `+ Scan` pill.
 */
@Composable
fun VehicleHeaderBar(
  vehicleName: String,
  regNumber: String,
  vehicleTypeLabel: String,
  fuelTypeLabel: String,
  onSwitchVehicleClick: () -> Unit,
  onAddFuelClick: () -> Unit,
  modifier: Modifier = Modifier,
  rightPillLabel: String = "+ Scan",
  rightPillIcon: ImageVector = Icons.Rounded.QrCodeScanner,
  rightPillSoftStyle: Boolean = false,
  isDarkTheme: Boolean = false,
  onToggleThemeClick: (() -> Unit)? = null,
) {
  val palette = MileoTheme.palette
  val switchInteraction = remember { MutableInteractionSource() }
  val scanInteraction = remember { MutableInteractionSource() }
  val switchScale = rememberBouncyScale(switchInteraction)
  val scanScale = rememberBouncyScale(scanInteraction)

  val vehicleIcon = remember(vehicleTypeLabel, fuelTypeLabel) {
    when {
      fuelTypeLabel.equals("EV", ignoreCase = true) &&
        (vehicleTypeLabel.contains("bike", ignoreCase = true) ||
          vehicleTypeLabel.contains("scooter", ignoreCase = true)) -> Icons.Rounded.ElectricScooter
      vehicleTypeLabel.contains("bike", ignoreCase = true) ||
        vehicleTypeLabel.contains("scooter", ignoreCase = true) ||
        vehicleTypeLabel.contains("2w", ignoreCase = true) -> Icons.Rounded.TwoWheeler
      else -> Icons.Rounded.DirectionsCar
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    color = palette.surface,
  ) {
    Column {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        // Left: Swiggy-style Location/Vehicle Switcher
        Row(
          modifier = Modifier
            .weight(1f)
            .graphicsLayer {
              scaleX = switchScale
              scaleY = switchScale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
              interactionSource = switchInteraction,
              indication = null,
              onClick = onSwitchVehicleClick,
            )
            .padding(end = 10.dp, top = 2.dp, bottom = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(40.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(palette.orangeSoftBg),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = vehicleIcon,
              contentDescription = "Active vehicle",
              tint = palette.brandOrange,
              modifier = Modifier.size(22.dp),
            )
          }

          Spacer(modifier = Modifier.width(10.dp))

          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = vehicleName,
                style = MaterialTheme.typography.titleLarge.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 16.sp,
                ),
                color = palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              Spacer(modifier = Modifier.width(2.dp))
              Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Switch vehicle",
                tint = palette.brandOrange,
                modifier = Modifier.size(22.dp),
              )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = vehicleIcon,
                contentDescription = null,
                tint = palette.inkMuted,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = regNumber,
                style = MaterialTheme.typography.labelMedium.copy(
                  fontFeatureSettings = "tnum",
                  letterSpacing = 0.4.sp,
                ),
                color = palette.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(6.dp))
                  .background(palette.orangeSoftBg)
                  .padding(horizontal = 6.dp, vertical = 2.dp),
              ) {
                Text(
                  text = fuelTypeLabel.uppercase(Locale.US),
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                  color = palette.brandOrange,
                )
              }
            }
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (onToggleThemeClick != null) {
            Surface(
              onClick = onToggleThemeClick,
              shape = CircleShape,
              color = palette.canvas,
              border = BorderStroke(1.dp, palette.hairline),
              modifier = Modifier.size(36.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                  contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode",
                  tint = palette.inkPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }

          // Right: Tactile Action / Weather Pill
          Surface(
            modifier = Modifier
              .heightIn(min = 40.dp)
              .graphicsLayer {
                scaleX = scanScale
                scaleY = scanScale
              }
              .clip(RoundedCornerShape(50))
              .clickable(
                interactionSource = scanInteraction,
                indication = null,
                onClick = onAddFuelClick,
              ),
            shape = RoundedCornerShape(50),
            color = if (rightPillSoftStyle) palette.orangeSoftBg else palette.brandOrange,
            shadowElevation = if (rightPillSoftStyle) 0.dp else 4.dp,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = rightPillIcon,
                contentDescription = rightPillLabel,
                tint = if (rightPillSoftStyle) palette.brandOrange else Color.White,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = rightPillLabel,
                style = MaterialTheme.typography.labelLarge,
                color = if (rightPillSoftStyle) palette.brandOrange else Color.White,
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }
      }
      HorizontalDivider(thickness = 1.dp, color = palette.hairline)
    }
  }
}

/**
 * Horizontal filter chip row with Swiggy-style animated dark/orange active state.
 */
@Composable
fun SwiggyFilterPillRow(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette

  LazyRow(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    itemsIndexed(options) { index, label ->
      val isSelected = index == selectedIndex
      val interaction = remember { MutableInteractionSource() }
      val scale = rememberBouncyScale(interaction)

      val bgColor by animateColorAsState(
        targetValue = when {
          isSelected && !palette.isDark -> MileoColors.InkDark
          isSelected && palette.isDark -> palette.brandOrange
          else -> palette.surface
        },
        animationSpec = tween(durationMillis = 200),
        label = "pill_bg",
      )
      val borderColor by animateColorAsState(
        targetValue = when {
          isSelected -> palette.brandOrange
          else -> palette.hairline
        },
        animationSpec = tween(durationMillis = 200),
        label = "pill_border",
      )
      val textColor by animateColorAsState(
        targetValue = if (isSelected) Color.White else palette.inkSecondary,
        animationSpec = tween(durationMillis = 200),
        label = "pill_text",
      )

      Surface(
        modifier = Modifier
          .heightIn(min = 38.dp)
          .graphicsLayer {
            scaleX = scale
            scaleY = scale
          }
          .clip(RoundedCornerShape(50))
          .clickable(
            interactionSource = interaction,
            indication = null,
            onClick = { onSelect(index) },
          ),
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (isSelected) 2.dp else 0.dp,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (isSelected && !palette.isDark) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(palette.brandOrange),
            )
          }
          Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
              fontSize = 13.sp,
            ),
            color = textColor,
            maxLines = 1,
          )
        }
      }
    }
  }
}

/**
 * Swiggy-hero-card aesthetic Bento mileage summary with orange gradient, Peak/Drop pills, and scan CTA.
 */
@Composable
fun BentoHeroMileageCard(
  avgMileage: String,
  latestMileage: String?,
  peakMileage: String?,
  dropMileage: String?,
  costPerKm: String,
  totalSpendMonth: String,
  onScanFuelClick: () -> Unit,
  modifier: Modifier = Modifier,
  heroTitle: String = "AVG MILEAGE",
  spendLabel: String = "THIS MONTH",
  mileageUnit: String = "km/L",
  costPerDistanceLabel: String = "COST / KM",
  scanCtaLabel: String = "Scan Pump & Odo",
  scanCtaIcon: ImageVector = Icons.Rounded.QrCodeScanner,
) {
  val palette = MileoTheme.palette
  val ctaInteraction = remember { MutableInteractionSource() }
  val ctaScale = rememberBouncyScale(ctaInteraction)
  val midGradientColor = remember(palette.brandOrange, palette.warmAmber) {
    lerp(palette.brandOrange, palette.warmAmber, 0.45f)
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .shadow(
        elevation = 10.dp,
        shape = RoundedCornerShape(22.dp),
        ambientColor = palette.brandOrange.copy(alpha = 0.35f),
        spotColor = palette.brandOrange.copy(alpha = 0.35f),
      )
      .clip(RoundedCornerShape(22.dp))
      .background(
        brush = Brush.linearGradient(
          colors = listOf(
            palette.brandOrange,
            midGradientColor,
            palette.warmAmber,
          ),
        ),
      ),
  ) {
    // Decorative subtle radial highlight circles
    Canvas(modifier = Modifier.matchParentSize()) {
      drawCircle(
        color = Color.White.copy(alpha = 0.10f),
        radius = size.height * 0.65f,
        center = Offset(size.width * 0.92f, size.height * 0.12f),
      )
      drawCircle(
        color = Color.White.copy(alpha = 0.06f),
        radius = size.height * 0.45f,
        center = Offset(size.width * 0.12f, size.height * 0.95f),
      )
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(18.dp),
    ) {
      // Top Label + Latest pill
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.18f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Speed,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(13.dp),
          )
          Text(
            text = heroTitle,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
            color = Color.White,
          )
        }

        if (!latestMileage.isNullOrBlank()) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .background(MileoColors.InkDark.copy(alpha = 0.25f))
              .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Text(
              text = "Last: $latestMileage",
              style = MileoNumericStyles.BadgeNumber,
              color = Color.White,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Big Tabular Mileage Readout
      Row(
        verticalAlignment = Alignment.Bottom,
      ) {
        Text(
          text = avgMileage,
          style = MileoNumericStyles.HeroMetric,
          color = Color.White,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = mileageUnit,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = Color.White.copy(alpha = 0.88f),
          modifier = Modifier.padding(bottom = 7.dp),
        )
      }

      // Peak vs Drop Mini-Pills
      if (!peakMileage.isNullOrBlank() || !dropMileage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (!peakMileage.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(50),
              color = Color.White.copy(alpha = 0.94f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MileoColors.EmeraldGreen),
                )
                Text(
                  text = "▲ Peak $peakMileage",
                  style = MileoNumericStyles.BadgeNumber,
                  color = MileoColors.EmeraldGreen,
                )
              }
            }
          }

          if (!dropMileage.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(50),
              color = Color.White.copy(alpha = 0.94f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MileoColors.AlertRed),
                )
                Text(
                  text = "▼ Drop $dropMileage",
                  style = MileoNumericStyles.BadgeNumber,
                  color = MileoColors.AlertRed,
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Bottom Bento Row: Cost/km + Month Spend + White CTA Pill
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MileoColors.InkDark.copy(alpha = 0.18f),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            Column {
              Text(
                text = costPerDistanceLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = Color.White.copy(alpha = 0.78f),
              )
              Text(
                text = costPerKm,
                style = MileoNumericStyles.RowAmount,
                color = Color.White,
              )
            }

            Box(
              modifier = Modifier
                .width(1.dp)
                .height(26.dp)
                .background(Color.White.copy(alpha = 0.24f)),
            )

            Column {
              Text(
                text = spendLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = Color.White.copy(alpha = 0.78f),
              )
              Text(
                text = totalSpendMonth,
                style = MileoNumericStyles.RowAmount,
                color = Color.White,
              )
            }
          }

          Surface(
            modifier = Modifier
              .heightIn(min = 38.dp)
              .graphicsLayer {
                scaleX = ctaScale
                scaleY = ctaScale
              }
              .clip(RoundedCornerShape(50))
              .clickable(
                interactionSource = ctaInteraction,
                indication = null,
                onClick = onScanFuelClick,
              ),
            shape = RoundedCornerShape(50),
            color = Color.White,
            shadowElevation = 3.dp,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = scanCtaIcon,
                contentDescription = null,
                tint = palette.brandOrange,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = scanCtaLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = palette.brandOrange,
                maxLines = 1,
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Swiggy restaurant-listing-style fuel station card with gradient brand banner, density badge, star rating, and mileage stats.
 */
@Composable
fun SwiggyStationCard(
  name: String,
  brand: String,
  area: String,
  ratingScore: Double,
  densityKgM3: Double?,
  densityGradeLabel: String,
  isPureDensity: Boolean,
  isSuspectDensity: Boolean,
  avgDeliveredMileage: Double?,
  lastPricePerLiter: Double?,
  visitCount: Int,
  badgeText: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  avgMileageLabel: String? = null,
  lastPriceLabel: String? = null,
  fuelType: FuelType = FuelType.PETROL,
  unitSettings: UserUnitSettings = UserUnitSettings(),
) {
  val palette = MileoTheme.palette
  val interaction = remember { MutableInteractionSource() }
  val scale = rememberBouncyScale(interaction)
  val supportsDensity = fuelType.minDensityKgM3 != null

  val bannerGradient = remember(brand, fuelType) { stationBannerColors(brand, fuelType) }
  val overlayBadgeColor = when {
    isSuspectDensity -> MileoColors.AlertRed
    isPureDensity -> MileoColors.EmeraldGreen
    fuelType == FuelType.EV -> Color(0xFF047857)
    fuelType == FuelType.CNG -> Color(0xFF0369A1)
    else -> MileoColors.InkDark.copy(alpha = 0.86f)
  }

  val densityStripText = buildString {
    if (badgeText.isNotBlank()) {
      append(badgeText)
    } else {
      append(densityGradeLabel.uppercase(Locale.US))
    }
    if (densityKgM3 != null) {
      append(" • ${formatDecimal(densityKgM3, 1)} kg/m³")
    }
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .clip(RoundedCornerShape(18.dp))
      .clickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick,
      ),
    shape = RoundedCornerShape(18.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
    shadowElevation = if (palette.isDark) 0.dp else 3.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      // Top Gradient Brand Banner
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(104.dp)
          .background(Brush.linearGradient(bannerGradient)),
      ) {
        // Subtle watermark icon
        Icon(
          imageVector = if (fuelType == FuelType.EV) Icons.Rounded.EvStation else Icons.Rounded.LocalGasStation,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.14f),
          modifier = Modifier
            .size(92.dp)
            .align(Alignment.CenterEnd)
            .offset(x = (-10).dp, y = 4.dp),
        )

        // Bottom dark scrim for legible overlaid badge
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .align(Alignment.BottomCenter)
            .background(
              Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
              ),
            ),
        )

        // Top-left Brand Pill
        Surface(
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(12.dp),
          shape = RoundedCornerShape(8.dp),
          color = Color.White.copy(alpha = 0.92f),
        ) {
          Text(
            text = brand.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.6.sp,
            ),
            color = MileoColors.InkDark,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }

        // Top-right Visit Count Chip
        Surface(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(12.dp),
          shape = RoundedCornerShape(50),
          color = Color.Black.copy(alpha = 0.42f),
        ) {
          Text(
            text = if (visitCount == 1) "1 visit" else "$visitCount visits",
            style = MileoNumericStyles.BadgeNumber,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
          )
        }

        // Bottom-left Swiggy-style Offer/Density Badge (hidden for EV/CNG without BIS density)
        if (supportsDensity) {
          Surface(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(8.dp),
            color = overlayBadgeColor,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = when {
                  isSuspectDensity -> Icons.Rounded.WarningAmber
                  isPureDensity -> Icons.Rounded.Verified
                  else -> Icons.Rounded.Science
                },
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text = densityStripText,
                style = MileoNumericStyles.BadgeNumber.copy(fontSize = 10.5.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      // Station Body
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
      ) {
        Text(
          text = name,
          style = MaterialTheme.typography.titleLarge.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,
          ),
          color = palette.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(3.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.LocationOn,
            contentDescription = null,
            tint = palette.inkMuted,
            modifier = Modifier.size(13.dp),
          )
          Text(
            text = area,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Spacer(modifier = Modifier.height(9.dp))

        // Rating + Avg Mileage + Price Row
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
          verticalArrangement = Arrangement.spacedBy(4.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            modifier = Modifier
              .size(19.dp)
              .clip(CircleShape)
              .background(
                when {
                  ratingScore >= 4.0 -> MileoColors.EmeraldGreen
                  ratingScore >= 3.0 -> MileoColors.WarmAmber
                  else -> MileoColors.AlertRed
                },
              ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Star,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(12.dp),
            )
          }

          Text(
            text = formatDecimal(ratingScore, 1),
            style = MaterialTheme.typography.labelLarge.copy(
              fontFeatureSettings = "tnum",
              fontWeight = FontWeight.ExtraBold,
            ),
            color = palette.inkPrimary,
          )

          if (avgMileageLabel != null || avgDeliveredMileage != null) {
            Text("•", color = palette.inkMuted, style = MaterialTheme.typography.bodyMedium)
            val resolvedAvgMileage = avgMileageLabel ?: run {
              val (effVal, effUnit) = UnitFormatter.formatEfficiency(
                kmPerUnit = avgDeliveredMileage!!,
                fuelType = fuelType,
                unit = unitSettings.efficiencyUnit,
              )
              "$effVal $effUnit"
            }
            Text(
              text = "Avg $resolvedAvgMileage",
              style = MaterialTheme.typography.labelLarge.copy(
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Bold,
              ),
              color = palette.inkSecondary,
            )
          }

          if (lastPriceLabel != null || lastPricePerLiter != null) {
            Text("•", color = palette.inkMuted, style = MaterialTheme.typography.bodyMedium)
            val resolvedPrice = lastPriceLabel ?: run {
              val rate = UnitFormatter.convertRatePerUnit(
                lastPricePerLiter!!,
                fuelType,
                unitSettings.efficiencyUnit,
              )
              val volLabel = UnitFormatter.volumeUnitLabel(fuelType, unitSettings.efficiencyUnit)
              "${UnitFormatter.formatCurrency(rate, unitSettings.currency, 1)}/$volLabel"
            }
            Text(
              text = resolvedPrice,
              style = MaterialTheme.typography.labelLarge.copy(
                fontFeatureSettings = "tnum",
              ),
              color = palette.inkMuted,
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(thickness = 1.dp, color = palette.hairline)
        Spacer(modifier = Modifier.height(9.dp))

        // Bottom Density / Station Tag Row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val (chipBg, chipFg, chipLabel) = when {
            supportsDensity && isSuspectDensity -> Triple(palette.alertRedSoftBg, palette.alertRed, densityGradeLabel)
            supportsDensity && isPureDensity -> Triple(palette.emeraldSoftBg, palette.emerald, densityGradeLabel)
            supportsDensity -> Triple(palette.orangeSoftBg, palette.brandOrange, densityGradeLabel)
            fuelType == FuelType.EV -> Triple(palette.orangeSoftBg, palette.brandOrange, "EV Fast Grid")
            else -> Triple(palette.orangeSoftBg, palette.brandOrange, "CNG Station")
          }
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(chipBg)
              .padding(horizontal = 8.dp, vertical = 4.dp),
          ) {
            Text(
              text = chipLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
              color = chipFg,
            )
          }

          Text(
            text = if (supportsDensity) "View logs & density →" else "View logs & stats →",
            style = MaterialTheme.typography.labelMedium,
            color = palette.brandOrange,
          )
        }
      }
    }
  }
}

/**
 * Fuel log history timeline item with Peak/Drop callout badges, density pill, and full/partial tag.
 */
@Composable
fun FuelLogTimelineRow(
  dateLabel: String,
  stationName: String,
  amountInr: Double,
  liters: Double,
  pricePerLiter: Double,
  odometerKm: Double,
  densityKgM3: Double?,
  mileageKmPerL: Double?,
  isFullTank: Boolean,
  isPeak: Boolean,
  isDrop: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  fuelType: FuelType = FuelType.PETROL,
  unitSettings: UserUnitSettings = UserUnitSettings(),
) {
  val palette = MileoTheme.palette
  val interaction = remember { MutableInteractionSource() }
  val scale = rememberBouncyScale(interaction)

  val dotColor = when {
    isPeak -> MileoColors.EmeraldGreen
    isDrop -> MileoColors.AlertRed
    else -> palette.brandOrange
  }

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .clip(RoundedCornerShape(16.dp))
      .clickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick,
      ),
    shape = RoundedCornerShape(16.dp),
    color = palette.surface,
    border = BorderStroke(
      width = if (isPeak || isDrop) 1.25.dp else 1.dp,
      color = when {
        isPeak -> MileoColors.EmeraldGreen.copy(alpha = 0.45f)
        isDrop -> MileoColors.AlertRed.copy(alpha = 0.45f)
        else -> palette.hairline
      },
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalAlignment = Alignment.Top,
    ) {
      // Left Icon Marker
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(RoundedCornerShape(11.dp))
          .background(
            when {
              isPeak -> palette.emeraldSoftBg
              isDrop -> palette.alertRedSoftBg
              else -> palette.orangeSoftBg
            },
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (fuelType == FuelType.EV) Icons.Rounded.EvStation else Icons.Rounded.LocalGasStation,
          contentDescription = null,
          tint = dotColor,
          modifier = Modifier.size(20.dp),
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      // Middle Info Column
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stationName,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = palette.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(2.dp))

        val convertedOdo = UnitFormatter.formatDistance(odometerKm, unitSettings.efficiencyUnit)
        val distUnit = UnitFormatter.distanceUnitLabel(unitSettings.efficiencyUnit)
        Text(
          text = "$dateLabel • ${formatGroupedNumber(convertedOdo)} $distUnit",
          style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
          color = palette.inkMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Badges Row: Peak / Drop / Mileage / Density / Tank Type
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          if (isPeak) {
            MiniPillBadge(
              text = "▲ Peak",
              bg = palette.emeraldSoftBg,
              fg = palette.emerald,
            )
          } else if (isDrop) {
            MiniPillBadge(
              text = "▼ Drop",
              bg = palette.alertRedSoftBg,
              fg = palette.alertRed,
            )
          }

          if (mileageKmPerL != null) {
            val mileageBg = when {
              isPeak -> palette.emeraldSoftBg
              isDrop -> palette.alertRedSoftBg
              else -> palette.canvas
            }
            val mileageFg = when {
              isPeak -> palette.emerald
              isDrop -> palette.alertRed
              else -> palette.inkPrimary
            }
            val (effVal, effUnit) = UnitFormatter.formatEfficiency(
              kmPerUnit = mileageKmPerL,
              fuelType = fuelType,
              unit = unitSettings.efficiencyUnit,
            )
            MiniPillBadge(
              text = "$effVal $effUnit",
              bg = mileageBg,
              fg = mileageFg,
            )
          }

          if (fuelType.minDensityKgM3 != null && densityKgM3 != null) {
            MiniPillBadge(
              text = "${formatDecimal(densityKgM3, 0)} kg/m³",
              bg = palette.canvas,
              fg = palette.inkSecondary,
            )
          }

          val fillLabel = when {
            fuelType == FuelType.EV && isFullTank -> "Full Charge"
            fuelType == FuelType.EV -> "Top-Up"
            isFullTank -> "Full"
            else -> "Partial"
          }
          MiniPillBadge(
            text = fillLabel,
            bg = if (isFullTank) palette.orangeSoftBg else palette.canvas,
            fg = if (isFullTank) palette.brandOrange else palette.inkMuted,
          )
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      // Right Amount & Volume Summary
      Column(horizontalAlignment = Alignment.End) {
        val volValue = UnitFormatter.convertVolume(liters, fuelType, unitSettings.efficiencyUnit)
        val volUnit = UnitFormatter.volumeUnitLabel(fuelType, unitSettings.efficiencyUnit)
        val rateValue = UnitFormatter.convertRatePerUnit(pricePerLiter, fuelType, unitSettings.efficiencyUnit)
        Text(
          text = UnitFormatter.formatCurrency(amountInr, unitSettings.currency, 0),
          style = MileoNumericStyles.RowAmount,
          color = palette.inkPrimary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "${formatDecimal(volValue, 2)} $volUnit",
          style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
          color = palette.inkSecondary,
        )
        Text(
          text = "${UnitFormatter.formatCurrency(rateValue, unitSettings.currency, 1)}/$volUnit",
          style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 11.sp,
            fontFeatureSettings = "tnum",
          ),
          color = palette.inkMuted,
        )
      }
    }
  }
}

@Composable
private fun MiniPillBadge(
  text: String,
  bg: Color,
  fg: Color,
) {
  Box(
    modifier = Modifier
      .clip(RoundedCornerShape(6.dp))
      .background(bg)
      .padding(horizontal = 6.dp, vertical = 3.dp),
  ) {
    Text(
      text = text,
      style = MileoNumericStyles.BadgeNumber.copy(fontSize = 10.sp),
      color = fg,
      maxLines = 1,
    )
  }
}

/**
 * Custom Compose Canvas horizontal gauge visualizing BIS fuel density range, optimal emerald zone, and live pin marker.
 */
@Composable
fun DensityBisGauge(
  densityKgM3: Double?,
  minSpec: Double,
  maxSpec: Double,
  optimalMin: Double,
  optimalMax: Double,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val safeSpan = (maxSpec - minSpec).takeIf { it > 0.0 } ?: 1.0
  // Extend visual padding slightly outside BIS limits so out-of-spec values remain visible
  val visualMin = minSpec - safeSpan * 0.15
  val visualMax = maxSpec + safeSpan * 0.15
  val visualSpan = (visualMax - visualMin).coerceAtLeast(1.0)

  val targetFraction = if (densityKgM3 != null) {
    ((densityKgM3 - visualMin) / visualSpan).toFloat().coerceIn(0.03f, 0.97f)
  } else {
    0.5f
  }

  val animatedFraction by animateFloatAsState(
    targetValue = targetFraction,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioMediumBouncy,
      stiffness = Spring.StiffnessLow,
    ),
    label = "density_pin_fraction",
  )

  val isOptimal = densityKgM3 != null && densityKgM3 in optimalMin..optimalMax
  val isWithinBis = densityKgM3 != null && densityKgM3 in minSpec..maxSpec
  val statusColor = when {
    densityKgM3 == null -> palette.inkMuted
    isOptimal -> MileoColors.EmeraldGreen
    isWithinBis -> MileoColors.WarmAmber
    else -> MileoColors.AlertRed
  }
  val statusLabel = when {
    densityKgM3 == null -> "No Reading"
    isOptimal -> "Pure • Optimal BIS"
    isWithinBis -> "Within BIS Spec"
    else -> "Suspect • Out of BIS"
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "Fuel Density Gauge (BIS)",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = palette.inkPrimary,
          )
          Text(
            text = if (densityKgM3 != null) {
              "${formatDecimal(densityKgM3, 1)} kg/m³ measured"
            } else {
              "Add density from pump display"
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = palette.inkMuted,
          )
        }

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
              when {
                densityKgM3 == null -> palette.canvas
                isOptimal -> palette.emeraldSoftBg
                isWithinBis -> palette.orangeSoftBg
                else -> palette.alertRedSoftBg
              },
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            color = statusColor,
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(34.dp),
      ) {
        val trackHeight = 10.dp.toPx()
        val trackTop = size.height - trackHeight - 4.dp.toPx()
        val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

        val bisStartX = (((minSpec - visualMin) / visualSpan).toFloat().coerceIn(0f, 1f)) * size.width
        val bisEndX = (((maxSpec - visualMin) / visualSpan).toFloat().coerceIn(0f, 1f)) * size.width
        val optStartX = (((optimalMin - visualMin) / visualSpan).toFloat().coerceIn(0f, 1f)) * size.width
        val optEndX = (((optimalMax - visualMin) / visualSpan).toFloat().coerceIn(0f, 1f)) * size.width

        // Full base track (Out of BIS suspect red zones on far ends)
        drawRoundRect(
          color = MileoColors.AlertRed.copy(alpha = 0.24f),
          topLeft = Offset(0f, trackTop),
          size = Size(size.width, trackHeight),
          cornerRadius = corner,
        )

        // BIS acceptable range (Warm Amber)
        if (bisEndX > bisStartX) {
          drawRoundRect(
            color = MileoColors.WarmAmber.copy(alpha = 0.45f),
            topLeft = Offset(bisStartX, trackTop),
            size = Size(bisEndX - bisStartX, trackHeight),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
          )
        }

        // Optimal pure density zone (Emerald Green)
        if (optEndX > optStartX) {
          drawRoundRect(
            color = MileoColors.EmeraldGreen,
            topLeft = Offset(optStartX, trackTop),
            size = Size(optEndX - optStartX, trackHeight),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
          )
        }

        // BIS boundary ticks
        listOf(bisStartX, bisEndX).forEach { tickX ->
          drawLine(
            color = palette.inkMuted.copy(alpha = 0.65f),
            start = Offset(tickX, trackTop - 3.dp.toPx()),
            end = Offset(tickX, trackTop + trackHeight + 3.dp.toPx()),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
          )
        }

        // Animated Marker Pin
        if (densityKgM3 != null) {
          val pinX = animatedFraction * size.width
          val pinTopY = 2.dp.toPx()
          val pinCenterY = trackTop + trackHeight / 2f

          val triangle = Path().apply {
            moveTo(pinX, trackTop - 2.dp.toPx())
            lineTo(pinX - 6.dp.toPx(), pinTopY)
            lineTo(pinX + 6.dp.toPx(), pinTopY)
            close()
          }
          drawPath(path = triangle, color = statusColor)

          drawCircle(
            color = palette.surface,
            radius = 7.dp.toPx(),
            center = Offset(pinX, pinCenterY),
          )
          drawCircle(
            color = statusColor,
            radius = 5.dp.toPx(),
            center = Offset(pinX, pinCenterY),
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Min ${formatDecimal(minSpec, 0)}",
          style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
          color = palette.inkMuted,
        )
        Text(
          text = "Optimal ${formatDecimal(optimalMin, 0)}–${formatDecimal(optimalMax, 0)}",
          style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
          color = MileoColors.EmeraldGreen,
        )
        Text(
          text = "Max ${formatDecimal(maxSpec, 0)}",
          style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
          color = palette.inkMuted,
        )
      }
    }
  }
}

/**
 * Crisp Swiggy-inspired 4-tab bottom navigation bar with a prominent floating `#FF5200` center Scan CTA.
 */
@Composable
fun SwiggyBottomNavBar(
  selectedTab: Int,
  onSelectTab: (Int) -> Unit,
  onCenterScanClick: () -> Unit,
  modifier: Modifier = Modifier,
  fuelType: FuelType = FuelType.PETROL,
) {
  val palette = MileoTheme.palette
  val scanInteraction = remember { MutableInteractionSource() }
  val scanScale = rememberBouncyScale(scanInteraction)
  val stationsTabLabel = when (fuelType) {
    FuelType.EV -> "Chargers"
    FuelType.CNG -> "CNG"
    FuelType.PETROL, FuelType.POWER_PETROL, FuelType.DIESEL -> "Pumps"
  }

  Box(
    modifier = modifier.fillMaxWidth(),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = palette.surface,
      shadowElevation = 10.dp,
    ) {
      Column {
        HorizontalDivider(thickness = 1.dp, color = palette.hairline)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(64.dp)
            .padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceAround,
        ) {
          BottomNavTabItem(
            label = "Home",
            selectedIcon = Icons.Rounded.Home,
            unselectedIcon = Icons.Outlined.Home,
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
            modifier = Modifier.weight(1f),
          )
          BottomNavTabItem(
            label = "Charts",
            selectedIcon = Icons.Rounded.Insights,
            unselectedIcon = Icons.Outlined.Insights,
            selected = selectedTab == 1,
            onClick = { onSelectTab(1) },
            modifier = Modifier.weight(1f),
          )

          // Center spacer reserved for elevated Scan button
          Spacer(modifier = Modifier.width(72.dp))

          BottomNavTabItem(
            label = stationsTabLabel,
            selectedIcon = if (fuelType == FuelType.EV) Icons.Rounded.EvStation else Icons.Rounded.LocalGasStation,
            unselectedIcon = if (fuelType == FuelType.EV) Icons.Outlined.EvStation else Icons.Outlined.LocalGasStation,
            selected = selectedTab == 2,
            onClick = { onSelectTab(2) },
            modifier = Modifier.weight(1f),
          )
          BottomNavTabItem(
            label = "Garage",
            selectedIcon = Icons.Rounded.DirectionsCar,
            unselectedIcon = Icons.Outlined.DirectionsCar,
            selected = selectedTab == 3,
            onClick = { onSelectTab(3) },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    // Elevated Floating Center Scan Button
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .navigationBarsPadding()
        .padding(bottom = 14.dp),
    ) {
      Box(
        modifier = Modifier
          .size(58.dp)
          .graphicsLayer {
            scaleX = scanScale
            scaleY = scanScale
          }
          .shadow(
            elevation = 10.dp,
            shape = CircleShape,
            ambientColor = palette.brandOrange.copy(alpha = 0.45f),
            spotColor = palette.brandOrange.copy(alpha = 0.45f),
          )
          .clip(CircleShape)
          .background(
            Brush.linearGradient(
              listOf(palette.brandOrange, palette.warmAmber),
            ),
          )
          .border(3.dp, palette.surface, CircleShape)
          .clickable(
            interactionSource = scanInteraction,
            indication = null,
            onClick = onCenterScanClick,
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.QrCodeScanner,
          contentDescription = if (fuelType == FuelType.EV) "Scan Charger & Odometer" else "Scan Pump & Odometer",
          tint = Color.White,
          modifier = Modifier.size(25.dp),
        )
      }
    }
  }
}

@Composable
private fun BottomNavTabItem(
  label: String,
  selectedIcon: ImageVector,
  unselectedIcon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val interaction = remember { MutableInteractionSource() }
  val scale = rememberBouncyScale(interaction)

  val tint by animateColorAsState(
    targetValue = if (selected) palette.brandOrange else palette.inkMuted,
    animationSpec = tween(180),
    label = "nav_tint",
  )

  Column(
    modifier = modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .clip(RoundedCornerShape(12.dp))
      .clickable(
        interactionSource = interaction,
        indication = null,
        onClick = onClick,
      )
      .padding(vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = if (selected) selectedIcon else unselectedIcon,
      contentDescription = label,
      tint = tint,
      modifier = Modifier.size(23.dp),
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
        fontSize = 10.5.sp,
      ),
      color = if (selected) palette.inkPrimary else palette.inkMuted,
      maxLines = 1,
    )
  }
}

private fun stationBannerColors(brand: String, fuelType: FuelType = FuelType.PETROL): List<Color> {
  val normalized = brand.lowercase(Locale.US)
  return when {
    normalized.contains("ather") ->
      listOf(Color(0xFF065F46), Color(0xFF059669))
    normalized.contains("tata") || normalized.contains("zeon") || normalized.contains("statiq") ->
      listOf(Color(0xFF047857), Color(0xFF0D9488))
    normalized.contains("gail") || normalized.contains("igl") || normalized.contains("mgl") || normalized.contains("adani") ->
      listOf(Color(0xFF0369A1), Color(0xFF0284C7))
    normalized.contains("indian") || normalized.contains("iocl") ->
      listOf(Color(0xFFE65100), Color(0xFF1A237E))
    normalized.contains("bharat") || normalized.contains("bpcl") ->
      listOf(Color(0xFF0D47A1), Color(0xFFF9A825))
    normalized.contains("hp") ->
      listOf(Color(0xFF102A6B), Color(0xFFD32F2F))
    normalized.contains("shell") ->
      listOf(Color(0xFFD32F2F), Color(0xFFFF8F00))
    normalized.contains("jio") ->
      listOf(Color(0xFF00695C), Color(0xFF1BA672))
    normalized.contains("nayara") ->
      listOf(Color(0xFFAD1457), Color(0xFFFF6F00))
    fuelType == FuelType.EV ->
      listOf(Color(0xFF065F46), Color(0xFF10B981))
    fuelType == FuelType.CNG ->
      listOf(Color(0xFF0369A1), Color(0xFF0EA5E9))
    fuelType == FuelType.DIESEL ->
      listOf(Color(0xFF1E3A8A), Color(0xFF2563EB))
    else -> listOf(MileoColors.BrandOrange, MileoColors.WarmAmber)
  }
}

// ---------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------

@Preview(showBackground = true, backgroundColor = 0xFFF4F5F8)
@Composable
private fun SwiggyComponentsGalleryPreview() {
  MileoTheme(darkTheme = false) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(MileoColors.CanvasLight),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      VehicleHeaderBar(
        vehicleName = "Honda CB350 RS",
        regNumber = "KA 05 MN 4821",
        vehicleTypeLabel = "Bike",
        fuelTypeLabel = "Petrol",
        onSwitchVehicleClick = {},
        onAddFuelClick = {},
      )

      SwiggyFilterPillRow(
        options = listOf("All Fills", "Pure Density", "Peak Mileage", "IOCL", "Shell"),
        selectedIndex = 0,
        onSelect = {},
      )

      BentoHeroMileageCard(
        avgMileage = "38.4",
        latestMileage = "42.6 km/L",
        peakMileage = "42.6",
        dropMileage = "26.8",
        costPerKm = "₹2.68",
        totalSpendMonth = "₹3,420",
        onScanFuelClick = {},
        modifier = Modifier.padding(horizontal = 16.dp),
      )

      SwiggyStationCard(
        name = "Shell Select Indiranagar 100ft",
        brand = "Shell",
        area = "Indiranagar, Bengaluru",
        ratingScore = 4.9,
        densityKgM3 = 742.4,
        densityGradeLabel = "Pure Density",
        isPureDensity = true,
        isSuspectDensity = false,
        avgDeliveredMileage = 42.1,
        lastPricePerLiter = 102.9,
        visitCount = 11,
        badgeText = "PURE DENSITY",
        onClick = {},
        modifier = Modifier.padding(horizontal = 16.dp),
      )

      FuelLogTimelineRow(
        dateLabel = "18 Dec",
        stationName = "Shell Select Indiranagar",
        amountInr = 1240.0,
        liters = 12.05,
        pricePerLiter = 102.9,
        odometerKm = 14820.0,
        densityKgM3 = 742.0,
        mileageKmPerL = 42.6,
        isFullTank = true,
        isPeak = true,
        isDrop = false,
        onClick = {},
        modifier = Modifier.padding(horizontal = 16.dp),
      )

      DensityBisGauge(
        densityKgM3 = 742.0,
        minSpec = 720.0,
        maxSpec = 775.0,
        optimalMin = 735.0,
        optimalMax = 755.0,
        modifier = Modifier.padding(horizontal = 16.dp),
      )

      SwiggyBottomNavBar(
        selectedTab = 0,
        onSelectTab = {},
        onCenterScanClick = {},
      )
    }
  }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E1014)
@Composable
private fun SwiggyComponentsDarkPreview() {
  MileoTheme(darkTheme = true) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(MileoColors.CanvasDark)
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      SwiggyFilterPillRow(
        options = listOf("All Fills", "Pure Density", "Suspect"),
        selectedIndex = 1,
        onSelect = {},
      )
      FuelLogTimelineRow(
        dateLabel = "04 Dec",
        stationName = "Highway Service Pump",
        amountInr = 980.0,
        liters = 9.52,
        pricePerLiter = 102.9,
        odometerKm = 14110.0,
        densityKgM3 = 716.0,
        mileageKmPerL = 26.8,
        isFullTank = true,
        isPeak = false,
        isDrop = true,
        onClick = {},
      )
      DensityBisGauge(
        densityKgM3 = 716.0,
        minSpec = 720.0,
        maxSpec = 775.0,
        optimalMin = 735.0,
        optimalMax = 755.0,
      )
    }
  }
}
