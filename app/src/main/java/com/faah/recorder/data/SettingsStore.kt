package com.faah.recorder.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Teleprompter and camera preferences, persisted in SharedPreferences ("settings") field by field,
 * so a value that fails to parse falls back to its default without losing the others.
 */
class SettingsStore(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val prompterState = MutableStateFlow(readPrompter(prefs))
    private val cameraState = MutableStateFlow(readCamera(prefs))
    private val lock = Any()

    val prompter: StateFlow<PrompterSettings> get() = prompterState
    val camera: StateFlow<CameraSettings> get() = cameraState

    // Publishing and persisting happen together, so two concurrent updates cannot leave prefs behind the flow.
    fun updatePrompter(transform: (PrompterSettings) -> PrompterSettings): Unit = synchronized(lock) {
        val next = transform(prompterState.value)
        prompterState.value = next
        prefs.edit { writePrompter(next) }
    }

    fun updateCamera(transform: (CameraSettings) -> CameraSettings): Unit = synchronized(lock) {
        val next = transform(cameraState.value)
        cameraState.value = next
        prefs.edit { writeCamera(next) }
    }

    private companion object {
        const val PREFS_NAME = "settings"
    }
}

private fun readPrompter(p: SharedPreferences): PrompterSettings {
    val d = PrompterSettings()
    return PrompterSettings(
        wpm = p.int("p_wpm", d.wpm).coerceIn(PrompterSettings.WPM_RANGE),
        fontSp = p.int("p_fontSp", d.fontSp).coerceIn(PrompterSettings.FONT_RANGE),
        boxOpacity = p.float("p_boxOpacity", d.boxOpacity).coerceIn(0f, 0.9f),
        countdownSec = p.int("p_countdownSec", d.countdownSec)
            .takeIf { it in PrompterSettings.COUNTDOWN_OPTIONS } ?: d.countdownSec,
        scrollWithRecording = p.bool("p_scrollWithRecording", d.scrollWithRecording),
        orientation = p.enumOf("p_orientation", d.orientation),
        portraitBox = p.box("p_portraitBox"),
        landscapeBox = p.box("p_landscapeBox"),
        recordMode = p.enumOf("p_recordMode", d.recordMode),
    )
}

private fun SharedPreferences.Editor.writePrompter(s: PrompterSettings) {
    putInt("p_wpm", s.wpm)
    putInt("p_fontSp", s.fontSp)
    putFloat("p_boxOpacity", s.boxOpacity)
    putInt("p_countdownSec", s.countdownSec)
    putBoolean("p_scrollWithRecording", s.scrollWithRecording)
    putString("p_orientation", s.orientation.name)
    putBox("p_portraitBox", s.portraitBox)
    putBox("p_landscapeBox", s.landscapeBox)
    putString("p_recordMode", s.recordMode.name)
}

private fun readCamera(p: SharedPreferences): CameraSettings {
    val d = CameraSettings()
    return CameraSettings(
        look = p.enumOf("c_look", d.look),
        lookIntensity = p.float("c_lookIntensity", d.lookIntensity).coerceIn(0f, 1f),
        resolution = p.enumOf("c_resolution", d.resolution),
        frameRate = p.enumOf("c_frameRate", d.frameRate),
        bitrate = p.enumOf("c_bitrate", d.bitrate),
        stabilization = p.bool("c_stabilization", d.stabilization),
        hdr = p.bool("c_hdr", d.hdr),
        lowLightBoost = p.bool("c_lowLightBoost", d.lowLightBoost),
        exposureIndex = p.int("c_exposureIndex", d.exposureIndex),
        whiteBalance = p.enumOf("c_whiteBalance", d.whiteBalance),
        awbLock = p.bool("c_awbLock", d.awbLock),
        manual = p.manual(),
        mirrorVideo = p.bool("c_mirrorVideo", d.mirrorVideo),
        grid = p.bool("c_grid", d.grid),
        screenLight = p.float("c_screenLight", d.screenLight).coerceIn(0f, 1f),
    )
}

private fun SharedPreferences.Editor.writeCamera(s: CameraSettings) {
    putString("c_look", s.look.name)
    putFloat("c_lookIntensity", s.lookIntensity)
    putString("c_resolution", s.resolution.name)
    putString("c_frameRate", s.frameRate.name)
    putString("c_bitrate", s.bitrate.name)
    putBoolean("c_stabilization", s.stabilization)
    putBoolean("c_hdr", s.hdr)
    putBoolean("c_lowLightBoost", s.lowLightBoost)
    putInt("c_exposureIndex", s.exposureIndex)
    putString("c_whiteBalance", s.whiteBalance.name)
    putBoolean("c_awbLock", s.awbLock)
    val manual = s.manual
    if (manual == null) {
        remove("c_manualIso")
        remove("c_manualShutterNs")
    } else {
        putInt("c_manualIso", manual.iso)
        putLong("c_manualShutterNs", manual.shutterNs)
    }
    putBoolean("c_mirrorVideo", s.mirrorVideo)
    putBoolean("c_grid", s.grid)
    putFloat("c_screenLight", s.screenLight)
}

// A key stored with the wrong type falls back to the default instead of throwing.
private fun SharedPreferences.int(key: String, default: Int): Int =
    try { getInt(key, default) } catch (e: ClassCastException) { default }

private fun SharedPreferences.float(key: String, default: Float): Float =
    (try { getFloat(key, default) } catch (e: ClassCastException) { default }).takeIf { it.isFinite() } ?: default

private fun SharedPreferences.bool(key: String, default: Boolean): Boolean =
    try { getBoolean(key, default) } catch (e: ClassCastException) { default }

private fun SharedPreferences.string(key: String): String? =
    try { getString(key, null) } catch (e: ClassCastException) { null }

private inline fun <reified E : Enum<E>> SharedPreferences.enumOf(key: String, default: E): E {
    val name = string(key) ?: return default
    return enumValues<E>().firstOrNull { it.name == name } ?: default
}

private fun SharedPreferences.box(key: String): BoxFrac? {
    val parts = string(key)?.split(',')?.map { it.toFloatOrNull() ?: return null } ?: return null
    if (parts.size != 4) return null
    val (x, y, w, h) = parts
    return BoxFrac(x, y, w, h).takeIf { x in 0f..1f && y in 0f..1f && w in 0f..1f && h in 0f..1f && w > 0f && h > 0f }
}

private fun SharedPreferences.Editor.putBox(key: String, box: BoxFrac?) {
    if (box == null) remove(key) else putString(key, listOf(box.x, box.y, box.w, box.h).joinToString(","))
}

private fun SharedPreferences.manual(): ManualExposure? {
    if (!contains("c_manualIso") || !contains("c_manualShutterNs")) return null
    val iso = try { getInt("c_manualIso", 0) } catch (e: ClassCastException) { 0 }
    val shutterNs = try { getLong("c_manualShutterNs", 0L) } catch (e: ClassCastException) { 0L }
    return ManualExposure(iso, shutterNs)
}
