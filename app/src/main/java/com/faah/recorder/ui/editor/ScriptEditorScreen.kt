package com.faah.recorder.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faah.recorder.app
import com.faah.recorder.data.Script
import com.faah.recorder.data.Take
import com.faah.recorder.data.countWords
import com.faah.recorder.data.estimateDurationMs
import com.faah.recorder.data.formatClock
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.ui.theme.Motion
import com.faah.recorder.ui.theme.pressScale
import com.faah.recorder.util.VideoExport
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val AUTOSAVE_MS = 400L
private const val TITLE_PLACEHOLDER = "Título"
private const val BODY_PLACEHOLDER = "Cole ou escreva seu roteiro aqui…"

private enum class EditorTab { TEXT, TAKES }

private sealed interface Confirm {
    data object DeleteScript : Confirm
    data class DeleteTake(val take: Take) : Confirm
}

@Composable
fun ScriptEditorScreen(scriptId: String, onBack: () -> Unit, onRecord: () -> Unit, onOpenTake: (takeId: String) -> Unit) {
    val app = LocalContext.current.app
    val initial = remember(scriptId) { app.scripts.get(scriptId) }
    val flow = remember(scriptId) { app.scripts.observe(scriptId) }
    val script by flow.collectAsStateWithLifecycle(initial)
    val current = script

    // A deleted script leaves the screen through this path only, so deleting never pops twice.
    LaunchedEffect(current == null) {
        if (current == null) onBack()
    }
    if (current != null) {
        EditorContent(scriptId, current, onBack, onRecord, onOpenTake)
    }
}

@Composable
private fun EditorContent(
    scriptId: String,
    script: Script,
    onBack: () -> Unit,
    onRecord: () -> Unit,
    onOpenTake: (takeId: String) -> Unit,
) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val prompter by app.settings.prompter.collectAsStateWithLifecycle()
    val imeVisible = WindowInsets.isImeVisible
    val haptics = LocalHapticFeedback.current

    var title by rememberSaveable(scriptId) { mutableStateOf(script.title) }
    var body by rememberSaveable(scriptId) { mutableStateOf(script.body) }
    var tab by rememberSaveable { mutableStateOf(EditorTab.TEXT) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var saving by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Take?>(null) }
    var toast by remember { mutableStateOf<ToastMessage?>(null) }

    LaunchedEffect(title, body) {
        delay(AUTOSAVE_MS)
        app.scripts.updateText(scriptId, title, body)
    }
    val latestTitle by rememberUpdatedState(title)
    val latestBody by rememberUpdatedState(body)
    DisposableEffect(scriptId) {
        onDispose {
            if (app.scripts.get(scriptId) != null) app.scripts.updateText(scriptId, latestTitle, latestBody)
        }
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(TOAST_MS)
            toast = null
        }
    }

    val takes = script.takes.asReversed()
    val takeIds = script.takes.map { it.id }.toSet()
    // Drops ids of takes that no longer exist, so the count never includes deleted ones.
    LaunchedEffect(takeIds) { selected = selected.intersect(takeIds) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }

    val words = countWords(body)
    val footer = "${wordsLabel(words)} · ~${formatClock(estimateDurationMs(words, prompter.wpm))} a ${prompter.wpm} palavras/min"

    fun toggle(id: String) {
        selected = if (id in selected) selected - id else selected + id
    }

    fun saveTake(take: Take) {
        when {
            take.isInGallery -> toast = ToastMessage(ALREADY_IN_GALLERY)
            saving -> Unit
            else -> {
                saving = true
                scope.launch {
                    val saved = saveTakeToGallery(context, app.scripts, scriptId, script.displayTitle, take)
                    saving = false
                    toast = ToastMessage(if (saved) savedMessage(take) else GALLERY_SAVE_FAILED)
                }
            }
        }
    }

    fun saveSelected(chosen: List<Take>) {
        if (saving) return
        saving = true
        scope.launch {
            var saved = 0
            var failed = 0
            val pending = chosen.filterNot { it.isInGallery }
            pending.forEach { take ->
                if (saveTakeToGallery(context, app.scripts, scriptId, script.displayTitle, take)) saved++ else failed++
            }
            saving = false
            selected = emptySet()
            toast = ToastMessage(galleryResult(saved, failed, anyAudio = pending.any { it.isAudio }))
        }
    }

    fun shareSelected(chosen: List<Take>) {
        VideoExport.shareMany(context, chosen.map { app.scripts.takeFile(scriptId, it) })
        selected = emptySet()
    }

    Scaffold(containerColor = Faah.Ink, contentWindowInsets = WindowInsets(0)) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                AnimatedContent(
                    targetState = selecting,
                    modifier = Modifier.fillMaxWidth(),
                    transitionSpec = swapTransform(),
                    label = "editor-header",
                ) { isSelecting ->
                    if (isSelecting) {
                        SelectionHeader(
                            count = selected.size,
                            allSelected = selected.containsAll(takeIds),
                            onClear = { selected = emptySet() },
                            onToggleAll = { selected = if (selected.containsAll(takeIds)) emptySet() else takeIds },
                        )
                    } else {
                        EditorHeader(onBack = onBack, onDelete = { confirm = Confirm.DeleteScript })
                    }
                }
                SegmentedTabs(
                    tab = tab,
                    takeCount = takes.size,
                    onSelect = { next ->
                        if (next != tab) {
                            tab = next
                            selected = emptySet()
                        }
                    },
                )
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                    transitionSpec = {
                        val step = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (fadeIn(Motion.base()) + slideInHorizontally(Motion.move()) { (it / 8) * step }) togetherWith
                            (fadeOut(Motion.base()) + slideOutHorizontally(Motion.move()) { -(it / 8) * step })
                    },
                    label = "editor-tab",
                ) { current ->
                    when (current) {
                        EditorTab.TEXT -> TextTab(
                            title = title,
                            body = body,
                            footer = footer,
                            onTitle = { title = it },
                            onBody = { body = it },
                        )
                        EditorTab.TAKES -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, top = 2.dp, end = 16.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (takes.isEmpty()) {
                                item {
                                    Text(
                                        "Nenhuma gravação ainda. Toque em Gravar: cada take fica guardado aqui, neste roteiro.",
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 40.dp),
                                        style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center),
                                        color = Faah.Muted,
                                    )
                                }
                            }
                            items(takes, key = { it.id }) { take ->
                                TakeRow(
                                    take = take,
                                    file = app.scripts.takeFile(scriptId, take),
                                    selecting = selecting,
                                    selected = take.id in selected,
                                    onClick = { if (selecting) toggle(take.id) else onOpenTake(take.id) },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggle(take.id)
                                    },
                                    onShare = { VideoExport.share(context, app.scripts.takeFile(scriptId, take)) },
                                    onSave = { saveTake(take) },
                                    onDelete = { confirm = Confirm.DeleteTake(take) },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = Motion.base(),
                                        placementSpec = Motion.move(),
                                        fadeOutSpec = Motion.fast(),
                                    ),
                                )
                            }
                        }
                    }
                }
                AnimatedContent(
                    targetState = selecting,
                    transitionSpec = swapTransform(),
                    label = "editor-bottom",
                ) { isSelecting ->
                    if (isSelecting) {
                        SelectionActions(
                            canRename = selected.size == 1,
                            saving = saving,
                            onRename = { renaming = script.takes.find { it.id in selected } },
                            onShare = { shareSelected(script.takes.filter { it.id in selected }) },
                            onSave = { saveSelected(script.takes.filter { it.id in selected }) },
                            onDelete = { confirmDeleteSelected = true },
                        )
                    } else if (!imeVisible) {
                        RecordBar(onClick = {
                            app.scripts.updateText(scriptId, title, body)
                            onRecord()
                        })
                    }
                }
            }

            AnimatedContent(
                targetState = toast,
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = 108.dp),
                transitionSpec = {
                    (fadeIn(Motion.fast()) + slideInVertically(Motion.fast()) { it / 2 }) togetherWith fadeOut(Motion.fast())
                },
                label = "editor-toast",
            ) { message ->
                if (message != null) ToastPill(message.text)
            }
        }
    }

    when (val pending = confirm) {
        null -> Unit
        Confirm.DeleteScript -> ConfirmSheet(
            title = "Apagar este roteiro?",
            text = "O texto e todas as gravações dele saem do celular. Takes já salvos na galeria continuam lá.",
            confirmLabel = "Apagar",
            onConfirm = { app.scripts.delete(scriptId) },
            onDismiss = { confirm = null },
        )
        is Confirm.DeleteTake -> ConfirmSheet(
            title = "Apagar o ${pending.take.label}?",
            text = "O vídeo sai deste roteiro e do celular. Se ele já foi salvo na galeria, a cópia de lá continua.",
            confirmLabel = "Apagar",
            onConfirm = {
                app.scripts.deleteTake(scriptId, pending.take.id)
                toast = ToastMessage("Take apagado")
            },
            onDismiss = { confirm = null },
        )
    }

    if (confirmDeleteSelected) {
        val ids = selected
        DeleteTakesDialog(
            count = ids.size,
            onDismiss = { confirmDeleteSelected = false },
            onConfirm = {
                ids.forEach { app.scripts.deleteTake(scriptId, it) }
                selected = emptySet()
                confirmDeleteSelected = false
                toast = ToastMessage(if (ids.size == 1) "Take apagado" else "${ids.size} takes apagados")
            },
        )
    }

    renaming?.let { take ->
        RenameTakeDialog(
            take = take,
            onDismiss = { renaming = null },
            onSave = { name ->
                app.scripts.renameTake(scriptId, take.id, name)
                renaming = null
                selected = emptySet()
            },
        )
    }
}

@Composable
private fun EditorHeader(onBack: () -> Unit, onDelete: () -> Unit) {
    val backSource = remember { MutableInteractionSource() }
    val deleteSource = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, interactionSource = backSource, modifier = Modifier.size(44.dp).pressScale(backSource)) {
            LucideIcon(Ic.Back, "Voltar", size = 22.dp, tint = Faah.Text)
        }
        Text(
            "Roteiro",
            modifier = Modifier.weight(1f),
            style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
            color = Faah.Text,
        )
        IconButton(onClick = onDelete, interactionSource = deleteSource, modifier = Modifier.size(44.dp).pressScale(deleteSource)) {
            LucideIcon(Ic.Trash, "Apagar roteiro", size = 20.dp, tint = Faah.Text)
        }
    }
}

@Composable
private fun SegmentedTabs(tab: EditorTab, takeCount: Int, onSelect: (EditorTab) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 10.dp),
        shape = RoundedCornerShape(12.dp),
        color = Faah.Surface,
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Segment("Texto", selected = tab == EditorTab.TEXT, modifier = Modifier.weight(1f)) { onSelect(EditorTab.TEXT) }
            Segment("Gravações · $takeCount", selected = tab == EditorTab.TAKES, modifier = Modifier.weight(1f)) {
                onSelect(EditorTab.TAKES)
            }
        }
    }
}

@Composable
private fun Segment(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) Faah.ChipActive else Color.Transparent, Motion.fast(), label = "segment-fill")
    val textColor by animateColorAsState(if (selected) Faah.Text else Faah.Muted, Motion.fast(), label = "segment-text")
    Box(
        modifier
            .height(36.dp)
            .pressScale(source)
            .clip(RoundedCornerShape(9.dp))
            .background(fill)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = textColor,
        )
    }
}

@Composable
private fun TextTab(
    title: String,
    body: String,
    footer: String,
    onTitle: (String) -> Unit,
    onBody: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
            BasicTextField(
                value = title,
                onValueChange = onTitle,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                textStyle = TextStyle(
                    fontFamily = Inter,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.01).em,
                    color = Faah.Text,
                ),
                cursorBrush = SolidColor(Faah.Text),
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorationBox = { field ->
                    Box {
                        if (title.isEmpty()) {
                            Text(TITLE_PLACEHOLDER, style = TextStyle(fontFamily = Inter, fontSize = 24.sp, fontWeight = FontWeight.Bold), color = Faah.Faint)
                        }
                        field()
                    }
                },
            )
            BasicTextField(
                value = body,
                onValueChange = onBody,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp),
                textStyle = TextStyle(
                    fontFamily = Inter,
                    fontSize = 17.sp,
                    lineHeight = 27.sp,
                    color = Faah.Text.copy(alpha = 0.92f),
                ),
                cursorBrush = SolidColor(Faah.Text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorationBox = { field ->
                    Box {
                        if (body.isEmpty()) {
                            Text(BODY_PLACEHOLDER, style = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 27.sp), color = Faah.Faint)
                        }
                        field()
                    }
                },
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Faah.SurfaceHigh))
        Text(
            footer,
            modifier = Modifier.padding(start = 20.dp, top = 10.dp, end = 20.dp),
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = Faah.Muted,
        )
    }
}

@Composable
private fun RecordBar(onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp)) {
        Button(
            onClick = onClick,
            interactionSource = source,
            modifier = Modifier.fillMaxWidth().height(56.dp).pressScale(source),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Faah.Danger, contentColor = Color.White),
        ) {
            LucideIcon(Ic.Video, null, size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Text("Gravar", style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
        }
    }
}

/**
 * Header and bottom bar swaps. Both parts travel upward: the incoming one rises from below and the
 * outgoing one leaves toward the top, so the eye reads one motion instead of two.
 */
private fun <S> swapTransform(): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    (fadeIn(Motion.base()) + slideInVertically(Motion.base()) { it / 4 }) togetherWith
        (fadeOut(Motion.fast()) + slideOutVertically(Motion.fast()) { -it / 4 })
}

private fun wordsLabel(count: Int): String = if (count == 1) "1 palavra" else "$count palavras"
