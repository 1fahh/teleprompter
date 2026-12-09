package com.faah.recorder.ui.editor

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.faah.recorder.data.ScriptRepository
import com.faah.recorder.data.Take
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.util.VideoExport
import java.io.IOException
import kotlinx.coroutines.launch

internal const val TOAST_MS = 2200L
internal const val SAVED_TO_GALLERY = "Salvo em Galeria › Faah Recorder"
internal const val ALREADY_IN_GALLERY = "Este take já está na galeria"
internal const val GALLERY_SAVE_FAILED = "Não foi possível salvar na galeria."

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
    val uri = VideoExport.saveToGallery(context, scripts.takeFile(scriptId, take), VideoExport.displayName(scriptTitle, take.number))
    scripts.markSavedToGallery(scriptId, take.id, uri.toString())
    true
} catch (e: IOException) {
    false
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
