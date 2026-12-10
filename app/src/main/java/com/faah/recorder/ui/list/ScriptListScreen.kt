package com.faah.recorder.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faah.recorder.app
import com.faah.recorder.data.Script
import com.faah.recorder.data.estimateDurationMs
import com.faah.recorder.data.formatClock
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.ui.theme.Motion
import com.faah.recorder.ui.theme.pressScale
import java.text.Normalizer

private val WHITESPACE = Regex("\\s+")
private val MARKS = Regex("\\p{M}+")

// The header and the action bar swap from the same edge they leave by, so the swap reads as one movement.
private val SwapInFromTop = fadeIn(Motion.base()) + slideInVertically(Motion.base()) { -it / 4 }
private val SwapOutToTop = fadeOut(Motion.fast()) + slideOutVertically(Motion.fast()) { -it / 4 }
private val SwapInFromBottom = fadeIn(Motion.base()) + slideInVertically(Motion.base()) { it / 4 }
private val SwapOutToBottom = fadeOut(Motion.fast()) + slideOutVertically(Motion.fast()) { it / 4 }

// Rows fade in and out, and slide to their new slot, when a search or a delete changes the list.
private val ItemFadeIn = Motion.base<Float>()
private val ItemPlacement = Motion.move<IntOffset>()
private val ItemFadeOut = Motion.fast<Float>()

@Composable
fun ScriptListScreen(onOpenScript: (scriptId: String) -> Unit, onNewScript: () -> Unit, onOpenSettings: () -> Unit) {
    val app = LocalContext.current.app
    val scripts by app.scripts.scripts.collectAsStateWithLifecycle()
    val prompter by app.settings.prompter.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current

    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var renaming by remember { mutableStateOf<Script?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Drops ids of scripts that no longer exist, so the count never includes deleted ones.
    LaunchedEffect(scripts) { selected = selected.intersect(scripts.map { it.id }.toSet()) }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selected = emptySet() }

    val needle = remember(query) { query.searchKey() }
    val shown = remember(scripts, needle) {
        if (needle.isEmpty()) scripts else scripts.filter { (it.title + "\n" + it.body).searchKey().contains(needle) }
    }
    val toggle: (String) -> Unit = { id -> selected = if (id in selected) selected - id else selected + id }

    Scaffold(containerColor = Faah.Ink, contentWindowInsets = WindowInsets(0)) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "header") {
                    AnimatedContent(
                        targetState = selecting,
                        transitionSpec = { SwapInFromTop togetherWith SwapOutToTop },
                        label = "header",
                    ) { isSelecting ->
                        if (isSelecting) {
                            SelectionHeader(
                                count = selected.size,
                                allSelected = shown.isNotEmpty() && shown.all { it.id in selected },
                                onClear = { selected = emptySet() },
                                onToggleAll = {
                                    val ids = shown.map { it.id }.toSet()
                                    selected = if (selected.containsAll(ids)) selected - ids else selected + ids
                                },
                            )
                        } else {
                            Header(count = scripts.size, wpm = prompter.wpm, onOpenSettings = onOpenSettings)
                        }
                    }
                }
                if (scripts.isNotEmpty()) {
                    item(key = "search") {
                        SearchField(
                            modifier = Modifier.animateItem(fadeInSpec = ItemFadeIn, placementSpec = ItemPlacement, fadeOutSpec = ItemFadeOut),
                            query = query,
                            onChange = { query = it },
                            onDone = { focusManager.clearFocus() },
                        )
                    }
                }
                when {
                    scripts.isEmpty() -> item(key = "empty") {
                        EmptyState(
                            Modifier
                                .fillMaxWidth()
                                .fillParentMaxHeight(0.7f)
                                .animateItem(fadeInSpec = ItemFadeIn, placementSpec = ItemPlacement, fadeOutSpec = ItemFadeOut),
                        )
                    }
                    shown.isEmpty() -> item(key = "no-match") {
                        NoMatch(query, Modifier.animateItem(fadeInSpec = ItemFadeIn, placementSpec = ItemPlacement, fadeOutSpec = ItemFadeOut))
                    }
                    else -> items(shown, key = { it.id }) { script ->
                        ScriptCard(
                            script = script,
                            wpm = prompter.wpm,
                            selecting = selecting,
                            selected = script.id in selected,
                            onClick = { if (selecting) toggle(script.id) else onOpenScript(script.id) },
                            onLongClick = {
                                focusManager.clearFocus()
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                toggle(script.id)
                            },
                            modifier = Modifier.animateItem(fadeInSpec = ItemFadeIn, placementSpec = ItemPlacement, fadeOutSpec = ItemFadeOut),
                        )
                    }
                }
                if (!selecting) {
                    item(key = "hint") {
                        ShareHint(Modifier.animateItem(fadeInSpec = ItemFadeIn, placementSpec = ItemPlacement, fadeOutSpec = ItemFadeOut))
                    }
                }
            }

            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
            ) {
                AnimatedContent(
                    targetState = selecting,
                    modifier = Modifier.fillMaxWidth(),
                    transitionSpec = { SwapInFromBottom togetherWith SwapOutToBottom },
                    label = "actions",
                ) { isSelecting ->
                    if (isSelecting) {
                        SelectionActions(
                            canRename = selected.size == 1,
                            onRename = { renaming = scripts.find { it.id in selected } },
                            onCopy = {
                                selected.forEach { app.scripts.duplicate(it) }
                                selected = emptySet()
                            },
                            onDelete = { confirmDelete = true },
                        )
                    } else {
                        val newSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = onNewScript,
                            modifier = Modifier.fillMaxWidth().height(56.dp).pressScale(newSource),
                            interactionSource = newSource,
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Faah.Text, contentColor = Faah.Ink),
                        ) {
                            LucideIcon(Ic.Plus, null, size = 20.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Novo roteiro", style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
    }

    renaming?.let { script ->
        RenameDialog(
            script = script,
            onDismiss = { renaming = null },
            onSave = { title ->
                app.scripts.updateText(script.id, title, script.body)
                renaming = null
                selected = emptySet()
            },
        )
    }

    if (confirmDelete) {
        val count = selected.size
        val takes = scripts.filter { it.id in selected }.sumOf { it.takes.size }
        DeleteDialog(
            count = count,
            takes = takes,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                selected.forEach { app.scripts.delete(it) }
                selected = emptySet()
                confirmDelete = false
            },
        )
    }
}

/** Lowercase without accents, so "camera" finds "Câmera". */
private fun String.searchKey(): String =
    Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(MARKS, "")

@Composable
private fun Header(count: Int, wpm: Int, onOpenSettings: () -> Unit) {
    val scriptsLabel = if (count == 1) "1 roteiro" else "$count roteiros"
    val gearSource = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Roteiros",
                style = TextStyle(fontFamily = Inter, fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
                color = Faah.Text,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "$scriptsLabel · leitura a $wpm palavras/min",
                style = TextStyle(fontFamily = Inter, fontSize = 14.sp),
                color = Faah.Muted,
            )
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.pressScale(gearSource).size(44.dp).clip(CircleShape).background(Faah.Surface),
            interactionSource = gearSource,
        ) {
            LucideIcon(Ic.Settings, "Ajustes", size = 21.dp, tint = Faah.Text)
        }
    }
}

@Composable
private fun SelectionHeader(count: Int, allSelected: Boolean, onClear: () -> Unit, onToggleAll: () -> Unit) {
    val closeSource = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp).height(61.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onClear,
            modifier = Modifier.pressScale(closeSource).size(44.dp).clip(CircleShape).background(Faah.Surface),
            interactionSource = closeSource,
        ) {
            LucideIcon(Ic.Close, "Cancelar seleção", size = 21.dp, tint = Faah.Text)
        }
        Spacer(Modifier.width(14.dp))
        Text(
            if (count == 1) "1 selecionado" else "$count selecionados",
            modifier = Modifier.weight(1f),
            style = TextStyle(fontFamily = Inter, fontSize = 22.sp, fontWeight = FontWeight.Bold),
            color = Faah.Text,
        )
        TextButton(onClick = onToggleAll) {
            Text(
                if (allSelected) "Nenhum" else "Todos",
                style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = Faah.Text,
            )
        }
    }
}

@Composable
private fun SearchField(modifier: Modifier, query: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Faah.Surface)
            .border(1.dp, Faah.Line, RoundedCornerShape(24.dp))
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LucideIcon(Ic.Search, null, size = 18.dp, tint = Faah.Muted)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text("Buscar roteiro", style = TextStyle(fontFamily = Inter, fontSize = 15.sp), color = Faah.Faint)
            }
            BasicTextField(
                value = query,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Buscar roteiro" },
                singleLine = true,
                textStyle = TextStyle(fontFamily = Inter, fontSize = 15.sp, color = Faah.Text),
                cursorBrush = SolidColor(Faah.Text),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onDone() }),
            )
        }
        AnimatedVisibility(
            visible = query.isNotEmpty(),
            enter = fadeIn(Motion.fast()) + scaleIn(Motion.fast(), initialScale = 0.8f),
            exit = fadeOut(Motion.fast()) + scaleOut(Motion.fast(), targetScale = 0.8f),
        ) {
            IconButton(onClick = { onChange("") }, modifier = Modifier.size(40.dp)) {
                LucideIcon(Ic.Close, "Limpar busca", size = 18.dp, tint = Faah.Muted)
            }
        }
    }
}

@Composable
private fun ScriptCard(
    script: Script,
    wpm: Int,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preview = script.body.trim().replace(WHITESPACE, " ")
    val shape = RoundedCornerShape(18.dp)
    val source = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) Faah.SurfaceHigh else Faah.Surface, Motion.fast())
    val edge by animateColorAsState(if (selected) Faah.Text else Faah.Line, Motion.fast())
    val edgeWidth by animateDpAsState(if (selected) 2.dp else 1.dp, Motion.fast())
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(source)
            .clip(shape)
            .combinedClickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = shape,
        color = fill,
        border = BorderStroke(edgeWidth, edge),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    script.displayTitle,
                    style = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
                    color = Faah.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (preview.isNotEmpty()) {
                    Text(
                        preview,
                        style = TextStyle(fontFamily = Inter, fontSize = 14.sp, lineHeight = 20.sp),
                        color = Faah.Muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    MetaItem(Ic.Lines, wordsLabel(script.wordCount), Faah.Muted)
                    MetaItem(Ic.Clock, "~${formatClock(estimateDurationMs(script.wordCount, wpm))}", Faah.Muted)
                    val takes = script.takes.size
                    if (takes == 0) {
                        MetaItem(null, "Sem gravações", Faah.Muted)
                    } else {
                        MetaItem(Ic.Video, if (takes == 1) "1 take" else "$takes takes", Faah.Text)
                    }
                }
            }
            // Expanding the width lets the title reflow smoothly instead of jumping when the mark arrives.
            AnimatedVisibility(
                visible = selecting,
                enter = expandHorizontally(Motion.base()) + fadeIn(Motion.base()) + scaleIn(Motion.base(), initialScale = 0.8f),
                exit = shrinkHorizontally(Motion.fast()) + fadeOut(Motion.fast()) + scaleOut(Motion.fast(), targetScale = 0.8f),
            ) {
                Row {
                    Spacer(Modifier.width(12.dp))
                    SelectMark(selected)
                }
            }
        }
    }
}

@Composable
private fun SelectMark(selected: Boolean) {
    val fill by animateColorAsState(if (selected) Faah.Text else Color.Transparent, Motion.fast())
    val ring by animateColorAsState(if (selected) Faah.Text else Faah.Faint, Motion.fast())
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(fill)
            .border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(Motion.fast()) + scaleIn(Motion.fast(), initialScale = 0.8f),
            exit = fadeOut(Motion.fast()) + scaleOut(Motion.fast(), targetScale = 0.8f),
        ) {
            LucideIcon(Ic.Check, null, size = 16.dp, tint = Faah.Ink)
        }
    }
}

@Composable
private fun SelectionActions(canRename: Boolean, onRename: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(Faah.SurfaceHigh)
            .border(1.dp, Faah.Line, RoundedCornerShape(32.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionButton(Ic.Rename, "Renomear", Faah.Text, enabled = canRename, onClick = onRename, modifier = Modifier.weight(1f))
        ActionButton(Ic.Copy, "Copiar", Faah.Text, enabled = true, onClick = onCopy, modifier = Modifier.weight(1f))
        ActionButton(Ic.Trash, "Apagar", Faah.DangerText, enabled = true, onClick = onDelete, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ActionButton(icon: Int, label: String, color: Color, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val contentAlpha by animateFloatAsState(if (enabled) 1f else 0.35f, Motion.fast())
    TextButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        modifier = modifier.fillMaxSize().pressScale(source).alpha(contentAlpha),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LucideIcon(icon, null, size = 20.dp, tint = color)
            Text(label, style = TextStyle(fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = color)
        }
    }
}

@Composable
private fun RenameDialog(script: Script, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val initial = script.title.ifBlank { script.displayTitle.takeIf { script.body.isNotBlank() }.orEmpty() }
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Faah.SurfaceHigh,
        title = { Text("Renomear roteiro", style = TextStyle(fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.Bold), color = Faah.Text) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                placeholder = { Text("Título", style = TextStyle(fontFamily = Inter, fontSize = 16.sp), color = Faah.Faint) },
                textStyle = TextStyle(fontFamily = Inter, fontSize = 16.sp, color = Faah.Text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Faah.Text,
                    unfocusedBorderColor = Faah.Line,
                    cursorColor = Faah.Text,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(value.text.trim()) }) {
                Text("Salvar", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Faah.Text)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Faah.Muted)
            }
        },
    )
}

@Composable
private fun DeleteDialog(count: Int, takes: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val what = if (count == 1) "este roteiro" else "$count roteiros"
    val detail = when (takes) {
        0 -> "Não dá para desfazer."
        1 -> "1 gravação também será apagada. Vídeos já salvos na galeria continuam lá."
        else -> "$takes gravações também serão apagadas. Vídeos já salvos na galeria continuam lá."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Faah.SurfaceHigh,
        title = { Text("Apagar $what?", style = TextStyle(fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.Bold), color = Faah.Text) },
        text = { Text(detail, style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 21.sp), color = Faah.Muted) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Apagar", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Faah.DangerText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = Faah.Muted)
            }
        },
    )
}

@Composable
private fun MetaItem(icon: Int?, label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) LucideIcon(icon, null, size = 14.dp, tint = color)
        Text(
            label,
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun NoMatch(query: String, modifier: Modifier) {
    Text(
        "Nenhum roteiro com “${query.trim()}”.",
        modifier = modifier.fillMaxWidth().padding(top = 32.dp, start = 24.dp, end = 24.dp),
        style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center),
        color = Faah.Muted,
    )
}

@Composable
private fun EmptyState(modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Nenhum roteiro ainda",
            style = TextStyle(fontFamily = Inter, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
            color = Faah.Text,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Toque em “Novo roteiro” para começar a escrever.",
            modifier = Modifier.padding(horizontal = 24.dp),
            style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center),
            color = Faah.Muted,
        )
    }
}

@Composable
private fun ShareHint(modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp, top = 14.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LucideIcon(Ic.Share, null, modifier = Modifier.padding(top = 2.dp), size = 16.dp, tint = Faah.Muted)
        Text(
            "Escreveu o texto em outro app? Use “Compartilhar” e escolha o Faah: ele vira um roteiro novo. Segure um roteiro para selecionar vários.",
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 20.sp),
            color = Faah.Muted,
        )
    }
}

private fun wordsLabel(count: Int): String = if (count == 1) "1 palavra" else "$count palavras"
