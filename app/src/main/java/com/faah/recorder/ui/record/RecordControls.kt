package com.faah.recorder.ui.record

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faah.recorder.camera.RecState
import com.faah.recorder.camera.isActive
import com.faah.recorder.data.formatClock
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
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
    scrolling: Boolean,
    wpm: Int,
    fontSp: Int,
    onToggleScroll: () -> Unit,
    onWpmStep: (Int) -> Unit,
    onFontStep: (Int) -> Unit,
    onBack: () -> Unit,
    onDiscard: () -> Unit,
    onRecord: () -> Unit,
    onStop: () -> Unit,
    onTogglePause: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowA: @Composable () -> Unit = {
        RoundControl(
            size = 44.dp,
            description = if (scrolling) "Pausar a rolagem do texto" else "Rolar o texto",
            onClick = onToggleScroll,
        ) {
            if (scrolling) PauseGlyph(18.dp) else PlayGlyph(18.dp)
        }
        Stepper(
            value = wpm,
            unit = "ppm",
            landscape = landscape,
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
            landscape = landscape,
            downDescription = "Letra menor",
            onDown = { onFontStep(-1) },
            downLabel = { Text("A", style = TextStyle(fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.Bold), color = Color.White) },
            upDescription = "Letra maior",
            onUp = { onFontStep(1) },
            upLabel = { Text("A", style = TextStyle(fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.Bold), color = Color.White) },
        )
    }

    val recording = state.isActive
    val rowB: @Composable () -> Unit = {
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
            if (state is RecState.Paused) PlayGlyph(20.dp) else PauseGlyph(20.dp)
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
        !landscape -> PaddingValues(start = 16.dp, end = 16.dp, top = 44.dp, bottom = 28.dp)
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
            val tools: @Composable () -> Unit = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { rowA() }
            }
            val record: @Composable () -> Unit = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) { rowB() }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dockAtStart) {
                    record()
                    tools()
                } else {
                    tools()
                    record()
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) { rowA() }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) { rowB() }
            }
        }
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
    Box(
        Modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(CircleShape)
            .background(Glass)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun RecordButton(active: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(76.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .border(4.dp, Color.White, CircleShape)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (active) "Parar" else "Gravar" },
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)).background(Faah.Record))
        } else {
            Box(Modifier.size(58.dp).clip(CircleShape).background(Faah.Record))
        }
    }
}

@Composable
private fun Stepper(
    value: Int,
    unit: String,
    landscape: Boolean,
    downDescription: String,
    onDown: () -> Unit,
    downLabel: @Composable () -> Unit,
    upDescription: String,
    onUp: () -> Unit,
    upLabel: @Composable () -> Unit,
) {
    val readout: @Composable () -> Unit = {
        Column(
            Modifier.size(width = if (landscape) 44.dp else 48.dp, height = if (landscape) 48.dp else 44.dp),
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
    val container = Modifier
        .clip(RoundedCornerShape(22.dp))
        .background(Glass)
        .padding(2.dp)
    if (landscape) {
        Column(container, horizontalAlignment = Alignment.CenterHorizontally) {
            StepButton(upDescription, onUp, upLabel)
            readout()
            StepButton(downDescription, onDown, downLabel)
        }
    } else {
        Row(container, verticalAlignment = Alignment.CenterVertically) {
            StepButton(downDescription, onDown, downLabel)
            readout()
            StepButton(upDescription, onUp, upLabel)
        }
    }
}

@Composable
private fun StepButton(description: String, onStep: () -> Unit, label: @Composable () -> Unit) {
    val latestStep by rememberUpdatedState(onStep)
    Box(
        Modifier
            .size(44.dp)
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick(label = description, action = { latestStep(); true })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    latestStep()
                    if (withTimeoutOrNull(400L) { untilReleased() } == null) {
                        latestStep()
                        while (withTimeoutOrNull(80L) { untilReleased() } == null) latestStep()
                    }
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
