# Universal Bridge Automotive (Android / Android Automotive OS)

Native Kotlin + Jetpack Compose automotive head-unit app implementing the **Universal Bridge Architecture**:

- **Left Side Rail (76 dp):** Clock, signal/battery status, Apps drawer (motion-locked while driving), quick-focus Maps & Media shortcuts, Voice Assistant trigger, Bridge Dev Drawer toggle, and Settings.
- **Two Equal 50/50 Swipeable Stack Panels:** Powered by Jetpack Compose `VerticalPager` with vertical swipe navigation, large driver-safe ▲/▼ controls, vertical stack pagination dots, and an inline `+ Stack` manager (add, move across panels, reorder, remove).
- **7 Built-in Interactive Widgets:** Navigation (live demand-driven Compose `Canvas` route map), Now Playing, Phone & Messages, EV Telemetry, Cabin Climate, Weather & Road, and Up Next Agenda.
- **Hardened Core Engine:**
  - `PlatformDetector`: canonical hex vendor normalization, per-family deduplicated protocol handshakes, whole-word OS matching, handshake-gated classification, and conflict fallback to `FallbackUniversalView`.
  - `BridgeManager`: coroutine `Mutex`-serialized device connections, load-before-unmount view swaps, disconnect-epoch abort, bounded event auditing, and deduplicated `BaseUniversalCarView` (`AndroidAutoView`, `CarPlayView`, `FallbackUniversalView`).
  - `UnifiedSessionStore`: reactive `StateFlow` store with cross-panel widget uniqueness, NHTSA motion lockout (`speedMph > 0`), and Jetpack DataStore persistence across app restarts.
- **Real Hardware + Dev Drawer:** Enumerates attached USB Host accessories and paired Bluetooth devices (`HardwareDeviceBridge`), alongside a slide-over Bridge Dev Drawer to hot-swap simulated devices, inspect `detectPlatform()` signal evidence, and inject custom descriptors.

## Build & Test

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk` and can be installed on Android tablets, Android head units, or Android Automotive OS emulators (`adb install app/build/outputs/apk/debug/app-debug.apk`).
