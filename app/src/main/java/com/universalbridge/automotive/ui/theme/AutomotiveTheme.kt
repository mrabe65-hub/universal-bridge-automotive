package com.universalbridge.automotive.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.universalbridge.automotive.core.model.DisplayTheme
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.WidgetId

data class AutomotivePalette(
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val stackLip: Color,
    val dock: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val isNight: Boolean,
)

data class PlatformStyle(
    val platform: PlatformType,
    val accent: Color,
    val secondary: Color,
    val mediaAccent: Color,
    val mapsLabel: String,
    val mediaLabel: String,
    val cardCornerDp: Int,
    val iconCornerDp: Int,
)

private val NightPalette = AutomotivePalette(
    bg = Color(0xFF0E1117),
    surface = Color(0xFF181D26),
    surfaceAlt = Color(0xFF222936),
    stackLip = Color(0xFF131821),
    dock = Color(0xFF12161E),
    border = Color(0x22FFFFFF),
    text = Color(0xFFF3F5F8),
    muted = Color(0xFF98A2B3),
    isNight = true,
)

private val DayPalette = AutomotivePalette(
    bg = Color(0xFFE4EBF3),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEEF3F8),
    stackLip = Color(0xFFD5DFEA),
    dock = Color(0xFFD8E1EC),
    border = Color(0x220F172A),
    text = Color(0xFF0F172A),
    muted = Color(0xFF475569),
    isNight = false,
)

val LocalAutomotivePalette = staticCompositionLocalOf { NightPalette }

fun platformStyleFor(platform: PlatformType?, isNight: Boolean): PlatformStyle = when (platform) {
    PlatformType.IOS -> PlatformStyle(
        platform = PlatformType.IOS,
        accent = if (isNight) Color(0xFF0A84FF) else Color(0xFF007AFF),
        secondary = if (isNight) Color(0xFF30D158) else Color(0xFF248A3D),
        mediaAccent = Color(0xFFFF375F),
        mapsLabel = "Apple Maps",
        mediaLabel = "Apple Music",
        cardCornerDp = 20,
        iconCornerDp = 12,
    )

    PlatformType.ANDROID -> PlatformStyle(
        platform = PlatformType.ANDROID,
        accent = if (isNight) Color(0xFF8AB4F8) else Color(0xFF1A73E8),
        secondary = if (isNight) Color(0xFF1E8E3E) else Color(0xFF137333),
        mediaAccent = Color(0xFF4285F4),
        mapsLabel = "Google Maps",
        mediaLabel = "YouTube Music",
        cardCornerDp = 22,
        iconCornerDp = 20,
    )

    else -> PlatformStyle(
        platform = PlatformType.UNKNOWN,
        accent = if (isNight) Color(0xFFF59E0B) else Color(0xFFD97706),
        secondary = if (isNight) Color(0xFFF59E0B) else Color(0xFFD97706),
        mediaAccent = Color(0xFFF59E0B),
        mapsLabel = "Onboard Nav",
        mediaLabel = "Bluetooth A2DP",
        cardCornerDp = 18,
        iconCornerDp = 12,
    )
}

fun widgetBadgeColor(widgetId: WidgetId, isIos: Boolean): Color = when (widgetId) {
    WidgetId.NAV_MAP -> if (isIos) Color(0xFF30D158) else Color(0xFF1E8E3E)
    WidgetId.MEDIA_PLAYER -> if (isIos) Color(0xFFFF375F) else Color(0xFFD93025)
    WidgetId.COMMS_HUB -> if (isIos) Color(0xFF34C759) else Color(0xFF1A73E8)
    WidgetId.VEHICLE_INFO -> if (isIos) Color(0xFFFF9F0A) else Color(0xFFE37400)
    WidgetId.CLIMATE_WIDGET -> if (isIos) Color(0xFF0A84FF) else Color(0xFF0284C7)
    WidgetId.WEATHER_ROAD -> if (isIos) Color(0xFF38BDF8) else Color(0xFF0E7490)
    WidgetId.CALENDAR_AGENDA -> if (isIos) Color(0xFFFF453A) else Color(0xFF0F766E)
}

fun widgetIcon(widgetId: WidgetId): ImageVector = when (widgetId) {
    WidgetId.NAV_MAP -> Icons.Rounded.Navigation
    WidgetId.MEDIA_PLAYER -> Icons.Rounded.MusicNote
    WidgetId.COMMS_HUB -> Icons.Rounded.Phone
    WidgetId.VEHICLE_INFO -> Icons.Rounded.LocalGasStation
    WidgetId.CLIMATE_WIDGET -> Icons.Rounded.AcUnit
    WidgetId.WEATHER_ROAD -> Icons.Rounded.Cloud
    WidgetId.CALENDAR_AGENDA -> Icons.Rounded.CalendarMonth
}

@Composable
fun UniversalBridgeTheme(
    displayTheme: DisplayTheme,
    content: @Composable () -> Unit,
) {
    val palette = if (displayTheme == DisplayTheme.NIGHT) NightPalette else DayPalette
    val colorScheme = if (displayTheme == DisplayTheme.NIGHT) {
        darkColorScheme(
            primary = Color(0xFF38BDF8),
            onPrimary = Color(0xFF0B1118),
            secondary = Color(0xFF34D399),
            background = palette.bg,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF007AFF),
            onPrimary = Color.White,
            secondary = Color(0xFF137333),
            background = palette.bg,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
        )
    }

    CompositionLocalProvider(LocalAutomotivePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}
