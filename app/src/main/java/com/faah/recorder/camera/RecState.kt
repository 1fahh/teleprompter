package com.faah.recorder.camera

import java.io.File

/** The single recording state machine for the record screen. Owned by [CameraEngine]. */
sealed interface RecState {
    data object Idle : RecState
    data class Countdown(val remaining: Int) : RecState
    /** [audioLevel] is 0..1, for the mic meter. */
    data class Recording(val elapsedMs: Long, val audioLevel: Float) : RecState
    data class Paused(val elapsedMs: Long) : RecState
    data object Finalizing : RecState
}

val RecState.isActive: Boolean get() = this is RecState.Recording || this is RecState.Paused

sealed interface RecResult {
    data class Saved(val file: File, val durationMs: Long) : RecResult
    data object Discarded : RecResult
    data class Failed(val message: String) : RecResult
}
