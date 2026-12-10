package com.faah.recorder.ui.record

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.faah.recorder.camera.CameraCapabilities
import com.faah.recorder.data.CameraSettings
import com.faah.recorder.data.PrompterSettings
import com.faah.recorder.data.RecordOrientation
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.ui.theme.Motion
import kotlin.math.roundToInt

private val Outline = Color(0xFF3A3A3F)
private val WpmSteps = (PrompterSettings.WPM_RANGE.last - PrompterSettings.WPM_RANGE.first) / PrompterSettings.WPM_STEP - 1
private val FontSteps = PrompterSettings.FONT_RANGE.last - PrompterSettings.FONT_RANGE.first - 1

@Composable
fun SettingsSheet(
    prompter: PrompterSettings,
    camera: CameraSettings,
    capabilities: CameraCapabilities,
    effectsAvailable: Boolean,
    isRecording: Boolean,
    landscape: Boolean,
    mirror: Boolean,
    onPrompterChange: ((PrompterSettings) -> PrompterSettings) -> Unit,
    onCameraChange: ((CameraSettings) -> CameraSettings) -> Unit,
    onEditBox: () -> Unit,
    onResetBox: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Landscape keeps the panel composed until its exit finishes, so the panel slides out before onDismiss removes the sheet.
    val panel = remember { MutableTransitionState(false).apply { targetState = true } }
    var afterExit by remember { mutableStateOf<(() -> Unit)?>(null) }
    val closeThen: (() -> Unit) -> Unit = { then ->
        if (landscape) {
            afterExit = then
            panel.targetState = false
        } else {
            then()
        }
    }
    LaunchedEffect(panel.isIdle, panel.currentState) {
        if (panel.isIdle && !panel.currentState) afterExit?.invoke()
    }

    val body: @Composable (fillHeight: Boolean) -> Unit = { fillHeight ->
        Column(Modifier.fillMaxWidth().then(if (fillHeight) Modifier.fillMaxHeight().padding(top = 16.dp) else Modifier)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Ajustes",
                    style = TextStyle(fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { closeThen(onDismiss) }, modifier = Modifier.size(44.dp)) {
                    LucideIcon(Ic.Close, "Fechar", size = 22.dp, tint = Faah.Text)
                }
            }
            SettingsTabs(
                prompter = prompter,
                camera = camera,
                capabilities = capabilities,
                effectsAvailable = effectsAvailable,
                isRecording = isRecording,
                onPrompterChange = onPrompterChange,
                onCameraChange = onCameraChange,
                onEditBox = { closeThen(onEditBox) },
                onResetBox = { closeThen(onResetBox) },
                fillHeight = fillHeight,
            )
        }
    }

    if (landscape) {
        BackHandler { closeThen(onDismiss) }
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visibleState = panel,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(Motion.base()),
                exit = fadeOut(Motion.base()),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f))
                        // Once the panel starts closing, taps fall through, so input is never held back during the exit.
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = panel.targetState) {
                            closeThen(onDismiss)
                        },
                )
            }
            // The panel sits on the side away from the camera and the teleprompter box, so it never covers them.
            val slideFrom: (Int) -> Int = { if (mirror) -it else it }
            AnimatedVisibility(
                visibleState = panel,
                modifier = Modifier
                    .align(if (mirror) Alignment.CenterStart else Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(400.dp),
                enter = slideInHorizontally(Motion.base(), slideFrom),
                exit = slideOutHorizontally(Motion.base(), slideFrom),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        // Absorbs taps on the panel so they do not reach the scrim behind it.
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = panel.targetState,
                            onClick = {},
                        ),
                    shape = if (mirror) {
                        RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
                    } else {
                        RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                    },
                    color = Faah.Surface,
                    contentColor = Faah.Text,
                ) {
                    // Only the edge that touches the screen edge needs the cutout inset.
                    val edge = if (mirror) WindowInsetsSides.Start else WindowInsetsSides.End
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(edge + WindowInsetsSides.Vertical))) {
                        body(true)
                    }
                }
            }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Faah.Surface,
            contentColor = Faah.Text,
        ) {
            HideSystemBarsInDialog()
            body(false)
        }
    }
}

/** The Teleprompter and Câmera tabs, shared by the record screen's sheet and the Ajustes screen. */
@Composable
fun ColumnScope.SettingsTabs(
    prompter: PrompterSettings,
    camera: CameraSettings,
    capabilities: CameraCapabilities,
    effectsAvailable: Boolean,
    isRecording: Boolean,
    onPrompterChange: ((PrompterSettings) -> PrompterSettings) -> Unit,
    onCameraChange: ((CameraSettings) -> CameraSettings) -> Unit,
    onEditBox: (() -> Unit)?,
    onResetBox: () -> Unit,
    fillHeight: Boolean,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent, contentColor = Faah.Text) {
        Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Teleprompter") })
        Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Câmera") })
    }
    // One scroll state per tab, so each keeps its place when you switch away and back.
    val teleprompterScroll = rememberScrollState()
    val cameraScroll = rememberScrollState()
    AnimatedContent(
        targetState = tab,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (fillHeight) Modifier.weight(1f) else Modifier),
        transitionSpec = {
            val towards = if (targetState > initialState) 1 else -1
            (slideInHorizontally(Motion.move()) { it / 8 * towards } + fadeIn(Motion.move())) togetherWith
                (slideOutHorizontally(Motion.move()) { -it / 8 * towards } + fadeOut(Motion.move()))
        },
        label = "settings-tab",
    ) { current ->
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                .verticalScroll(if (current == 0) teleprompterScroll else cameraScroll)
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (current == 0) {
                TeleprompterTab(prompter, onPrompterChange, onEditBox, onResetBox)
            } else {
                CameraSettingsPanel(
                    settings = camera,
                    capabilities = capabilities,
                    effectsAvailable = effectsAvailable,
                    isRecording = isRecording,
                    onChange = onCameraChange,
                )
            }
        }
    }
}

/** The sheet's dialog window does not inherit the activity's hidden system bars, so hide them here too. */
@Composable
private fun HideSystemBarsInDialog() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {}
    }
}

@Composable
private fun TeleprompterTab(
    prompter: PrompterSettings,
    onPrompterChange: ((PrompterSettings) -> PrompterSettings) -> Unit,
    onEditBox: (() -> Unit)?,
    onResetBox: () -> Unit,
) {
    val sliderColors = SliderDefaults.colors(
        thumbColor = Faah.Text,
        activeTrackColor = Faah.Text,
        inactiveTrackColor = Faah.Chip,
        activeTickColor = Color.Transparent,
        inactiveTickColor = Color.Transparent,
    )

    LabeledControl(label = "Velocidade", value = "${prompter.wpm} palavras/min") {
        Slider(
            value = prompter.wpm.toFloat(),
            onValueChange = { v ->
                val wpm = (v / PrompterSettings.WPM_STEP).roundToInt() * PrompterSettings.WPM_STEP
                onPrompterChange { it.copy(wpm = wpm.coerceIn(PrompterSettings.WPM_RANGE)) }
            },
            valueRange = PrompterSettings.WPM_RANGE.first.toFloat()..PrompterSettings.WPM_RANGE.last.toFloat(),
            steps = WpmSteps,
            colors = sliderColors,
        )
    }

    LabeledControl(label = "Tamanho da letra", value = "${prompter.fontSp}") {
        Slider(
            value = prompter.fontSp.toFloat(),
            onValueChange = { v ->
                val size = v.roundToInt().coerceIn(PrompterSettings.FONT_RANGE)
                onPrompterChange { it.copy(fontSp = size) }
            },
            valueRange = PrompterSettings.FONT_RANGE.first.toFloat()..PrompterSettings.FONT_RANGE.last.toFloat(),
            steps = FontSteps,
            colors = sliderColors,
        )
    }

    LabeledControl(label = "Fundo da caixa", value = "${(prompter.boxOpacity * 100).roundToInt()}%") {
        Slider(
            value = prompter.boxOpacity,
            onValueChange = { v ->
                val opacity = (v * 20).roundToInt() / 20f
                onPrompterChange { it.copy(boxOpacity = opacity) }
            },
            valueRange = 0f..0.9f,
            steps = 17,
            colors = sliderColors,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Contagem antes de gravar", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Medium))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrompterSettings.COUNTDOWN_OPTIONS.forEach { seconds ->
                Chip(
                    label = if (seconds == 0) "Sem" else "$seconds s",
                    selected = prompter.countdownSec == seconds,
                    onClick = { onPrompterChange { it.copy(countdownSec = seconds) } },
                )
            }
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(
                value = prompter.scrollWithRecording,
                role = Role.Switch,
                onValueChange = { on -> onPrompterChange { it.copy(scrollWithRecording = on) } },
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            "Rolar o texto junto com a gravação",
            style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Medium),
            modifier = Modifier.padding(end = 16.dp),
        )
        Switch(
            checked = prompter.scrollWithRecording,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Faah.Ink,
                checkedTrackColor = Faah.Text,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Faah.Text,
                uncheckedTrackColor = Outline,
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Orientação", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Medium))
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Faah.Chip)
                .padding(3.dp),
        ) {
            RecordOrientation.entries.forEach { option ->
                val selected = option == prompter.orientation
                val fill by animateColorAsState(if (selected) Faah.Text else Color.Transparent, Motion.fast())
                val labelColor by animateColorAsState(if (selected) Faah.Ink else Faah.Text, Motion.fast())
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(19.dp))
                        .background(fill)
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { onPrompterChange { it.copy(orientation = option) } },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option.label,
                        style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                        color = labelColor,
                    )
                }
            }
        }
    }

    if (onEditBox != null) Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .border(1.dp, Outline, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onEditBox),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LucideIcon(Ic.Move, null, tint = Faah.Text, size = 18.dp)
            Text("Mover e redimensionar a caixa", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
        }
    }

    TextButton(
        onClick = onResetBox,
        modifier = Modifier.fillMaxWidth().height(40.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = Faah.Muted),
    ) {
        Text("Voltar a caixa para perto da câmera", style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun LabeledControl(label: String, value: String, control: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Medium))
            Text(value, style = TextStyle(fontFamily = Inter, fontSize = 15.sp), color = Faah.Muted)
        }
        control()
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val fill by animateColorAsState(if (selected) Faah.Text else Faah.Chip, Motion.fast())
        val labelColor by animateColorAsState(if (selected) Faah.Ink else Faah.Text, Motion.fast())
        Box(
            Modifier
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(fill)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                color = labelColor,
            )
        }
    }
}
