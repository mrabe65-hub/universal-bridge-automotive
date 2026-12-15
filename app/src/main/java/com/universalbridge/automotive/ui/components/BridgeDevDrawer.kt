package com.universalbridge.automotive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalbridge.automotive.core.bridge.BridgeRuntimeState
import com.universalbridge.automotive.core.fixtures.SampleDevices
import com.universalbridge.automotive.core.model.ConnectedDeviceDescriptor
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette

/**
 * Slide-over developer & hardware bridge drawer for testing real USB/BT
 * discovery, hot-swapping simulated Android/iOS devices, inspecting
 * `detectPlatform()` signal evidence, and injecting custom device descriptors.
 */
@Composable
fun BridgeDevDrawer(
    bridgeState: BridgeRuntimeState,
    discoveredHardware: List<ConnectedDeviceDescriptor>,
    onConnectDevice: (ConnectedDeviceDescriptor) -> Unit,
    onConnectCustom: (name: String, vendorId: String, protocol: String) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshHardware: () -> Unit,
    onClearLogs: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    var customName by remember { mutableStateOf("Custom Prototype Phone") }
    var customVendor by remember { mutableStateOf("0x18D1") }
    var customProtocol by remember { mutableStateOf("androidauto-projection") }

    val vendorChoices = listOf(
        "0x18D1" to "0x18D1 Google",
        "0x05AC" to "0x05AC Apple",
        "0x04E8" to "0x04E8 Samsung",
        "0x9999" to "0x9999 Unknown",
    )
    val protocolChoices = listOf(
        "androidauto-projection" to "Android Auto (AAP)",
        "carplay-airplay" to "CarPlay (AirPlay 2)",
        "bt-hfp" to "Bluetooth HFP",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Surface(
            color = palette.surface,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .widthIn(min = 380.dp, max = 520.dp)
                .fillMaxHeight()
                .clickable(enabled = false) {},
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Bridge Dev & Hardware Drawer", color = palette.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Module: ${bridgeState.activeModuleId ?: "Standby"}",
                            color = palette.muted,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.clickable(onClick = onClose),
                    ) {
                        Text("Close", color = palette.text, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }

                HorizontalDivider(color = palette.border)

                // Quick Simulated Hot-Swap Bay
                Text("SIMULATED DEVICE HOT-SWAP", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    SampleDevices.all.forEach { dev ->
                        val active = bridgeState.activeDetection?.device?.id == dev.id
                        Surface(
                            color = if (active) Color(0xFF0A84FF) else palette.surfaceAlt,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onConnectDevice(dev) },
                        ) {
                            Text(
                                text = dev.name.substringAfter("'s ").ifBlank { dev.name },
                                color = if (active) Color.White else palette.text,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.clickable(onClick = onRefreshHardware),
                    ) {
                        Text(
                            text = "Scan USB / BT Hardware (${discoveredHardware.size})",
                            color = palette.text,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                    Surface(
                        color = Color(0xFFEF4444).copy(alpha = 0.2f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.clickable(onClick = onDisconnect),
                    ) {
                        Text(
                            text = "Disconnect",
                            color = Color(0xFFF87171),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }

                if (discoveredHardware.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        discoveredHardware.forEach { hw ->
                            Surface(
                                color = palette.surfaceAlt,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onConnectDevice(hw) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(hw.name, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${hw.vendorId} · ${hw.transport.displayLabel}", color = palette.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.border)

                // Detection Evidence Table
                val det = bridgeState.activeDetection
                Text("DETECTPLATFORM() EVIDENCE", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (det != null) {
                    val summary = if (det.conflictDetected) {
                        "CONFLICT -> UNKNOWN (0%)"
                    } else {
                        "${det.platform.name} (${(det.confidence * 100).toInt()}%) · ${det.matchedProtocol}"
                    }
                    Text(summary, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    if (det.matchedSignals.isEmpty()) {
                        Text("No projection hardware/protocol signals matched.", color = palette.muted, fontSize = 12.sp)
                    } else {
                        det.matchedSignals.forEach { sig ->
                            Surface(
                                color = palette.surfaceAlt,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sig.source.label, color = palette.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                                        Text(sig.detail, color = palette.text, fontSize = 12.sp)
                                    }
                                    Text(
                                        text = "${sig.platformVote.name} +${(sig.weight * 100).toInt()}%",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text("No active device connected.", color = palette.muted, fontSize = 12.sp)
                }

                HorizontalDivider(color = palette.border)

                // Custom Device Injector (test conflict fallback & vendor-only gating)
                Text("CUSTOM DEVICE INJECTOR", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Device Name", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    vendorChoices.forEach { (vid, label) ->
                        val selected = customVendor == vid
                        Surface(
                            color = if (selected) Color(0xFF0A84FF) else palette.surfaceAlt,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { customVendor = vid },
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.White else palette.text,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    protocolChoices.forEach { (proto, label) ->
                        val selected = customProtocol == proto
                        Surface(
                            color = if (selected) Color(0xFF1E8E3E) else palette.surfaceAlt,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { customProtocol = proto },
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.White else palette.text,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                Button(
                    onClick = { onConnectCustom(customName, customVendor, customProtocol) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Detect & Mount Custom Device", fontSize = 12.sp)
                }

                HorizontalDivider(color = palette.border)

                // Lifecycle Audit Log
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("LIFECYCLE LOG (${bridgeState.events.size})", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Clear",
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        modifier = Modifier.clickable(onClick = onClearLogs),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    bridgeState.events.take(25).forEach { evt ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "[${evt.stage.name}]",
                                color = Color(0xFF38BDF8),
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = evt.message,
                                color = palette.text,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
