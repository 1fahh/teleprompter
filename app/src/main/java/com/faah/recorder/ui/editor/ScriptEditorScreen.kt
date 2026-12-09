package com.faah.recorder.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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

    var title by rememberSaveable(scriptId) { mutableStateOf(script.title) }
    var body by rememberSaveable(scriptId) { mutableStateOf(script.body) }
    var tab by rememberSaveable { mutableStateOf(EditorTab.TEXT) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var savingTakeId by remember { mutableStateOf<String?>(null) }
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
    val words = countWords(body)
    val footer = "${wordsLabel(words)} · ~${formatClock(estimateDurationMs(words, prompter.wpm))} a ${prompter.wpm} palavras/min"

    fun saveTake(take: Take) {
        when {
            take.isInGallery -> toast = ToastMessage(ALREADY_IN_GALLERY)
            savingTakeId != null -> Unit
            else -> {
                savingTakeId = take.id
                scope.launch {
                    val saved = saveTakeToGallery(context, app.scripts, scriptId, script.displayTitle, take)
                    savingTakeId = null
                    toast = ToastMessage(if (saved) SAVED_TO_GALLERY else GALLERY_SAVE_FAILED)
                }
            }
        }
    }

    Scaffold(containerColor = Faah.Ink, contentWindowInsets = WindowInsets(0)) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                EditorHeader(onBack = onBack, onDelete = { confirm = Confirm.DeleteScript })
                SegmentedTabs(tab = tab, takeCount = takes.size, onSelect = { tab = it })
                when (tab) {
                    EditorTab.TEXT -> TextTab(
                        title = title,
                        body = body,
                        footer = footer,
                        onTitle = { title = it },
                        onBody = { body = it },
                    )
                    EditorTab.TAKES -> LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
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
                                onOpen = { onOpenTake(take.id) },
                                onShare = { VideoExport.share(context, app.scripts.takeFile(scriptId, take)) },
                                onSave = { saveTake(take) },
                                onDelete = { confirm = Confirm.DeleteTake(take) },
                            )
                        }
                    }
                }
                if (!imeVisible) {
                    RecordBar(onClick = {
                        app.scripts.updateText(scriptId, title, body)
                        onRecord()
                    })
                }
            }

            toast?.let {
                ToastPill(
                    it.text,
                    Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = 108.dp),
                )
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
}

@Composable
private fun EditorHeader(onBack: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
            LucideIcon(Ic.Back, "Voltar", size = 22.dp, tint = Faah.Text)
        }
        Text(
            "Roteiro",
            modifier = Modifier.weight(1f),
            style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
            color = Faah.Text,
        )
        IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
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
    Box(
        modifier
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) Faah.ChipActive else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = if (selected) Faah.Text else Faah.Muted,
        )
    }
}

@Composable
private fun ColumnScope.TextTab(
    title: String,
    body: String,
    footer: String,
    onTitle: (String) -> Unit,
    onBody: (String) -> Unit,
) {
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

@Composable
private fun RecordBar(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp)) {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Faah.Danger, contentColor = Color.White),
        ) {
            LucideIcon(Ic.Video, null, size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Text("Gravar", style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
        }
    }
}

private fun wordsLabel(count: Int): String = if (count == 1) "1 palavra" else "$count palavras"
