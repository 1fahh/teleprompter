package com.faah.recorder.camera

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.sqrt

/**
 * Voice-only takes: the microphone into an AAC .m4a file, with no camera. It keeps the [CameraEngine]
 * contract: one active take, a countdown, pause, and one [RecResult] per take.
 *
 * Idle -> Countdown(n) -> Recording <-> Paused -> Finalizing -> Idle. X during the countdown goes back to
 * Idle without creating a file, because the recorder is only created when the countdown ends.
 */
class AudioEngine(private val context: Context) : TakeRecorder {
    private val _state = MutableStateFlow<RecState>(RecState.Idle)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeTake: AudioTake? = null

    override val state: StateFlow<RecState> get() = _state.asStateFlow()

    /** Voice mode always records sound, so [withAudio] does not change anything here. */
    override fun startRecording(file: File, countdownSec: Int, withAudio: Boolean, onResult: (RecResult) -> Unit) {
        if (activeTake != null) {
            onResult(RecResult.Failed(BUSY))
            return
        }
        val take = AudioTake(file, onResult)
        activeTake = take
        take.countdown = scope.launch {
            for (n in countdownSec downTo 1) {
                _state.value = RecState.Countdown(n)
                delay(1_000)
            }
            beginCapture(take)
        }
    }

    override fun togglePause() {
        val take = activeTake ?: return
        val recorder = take.recorder ?: return
        when (_state.value) {
            is RecState.Recording -> {
                recorder.pause()
                take.endSegment()
                take.ticker?.cancel()
                _state.value = RecState.Paused(take.elapsedMs())
            }
            is RecState.Paused -> {
                recorder.resume()
                take.startSegment()
                _state.value = RecState.Recording(take.elapsedMs(), 0f)
                startTicker(take)
            }
            else -> Unit
        }
    }

    override fun stop() {
        val take = activeTake ?: return
        if (take.recorder != null) finish(take, discard = false) else discard()
    }

    override fun discard() {
        val take = activeTake ?: return
        if (_state.value == RecState.Finalizing) return
        if (take.recorder != null) {
            finish(take, discard = true)
        } else {
            take.countdown?.cancel()
            complete(RecResult.Discarded)
        }
    }

    override fun close() {
        discard()
        scope.cancel()
    }

    private fun beginCapture(take: AudioTake) {
        val recorder = try {
            startRecorder(take)
        } catch (e: Exception) {
            // A busy microphone, a missing permission or a file the encoder refuses all end here.
            take.file.delete()
            complete(RecResult.Failed(START_FAILED))
            return
        }
        take.recorder = recorder
        take.startSegment()
        _state.value = RecState.Recording(0, 0f)
        startTicker(take)
    }

    private fun startRecorder(take: AudioTake): MediaRecorder {
        val recorder = newMediaRecorder(context)
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(SAMPLE_RATE_HZ)
            recorder.setAudioChannels(CHANNELS)
            recorder.setAudioEncodingBitRate(BIT_RATE_BPS)
            recorder.setOutputFile(take.file)
            recorder.setOnErrorListener { _, _, _ -> onRecorderError(take) }
            recorder.prepare()
            recorder.start()
            return recorder
        } catch (e: Exception) {
            recorder.release()
            throw e
        }
    }

    private fun startTicker(take: AudioTake) {
        take.ticker = scope.launch {
            while (true) {
                delay(TICK_MS)
                _state.value = RecState.Recording(take.elapsedMs(), take.recorder?.level() ?: 0f)
            }
        }
    }

    // MediaRecorder.stop() throws when nothing was written, which is how a take that is too short shows up.
    private fun finish(take: AudioTake, discard: Boolean) {
        _state.value = RecState.Finalizing
        val durationMs = take.elapsedMs()
        val recorder = take.recorder
        take.recorder = null
        val stopped = try {
            recorder?.stop()
            true
        } catch (e: RuntimeException) {
            false
        }
        recorder?.release()
        when {
            discard -> {
                take.file.delete()
                complete(RecResult.Discarded)
            }
            stopped && take.file.length() > 0 -> complete(RecResult.Saved(take.file, durationMs))
            else -> {
                take.file.delete()
                complete(RecResult.Failed(TOO_SHORT_MESSAGE))
            }
        }
    }

    private fun onRecorderError(take: AudioTake) {
        if (take !== activeTake) return
        take.recorder?.release()
        take.recorder = null
        take.file.delete()
        complete(RecResult.Failed(RECORD_FAILED))
    }

    // Clears the active take before calling back, so the callback can start the next take at once.
    private fun complete(result: RecResult) {
        val take = activeTake ?: return
        activeTake = null
        take.ticker?.cancel()
        _state.value = RecState.Idle
        take.onResult(result)
    }
}

@Suppress("DEPRECATION") // The no-argument constructor only runs below API 31, where the Context one does not exist.
private fun newMediaRecorder(context: Context): MediaRecorder =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()

// maxAmplitude runs 0..32767. The square root lifts quiet speech so the visual moves before the voice gets loud.
private fun MediaRecorder.level(): Float = sqrt((maxAmplitude / MAX_AMPLITUDE).coerceIn(0f, 1f))

private const val BUSY = "Já existe uma gravação em andamento"
private const val START_FAILED = "Não foi possível iniciar a gravação"
private const val RECORD_FAILED = "Não foi possível gravar o áudio"
private const val TICK_MS = 100L
private const val SAMPLE_RATE_HZ = 48_000
private const val CHANNELS = 1
private const val BIT_RATE_BPS = 128_000
private const val MAX_AMPLITUDE = 32_767f

private class AudioTake(val file: File, val onResult: (RecResult) -> Unit) {
    var recorder: MediaRecorder? = null
    var countdown: Job? = null
    var ticker: Job? = null

    // Time is banked when a segment ends, so paused stretches never count.
    private var bankedMs = 0L
    private var segmentStartMs: Long? = null

    fun elapsedMs(): Long = bankedMs + (segmentStartMs?.let { SystemClock.elapsedRealtime() - it } ?: 0L)

    fun startSegment() {
        segmentStartMs = SystemClock.elapsedRealtime()
    }

    fun endSegment() {
        bankedMs = elapsedMs()
        segmentStartMs = null
    }
}
