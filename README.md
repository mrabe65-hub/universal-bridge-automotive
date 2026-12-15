# Universal Bridge Automotive (Android / Android Automotive OS)

Native Kotlin + Jetpack Compose automotive head-unit app implementing the **Universal Bridge Architecture** with live real-world device feeds:

- **Left Side Rail (76 dp):** Live clock, real device network/battery status, Apps drawer (motion-locked while driving), quick-focus Maps & Media shortcuts, Voice Assistant trigger, Bridge Dev Drawer toggle, and Settings.
- **Two Equal 50/50 Swipeable Stack Panels:** Powered by Jetpack Compose `VerticalPager` with vertical swipe navigation, large driver-safe ▲/▼ controls, vertical stack pagination dots, and an inline `+ Stack` manager (add, move across panels, reorder, remove).
- **Live Real-World Data (Zero API Keys Required):**
  - **Live GPS & Auto Speed Lockout (`LiveLocationProvider`):** Uses Android `LocationManager` for real coordinates, speedometer (`mph`), and automatic NHTSA driving lockout.
  - **Interactive Live OpenStreetMap (`NavMapWidget`):** Powered by `osmdroid` with OLED night-mode tile inversion, live GPS marker, recenter control, OSRM driving route polylines, and external Maps handoff.
  - **Live Weather & Hourly Forecast (`LiveWeatherAndRoutingRepository`):** Real-time current conditions, wind, visibility, and 2-hour forecast slots from [Open-Meteo](https://open-meteo.com/).
  - **Live Now Playing & Incoming Messages (`BridgeNotificationListenerService`):** Controls Spotify, YouTube Music, Apple Music, etc. via `MediaSessionManager` with real album art, and reads incoming chat/SMS notifications with real `RemoteInput` quick replies.
  - **Live Calendar Agenda (`LiveCalendarRepository`):** Queries upcoming events from Android `CalendarContract` and plots live OSRM routes on tap.
- **Hardened Core Engine:** `PlatformDetector`, coroutine `Mutex`-serialized `BridgeManager`, `UnifiedSessionStore` with cross-panel uniqueness & NHTSA lockout, and Jetpack DataStore persistence across restarts.

## Enabling Live Data on Your Phone / Head Unit
Open **Settings** (gear icon at bottom-left of the rail) or tap the permission chip inside any widget to grant:
1. **GPS Location & Weather** (`ACCESS_FINE_LOCATION`)
2. **Device Calendar Agenda** (`READ_CALENDAR`)
3. **Now Playing & Messages** (*Android Notification Access* → toggle **Universal Bridge Media & Messages**)
4. **Bluetooth Discovery** (`BLUETOOTH_CONNECT`)

## Build & Test

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
