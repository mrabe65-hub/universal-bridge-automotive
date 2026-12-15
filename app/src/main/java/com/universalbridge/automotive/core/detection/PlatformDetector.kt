package com.universalbridge.automotive.core.detection

import com.universalbridge.automotive.core.model.ConnectedDeviceDescriptor
import com.universalbridge.automotive.core.model.DetectionSignal
import com.universalbridge.automotive.core.model.DetectionSignalSource
import com.universalbridge.automotive.core.model.PlatformDetectionResult
import com.universalbridge.automotive.core.model.PlatformType
import java.time.Instant
import kotlin.math.min
import kotlin.math.round

/**
 * Classifies a connected phone using protocol handshake evidence plus supporting
 * USB Vendor ID and OS descriptor signals.
 *
 * Production automotive note: real CarPlay and Android Auto projection must be
 * gated on a completed, authenticated protocol handshake (iAP2/MFi or AOA/AAP),
 * because USB vendor strings and OS descriptors are self-reported and spoofable.
 * This detector therefore requires a protocol handshake for positive routing and
 * safely routes conflicting or unauthenticated devices to FallbackUniversalView.
 */
object PlatformDetector {
    private data class ProtocolSpec(val label: String, val priority: Int)

    private const val PROTOCOL_WEIGHT = 0.60
    private const val VENDOR_WEIGHT = 0.25
    private const val OS_DESCRIPTOR_WEIGHT = 0.15
    private const val MIN_CLASSIFICATION_MARGIN = 0.55
    private const val GENERIC_PROTOCOL_LABEL = "Generic Bluetooth HFP/A2DP"

    private val appleVendorIds = setOf("0x05AC")
    private val androidVendorIds = setOf(
        "0x18D1", // Google
        "0x04E8", // Samsung
        "0x2A70", // OnePlus
        "0x22B8", // Motorola
        "0x2717", // Xiaomi
    )

    private val iosProtocols = mapOf(
        "carplay-airplay" to ProtocolSpec("CarPlay Wireless (AirPlay 2)", priority = 3),
        "iap2" to ProtocolSpec("Apple iAP2 / MFi Session", priority = 2),
        "mfi-auth" to ProtocolSpec("MFi Hardware Co-Processor Auth", priority = 1),
    )

    private val androidProtocols = mapOf(
        "androidauto-projection" to ProtocolSpec("Android Auto Projection (AAP)", priority = 3),
        "aap-wifi" to ProtocolSpec("Android Auto Wireless (5 GHz Wi-Fi Direct)", priority = 2),
        "aoa-2.0" to ProtocolSpec("Android Open Accessory 2.0", priority = 1),
    )

    private val iosOsPattern = Regex("""\b(?:ios|iphone|ipad)\b""", RegexOption.IGNORE_CASE)
    private val androidOsPattern = Regex("""\bandroid\b""", RegexOption.IGNORE_CASE)

    /**
     * Normalizes hex USB Vendor IDs (e.g. `0x05ac`, `0X18d1`, `04e8`) into
     * canonical `0xXXXX` format (lowercase `0x` + uppercase hex digits).
     */
    fun normalizeVendorId(vendorId: String): String {
        val trimmed = vendorId.trim()
        val hex = trimmed.removePrefix("0x").removePrefix("0X")
        if (hex.isEmpty()) return ""
        return "0x${hex.uppercase()}"
    }

    fun detectPlatform(
        device: ConnectedDeviceDescriptor,
        clock: () -> Instant = { Instant.now() },
    ): PlatformDetectionResult {
        val signals = mutableListOf<DetectionSignal>()
        var androidScore = 0.0
        var iosScore = 0.0

        val normalizedVendor = normalizeVendorId(device.vendorId)
        when {
            normalizedVendor in appleVendorIds -> {
                signals += DetectionSignal(
                    source = DetectionSignalSource.USB_VENDOR,
                    detail = "Matched Apple USB Vendor ID ($normalizedVendor)",
                    platformVote = PlatformType.IOS,
                    weight = VENDOR_WEIGHT,
                )
                iosScore += VENDOR_WEIGHT
            }

            normalizedVendor in androidVendorIds -> {
                signals += DetectionSignal(
                    source = DetectionSignalSource.USB_VENDOR,
                    detail = "Matched Android OEM USB Vendor ID ($normalizedVendor)",
                    platformVote = PlatformType.ANDROID,
                    weight = VENDOR_WEIGHT,
                )
                androidScore += VENDOR_WEIGHT
            }
        }

        // Deduplicate protocol hints per platform family and pick the highest-priority protocol.
        var bestIosProtocol: ProtocolSpec? = null
        var bestAndroidProtocol: ProtocolSpec? = null
        val matchedIosLabels = linkedSetOf<String>()
        val matchedAndroidLabels = linkedSetOf<String>()

        for (rawHint in device.protocolHints) {
            val hint = rawHint.trim().lowercase()
            val iosSpec = iosProtocols[hint]
            if (iosSpec != null) {
                matchedIosLabels += iosSpec.label
                if (bestIosProtocol == null || iosSpec.priority > bestIosProtocol.priority) {
                    bestIosProtocol = iosSpec
                }
                continue
            }

            val androidSpec = androidProtocols[hint]
            if (androidSpec != null) {
                matchedAndroidLabels += androidSpec.label
                if (bestAndroidProtocol == null || androidSpec.priority > bestAndroidProtocol.priority) {
                    bestAndroidProtocol = androidSpec
                }
            }
        }

        if (bestIosProtocol != null) {
            val detail = if (matchedIosLabels.size > 1) {
                "Negotiated ${bestIosProtocol.label} (+${matchedIosLabels.size - 1} supporting)"
            } else {
                "Negotiated ${bestIosProtocol.label}"
            }
            signals += DetectionSignal(
                source = DetectionSignalSource.PROTOCOL_HANDSHAKE,
                detail = detail,
                platformVote = PlatformType.IOS,
                weight = PROTOCOL_WEIGHT,
            )
            iosScore += PROTOCOL_WEIGHT
        }

        if (bestAndroidProtocol != null) {
            val detail = if (matchedAndroidLabels.size > 1) {
                "Negotiated ${bestAndroidProtocol.label} (+${matchedAndroidLabels.size - 1} supporting)"
            } else {
                "Negotiated ${bestAndroidProtocol.label}"
            }
            signals += DetectionSignal(
                source = DetectionSignalSource.PROTOCOL_HANDSHAKE,
                detail = detail,
                platformVote = PlatformType.ANDROID,
                weight = PROTOCOL_WEIGHT,
            )
            androidScore += PROTOCOL_WEIGHT
        }

        val osText = "${device.osHint.orEmpty()} ${device.osVersion}".trim()
        if (iosOsPattern.containsMatchIn(osText)) {
            signals += DetectionSignal(
                source = DetectionSignalSource.OS_DESCRIPTOR,
                detail = "OS descriptor identifies iOS (${device.osVersion})",
                platformVote = PlatformType.IOS,
                weight = OS_DESCRIPTOR_WEIGHT,
            )
            iosScore += OS_DESCRIPTOR_WEIGHT
        }
        if (androidOsPattern.containsMatchIn(osText)) {
            signals += DetectionSignal(
                source = DetectionSignalSource.OS_DESCRIPTOR,
                detail = "OS descriptor identifies Android (${device.osVersion})",
                platformVote = PlatformType.ANDROID,
                weight = OS_DESCRIPTOR_WEIGHT,
            )
            androidScore += OS_DESCRIPTOR_WEIGHT
        }

        val conflictDetected = androidScore > 0.0 && iosScore > 0.0
        var platform = PlatformType.UNKNOWN
        var confidence = 0.0
        var matchedProtocol = GENERIC_PROTOCOL_LABEL

        if (conflictDetected) {
            platform = PlatformType.UNKNOWN
            confidence = 0.0
            matchedProtocol = "Conflicting platform signals ($GENERIC_PROTOCOL_LABEL)"
        } else if (androidScore > iosScore && bestAndroidProtocol != null) {
            val margin = round2(min(1.0, androidScore - iosScore))
            if (margin >= MIN_CLASSIFICATION_MARGIN) {
                platform = PlatformType.ANDROID
                confidence = margin
                matchedProtocol = bestAndroidProtocol.label
            }
        } else if (iosScore > androidScore && bestIosProtocol != null) {
            val margin = round2(min(1.0, iosScore - androidScore))
            if (margin >= MIN_CLASSIFICATION_MARGIN) {
                platform = PlatformType.IOS
                confidence = margin
                matchedProtocol = bestIosProtocol.label
            }
        }

        return PlatformDetectionResult(
            platform = platform,
            confidence = confidence,
            conflictDetected = conflictDetected,
            matchedProtocol = matchedProtocol,
            matchedSignals = signals,
            device = device,
            detectedAtIso = clock().toString(),
        )
    }

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
