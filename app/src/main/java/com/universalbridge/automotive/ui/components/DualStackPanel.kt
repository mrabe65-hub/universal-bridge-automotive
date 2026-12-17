package com.universalbridge.automotive.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalbridge.automotive.core.model.PanelId
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.UnifiedSessionState
import com.universalbridge.automotive.core.model.WidgetId
import com.universalbridge.automotive.ui.theme.LocalAutomotivePalette
import com.universalbridge.automotive.ui.theme.PlatformStyle
import com.universalbridge.automotive.ui.theme.widgetBadgeColor
import com.universalbridge.automotive.ui.theme.widgetIcon
import com.universalbridge.automotive.ui.widgets.WidgetActionCallbacks
import com.universalbridge.automotive.ui.widgets.WidgetBodyContent
import com.universalbridge.automotive.viewmodel.HeadUnitUiState
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun DualStackPanel(
    panelId: PanelId,
    state: UnifiedSessionState,
    uiState: HeadUnitUiState,
    liveAlbumArt: Bitmap?,
    platformStyle: PlatformStyle,
    isManaging: Boolean,
    showSwipeHints: Boolean,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onJumpIndex: (Int) -> Unit,
    onToggleManage: () -> Unit,
    onAddWidget: (WidgetId) -> Unit,
    onRemoveWidget: (WidgetId) -> Unit,
    onReorderWidget: (WidgetId, Int) -> Unit,
    widgetCallbacks: WidgetActionCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAutomotivePalette.current
    val stack = state.stackFor(panelId)
    val otherPanel = if (panelId == PanelId.LEFT) PanelId.RIGHT else PanelId.LEFT
    val otherStack = state.stackFor(otherPanel)
    val isIos = platformStyle.platform == PlatformType.IOS
    val isLocked = state.isMotionLocked
    val activeWidget = stack.activeWidget

    val pagerState = rememberPagerState(
        initialPage = stack.activeIndex.coerceIn(0, stack.widgets.lastIndex),
        pageCount = { stack.widgets.size },
    )

    LaunchedEffect(stack.activeIndex, stack.widgets) {
        val target = stack.activeIndex.coerceIn(0, stack.widgets.lastIndex)
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled != stack.activeIndex && settled in stack.widgets.indices) {
                    onJumpIndex(settled)
                }
            }
    }

    Box(modifier = modifier.padding(bottom = 2.dp)) {
        if (stack.widgets.size > 1) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .padding(horizontal = 14.dp)
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                    .background(palette.stackLip),
            )
        }

        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(platformStyle.cardCornerDp.dp),
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (stack.widgets.size > 1) 2.dp else 0.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val narrow = maxWidth < 250.dp
                    val btnSize = if (narrow) 24 else 26

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (narrow) 6.dp else 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(19.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(widgetBadgeColor(activeWidget, isIos)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = widgetIcon(activeWidget),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Text(
                                text = if (narrow) activeWidget.shortTitle else activeWidget.title,
                                color = palette.text,
                                fontSize = if (narrow) 11.sp else 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!narrow) {
                                Text(
                                    text = "${stack.activeIndex + 1}/${stack.widgets.size}",
                                    color = palette.muted,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            HeaderIconChip(
                                icon = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Previous widget",
                                enabled = stack.widgets.size > 1,
                                sizeDp = btnSize,
                                onClick = onSwipeDown,
                            )
                            HeaderIconChip(
                                icon = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Next widget",
                                enabled = stack.widgets.size > 1,
                                sizeDp = btnSize,
                                onClick = onSwipeUp,
                            )

                            val manageBg = when {
                                isLocked -> palette.surfaceAlt.copy(alpha = 0.55f)
                                isManaging -> platformStyle.accent
                                else -> palette.surfaceAlt
                            }
                            Surface(
                                color = manageBg,
                                shape = RoundedCornerShape(7.dp),
                                modifier = Modifier
                                    .height(btnSize.dp)
                                    .clickable(enabled = !isLocked, onClick = onToggleManage),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = if (narrow) 6.dp else 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = when {
                                            isLocked -> if (narrow) "P" else "Parked"
                                            isManaging -> "Done"
                                            else -> if (narrow) "+" else "+ Stack"
                                        },
                                        color = when {
                                            isLocked -> palette.muted
                                            isManaging -> Color.White
                                            else -> palette.text
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.border)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val isMap = activeWidget == WidgetId.NAV_MAP
                    VerticalPager(
                        state = pagerState,
                        // When interactive OSM map is active, allow panning the map cleanly; header ▲/▼ and pagination dots still switch stack immediately
                        userScrollEnabled = !isManaging && stack.widgets.size > 1 && !isMap,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = if (isMap) 3.dp else 6.dp,
                                top = if (isMap) 3.dp else 4.dp,
                                end = if (isMap) 9.dp else 11.dp,
                                bottom = if (isMap) 3.dp else 4.dp,
                            ),
                    ) { page ->
                        val widgetId = stack.widgets[page]
                        WidgetBodyContent(
                            widgetId = widgetId,
                            state = state,
                            uiState = uiState,
                            liveAlbumArt = liveAlbumArt,
                            platformStyle = platformStyle,
                            callbacks = widgetCallbacks,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        stack.widgets.forEachIndexed { idx, _ ->
                            val active = idx == stack.activeIndex
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(if (active) 18.dp else 6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) platformStyle.accent else palette.muted.copy(alpha = 0.4f))
                                    .clickable { onJumpIndex(idx) },
                            )
                        }
                    }

                    if (isManaging && !isLocked) {
                        val available = WidgetId.entries.filterNot { it in stack.widgets }
                        Surface(
                            color = palette.surface.copy(alpha = 0.96f),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "CURRENT ${panelId.name} STACK (${stack.widgets.size})",
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )

                                stack.widgets.forEachIndexed { idx, wid ->
                                    Surface(
                                        color = palette.surfaceAlt,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        onJumpIndex(idx)
                                                        onToggleManage()
                                                    },
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(widgetBadgeColor(wid, isIos)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        widgetIcon(wid),
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                }
                                                Text(wid.title, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                SmallManageIcon(Icons.Rounded.ArrowUpward, idx > 0) {
                                                    onReorderWidget(wid, -1)
                                                }
                                                SmallManageIcon(Icons.Rounded.ArrowDownward, idx < stack.widgets.lastIndex) {
                                                    onReorderWidget(wid, 1)
                                                }
                                                SmallManageIcon(Icons.Rounded.Close, stack.widgets.size > 1) {
                                                    onRemoveWidget(wid)
                                                }
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = palette.border)
                                Text(
                                    text = "ADD OR MOVE WIDGET (UNIQUE ACROSS PANELS)",
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )

                                available.forEach { wid ->
                                    val onOther = wid in otherStack.widgets
                                    val lockedAsSoleOther = onOther && otherStack.widgets.size <= 1
                                    val actionLabel = when {
                                        lockedAsSoleOther -> "Only on ${otherPanel.name.lowercase().replaceFirstChar(Char::uppercase)}"
                                        onOther -> "Move from ${otherPanel.name.lowercase().replaceFirstChar(Char::uppercase)}"
                                        else -> "+ Add"
                                    }
                                    Surface(
                                        color = palette.surfaceAlt.copy(alpha = if (lockedAsSoleOther) 0.45f else 1f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !lockedAsSoleOther) { onAddWidget(wid) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(widgetBadgeColor(wid, isIos)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        widgetIcon(wid),
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                                Column {
                                                    Text(wid.title, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        wid.description,
                                                        color = palette.muted,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = actionLabel,
                                                color = if (lockedAsSoleOther) palette.muted else platformStyle.accent,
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

                if (showSwipeHints && activeWidget != WidgetId.NAV_MAP) {
                    val nextWidget = stack.widgets[(stack.activeIndex + 1) % stack.widgets.size]
                    HorizontalDivider(color = palette.border)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = stack.widgets.size > 1, onClick = onSwipeUp)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (stack.widgets.size > 1) {
                                "Swipe ▲▼ · Next: ${nextWidget.shortTitle}"
                            } else if (isLocked) {
                                "Shift to P to edit stack"
                            } else {
                                "Tap + Stack to add widgets"
                            },
                            color = palette.muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.muted.copy(alpha = 0.4f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderIconChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    sizeDp: Int = 26,
    onClick: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surfaceAlt.copy(alpha = if (enabled) 1f else 0.35f),
        shape = RoundedCornerShape(7.dp),
        modifier = Modifier
            .size(sizeDp.dp)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = palette.text, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun SmallManageIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalAutomotivePalette.current
    Surface(
        color = palette.surface.copy(alpha = if (enabled) 1f else 0.35f),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .size(28.dp)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = palette.text, modifier = Modifier.size(15.dp))
        }
    }
}
