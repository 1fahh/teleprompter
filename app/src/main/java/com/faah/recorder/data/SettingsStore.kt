package com.faah.recorder.data

import android.content.Context
import kotlinx.coroutines.flow.StateFlow

/**
 * Teleprompter and camera preferences, persisted in SharedPreferences ("settings") field by field,
 * so a value that fails to parse falls back to its default without losing the others.
 */
class SettingsStore(private val context: Context) {
    val prompter: StateFlow<PrompterSettings> get() = TODO()
    val camera: StateFlow<CameraSettings> get() = TODO()

    fun updatePrompter(transform: (PrompterSettings) -> PrompterSettings): Unit = TODO()

    fun updateCamera(transform: (CameraSettings) -> CameraSettings): Unit = TODO()
}
