package com.faah.recorder.ui.editor

import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faah.recorder.data.ScriptRepository
import com.faah.recorder.data.Take
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.ui.theme.Motion
import com.faah.recorder.ui.theme.pressScale
import com.faah.recorder.util.VideoExport
import java.io.IOException
import kotlinx.coroutines.launch

internal const val TOAST_MS = 2200L
internal const val SAVED_TO_GALLERY = "Salvo em Galeria › Faah Recorder"
internal const val ALREADY_IN_GALLERY = "Este take já está na galeria"
internal const val ALREADY_IN_GALLERY_ALL = "Já estavam na galeria"
internal const val GALLERY_SAVE_FAILED = "Não foi possível salvar na galeria."

/** Where a saved take lands. Voice takes go to the audio collection, which has its own folder names. */
internal fun savedMessage(take: Take): String = when {
    !take.isAudio -> SAVED_TO_GALLERY
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> "Salvo em Gravações › Faah Recorder"
    else -> "Salvo em Música › Faah Recorder"
}

/** A new instance per message, so showing the same text again restarts the hide timer. */
internal class ToastMessage(val text: String)

/** False when the copy fails, so the take is not marked as saved. */
internal suspend fun saveTakeToGallery(
    context: Context,
    scripts: ScriptRepository,
    scriptId: String,
    scriptTitle: String,
    take: Take,
): Boolean = try {
    val uri = VideoExport.saveToGallery(context, scripts.takeFile(scriptId, take), VideoExport.displayName(scriptTitle, take))
    scripts.markSavedToGallery(scriptId, take.id, uri.toString())
    true
} catch (e: IOException) {
    false
}

/**
 * Toast text after a bulk save. Takes that were already in the gallery are skipped, not counted as failures.
 * Any voice take in the batch switches the wording to "gravação", since the batch is no longer only videos.
 */
internal fun galleryResult(saved: Int, failed: Int, anyAudio: Boolean): String {
    if (saved == 0 && failed == 0) return ALREADY_IN_GALLERY_ALL
    if (saved == 0) return GALLERY_SAVE_FAILED
    val text = when {
        anyAudio && saved == 1 -> "1 gravação salva no celular"
        anyAudio -> "$saved gravações salvas no celular"
        saved == 1 -> "1 vídeo salvo na galeria"
        else -> "$saved vídeos salvos na galeria"
    }
    return if (failed == 0) text else "$text · $failed com erro"
}

@Composable
internal fun ToastPill(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Faah.Text)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
        color = Faah.Ink,
    )
}

@Composable
internal fun ConfirmSheet(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Faah.Surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = TextStyle(fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.Bold), color = Faah.Text)
            Text(
                text,
                modifier = Modifier.padding(bottom = 12.dp),
                style = TextStyle(fontFamily = Inter, fontSize = 15.sp, lineHeight = 22.sp),
                color = Faah.Muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton("Cancelar", Faah.Chip, Faah.Text, Modifier.weight(1f)) { close(onDismiss) }
                SheetButton(confirmLabel, Faah.Danger, Color.White, Modifier.weight(1f)) {
                    close {
                        onConfirm()
                        onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetButton(label: String, container: Color, content: Color, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        shape = RoundedCornerShape(25.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
    ) {
        Text(label, style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
    }
}

/** Mirrors the scripts list's selection header: close, count, and a select-all toggle. */
@Composable
internal fun SelectionHeader(count: Int, allSelected: Boolean, onClear: () -> Unit, onToggleAll: () -> Unit) {
    val closeSource = remember { MutableInteractionSource() }
    val toggleSource = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onClear,
            interactionSource = closeSource,
            modifier = Modifier.size(44.dp).pressScale(closeSource).clip(CircleShape).background(Faah.Surface),
        ) {
            LucideIcon(Ic.Close, "Cancelar seleção", size = 21.dp, tint = Faah.Text)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            if (count == 1) "1 selecionado" else "$count selecionados",
            modifier = Modifier.weight(1f),
            style = TextStyle(fontFamily = Inter, fontSize = 22.sp, fontWeight = FontWeight.Bold),
            color = Faah.Text,
            maxLines = 1,
        )
        TextButton(onClick = onToggleAll, interactionSource = toggleSource, modifier = Modifier.pressScale(toggleSource)) {
            Text(
                if (allSelected) "Nenhum" else "Todos",
                style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = Faah.Text,
            )
        }
    }
}

/**
 * The ring that becomes a filled white circle with a check. The check pops in from 0.8 scale, never from 0,
 * so the mark looks like it was already there.
 */
@Composable
internal fun SelectMark(selected: Boolean) {
    val fill by animateColorAsState(if (selected) Faah.Text else Color.Transparent, Motion.fast(), label = "mark-fill")
    val ring by animateColorAsState(if (selected) Faah.Text else Faah.Faint, Motion.fast(), label = "mark-ring")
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
            exit = fadeOut(Motion.press()),
        ) {
            LucideIcon(Ic.Check, null, size = 16.dp, tint = Faah.Ink)
        }
    }
}

@Composable
internal fun SelectionActions(
    canRename: Boolean,
    saving: Boolean,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Faah.SurfaceHigh)
                .border(1.dp, Faah.Line, RoundedCornerShape(28.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionButton(Ic.Rename, "Renomear", Faah.Text, enabled = canRename, onClick = onRename, modifier = Modifier.weight(1f))
            ActionButton(Ic.Share, "Compartilhar", Faah.Text, enabled = true, onClick = onShare, modifier = Modifier.weight(1f))
            ActionButton(Ic.Download, "Baixar", Faah.Text, enabled = !saving, onClick = onSave, modifier = Modifier.weight(1f))
            ActionButton(Ic.Trash, "Apagar", Faah.DangerText, enabled = true, onClick = onDelete, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ActionButton(icon: Int, label: String, color: Color, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val opacity by animateFloatAsState(if (enabled) 1f else 0.35f, Motion.fast(), label = "action-opacity")
    TextButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        contentPadding = PaddingValues(horizontal = 4.dp),
        modifier = modifier.fillMaxSize().pressScale(source).alpha(opacity),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LucideIcon(icon, null, size = 20.dp, tint = color)
            Text(
                label,
                style = TextStyle(fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = color,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun RenameTakeDialog(take: Take, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val initial = take.name.orEmpty()
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Faah.SurfaceHigh,
        title = { Text("Renomear take", style = TextStyle(fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.Bold), color = Faah.Text) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                placeholder = { Text("Take ${take.number}", style = TextStyle(fontFamily = Inter, fontSize = 16.sp), color = Faah.Faint) },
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
internal fun DeleteTakesDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val title = if (count == 1) "Apagar este take?" else "Apagar $count takes?"
    val detail = if (count == 1) {
        "O vídeo sai deste roteiro e do celular. Vídeos já salvos na galeria continuam lá."
    } else {
        "Os vídeos saem deste roteiro e do celular. Vídeos já salvos na galeria continuam lá."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Faah.SurfaceHigh,
        title = { Text(title, style = TextStyle(fontFamily = Inter, fontSize = 19.sp, fontWeight = FontWeight.Bold), color = Faah.Text) },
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
