package com.faah.recorder.ui.review

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import java.io.File
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.produceState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import android.media.MediaMetadataRetriever
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.faah.recorder.app
import com.faah.recorder.data.Take
import com.faah.recorder.data.formatClock
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.editor.ConfirmSheet
import com.faah.recorder.ui.editor.GALLERY_SAVE_FAILED
import com.faah.recorder.ui.editor.TOAST_MS
import com.faah.recorder.ui.editor.ToastMessage
import com.faah.recorder.ui.editor.ToastPill
import com.faah.recorder.ui.editor.saveTakeToGallery
import com.faah.recorder.ui.editor.savedMessage
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.ui.theme.Motion
import com.faah.recorder.ui.theme.pressScale
import com.faah.recorder.util.VideoExport
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEFAULT_ASPECT = 9f / 16f
private const val CONTROLS_HIDE_MS = 2_500L
private const val STAGGER_MS = 40L
private const val BREATH_SCALE = 1.06f
private const val BREATH_PAUSE_MS = 600L
private val TRACK_HEIGHT = 3.dp
private val UnplayedTrack = Color.White.copy(alpha = 0.3f)
private val ClockStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 12.sp,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
)

@UnstableApi
@Composable
fun TakeReviewScreen(scriptId: String, takeId: String, fresh: Boolean, onBack: () -> Unit, onRecordAgain: () -> Unit) {
    val app = LocalContext.current.app
    val initial = remember(scriptId) { app.scripts.get(scriptId) }
    val flow = remember(scriptId) { app.scripts.observe(scriptId) }
    val script by flow.collectAsStateWithLifecycle(initial)
    val current = script

    LaunchedEffect(current == null) {
        if (current == null) onBack()
    }
    // A missing take means "Apagar e regravar" already navigated away, so there is nothing to show.
    val take = current?.takes?.firstOrNull { it.id == takeId }

    Scaffold(containerColor = Faah.Ink, contentWindowInsets = WindowInsets(0)) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            if (current != null && take != null) {
                ReviewContent(
                    scriptId = scriptId,
                    scriptTitle = current.displayTitle,
                    take = take,
                    fresh = fresh,
                    onBack = onBack,
                    onRecordAgain = onRecordAgain,
                )
            }
        }
    }
}

@UnstableApi
@Composable
private fun ReviewContent(
    scriptId: String,
    scriptTitle: String,
    take: Take,
    fresh: Boolean,
    onBack: () -> Unit,
    onRecordAgain: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val file = remember(scriptId, take.id) { app.scripts.takeFile(scriptId, take) }

    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
            playWhenReady = fresh
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }

    var aspect by remember(player) { mutableFloatStateOf(player.videoSize.displayAspect()) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                aspect = videoSize.displayAspect()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    var saving by remember { mutableStateOf(false) }
    var confirmRedo by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<ToastMessage?>(null) }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(TOAST_MS)
            toast = null
        }
    }

    fun save() {
        if (take.isInGallery || saving) return
        saving = true
        scope.launch {
            val saved = saveTakeToGallery(context, app.scripts, scriptId, scriptTitle, take)
            saving = false
            toast = ToastMessage(if (saved) savedMessage(take) else GALLERY_SAVE_FAILED)
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        ReviewHeader(
            title = if (fresh) "Gravação salva" else take.label,
            subtitle = "$scriptTitle · ${take.label} · ${formatClock(take.durationMs)}",
            onBack = onBack,
        )
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.aspectRatio(aspect).clip(RoundedCornerShape(20.dp)).background(Faah.SurfaceHigh)) {
                if (take.isAudio) {
                    AudioCard(player = player, label = take.label)
                } else {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                setUseController(false)
                                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                setShowNextButton(false)
                                setShowPreviousButton(false)
                                setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT)
                                setPlayer(player)
                            }
                        },
                        update = { view -> view.setPlayer(player) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    VideoPoster(file = file, player = player)
                }
                VideoControls(player = player, fallbackDurationMs = take.durationMs, alwaysVisible = take.isAudio)
                toast?.let {
                    ToastPill(it.text, Modifier.align(Alignment.TopCenter).padding(start = 16.dp, top = 12.dp, end = 16.dp))
                }
            }
        }
        ReviewActions(
            saved = take.isInGallery,
            saving = saving,
            audio = take.isAudio,
            entering = fresh,
            onShare = { VideoExport.share(context, file) },
            onSave = ::save,
            onRecordAgain = onRecordAgain,
            onAskDelete = { confirmRedo = true },
        )
    }

    if (confirmRedo) {
        ConfirmSheet(
            title = "Apagar este take e regravar?",
            text = if (take.isAudio) {
                "A gravação sai do celular e a tela abre de novo, com o texto no começo."
            } else {
                "O vídeo sai do celular e a câmera abre de novo, com o texto no começo."
            },
            confirmLabel = "Apagar e regravar",
            onConfirm = {
                player.stop()
                app.scripts.deleteTake(scriptId, take.id)
                onRecordAgain()
            },
            onDismiss = { confirmRedo = false },
        )
    }
}

/**
 * A voice take has no picture, so the card shows the microphone instead. It breathes while the take plays
 * and holds still when paused or ended.
 */
@Composable
private fun AudioCard(player: ExoPlayer, label: String) {
    var playing by remember(player) { mutableStateOf(player.isPlaying) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val breath = remember { Animatable(1f) }
    LaunchedEffect(playing) {
        if (playing) {
            while (true) {
                breath.animateTo(BREATH_SCALE, Motion.settle<Float>())
                breath.animateTo(1f, Motion.settle<Float>())
                delay(BREATH_PAUSE_MS)
            }
        } else {
            breath.animateTo(1f, Motion.settle<Float>())
        }
    }
    // The microphone sits in the upper part of the card, clear of the transport drawn over the middle.
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(132.dp)
                .graphicsLayer {
                    scaleX = breath.value
                    scaleY = breath.value
                }
                .clip(CircleShape)
                .background(Faah.Chip),
            contentAlignment = Alignment.Center,
        ) {
            LucideIcon(Ic.Mic, null, size = 56.dp, tint = Faah.Text)
        }
        Spacer(Modifier.height(16.dp))
        Text(label, style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = Faah.Text)
        Spacer(Modifier.weight(6f))
    }
}

/**
 * Transport drawn over the picture: centre play, pause or replay, -5 s and +15 s, and a scrubber.
 * Controls are visible while paused or ended. While playing they hide 2.5 s after the last touch,
 * and never during a drag. A voice take has nothing to look at, so its controls stay up ([alwaysVisible]).
 */
@UnstableApi
@Composable
private fun BoxScope.VideoControls(player: ExoPlayer, fallbackDurationMs: Long, alwaysVisible: Boolean) {
    var isPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    var ended by remember(player) { mutableStateOf(false) }
    var playerDurationMs by remember(player) { mutableLongStateOf(0L) }
    var positionMs by remember(player) { mutableLongStateOf(0L) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    // Bumped on every touch, so the auto-hide timer restarts from the last interaction.
    var interactions by remember { mutableIntStateOf(0) }

    val duration = playerDurationMs.takeIf { it > 0 } ?: fallbackDurationMs
    val centerShown = !isPlaying || controlsVisible

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                isPlaying = player.isPlaying
                val nowEnded = player.playbackState == Player.STATE_ENDED
                if (nowEnded && !ended) controlsVisible = true
                ended = nowEnded
                player.duration.takeIf { it > 0 }?.let { playerDurationMs = it }
                if (!player.isPlaying && !scrubbing) positionMs = player.currentPosition
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Read the clock once per display frame while playing, so the scrubber moves smoothly
    // instead of stepping once a second.
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            withFrameMillis { if (!scrubbing) positionMs = player.currentPosition }
        }
    }

    LaunchedEffect(isPlaying, controlsVisible, interactions, scrubbing) {
        if (isPlaying && controlsVisible && !scrubbing && !alwaysVisible) {
            delay(CONTROLS_HIDE_MS)
            controlsVisible = false
        }
    }

    // Seeks follow the finger. Keyed on the value, so at most one seek is issued per frame.
    LaunchedEffect(scrubMs) {
        if (scrubbing) player.seekTo(scrubMs)
    }

    // Enter fast, exit a little quicker: the controls get out of the way once the user has moved on.
    val chromeAlpha by animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = if (controlsVisible) Motion.fast<Float>() else Motion.press<Float>(),
        label = "chrome-alpha",
    )
    val centerAlpha by animateFloatAsState(
        targetValue = if (centerShown) 1f else 0f,
        animationSpec = if (centerShown) Motion.fast<Float>() else Motion.press<Float>(),
        label = "center-alpha",
    )

    fun reveal() {
        controlsVisible = true
        interactions++
    }

    fun togglePlayback() {
        reveal()
        when {
            ended -> {
                player.seekTo(0L)
                player.play()
            }
            player.isPlaying -> player.pause()
            else -> player.play()
        }
    }

    fun skip(deltaMs: Long) {
        val max = if (duration > 0) duration else Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, max)
        player.seekTo(target)
        positionMs = target
        reveal()
    }

    val fractionToMs: (Float) -> Long = { fraction -> (fraction * duration).toLong() }
    val progress: () -> Float = {
        if (duration > 0) (if (scrubbing) scrubMs else positionMs).toFloat() / duration else 0f
    }
    val elapsedLabel by remember {
        derivedStateOf { formatClock(if (scrubbing) scrubMs else positionMs) }
    }
    val centerGlyph = when {
        ended -> Ic.Rotate
        isPlaying -> Ic.Pause
        else -> Ic.Play
    }
    val centerLabel = when {
        ended -> "Assistir de novo"
        isPlaying -> "Pausar"
        else -> "Reproduzir"
    }

    // Catches taps on the picture. Every control below consumes its own events, so a tap on a button
    // or on the track never also reaches this one.
    if (!alwaysVisible) {
        Box(
            Modifier.matchParentSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                controlsVisible = !controlsVisible
                interactions++
            },
        )
    }

    Row(
        Modifier.align(Alignment.Center),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkipButton(
            forward = false,
            seconds = 5,
            visibility = chromeAlpha,
            enabled = controlsVisible,
            onClick = { skip(-5_000L) },
        )
        CenterButton(
            glyph = centerGlyph,
            label = centerLabel,
            visibility = centerAlpha,
            enabled = centerShown,
            onClick = { togglePlayback() },
        )
        SkipButton(
            forward = true,
            seconds = 15,
            visibility = chromeAlpha,
            enabled = controlsVisible,
            onClick = { skip(15_000L) },
        )
    }

    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .graphicsLayer { alpha = chromeAlpha }
            .background(Brush.verticalGradient(listOf(Color.Transparent, Faah.Scrim)))
            .padding(start = 16.dp, top = 32.dp, end = 16.dp, bottom = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(elapsedLabel, style = ClockStyle, color = Faah.Text)
            Text(formatClock(duration), style = ClockStyle, color = Faah.Muted)
        }
        Scrubber(
            enabled = controlsVisible,
            dragging = scrubbing,
            progress = progress,
            onDragStart = { fraction ->
                // Keyframe seeks while dragging keep the picture under the thumb; the release seek is exact.
                player.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                scrubMs = fractionToMs(fraction)
                scrubbing = true
            },
            onDrag = { fraction -> scrubMs = fractionToMs(fraction) },
            onDragEnd = { fraction ->
                val ms = fractionToMs(fraction)
                scrubbing = false
                scrubMs = ms
                player.setSeekParameters(SeekParameters.EXACT)
                player.seekTo(ms)
                positionMs = ms
                interactions++
            },
            modifier = Modifier.fillMaxWidth().height(28.dp),
        )
    }
}

/**
 * A thin track with a thumb. The whole strip is the touch target. The thumb is placed under the
 * finger at its exact x, so dragging stays 1:1 with the finger.
 */
@Composable
private fun Scrubber(
    enabled: Boolean,
    dragging: Boolean,
    progress: () -> Float,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val thumbRadius by animateDpAsState(
        targetValue = if (dragging) 7.dp else 5.dp,
        animationSpec = Motion.settle<Dp>(),
        label = "scrub-thumb",
    )

    Canvas(
        modifier
            .then(
                if (enabled) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            fun fractionOf(x: Float) = (x / size.width).coerceIn(0f, 1f)
                            var fraction = fractionOf(down.position.x)
                            currentOnDragStart(fraction)
                            var pressed = true
                            while (pressed) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                pressed = change.pressed
                                change.consume()
                                fraction = fractionOf(change.position.x)
                                if (pressed) currentOnDrag(fraction)
                            }
                            currentOnDragEnd(fraction)
                        }
                    }
                } else {
                    Modifier
                },
            )
            .semantics { contentDescription = "Posição do vídeo" },
    ) {
        val fraction = progress().coerceIn(0f, 1f)
        val x = fraction * size.width
        val trackHeight = TRACK_HEIGHT.toPx()
        val top = size.height / 2f - trackHeight / 2f
        drawRoundRect(
            color = UnplayedTrack,
            topLeft = Offset(0f, top),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
        )
        drawRoundRect(
            color = Faah.Text,
            topLeft = Offset(0f, top),
            size = Size(x, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
        )
        drawCircle(color = Faah.Text, radius = thumbRadius.toPx(), center = Offset(x, size.height / 2f))
    }
}

@Composable
private fun CenterButton(glyph: Int, label: String, visibility: Float, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(64.dp)
            .graphicsLayer { alpha = visibility }
            .pressScale(source)
            .clip(CircleShape)
            .background(Faah.Text)
            .then(if (enabled) Modifier.clickable(interactionSource = source, indication = null, onClick = onClick) else Modifier)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = glyph, animationSpec = Motion.fast<Float>(), label = "center-glyph") { icon ->
            // The play triangle sits left of the optical centre, so it is nudged right.
            LucideIcon(
                icon,
                null,
                modifier = Modifier.offset(x = if (icon == Ic.Play) 2.dp else 0.dp),
                size = 28.dp,
                tint = Faah.Ink,
            )
        }
    }
}

@Composable
private fun SkipButton(forward: Boolean, seconds: Int, visibility: Float, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val description = if (forward) "Avançar $seconds segundos" else "Voltar $seconds segundos"
    Box(
        Modifier
            .size(48.dp)
            .graphicsLayer { alpha = visibility }
            .pressScale(source)
            .clip(CircleShape)
            .background(Faah.Scrim)
            .then(if (enabled) Modifier.clickable(interactionSource = source, indication = null, onClick = onClick) else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        LucideIcon(
            Ic.Rotate,
            null,
            modifier = Modifier.graphicsLayer { scaleX = if (forward) -1f else 1f },
            size = 26.dp,
            tint = Faah.Text,
        )
        Text(seconds.toString(), style = ClockStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold), color = Faah.Text)
    }
}

@Composable
private fun ReviewHeader(title: String, subtitle: String, onBack: () -> Unit) {
    val backSource = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(44.dp).pressScale(backSource),
            interactionSource = backSource,
        ) {
            LucideIcon(Ic.Back, "Voltar ao roteiro", size = 22.dp, tint = Faah.Text)
        }
        Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = Faah.Text)
            Text(
                subtitle,
                style = TextStyle(fontFamily = Inter, fontSize = 13.sp, textAlign = TextAlign.Center),
                color = Faah.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.size(44.dp))
    }
}

@Composable
private fun ReviewActions(
    saved: Boolean,
    saving: Boolean,
    audio: Boolean,
    entering: Boolean,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onRecordAgain: () -> Unit,
    onAskDelete: () -> Unit,
) {
    val labelStyle = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    val shareSource = remember { MutableInteractionSource() }
    val saveSource = remember { MutableInteractionSource() }
    val recordSource = remember { MutableInteractionSource() }
    val deleteSource = remember { MutableInteractionSource() }
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onShare,
                modifier = Modifier.weight(1f).height(52.dp).staggerIn(0, entering).pressScale(shareSource),
                interactionSource = shareSource,
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Faah.Text, contentColor = Faah.Ink),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                LucideIcon(Ic.Share, null, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                Text("Compartilhar", style = labelStyle, maxLines = 1)
            }
            Button(
                onClick = onSave,
                enabled = !saved && !saving,
                modifier = Modifier.weight(1f).height(52.dp).staggerIn(1, entering).pressScale(saveSource),
                interactionSource = saveSource,
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Faah.SurfaceHigh,
                    contentColor = Faah.Text,
                    disabledContainerColor = Faah.SurfaceHigh,
                    disabledContentColor = Faah.Text,
                ),
                border = BorderStroke(1.dp, Faah.ChipActive),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                SaveLabel(saved = saved, audio = audio, style = labelStyle)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(
                onClick = onRecordAgain,
                modifier = Modifier.weight(1f).height(48.dp).staggerIn(2, entering).pressScale(recordSource),
                interactionSource = recordSource,
                colors = ButtonDefaults.textButtonColors(contentColor = Faah.Text),
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) {
                LucideIcon(Ic.Video, null, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                Text("Gravar outro take", style = labelStyle, maxLines = 1)
            }
            TextButton(
                onClick = onAskDelete,
                modifier = Modifier.weight(1f).height(48.dp).staggerIn(3, entering).pressScale(deleteSource),
                interactionSource = deleteSource,
                colors = ButtonDefaults.textButtonColors(contentColor = Faah.DangerText),
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) {
                LucideIcon(Ic.Trash, null, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                Text("Apagar e regravar", style = labelStyle, maxLines = 1)
            }
        }
    }
}

/**
 * "Salvar" and "Salvo" swap with a short fade and a small rise. The check mark grows in from 0.8
 * rather than from nothing, so it reads as a stamp landing.
 */
@Composable
private fun SaveLabel(saved: Boolean, audio: Boolean, style: TextStyle) {
    val place = if (audio) "no celular" else "na galeria"
    val checkScale = animateFloatAsState(
        targetValue = if (saved) 1f else 0.8f,
        animationSpec = Motion.fast<Float>(),
        label = "check-scale",
    )
    AnimatedContent(
        targetState = saved,
        transitionSpec = {
            (fadeIn(Motion.fast<Float>()) + slideInVertically(Motion.fast<IntOffset>()) { it / 3 }) togetherWith
                (fadeOut(Motion.press<Float>()) + slideOutVertically(Motion.press<IntOffset>()) { -it / 3 })
        },
        label = "save-label",
    ) { isSaved ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isSaved) {
                LucideIcon(
                    Ic.Check,
                    null,
                    modifier = Modifier.graphicsLayer {
                        scaleX = checkScale.value
                        scaleY = checkScale.value
                    },
                    size = 18.dp,
                )
            } else {
                LucideIcon(Ic.Download, null, size = 18.dp)
            }
            Spacer(Modifier.width(6.dp))
            Text(if (isSaved) "Salvo $place" else "Salvar $place", style = style, maxLines = 1)
        }
    }
}

/**
 * Fresh takes only: each action fades in and rises 8 dp, [STAGGER_MS] after the one before it.
 * Opening an old take skips this. Input is never gated, so a tap during the stagger still works.
 */
private fun Modifier.staggerIn(index: Int, enabled: Boolean): Modifier = composed {
    val progress = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (enabled) {
            delay(index * STAGGER_MS)
            progress.animateTo(1f, Motion.base<Float>())
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 8.dp.toPx()
    }
}

/** Same formula as Media3's PlayerView, which already receives rotated sizes. */
private fun VideoSize.displayAspect(): Float =
    if (width <= 0 || height <= 0) DEFAULT_ASPECT else width * pixelWidthHeightRatio / height

/**
 * The take's first frame, shown over the video until playback starts or the user seeks. Some
 * devices report the first frame as rendered while paused yet keep the surface black, so the
 * poster stays until frames are certainly moving.
 */
@UnstableApi
@Composable
private fun VideoPoster(file: File, player: ExoPlayer) {
    val poster by produceState<ImageBitmap?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                MediaMetadataRetriever().use { retriever ->
                    retriever.setDataSource(file.path)
                    retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 1280)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    var started by remember(player) { mutableStateOf(player.isPlaying || player.currentPosition > 0L) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) started = true
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) started = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val image = poster ?: return
    AnimatedVisibility(visible = !started, enter = fadeIn(Motion.fast()), exit = fadeOut(Motion.fast())) {
        Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}
