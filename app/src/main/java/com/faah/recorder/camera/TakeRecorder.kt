package com.faah.recorder.camera

import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * One take at a time, from countdown to a single [RecResult]. The record screen drives [CameraEngine]
 * (video) or [AudioEngine] (voice only) through this interface.
 */
interface TakeRecorder : AutoCloseable {
    val state: StateFlow<RecState>
    fun startRecording(file: File, countdownSec: Int, withAudio: Boolean, onResult: (RecResult) -> Unit)
    fun togglePause()
    fun stop()
    fun discard()
}

/** Both engines report a take that ended before it had any content. */
internal const val TOO_SHORT_MESSAGE = "Gravação curta demais. Tente de novo."
