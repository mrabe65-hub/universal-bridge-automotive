package com.universalbridge.automotive.core.views

import com.universalbridge.automotive.core.model.LayoutStyle
import com.universalbridge.automotive.core.model.PlatformDetectionResult
import com.universalbridge.automotive.core.model.PlatformType
import com.universalbridge.automotive.core.model.ViewRenderSnapshot
import com.universalbridge.automotive.core.state.UnifiedSessionStore

interface UniversalCarView {
    val moduleId: String
    val platform: PlatformType
    val displayName: String
    fun mount(session: UnifiedSessionStore, detection: PlatformDetectionResult): ViewRenderSnapshot
    fun render(): ViewRenderSnapshot
    fun unmount()
}

data class CarViewProfile(
    val moduleId: String,
    val platform: PlatformType,
    val displayName: String,
    val layoutStyle: LayoutStyle,
    val assistantName: String,
    val mapsProvider: String,
    val mediaProvider: String,
)

/**
 * Shared base class for head-unit adaptive surface profiles.
 *
 * Architectural note: Real Apple CarPlay and Android Auto are phone-rendered
 * projection protocols governed by MFi / Android Auto partner licensing. This
 * AAOS-style head-unit dashboard renders a unified car-side UI that adapts its
 * theme, voice routing, and companion metadata to the verified connected phone.
 */
abstract class BaseUniversalCarView(
    private val profile: CarViewProfile,
) : UniversalCarView {
    override val moduleId: String = profile.moduleId
    override val platform: PlatformType = profile.platform
    override val displayName: String = profile.displayName

    private var session: UnifiedSessionStore? = null
    private var mounted: Boolean = false

    override fun mount(
        session: UnifiedSessionStore,
        detection: PlatformDetectionResult,
    ): ViewRenderSnapshot {
        this.session = session
        this.mounted = true
        return render()
    }

    override fun render(): ViewRenderSnapshot {
        val activeSession = session
        check(mounted && activeSession != null) {
            "$moduleId cannot render before mount()."
        }
        val state = activeSession.current
        val route = state.activeRoute()
        val track = state.media.currentTrack

        return ViewRenderSnapshot(
            moduleId = moduleId,
            platform = platform,
            displayName = displayName,
            layoutStyle = profile.layoutStyle,
            assistantName = profile.assistantName,
            mapsProvider = profile.mapsProvider,
            mediaProvider = profile.mediaProvider,
            activeWidgets = listOf(state.leftStack.activeWidget, state.rightStack.activeWidget),
            leftStack = state.leftStack,
            rightStack = state.rightStack,
            destination = route.destination,
            nowPlaying = "${track.title} — ${track.artist}",
            isPlaying = state.media.isPlaying,
            activeCall = state.communications.activeCallContact,
            driverTempF = state.vehicle.driverTempF,
            displayTheme = state.vehicle.displayTheme,
        )
    }

    override fun unmount() {
        mounted = false
        session = null
    }
}

class AndroidAutoView : BaseUniversalCarView(
    CarViewProfile(
        moduleId = "AndroidAutoView",
        platform = PlatformType.ANDROID,
        displayName = "Android Auto Adaptive Surface",
        layoutStyle = LayoutStyle.COOLWALK_DUAL_STACK,
        assistantName = "Google Assistant",
        mapsProvider = "Google Maps",
        mediaProvider = "YouTube Music",
    ),
)

class CarPlayView : BaseUniversalCarView(
    CarViewProfile(
        moduleId = "CarPlayView",
        platform = PlatformType.IOS,
        displayName = "Apple CarPlay Adaptive Surface",
        layoutStyle = LayoutStyle.CARPLAY_DUAL_STACK,
        assistantName = "Siri",
        mapsProvider = "Apple Maps",
        mediaProvider = "Apple Music",
    ),
)

class FallbackUniversalView : BaseUniversalCarView(
    CarViewProfile(
        moduleId = "FallbackUniversalView",
        platform = PlatformType.UNKNOWN,
        displayName = "Universal Native Vehicle Surface",
        layoutStyle = LayoutStyle.NATIVE_DUAL_STACK,
        assistantName = "Vehicle Voice",
        mapsProvider = "Onboard Navigation",
        mediaProvider = "Bluetooth A2DP",
    ),
)
