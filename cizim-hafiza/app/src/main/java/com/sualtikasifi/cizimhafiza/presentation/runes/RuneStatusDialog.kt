package com.sualtikasifi.cizimhafiza.presentation.runes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.domain.model.RuneEffect
import com.sualtikasifi.cizimhafiza.domain.model.RuneEffects
import com.sualtikasifi.cizimhafiza.domain.model.RuneGates
import com.sualtikasifi.cizimhafiza.domain.model.RuneTree
import com.sualtikasifi.cizimhafiza.domain.model.RuneUnit
import com.sualtikasifi.cizimhafiza.presentation.common.LetteredText
import com.sualtikasifi.cizimhafiza.presentation.common.closeButtonShadow
import com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont
import java.text.NumberFormat

/** Where the once-a-day / once-a-month abilities stand right now, read when the window opens. */
data class RuneAbilityState(
    val instantReady: Boolean,
    val bestFriendReady: Boolean,
    val insuranceReady: Boolean,
    val reserveWaiting: Boolean
)

private val Ink = Color(0xFF3A2416)
private val LabelColor = Color(0xFF9A5418)
private val Faded = Color(0xFF9A8670)
private val Good = Color(0xFF2E7D32)

/** The stat effects in the order the window lists them, with the label of each. */
private val statRows: List<Pair<RuneEffect, Int>> = listOf(
    RuneEffect.WORD to R.string.rune_stat_word,
    RuneEffect.WIN to R.string.rune_stat_win,
    RuneEffect.LOGIN to R.string.rune_stat_login,
    RuneEffect.DAILY to R.string.rune_stat_daily,
    RuneEffect.CHEST to R.string.rune_stat_chest,
    RuneEffect.CJOKER to R.string.rune_stat_cjoker,
    RuneEffect.DISC to R.string.rune_stat_disc,
    RuneEffect.DJ to R.string.rune_stat_dj,
    RuneEffect.XP to R.string.rune_stat_xp,
    RuneEffect.CTIME to R.string.rune_stat_ctime,
    RuneEffect.ADCD to R.string.rune_stat_adcd,
    RuneEffect.ROOM to R.string.rune_stat_room,
    RuneEffect.HOST to R.string.rune_stat_host
)

/** Effects that take something away (a price, a wait) rather than add: written "-%10". */
private val reductions = setOf(RuneEffect.DISC, RuneEffect.CTIME, RuneEffect.ADCD)

/**
 * "Rün Durumu": everything the rune map has given the player on one page. A summary card on top (the whole map's progress as a
 * ring gauge, the player's level and the gold spent), one small gauge per ring of the map, then every bonus with its icon and a
 * bar towards its top (the ones that already work first), the abilities with a coloured badge for today's state, and the
 * rune-only rewards collected. Opened from the centre of the map.
 */
@Composable
fun RuneStatusDialog(levels: Map<String, Int>, playerLevel: Int, abilities: RuneAbilityState, onDismiss: () -> Unit) {
    val numbers = NumberFormat.getIntegerInstance()
    // A slow golden breath around the window and a soft spring on the way in: the frame feels alive without moving anything
    // the player has to read.
    val breath by rememberInfiniteTransition(label = "runeStatusGlow").animateFloat(
        initialValue = 0.28f, targetValue = 0.62f,
        animationSpec = infiniteRepeatable(tween(2300, easing = LinearEasing), RepeatMode.Reverse), label = "glow"
    )
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 340f)) }
    // Gauges and bars fill up once as the window opens.
    val fill = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fill.animateTo(1f, tween(1100, delayMillis = 150, easing = FastOutSlowInEasing)) }
    val grow = fill.value
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .graphicsLayer {
                    val e = enter.value
                    scaleX = 0.88f + 0.12f * e
                    scaleY = 0.88f + 0.12f * e
                    alpha = (e * 3f).coerceIn(0f, 1f)
                }
                .drawBehind {
                    val r = 34.dp.toPx()
                    val spread = 11.dp.toPx() * (0.6f + breath)
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            0f to Color(0xFFFFC94A).copy(alpha = breath),
                            1f to Color.Transparent,
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = maxOf(size.width, size.height) * 0.62f
                        ),
                        topLeft = Offset(-spread, -spread),
                        size = androidx.compose.ui.geometry.Size(size.width + spread * 2, size.height + spread * 2),
                        cornerRadius = CornerRadius(r + spread)
                    )
                }
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .sliced(R.drawable.rune_ui_card, srcCorner = 58, dstCorner = 26.dp)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LetteredText(text = stringResource(R.string.rune_status_title), size = 30.sp, title = true)
            Spacer(Modifier.size(4.dp))
            Box(
                Modifier.fillMaxWidth(0.7f).height(2.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFD9A441), Color.Transparent)))
            )
            Spacer(Modifier.size(10.dp))
            val scroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .fadeEdges(scroll)
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val runes = RuneTree.all.filter { it.id != RuneTree.ROOT_ID }
                val boughtLevels = runes.sumOf { RuneTree.levelOf(levels, it.id) }
                val allLevels = runes.sumOf { it.maxLevel }.coerceAtLeast(1)
                val spent = runes.sumOf { r -> (0 until RuneTree.levelOf(levels, r.id)).sumOf { RuneGates.price(r, it) ?: 0 } }

                // ── Summary ──
                SummaryCard(
                    progress = boughtLevels.toFloat() / allLevels * grow,
                    bought = boughtLevels, total = allLevels,
                    playerLevel = playerLevel, spent = numbers.format(spent)
                )

                // ── The rings of the map ──
                val rings = (1..4).filter { ring -> RuneTree.all.any { it.ring == ring } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rings.forEach { ring ->
                        val label = if (ring == 4) stringResource(R.string.rune_status_ring_legend) else stringResource(R.string.rune_status_ring, ring)
                        val open = RuneTree.ringOpen(levels, ring, playerLevel)
                        RingChip(
                            label = label,
                            open = open,
                            progress = if (open) RuneTree.ringProgress(levels, ring) else 0f,
                            grow = grow,
                            needs = RuneGates.levelFor(ring),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // ── Bonuses: the ones that already work first ──
                SectionTitle(stringResource(R.string.rune_status_bonuses))
                val bonuses = statRows.map { (effect, labelRes) ->
                    val now = RuneEffects.total(levels, effect)
                    val top = RuneEffects.capOf(effect) ?: RuneTree.all.filter { it.effect == effect }.sumOf { it.maxLevel * it.perLevel }
                    Triple(effect, labelRes, now to top)
                }.sortedByDescending { (_, _, nt) -> if (nt.first > 0) 1 else 0 }
                bonuses.forEach { (effect, labelRes, nt) ->
                    val (now, top) = nt
                    BonusRow(
                        effect = effect,
                        label = stringResource(labelRes),
                        value = statText(effect, now),
                        top = statText(effect, top),
                        progress = (if (top > 0) now.toFloat() / top else 0f) * grow,
                        active = now > 0
                    )
                }

                // ── Abilities ──
                val abilityRunes = runes.filter { it.effect.unit == RuneUnit.FLAG && it.effect != RuneEffect.STYLE }
                if (abilityRunes.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.rune_status_abilities))
                    abilityRunes.forEach { rune ->
                        val owned = RuneTree.levelOf(levels, rune.id) >= 1
                        val ready = when (rune.effect) {
                            RuneEffect.INSTANT -> abilities.instantReady
                            RuneEffect.BEST -> abilities.bestFriendReady
                            RuneEffect.INSURE -> abilities.insuranceReady
                            RuneEffect.RESERVE -> abilities.reserveWaiting
                            else -> true
                        }
                        val state = when {
                            !owned -> R.string.rune_status_locked
                            rune.effect == RuneEffect.INSTANT -> if (abilities.instantReady) R.string.rune_status_ready_today else R.string.rune_status_used_today
                            rune.effect == RuneEffect.BEST -> if (abilities.bestFriendReady) R.string.rune_status_ready_today else R.string.rune_status_used_today
                            rune.effect == RuneEffect.INSURE -> if (abilities.insuranceReady) R.string.rune_status_ready_month else R.string.rune_status_used_month
                            rune.effect == RuneEffect.RESERVE -> if (abilities.reserveWaiting) R.string.rune_status_reserve_full else R.string.rune_status_reserve_empty
                            else -> R.string.rune_status_on
                        }
                        BadgeRow(
                            iconKey = rune.effect.iconKey, emoji = rune.effect.emoji, runeId = rune.id,
                            label = stringResource(rune.nameRes), badge = stringResource(state),
                            look = when { !owned -> BadgeLook.Locked; ready -> BadgeLook.Good; else -> BadgeLook.Waiting }
                        )
                    }
                }

                // ── Rune-only rewards: only while some rune gives one ──
                val style = runes.filter { it.effect == RuneEffect.STYLE }
                if (style.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.rune_status_collection) + "  ·  ${style.count { RuneTree.levelOf(levels, it.id) >= 1 }} / ${style.size}")
                    style.forEach { rune ->
                        val owned = RuneTree.levelOf(levels, rune.id) >= 1
                        BadgeRow(
                            iconKey = rune.effect.iconKey, emoji = rune.effect.emoji, runeId = rune.id,
                            label = stringResource(rune.nameRes),
                            badge = stringResource(if (owned) R.string.rune_status_owned else R.string.rune_status_locked),
                            look = if (owned) BadgeLook.Good else BadgeLook.Locked
                        )
                    }
                }
                Spacer(Modifier.size(2.dp))
            }
            Spacer(Modifier.size(14.dp))
            // The painted, shadowed Kapat of every other window in the game, not a flat orange bar.
            com.sualtikasifi.cizimhafiza.presentation.common.PaintedPillButton(
                text = stringResource(R.string.close),
                onClick = onDismiss,
                primary = true,
                height = 50.dp,
                textSize = 19.sp,
                modifier = Modifier.fillMaxWidth(0.62f).then(Modifier.closeButtonShadow())
            )
        }
        }
    }
}

/** Lets the list melt into the parchment at its top and bottom edge when there is more to scroll, instead of cutting a line in half. */
private fun Modifier.fadeEdges(scroll: ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = 16.dp.toPx()
        if (scroll.value > 0) drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = fade), size = androidx.compose.ui.geometry.Size(size.width, fade), blendMode = BlendMode.DstIn
        )
        if (scroll.value < scroll.maxValue) drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fade, endY = size.height),
            topLeft = Offset(0f, size.height - fade), size = androidx.compose.ui.geometry.Size(size.width, fade), blendMode = BlendMode.DstIn
        )
    }

@Composable
private fun statText(effect: RuneEffect, value: Int): String = when {
    effect.unit == RuneUnit.COUNT -> stringResource(R.string.rune_status_count, value)
    effect in reductions -> stringResource(R.string.rune_status_minus, value)
    else -> stringResource(R.string.rune_tile_pct, value)
}

private val PanelShape = RoundedCornerShape(16.dp)
private val PanelFill = Brush.verticalGradient(listOf(Color(0xFFFFF7E6), Color(0xFFF6E3BE)))
private val PanelRim = Color(0xFFD9B271)
private val GoldArc = listOf(Color(0xFFF2C14E), Color(0xFFE8A33A), Color(0xFFD9822B), Color(0xFFF2C14E))

/** A round gauge: a faint track and a gold arc from the top, clockwise; [content] sits in its middle. */
@Composable
private fun Gauge(progress: Float, size: Dp, stroke: Dp, track: Color = Color(0x26523112), content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2f
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(w))
            val sweep = 360f * progress.coerceIn(0f, 1f)
            if (sweep > 0.5f) {
                rotate(-90f) {
                    drawArc(
                        Brush.sweepGradient(GoldArc), 0f, sweep, useCenter = false,
                        topLeft = Offset(inset, inset), size = arcSize, style = Stroke(w, cap = StrokeCap.Round)
                    )
                }
            }
        }
        content()
    }
}

/** The summary on top: the map's progress as a large gauge, and the player's level and the gold spent beside it. */
@Composable
private fun SummaryCard(progress: Float, bought: Int, total: Int, playerLevel: Int, spent: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(PanelShape)
            .background(PanelFill)
            .border(1.5.dp, PanelRim, PanelShape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Gauge(progress = progress, size = 92.dp, stroke = 9.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$bought", fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = Ink, lineHeight = 26.sp)
                Text("/ $total", fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Faded, lineHeight = 13.sp)
            }
        }
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.rune_status_rune_levels),
                fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = LabelColor, maxLines = 2, lineHeight = 17.sp
            )
            SummaryStat(label = stringResource(R.string.rune_status_player_level), value = playerLevel.toString()) {
                Box(
                    Modifier.size(22.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFF8CC0FF), Color(0xFF2A62C8))))
                        .border(1.5.dp, Color(0xFF1C4A9A), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text("★", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold) }
            }
            SummaryStat(label = stringResource(R.string.rune_status_spent), value = spent) {
                Image(painterResource(R.drawable.icon_gold_coin), contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, icon: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0x1A8A5A1E)).padding(start = 5.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.size(7.dp))
        Text(label, fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Faded, maxLines = 1, modifier = Modifier.weight(1f))
        Text(value, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Ink, maxLines = 1)
    }
}

/** One ring of the map: a small gauge with its share bought, or a lock and the level that opens it. */
@Composable
private fun RingChip(label: String, open: Boolean, progress: Float, grow: Float, needs: Int, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (open) PanelFill else Brush.verticalGradient(listOf(Color(0xFFEDE4D3), Color(0xFFE0D4BD))))
            .border(1.dp, if (open) PanelRim else Color(0xFFCBBB9E), RoundedCornerShape(14.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (open) {
            Gauge(progress = progress * grow, size = 46.dp, stroke = 5.dp) {
                Text(
                    stringResource(R.string.rune_status_percent, (progress * 100).toInt()),
                    fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = Ink
                )
            }
        } else {
            Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0x1F523112)), contentAlignment = Alignment.Center) {
                RuneIcon("lock", "🔒", 24.dp, Modifier.alpha(0.75f))
            }
        }
        Spacer(Modifier.size(5.dp))
        Text(
            label, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, lineHeight = 13.sp,
            color = if (open) LabelColor else Faded, textAlign = TextAlign.Center, maxLines = 2
        )
        if (!open) {
            Text(
                stringResource(R.string.rune_status_ring_needs, needs),
                fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Faded, maxLines = 1
            )
        }
    }
}

/** A section title: the words between two gold rules. */
@Composable
private fun SectionTitle(text: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.5.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFD9A441)))))
        Text(
            text, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Ink,
            modifier = Modifier.padding(horizontal = 10.dp), maxLines = 1
        )
        Box(Modifier.weight(1f).height(1.5.dp).background(Brush.horizontalGradient(listOf(Color(0xFFD9A441), Color.Transparent))))
    }
}

/** A round plate for an icon, so every row starts on the same picture. */
@Composable
private fun IconPlate(iconKey: String, emoji: String, runeId: String?, dim: Boolean) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .background(if (dim) Brush.verticalGradient(listOf(Color(0xFFEDE4D3), Color(0xFFDCCFB6))) else Brush.verticalGradient(listOf(Color(0xFFFFE7A8), Color(0xFFF2C46A))))
            .border(1.5.dp, if (dim) Color(0xFFCBBB9E) else Color(0xFFD99A3A), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        RuneIcon(iconKey, emoji, 26.dp, Modifier.alpha(if (dim) 0.45f else 1f), runeId = runeId)
    }
}

/** One bonus: its icon, its name over a bar towards its top, and the value now with the top after it. */
@Composable
private fun BonusRow(effect: RuneEffect, label: String, value: String, top: String, progress: Float, active: Boolean) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (active) Color(0x24E8A33A) else Color(0x12523112))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconPlate(effect.iconKey, effect.emoji, null, dim = !active)
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label, fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    color = if (active) Ink else Faded, maxLines = 1, modifier = Modifier.weight(1f)
                )
                Text(value, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = if (active) Good else Faded, maxLines = 1)
                Text(" / $top", fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Faded, maxLines = 1)
            }
            Spacer(Modifier.size(5.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x26523112))) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(RoundedCornerShape(3.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFE8A33A), Color(0xFFF2C14E))))
                )
            }
        }
    }
}

private enum class BadgeLook(val fill: Color, val text: Color) {
    Good(Color(0xFFDDF2D4), Color(0xFF2E7D32)),
    Waiting(Color(0xFFFCE7C2), Color(0xFFB8610F)),
    Locked(Color(0x1F523112), Color(0xFF9A8670))
}

/** An ability or a reward: its icon and name, and a coloured badge with its state (ready, used, locked …). */
@Composable
private fun BadgeRow(iconKey: String, emoji: String, runeId: String?, label: String, badge: String, look: BadgeLook) {
    val dim = look == BadgeLook.Locked
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (dim) Color(0x12523112) else Color(0x24E8A33A))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconPlate(iconKey, emoji, runeId, dim = dim)
        Spacer(Modifier.size(10.dp))
        Text(
            label, fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 14.sp,
            color = if (dim) Faded else Ink, maxLines = 1, modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.size(6.dp))
        Text(
            badge, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = look.text, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(look.fill).padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
