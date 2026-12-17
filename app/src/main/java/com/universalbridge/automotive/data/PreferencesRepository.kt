package com.universalbridge.automotive.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.universalbridge.automotive.core.model.DisplayTheme
import com.universalbridge.automotive.core.model.PanelStackState
import com.universalbridge.automotive.core.model.WidgetId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.headUnitDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "universal_bridge_prefs",
)

data class PersistedHeadUnitSettings(
    val leftWidgets: List<WidgetId>? = null,
    val leftActiveIndex: Int = 0,
    val rightWidgets: List<WidgetId>? = null,
    val rightActiveIndex: Int = 0,
    val displayTheme: DisplayTheme? = null,
    val wrapStackNavigation: Boolean = true,
    val showSwipeHints: Boolean = true,
    val keepScreenOn: Boolean = true,
    val leftPanelRatio: Float = 0.5f,
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LEFT_WIDGETS = stringPreferencesKey("left_widgets")
        val LEFT_ACTIVE_INDEX = intPreferencesKey("left_active_index")
        val RIGHT_WIDGETS = stringPreferencesKey("right_widgets")
        val RIGHT_ACTIVE_INDEX = intPreferencesKey("right_active_index")
        val DISPLAY_THEME = stringPreferencesKey("display_theme")
        val WRAP_STACK_NAVIGATION = booleanPreferencesKey("wrap_stack_navigation")
        val SHOW_SWIPE_HINTS = booleanPreferencesKey("show_swipe_hints")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val LEFT_PANEL_RATIO = floatPreferencesKey("left_panel_ratio")
    }

    val settingsFlow: Flow<PersistedHeadUnitSettings> = context.headUnitDataStore.data.map { prefs ->
        PersistedHeadUnitSettings(
            leftWidgets = prefs[Keys.LEFT_WIDGETS]?.let(::decodeWidgets),
            leftActiveIndex = prefs[Keys.LEFT_ACTIVE_INDEX] ?: 0,
            rightWidgets = prefs[Keys.RIGHT_WIDGETS]?.let(::decodeWidgets),
            rightActiveIndex = prefs[Keys.RIGHT_ACTIVE_INDEX] ?: 0,
            displayTheme = prefs[Keys.DISPLAY_THEME]?.let { name ->
                DisplayTheme.entries.firstOrNull { it.name == name }
            },
            wrapStackNavigation = prefs[Keys.WRAP_STACK_NAVIGATION] ?: true,
            showSwipeHints = prefs[Keys.SHOW_SWIPE_HINTS] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            leftPanelRatio = (prefs[Keys.LEFT_PANEL_RATIO] ?: 0.5f).coerceIn(0.28f, 0.72f),
        )
    }

    suspend fun saveStacks(left: PanelStackState, right: PanelStackState) {
        context.headUnitDataStore.edit { prefs ->
            prefs[Keys.LEFT_WIDGETS] = encodeWidgets(left.widgets)
            prefs[Keys.LEFT_ACTIVE_INDEX] = left.activeIndex
            prefs[Keys.RIGHT_WIDGETS] = encodeWidgets(right.widgets)
            prefs[Keys.RIGHT_ACTIVE_INDEX] = right.activeIndex
        }
    }

    suspend fun saveDisplayTheme(theme: DisplayTheme) {
        context.headUnitDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_THEME] = theme.name
        }
    }

    suspend fun saveUiSettings(wrapStackNavigation: Boolean, showSwipeHints: Boolean) {
        context.headUnitDataStore.edit { prefs ->
            prefs[Keys.WRAP_STACK_NAVIGATION] = wrapStackNavigation
            prefs[Keys.SHOW_SWIPE_HINTS] = showSwipeHints
        }
    }

    suspend fun saveKeepScreenOn(keepScreenOn: Boolean) {
        context.headUnitDataStore.edit { prefs ->
            prefs[Keys.KEEP_SCREEN_ON] = keepScreenOn
        }
    }

    suspend fun saveLeftPanelRatio(ratio: Float) {
        context.headUnitDataStore.edit { prefs ->
            prefs[Keys.LEFT_PANEL_RATIO] = ratio.coerceIn(0.28f, 0.72f)
        }
    }

    private fun encodeWidgets(widgets: List<WidgetId>): String =
        widgets.joinToString(",") { it.name }

    private fun decodeWidgets(encoded: String): List<WidgetId>? {
        val parsed = encoded
            .split(",")
            .mapNotNull(::decodeWidgetToken)
            .distinct()
        return parsed.takeIf { it.isNotEmpty() }
    }

    companion object {
        fun decodeWidgetToken(rawToken: String): WidgetId? {
            val token = rawToken.trim()
            if (token == "EV_TELEMETRY") return WidgetId.VEHICLE_INFO
            return WidgetId.entries.firstOrNull { it.name == token }
        }
    }
}
