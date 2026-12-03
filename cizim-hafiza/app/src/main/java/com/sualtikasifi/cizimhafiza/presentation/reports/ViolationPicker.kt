package com.sualtikasifi.cizimhafiza.presentation.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sualtikasifi.cizimhafiza.domain.model.DrawingStroke
import com.sualtikasifi.cizimhafiza.domain.model.PenaltyEvidence
import com.sualtikasifi.cizimhafiza.domain.model.ViolationNotice
import com.sualtikasifi.cizimhafiza.domain.model.ViolationReason
import com.sualtikasifi.cizimhafiza.presentation.common.StrokeCanvas
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Console
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSurface
import com.sualtikasifi.cizimhafiza.presentation.reports.console.ConsoleSwitchRow
import com.sualtikasifi.cizimhafiza.presentation.reports.console.Overline

/** One drawing the reviewer can attach to the notice: the word and what was drawn for it. */
data class PickableDrawing(val word: String, val strokes: List<DrawingStroke>)

/**
 * The step before a penalty is written: the reviewer picks why (one of [ViolationReason]), which drawings the player
 * should see (all, some or one) and, when [nickname] is given, whether the name goes too. The player's app shows all
 * of it in a window before the penalty card. Picking no reason writes the penalty as before, without a notice.
 */
@Composable
fun ViolationPickerDialog(
    title: String,
    body: String?,
    drawings: List<PickableDrawing>,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (ViolationNotice?) -> Unit,
    nickname: String? = null,
    initialReason: ViolationReason? = null,
    preselectAll: Boolean = false
) {
    var reason by remember { mutableStateOf(initialReason) }
    var picked by remember { mutableStateOf(if (preselectAll) drawings.indices.toSet() else emptySet()) }
    var withName by remember { mutableStateOf(initialReason == ViolationReason.NAME) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Console.Surface,
        title = { Text(title, style = Console.Body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)) },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (body != null) Text(body, style = Console.Small)
                Overline("Oyuncuya gösterilecek sebep")
                ReasonDropdown(reason, onSelect = { r ->
                    reason = r
                    if (r == ViolationReason.NAME && nickname != null) withName = true
                })
                if (reason == null) Text("Sebep seçmezsen oyuncu yalnızca cezayı görür.", style = Console.Small.copy(color = Console.InkMuted))
                if (drawings.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Overline("Gösterilecek çizimler (${picked.size}/${drawings.size})", Modifier.weight(1f))
                        TextButton(onClick = { picked = if (picked.size == drawings.size) emptySet() else drawings.indices.toSet() }) {
                            Text(if (picked.size == drawings.size) "Hiçbiri" else "Tümü", style = Console.Label.copy(color = Console.Accent))
                        }
                    }
                    drawings.indices.chunked(5).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { i ->
                                DrawingTile(drawings[i], selected = i in picked, modifier = Modifier.weight(1f)) {
                                    picked = if (i in picked) picked - i else picked + i
                                }
                            }
                            repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                if (nickname != null) {
                    ConsoleSwitchRow(title = "Kullanıcı adını göster", subtitle = nickname, checked = withName, onChange = { withName = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val notice = reason?.let { r ->
                    ViolationNotice(
                        reason = r,
                        evidence = picked.sorted().map { PenaltyEvidence(drawings[it].word, drawings[it].strokes) },
                        badName = nickname?.takeIf { withName }
                    )
                }
                onConfirm(notice)
            }) { Text(if (reason == null) confirmLabel else "$confirmLabel ve bildir", color = Console.Critical) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } }
    )
}

/** The reason as one field that opens a list, so ten choices take one line of the page instead of ten. */
@Composable
fun ReasonDropdown(selected: ViolationReason?, onSelect: (ViolationReason?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        ConsoleSurface(Modifier.fillMaxWidth(), onClick = { open = true }) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    selected?.panelLabel ?: "Sebep seç (isteğe bağlı)",
                    style = Console.Body.copy(color = if (selected == null) Console.InkMuted else Console.Ink),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Console.InkSecondary)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Console.Surface) {
            if (selected != null) DropdownMenuItem(text = { Text("Sebep yok", style = Console.Body) }, onClick = { onSelect(null); open = false })
            ViolationReason.entries.forEach { r ->
                DropdownMenuItem(text = { Text(r.panelLabel, style = Console.Body) }, onClick = { onSelect(r); open = false })
            }
        }
    }
}

@Composable
private fun DrawingTile(item: PickableDrawing, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(Color.White)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) Console.Critical else Console.Border, shape)
                .clickable(onClick = onClick)
        ) {
            StrokeCanvas(strokes = item.strokes, modifier = Modifier.fillMaxSize().padding(5.dp), strokeWidthPx = 4f)
            if (selected) {
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(16.dp).background(Console.Critical, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(item.word, style = Console.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
