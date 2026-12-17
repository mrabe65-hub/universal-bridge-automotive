package com.universalbridge.automotive.ui.widgets

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalbridge.automotive.core.model.DriveMode
import com.universalbridge.automotive.core.model.VehicleState
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette
import com.universalbridge.automotive.ui.theme.PlatformStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Automotive digital instrument cluster rendered inside the Vehicle Telemetry widget.
 * Displays animated Speedometer (MPH) and Tachometer (x1000 RPM with redline),
 * PRND / dynamic gear indicator, fuel gauge bar, coolant temp status, and range readout.
 */
@Composable
internal fun VehicleInstrumentCluster(
    vehicle: VehicleState,
    speedMph: Int,
    platformStyle: PlatformStyle,
    compact: Boolean,
    spacious: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAutomotivePalette.current
    val fuelAccent = when {
        vehicle.fuelPercent <= 15 -> Color(0xFFEF4444)
        vehicle.fuelPercent <= 30 -> Color(0xFFF59E0B)
        else -> Color(0xFF34D399)
    }
    val coolantAccent = when {
        vehicle.coolantTempF >= 220 -> Color(0xFFEF4444)
        vehicle.coolantTempF >= 205 -> Color(0xFFF59E0B)
        else -> Color(0xFF38BDF8)
    }
    val gearInfo = estimateGearIndicator(speedMph, vehicle.driveMode)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        palette.surfaceAlt.copy(alpha = 0.96f),
                        palette.bg.copy(alpha = 0.92f),
                    ),
                ),
            )
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 6.dp else 8.dp),
    ) {
        val narrow = maxWidth < 255.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
        ) {
            // Twin Gauge Cluster Row (Speedometer + Center Gear/Range + Tachometer)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (narrow) 6.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left Dial: Speedometer (0..140 MPH)
                ClusterArcGauge(
                    value = speedMph.toFloat(),
                    maxValue = 140f,
                    primaryLabel = "$speedMph",
                    unitLabel = "MPH",
                    accentColor = when {
                        speedMph >= 85 -> Color(0xFFF59E0B)
                        else -> platformStyle.accent
                    },
                    redlineFraction = null,
                    majorTicks = 7,
                    compact = compact || narrow,
                    spacious = spacious,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )

                // Center Info Stack (shown inline on standard/wide panels)
                if (!narrow) {
                    Column(
                        modifier = Modifier
                            .width(if (spacious) 104.dp else 86.dp)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        // PRND / Active Gear Pill
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf("P", "R", "N", "D").forEach { slot ->
                                val active = (slot == "P" && speedMph <= 0) || (slot == "D" && speedMph > 0)
                                Text(
                                    text = slot,
                                    color = if (active) platformStyle.accent else palette.muted.copy(alpha = 0.45f),
                                    fontSize = if (spacious) 11.sp else 10.sp,
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(platformStyle.accent.copy(alpha = 0.16f))
                                .border(1.dp, platformStyle.accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = gearInfo,
                                color = palette.text,
                                fontSize = if (spacious) 15.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                        }

                        // Range to empty
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${vehicle.rangeMiles} mi",
                                color = palette.text,
                                fontSize = if (spacious) 15.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            Text(
                                text = if (speedMph > 1) {
                                    "${"%.1f".format(vehicle.instantMpg)} mpg"
                                } else {
                                    "${"%.1f".format(vehicle.avgMpg)} avg"
                                },
                                color = palette.muted,
                                fontSize = if (spacious) 11.sp else 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Right Dial: Tachometer (0..7000 RPM, redline at 6000+)
                val rpmAccent = when {
                    vehicle.engineRpm >= 5_800 -> Color(0xFFEF4444)
                    vehicle.engineRpm >= 4_200 -> Color(0xFFF59E0B)
                    else -> Color(0xFF34D399)
                }
                ClusterArcGauge(
                    value = vehicle.engineRpm.toFloat(),
                    maxValue = 7_000f,
                    primaryLabel = "%.1f".format(vehicle.engineRpm / 1_000f),
                    unitLabel = "x1K RPM",
                    accentColor = rpmAccent,
                    redlineFraction = 6_000f / 7_000f,
                    majorTicks = 7,
                    compact = compact || narrow,
                    spacious = spacious,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            // Bottom Mini-Gauges Bar: Fuel (E..F) + Coolant Temp (C..H) + Gear/Range on narrow layouts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (narrow) {
                    Text(
                        text = "$gearInfo · ${vehicle.rangeMiles}mi",
                        color = palette.text,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                // Fuel bar
                ClusterMiniBar(
                    leftLabel = "E",
                    rightLabel = "F ${vehicle.fuelPercent}%",
                    fraction = (vehicle.fuelPercent / 100f).coerceIn(0f, 1f),
                    accentColor = fuelAccent,
                    modifier = Modifier.weight(1.25f),
                )

                // Coolant temp bar (120°F..240°F)
                val coolantFrac = ((vehicle.coolantTempF - 120f) / 120f).coerceIn(0.08f, 1f)
                ClusterMiniBar(
                    leftLabel = "C",
                    rightLabel = "${vehicle.coolantTempF}°F",
                    fraction = coolantFrac,
                    accentColor = coolantAccent,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ClusterArcGauge(
    value: Float,
    maxValue: Float,
    primaryLabel: String,
    unitLabel: String,
    accentColor: Color,
    redlineFraction: Float?,
    majorTicks: Int,
    compact: Boolean,
    spacious: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAutomotivePalette.current
    val targetFraction = (value / maxValue).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "cluster_gauge_sweep",
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .aspectRatio(1f, matchHeightConstraintsFirst = true)
                .padding(2.dp),
        ) {
            val startAngle = 145f
            val sweepTotal = 250f
            val strokePx = (size.minDimension * 0.095f).coerceIn(5.dp.toPx(), 12.dp.toPx())
            val inset = strokePx / 2f + 3.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Track arc
            drawArc(
                color = palette.border.copy(alpha = 0.85f),
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // Optional redline segment on tachometer
            if (redlineFraction != null) {
                val redStart = startAngle + sweepTotal * redlineFraction
                val redSweep = sweepTotal * (1f - redlineFraction)
                drawArc(
                    color = Color(0xFFEF4444).copy(alpha = 0.45f),
                    startAngle = redStart,
                    sweepAngle = redSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                )
            }

            // Active progress arc
            val activeSweep = sweepTotal * animatedFraction
            if (activeSweep > 0.5f) {
                drawArc(
                    color = accentColor,
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }

            // Tick marks around the inner rim
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = (size.minDimension / 2f) - strokePx - 5.dp.toPx()
            val innerR = outerR - (size.minDimension * 0.07f).coerceAtLeast(3.dp.toPx())
            for (i in 0..majorTicks) {
                val frac = i.toFloat() / majorTicks.toFloat()
                val angleDeg = startAngle + sweepTotal * frac
                val rad = angleDeg * (PI / 180.0)
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                val isRed = redlineFraction != null && frac >= redlineFraction - 0.01f
                drawLine(
                    color = if (isRed) Color(0xFFEF4444).copy(alpha = 0.85f) else palette.muted.copy(alpha = 0.5f),
                    start = Offset(center.x + innerR * cosA, center.y + innerR * sinA),
                    end = Offset(center.x + outerR * cosA, center.y + outerR * sinA),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Glowing tip indicator dot on active arc end
            val tipAngleRad = (startAngle + activeSweep) * (PI / 180.0)
            val arcRadius = arcSize.width / 2f
            val tipOffset = Offset(
                center.x + arcRadius * cos(tipAngleRad).toFloat(),
                center.y + arcRadius * sin(tipAngleRad).toFloat(),
            )
            drawCircle(
                color = Color.White,
                radius = (strokePx * 0.42f).coerceAtLeast(2.5.dp.toPx()),
                center = tipOffset,
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = primaryLabel,
                color = palette.text,
                fontSize = when {
                    compact -> 18.sp
                    spacious -> 26.sp
                    else -> 21.sp
                },
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
            Text(
                text = unitLabel,
                color = palette.muted,
                fontSize = if (compact) 8.sp else 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ClusterMiniBar(
    leftLabel: String,
    rightLabel: String,
    fraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAutomotivePalette.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(leftLabel, color = palette.muted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            Text(
                rightLabel,
                color = accentColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.border),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor),
            )
        }
    }
}

internal fun estimateGearIndicator(speedMph: Int, driveMode: DriveMode): String {
    if (speedMph <= 0) return "P"
    val prefix = if (driveMode == DriveMode.SPORT) "S" else "D"
    val gear = when {
        speedMph < 14 -> 1
        speedMph < 26 -> 2
        speedMph < 38 -> 3
        speedMph < 52 -> 4
        speedMph < 68 -> 5
        else -> 6
    }
    return "$prefix$gear"
}
