package com.faah.recorder.camera

import android.content.Context
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Front camera + video recording for the record screen. Create one per screen and [close] it on dispose.
 *
 * Contract:
 * - [loadCapabilities] reads the front camera's capabilities without binding and publishes them on [capabilities].
 * - [bind] (re)binds Preview + VideoCapture (and the [LookEffect] when [BindConfig.effectEnabled]) to [owner].
 *   If binding with the effect throws, it rebinds without it and publishes false on [effectsAvailable].
 *   Calling [bind] while [state] is active is ignored.
 * - [applyLive] applies exposure, white balance, manual ISO/shutter, low-light boost and the look, at any time.
 * - [startRecording] runs the countdown (state Countdown(n) once per second), then records into [file].
 *   Status events update Recording.elapsedMs and Recording.audioLevel (0..1). [onResult] is called exactly once.
 * - [togglePause] switches Recording and Paused. [stop] finalizes and keeps the file (Saved).
 *   [discard] cancels a countdown or stops and deletes the file (Discarded). Both are no-ops when Idle.
 * - User-facing problems (pt-BR) are emitted on [messages].
 */
class CameraEngine(private val context: Context) : AutoCloseable {
    val state: StateFlow<RecState> get() = TODO()
    val capabilities: StateFlow<CameraCapabilities?> get() = TODO()
    val effectsAvailable: StateFlow<Boolean> get() = TODO()
    val messages: SharedFlow<String> get() = TODO()

    suspend fun loadCapabilities(): CameraCapabilities = TODO()

    suspend fun bind(owner: LifecycleOwner, surfaceProvider: Preview.SurfaceProvider, config: BindConfig, rotation: Int): Unit = TODO()

    fun applyLive(live: LiveControls): Unit = TODO()

    fun setRotation(rotation: Int): Unit = TODO()

    fun focusAt(point: MeteringPoint, lock: Boolean): Unit = TODO()

    fun startRecording(file: File, countdownSec: Int, withAudio: Boolean, onResult: (RecResult) -> Unit): Unit = TODO()

    fun togglePause(): Unit = TODO()

    fun stop(): Unit = TODO()

    fun discard(): Unit = TODO()

    override fun close(): Unit = TODO()
}
