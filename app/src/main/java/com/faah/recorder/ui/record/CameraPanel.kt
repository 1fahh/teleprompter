package com.faah.recorder.ui.record

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.faah.recorder.camera.CameraCapabilities
import com.faah.recorder.camera.Look
import com.faah.recorder.camera.Looks
import com.faah.recorder.camera.resolve
import com.faah.recorder.data.BitrateLevel
import com.faah.recorder.data.CameraSettings
import com.faah.recorder.data.ManualExposure
import com.faah.recorder.data.WhiteBalance
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Motion
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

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
    Column(
        modifier.padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(SectionGap),
    ) {
        FilterSection(settings, capabilities, effectsAvailable, onChange)
        if (capabilities.exposureRange.last > capabilities.exposureRange.first && settings.manual == null) {
            ExposureSection(settings, capabilities.exposureRange, capabilities.exposureStepEv, onChange)
        }
        if (capabilities.whiteBalances.size > 1) {
            WhiteBalanceSection(settings, capabilities.whiteBalances, onChange)
        }
        val isoRange = capabilities.isoRange
        val shutterRange = capabilities.shutterRangeNs
        if (isoRange != null && shutterRange != null) {
            ManualSection(settings, isoRange, shutterRange, onChange)
        }
        if (capabilities.lowLightBoost) {
            SwitchRow(
                title = "Realce em pouca luz",
                checked = settings.lowLightBoost,
                subtitle = "Clareia o rosto em ambientes escuros",
            ) { on -> onChange { it.copy(lowLightBoost = on) } }
        }
        VideoSection(settings, capabilities, isRecording, onChange)
        ScreenSection(settings, onChange)
    }
}

/** Full-screen overlays drawn above the preview and below the teleprompter: thirds grid and the screen light ring. */
@Composable
fun CameraOverlays(settings: CameraSettings, previewAspect: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        if (settings.grid) drawThirds(previewAspect)
        if (settings.screenLight > 0f) drawScreenLight(settings.screenLight)
    }
}

private typealias CameraChange = ((CameraSettings) -> CameraSettings) -> Unit

private val SectionGap = 18.dp
private val ControlGap = 10.dp
private const val DisabledAlpha = 0.38f
private const val ISO_STEP = 50
private const val SHUTTER_DEFAULT_NS = 20_000_000L

@Composable
private fun FilterSection(
    settings: CameraSettings,
    capabilities: CameraCapabilities,
    effectsAvailable: Boolean,
    onChange: CameraChange,
) {
    val hdrOn = settings.hdr && capabilities.hdr
    val enabled = effectsAvailable && !hdrOn
    Column(verticalArrangement = Arrangement.spacedBy(ControlGap)) {
        LabelRow("Filtro")
        when {
            !effectsAvailable -> Hint("Filtros indisponíveis neste aparelho")
            hdrOn -> Hint("Filtros indisponíveis com HDR")
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(Looks.all, key = { it.id }) { look ->
                LookSwatch(look, selected = look.id == settings.look, enabled = enabled) {
                    onChange { it.copy(look = look.id) }
                }
            }
        }
        LabelRow("Intensidade", percent(settings.lookIntensity))
        Slider(
            value = settings.lookIntensity,
            onValueChange = { v -> onChange { it.copy(lookIntensity = v) } },
            enabled = enabled,
            colors = sliderColors(),
        )
    }
}

@Composable
private fun LookSwatch(look: Look, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val base = look.swatchColor()
    val shade = Color(base.red * 0.4f, base.green * 0.4f, base.blue * 0.4f)
    // The ring is always drawn and only its color changes, so selecting one fades its ring rather than popping it in.
    val ring by animateColorAsState(if (selected) Faah.Text else Color.Transparent, Motion.fast())
    val labelColor by animateColorAsState(if (selected) Faah.Text else Faah.Muted, Motion.fast())
    val swatchAlpha by animateFloatAsState(if (enabled) 1f else DisabledAlpha, Motion.fast())
    Column(
        Modifier
            .width(64.dp)
            .alpha(swatchAlpha)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(64.dp)
                .border(2.dp, ring, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(base, shade))),
            )
        }
        Text(
            look.label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
        )
    }
}

/** A neutral skin tone graded by this look, with the same math as the GPU shader so the swatch matches the video. */
private fun Look.swatchColor(): Color {
    val gain = 2f.pow(exposure)
    var r = 0.85f * gain + temperature * 0.08f
    var g = 0.65f * gain + tint * 0.05f
    var b = 0.55f * gain - temperature * 0.08f
    r = (r - 0.5f) * contrast + 0.5f
    g = (g - 0.5f) * contrast + 0.5f
    b = (b - 0.5f) * contrast + 0.5f
    val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
    r = luma + (r - luma) * saturation
    g = luma + (g - luma) * saturation
    b = luma + (b - luma) * saturation
    val shadows = (1f - luma) * splitTone
    val highlights = luma * splitTone
    r += -0.03f * shadows + 0.05f * highlights
    g += 0.02f * shadows + 0.02f * highlights
    b += 0.03f * shadows - 0.04f * highlights
    r = r * (1f - fade) + fade
    g = g * (1f - fade) + fade
    b = b * (1f - fade) + fade
    return Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
}

@Composable
private fun ExposureSection(settings: CameraSettings, range: IntRange, stepEv: Float, onChange: CameraChange) {
    val index = settings.exposureIndex.coerceIn(range)
    Column(verticalArrangement = Arrangement.spacedBy(ControlGap)) {
        LabelRow("Exposição", formatEv(index * stepEv)) {
            TextButton(
                onClick = { onChange { it.copy(exposureIndex = 0) } },
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text("Auto", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Faah.Text)
            }
        }
        Slider(
            value = index.toFloat(),
            onValueChange = { v -> onChange { it.copy(exposureIndex = v.roundToInt()) } },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
            colors = sliderColors(),
        )
    }
}

@Composable
private fun WhiteBalanceSection(settings: CameraSettings, options: List<WhiteBalance>, onChange: CameraChange) {
    Column(verticalArrangement = Arrangement.spacedBy(ControlGap)) {
        LabelRow("Balanço de branco")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.sortedBy { it.ordinal }.forEach { wb ->
                OptionChip(wb.label, selected = wb == settings.whiteBalance) {
                    onChange { it.copy(whiteBalance = wb) }
                }
            }
        }
        SwitchRow("Travar cor", settings.awbLock) { on -> onChange { it.copy(awbLock = on) } }
    }
}

@Composable
private fun ManualSection(settings: CameraSettings, isoRange: IntRange, shutterRange: LongRange, onChange: CameraChange) {
    val manual = settings.manual
    val stops = isoStops(isoRange)
    Column(verticalArrangement = Arrangement.spacedBy(ControlGap)) {
        SwitchRow("Exposição manual", checked = manual != null) { on ->
            onChange { it.copy(manual = if (on) defaultManual(isoRange, shutterRange) else null) }
        }
        if (manual != null) {
            val stop = (manual.iso / ISO_STEP).coerceIn(stops)
            LabelRow("Sensibilidade", "ISO ${stop * ISO_STEP}")
            Slider(
                value = stop.toFloat(),
                onValueChange = { v ->
                    onChange { s -> s.copy(manual = s.manual?.copy(iso = v.roundToInt() * ISO_STEP)) }
                },
                valueRange = stops.first.toFloat()..stops.last.toFloat(),
                steps = (stops.last - stops.first - 1).coerceAtLeast(0),
                colors = sliderColors(),
            )
            LabelRow("Obturador")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shutterChoices(shutterRange).forEach { denominator ->
                    val ns = 1_000_000_000L / denominator
                    OptionChip("1/$denominator", selected = manual.shutterNs == ns) {
                        onChange { s -> s.copy(manual = s.manual?.copy(shutterNs = ns)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoSection(
    settings: CameraSettings,
    capabilities: CameraCapabilities,
    isRecording: Boolean,
    onChange: CameraChange,
) {
    val enabled = !isRecording
    val bound = remember(settings, capabilities) { settings.resolve(capabilities).bind }
    Column(verticalArrangement = Arrangement.spacedBy(ControlGap)) {
        LabelRow("Vídeo")
        if (isRecording) Hint("Pare a gravação para mudar")
        SubLabel("Resolução")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            capabilities.resolutions.sortedBy { it.ordinal }.forEach { resolution ->
                OptionChip(resolution.label, selected = resolution == bound.resolution, enabled = enabled) {
                    onChange { it.copy(resolution = resolution) }
                }
            }
        }
        SubLabel("Quadros por segundo")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            capabilities.frameRates.sortedBy { it.ordinal }.forEach { rate ->
                OptionChip(rate.fps.toString(), selected = rate == bound.frameRate, enabled = enabled) {
                    onChange { it.copy(frameRate = rate) }
                }
            }
        }
        SubLabel("Qualidade")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BitrateLevel.entries.forEach { level ->
                OptionChip(level.label, selected = level == settings.bitrate, enabled = enabled) {
                    onChange { it.copy(bitrate = level) }
                }
            }
        }
        if (capabilities.stabilization) {
            SwitchRow("Estabilização", settings.stabilization, enabled) { on -> onChange { it.copy(stabilization = on) } }
        }
        if (capabilities.hdr) {
            SwitchRow("HDR (10-bit)", settings.hdr, enabled, subtitle = "Desliga os filtros") { on ->
                onChange { it.copy(hdr = on) }
            }
        }
        SwitchRow(
            title = "Espelhar o vídeo gravado",
            checked = settings.mirrorVideo,
            enabled = enabled,
            subtitle = "Fica igual ao que você vê na tela",
        ) { on -> onChange { it.copy(mirrorVideo = on) } }
    }
}

@Composable
private fun ScreenSection(settings: CameraSettings, onChange: CameraChange) {
    Column(verticalArrangement = Arrangement.spacedBy(ControlGap)) {
        LabelRow("Tela")
        SwitchRow("Grade", settings.grid) { on -> onChange { it.copy(grid = on) } }
        LabelRow("Luz de tela", percent(settings.screenLight))
        Slider(
            value = settings.screenLight,
            onValueChange = { v -> onChange { it.copy(screenLight = v) } },
            valueRange = 0f..1f,
            colors = sliderColors(),
        )
    }
}

@Composable
private fun LabelRow(title: String, value: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Faah.Text)
        Spacer(Modifier.weight(1f))
        if (value != null) Text(value, fontSize = 15.sp, color = Faah.Muted)
        action?.invoke()
    }
}

@Composable
private fun SubLabel(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Faah.Muted)
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 13.sp, color = Faah.Muted)
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Faah.Text)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = Faah.Muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = switchColors(),
        )
    }
}

@Composable
private fun OptionChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val fill by animateColorAsState(if (selected) Faah.Text else Faah.Chip, Motion.fast())
    val labelColor by animateColorAsState(if (selected) Faah.Ink else Faah.Text, Motion.fast())
    val chipAlpha by animateFloatAsState(if (enabled) 1f else DisabledAlpha, Motion.fast())
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(40.dp)
                .alpha(chipAlpha)
                .clip(RoundedCornerShape(20.dp))
                .background(fill)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = labelColor,
            )
        }
    }
}

@Composable
private fun sliderColors(): SliderColors = SliderDefaults.colors(
    thumbColor = Faah.Text,
    activeTrackColor = Faah.Text,
    inactiveTrackColor = Faah.Chip,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
    disabledActiveTickColor = Color.Transparent,
    disabledInactiveTickColor = Color.Transparent,
)

@Composable
private fun switchColors(): SwitchColors = SwitchDefaults.colors(
    checkedTrackColor = Faah.Text,
    checkedThumbColor = Faah.Ink,
    checkedBorderColor = Color.Transparent,
    uncheckedTrackColor = Faah.Chip,
    uncheckedThumbColor = Faah.Muted,
    uncheckedBorderColor = Color.Transparent,
)

private fun percent(value: Float): String = "${(value * 100).roundToInt()}%"

/** "+0,7 EV" in pt-BR: one decimal with a comma, and a plain "0 EV" at zero. */
private fun formatEv(ev: Float): String {
    val tenths = (ev * 10).roundToInt()
    if (tenths == 0) return "0 EV"
    val sign = if (tenths > 0) "+" else "-"
    val magnitude = abs(tenths)
    return "$sign${magnitude / 10},${magnitude % 10} EV"
}

/** ISO stops as multiples of 50: the slider indexes these, so it only lands on values the label shows. */
private fun isoStops(range: IntRange): IntRange = (range.first + ISO_STEP - 1) / ISO_STEP..range.last / ISO_STEP

private fun shutterChoices(range: LongRange): List<Int> =
    CameraSettings.SHUTTER_DENOMINATORS.filter { (1_000_000_000L / it) in range }

/** Manual exposure starts at ISO near the middle of the range and 1/50 s, or the closest shutter the device allows. */
private fun defaultManual(isoRange: IntRange, shutterRange: LongRange): ManualExposure {
    val stops = isoStops(isoRange)
    val middle = (isoRange.first + isoRange.last) / 2
    val iso = ((middle + ISO_STEP / 2) / ISO_STEP).coerceIn(stops) * ISO_STEP
    val shutterNs = shutterChoices(shutterRange)
        .minByOrNull { abs(1_000_000_000L / it - SHUTTER_DEFAULT_NS) }
        ?.let { 1_000_000_000L / it }
        ?: SHUTTER_DEFAULT_NS.coerceIn(shutterRange)
    return ManualExposure(iso = iso, shutterNs = shutterNs)
}

private fun DrawScope.fittedRect(previewAspect: Float): Rect {
    val width = minOf(size.width, size.height * previewAspect)
    val height = width / previewAspect
    val left = (size.width - width) / 2f
    val top = (size.height - height) / 2f
    return Rect(left, top, left + width, top + height)
}

private fun DrawScope.drawThirds(previewAspect: Float) {
    val rect = fittedRect(previewAspect)
    val stroke = 1.dp.toPx()
    val color = Color.White.copy(alpha = 0.35f)
    for (i in 1..2) {
        val x = rect.left + rect.width * i / 3f
        drawLine(color, Offset(x, rect.top), Offset(x, rect.bottom), strokeWidth = stroke)
        val y = rect.top + rect.height * i / 3f
        drawLine(color, Offset(rect.left, y), Offset(rect.right, y), strokeWidth = stroke)
    }
}

private fun DrawScope.drawScreenLight(level: Float) {
    val thickness = lerp(24f, 96f, level).dp.toPx()
    val edge = Color.White.copy(alpha = lerp(0.35f, 1f, level))
    val clear = Color.Transparent
    val w = size.width
    val h = size.height
    drawRect(
        Brush.verticalGradient(listOf(edge, clear), startY = 0f, endY = thickness),
        size = Size(w, thickness),
    )
    drawRect(
        Brush.verticalGradient(listOf(clear, edge), startY = h - thickness, endY = h),
        topLeft = Offset(0f, h - thickness),
        size = Size(w, thickness),
    )
    drawRect(
        Brush.horizontalGradient(listOf(edge, clear), startX = 0f, endX = thickness),
        size = Size(thickness, h),
    )
    drawRect(
        Brush.horizontalGradient(listOf(clear, edge), startX = w - thickness, endX = w),
        topLeft = Offset(w - thickness, 0f),
        size = Size(thickness, h),
    )
}
