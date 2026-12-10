package com.faah.recorder.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faah.recorder.app
import com.faah.recorder.camera.CameraCapabilities
import com.faah.recorder.camera.CameraEngine
import com.faah.recorder.ui.Ic
import com.faah.recorder.ui.LucideIcon
import com.faah.recorder.ui.record.SettingsTabs
import com.faah.recorder.ui.theme.Faah
import com.faah.recorder.ui.theme.Inter
import com.faah.recorder.ui.theme.pressScale

/** The same Teleprompter and Câmera settings as the record screen's sheet, reachable from the script list. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val prompter by app.settings.prompter.collectAsStateWithLifecycle()
    val camera by app.settings.camera.collectAsStateWithLifecycle()

    // Only reads what the front camera supports; nothing is bound, so the camera stays off.
    val engine = remember { CameraEngine(context) }
    DisposableEffect(engine) { onDispose { engine.close() } }
    LaunchedEffect(engine) { engine.loadCapabilities() }
    val capabilities by engine.capabilities.collectAsStateWithLifecycle()
    val effectsAvailable by engine.effectsAvailable.collectAsStateWithLifecycle()

    val backSource = remember { MutableInteractionSource() }
    Surface(Modifier.fillMaxSize(), color = Faah.Ink, contentColor = Faah.Text) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, end = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.pressScale(backSource).size(48.dp), interactionSource = backSource) {
                    LucideIcon(Ic.Back, "Voltar", size = 24.dp, tint = Faah.Text)
                }
                Spacer(Modifier.width(4.dp))
                Text("Ajustes", style = TextStyle(fontFamily = Inter, fontSize = 22.sp, fontWeight = FontWeight.Bold))
            }
            SettingsTabs(
                prompter = prompter,
                camera = camera,
                capabilities = capabilities ?: CameraCapabilities.MINIMAL,
                effectsAvailable = effectsAvailable,
                isRecording = false,
                onPrompterChange = app.settings::updatePrompter,
                onCameraChange = { transform -> app.settings.updateCamera(transform) },
                onEditBox = null,
                onResetBox = {
                    app.settings.updatePrompter { it.copy(portraitBox = null, landscapeBox = null) }
                    Toast.makeText(context, "Caixa de volta para perto da câmera", Toast.LENGTH_SHORT).show()
                },
                fillHeight = true,
            )
        }
    }
}
