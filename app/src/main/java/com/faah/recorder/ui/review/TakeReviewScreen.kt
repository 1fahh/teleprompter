package com.faah.recorder.ui.review

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.faah.recorder.app
import com.faah.recorder.data.Take
import com.faah.recorder.data.formatClock
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.editor.ConfirmSheet
import com.faah.recorder.ui.editor.GALLERY_SAVE_FAILED
import com.faah.recorder.ui.editor.SAVED_TO_GALLERY
import com.faah.recorder.ui.editor.TOAST_MS
import com.faah.recorder.ui.editor.ToastMessage
import com.faah.recorder.ui.editor.ToastPill
import com.faah.recorder.ui.editor.saveTakeToGallery
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.util.VideoExport
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEFAULT_ASPECT = 9f / 16f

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
            toast = ToastMessage(if (saved) SAVED_TO_GALLERY else GALLERY_SAVE_FAILED)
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
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            setUseController(true)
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
                toast?.let {
                    ToastPill(it.text, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
                }
            }
        }
        ReviewActions(
            saved = take.isInGallery,
            saving = saving,
            onShare = { VideoExport.share(context, file) },
            onSave = ::save,
            onRecordAgain = onRecordAgain,
            onAskDelete = { confirmRedo = true },
        )
    }

    if (confirmRedo) {
        ConfirmSheet(
            title = "Apagar este take e regravar?",
            text = "O vídeo sai do celular e a câmera abre de novo, com o texto no começo.",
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

@Composable
private fun ReviewHeader(title: String, subtitle: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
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
    onShare: () -> Unit,
    onSave: () -> Unit,
    onRecordAgain: () -> Unit,
    onAskDelete: () -> Unit,
) {
    val labelStyle = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onShare,
                modifier = Modifier.weight(1f).height(52.dp),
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
                modifier = Modifier.weight(1f).height(52.dp),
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
                LucideIcon(if (saved) Ic.Check else Ic.Download, null, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                Text(if (saved) "Salvo na galeria" else "Salvar na galeria", style = labelStyle, maxLines = 1)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(
                onClick = onRecordAgain,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = Faah.Text),
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) {
                LucideIcon(Ic.Video, null, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                Text("Gravar outro take", style = labelStyle, maxLines = 1)
            }
            TextButton(
                onClick = onAskDelete,
                modifier = Modifier.weight(1f).height(48.dp),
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

/** Same formula as Media3's PlayerView, which already receives rotated sizes. */
private fun VideoSize.displayAspect(): Float =
    if (width <= 0 || height <= 0) DEFAULT_ASPECT else width * pixelWidthHeightRatio / height
