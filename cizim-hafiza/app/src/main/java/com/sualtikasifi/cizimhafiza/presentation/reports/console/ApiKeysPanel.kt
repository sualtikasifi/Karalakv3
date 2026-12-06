package com.sualtikasifi.cizimhafiza.presentation.reports.console

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.StudioViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.setElevenKey

/**
 * The one place the panel's two API keys are typed in: OpenRouter (the assistant and the video studio's writing) and
 * ElevenLabs (Karalak's voice). Both live encrypted on this phone only. It uses the same view models as the assistant
 * and the studio, so what is saved here is what they read, with nothing to restart.
 */
@Composable
fun ApiKeysPanel(
    assistant: AssistantViewModel = hiltViewModel(),
    studio: StudioViewModel = hiltViewModel()
) {
    val a by assistant.state.collectAsState()
    val s by studio.state.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        KeyCard(
            title = "OpenRouter",
            usedFor = "Asistan ve Video Stüdyosu'ndaki yazı üretimi",
            saved = a.hasKey,
            hint = if (a.hasKey) "Kayıtlı: ${a.keyPreview}" else null,
            placeholder = "sk-or-…",
            linkText = "openrouter.ai/settings/keys",
            linkUrl = "https://openrouter.ai/settings/keys",
            onSave = { assistant.saveSettings(it, a.model, a.webSearch) },
            onForget = assistant::forgetKey
        )
        KeyCard(
            title = "ElevenLabs",
            usedFor = "Karalak'ın sesi (videoların seslendirmesi)",
            saved = s.eleven.keySet,
            hint = if (s.eleven.keySet) "Kayıtlı: …${s.eleven.keyHint}" else null,
            placeholder = "ElevenLabs API anahtarı",
            linkText = "elevenlabs.io/app/settings/api-keys",
            linkUrl = "https://elevenlabs.io/app/settings/api-keys",
            onSave = { studio.setElevenKey(it) },
            onForget = { studio.setElevenKey("") }
        )
        Text("Anahtarlar yalnızca bu telefonda, şifrelenerek saklanır; uygulamaya, yedeğe ya da sunucuya gitmez.", style = Console.Small, modifier = Modifier.padding(horizontal = 2.dp))
    }
}

@Composable
private fun KeyCard(
    title: String, usedFor: String, saved: Boolean, hint: String?, placeholder: String,
    linkText: String, linkUrl: String, onSave: (String) -> Unit, onForget: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    ConsoleCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Key, contentDescription = null, tint = Console.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, style = Console.Subtitle, modifier = Modifier.weight(1f))
            Text(
                if (saved) "Kayıtlı" else "Girilmemiş",
                style = Console.Label.copy(color = if (saved) Console.Teal else Console.Critical, fontWeight = FontWeight.SemiBold)
            )
        }
        Text(usedFor, style = Console.Small, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(8.dp))
        ConsoleTextField(
            value = draft, onValueChange = { draft = it.trim() },
            label = "API anahtarı",
            placeholder = hint?.let { "$it (değiştirmek için yapıştır)" } ?: placeholder,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(linkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = Console.Accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(linkText, style = Console.Label.copy(color = Console.Accent, fontWeight = FontWeight.SemiBold))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(12.dp), color = if (draft.isNotBlank()) Console.Accent else Console.Grid,
                modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = draft.isNotBlank()) { onSave(draft); draft = "" }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Kaydet", style = Console.Subtitle.copy(color = if (draft.isNotBlank()) Color.White else Console.InkMuted))
                }
            }
            if (saved) {
                Surface(
                    shape = RoundedCornerShape(12.dp), color = Console.Surface, border = BorderStroke(1.dp, Console.Border),
                    modifier = Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).clickable { onForget() }
                ) { Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text("Anahtarı sil", style = Console.Subtitle.copy(color = Console.Critical)) } }
            }
        }
    }
}
