package com.faah.recorder.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.util.Log
import android.util.Range
import android.view.Surface
import androidx.camera.camera2.interop.applyCamera2InteropAsync
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.MeteringPoint
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.faah.recorder.data.FrameRate
import com.faah.recorder.data.VideoResolution
import com.faah.recorder.data.WhiteBalance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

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
class CameraEngine(private val context: Context) : TakeRecorder {
    private val _state = MutableStateFlow<RecState>(RecState.Idle)
    private val _capabilities = MutableStateFlow<CameraCapabilities?>(null)
    private val _effectsAvailable = MutableStateFlow(true)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val processorLazy = lazy { LookProcessor() }
    private val processor by processorLazy
    private val previewResolution = ResolutionSelector.Builder()
        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
        .build()

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var bindRequest: BindRequest? = null
    private var boundWithEffect = false
    private var boundFps = FrameRate.FPS_30.fps
    private var rotation = Surface.ROTATION_0
    private var lastLive: LiveControls? = null
    private var activeTake: ActiveTake? = null
    private var audioLevel = 0f

    override val state: StateFlow<RecState> get() = _state.asStateFlow()
    val capabilities: StateFlow<CameraCapabilities?> get() = _capabilities.asStateFlow()
    val effectsAvailable: StateFlow<Boolean> get() = _effectsAvailable.asStateFlow()
    val messages: SharedFlow<String> get() = _messages.asSharedFlow()

    suspend fun loadCapabilities(): CameraCapabilities {
        val caps = try {
            readCapabilities(providerInstance().getCameraInfo(CameraSelector.DEFAULT_FRONT_CAMERA))
        } catch (e: Exception) {
            CameraCapabilities.MINIMAL
        }
        _capabilities.value = caps
        return caps
    }

    suspend fun bind(owner: LifecycleOwner, surfaceProvider: Preview.SurfaceProvider, config: BindConfig, rotation: Int): Unit {
        if (_state.value.isActive) return
        val provider = providerInstance()
        this.rotation = rotation
        bindRequest = BindRequest(owner, surfaceProvider, config)
        if (config.effectEnabled && _effectsAvailable.value) {
            if (bindUseCases(provider, withEffect = true)) return
            _effectsAvailable.value = false
        }
        if (!bindUseCases(provider, withEffect = false)) _messages.tryEmit(OPEN_FAILED)
    }

    /** Turns the camera off, so the privacy dot goes out. A later [bind] brings it back. Ignored during a take. */
    fun unbind(): Unit {
        if (activeTake != null) return
        cameraProvider?.unbindAll()
        camera = null
        preview = null
        videoCapture = null
        boundWithEffect = false
    }

    fun applyLive(live: LiveControls): Unit {
        lastLive = live
        val cam = camera ?: return
        processor.setLook(live.look)
        val info = cam.cameraInfo
        val control = cam.cameraControl
        if (live.manual == null && info.exposureState.isExposureCompensationSupported) {
            control.setExposureCompensationIndex(live.exposureIndex)
        }
        control.applyCamera2InteropAsync {
            clearAllCaptureRequestOptions()
            setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, live.whiteBalance.camera2Mode)
            setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, live.awbLock)
            live.manual?.let { manual ->
                setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, manual.iso)
                setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, manual.shutterNs)
                setCaptureRequestOption(CaptureRequest.SENSOR_FRAME_DURATION, 1_000_000_000L / boundFps)
            }
        }
        if (info.isLowLightBoostSupported) control.enableLowLightBoostAsync(live.lowLightBoost)
    }

    fun setRotation(rotation: Int): Unit {
        this.rotation = rotation
        preview?.targetRotation = rotation
        if (!_state.value.isActive) videoCapture?.targetRotation = rotation
    }

    fun focusAt(point: MeteringPoint, lock: Boolean): Unit {
        val control = camera?.cameraControl ?: return
        control.cancelFocusAndMetering()
        val builder = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
        if (lock) builder.disableAutoCancel() else builder.setAutoCancelDuration(3, TimeUnit.SECONDS)
        control.startFocusAndMetering(builder.build())
    }

    override fun startRecording(file: File, countdownSec: Int, withAudio: Boolean, onResult: (RecResult) -> Unit): Unit {
        if (activeTake != null || videoCapture == null) {
            onResult(RecResult.Failed(NOT_READY))
            return
        }
        val take = ActiveTake(file, onResult)
        activeTake = take
        take.countdown = scope.launch {
            for (n in countdownSec downTo 1) {
                _state.value = RecState.Countdown(n)
                delay(1_000)
            }
            beginCapture(take, withAudio)
        }
    }

    override fun togglePause(): Unit {
        val recording = activeTake?.recording ?: return
        when (_state.value) {
            is RecState.Recording -> recording.pause()
            is RecState.Paused -> recording.resume()
            else -> Unit
        }
    }

    override fun stop(): Unit {
        val take = activeTake ?: return
        when {
            _state.value == RecState.Finalizing -> Unit
            take.recording != null -> stopRecording(discardTake = false)
            else -> discard()
        }
    }

    override fun discard(): Unit {
        val take = activeTake ?: return
        if (_state.value == RecState.Finalizing) return
        // The recording exists from beginCapture on, even before CameraX reports Start, so it decides how to stop.
        if (take.recording != null) {
            stopRecording(discardTake = true)
        } else {
            take.countdown?.cancel()
            complete(RecResult.Discarded)
        }
    }

    override fun close(): Unit {
        discard()
        scope.cancel()
        cameraProvider?.unbindAll()
        cameraProvider = null
        camera = null
        preview = null
        videoCapture = null
        if (processorLazy.isInitialized()) processor.close()
    }

    private suspend fun providerInstance(): ProcessCameraProvider =
        cameraProvider ?: ProcessCameraProvider.awaitInstance(context).also { cameraProvider = it }

    private fun bindUseCases(provider: ProcessCameraProvider, withEffect: Boolean): Boolean {
        val request = bindRequest ?: return false
        val config = request.config
        val quality = config.resolution.toQuality()
        val frameRate = config.frameRate.fps
        val fpsRange = Range(frameRate, frameRate)
        val mirror = if (config.mirrorVideo) MirrorMode.MIRROR_MODE_ON_FRONT_ONLY else MirrorMode.MIRROR_MODE_OFF
        provider.unbindAll()
        camera = null
        preview = null
        videoCapture = null
        boundWithEffect = false
        // CameraX reports an unsupported binding as an exception, and that exception is the fallback signal.
        val bound = try {
            val newPreview = Preview.Builder()
                .setResolutionSelector(previewResolution)
                .setTargetFrameRate(fpsRange)
                .setTargetRotation(rotation)
                .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
                .apply { if (config.hdr) setDynamicRange(DynamicRange.HLG_10_BIT) }
                .build()
                .also { it.setSurfaceProvider(request.surfaceProvider) }
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(quality)))
                .setTargetVideoEncodingBitRate(config.bitrateBps)
                .build()
            val newCapture = VideoCapture.Builder(recorder)
                .setMirrorMode(mirror)
                .setTargetFrameRate(fpsRange)
                .setVideoStabilizationEnabled(config.stabilization)
                .setTargetRotation(rotation)
                .apply { if (config.hdr) setDynamicRange(DynamicRange.HLG_10_BIT) }
                .build()
            val group = UseCaseGroup.Builder()
                .addUseCase(newPreview)
                .addUseCase(newCapture)
                .apply { if (withEffect) addEffect(LookEffect(processor) { onEffectError() }) }
                .build()
            camera = provider.bindToLifecycle(request.owner, CameraSelector.DEFAULT_FRONT_CAMERA, group)
            preview = newPreview
            videoCapture = newCapture
            boundWithEffect = withEffect
            boundFps = frameRate
            true
        } catch (e: Exception) {
            false
        }
        if (bound) lastLive?.let { applyLive(it) }
        return bound
    }

    private fun onEffectError() {
        scope.launch {
            if (!_effectsAvailable.value) return@launch
            _effectsAvailable.value = false
            _messages.tryEmit(EFFECT_LOST)
            rebindIfEffectDropped()
        }
    }

    // Rebinding during a take would stop it, so a dropped effect is removed once the take ends.
    private fun rebindIfEffectDropped() {
        val provider = cameraProvider ?: return
        if (boundWithEffect && !_effectsAvailable.value && !_state.value.isActive) {
            if (!bindUseCases(provider, withEffect = false)) _messages.tryEmit(OPEN_FAILED)
        }
    }

    private fun readCapabilities(info: CameraInfo): CameraCapabilities {
        val video = Recorder.getVideoCapabilities(info)
        val qualities = video.getSupportedQualities(DynamicRange.SDR)
        val resolutions = VideoResolution.entries
            .filter { it.toQuality() in qualities }
            .ifEmpty { listOf(VideoResolution.FHD) }
        val upperBounds = info.supportedFrameRateRanges.map { it.upper }.toSet()
        val frameRates = FrameRate.entries
            .filter { it.fps in upperBounds }
            .ifEmpty { listOf(FrameRate.FPS_30) }
        val exposure = info.exposureState
        val exposureSupported = exposure.isExposureCompensationSupported
        val characteristics = info.cameraCharacteristics
        val awbModes = characteristics.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)?.toSet().orEmpty()
        val hardwareCapabilities = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toSet().orEmpty()
        val manualSensor = CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in hardwareCapabilities
        return CameraCapabilities(
            resolutions = resolutions,
            frameRates = frameRates,
            stabilization = video.isStabilizationSupported,
            hdr = DynamicRange.HLG_10_BIT in video.supportedDynamicRanges,
            lowLightBoost = info.isLowLightBoostSupported,
            exposureRange = if (exposureSupported) exposure.exposureCompensationRange.let { it.lower..it.upper } else 0..0,
            exposureStepEv = if (exposureSupported) exposure.exposureCompensationStep.toFloat() else 0f,
            whiteBalances = WhiteBalance.entries.filter { it.camera2Mode in awbModes },
            isoRange = if (manualSensor) {
                characteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)?.let { it.lower..it.upper }
            } else {
                null
            },
            shutterRangeNs = if (manualSensor) {
                characteristics.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)?.let { it.lower..it.upper }
            } else {
                null
            },
        )
    }

    @SuppressLint("MissingPermission")
    private fun beginCapture(take: ActiveTake, withAudio: Boolean) {
        val capture = videoCapture
        if (capture == null) {
            complete(RecResult.Failed(NOT_READY))
            return
        }
        try {
            var pending = capture.output.prepareRecording(context, FileOutputOptions.Builder(take.file).build())
            if (withAudio && hasMicPermission()) pending = pending.withAudioEnabled()
            take.recording = pending.start(ContextCompat.getMainExecutor(context)) { onRecordEvent(take, it) }
        } catch (e: Exception) {
            complete(RecResult.Failed(START_FAILED))
        }
    }

    private fun onRecordEvent(take: ActiveTake, event: VideoRecordEvent) {
        if (take !== activeTake) {
            if (event is VideoRecordEvent.Finalize) take.file.delete()
            return
        }
        val elapsedMs = event.recordingStats.recordedDurationNanos / 1_000_000
        when (event) {
            is VideoRecordEvent.Start -> if (_state.value != RecState.Finalizing) _state.value = RecState.Recording(0, 0f)
            is VideoRecordEvent.Status -> {
                val audio = event.recordingStats.audioStats
                audioLevel = if (audio.hasAudio()) sqrt(audio.audioAmplitude.coerceIn(0.0, 1.0)).toFloat() else 0f
                when (_state.value) {
                    is RecState.Recording -> _state.value = RecState.Recording(elapsedMs, audioLevel)
                    is RecState.Paused -> _state.value = RecState.Paused(elapsedMs)
                    else -> Unit
                }
            }
            is VideoRecordEvent.Pause -> if (_state.value is RecState.Recording) _state.value = RecState.Paused(elapsedMs)
            is VideoRecordEvent.Resume -> if (_state.value is RecState.Paused) _state.value = RecState.Recording(elapsedMs, audioLevel)
            is VideoRecordEvent.Finalize -> onFinalize(take, event, elapsedMs)
            else -> Unit
        }
    }

    private fun onFinalize(take: ActiveTake, event: VideoRecordEvent.Finalize, durationMs: Long) {
        val keep = !take.discard && event.error in SAVABLE_ERRORS && take.file.length() > 0
        if (!keep) take.file.delete()
        if (!keep && !take.discard) Log.w(TAG, "Take finalized with error ${event.error}")
        complete(
            when {
                take.discard -> RecResult.Discarded
                keep -> RecResult.Saved(take.file, durationMs)
                event.error == VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA -> RecResult.Failed(TOO_SHORT_MESSAGE)
                else -> RecResult.Failed(FINALIZE_FAILED)
            },
        )
    }

    private fun stopRecording(discardTake: Boolean) {
        val take = activeTake ?: return
        take.discard = discardTake
        _state.value = RecState.Finalizing
        take.recording?.stop()
    }

    // The take stays set from countdown through the Start event, which refuses a second start in that gap.
    private fun complete(result: RecResult) {
        val take = activeTake ?: return
        activeTake = null
        _state.value = RecState.Idle
        // A rotation change that arrived mid-take was held back, so the next take starts from the latest one.
        videoCapture?.targetRotation = rotation
        rebindIfEffectDropped()
        take.onResult(result)
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
}

private const val NOT_READY = "A câmera ainda não está pronta"
private const val OPEN_FAILED = "Não foi possível abrir a câmera frontal"
private const val EFFECT_LOST = "Os filtros pararam de funcionar e foram desligados"
private const val START_FAILED = "Não foi possível iniciar a gravação"
private const val FINALIZE_FAILED = "Não foi possível gravar o vídeo"
private const val TAG = "FaahCamera"

private val SAVABLE_ERRORS = setOf(
    VideoRecordEvent.Finalize.ERROR_NONE,
    VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED,
    VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE,
    VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE,
    VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED,
)

private fun VideoResolution.toQuality(): Quality = when (this) {
    VideoResolution.HD -> Quality.HD
    VideoResolution.FHD -> Quality.FHD
    VideoResolution.UHD -> Quality.UHD
}

private class BindRequest(
    val owner: LifecycleOwner,
    val surfaceProvider: Preview.SurfaceProvider,
    val config: BindConfig,
)

private class ActiveTake(val file: File, val onResult: (RecResult) -> Unit) {
    var recording: Recording? = null
    var countdown: Job? = null
    var discard = false
}
