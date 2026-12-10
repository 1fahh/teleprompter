package com.faah.recorder.data

import android.hardware.camera2.CameraMetadata
import com.faah.recorder.camera.LookId

/** Teleprompter box as fractions of the full screen. In landscape, [x] is measured from the camera's edge. */
data class BoxFrac(val x: Float, val y: Float, val w: Float, val h: Float)

enum class RecordOrientation(val label: String) { PORTRAIT("Em pé"), LANDSCAPE("Deitado") }

enum class RecordMode(val label: String) { VIDEO("Vídeo"), VOICE("Voz") }

data class PrompterSettings(
    val wpm: Int = 140,
    val fontSp: Int = 28,
    val boxOpacity: Float = 0.55f,
    val countdownSec: Int = 3,
    val scrollWithRecording: Boolean = true,
    val orientation: RecordOrientation = RecordOrientation.PORTRAIT,
    val portraitBox: BoxFrac? = null,
    val landscapeBox: BoxFrac? = null,
    val recordMode: RecordMode = RecordMode.VIDEO,
) {
    companion object {
        val WPM_RANGE = 60..300
        const val WPM_STEP = 5
        val FONT_RANGE = 16..64
        const val FONT_STEP = 2
        val COUNTDOWN_OPTIONS = listOf(0, 3, 5)
    }
}

enum class VideoResolution(val label: String, val baseMbps: Int) { HD("720p", 6), FHD("1080p", 12), UHD("4K", 35) }

enum class FrameRate(val fps: Int) { FPS_24(24), FPS_30(30), FPS_60(60) }

enum class BitrateLevel(val label: String, val multiplier: Float) { STANDARD("Padrão", 1f), HIGH("Alta", 1.6f), MAX("Máxima", 2.4f) }

enum class WhiteBalance(val label: String, val camera2Mode: Int) {
    AUTO("Auto", CameraMetadata.CONTROL_AWB_MODE_AUTO),
    DAYLIGHT("Sol", CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY("Nublado", CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    SHADE("Sombra", CameraMetadata.CONTROL_AWB_MODE_SHADE),
    INCANDESCENT("Lâmpada", CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT("Fluorescente", CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT),
}

/** Fixed ISO and shutter. Only offered when the front camera reports MANUAL_SENSOR. */
data class ManualExposure(val iso: Int, val shutterNs: Long)

data class CameraSettings(
    val look: LookId = LookId.NATURAL,
    val lookIntensity: Float = 1f,
    val resolution: VideoResolution = VideoResolution.FHD,
    val frameRate: FrameRate = FrameRate.FPS_30,
    val bitrate: BitrateLevel = BitrateLevel.HIGH,
    val stabilization: Boolean = false,
    val hdr: Boolean = false,
    val lowLightBoost: Boolean = false,
    val exposureIndex: Int = 0,
    val whiteBalance: WhiteBalance = WhiteBalance.AUTO,
    val awbLock: Boolean = false,
    val manual: ManualExposure? = null,
    val mirrorVideo: Boolean = false,
    val grid: Boolean = false,
    val screenLight: Float = 0f,
) {
    companion object {
        /** Shutter speeds offered in manual mode, as 1/x seconds. */
        val SHUTTER_DENOMINATORS = listOf(30, 48, 50, 60, 100, 120, 250, 500)
    }
}
