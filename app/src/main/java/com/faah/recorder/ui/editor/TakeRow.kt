package com.faah.recorder.ui.editor

import android.media.ThumbnailUtils
import android.util.Size
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import com.faah.recorder.data.Take
import com.faah.recorder.data.formatClock
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val HOUR_MINUTE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")

@Composable
internal fun TakeRow(
    take: Take,
    file: File,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Faah.Surface,
        border = BorderStroke(1.dp, Faah.Line),
    ) {
        Row(
            Modifier.padding(start = 10.dp, top = 10.dp, end = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).clickable(onClick = onOpen),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TakeThumbnail(file)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(take.label, style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.SemiBold), color = Faah.Text)
                    Text(
                        takeStamp(take),
                        style = TextStyle(fontFamily = Inter, fontSize = 13.sp),
                        color = Faah.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (take.isInGallery) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            LucideIcon(Ic.Check, null, size = 13.dp, tint = Faah.Muted)
                            Text("Na galeria", style = TextStyle(fontFamily = Inter, fontSize = 12.sp, fontWeight = FontWeight.Medium), color = Faah.Muted)
                        }
                    }
                }
            }
            RowIcon(Ic.Share, "Compartilhar ${take.label}", onShare)
            RowIcon(Ic.Download, "Salvar ${take.label} na galeria", onSave)
            RowIcon(Ic.Trash, "Apagar ${take.label}", onDelete)
        }
    }
}

@Composable
private fun RowIcon(icon: Int, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        LucideIcon(icon, description, size = 20.dp, tint = Faah.Text)
    }
}

@Composable
private fun TakeThumbnail(file: File) {
    val frame by produceState<ImageBitmap?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) { firstFrame(file) }
    }
    Box(
        Modifier.size(width = 54.dp, height = 72.dp).clip(RoundedCornerShape(10.dp)).background(Faah.Chip),
        contentAlignment = Alignment.Center,
    ) {
        frame?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        PlayBadge()
    }
}

private fun firstFrame(file: File): ImageBitmap? = try {
    ThumbnailUtils.createVideoThumbnail(file, Size(216, 288), null)?.asImageBitmap()
} catch (e: Exception) {
    null
}

@Composable
private fun PlayBadge() {
    Canvas(Modifier.size(26.dp)) {
        drawCircle(color = Faah.Scrim.copy(alpha = 0.5f))
        val u = size.minDimension / 24f
        drawPath(
            path = Path().apply {
                moveTo(10f * u, 8f * u)
                lineTo(10f * u, 16f * u)
                lineTo(17f * u, 12f * u)
                close()
            },
            color = Color.White,
        )
    }
}

private fun takeStamp(take: Take): String {
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochMilli(take.createdAt).atZone(zone)
    val today = LocalDate.now(zone)
    val day = when (at.toLocalDate()) {
        today -> "Hoje"
        today.minusDays(1) -> "Ontem"
        else -> at.format(DAY_MONTH)
    }
    return "$day, ${at.format(HOUR_MINUTE)} · ${formatClock(take.durationMs)}"
}
