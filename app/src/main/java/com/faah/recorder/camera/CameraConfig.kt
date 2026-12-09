package com.faah.recorder.camera

import com.faah.recorder.data.CameraSettings
import com.faah.recorder.data.FrameRate
import com.faah.recorder.data.ManualExposure
import com.faah.recorder.data.VideoResolution
import com.faah.recorder.data.WhiteBalance

/** What the front camera can do, read once from CameraX and Camera2 before binding. */
data class CameraCapabilities(
    val resolutions: List<VideoResolution>,
    val frameRates: List<FrameRate>,
    val stabilization: Boolean,
    val hdr: Boolean,
    val lowLightBoost: Boolean,
    val exposureRange: IntRange,
    val exposureStepEv: Float,
    val whiteBalances: List<WhiteBalance>,
    val isoRange: IntRange?,
    val shutterRangeNs: LongRange?,
) {
    val manualExposure: Boolean get() = isoRange != null && shutterRangeNs != null

    companion object {
        val MINIMAL = CameraCapabilities(
            resolutions = listOf(VideoResolution.FHD),
            frameRates = listOf(FrameRate.FPS_30),
            stabilization = false,
            hdr = false,
            lowLightBoost = false,
            exposureRange = 0..0,
            exposureStepEv = 0f,
            whiteBalances = listOf(WhiteBalance.AUTO),
            isoRange = null,
            shutterRangeNs = null,
        )
    }
}

/** Settings that need the camera to be rebound. Never changed while recording. */
data class BindConfig(
    val resolution: VideoResolution,
    val frameRate: FrameRate,
    val bitrateBps: Int,
    val stabilization: Boolean,
    val hdr: Boolean,
    val mirrorVideo: Boolean,
    val effectEnabled: Boolean,
)

/** Settings applied to a running camera without rebinding, also while recording. */
data class LiveControls(
    val exposureIndex: Int,
    val whiteBalance: WhiteBalance,
    val awbLock: Boolean,
    val manual: ManualExposure?,
    val lowLightBoost: Boolean,
    val look: Look,
)

data class ResolvedCamera(val bind: BindConfig, val live: LiveControls)

/**
 * The one place that decides what is actually applied. Unsupported choices fall back silently,
 * and conflicting choices resolve here: HDR turns the GPU looks off (the look pipeline is 8-bit),
 * manual exposure turns exposure compensation and low-light boost off.
 */
fun CameraSettings.resolve(caps: CameraCapabilities): ResolvedCamera {
    val resolution = when {
        resolution in caps.resolutions -> resolution
        else -> caps.resolutions.filter { it.ordinal <= resolution.ordinal }.maxByOrNull { it.ordinal }
            ?: caps.resolutions.firstOrNull() ?: VideoResolution.FHD
    }
    val frameRate = when {
        frameRate in caps.frameRates -> frameRate
        FrameRate.FPS_30 in caps.frameRates -> FrameRate.FPS_30
        else -> caps.frameRates.firstOrNull() ?: FrameRate.FPS_30
    }
    val hdr = hdr && caps.hdr
    val bitrateBps = (resolution.baseMbps * 1_000_000f * (frameRate.fps / 30f) * bitrate.multiplier).toInt()
    val manual = manual?.takeIf { caps.manualExposure }?.let { m ->
        ManualExposure(
            iso = m.iso.coerceIn(caps.isoRange!!),
            shutterNs = m.shutterNs.coerceIn(caps.shutterRangeNs!!),
        )
    }
    return ResolvedCamera(
        bind = BindConfig(
            resolution = resolution,
            frameRate = frameRate,
            bitrateBps = bitrateBps,
            stabilization = stabilization && caps.stabilization,
            hdr = hdr,
            mirrorVideo = mirrorVideo,
            effectEnabled = !hdr,
        ),
        live = LiveControls(
            exposureIndex = if (manual != null) 0 else exposureIndex.coerceIn(caps.exposureRange),
            whiteBalance = whiteBalance.takeIf { it in caps.whiteBalances } ?: WhiteBalance.AUTO,
            awbLock = awbLock,
            manual = manual,
            lowLightBoost = lowLightBoost && caps.lowLightBoost && manual == null,
            look = if (hdr) Looks[LookId.NATURAL] else Looks[look].atIntensity(lookIntensity),
        ),
    )
}
