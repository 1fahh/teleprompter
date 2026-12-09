package com.faah.recorder.ui.list

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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

private val WHITESPACE = Regex("\\s+")

@Composable
fun ScriptListScreen(onOpenScript: (scriptId: String) -> Unit, onNewScript: () -> Unit) {
    val app = LocalContext.current.app
    val scripts by app.scripts.scripts.collectAsStateWithLifecycle()
    val prompter by app.settings.prompter.collectAsStateWithLifecycle()

    Scaffold(containerColor = Faah.Ink, contentWindowInsets = WindowInsets(0)) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { Header(count = scripts.size, wpm = prompter.wpm) }
                if (scripts.isEmpty()) {
                    item { EmptyState(Modifier.fillMaxWidth().fillParentMaxHeight(0.7f)) }
                } else {
                    items(scripts, key = { it.id }) { script ->
                        ScriptCard(script = script, wpm = prompter.wpm, onClick = { onOpenScript(script.id) })
                    }
                }
                item { ShareHint() }
            }

            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
            ) {
                Button(
                    onClick = onNewScript,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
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

@Composable
private fun Header(count: Int, wpm: Int) {
    val scriptsLabel = if (count == 1) "1 roteiro" else "$count roteiros"
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp, end = 4.dp, bottom = 10.dp)) {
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
}

@Composable
private fun ScriptCard(script: Script, wpm: Int, onClick: () -> Unit) {
    val preview = script.body.trim().replace(WHITESPACE, " ")
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Faah.Surface,
        border = BorderStroke(1.dp, Faah.Line),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    }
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
private fun ShareHint() {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, top = 14.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LucideIcon(Ic.Share, null, modifier = Modifier.padding(top = 2.dp), size = 16.dp, tint = Faah.Muted)
        Text(
            "Escreveu o texto em outro app? Use “Compartilhar” e escolha o Faah: ele vira um roteiro novo.",
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 20.sp),
            color = Faah.Muted,
        )
    }
}

private fun wordsLabel(count: Int): String = if (count == 1) "1 palavra" else "$count palavras"
