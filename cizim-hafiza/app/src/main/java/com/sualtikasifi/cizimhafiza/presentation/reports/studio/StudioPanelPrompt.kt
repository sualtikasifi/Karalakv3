package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PromptKind

/**
 * The prompt of a button ([PromptKind]) as the developer can read and change it: the role the assistant is given and the
 * prompt body with its `{{places}}`. "Kaydet" keeps them on the phone (the next press of the button uses them),
 * "Varsayılan" brings the studio's own text back, "Kaydet ve üret" keeps and runs [onRun]. [intro] is room for a field the
 * button's own screen had (the hook's "fikrim"); [onSave] runs whenever the texts are kept.
 */
@Composable
internal fun PromptEditorDialog(
    kind: PromptKind,
    vm: StudioViewModel,
    runLabel: String,
    onRun: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit = {},
    intro: (@Composable ColumnScope.() -> Unit)? = null
) {
    var system by remember { mutableStateOf(vm.customPromptSystem(kind) ?: kind.defaultSystem) }
    var body by remember { mutableStateOf(vm.customPromptBody(kind) ?: kind.defaultBody) }
    var custom by remember { mutableStateOf(vm.customPromptSystem(kind) != null || vm.customPromptBody(kind) != null) }
    fun keep() { vm.savePrompt(kind, system, body); onSave(); custom = vm.customPromptSystem(kind) != null || vm.customPromptBody(kind) != null }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(12.dp), shape = RoundedCornerShape(20.dp), color = Color.White) {
            Column(Modifier.padding(16.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Text(kind.title, style = Console.Subtitle)
                    Text(
                        "Asistana giden metin. Değiştir ve Kaydet'e bas: sonraki her üretim bunu kullanır (bu telefonda saklanır). {{…}} yerleri gönderirken gerçek bilgiyle dolar; birini silersen o bilgi asistana gitmez.",
                        style = Console.Small, modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(if (custom) "Şu an: senin kaydettiğin prompt kullanılıyor." else "Şu an: stüdyonun kendi promptu kullanılıyor.", style = Console.Small.copy(color = if (custom) Console.AccentInk else Console.InkMuted), modifier = Modifier.padding(top = 4.dp))
                    intro?.invoke(this)
                    Field("Rol (asistana kim olduğu söylenir)", system, { system = it }, lines = 6)
                    Field("Prompt", body, { body = it }, lines = 18)
                    Text(
                        "Yer tutucular: " + kind.placeholders.joinToString(" · ") { "{{${it.first}}} = ${it.second}" },
                        style = Console.Small, modifier = Modifier.padding(top = 8.dp)
                    )
                    Text("Cevabın biçimi (JSON ve alanları) sabittir ve promptun sonuna kendiliğinden eklenir; onu bozamazsın.", style = Console.Small, modifier = Modifier.padding(top = 4.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    ActionButton(Icons.Filled.Refresh, "Varsayılan", Console.Surface, Console.Ink, Modifier.weight(1f)) { system = kind.defaultSystem; body = kind.defaultBody }
                    ActionButton(Icons.Filled.Check, "Kaydet", Console.Surface, Console.Ink, Modifier.weight(1f)) { keep(); onDismiss() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    ActionButton(Icons.Filled.AutoAwesome, runLabel, Console.Accent, Color.White, Modifier.weight(1.4f)) { keep(); onDismiss(); onRun() }
                    ActionButton(Icons.Filled.Check, "Vazgeç", Console.Surface, Console.Ink, Modifier.weight(1f)) { onDismiss() }
                }
            }
        }
    }
}
