package com.faah.recorder.camera

import androidx.camera.core.CameraEffect
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import java.util.concurrent.Executor

/**
 * OpenGL ES SurfaceProcessor that renders the camera's OES texture into every output surface
 * with the current [Look] applied in a fragment shader (see Looks.kt for each parameter's meaning).
 * All GL work happens on one dedicated thread, exposed as [glExecutor]. [setLook] is safe from any thread.
 */
class LookProcessor : SurfaceProcessor, AutoCloseable {
    val glExecutor: Executor get() = TODO()

    fun setLook(look: Look): Unit = TODO()

    override fun onInputSurface(request: SurfaceRequest): Unit = TODO()

    override fun onOutputSurface(surfaceOutput: SurfaceOutput): Unit = TODO()

    override fun close(): Unit = TODO()
}

/** Applies [processor] to both the preview and the recorded video. */
class LookEffect(
    processor: LookProcessor,
    onError: (Throwable) -> Unit,
) : CameraEffect(PREVIEW or VIDEO_CAPTURE, processor.glExecutor, processor, { onError(it) })
