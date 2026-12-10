package com.faah.recorder.ui.record

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.net.Uri
import android.provider.Settings
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faah.recorder.app
import com.faah.recorder.camera.CameraCapabilities
import com.faah.recorder.camera.CameraEngine
import com.faah.recorder.camera.RecResult
import com.faah.recorder.camera.RecState
import com.faah.recorder.camera.isActive
import com.faah.recorder.camera.resolve
import com.faah.recorder.data.BoxFrac
import com.faah.recorder.data.PrompterSettings
import com.faah.recorder.data.RecordOrientation
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val EMPTY_SCRIPT = "Roteiro vazio. Volte e escreva o seu texto."

@Composable
fun RecordScreen(scriptId: String, onBack: () -> Unit, onTakeSaved: (takeId: String) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val activity = LocalActivity.current
    val window = activity?.window
    val view = LocalView.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val script by remember(scriptId) { app.scripts.observe(scriptId) }.collectAsStateWithLifecycle(initialValue = null)
    val prompter by app.settings.prompter.collectAsStateWithLifecycle()
    val cameraSettings by app.settings.camera.collectAsStateWithLifecycle()
    val body = script?.body.orEmpty()

    val engine = remember { CameraEngine(context) }
    DisposableEffect(engine) { onDispose { engine.close() } }
    val recState = engine.state.collectAsStateWithLifecycle().value
    val caps by engine.capabilities.collectAsStateWithLifecycle()
    val effectsAvailable by engine.effectsAvailable.collectAsStateWithLifecycle()

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    var hasCamera by remember { mutableStateOf(context.hasPermission(Manifest.permission.CAMERA)) }
    var hasMic by remember { mutableStateOf(context.hasPermission(Manifest.permission.RECORD_AUDIO)) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasCamera = context.hasPermission(Manifest.permission.CAMERA)
        hasMic = context.hasPermission(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(Unit) {
        permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasCamera = context.hasPermission(Manifest.permission.CAMERA)
        hasMic = context.hasPermission(Manifest.permission.RECORD_AUDIO)
    }

    var note by remember { mutableStateOf<Note?>(null) }
    val say: (String) -> Unit = { note = Note(it) }
    LaunchedEffect(note) {
        if (note != null) {
            delay(2200)
            note = null
        }
    }
    LaunchedEffect(engine) { engine.messages.collect { say(it) } }

    val rotation = rememberDisplayRotation()
    val currentRotation by rememberUpdatedState(rotation)
    LaunchedEffect(hasCamera) { if (hasCamera) engine.loadCapabilities() }
    val resolved = remember(cameraSettings, caps) { caps?.let { cameraSettings.resolve(it) } }
    LaunchedEffect(resolved?.bind, caps, hasCamera) {
        val target = resolved ?: return@LaunchedEffect
        if (hasCamera && !engine.state.value.isActive) {
            engine.bind(lifecycleOwner, previewView.surfaceProvider, target.bind, currentRotation)
        }
    }
    LaunchedEffect(resolved?.live) { resolved?.live?.let(engine::applyLive) }
    LaunchedEffect(rotation) { engine.setRotation(rotation) }

    val mirror = landscape && rotation == Surface.ROTATION_270
    val dockAtStart = mirror

    val active = recState.isActive
    LaunchedEffect(active, prompter.orientation) {
        activity?.requestedOrientation = when {
            active -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
            prompter.orientation == RecordOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    DisposableEffect(activity) {
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }

    DisposableEffect(window) {
        val w = window ?: return@DisposableEffect onDispose {}
        val previousCutoutMode = w.attributes.layoutInDisplayCutoutMode
        w.attributes = w.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        val controller = WindowCompat.getInsetsController(w, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            w.attributes = w.attributes.apply { layoutInDisplayCutoutMode = previousCutoutMode }
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val cutout = WindowInsets.displayCutout
    val cutoutTop = cutout.getTop(density)
    val cutoutLeft = cutout.getLeft(density, layoutDirection)
    val cutoutRight = cutout.getRight(density, layoutDirection)

    var screenPx by remember { mutableStateOf(IntSize.Zero) }
    val screen = Size(screenPx.width.toFloat(), screenPx.height.toFloat())
    var dockSize by remember { mutableStateOf(IntSize.Zero) }
    var controlsSize by remember { mutableStateOf(IntSize.Zero) }
    var editMode by remember { mutableStateOf(false) }
    var sheetOpen by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    var autoScroll by remember { mutableStateOf(false) }
    var resumeAfterPause by remember { mutableStateOf(false) }
    var previousState by remember { mutableStateOf<RecState>(RecState.Idle) }
    val scrollState = rememberScrollState()
    LaunchedEffect(recState::class) {
        val from = previousState
        previousState = recState
        // Only a real start buzzes; resuming after a pause stays quiet.
        if (recState is RecState.Recording && (from is RecState.Idle || from is RecState.Countdown)) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        when (recState) {
            is RecState.Recording -> autoScroll = body.isNotBlank() && (
                if (from is RecState.Paused) resumeAfterPause else prompter.scrollWithRecording
                )
            is RecState.Paused -> {
                if (from is RecState.Recording) resumeAfterPause = autoScroll
                autoScroll = false
            }
            is RecState.Countdown -> Unit
            is RecState.Idle, is RecState.Finalizing -> autoScroll = false
        }
    }

    val mainExecutor = ContextCompat.getMainExecutor(context)
    val toggleScroll: () -> Unit = {
        if (autoScroll) {
            autoScroll = false
        } else if (body.isNotBlank()) {
            scope.launch {
                if (scrollState.maxValue > 0 && scrollState.value >= scrollState.maxValue) scrollState.scrollTo(0)
                autoScroll = true
            }
        }
    }
    val discard: () -> Unit = {
        val current = engine.state.value
        if (current !is RecState.Finalizing) {
            if (current is RecState.Idle) say("Texto de volta ao começo") else {
                if (current.isActive) haptics.performHapticFeedback(HapticFeedbackType.Reject)
                engine.discard()
                say("Take descartado. Texto de volta ao começo.")
            }
            autoScroll = false
            scope.launch { scrollState.animateScrollTo(0) }
        }
    }
    val record: () -> Unit = {
        if (engine.state.value is RecState.Idle) {
            editMode = false
            engine.startRecording(
                app.scripts.newTakeFile(scriptId),
                prompter.countdownSec,
                withAudio = hasMic,
            ) { result ->
                mainExecutor.execute {
                    when (result) {
                        is RecResult.Saved -> {
                            // addTake throws if the script was deleted while recording; drop the orphaned file instead.
                            if (app.scripts.get(scriptId) == null) {
                                result.file.delete()
                                onBack()
                            } else {
                                val take = app.scripts.addTake(scriptId, result.file, result.durationMs)
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                onTakeSaved(take.id)
                            }
                        }
                        is RecResult.Failed -> say(result.message)
                        RecResult.Discarded -> Unit
                    }
                }
            }
        }
    }
    val requestLeave: () -> Unit = {
        when (engine.state.value) {
            is RecState.Recording, is RecState.Paused -> confirmLeave = true
            is RecState.Finalizing -> Unit
            else -> onBack()
        }
    }
    BackHandler(enabled = recState.isActive || recState is RecState.Finalizing) {
        if (engine.state.value.isActive) confirmLeave = true
    }

    val stored = if (landscape) prompter.landscapeBox else prompter.portraitBox
    val defaultRect = with(density) {
        if (landscape) {
            val inset = (if (mirror) cutoutRight else cutoutLeft) + 8.dp.toPx()
            val w = screen.width * 0.5f
            val left = if (mirror) screen.width - inset - w else inset
            Rect(left, screen.height * 0.12f, left + w, screen.height * 0.76f)
        } else {
            val top = if (cutoutTop > 0) cutoutTop + 2.dp.toPx() else 32.dp.toPx()
            Rect(screen.width * 0.03f, top, screen.width * 0.97f, top + screen.height * 0.30f)
        }
    }
    val boxRect = (stored?.toRect(screen, mirror) ?: defaultRect).clampedTo(screen)
    var liveBox by remember(boxRect) { mutableStateOf<Rect?>(null) }
    val boxBounds = with(density) {
        val reserve = controlsSize.height + 16.dp.toPx()
        when {
            !landscape -> Rect(0f, 0f, screen.width, screen.height - dockSize.height - reserve)
            dockAtStart -> Rect(dockSize.width.toFloat(), 0f, screen.width, screen.height - reserve)
            else -> Rect(0f, 0f, screen.width - dockSize.width, screen.height - reserve)
        }
    }
    val commitBox: (Rect) -> Unit = { rect ->
        val frac = rect.toBoxFrac(screen, mirror)
        app.settings.updatePrompter { if (landscape) it.copy(landscapeBox = frac) else it.copy(portraitBox = frac) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { screenPx = it },
    ) {
        if (!hasCamera) {
            CameraRequired(
                onBack = onBack,
                onOpenSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                },
            )
        } else {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            CameraOverlays(
                settings = cameraSettings,
                previewAspect = if (screenPx.height > 0) screen.width / screen.height else 9f / 16f,
                modifier = Modifier.fillMaxSize(),
            )
            FocusLayer(previewView = previewView, engine = engine, modifier = Modifier.fillMaxSize())

            if (screenPx.width > 0) {
                TeleprompterBox(
                    text = if (body.isBlank()) EMPTY_SCRIPT else body,
                    rectPx = boxRect,
                    bounds = boxBounds,
                    anchor = when {
                        !landscape -> ResizeAnchor.CENTER
                        mirror -> ResizeAnchor.RIGHT
                        else -> ResizeAnchor.LEFT
                    },
                    resizable = recState is RecState.Idle,
                    fontSp = prompter.fontSp,
                    opacity = prompter.boxOpacity,
                    scrollState = scrollState,
                    autoScroll = autoScroll,
                    wpm = prompter.wpm,
                    editMode = editMode,
                    onAutoScrollEnded = {
                        autoScroll = false
                        say("Fim do roteiro")
                    },
                    onLiveRect = { liveBox = it },
                    onCommit = commitBox,
                    onLongPress = {
                        editMode = true
                        say("Arraste a caixa para mover. Toque em Concluir.")
                    },
                    onEditDone = { editMode = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            AnimatedVisibility(
                visible = screenPx.width > 0 && !editMode,
                modifier = Modifier
                    .onSizeChanged { controlsSize = it }
                    .offset { controlsOffset(liveBox ?: boxRect, screen, controlsSize, dockSize, landscape, dockAtStart, 8.dp.toPx()) },
                enter = fadeIn(Motion.base()),
                exit = fadeOut(Motion.fast()),
            ) {
                PrompterControls(
                    scrolling = autoScroll,
                    wpm = prompter.wpm,
                    fontSp = prompter.fontSp,
                    onToggleScroll = toggleScroll,
                    onWpmStep = { step ->
                        app.settings.updatePrompter {
                            it.copy(wpm = (it.wpm + step * PrompterSettings.WPM_STEP).coerceIn(PrompterSettings.WPM_RANGE))
                        }
                    },
                    onFontStep = { step ->
                        app.settings.updatePrompter {
                            it.copy(fontSp = (it.fontSp + step * PrompterSettings.FONT_STEP).coerceIn(PrompterSettings.FONT_RANGE))
                        }
                    },
                )
            }

            val gap = with(density) { 6.dp.roundToPx() }
            val statusModifier = if (landscape) {
                Modifier
                    .align(if (dockAtStart) Alignment.TopStart else Alignment.TopEnd)
                    .offset {
                        val x = if (dockAtStart) dockSize.width + gap else -(dockSize.width + gap)
                        IntOffset(x, 14.dp.roundToPx())
                    }
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, -(dockSize.height + gap)) }
            }
            // The pills rise from the dock side while they fade. The timer keeps its last state so it fades with its final clock.
            val pillGap = with(density) { 8.dp.roundToPx() }
            val pillSlide = if (landscape) -pillGap else pillGap
            val pillEnter = fadeIn(Motion.fast()) + slideInVertically(Motion.fast()) { pillSlide }
            val pillExit = fadeOut(Motion.fast()) + slideOutVertically(Motion.fast()) { pillSlide }
            var activeState by remember { mutableStateOf<RecState>(RecState.Idle) }
            if (recState.isActive) activeState = recState
            AnimatedVisibility(visible = recState.isActive, modifier = statusModifier, enter = pillEnter, exit = pillExit) {
                RecTimer(state = activeState)
            }
            AnimatedVisibility(
                visible = !recState.isActive && !hasMic,
                modifier = statusModifier,
                enter = pillEnter,
                exit = pillExit,
            ) {
                NoMicChip()
            }

            RecordDock(
                landscape = landscape,
                dockAtStart = dockAtStart,
                state = recState,
                onBack = requestLeave,
                onDiscard = discard,
                onRecord = record,
                onStop = { engine.stop() },
                onTogglePause = { engine.togglePause() },
                onOpenSettings = { sheetOpen = true },
                modifier = Modifier.onSizeChanged { dockSize = it },
            )

            val toastModifier = if (landscape) {
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset {
                        val x = if (dockAtStart) dockSize.width / 2 else -dockSize.width / 2
                        IntOffset(x, -24.dp.roundToPx())
                    }
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, -(dockSize.height + 24.dp.roundToPx())) }
            }
            // A new note replaces the old one; the old note leaves faster than the new one arrives.
            val noteGap = with(density) { 8.dp.roundToPx() }
            AnimatedContent(
                targetState = note,
                modifier = toastModifier,
                transitionSpec = {
                    val exit = fadeOut(Motion.fast()) + slideOutVertically(Motion.fast()) { noteGap } + scaleOut(Motion.fast(), targetScale = 0.96f)
                    if (targetState == null) {
                        EnterTransition.None togetherWith exit
                    } else {
                        (fadeIn(Motion.base()) + slideInVertically(Motion.base()) { noteGap } + scaleIn(Motion.base(), initialScale = 0.96f)) togetherWith exit
                    }
                },
                label = "note",
            ) { current ->
                if (current != null) NoteBubble(current.text, Modifier)
            }

            // Holds the last digit, so the overlay can fade out while it still shows it.
            val countdown = recState as? RecState.Countdown
            var countdownDigit by remember { mutableIntStateOf(0) }
            countdown?.let { countdownDigit = it.remaining }
            AnimatedVisibility(visible = countdown != null, enter = fadeIn(Motion.base()), exit = fadeOut(Motion.fast())) {
                CountdownOverlay(remaining = countdownDigit)
            }
        }

        if (sheetOpen) {
            SettingsSheet(
                prompter = prompter,
                camera = cameraSettings,
                capabilities = caps ?: CameraCapabilities.MINIMAL,
                effectsAvailable = effectsAvailable,
                isRecording = recState.isActive,
                landscape = landscape,
                mirror = mirror,
                onPrompterChange = app.settings::updatePrompter,
                onCameraChange = { transform -> app.settings.updateCamera(transform) },
                onEditBox = {
                    sheetOpen = false
                    editMode = true
                    say("Arraste a caixa. Use o canto para mudar o tamanho.")
                },
                onResetBox = {
                    sheetOpen = false
                    app.settings.updatePrompter {
                        if (landscape) it.copy(landscapeBox = null) else it.copy(portraitBox = null)
                    }
                    say("Caixa de volta para perto da câmera")
                },
                onDismiss = { sheetOpen = false },
            )
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            containerColor = Faah.SurfaceHigh,
            title = {
                Text(
                    "Gravação em andamento",
                    style = TextStyle(fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.Bold),
                    color = Faah.Text,
                )
            },
            text = {
                Text(
                    "Quer salvar o take até agora ou descartar?",
                    style = TextStyle(fontFamily = Inter, fontSize = 15.sp),
                    color = Faah.Muted,
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        confirmLeave = false
                        engine.stop()
                    }) {
                        Text("Salvar", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Faah.Text)
                    }
                    TextButton(onClick = {
                        confirmLeave = false
                        discard()
                    }) {
                        Text("Descartar", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Faah.DangerText)
                    }
                    TextButton(onClick = { confirmLeave = false }) {
                        Text("Continuar gravando", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Faah.Muted)
                    }
                }
            },
        )
    }
}

private class Note(val text: String)

private class FocusMark(val at: Offset, val locked: Boolean)

@Composable
private fun FocusLayer(previewView: PreviewView, engine: CameraEngine, modifier: Modifier) {
    var mark by remember { mutableStateOf<FocusMark?>(null) }
    val ringAlpha = remember { Animatable(0f) }
    LaunchedEffect(mark) {
        val current = mark ?: return@LaunchedEffect
        ringAlpha.snapTo(1f)
        if (!current.locked) {
            delay(900)
            ringAlpha.animateTo(0f, tween(400))
        }
    }
    val shown = mark
    Box(
        modifier.pointerInput(previewView, engine) {
            detectTapGestures(
                onTap = { at ->
                    engine.focusAt(previewView.meteringPointFactory.createPoint(at.x, at.y), lock = false)
                    mark = FocusMark(at, locked = false)
                },
                onLongPress = { at ->
                    engine.focusAt(previewView.meteringPointFactory.createPoint(at.x, at.y), lock = true)
                    mark = FocusMark(at, locked = true)
                },
            )
        },
    ) {
        if (shown != null) FocusRing(shown, ringAlpha)
    }
}

/** A 64 dp ring at the tap point; long press keeps it with a lock label until the next tap. */
@Composable
private fun FocusRing(mark: FocusMark, alpha: Animatable<Float, AnimationVector1D>) {
    val density = LocalDensity.current
    val ringHalf = with(density) { 32.dp.toPx() }
    val labelHalf = with(density) { 80.dp.toPx() }
    Box(
        Modifier
            .offset { IntOffset((mark.at.x - labelHalf).roundToInt(), (mark.at.y - ringHalf).roundToInt()) }
            .size(160.dp, 96.dp)
            .graphicsLayer { this.alpha = alpha.value },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.size(64.dp).border(2.dp, Color.White, CircleShape))
        if (mark.locked) {
            Text(
                "AE/AF travado",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                style = TextStyle(fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
}

@Composable
private fun NoteBubble(text: String, modifier: Modifier) {
    Box(
        modifier
            .widthIn(max = 300.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Faah.Text)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
            color = Faah.Ink,
        )
    }
}

@Composable
private fun CountdownOverlay(remaining: Int) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.25f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedContent(
            targetState = remaining,
            transitionSpec = {
                (fadeIn(Motion.base()) + scaleIn(Motion.base(), initialScale = 1.15f)) togetherWith fadeOut(Motion.fast())
            },
            contentAlignment = Alignment.Center,
            label = "countdown-digit",
        ) { digit ->
            Text(
                digit.toString(),
                style = TextStyle(fontFamily = Inter, fontSize = 140.sp, lineHeight = 140.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = Color.White,
            )
        }
        Text(
            "Toque no X para cancelar",
            style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Medium),
            color = Color(0xFFE4E4E7),
        )
    }
}

@Composable
private fun CameraRequired(onBack: () -> Unit, onOpenSettings: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp)) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            LucideIcon(Ic.Camera, null, tint = Faah.Muted, size = 40.dp)
            Spacer(Modifier.height(16.dp))
            Text(
                "Precisamos da câmera",
                style = TextStyle(fontFamily = Inter, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                color = Faah.Text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "O Faah grava você com a câmera frontal e mostra o texto na tela. Permita o acesso à câmera nas configurações do aparelho.",
                style = TextStyle(fontFamily = Inter, fontSize = 15.sp),
                color = Faah.Muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Faah.Text)
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Abrir configurações",
                    style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = Faah.Ink,
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(top = 8.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            LucideIcon(Ic.Back, null, tint = Color.White, size = 22.dp)
        }
    }
}

@Composable
private fun rememberDisplayRotation(): Int {
    val context = LocalContext.current
    val displayManager = remember(context) { context.getSystemService(DisplayManager::class.java) }
    var rotation by remember { mutableIntStateOf(displayManager.currentRotation()) }
    val configuration = LocalConfiguration.current
    LaunchedEffect(configuration) { rotation = displayManager.currentRotation() }
    DisposableEffect(displayManager) {
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                rotation = displayManager.currentRotation()
            }
        }
        displayManager.registerDisplayListener(listener, null)
        onDispose { displayManager.unregisterDisplayListener(listener) }
    }
    return rotation
}

private fun DisplayManager.currentRotation(): Int =
    getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0

private fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

// Centered under the box, kept clear of the screen edges and the dock; moves up over the box when there is no room below.
private fun controlsOffset(
    box: Rect,
    screen: Size,
    controls: IntSize,
    dock: IntSize,
    landscape: Boolean,
    dockAtStart: Boolean,
    gap: Float,
): IntOffset {
    val minX = if (landscape && dockAtStart) dock.width.toFloat() else 0f
    val maxX = (if (landscape && !dockAtStart) screen.width - dock.width else screen.width) - controls.width
    val x = (box.center.x - controls.width / 2f).coerceIn(minX, maxOf(minX, maxX))
    val maxY = screen.height - controls.height - gap - (if (landscape) 0 else dock.height)
    val y = (box.bottom + gap).coerceAtMost(maxY).coerceAtLeast(0f)
    return IntOffset(x.roundToInt(), y.roundToInt())
}

// In landscape x counts from the camera's edge, so the mirror flips it when the camera is on the right.
private fun BoxFrac.toRect(screen: Size, mirror: Boolean): Rect {
    val left = if (mirror) 1f - x - w else x
    return Rect(left * screen.width, y * screen.height, (left + w) * screen.width, (y + h) * screen.height)
}

private fun Rect.toBoxFrac(screen: Size, mirror: Boolean): BoxFrac {
    val x = if (mirror) 1f - right / screen.width else left / screen.width
    return BoxFrac(x = x, y = top / screen.height, w = width / screen.width, h = height / screen.height)
}

private fun Rect.clampedTo(screen: Size): Rect {
    val w = width.coerceIn(0f, screen.width)
    val h = height.coerceIn(0f, screen.height)
    val left = left.coerceIn(0f, (screen.width - w).coerceAtLeast(0f))
    val top = top.coerceIn(0f, (screen.height - h).coerceAtLeast(0f))
    return Rect(left, top, left + w, top + h)
}
