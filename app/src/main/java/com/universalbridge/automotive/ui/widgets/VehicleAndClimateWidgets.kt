package com.universalbridge.automotive.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalbridge.automotive.core.model.DriveMode
import com.universalbridge.automotive.core.model.UnifiedSessionState
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette
import com.universalbridge.automotive.ui.theme.PlatformStyle

@Composable
internal fun GasVehicleWidget(
    state: UnifiedSessionState,
    platformStyle: PlatformStyle,
    onSetDriveMode: (DriveMode) -> Unit,
    onFindGasStation: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val v = state.vehicle
    val speedMph = state.navigation.speedMph

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val narrow = maxWidth < 250.dp
        val compact = maxHeight < 225.dp
        val spacious = maxHeight >= 270.dp && maxWidth >= 280.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
        ) {
            // Automotive Instrument Cluster (Speedometer, Gear/Range, Tachometer, Fuel & Coolant bars)
            VehicleInstrumentCluster(
                vehicle = v,
                speedMph = speedMph,
                platformStyle = platformStyle,
                compact = compact,
                spacious = spacious,
                modifier = Modifier
                    .weight(if (compact) 1.55f else 1.75f)
                    .fillMaxWidth(),
            )

            // Secondary Chassis & Fluids Telemetry Strip
            Row(
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetricTile("Oil Life", "${v.oilLifePercent}% · OK", Modifier.weight(1f).fillMaxHeight(), spacious)
                MetricTile("Tires", "${v.tirePressurePsi} PSI", Modifier.weight(1f).fillMaxHeight(), spacious)
                MetricTile("12V Batt", "${"%.1f".format(v.batteryVolts)}V", Modifier.weight(1f).fillMaxHeight(), spacious)
                if (!narrow) {
                    MetricTile(
                        label = if (v.obdConnected) "OBD-II" else "Avg MPG",
                        value = if (v.obdConnected) "LIVE" else "${"%.1f".format(v.avgMpg)}",
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        spacious = spacious,
                    )
                }
            }

            // Bottom Row: Drive Mode Selector + 1-Tap Nearby Gas Station Search
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceAlt)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    DriveMode.entries.forEach { mode ->
                        val selected = v.driveMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) platformStyle.secondary else Color.Transparent)
                                .heightIn(min = 32.dp)
                                .clickable { onSetDriveMode(mode) }
                                .padding(horizontal = if (narrow) 7.dp else 10.dp, vertical = if (spacious) 7.dp else 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mode.label,
                                color = if (selected) Color.White else palette.muted,
                                fontSize = if (spacious) 12.sp else 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Surface(
                    color = Color(0xFFF59E0B),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clickable(onClick = onFindGasStation),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (narrow) 9.dp else 11.dp, vertical = if (spacious) 8.dp else 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.LocalGasStation,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (narrow) "Gas" else "Find Gas",
                            color = Color.Black,
                            fontSize = if (spacious) 12.sp else 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ClimateWidget(
    state: UnifiedSessionState,
    platformStyle: PlatformStyle,
    onAdjustDriverTemp: (Int) -> Unit,
    onAdjustPassengerTemp: (Int) -> Unit,
    onSetFanLevel: (Int) -> Unit,
    onCycleSeatHeat: () -> Unit,
    onToggleDefrost: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    val v = state.vehicle
    val heatLabels = listOf("Off", "Low", "Med", "High")

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compact = maxHeight < 215.dp
        val spacious = maxHeight >= 265.dp && maxWidth >= 270.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ZoneTempCard(
                    label = "DRIVER",
                    tempF = v.driverTempF,
                    onMinus = { onAdjustDriverTemp(-1) },
                    onPlus = { onAdjustDriverTemp(+1) },
                    spacious = spacious,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                ZoneTempCard(
                    label = "PASSENGER",
                    tempF = v.passengerTempF,
                    onMinus = { onAdjustPassengerTemp(-1) },
                    onPlus = { onAdjustPassengerTemp(+1) },
                    spacious = spacious,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    "FAN SPEED (${v.fanLevel}/5)",
                    color = palette.muted,
                    fontSize = if (spacious) 12.sp else 11.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..5).forEach { level ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = if (spacious) 38.dp else 32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (level <= v.fanLevel) platformStyle.secondary else palette.surfaceAlt)
                                .clickable { onSetFanLevel(level) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$level",
                                color = if (level <= v.fanLevel) Color.White else palette.muted,
                                fontSize = if (spacious) 13.sp else 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (v.driverSeatHeat > 0) Color(0x40F59E0B) else palette.surfaceAlt)
                        .clickable(onClick = onCycleSeatHeat)
                        .padding(vertical = if (spacious) 11.dp else 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Seat Heat: ${heatLabels[v.driverSeatHeat.coerceIn(0, 3)]}",
                        color = if (v.driverSeatHeat > 0) Color(0xFFF59E0B) else palette.text,
                        fontSize = if (spacious) 13.sp else 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (v.defrostOn) Color(0x4038BDF8) else palette.surfaceAlt)
                        .clickable(onClick = onToggleDefrost)
                        .padding(vertical = if (spacious) 11.dp else 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (v.defrostOn) "Defrost: ON" else "Defrost: Off",
                        color = if (v.defrostOn) Color(0xFF38BDF8) else palette.text,
                        fontSize = if (spacious) 13.sp else 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoneTempCard(
    label: String,
    tempF: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    spacious: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAutomotivePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceAlt)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(if (spacious) 12.dp else 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, color = palette.muted, fontSize = if (spacious) 11.sp else 10.sp)
        Text(
            "$tempF°",
            color = palette.text,
            fontSize = if (spacious) 34.sp else 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallStepButton("-", spacious, onMinus)
            SmallStepButton("+", spacious, onPlus)
        }
    }
}

@Composable
private fun SmallStepButton(symbol: String, spacious: Boolean = false, onClick: () -> Unit) {
    val palette = LocalAutomotivePalette.current
    Box(
        modifier = Modifier
            .size(if (spacious) 38.dp else 34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            color = palette.text,
            fontSize = if (spacious) 18.sp else 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
