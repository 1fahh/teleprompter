package com.faah.recorder.camera

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.ProcessingException
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor

private const val TAG = "FaahLook"

/**
 * OpenGL ES SurfaceProcessor that renders the camera's OES texture into every output surface
 * with the current [Look] applied in a fragment shader (see Looks.kt for each parameter's meaning).
 * All GL work happens on one dedicated thread, exposed as [glExecutor]. [setLook] is safe from any thread.
 */
class LookProcessor : SurfaceProcessor, AutoCloseable {
    private val thread = HandlerThread("FaahLookGL").apply { start() }
    private val handler = Handler(thread.looper)
    val glExecutor: Executor = Executor { handler.post(it) }

    @Volatile private var look: Look = Looks[LookId.NATURAL]

    // Everything below is confined to the GL thread.
    private var pipeline: GlPipeline? = null
    private var input: InputSurface? = null
    private val targets = ArrayList<OutputTarget>()
    private val stMatrix = FloatArray(16)
    private val texMatrix = FloatArray(16)

    fun setLook(look: Look): Unit {
        this.look = look
    }

    override fun onInputSurface(request: SurfaceRequest): Unit {
        val gl = try {
            ensurePipeline()
        } catch (e: ProcessingException) {
            request.willNotProvideSurface()
            throw e
        }
        input?.release()
        val texture = gl.renderer.newInputTexture()
        val surfaceTexture = SurfaceTexture(texture)
        surfaceTexture.setDefaultBufferSize(request.resolution.width, request.resolution.height)
        surfaceTexture.setOnFrameAvailableListener({ drawFrame() }, handler)
        val surface = Surface(surfaceTexture)
        val current = InputSurface(texture, surfaceTexture, surface)
        input = current
        request.provideSurface(surface, glExecutor) {
            current.release()
            if (input === current) input = null
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput): Unit {
        val gl = ensurePipeline()
        val surface = surfaceOutput.getSurface(glExecutor) { event ->
            if (event.eventCode == SurfaceOutput.Event.EVENT_REQUEST_CLOSE) closeTarget(gl, surfaceOutput)
        }
        val eglSurface = try {
            gl.egl.windowSurface(surface)
        } catch (e: Exception) {
            surfaceOutput.close()
            throw glFailure(e)
        }
        targets += OutputTarget(surfaceOutput, eglSurface, surfaceOutput.size)
    }

    override fun close(): Unit {
        handler.post {
            pipeline?.let { gl -> guard("release GL") { teardown(gl) } }
            pipeline = null
            thread.quitSafely()
        }
    }

    private fun ensurePipeline(): GlPipeline {
        pipeline?.let { return it }
        val egl = try {
            EglCore.create()
        } catch (e: Exception) {
            throw glFailure(e)
        }
        val renderer = try {
            LookRenderer()
        } catch (e: Exception) {
            egl.release()
            throw glFailure(e)
        }
        return GlPipeline(egl, renderer).also { pipeline = it }
    }

    private fun closeTarget(gl: GlPipeline, output: SurfaceOutput) {
        val target = targets.find { it.output === output } ?: return
        targets.remove(target)
        guard("destroy output surface") {
            gl.egl.makeCurrent(gl.egl.pbuffer)
            gl.egl.destroySurface(target.eglSurface)
        }
        output.close()
    }

    private fun drawFrame() {
        val gl = pipeline ?: return
        val source = input ?: return
        try {
            gl.egl.makeCurrent(gl.egl.pbuffer)
            source.surfaceTexture.updateTexImage()
        } catch (e: Exception) {
            Log.e(TAG, "updateTexImage failed", e)
            return
        }
        source.surfaceTexture.getTransformMatrix(stMatrix)
        val look = this.look
        for (target in targets) guard("draw frame") {
            target.output.updateTransformMatrix(texMatrix, stMatrix)
            gl.egl.makeCurrent(target.eglSurface)
            gl.renderer.draw(look, source.texture, texMatrix, target.size)
            gl.egl.setPresentationTime(target.eglSurface, source.surfaceTexture.timestamp)
            gl.egl.swap(target.eglSurface)
        }
    }

    private fun teardown(gl: GlPipeline) {
        gl.egl.makeCurrent(gl.egl.pbuffer)
        for (target in targets) {
            gl.egl.destroySurface(target.eglSurface)
            target.output.close()
        }
        targets.clear()
        input?.release()
        input = null
        gl.renderer.release()
        gl.egl.release()
    }
}

/** Applies [processor] to both the preview and the recorded video. */
class LookEffect(
    processor: LookProcessor,
    onError: (Throwable) -> Unit,
) : CameraEffect(PREVIEW or VIDEO_CAPTURE, processor.glExecutor, processor, { onError(it) })

private class GlPipeline(val egl: EglCore, val renderer: LookRenderer)

private class InputSurface(val texture: Int, val surfaceTexture: SurfaceTexture, private val surface: Surface) {
    private var released = false

    fun release() {
        if (released) return
        released = true
        surface.release()
        surfaceTexture.release()
        GLES20.glDeleteTextures(1, intArrayOf(texture), 0)
    }
}

private class OutputTarget(val output: SurfaceOutput, val eglSurface: EGLSurface, val size: Size)

private class EglCore private constructor(
    private val display: EGLDisplay,
    private val config: EGLConfig,
    private val context: EGLContext,
    val pbuffer: EGLSurface,
) {
    fun makeCurrent(surface: EGLSurface) {
        check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent: ${EGL14.eglGetError()}" }
    }

    fun windowSurface(surface: Surface): EGLSurface {
        val eglSurface = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        check(eglSurface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface: ${EGL14.eglGetError()}" }
        return eglSurface
    }

    fun destroySurface(surface: EGLSurface) {
        EGL14.eglDestroySurface(display, surface)
    }

    fun swap(surface: EGLSurface) {
        check(EGL14.eglSwapBuffers(display, surface)) { "eglSwapBuffers: ${EGL14.eglGetError()}" }
    }

    fun setPresentationTime(surface: EGLSurface, nanos: Long) {
        EGLExt.eglPresentationTimeANDROID(display, surface, nanos)
    }

    fun release() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, pbuffer)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
        EGL14.eglTerminate(display)
    }

    companion object {
        fun create(): EglCore {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(display != EGL14.EGL_NO_DISPLAY) { "eglGetDisplay: ${EGL14.eglGetError()}" }
            check(EGL14.eglInitialize(display, IntArray(1), 0, IntArray(1), 0)) { "eglInitialize: ${EGL14.eglGetError()}" }
            try {
                val config = chooseConfig(display)
                val context = EGL14.eglCreateContext(
                    display, config, EGL14.EGL_NO_CONTEXT,
                    intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
                )
                check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext: ${EGL14.eglGetError()}" }
                val pbuffer = EGL14.eglCreatePbufferSurface(
                    display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
                )
                check(pbuffer != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface: ${EGL14.eglGetError()}" }
                return EglCore(display, config, context, pbuffer).also { it.makeCurrent(pbuffer) }
            } catch (e: Throwable) {
                EGL14.eglTerminate(display)
                throw e
            }
        }

        private fun chooseConfig(display: EGLDisplay): EGLConfig {
            // The video encoder consumes one of the outputs, so the config must be recordable.
            val attributes = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
                EGLExt.EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            check(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0) {
                "eglChooseConfig: ${EGL14.eglGetError()}"
            }
            return checkNotNull(configs[0])
        }
    }
}

private class LookRenderer {
    private val program = linkProgram()
    private val aPosition = GLES20.glGetAttribLocation(program, "aPosition")
    private val aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
    private val uTexMatrix = GLES20.glGetUniformLocation(program, "uTexMatrix")
    private val uExposure = GLES20.glGetUniformLocation(program, "uExposure")
    private val uContrast = GLES20.glGetUniformLocation(program, "uContrast")
    private val uSaturation = GLES20.glGetUniformLocation(program, "uSaturation")
    private val uTemperature = GLES20.glGetUniformLocation(program, "uTemperature")
    private val uTint = GLES20.glGetUniformLocation(program, "uTint")
    private val uFade = GLES20.glGetUniformLocation(program, "uFade")
    private val uVignette = GLES20.glGetUniformLocation(program, "uVignette")
    private val uSplitTone = GLES20.glGetUniformLocation(program, "uSplitTone")
    private val positions = floatBuffer(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    private val texCoords = floatBuffer(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)

    init {
        GLES20.glUseProgram(program)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTex"), 0)
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glEnableVertexAttribArray(aTexCoord)
    }

    fun newInputTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    fun draw(look: Look, texture: Int, texMatrix: FloatArray, size: Size) {
        GLES20.glViewport(0, 0, size.width, size.height)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glUniformMatrix4fv(uTexMatrix, 1, false, texMatrix, 0)
        GLES20.glUniform1f(uExposure, look.exposure)
        GLES20.glUniform1f(uContrast, look.contrast)
        GLES20.glUniform1f(uSaturation, look.saturation)
        GLES20.glUniform1f(uTemperature, look.temperature)
        GLES20.glUniform1f(uTint, look.tint)
        GLES20.glUniform1f(uFade, look.fade)
        GLES20.glUniform1f(uVignette, look.vignette)
        GLES20.glUniform1f(uSplitTone, look.splitTone)
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, positions)
        GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texCoords)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    fun release() {
        GLES20.glDeleteProgram(program)
    }
}

private fun linkProgram(): Int {
    val vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexShader)
    val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentShader)
    val program = GLES20.glCreateProgram()
    GLES20.glAttachShader(program, vertex)
    GLES20.glAttachShader(program, fragment)
    GLES20.glLinkProgram(program)
    val status = IntArray(1)
    GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
    check(status[0] == GLES20.GL_TRUE) { "glLinkProgram: ${GLES20.glGetProgramInfoLog(program)}" }
    GLES20.glDeleteShader(vertex)
    GLES20.glDeleteShader(fragment)
    return program
}

private fun compileShader(type: Int, source: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, source)
    GLES20.glCompileShader(shader)
    val status = IntArray(1)
    GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
    check(status[0] == GLES20.GL_TRUE) { "glCompileShader: ${GLES20.glGetShaderInfoLog(shader)}" }
    return shader
}

private fun floatBuffer(vararg values: Float): FloatBuffer =
    ByteBuffer.allocateDirect(values.size * Float.SIZE_BYTES)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .put(values)
        .apply { position(0) }

private inline fun guard(what: String, block: () -> Unit) {
    try {
        block()
    } catch (e: Exception) {
        Log.e(TAG, "$what failed", e)
    }
}

private fun glFailure(cause: Exception): ProcessingException {
    Log.e(TAG, "OpenGL setup failed", cause)
    return ProcessingException().apply { initCause(cause) }
}

private val vertexShader = """
    attribute vec4 aPosition;
    attribute vec4 aTexCoord;
    uniform mat4 uTexMatrix;
    varying vec2 vTexCoord;
    varying vec2 vUv;

    void main() {
        gl_Position = aPosition;
        vTexCoord = (uTexMatrix * aTexCoord).xy;
        vUv = aTexCoord.xy;
    }
""".trimIndent()

private val fragmentShader = """
    #extension GL_OES_EGL_image_external : require
    precision mediump float;

    uniform samplerExternalOES uTex;
    uniform float uExposure;
    uniform float uContrast;
    uniform float uSaturation;
    uniform float uTemperature;
    uniform float uTint;
    uniform float uFade;
    uniform float uVignette;
    uniform float uSplitTone;
    varying vec2 vTexCoord;
    varying vec2 vUv;

    void main() {
        vec3 c = texture2D(uTex, vTexCoord).rgb;
        c *= exp2(uExposure);
        c.r += uTemperature * 0.08;
        c.b -= uTemperature * 0.08;
        c.g += uTint * 0.05;
        c = (c - 0.5) * uContrast + 0.5;
        float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
        c = mix(vec3(l), c, uSaturation);
        c += uSplitTone * 0.12 * ((1.0 - l) * (vec3(0.0, 0.45, 0.55) - 0.5) + l * (vec3(1.0, 0.55, 0.2) - 0.5));
        c = c * (1.0 - uFade) + uFade;
        float d = distance(vUv, vec2(0.5));
        // smoothstep with reversed edges is undefined in GLSL ES 1.00, so the falloff is inverted instead.
        c *= mix(1.0, 1.0 - smoothstep(0.3, 0.85, d), uVignette);
        gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
    }
""".trimIndent()
