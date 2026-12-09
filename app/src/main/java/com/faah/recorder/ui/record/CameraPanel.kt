package com.faah.recorder.ui.record

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.faah.recorder.camera.CameraCapabilities
import com.faah.recorder.data.CameraSettings

/**
 * The "Câmera" tab of the record screen's settings sheet. Only shows controls the capabilities support;
 * options that need a rebind (resolution, fps, bitrate, stabilization, HDR, mirror) are disabled while [isRecording].
 */
@Composable
fun CameraSettingsPanel(
    settings: CameraSettings,
    capabilities: CameraCapabilities,
    effectsAvailable: Boolean,
    isRecording: Boolean,
    onChange: ((CameraSettings) -> CameraSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    TODO()
}

/** Full-screen overlays drawn above the preview and below the teleprompter: thirds grid and the screen light ring. */
@Composable
fun CameraOverlays(settings: CameraSettings, previewAspect: Float, modifier: Modifier = Modifier) {
    TODO()
}
