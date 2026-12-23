package com.mileo.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mileo.app.data.model.CurrencyOption
import com.mileo.app.data.model.FuelType
import com.mileo.app.data.model.UnitFormatter
import com.mileo.app.ui.theme.MileoColors
import com.mileo.app.ui.theme.MileoTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * UI point model for Mileo Canvas charts.
 */
data class ChartPointUi(
  val label: String,
  val value: Double,
  val subtitle: String = "",
  val isHighestPeak: Boolean = false,
  val isLowestDrop: Boolean = false,
)

/**
 * Smooth Compose Canvas bezier mileage trend chart with dashed average reference line,
 * tap-to-inspect dark tooltip bubble, and always-visible Peak (#1BA672) / Drop (#E53935) callout pins.
 */
@Composable
fun MileageTrendChart(
  points: List<ChartPointUi>,
  averageValue: Double,
  unitLabel: String = "km/L",
  modifier: Modifier = Modifier,
  fuelType: FuelType = FuelType.PETROL,
  invertPeakDropForLowerIsBetter: Boolean = false,
) {
  val palette = MileoTheme.palette
  val textMeasurer = rememberTextMeasurer()
  val isInspection = LocalInspectionMode.current
  var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }

  val revealProgress = remember(points, isInspection) { Animatable(if (isInspection) 1f else 0f) }
  LaunchedEffect(points, isInspection) {
    if (!isInspection) {
      revealProgress.snapTo(0f)
      revealProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
      )
    }
  }

  val explicitFlagsPresent = remember(points) {
    points.any { it.isHighestPeak || it.isLowestDrop }
  }
  val peakIndex = remember(points, explicitFlagsPresent, invertPeakDropForLowerIsBetter) {
    when {
      points.isEmpty() -> -1
      explicitFlagsPresent -> points.indexOfFirst { it.isHighestPeak }
      points.size >= 2 && invertPeakDropForLowerIsBetter -> points.indices.minByOrNull { points[it].value } ?: -1
      points.size >= 2 -> points.indices.maxByOrNull { points[it].value } ?: -1
      else -> -1
    }
  }
  val dropIndex = remember(points, explicitFlagsPresent, peakIndex, invertPeakDropForLowerIsBetter) {
    when {
      points.isEmpty() -> -1
      explicitFlagsPresent -> points.indexOfFirst { it.isLowestDrop }
      points.size >= 2 -> {
        val targetIdx = if (invertPeakDropForLowerIsBetter) {
          points.indices.maxByOrNull { points[it].value } ?: -1
        } else {
          points.indices.minByOrNull { points[it].value } ?: -1
        }
        if (targetIdx != peakIndex && abs(points[targetIdx].value - points[peakIndex].value) > 0.01) targetIdx else -1
      }
      else -> -1
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = palette.surface,
    border = BorderStroke(1.dp, palette.hairline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = when {
              fuelType == FuelType.EV -> "Efficiency Trend"
              unitLabel == "L/100km" -> "Consumption Trend"
              else -> "Mileage Trend"
            },
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = palette.inkPrimary,
          )
          Text(
            text = when {
              points.size == 1 -> "1 ${if (fuelType == FuelType.EV) "charge" else "fill"} logged • Avg ${formatChartValue(averageValue)} $unitLabel · Log 1 more to plot trend"
              points.isNotEmpty() -> "Tap point to inspect ${if (fuelType == FuelType.EV) "charge" else "fill"} • Avg ${formatChartValue(averageValue)} $unitLabel"
              else -> when (fuelType) {
                FuelType.EV -> "Log at least 2 full charges to plot efficiency"
                FuelType.CNG -> "Log at least 2 full fills to plot mileage"
                else -> "Log at least 2 full tanks to plot mileage"
              }
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = palette.inkMuted,
          )
        }

        val peakLegendLabel = if (invertPeakDropForLowerIsBetter) "Best" else "Peak"
        val dropLegendLabel = if (invertPeakDropForLowerIsBetter) "Worst" else "Drop"
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (peakIndex in points.indices) {
            ChartLegendDot(label = peakLegendLabel, color = MileoColors.EmeraldGreen)
          }
          if (dropIndex in points.indices) {
            ChartLegendDot(label = dropLegendLabel, color = MileoColors.AlertRed)
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      if (points.isEmpty()) {
        EmptyChartBox(
          message = if (fuelType == FuelType.EV) {
            "No efficiency intervals recorded yet"
          } else {
            "No mileage intervals recorded yet"
          },
        )
        return@Column
      }

      // Compute Y-axis bounds with generous padding so peak/drop pins never collide
      val rawValues = points.map { it.value } + averageValue
      val rawMin = rawValues.minOrNull() ?: 0.0
      val rawMax = rawValues.maxOrNull() ?: 10.0
      val rawSpan = (rawMax - rawMin).takeIf { it > 0.05 } ?: (rawMax * 0.20).coerceAtLeast(2.0)
      val yMin = (rawMin - rawSpan * 0.30).coerceAtLeast(0.0)
      val yMax = rawMax + rawSpan * 0.36
      val ySpan = (yMax - yMin).coerceAtLeast(0.5)

      var plottedOffsets by remember(points) { mutableStateOf<List<Offset>>(emptyList()) }

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(236.dp)
          .pointerInput(points) {
            detectTapGestures { tapOffset ->
              if (plottedOffsets.isEmpty()) return@detectTapGestures
              val nearestIdx = plottedOffsets.indices.minByOrNull { idx ->
                abs(plottedOffsets[idx].x - tapOffset.x)
              }
              selectedIndex = if (nearestIdx != null && abs(plottedOffsets[nearestIdx].x - tapOffset.x) <= 44.dp.toPx()) {
                if (selectedIndex == nearestIdx) null else nearestIdx
              } else {
                null
              }
            }
          },
      ) {
        val axisTextStyle = TextStyle(
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.inkMuted,
          fontFeatureSettings = "tnum",
        )
        val tickMeasured = listOf(0f, 0.5f, 1f).map { fraction ->
          val tickValue = yMin + ySpan * fraction
          fraction to textMeasurer.measure(text = formatChartValue(tickValue), style = axisTextStyle)
        }
        val maxTickW = tickMeasured.maxOfOrNull { it.second.size.width }?.toFloat() ?: 0f
        val leftPad = maxOf(42.dp.toPx(), maxTickW + 10.dp.toPx())
        val rightPad = 14.dp.toPx()
        val topPad = 40.dp.toPx()
        val bottomPad = 36.dp.toPx()

        val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        fun yForValue(v: Double): Float {
          val ratio = ((v - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
          return topPad + chartHeight * (1f - ratio)
        }

        // Horizontal gridlines & Y-axis labels (3 levels)
        tickMeasured.forEach { (fraction, labelResult) ->
          val y = topPad + chartHeight * (1f - fraction)
          drawLine(
            color = palette.hairline,
            start = Offset(leftPad, y),
            end = Offset(size.width - rightPad, y),
            strokeWidth = 1.dp.toPx(),
          )
          drawText(
            textLayoutResult = labelResult,
            topLeft = Offset(
              x = (leftPad - labelResult.size.width - 6.dp.toPx()).coerceAtLeast(0f),
              y = y - labelResult.size.height / 2f,
            ),
          )
        }

        // Compute plotted point coordinates
        val offsets = points.mapIndexed { idx, pt ->
          val x = if (points.size == 1) {
            leftPad + chartWidth / 2f
          } else {
            leftPad + chartWidth * (idx.toFloat() / (points.size - 1).toFloat())
          }
          Offset(x, yForValue(pt.value))
        }
        plottedOffsets = offsets

        // Dashed Average Reference Line
        val avgY = yForValue(averageValue)
        drawLine(
          color = palette.inkMuted.copy(alpha = 0.65f),
          start = Offset(leftPad, avgY),
          end = Offset(size.width - rightPad, avgY),
          strokeWidth = 1.25.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
        )
        val avgTag = textMeasurer.measure(
          text = "AVG ${formatChartValue(averageValue)}",
          style = TextStyle(
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = palette.inkMuted,
            fontFeatureSettings = "tnum",
          ),
        )
        drawRoundRect(
          color = palette.surface.copy(alpha = 0.9f),
          topLeft = Offset(leftPad + 4.dp.toPx(), avgY - avgTag.size.height - 2.dp.toPx()),
          size = Size(avgTag.size.width + 8.dp.toPx(), avgTag.size.height + 2.dp.toPx()),
          cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        )
        drawText(
          textLayoutResult = avgTag,
          topLeft = Offset(leftPad + 8.dp.toPx(), avgY - avgTag.size.height - 1.dp.toPx()),
        )

        // Smooth cubic bezier curve + area fill clipped to revealProgress
        val linePath = buildSmoothBezierPath(offsets)
        val areaPath = Path().apply {
          addPath(linePath)
          if (offsets.isNotEmpty()) {
            lineTo(offsets.last().x, topPad + chartHeight)
            lineTo(offsets.first().x, topPad + chartHeight)
            close()
          }
        }

        clipRect(
          left = 0f,
          top = 0f,
          right = leftPad + chartWidth * revealProgress.value + rightPad,
          bottom = size.height,
        ) {
          if (offsets.size >= 2) {
            drawPath(
              path = areaPath,
              brush = Brush.verticalGradient(
                colors = listOf(
                  palette.brandOrange.copy(alpha = 0.24f),
                  palette.brandOrange.copy(alpha = 0.01f),
                ),
                startY = topPad,
                endY = topPad + chartHeight,
              ),
            )
            drawPath(
              path = linePath,
              color = palette.brandOrange,
              style = Stroke(
                width = 3.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
              ),
            )
          }

          // Regular data nodes
          offsets.forEachIndexed { idx, offset ->
            val isPeak = idx == peakIndex
            val isDrop = idx == dropIndex
            val isSelected = idx == selectedIndex
            val nodeColor = when {
              isPeak -> MileoColors.EmeraldGreen
              isDrop -> MileoColors.AlertRed
              else -> palette.brandOrange
            }

            if (isSelected) {
              drawCircle(
                color = nodeColor.copy(alpha = 0.22f),
                radius = 11.dp.toPx(),
                center = offset,
              )
            }
            drawCircle(
              color = palette.surface,
              radius = if (isPeak || isDrop || isSelected) 5.5.dp.toPx() else 4.dp.toPx(),
              center = offset,
            )
            drawCircle(
              color = nodeColor,
              radius = if (isPeak || isDrop || isSelected) 4.dp.toPx() else 2.75.dp.toPx(),
              center = offset,
            )
          }
        }

        // Pixel-width-aware X-axis labels
        drawThinnedXLabels(
          textMeasurer = textMeasurer,
          labels = points.map { it.label },
          xPositions = offsets.map { it.x },
          y = topPad + chartHeight + 10.dp.toPx(),
          minX = leftPad,
          maxX = size.width - rightPad,
          style = axisTextStyle,
        )

        // Always-visible Peak / Best Callout Pin (suppressed when <=1 point or when point is actively tapped)
        if (points.size >= 2 && peakIndex in offsets.indices && selectedIndex != peakIndex && revealProgress.value > 0.7f) {
          val peakOffset = offsets[peakIndex]
          val peakPinPrefix = if (invertPeakDropForLowerIsBetter) "BEST" else "PEAK"
          val peakPreferAbove = if (invertPeakDropForLowerIsBetter) {
            peakOffset.y > topPad + chartHeight * 0.65f
          } else {
            peakOffset.y > topPad + 28.dp.toPx()
          }
          drawCalloutPinBadge(
            textMeasurer = textMeasurer,
            anchor = peakOffset,
            text = "$peakPinPrefix ${formatChartValue(points[peakIndex].value)}",
            badgeColor = MileoColors.EmeraldGreen,
            placeAbove = peakPreferAbove,
            minX = leftPad,
            maxX = size.width - rightPad,
            minY = 2.dp.toPx(),
            maxY = topPad + chartHeight + 4.dp.toPx(),
          )
        }

        // Always-visible Drop / Worst Callout Pin
        if (points.size >= 2 && dropIndex in offsets.indices && selectedIndex != dropIndex && revealProgress.value > 0.7f) {
          val dropOffset = offsets[dropIndex]
          val dropPinPrefix = if (invertPeakDropForLowerIsBetter) "WORST" else "DROP"
          val preferAbove = if (invertPeakDropForLowerIsBetter) {
            dropOffset.y > topPad + 28.dp.toPx()
          } else {
            false
          }
          drawCalloutPinBadge(
            textMeasurer = textMeasurer,
            anchor = dropOffset,
            text = "$dropPinPrefix ${formatChartValue(points[dropIndex].value)}",
            badgeColor = MileoColors.AlertRed,
            placeAbove = preferAbove,
            minX = leftPad,
            maxX = size.width - rightPad,
            minY = 2.dp.toPx(),
            maxY = topPad + chartHeight + 4.dp.toPx(),
          )
        }

        // Interactive Dark Tooltip Bubble on Tap
        val activeIdx = selectedIndex
        if (activeIdx != null && activeIdx in offsets.indices) {
          val pt = points[activeIdx]
          val anchor = offsets[activeIdx]

          drawLine(
            color = palette.inkPrimary.copy(alpha = 0.28f),
            start = Offset(anchor.x, topPad),
            end = Offset(anchor.x, topPad + chartHeight),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
          )

          val titleText = "${pt.label} • ${formatChartValue(pt.value)} $unitLabel"
          val subText = pt.subtitle
          drawDarkTooltipBubble(
            textMeasurer = textMeasurer,
            anchor = anchor,
            title = titleText,
            subtitle = subText,
            bgColor = palette.tooltipBg,
            textColor = palette.tooltipText,
            minX = leftPad,
            maxX = size.width - rightPad,
            minY = 2.dp.toPx(),
          )
        }
      }
    }
  }
}

/**
 * Clean Compose Canvas area/line chart tracking ₹/L fuel price trends with min/max markers and tap inspection.
 */
@Composable
fun FuelPriceTrendChart(
  points: List<ChartPointUi>,
  modifier: Modifier = Modifier,
  currency: CurrencyOption = CurrencyOption.INR,
  fuelUnit: String = "L",
) {
  val palette = MileoTheme.palette
  val textMeasurer = rememberTextMeasurer()
  val isInspection = LocalInspectionMode.current
  var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
  val compactSymbol = currency.symbol.trim()

  val revealProgress = remember(points, isInspection) { Animatable(if (isInspection) 1f else 0f) }
  LaunchedEffect(points, isInspection) {
    if (!isInspection) {
      revealProgress.snapTo(0f)
      revealProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
      )
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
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
          val priceChartTitle = when (fuelUnit) {
            "kWh" -> "Charging Rate Trend"
            "kg" -> "CNG Rate Trend"
            else -> "Fuel Price Trend"
          }
          Text(
            text = "$priceChartTitle ($compactSymbol/$fuelUnit)",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = palette.inkPrimary,
          )
          Text(
            text = if (points.isNotEmpty()) {
              val latest = points.last().value
              "Latest ${UnitFormatter.formatCurrency(latest, currency, 2)}/$fuelUnit • Tap points to inspect"
            } else {
              "No rate history yet"
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = palette.inkMuted,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      if (points.isEmpty()) {
        EmptyChartBox(message = "Add logs to track $compactSymbol/$fuelUnit rates")
        return@Column
      }

      val minIdx = remember(points) {
        if (points.size >= 2) points.indices.minByOrNull { points[it].value } ?: -1 else -1
      }
      val maxIdx = remember(points) {
        if (points.size >= 2) points.indices.maxByOrNull { points[it].value } ?: -1 else -1
      }
      val hasSpread = minIdx >= 0 && maxIdx >= 0 && abs(points[maxIdx].value - points[minIdx].value) > 0.05

      val rawMin = points.minOf { it.value }
      val rawMax = points.maxOf { it.value }
      val span = (rawMax - rawMin).takeIf { it > 0.05 } ?: (rawMax * 0.12).coerceAtLeast(2.0)
      val yMin = (rawMin - span * 0.34).coerceAtLeast(0.0)
      val yMax = rawMax + span * 0.36
      val ySpan = (yMax - yMin).coerceAtLeast(0.5)

      var plottedOffsets by remember(points) { mutableStateOf<List<Offset>>(emptyList()) }

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(216.dp)
          .pointerInput(points) {
            detectTapGestures { tapOffset ->
              if (plottedOffsets.isEmpty()) return@detectTapGestures
              val nearestIdx = plottedOffsets.indices.minByOrNull { idx ->
                abs(plottedOffsets[idx].x - tapOffset.x)
              }
              selectedIndex = if (nearestIdx != null && abs(plottedOffsets[nearestIdx].x - tapOffset.x) <= 44.dp.toPx()) {
                if (selectedIndex == nearestIdx) null else nearestIdx
              } else {
                null
              }
            }
          },
      ) {
        val axisTextStyle = TextStyle(
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.inkMuted,
          fontFeatureSettings = "tnum",
        )
        val tickMeasured = listOf(0f, 0.5f, 1f).map { fraction ->
          val tickValue = yMin + ySpan * fraction
          fraction to textMeasurer.measure(
            text = "$compactSymbol${formatChartValue(tickValue)}",
            style = axisTextStyle,
          )
        }
        val maxTickW = tickMeasured.maxOfOrNull { it.second.size.width }?.toFloat() ?: 0f
        val leftPad = maxOf(46.dp.toPx(), maxTickW + 10.dp.toPx())
        val rightPad = 14.dp.toPx()
        val topPad = 40.dp.toPx()
        val bottomPad = 36.dp.toPx()

        val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        tickMeasured.forEach { (fraction, labelResult) ->
          val y = topPad + chartHeight * (1f - fraction)
          drawLine(
            color = palette.hairline,
            start = Offset(leftPad, y),
            end = Offset(size.width - rightPad, y),
            strokeWidth = 1.dp.toPx(),
          )
          drawText(
            textLayoutResult = labelResult,
            topLeft = Offset(
              x = (leftPad - labelResult.size.width - 6.dp.toPx()).coerceAtLeast(0f),
              y = y - labelResult.size.height / 2f,
            ),
          )
        }

        val offsets = points.mapIndexed { idx, pt ->
          val x = if (points.size == 1) {
            leftPad + chartWidth / 2f
          } else {
            leftPad + chartWidth * (idx.toFloat() / (points.size - 1).toFloat())
          }
          val ratio = ((pt.value - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
          Offset(x, topPad + chartHeight * (1f - ratio))
        }
        plottedOffsets = offsets

        val linePath = buildSmoothBezierPath(offsets)
        val areaPath = Path().apply {
          addPath(linePath)
          if (offsets.isNotEmpty()) {
            lineTo(offsets.last().x, topPad + chartHeight)
            lineTo(offsets.first().x, topPad + chartHeight)
            close()
          }
        }

        clipRect(
          left = 0f,
          top = 0f,
          right = leftPad + chartWidth * revealProgress.value + rightPad,
          bottom = size.height,
        ) {
          if (offsets.size >= 2) {
            drawPath(
              path = areaPath,
              brush = Brush.verticalGradient(
                colors = listOf(
                  MileoColors.WarmAmber.copy(alpha = 0.24f),
                  MileoColors.WarmAmber.copy(alpha = 0.0f),
                ),
                startY = topPad,
                endY = topPad + chartHeight,
              ),
            )
            drawPath(
              path = linePath,
              color = MileoColors.WarmAmber,
              style = Stroke(width = 2.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
          }

          offsets.forEachIndexed { idx, offset ->
            val nodeColor = when {
              hasSpread && idx == minIdx -> MileoColors.EmeraldGreen
              hasSpread && idx == maxIdx -> MileoColors.AlertRed
              else -> MileoColors.WarmAmber
            }
            drawCircle(color = palette.surface, radius = 4.5.dp.toPx(), center = offset)
            drawCircle(color = nodeColor, radius = 3.dp.toPx(), center = offset)
          }
        }

        drawThinnedXLabels(
          textMeasurer = textMeasurer,
          labels = points.map { it.label },
          xPositions = offsets.map { it.x },
          y = topPad + chartHeight + 10.dp.toPx(),
          minX = leftPad,
          maxX = size.width - rightPad,
          style = axisTextStyle,
        )

        if (hasSpread && revealProgress.value > 0.7f) {
          if (selectedIndex != maxIdx) {
            drawCalloutPinBadge(
              textMeasurer = textMeasurer,
              anchor = offsets[maxIdx],
              text = "HIGH $compactSymbol${formatChartValue(points[maxIdx].value)}",
              badgeColor = MileoColors.AlertRed,
              placeAbove = true,
              minX = leftPad,
              maxX = size.width - rightPad,
              minY = 2.dp.toPx(),
              maxY = topPad + chartHeight + 4.dp.toPx(),
            )
          }
          if (selectedIndex != minIdx) {
            drawCalloutPinBadge(
              textMeasurer = textMeasurer,
              anchor = offsets[minIdx],
              text = "LOW $compactSymbol${formatChartValue(points[minIdx].value)}",
              badgeColor = MileoColors.EmeraldGreen,
              placeAbove = false,
              minX = leftPad,
              maxX = size.width - rightPad,
              minY = 2.dp.toPx(),
              maxY = topPad + chartHeight + 4.dp.toPx(),
            )
          }
        }

        val activeIdx = selectedIndex
        if (activeIdx != null && activeIdx in offsets.indices) {
          val pt = points[activeIdx]
          drawDarkTooltipBubble(
            textMeasurer = textMeasurer,
            anchor = offsets[activeIdx],
            title = "${pt.label} • ${UnitFormatter.formatCurrency(pt.value, currency, 2)}/$fuelUnit",
            subtitle = pt.subtitle,
            bgColor = palette.tooltipBg,
            textColor = palette.tooltipText,
            minX = leftPad,
            maxX = size.width - rightPad,
            minY = 2.dp.toPx(),
          )
        }
      }
    }
  }
}

/**
 * Rounded-top bar chart for monthly spend comparison with animated bar rise and value labels.
 */
@Composable
fun MonthlySpendBarChart(
  bars: List<Pair<String, Double>>,
  fuelSpendColor: Color = MileoColors.BrandOrange,
  modifier: Modifier = Modifier,
) {
  val palette = MileoTheme.palette
  val textMeasurer = rememberTextMeasurer()
  val isInspection = LocalInspectionMode.current
  var selectedBarIndex by remember(bars) { mutableIntStateOf(-1) }

  val growProgress = remember(bars, isInspection) { Animatable(if (isInspection) 1f else 0f) }
  LaunchedEffect(bars, isInspection) {
    if (!isInspection) {
      growProgress.snapTo(0f)
      growProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
      )
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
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
            text = "Monthly Fuel Spend",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = palette.inkPrimary,
          )
          Text(
            text = if (bars.isNotEmpty()) {
              val total = bars.sumOf { it.second }
              "Total ${formatCompactRupee(total)} across ${bars.size} months"
            } else {
              "No monthly spend data yet"
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = palette.inkMuted,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      if (bars.isEmpty()) {
        EmptyChartBox(message = "Fuel expenses by month will appear here")
        return@Column
      }

      val maxVal = (bars.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
      var barCentersX by remember(bars) { mutableStateOf<List<Float>>(emptyList()) }

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(190.dp)
          .pointerInput(bars) {
            detectTapGestures { tap ->
              if (barCentersX.isEmpty()) return@detectTapGestures
              val idx = barCentersX.indices.minByOrNull { abs(barCentersX[it] - tap.x) } ?: -1
              selectedBarIndex = if (idx == selectedBarIndex) -1 else idx
            }
          },
      ) {
        val leftPad = 8.dp.toPx()
        val rightPad = 8.dp.toPx()
        val topPad = 24.dp.toPx()
        val bottomPad = 26.dp.toPx()

        val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        // Subtle baseline & mid gridline
        listOf(0f, 0.5f, 1f).forEach { frac ->
          val y = topPad + chartHeight * (1f - frac)
          drawLine(
            color = palette.hairline,
            start = Offset(leftPad, y),
            end = Offset(size.width - rightPad, y),
            strokeWidth = 1.dp.toPx(),
          )
        }

        val slotWidth = chartWidth / bars.size.toFloat()
        val barWidth = (slotWidth * 0.48f).coerceIn(14.dp.toPx(), 40.dp.toPx())
        val cornerRadius = 8.dp.toPx()

        val valueTextStyle = TextStyle(
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          color = palette.inkPrimary,
          fontFeatureSettings = "tnum",
        )
        val monthTextStyle = TextStyle(
          fontSize = 10.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = palette.inkMuted,
        )

        val centers = ArrayList<Float>(bars.size)

        bars.forEachIndexed { idx, (monthLabel, amount) ->
          val centerX = leftPad + slotWidth * idx + slotWidth / 2f
          centers.add(centerX)

          val normalized = (amount / maxVal).toFloat().coerceIn(0f, 1f)
          val barHeight = (chartHeight * normalized * growProgress.value).coerceAtLeast(4.dp.toPx())
          val barTop = topPad + chartHeight - barHeight
          val barLeft = centerX - barWidth / 2f

          val isHighlighted = selectedBarIndex == -1 || selectedBarIndex == idx
          val barBrush = if (isHighlighted) {
            Brush.verticalGradient(
              colors = listOf(fuelSpendColor, fuelSpendColor.copy(alpha = 0.78f)),
            )
          } else {
            Brush.verticalGradient(
              colors = listOf(
                fuelSpendColor.copy(alpha = 0.28f),
                fuelSpendColor.copy(alpha = 0.18f),
              ),
            )
          }

          val roundedTopPath = Path().apply {
            addRoundRect(
              RoundRect(
                rect = Rect(barLeft, barTop, barLeft + barWidth, topPad + chartHeight),
                topLeft = CornerRadius(cornerRadius, cornerRadius),
                topRight = CornerRadius(cornerRadius, cornerRadius),
                bottomLeft = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                bottomRight = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
              ),
            )
          }
          drawPath(path = roundedTopPath, brush = barBrush)

          // Value label above bar
          if (growProgress.value > 0.65f) {
            val valResult = textMeasurer.measure(
              text = formatCompactRupee(amount),
              style = valueTextStyle.copy(
                color = if (selectedBarIndex == idx) fuelSpendColor else palette.inkPrimary,
              ),
            )
            val valX = (centerX - valResult.size.width / 2f)
              .coerceIn(0f, size.width - valResult.size.width)
            drawText(
              textLayoutResult = valResult,
              topLeft = Offset(valX, (barTop - valResult.size.height - 4.dp.toPx()).coerceAtLeast(0f)),
            )
          }

          // Month label below baseline
          val monthResult = textMeasurer.measure(
            text = monthLabel,
            style = monthTextStyle.copy(
              fontWeight = if (selectedBarIndex == idx) FontWeight.Bold else FontWeight.SemiBold,
              color = if (selectedBarIndex == idx) palette.inkPrimary else palette.inkMuted,
            ),
          )
          val monthX = (centerX - monthResult.size.width / 2f)
            .coerceIn(0f, size.width - monthResult.size.width)
          drawText(
            textLayoutResult = monthResult,
            topLeft = Offset(monthX, topPad + chartHeight + 7.dp.toPx()),
          )
        }

        barCentersX = centers
      }
    }
  }
}

/**
 * Monthly spend breakdown point for [StackedMonthlySpendChart].
 */
data class SpendBreakdownPointUi(
  val label: String,
  val fuelAmount: Double,
  val serviceAmount: Double,
  val totalAmount: Double,
)

/**
 * Monthly Fuel + Service/Maintenance spend chart with a built-in Stacked / Line toggle pill
 * and tap-to-inspect breakdown tooltip.
 */
@Composable
fun StackedMonthlySpendChart(
  bars: List<SpendBreakdownPointUi>,
  modifier: Modifier = Modifier,
  currency: CurrencyOption = CurrencyOption.INR,
  fuelType: FuelType = FuelType.PETROL,
) {
  val palette = MileoTheme.palette
  val textMeasurer = rememberTextMeasurer()
  val isInspection = LocalInspectionMode.current
  var selectedBarIndex by remember(bars) { mutableIntStateOf(-1) }
  var isLineMode by remember { mutableStateOf(false) }
  val fuelSpendLabel = if (fuelType == FuelType.EV) "Charging" else "Fuel"

  val growProgress = remember(bars, isLineMode, isInspection) { Animatable(if (isInspection) 1f else 0f) }
  LaunchedEffect(bars, isLineMode, isInspection) {
    if (!isInspection) {
      growProgress.snapTo(0f)
      growProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
      )
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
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
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = "Monthly Spend",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = palette.inkPrimary,
          )
          Text(
            text = if (bars.isNotEmpty()) {
              val total = bars.sumOf { it.totalAmount }
              val monthWord = if (bars.size == 1) "month" else "months"
              "Total ${formatCompactCurrency(total, currency)} across ${bars.size} $monthWord"
            } else {
              "No monthly spend data yet"
            },
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = palette.inkMuted,
          )
        }

        // Built-in Stacked / Line toggle pill
        Surface(
          shape = RoundedCornerShape(50),
          color = palette.canvas,
          border = BorderStroke(1.dp, palette.hairline),
        ) {
          Row(modifier = Modifier.padding(3.dp)) {
            listOf(false to "Stacked", true to "Line").forEach { (lineOption, label) ->
              val selected = isLineMode == lineOption
              Surface(
                shape = RoundedCornerShape(50),
                color = if (selected) palette.brandOrange else Color.Transparent,
                onClick = { isLineMode = lineOption },
              ) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = if (selected) Color.White else palette.inkMuted,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
              }
            }
          }
        }
      }

      if (bars.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          if (isLineMode) {
            ChartLegendDot(label = "Total Spend", color = palette.brandOrange)
          } else {
            ChartLegendDot(label = fuelSpendLabel, color = palette.brandOrange)
            ChartLegendDot(label = "Service", color = MileoColors.EmeraldGreen)
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (bars.isEmpty()) {
        EmptyChartBox(message = "$fuelSpendLabel and service expenses by month will appear here")
        return@Column
      }

      val rawMax = (bars.maxOfOrNull { it.totalAmount } ?: 1.0).coerceAtLeast(1.0)
      val maxVal = (rawMax * 1.18).coerceAtLeast(1.0)
      var barCentersX by remember(bars) { mutableStateOf<List<Float>>(emptyList()) }

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(216.dp)
          .pointerInput(bars) {
            detectTapGestures { tap ->
              if (barCentersX.isEmpty()) return@detectTapGestures
              val idx = barCentersX.indices.minByOrNull { abs(barCentersX[it] - tap.x) } ?: -1
              selectedBarIndex = if (selectedBarIndex == idx) -1 else idx
            }
          },
      ) {
        val gridSteps = 3
        val yLabelStyle = TextStyle(
          color = palette.inkMuted,
          fontSize = 10.sp,
          fontWeight = FontWeight.Medium,
          fontFeatureSettings = "tnum",
        )
        val yMeasured = (0..gridSteps).map { step ->
          val fraction = step / gridSteps.toFloat()
          val gridValue = maxVal * fraction
          fraction to textMeasurer.measure(
            text = formatCompactCurrency(gridValue, currency),
            style = yLabelStyle,
          )
        }
        val maxYLabelW = yMeasured.maxOfOrNull { it.second.size.width }?.toFloat() ?: 0f
        val paddingLeft = maxOf(44.dp.toPx(), maxYLabelW + 10.dp.toPx())
        val paddingRight = 10.dp.toPx()
        val paddingTop = 30.dp.toPx()
        val paddingBottom = 28.dp.toPx()
        val plotWidth = (size.width - paddingLeft - paddingRight).coerceAtLeast(1f)
        val plotHeight = (size.height - paddingTop - paddingBottom).coerceAtLeast(1f)

        yMeasured.forEach { (fraction, labelResult) ->
          val y = paddingTop + plotHeight * (1f - fraction)
          drawLine(
            color = palette.hairline,
            start = Offset(paddingLeft, y),
            end = Offset(paddingLeft + plotWidth, y),
            strokeWidth = 1.dp.toPx(),
          )
          drawText(
            textLayoutResult = labelResult,
            topLeft = Offset(
              x = (paddingLeft - labelResult.size.width - 6.dp.toPx()).coerceAtLeast(0f),
              y = y - labelResult.size.height / 2f,
            ),
          )
        }

        val slotWidth = plotWidth / bars.size.coerceAtLeast(1)
        val barWidth = (slotWidth * 0.56f).coerceIn(14.dp.toPx(), 34.dp.toPx())
        val progress = growProgress.value

        val centers = ArrayList<Float>(bars.size)
        val linePoints = ArrayList<Offset>(bars.size)

        bars.forEachIndexed { idx, point ->
          val centerX = paddingLeft + slotWidth * (idx + 0.5f)
          centers.add(centerX)
          val totalH = ((point.totalAmount / maxVal).toFloat() * plotHeight * progress).coerceAtLeast(0f)
          val totalTopY = paddingTop + plotHeight - totalH
          linePoints.add(Offset(centerX, totalTopY))

          if (!isLineMode) {
            val minSegH = 3.dp.toPx()
            val fuelH = if (point.fuelAmount > 0.0) {
              ((point.fuelAmount / maxVal).toFloat() * plotHeight * progress).coerceAtLeast(minSegH)
            } else {
              0f
            }
            val serviceH = if (point.serviceAmount > 0.0) {
              ((point.serviceAmount / maxVal).toFloat() * plotHeight * progress).coerceAtLeast(minSegH)
            } else {
              0f
            }
            val fuelTopY = (paddingTop + plotHeight - fuelH).coerceAtLeast(paddingTop)
            val serviceTopY = (fuelTopY - serviceH).coerceAtLeast(paddingTop)
            val combinedTopY = minOf(fuelTopY, serviceTopY)
            val barLeft = centerX - barWidth / 2f
            val alphaMult = if (selectedBarIndex >= 0 && selectedBarIndex != idx) 0.42f else 1f

            if (fuelH > 0f || serviceH > 0f) {
              val clipPath = Path().apply {
                addRoundRect(
                  RoundRect(
                    rect = Rect(
                      left = barLeft,
                      top = combinedTopY,
                      right = barLeft + barWidth,
                      bottom = paddingTop + plotHeight,
                    ),
                    topLeft = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    topRight = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    bottomLeft = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    bottomRight = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                  ),
                )
              }
              clipPath(clipPath) {
                if (fuelH > 0f) {
                  drawRect(
                    color = palette.brandOrange.copy(alpha = alphaMult),
                    topLeft = Offset(barLeft, fuelTopY),
                    size = Size(barWidth, (paddingTop + plotHeight - fuelTopY).coerceAtLeast(0f)),
                  )
                }
                if (serviceH > 0f) {
                  drawRect(
                    color = MileoColors.EmeraldGreen.copy(alpha = alphaMult),
                    topLeft = Offset(barLeft, serviceTopY),
                    size = Size(barWidth, (fuelTopY - serviceTopY).coerceAtLeast(0f)),
                  )
                }
              }
            }
          }
        }
        barCentersX = centers

        drawThinnedXLabels(
          textMeasurer = textMeasurer,
          labels = bars.map { it.label },
          xPositions = centers,
          y = paddingTop + plotHeight + 8.dp.toPx(),
          minX = paddingLeft,
          maxX = paddingLeft + plotWidth,
          style = yLabelStyle,
        )

        if (isLineMode && linePoints.isNotEmpty()) {
          val avgSpend = bars.map { it.totalAmount }.average()
          val avgY = paddingTop + plotHeight * (1f - (avgSpend / maxVal).toFloat().coerceIn(0f, 1f))
          drawLine(
            color = palette.inkMuted.copy(alpha = 0.45f),
            start = Offset(paddingLeft, avgY),
            end = Offset(paddingLeft + plotWidth, avgY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
          )
          val linePath = buildSmoothBezierPath(linePoints)
          if (linePoints.size >= 2) {
            val areaPath = Path().apply {
              addPath(linePath)
              lineTo(linePoints.last().x, paddingTop + plotHeight)
              lineTo(linePoints.first().x, paddingTop + plotHeight)
              close()
            }
            drawPath(
              path = areaPath,
              brush = Brush.verticalGradient(
                colors = listOf(
                  palette.brandOrange.copy(alpha = 0.24f),
                  palette.brandOrange.copy(alpha = 0.0f),
                ),
                startY = paddingTop,
                endY = paddingTop + plotHeight,
              ),
            )
          }
          drawPath(
            path = linePath,
            color = palette.brandOrange,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
          linePoints.forEachIndexed { idx, pt ->
            val isSelected = selectedBarIndex == idx
            drawCircle(
              color = palette.surface,
              radius = if (isSelected) 6.dp.toPx() else 4.5.dp.toPx(),
              center = pt,
            )
            drawCircle(
              color = palette.brandOrange,
              radius = if (isSelected) 4.dp.toPx() else 3.dp.toPx(),
              center = pt,
            )
          }
        }

        if (selectedBarIndex in bars.indices && barCentersX.size == bars.size) {
          val pt = bars[selectedBarIndex]
          val x = barCentersX[selectedBarIndex]
          val topY = paddingTop + plotHeight - ((pt.totalAmount / maxVal).toFloat() * plotHeight * progress)
          drawDarkTooltipBubble(
            textMeasurer = textMeasurer,
            anchor = Offset(x, (topY - 12.dp.toPx()).coerceAtLeast(18.dp.toPx())),
            title = "Total ${UnitFormatter.formatCurrency(pt.totalAmount, currency, 0)}",
            subtitle = "$fuelSpendLabel ${UnitFormatter.formatCurrency(pt.fuelAmount, currency, 0)} + Service ${UnitFormatter.formatCurrency(pt.serviceAmount, currency, 0)}",
            bgColor = palette.tooltipBg,
            textColor = palette.tooltipText,
            minX = paddingLeft,
            maxX = paddingLeft + plotWidth,
            minY = 4.dp.toPx(),
          )
        }
      }
    }
  }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    modifier = Modifier
      .clip(RoundedCornerShape(50))
      .background(color.copy(alpha = 0.12f))
      .padding(horizontal = 8.dp, vertical = 3.dp),
  ) {
    Box(
      modifier = Modifier
        .size(6.dp)
        .clip(CircleShape)
        .background(color),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = color,
    )
  }
}

@Composable
private fun EmptyChartBox(message: String) {
  val palette = MileoTheme.palette
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(140.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(palette.canvas),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = palette.inkMuted,
    )
  }
}

private fun buildSmoothBezierPath(points: List<Offset>): Path {
  val path = Path()
  if (points.isEmpty()) return path
  path.moveTo(points.first().x, points.first().y)
  if (points.size == 1) return path

  for (i in 0 until points.lastIndex) {
    val p0 = points[i]
    val p1 = points[i + 1]
    val controlX = (p0.x + p1.x) / 2f
    path.cubicTo(
      x1 = controlX,
      y1 = p0.y,
      x2 = controlX,
      y2 = p1.y,
      x3 = p1.x,
      y3 = p1.y,
    )
  }
  return path
}

private fun DrawScope.drawCalloutPinBadge(
  textMeasurer: TextMeasurer,
  anchor: Offset,
  text: String,
  badgeColor: Color,
  placeAbove: Boolean,
  minX: Float,
  maxX: Float,
  minY: Float,
  maxY: Float,
) {
  val textResult = textMeasurer.measure(
    text = text,
    style = TextStyle(
      fontSize = 9.5.sp,
      fontWeight = FontWeight.ExtraBold,
      color = Color.White,
      fontFeatureSettings = "tnum",
    ),
  )

  val hPad = 7.dp.toPx()
  val vPad = 3.dp.toPx()
  val badgeW = textResult.size.width + hPad * 2f
  val badgeH = textResult.size.height + vPad * 2f
  val stemLen = 10.dp.toPx()

  val badgeLeft = (anchor.x - badgeW / 2f).coerceIn(minX, (maxX - badgeW).coerceAtLeast(minX))
  val badgeTop = if (placeAbove) {
    (anchor.y - stemLen - badgeH).coerceAtLeast(minY)
  } else {
    (anchor.y + stemLen).coerceAtMost(maxY - badgeH)
  }

  // Stem line connecting dot to badge
  val stemEndY = if (placeAbove) badgeTop + badgeH else badgeTop
  drawLine(
    color = badgeColor,
    start = anchor,
    end = Offset(anchor.x, stemEndY),
    strokeWidth = 1.5.dp.toPx(),
    cap = StrokeCap.Round,
  )

  // Badge pill
  drawRoundRect(
    color = badgeColor,
    topLeft = Offset(badgeLeft, badgeTop),
    size = Size(badgeW, badgeH),
    cornerRadius = CornerRadius(badgeH / 2f, badgeH / 2f),
  )
  drawText(
    textLayoutResult = textResult,
    topLeft = Offset(badgeLeft + hPad, badgeTop + vPad),
  )
}

private fun DrawScope.drawDarkTooltipBubble(
  textMeasurer: TextMeasurer,
  anchor: Offset,
  title: String,
  subtitle: String,
  bgColor: Color,
  textColor: Color,
  minX: Float,
  maxX: Float,
  minY: Float,
) {
  val hPad = 10.dp.toPx()
  val vPad = 6.dp.toPx()
  val maxContentWidth = ((maxX - minX) - hPad * 2f).toInt().coerceAtLeast(40)
  val titleResult = textMeasurer.measure(
    text = title,
    style = TextStyle(
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold,
      color = textColor,
      fontFeatureSettings = "tnum",
    ),
    constraints = Constraints(maxWidth = maxContentWidth),
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
  val subResult = if (subtitle.isNotBlank()) {
    textMeasurer.measure(
      text = subtitle,
      style = TextStyle(
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Medium,
        color = textColor.copy(alpha = 0.78f),
      ),
      constraints = Constraints(maxWidth = maxContentWidth),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  } else {
    null
  }

  val contentW = maxOf(titleResult.size.width, subResult?.size?.width ?: 0)
  val contentH = titleResult.size.height + (subResult?.size?.height?.plus(2.dp.toPx().roundToInt()) ?: 0)

  val boxW = contentW + hPad * 2f
  val boxH = contentH + vPad * 2f
  val boxLeft = (anchor.x - boxW / 2f).coerceIn(minX, (maxX - boxW).coerceAtLeast(minX))
  val idealTop = anchor.y - boxH - 14.dp.toPx()
  val boxTop = if (idealTop < minY) {
    anchor.y + 14.dp.toPx()
  } else {
    idealTop
  }

  drawRoundRect(
    color = bgColor,
    topLeft = Offset(boxLeft, boxTop),
    size = Size(boxW, boxH),
    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
  )
  drawText(
    textLayoutResult = titleResult,
    topLeft = Offset(boxLeft + hPad, boxTop + vPad),
  )
  if (subResult != null) {
    drawText(
      textLayoutResult = subResult,
      topLeft = Offset(boxLeft + hPad, boxTop + vPad + titleResult.size.height + 2.dp.toPx()),
    )
  }
}

private fun DrawScope.drawThinnedXLabels(
  textMeasurer: TextMeasurer,
  labels: List<String>,
  xPositions: List<Float>,
  y: Float,
  minX: Float,
  maxX: Float,
  style: TextStyle,
) {
  if (labels.isEmpty() || labels.size != xPositions.size) return
  var lastDrawnRight = Float.NEGATIVE_INFINITY
  val minGap = 10.dp.toPx()
  val lastMeasured = textMeasurer.measure(labels.last(), style = style)
  val lastX = (xPositions.last() - lastMeasured.size.width / 2f)
    .coerceIn(minX, (maxX - lastMeasured.size.width).coerceAtLeast(minX))

  labels.forEachIndexed { idx, label ->
    if (idx == labels.lastIndex) {
      drawText(textLayoutResult = lastMeasured, topLeft = Offset(lastX, y))
      return@forEachIndexed
    }
    val measured = textMeasurer.measure(label, style = style)
    val x = (xPositions[idx] - measured.size.width / 2f)
      .coerceIn(minX, (maxX - measured.size.width).coerceAtLeast(minX))
    val right = x + measured.size.width
    val fitsAfterPrev = x >= lastDrawnRight + minGap
    val clearsLast = labels.size == 1 || right + minGap <= lastX
    if (idx == 0 || (fitsAfterPrev && clearsLast)) {
      drawText(textLayoutResult = measured, topLeft = Offset(x, y))
      lastDrawnRight = right
    }
  }
}

private fun formatChartValue(value: Double): String =
  String.format(Locale.US, "%.1f", value)

private fun formatCompactRupee(amount: Double): String =
  formatCompactCurrency(amount, CurrencyOption.INR)

private fun formatCompactCurrency(amount: Double, currency: CurrencyOption): String {
  val sym = currency.symbol.trim()
  return when {
    currency == CurrencyOption.INR && amount >= 100000.0 ->
      "$sym${String.format(Locale.US, "%.1f", amount / 100000.0)}L"
    currency != CurrencyOption.INR && amount >= 1000000.0 ->
      "$sym${String.format(Locale.US, "%.1f", amount / 1000000.0)}M"
    amount >= 1000.0 ->
      "$sym${String.format(Locale.US, "%.1f", amount / 1000.0)}k"
    else -> "$sym${amount.roundToInt()}"
  }
}

// ---------------------------------------------------------------------------
// Previews
// ---------------------------------------------------------------------------

@Preview(showBackground = true, backgroundColor = 0xFFF4F5F8)
@Composable
private fun MileoChartsPreview() {
  val sampleMileage = listOf(
    ChartPointUi("Nov 02", 34.2, "IOCL Koramangala"),
    ChartPointUi("Nov 11", 37.8, "BPCL HSR Layout"),
    ChartPointUi("Nov 20", 42.6, "Shell Indiranagar", isHighestPeak = true),
    ChartPointUi("Nov 29", 36.1, "HP Bellandur"),
    ChartPointUi("Dec 06", 26.8, "Highway Pump", isLowestDrop = true),
    ChartPointUi("Dec 14", 39.4, "Shell Indiranagar"),
    ChartPointUi("Dec 21", 41.2, "Jio-BP Whitefield"),
  )

  val samplePrices = listOf(
    ChartPointUi("Nov 02", 101.8, "IOCL"),
    ChartPointUi("Nov 15", 102.4, "BPCL"),
    ChartPointUi("Nov 29", 103.6, "Shell"),
    ChartPointUi("Dec 10", 100.9, "Jio-BP"),
    ChartPointUi("Dec 21", 102.9, "Shell"),
  )

  val sampleSpend = listOf(
    "Aug" to 2850.0,
    "Sep" to 3420.0,
    "Oct" to 4150.0,
    "Nov" to 3190.0,
    "Dec" to 3840.0,
  )

  MileoTheme(darkTheme = false) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(MileoColors.CanvasLight)
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      MileageTrendChart(
        points = sampleMileage,
        averageValue = 36.9,
      )
      FuelPriceTrendChart(
        points = samplePrices,
      )
      MonthlySpendBarChart(
        bars = sampleSpend,
      )
    }
  }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E1014)
@Composable
private fun MileoChartsDarkPreview() {
  MileoTheme(darkTheme = true) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(MileoColors.CanvasDark)
        .padding(16.dp),
    ) {
      MileageTrendChart(
        points = listOf(
          ChartPointUi("01", 32.5, "IOCL"),
          ChartPointUi("08", 41.8, "Shell", isHighestPeak = true),
          ChartPointUi("15", 28.1, "Local", isLowestDrop = true),
          ChartPointUi("22", 38.0, "BPCL"),
        ),
        averageValue = 35.1,
      )
    }
  }
}
