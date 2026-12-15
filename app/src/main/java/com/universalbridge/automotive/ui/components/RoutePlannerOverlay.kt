package com.universalbridge.automotive.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalbridge.automotive.core.model.ActiveTurnByTurnRoute
import com.universalbridge.automotive.core.model.NavigationState
import com.universalbridge.automotive.core.model.PlaceSearchResult
import com.universalbridge.automotive.core.navigation.TurnByTurnEngine
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette
import com.universalbridge.automotive.ui.theme.PlatformStyle
import com.universalbridge.automotive.ui.widgets.turnIconFor
import com.universalbridge.automotive.viewmodel.HeadUnitUiState

/**
 * Landscape-optimized multi-destination Route Planner overlay:
 * - Left pane: live Nominatim address/POI search + quick nearby shortcuts
 * - Right pane: ordered stop list with Move Up/Down/Remove + Start Turn-by-Turn
 */
@Composable
fun RoutePlannerOverlay(
    navState: NavigationState,
    uiState: HeadUnitUiState,
    platformStyle: PlatformStyle,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onAddStop: (PlaceSearchResult, Boolean) -> Unit,
    onRemoveStop: (String) -> Unit,
    onReorderStop: (String, Int) -> Unit,
    onStartRoute: () -> Unit,
    onClearRoute: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onClose)
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxSize()
                .clickable(enabled = false) {},
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, tint = platformStyle.accent, modifier = Modifier.size(18.dp))
                        Text("Multi-Stop Turn-by-Turn Planner", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable(onClick = onClose),
                    ) {
                        Text("Close", color = palette.text, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
                HorizontalDivider(color = palette.border)

                // Split Body: Search (left) | Planned Stops (right)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    // Left: Destination & POI Search
                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = onQueryChange,
                                placeholder = { Text("Address, city, or place...", fontSize = 12.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearch(uiState.searchQuery) }),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = { onSearch(uiState.searchQuery) },
                                colors = ButtonDefaults.buttonColors(containerColor = platformStyle.accent),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(50.dp),
                            ) {
                                if (uiState.isSearchingPlaces) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // Nearby quick search chips
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("Gas Station", "EV Charger", "Coffee", "Grocery").forEach { quick ->
                                Surface(
                                    color = palette.surfaceAlt,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSearch(quick) },
                                ) {
                                    Text(
                                        text = quick,
                                        color = palette.text,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }

                        uiState.searchMessage?.let { msg ->
                            Text(msg, color = platformStyle.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (uiState.searchResults.isEmpty() && !uiState.isSearchingPlaces) {
                                Text(
                                    text = "Search an address or tap a category above, then tap \"Go\" to start immediately or \"+ Stop\" to build a multi-stop route.",
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            } else {
                                uiState.searchResults.forEach { result ->
                                    Surface(
                                        color = palette.surfaceAlt,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(result.name, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(result.subtitle, color = palette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Surface(
                                                color = palette.surface,
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, palette.border),
                                                modifier = Modifier.clickable { onAddStop(result, false) },
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = platformStyle.accent, modifier = Modifier.size(14.dp))
                                                    Text("Stop", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                            Surface(
                                                color = platformStyle.secondary,
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.clickable { onAddStop(result, true) },
                                            ) {
                                                Text(
                                                    text = "Go",
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    VerticalDivider(color = palette.border)

                    // Right: Ordered Multi-Stop Itinerary
                    Column(
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxHeight()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "ROUTE STOPS (${navState.plannedStops.size})",
                                color = palette.muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (navState.plannedStops.isNotEmpty()) {
                                Text(
                                    text = "Clear All",
                                    color = Color(0xFFF87171),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable(onClick = onClearRoute),
                                )
                            }
                        }

                        // Origin chip
                        Surface(
                            color = palette.surfaceAlt.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (navState.gpsActive) "Start: ${navState.locationLabel} (Live GPS)" else "Start: Waiting for GPS lock",
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Numbered Stops List
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (navState.plannedStops.isEmpty()) {
                                Text(
                                    text = "No stops queued yet. Add 1 or more stops on the left to build a turn-by-turn trip.",
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            } else {
                                navState.plannedStops.forEachIndexed { idx, stop ->
                                    val isFinal = idx == navState.plannedStops.lastIndex
                                    Surface(
                                        color = palette.surfaceAlt,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isFinal) Color(0xFFEF4444) else platformStyle.accent),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (isFinal) {
                                                    Icon(Icons.Rounded.Flag, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                                } else {
                                                    Text("${idx + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(stop.name, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(stop.address, color = palette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                TinyOrderBtn(Icons.Rounded.ArrowUpward, idx > 0) {
                                                    onReorderStop(stop.id, -1)
                                                }
                                                TinyOrderBtn(Icons.Rounded.ArrowDownward, idx < navState.plannedStops.lastIndex) {
                                                    onReorderStop(stop.id, 1)
                                                }
                                                TinyOrderBtn(Icons.Rounded.Close, true) {
                                                    onRemoveStop(stop.id)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Action Footer
                        Button(
                            onClick = onStartRoute,
                            enabled = navState.plannedStops.isNotEmpty() && !uiState.isCalculatingRoute,
                            colors = ButtonDefaults.buttonColors(containerColor = platformStyle.secondary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (uiState.isCalculatingRoute) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Calculating Route...", fontSize = 12.sp)
                            } else {
                                Text(
                                    text = if (navState.activeTurnByTurn != null) {
                                        "Update Multi-Stop Route (${navState.plannedStops.size})"
                                    } else {
                                        "Start Turn-by-Turn (${navState.plannedStops.size} ${if (navState.plannedStops.size == 1) "Stop" else "Stops"})"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Displays all upcoming step-by-step maneuvers in the active multi-stop route.
 */
@Composable
fun TurnListOverlay(
    route: ActiveTurnByTurnRoute,
    platformStyle: PlatformStyle,
    onClose: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(onClick = onClose)
            .padding(18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .fillMaxHeight(0.9f)
                .clickable(enabled = false) {},
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Upcoming Turn-by-Turn Steps", color = palette.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${TurnByTurnEngine.formatDurationMinutes(route.remainingDurationSec)} · " +
                                "${TurnByTurnEngine.formatDistanceImperial(route.remainingDistanceMeters)} · ${route.stops.size} stop${if (route.stops.size == 1) "" else "s"}",
                            color = palette.muted,
                            fontSize = 12.sp,
                        )
                    }
                    Surface(
                        color = palette.surfaceAlt,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable(onClick = onClose),
                    ) {
                        Text("Close", color = palette.text, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
                HorizontalDivider(color = palette.border)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    route.steps.drop(route.currentStepIndex).forEachIndexed { offset, step ->
                        val isCurrent = offset == 0
                        val distText = if (isCurrent) {
                            TurnByTurnEngine.formatDistanceImperial(route.nextManeuverDistanceMeters)
                        } else {
                            TurnByTurnEngine.formatDistanceImperial(step.distanceMeters)
                        }
                        Surface(
                            color = if (isCurrent) platformStyle.accent.copy(alpha = 0.16f) else palette.surfaceAlt,
                            shape = RoundedCornerShape(12.dp),
                            border = if (isCurrent) BorderStroke(1.dp, platformStyle.accent) else null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isCurrent) platformStyle.accent else palette.surface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = turnIconFor(step.turnDirection),
                                        contentDescription = null,
                                        tint = if (isCurrent) Color.White else palette.text,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(step.instruction, color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    if (step.roadName.isNotBlank()) {
                                        Text(step.roadName, color = palette.muted, fontSize = 12.sp)
                                    }
                                }
                                Text(distText, color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TinyOrderBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surface.copy(alpha = if (enabled) 1f else 0.35f),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .size(26.dp)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = palette.text, modifier = Modifier.size(14.dp))
        }
    }
}
