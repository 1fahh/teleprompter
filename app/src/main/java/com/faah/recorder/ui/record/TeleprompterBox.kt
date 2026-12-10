package com.faah.recorder.ui.record

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.faah.recorder.data.countWords
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.ui.theme.Motion
import kotlinx.coroutines.isActive
import kotlin.math.max
import kotlin.math.roundToInt

/** Which side stays put when the box is resized: centered under the camera in portrait, the camera's side in landscape. */
enum class ResizeAnchor { CENTER, LEFT, RIGHT }

@Composable
fun TeleprompterBox(
    text: String,
    rectPx: Rect,
    bounds: Rect,
    anchor: ResizeAnchor,
    resizable: Boolean,
    fontSp: Int,
    opacity: Float,
    scrollState: ScrollState,
    autoScroll: Boolean,
    wpm: Int,
    editMode: Boolean,
    onAutoScrollEnded: () -> Unit,
    onLiveRect: (Rect) -> Unit,
    onCommit: (Rect) -> Unit,
    onLongPress: () -> Unit,
    onEditDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val words = remember(text) { countWords(text) }
    var textHeightPx by remember { mutableFloatStateOf(0f) }
    val pxPerSecond = if (words > 0) textHeightPx / words * wpm / 60f else 0f
    val speed by rememberUpdatedState(pxPerSecond)
    val dragging by scrollState.interactionSource.collectIsDraggedAsState()
    val isDragging by rememberUpdatedState(dragging)
    val endReached by rememberUpdatedState(onAutoScrollEnded)

    LaunchedEffect(autoScroll, editMode) {
        if (!autoScroll || editMode || words == 0) return@LaunchedEffect
        var last = -1L
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (last < 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                last = now
                if (!isDragging && dt > 0f) {
                    scrollState.dispatchRawDelta(speed * dt)
                    if (scrollState.value >= scrollState.maxValue) endReached()
                }
            }
        }
    }

    val progress by remember {
        derivedStateOf {
            val range = scrollState.maxValue
            if (range > 0) (scrollState.value.toFloat() / range).coerceIn(0f, 1f) else 0f
        }
    }

    Box(modifier.fillMaxSize()) {
        val minW = with(density) { 160.dp.toPx() }.coerceAtMost(bounds.width)
        val minH = with(density) { 100.dp.toPx() }.coerceAtMost(bounds.height)
        // Follows the finger during a drag and snaps back to rectPx once the committed value arrives.
        var live by remember(rectPx, editMode) { mutableStateOf(rectPx) }
        val onLiveRectNow by rememberUpdatedState(onLiveRect)
        val onCommitNow by rememberUpdatedState(onCommit)
        val onLongPressNow by rememberUpdatedState(onLongPress)
        val haptics = LocalHapticFeedback.current
        val shown = live

        Box(
            Modifier
                .offset { IntOffset(shown.left.roundToInt(), shown.top.roundToInt()) }
                .size(with(density) { shown.width.toDp() }, with(density) { shown.height.toDp() })
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black.copy(alpha = opacity))
                .pointerInput(resizable, editMode) {
                    if (resizable && !editMode) {
                        detectTapGestures(onLongPress = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressNow()
                        })
                    }
                },
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val height = size.height
                        if (height > 0f) {
                            drawRect(
                                brush = fadeMask(height, ReadingLineTop.toPx()),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    }
                    .verticalScroll(scrollState, enabled = !editMode),
            ) {
                Text(
                    text = text,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = ReadingLineTop + 2.dp),
                    style = TextStyle(
                        color = Color.White,
                        fontFamily = Inter,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = fontSp.sp,
                        lineHeight = (fontSp * 1.38f).sp,
                        letterSpacing = (-0.005f).em,
                    ),
                    onTextLayout = { textHeightPx = it.size.height.toFloat() },
                )
                Spacer(Modifier.height(with(density) { shown.height.toDp() } * 0.8f))
            }

            AnimatedVisibility(visible = !editMode, enter = fadeIn(Motion.base()), exit = fadeOut(Motion.fast())) {
                ReadingLine(Modifier.padding(top = ReadingLineTop - 1.dp, start = 14.dp, end = 14.dp))
            }

            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(progress)
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.85f)),
            )

            AnimatedVisibility(visible = editMode, enter = fadeIn(Motion.base()), exit = fadeOut(Motion.fast())) {
                EditMoveLayer(
                    onDrag = { dx, dy ->
                        live = live.movedWithin(dx, dy, bounds)
                        onLiveRectNow(live)
                    },
                    onDragEnd = { onCommitNow(live) },
                    onDone = onEditDone,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (resizable) {
                val atStart = anchor == ResizeAnchor.RIGHT
                ResizeHandle(
                    atStart = atStart,
                    onDrag = { dx, dy ->
                        live = live.resizedWithin(dx, dy, anchor, bounds, minW, minH)
                        onLiveRectNow(live)
                    },
                    onDragEnd = { onCommitNow(live) },
                    modifier = Modifier.align(if (atStart) Alignment.BottomStart else Alignment.BottomEnd),
                )
            }
        }
    }
}

/** Text above this line has been read and fades out; read the line right under it. */
private val ReadingLineTop = 8.dp

@Composable
private fun ReadingLine(modifier: Modifier) {
    Canvas(modifier.fillMaxWidth().height(2.dp)) {
        drawLine(
            color = Faah.Record,
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = size.height,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())),
        )
    }
}

@Composable
private fun EditMoveLayer(
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    val onDragNow by rememberUpdatedState(onDrag)
    val onDragEndNow by rememberUpdatedState(onDragEnd)
    Box(
        modifier
            .background(Color.Black.copy(alpha = 0.35f))
            .drawBehind {
                val inset = 1.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.9f),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - 2 * inset, size.height - 2 * inset),
                    cornerRadius = CornerRadius(18.dp.toPx()),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx())),
                    ),
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, drag ->
                        change.consume()
                        onDragNow(drag.x, drag.y)
                    },
                    onDragEnd = { onDragEndNow() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LucideIcon(Ic.Move, null, tint = Color.White, size = 16.dp)
                Text("Arraste para mover", style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Color.White)
            }
            Box(
                Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .clickable(onClick = onDone)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Concluir", style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Faah.Ink)
            }
        }
    }
}

/** An L-shaped grip in the box's bottom corner; dragging it changes width and height. */
@Composable
private fun ResizeHandle(
    atStart: Boolean,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier,
) {
    val onDragNow by rememberUpdatedState(onDrag)
    val onDragEndNow by rememberUpdatedState(onDragEnd)
    Box(
        modifier
            .size(48.dp)
            .semantics { contentDescription = "Redimensionar a caixa" }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, drag ->
                        change.consume()
                        onDragNow(drag.x, drag.y)
                    },
                    onDragEnd = { onDragEndNow() },
                    onDragCancel = { onDragEndNow() },
                )
            },
    ) {
        Canvas(
            Modifier
                .align(if (atStart) Alignment.BottomStart else Alignment.BottomEnd)
                .padding(11.dp)
                .size(16.dp),
        ) {
            val path = Path().apply {
                if (atStart) {
                    moveTo(0f, 0f)
                    lineTo(0f, size.height)
                    lineTo(size.width, size.height)
                } else {
                    moveTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                }
            }
            drawPath(
                path,
                Color.White.copy(alpha = 0.9f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private fun fadeMask(height: Float, edgePx: Float): Brush {
    val edge = (edgePx / height).coerceIn(0f, 0.59f)
    return Brush.verticalGradient(
        0f to Color.Transparent,
        edge to Color.Black,
        0.6f to Color.Black,
        1f to Color.Black.copy(alpha = 0.3f),
        startY = 0f,
        endY = height,
    )
}

private fun Rect.movedWithin(dx: Float, dy: Float, bounds: Rect): Rect {
    val left = (left + dx).coerceIn(bounds.left, max(bounds.left, bounds.right - width))
    val top = (top + dy).coerceIn(bounds.top, max(bounds.top, bounds.bottom - height))
    return Rect(left, top, left + width, top + height)
}

private fun Rect.resizedWithin(
    dx: Float,
    dy: Float,
    anchor: ResizeAnchor,
    bounds: Rect,
    minW: Float,
    minH: Float,
): Rect {
    val maxH = max(0f, bounds.bottom - top)
    val h = (height + dy).coerceIn(minOf(minH, maxH), maxH)
    val (newLeft, newRight) = when (anchor) {
        ResizeAnchor.LEFT -> {
            val maxW = max(0f, bounds.right - left)
            left to left + (width + dx).coerceIn(minOf(minW, maxW), maxW)
        }
        ResizeAnchor.RIGHT -> {
            val maxW = max(0f, right - bounds.left)
            right - (width - dx).coerceIn(minOf(minW, maxW), maxW) to right
        }
        ResizeAnchor.CENTER -> {
            val half = minOf(center.x - bounds.left, bounds.right - center.x)
            val w = (width + 2 * dx).coerceIn(minOf(minW, 2 * half), 2 * half)
            center.x - w / 2 to center.x + w / 2
        }
    }
    return Rect(newLeft, top, newRight, top + h)
}
