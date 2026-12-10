package com.faah.recorder.ui.record

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faah.recorder.camera.RecState
import com.faah.recorder.camera.isActive
import com.faah.recorder.data.RecordMode
import com.faah.recorder.data.formatClock
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.ui.theme.Motion
import com.faah.recorder.ui.theme.pressScale
import kotlinx.coroutines.withTimeoutOrNull

private val Glass = Color.White.copy(alpha = 0.14f)
private val Dim = Color(0xFFC7C7CC)
private val ScrimSolid = Color.Black.copy(alpha = 0.8f)
private val Pill = Color.Black.copy(alpha = 0.65f)

@Composable
fun BoxScope.RecordDock(
    landscape: Boolean,
    dockAtStart: Boolean,
    state: RecState,
    onBack: () -> Unit,
    onDiscard: () -> Unit,
    onRecord: () -> Unit,
    onStop: () -> Unit,
    onTogglePause: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val recording = state.isActive
    val controls: @Composable () -> Unit = {
        RoundControl(size = 44.dp, description = "Voltar ao roteiro", onClick = onBack) {
            LucideIcon(Ic.Back, null, tint = Color.White, size = 22.dp)
        }
        RoundControl(
            size = 52.dp,
            description = "Descartar e voltar o texto ao começo",
            onClick = onDiscard,
        ) {
            LucideIcon(Ic.Close, null, tint = Color.White, size = 24.dp)
        }
        RecordButton(
            active = recording,
            enabled = state is RecState.Idle || recording,
            onClick = if (recording) onStop else onRecord,
        )
        RoundControl(
            size = 52.dp,
            description = if (state is RecState.Paused) "Continuar a gravação" else "Pausar a gravação",
            onClick = onTogglePause,
            enabled = recording,
        ) {
            PlayPauseGlyph(showPause = state !is RecState.Paused, dim = 20.dp)
        }
        RoundControl(size = 44.dp, description = "Ajustes", onClick = onOpenSettings) {
            LucideIcon(Ic.Sliders, null, tint = Color.White, size = 20.dp)
        }
    }

    val scrim = when {
        !landscape -> Brush.verticalGradient(0f to Color.Transparent, 0.38f to ScrimSolid, 1f to ScrimSolid)
        dockAtStart -> Brush.horizontalGradient(0f to ScrimSolid, 0.62f to ScrimSolid, 1f to Color.Transparent)
        else -> Brush.horizontalGradient(0f to Color.Transparent, 0.38f to ScrimSolid, 1f to ScrimSolid)
    }
    val padding = when {
        !landscape -> PaddingValues(start = 16.dp, end = 16.dp, top = 36.dp, bottom = 28.dp)
        dockAtStart -> PaddingValues(start = 18.dp, end = 44.dp, top = 16.dp, bottom = 16.dp)
        else -> PaddingValues(start = 44.dp, end = 18.dp, top = 16.dp, bottom = 16.dp)
    }

    Box(
        modifier
            .align(
                when {
                    !landscape -> Alignment.BottomCenter
                    dockAtStart -> Alignment.CenterStart
                    else -> Alignment.CenterEnd
                },
            )
            .then(if (landscape) Modifier.fillMaxHeight() else Modifier.fillMaxWidth())
            .background(scrim)
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        if (landscape) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) { controls() }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) { controls() }
        }
    }
}

/** Scroll play/pause, speed and letter size, shown right under the teleprompter box. */
@Composable
fun PrompterControls(
    scrolling: Boolean,
    wpm: Int,
    fontSp: Int,
    onToggleScroll: () -> Unit,
    onWpmStep: (Int) -> Unit,
    onFontStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(Pill)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RoundControl(
            size = 44.dp,
            description = if (scrolling) "Pausar a rolagem do texto" else "Rolar o texto",
            onClick = onToggleScroll,
        ) {
            PlayPauseGlyph(showPause = scrolling, dim = 18.dp)
        }
        Stepper(
            value = wpm,
            unit = "ppm",
            downDescription = "Mais devagar",
            onDown = { onWpmStep(-1) },
            downLabel = { LucideIcon(Ic.Minus, null, tint = Color.White, size = 18.dp) },
            upDescription = "Mais rápido",
            onUp = { onWpmStep(1) },
            upLabel = { LucideIcon(Ic.Plus, null, tint = Color.White, size = 18.dp) },
        )
        Stepper(
            value = fontSp,
            unit = "letra",
            downDescription = "Letra menor",
            onDown = { onFontStep(-1) },
            downLabel = { Text("A", style = TextStyle(fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.Bold), color = Color.White) },
            upDescription = "Letra maior",
            onUp = { onFontStep(1) },
            upLabel = { Text("A", style = TextStyle(fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.Bold), color = Color.White) },
        )
    }
}

/** The blinking dot, the clock and the mic meter while recording; "Pausado" in yellow while paused. */
@Composable
fun RecTimer(state: RecState, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Pill)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (state) {
            is RecState.Recording -> {
                BlinkingDot()
                ClockText(state.elapsedMs)
                AudioMeter(state.audioLevel)
            }
            is RecState.Paused -> {
                Text("Pausado", style = ClockStyle, color = Faah.Paused)
                ClockText(state.elapsedMs)
            }
            else -> Unit
        }
    }
}

@Composable
fun NoMicChip(modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Pill)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LucideIcon(Ic.Mic, null, tint = Faah.Muted, size = 16.dp)
        Text(
            "Sem microfone: o vídeo sai sem áudio",
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = Faah.Text,
        )
    }
}

private val ModeSegmentWidth = 84.dp
private val ModeSegmentHeight = 36.dp

/** Vídeo | Voz, for the idle screen only. The selected background slides to the other segment on a settle spring. */
@Composable
fun RecordModeSwitch(selected: RecordMode, onSelect: (RecordMode) -> Unit, modifier: Modifier = Modifier) {
    val slide by animateDpAsState(ModeSegmentWidth * selected.ordinal.toFloat(), Motion.settle(), label = "mode-slide")
    Box(
        modifier
            .clip(RoundedCornerShape(21.dp))
            .background(Pill)
            .padding(3.dp),
    ) {
        Box(
            Modifier
                .offset { IntOffset(slide.roundToPx(), 0) }
                .size(width = ModeSegmentWidth, height = ModeSegmentHeight)
                .clip(RoundedCornerShape(18.dp))
                .background(Faah.Text),
        )
        Row {
            RecordMode.entries.forEach { mode ->
                ModeSegment(mode = mode, selected = mode == selected, onClick = { onSelect(mode) })
            }
        }
    }
}

@Composable
private fun ModeSegment(mode: RecordMode, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val labelColor by animateColorAsState(if (selected) Faah.Ink else Color.White, Motion.fast(), label = "mode-label")
    Box(
        Modifier
            .size(width = ModeSegmentWidth, height = ModeSegmentHeight)
            .pressScale(source)
            .selectable(selected = selected, interactionSource = source, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = "Modo ${mode.label.lowercase()}" },
        contentAlignment = Alignment.Center,
    ) {
        Text(mode.label, style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = labelColor)
    }
}

/**
 * The voice mode's stage. The microphone swells with the live level while recording and sits still otherwise.
 * The caption explains the mode while idle and fades out once a take starts.
 */
@Composable
fun VoiceVisual(state: RecState) {
    val level = (state as? RecState.Recording)?.audioLevel ?: 0f
    // Idle and paused sit at 1.0. A loud take tops out at 1.25, so the circle never reaches the controls.
    val swell by animateFloatAsState(1f + VOICE_SWELL * level, Motion.settle(), label = "voice-swell")
    val captionAlpha by animateFloatAsState(if (state is RecState.Idle) 1f else 0f, Motion.fast(), label = "voice-caption")
    Box(
        Modifier
            .size(VoiceCircle)
            .graphicsLayer {
                scaleX = swell
                scaleY = swell
            }
            .clip(CircleShape)
            .background(Faah.Chip),
        contentAlignment = Alignment.Center,
    ) {
        LucideIcon(Ic.Mic, null, tint = Faah.Text, size = 52.dp)
    }
    Text(
        "Só a voz é gravada. A câmera fica desligada.",
        modifier = Modifier.padding(top = 20.dp).alpha(captionAlpha),
        style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
        color = Faah.Muted,
    )
}

private val VoiceCircle = 132.dp
private const val VOICE_SWELL = 0.25f

private val ClockStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 15.sp,
    fontWeight = FontWeight.SemiBold,
    fontFeatureSettings = "tnum",
)

@Composable
private fun ClockText(elapsedMs: Long) {
    Text(formatClock(elapsedMs), style = ClockStyle, color = Color.White)
}

@Composable
private fun BlinkingDot() {
    val alpha by rememberInfiniteTransition(label = "rec-dot").animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes<Float> {
                durationMillis = 1000
                1f at 0
                1f at 499
                0f at 500
                0f at 999
            },
        ),
        label = "rec-dot",
    )
    Box(Modifier.size(10.dp).alpha(alpha).clip(CircleShape).background(Faah.Record))
}

@Composable
private fun AudioMeter(level: Float) {
    val lit = (level.coerceIn(0f, 1f) * 5f).toInt().coerceIn(0, 5)
    Row(
        Modifier.height(14.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(5) { i ->
            Box(
                Modifier
                    .width(3.dp)
                    .height((5 + i * 2).dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (i < lit) Color.White else Color.White.copy(alpha = 0.3f)),
            )
        }
    }
}

@Composable
private fun RoundControl(
    size: Dp,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val contentAlpha by animateFloatAsState(if (enabled) 1f else 0.3f, Motion.fast())
    Box(
        Modifier
            .size(size)
            .pressScale(source)
            .alpha(contentAlpha)
            .clip(CircleShape)
            .background(Glass)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The red dot becomes a rounded square while recording. Size and corner morph together on a settle spring. */
@Composable
private fun RecordButton(active: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val side by animateDpAsState(if (active) 28.dp else 58.dp, Motion.settle(), label = "record-side")
    val corner by animateDpAsState(if (active) 7.dp else 29.dp, Motion.settle(), label = "record-corner")
    val contentAlpha by animateFloatAsState(if (enabled) 1f else 0.3f, Motion.fast())
    Box(
        Modifier
            .size(76.dp)
            .pressScale(source)
            .alpha(contentAlpha)
            .border(4.dp, Color.White, CircleShape)
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = if (active) "Parar" else "Gravar" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(side).clip(RoundedCornerShape(corner)).background(Faah.Record))
    }
}

/** Play and pause swap with a short crossfade instead of a hard cut. */
@Composable
private fun PlayPauseGlyph(showPause: Boolean, dim: Dp) {
    Crossfade(targetState = showPause, animationSpec = Motion.fast(), label = "play-pause") { pause ->
        if (pause) PauseGlyph(dim) else PlayGlyph(dim)
    }
}

@Composable
private fun Stepper(
    value: Int,
    unit: String,
    downDescription: String,
    onDown: () -> Unit,
    downLabel: @Composable () -> Unit,
    upDescription: String,
    onUp: () -> Unit,
    upLabel: @Composable () -> Unit,
) {
    val readout: @Composable () -> Unit = {
        Column(
            Modifier.size(width = 48.dp, height = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                value.toString(),
                style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = Color.White,
            )
            Text(unit, style = TextStyle(fontFamily = Inter, fontSize = 10.sp, fontWeight = FontWeight.Medium), color = Dim)
        }
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Glass)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton(downDescription, onDown, downLabel)
        readout()
        StepButton(upDescription, onUp, upLabel)
    }
}

@Composable
private fun StepButton(description: String, onStep: () -> Unit, label: @Composable () -> Unit) {
    val latestStep by rememberUpdatedState(onStep)
    // The hold-to-repeat gesture below reports its press here by hand, so the button can scale while it is held.
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(44.dp)
            .pressScale(source)
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick(label = description, action = { latestStep(); true })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val press = PressInteraction.Press(awaitFirstDown().position)
                    source.tryEmit(press)
                    latestStep()
                    if (withTimeoutOrNull(400L) { untilReleased() } == null) {
                        latestStep()
                        while (withTimeoutOrNull(80L) { untilReleased() } == null) latestStep()
                    }
                    source.tryEmit(PressInteraction.Release(press))
                }
            },
        contentAlignment = Alignment.Center,
    ) { label() }
}

private suspend fun AwaitPointerEventScope.untilReleased() {
    do {
        val event = awaitPointerEvent()
    } while (event.changes.any { it.pressed })
}

@Composable
private fun PlayGlyph(dim: Dp) {
    Canvas(Modifier.size(dim)) {
        val u = unit()
        drawPath(
            Path().apply {
                moveTo(7 * u, 4.5f * u)
                lineTo(7 * u, 19.5f * u)
                lineTo(19 * u, 12 * u)
                close()
            },
            Color.White,
        )
    }
}

@Composable
private fun PauseGlyph(dim: Dp) {
    Canvas(Modifier.size(dim)) {
        val u = unit()
        val corner = CornerRadius(1f * u)
        drawRoundRect(Color.White, Offset(6 * u, 5 * u), Size(4 * u, 14 * u), corner)
        drawRoundRect(Color.White, Offset(14 * u, 5 * u), Size(4 * u, 14 * u), corner)
    }
}

private fun DrawScope.unit(): Float = size.minDimension / 24f
