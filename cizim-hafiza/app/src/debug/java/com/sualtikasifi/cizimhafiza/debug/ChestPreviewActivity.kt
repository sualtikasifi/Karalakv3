package com.sualtikasifi.cizimhafiza.debug

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import com.sualtikasifi.cizimhafiza.domain.model.Chest
import com.sualtikasifi.cizimhafiza.domain.model.ChestTier
import com.sualtikasifi.cizimhafiza.presentation.chests.ChestDetailDialog
import com.sualtikasifi.cizimhafiza.presentation.theme.CizimHafizaTheme

/**
 * Debug builds only: shows the chest window on its own so its layout can be looked at in the CI emulator.
 * Extras: tier = silver|gold|rare, state = start|unlocking|ready|busy|used|won|announce|announce_long|gift|gift_blocked|gift_inbox|report|phrases|invite (won = the "you won a chest" window; announce* = the developer-panel notice window).
 */
@dagger.hilt.android.AndroidEntryPoint
class ChestPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tier = when (intent.getStringExtra("tier")) {
            "gold" -> ChestTier.GOLD
            "rare" -> ChestTier.RARE
            else -> ChestTier.SILVER
        }
        val state = intent.getStringExtra("state") ?: "start"
        val now = System.currentTimeMillis()
        val chest = when (state) {
            "unlocking", "used" -> Chest("x", tier, unlockStartedAtMillis = now - tier.unlockDurationMillis * 4 / 10)
            "ready" -> Chest("x", tier, unlockStartedAtMillis = now - tier.unlockDurationMillis - 1000)
            else -> Chest("x", tier)
        }
        setContent {
            CizimHafizaTheme {
                // the tuning arrows (when the mode is on in the title_nudge preference), as in MainActivity
                com.sualtikasifi.cizimhafiza.presentation.common.TitleNudgeOverlay()
                if (state.startsWith("announce")) {
                    val long = state == "announce_long"
                    com.sualtikasifi.cizimhafiza.presentation.common.AnnouncementDialog(
                        title = if (long) "Yeni sezon başladı: Bahar Festivali ve sürpriz ödüller seni bekliyor!" else "Öğretmenler gününüz kutlu olsun!",
                        body = if (long) "Bu hafta boyunca her günlük meydan okuma ekstra altın veriyor. Arkadaşlarınla düello yap, ligde yüksel ve özel Bahar kasasını kazan. Ayrıntılar için Ayarlar > Hakkında bölümüne göz atabilirsin. İyi eğlenceler!\n\nKodu girmeyi unutma: BAHAR2026" else "\"OGRETMEN\" kodu ile 500 altını kap!",
                        onClose = { finish() }
                    )
                    return@CizimHafizaTheme
                }
                if (state == "invite") {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                        com.sualtikasifi.cizimhafiza.presentation.common.IncomingInviteBanner(
                            invite = com.sualtikasifi.cizimhafiza.domain.model.MatchInvite("i", "u", "Karalak4365", "123456", 0L),
                            isResponding = false, onAccept = {}, onDecline = {}
                        )
                    }
                    return@CizimHafizaTheme
                }
                if (state == "phrases") {
                    com.sualtikasifi.cizimhafiza.presentation.online.PhrasesWindow(
                        phrases = com.sualtikasifi.cizimhafiza.presentation.online.PRESET_PHRASES,
                        onPick = { finish() },
                        onDismiss = { finish() }
                    )
                    return@CizimHafizaTheme
                }
                if (state == "report") {
                    com.sualtikasifi.cizimhafiza.presentation.common.ReportPlayerDialog(
                        nickname = "Karalak4365",
                        sendState = com.sualtikasifi.cizimhafiza.presentation.common.ReportSendState.Idle,
                        onReport = {},
                        onDismiss = { finish() }
                    )
                    return@CizimHafizaTheme
                }
                if (state == "titles") {
                    // a sign sized by its words (as on WoodScreen) and a two-line sign, both curved through TitleNudge
                    androidx.compose.foundation.layout.Column(
                        androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF6B3A1E)),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(40.dp)
                    ) {
                        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(80.dp))
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(300.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(androidx.compose.ui.res.stringResource(com.sualtikasifi.cizimhafiza.R.string.menu_play), 30.sp, title = true)
                        }
                        com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                            "Arkadaşlarınla\nYarış", 40.sp, maxLines = 2, title = true,
                            modifier = androidx.compose.ui.Modifier.size(300.dp, 120.dp)
                        )
                        // references: the same words not tuned (straight), and a single curved line in a sized box
                        com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                            "Düz Başlık", 34.sp, title = true, modifier = androidx.compose.ui.Modifier.size(300.dp, 60.dp)
                        )
                        com.sualtikasifi.cizimhafiza.presentation.common.LetteredText(
                            "Aylık Lig", 34.sp, title = true, modifier = androidx.compose.ui.Modifier.size(300.dp, 60.dp)
                        )
                    }
                    return@CizimHafizaTheme
                }
                if (state == "pen_picker") {
                    com.sualtikasifi.cizimhafiza.presentation.mainmenu.PenPickerSheet(
                        items = com.sualtikasifi.cizimhafiza.domain.model.PenSkin.entries.filter { it.isStoreItem || it.unlockLevel >= 0 }.take(18)
                            .mapIndexed { i, skin -> com.sualtikasifi.cizimhafiza.presentation.mainmenu.PenSkinUiItem(skin, unlocked = i < 6, selected = i == 1) },
                        onSelect = {}, onDismiss = { finish() }
                    )
                    return@CizimHafizaTheme
                }
                if (state == "avatar_picker") {
                    com.sualtikasifi.cizimhafiza.presentation.mainmenu.AvatarFramePickerSheet(
                        items = com.sualtikasifi.cizimhafiza.domain.model.AvatarFrame.entries
                            .mapIndexed { i, f -> com.sualtikasifi.cizimhafiza.presentation.mainmenu.AvatarFrameUiItem(f, unlocked = i < 8, selected = i == 2) },
                        photoSource = "DINO", onPhotoSource = {}, onSelect = {}, onDismiss = { finish() }
                    )
                    return@CizimHafizaTheme
                }
                if (state == "qm_search") {
                    // the player's own avatar in the glass; after a few seconds an opponent (the wolf) is "found"
                    val foundNow = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(30000); foundNow.value = true }
                    com.sualtikasifi.cizimhafiza.presentation.quickmatch.SearchingScene(
                        onBack = { finish() },
                        myPhoto = com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto.Res(com.sualtikasifi.cizimhafiza.R.drawable.avatar_gallery_panda),
                        found = if (foundNow.value) com.sualtikasifi.cizimhafiza.presentation.common.AvatarPhoto.Res(com.sualtikasifi.cizimhafiza.R.drawable.qm_av_wolf) else null
                    )
                    return@CizimHafizaTheme
                }
                if (state == "win_rating") {
                    com.sualtikasifi.cizimhafiza.presentation.common.RatingPromptDialog(onRate = {}, onDismiss = { finish() })
                    return@CizimHafizaTheme
                }
                if (state == "win_signin") {
                    com.sualtikasifi.cizimhafiza.presentation.common.SignInPromptDialog(onDismiss = { finish() })
                    return@CizimHafizaTheme
                }
                if (state == "win_chestlost") {
                    com.sualtikasifi.cizimhafiza.presentation.common.ChestLostDialog(onDismiss = { finish() }, onWatchAd = {})
                    return@CizimHafizaTheme
                }
                if (state == "guess") {
                    com.sualtikasifi.cizimhafiza.presentation.game.GuessScreen(
                        state = com.sualtikasifi.cizimhafiza.presentation.game.GamePhase.Guessing(
                            guessNumber = 2, totalGuesses = 5,
                            // `--ez cross true`: a drawing that runs through both bottom corners, so the puppy and the pots step aside
                            strokes = if (intent.getBooleanExtra("cross", false)) listOf(
                                listOf(0f to 100f, 25f to 20f, 50f to 70f, 75f to 10f, 100f to 100f).map { (x, y) -> com.sualtikasifi.cizimhafiza.domain.model.DrawingPoint(x * 6f, y * 6f) }
                            ) else emptyList(),
                            feedback = null, secondsLeft = 9, totalSeconds = 15,
                            isWarning = false, letterCount = 4, letterGroups = listOf(4), canSkip = true
                        ),
                        onSubmit = {}, onSkip = {}, jokers = mapOf(
                            com.sualtikasifi.cizimhafiza.domain.model.JokerType.FIRST_LETTER to 3,
                            com.sualtikasifi.cizimhafiza.domain.model.JokerType.LETTER_COUNT to 2
                        ),
                        onBackClick = { finish() }, autoKeyboard = false
                    )
                    return@CizimHafizaTheme
                }
                if (state == "draw" || state == "draw_long") {
                    com.sualtikasifi.cizimhafiza.presentation.game.DrawingScreen(
                        state = com.sualtikasifi.cizimhafiza.presentation.game.GamePhase.Drawing(
                            word = com.sualtikasifi.cizimhafiza.domain.model.Word(1, if (state == "draw_long") "Uzatma kablosu" else "Kedi", "x", com.sualtikasifi.cizimhafiza.domain.model.Difficulty.EASY),
                            wordNumber = 2, totalWords = 5, secondsLeft = 38, totalSeconds = 60, isWarning = false, strokes = emptyList(),
                            matchSecondsRemaining = 150
                        ),
                        onStrokeFinished = { _, _ -> }, onStrokeProgress = { _, _ -> }, onClearCanvas = {}, onEraseStroke = {},
                        onUndoLastStroke = {}, onNextWord = {}, onBackClick = { finish() }, timeJokerCount = 2
                    )
                    return@CizimHafizaTheme
                }
                if (state == "duel_create") {
                    com.sualtikasifi.cizimhafiza.presentation.duel.CreateDuelScreen(
                        opponentName = "Elif", opponentUid = "u", onBack = { finish() }, onChallengeStarted = { _, _ -> }
                    )
                    return@CizimHafizaTheme
                }
                if (state.startsWith("stake")) {
                    if (state == "stake_result") {
                        val st = com.sualtikasifi.cizimhafiza.domain.model.DuelStatus.COMPLETE
                        com.sualtikasifi.cizimhafiza.presentation.duel.StakeResultDialog(
                            listOf(
                                com.sualtikasifi.cizimhafiza.domain.repository.StakeSettlement("Elif", 500, 950, st),
                                com.sualtikasifi.cizimhafiza.domain.repository.StakeSettlement("Can", 250, 0, st),
                                com.sualtikasifi.cizimhafiza.domain.repository.StakeSettlement("Deniz", 100, 100, com.sualtikasifi.cizimhafiza.domain.model.DuelStatus.EXPIRED)
                            )
                        ) { finish() }
                    } else if (state == "stake_blocked") {
                        com.sualtikasifi.cizimhafiza.presentation.duel.StakePickerDialog(
                            com.sualtikasifi.cizimhafiza.presentation.duel.StakePickerState(10, loading = false, block = com.sualtikasifi.cizimhafiza.domain.model.StakeBlock.FRIEND_NOT_READY),
                            "Elif", 800, {}, { finish() }
                        )
                    } else {
                        com.sualtikasifi.cizimhafiza.presentation.duel.StakePickerDialog(
                            com.sualtikasifi.cizimhafiza.presentation.duel.StakePickerState(10, loading = false, usage = com.sualtikasifi.cizimhafiza.domain.model.StakeUsage(1500, 2, 500)),
                            "Elif", 800, {}, { finish() }
                        )
                    }
                    return@CizimHafizaTheme
                }
                if (state.startsWith("gift")) {
                    val g = com.sualtikasifi.cizimhafiza.presentation.gifts.GiftSendState("u", "Elif", loading = false, usage = com.sualtikasifi.cizimhafiza.domain.model.GiftUsage(300, 1, 300))
                    when (state) {
                        "gift_sent" -> com.sualtikasifi.cizimhafiza.presentation.gifts.GiftSendDialog(
                            g.copy(sent = com.sualtikasifi.cizimhafiza.domain.model.GiftOffer(com.sualtikasifi.cizimhafiza.domain.model.GiftKind.GOLD, "", 1, 110, 100)), 900, {}, { finish() }
                        )
                        "gift_blocked2" -> com.sualtikasifi.cizimhafiza.presentation.gifts.GiftSendDialog(g.copy(usage = null, blocked = com.sualtikasifi.cizimhafiza.domain.model.GiftBlock.FRIEND_NOT_READY), 900, {}, { finish() })
                        "gift_blocked" -> com.sualtikasifi.cizimhafiza.presentation.gifts.GiftSendDialog(g.copy(usage = null, blocked = com.sualtikasifi.cizimhafiza.domain.model.GiftBlock.LEVEL), 900, {}, { finish() })
                        "gift_inbox" -> com.sualtikasifi.cizimhafiza.presentation.gifts.GiftInboxDialog(
                            listOf(
                                com.sualtikasifi.cizimhafiza.domain.model.IncomingGift("a", "u", "Elif", com.sualtikasifi.cizimhafiza.domain.model.GiftKind.GOLD, "", 1, 500, 400),
                                com.sualtikasifi.cizimhafiza.domain.model.IncomingGift("b", "u", "Can", com.sualtikasifi.cizimhafiza.domain.model.GiftKind.JOKER, "FIRST_LETTER", 3, 495, 0)
                            )
                        ) { finish() }
                        else -> com.sualtikasifi.cizimhafiza.presentation.gifts.GiftSendDialog(g, 900, {}, { finish() })
                    }
                    return@CizimHafizaTheme
                }
                if (state == "won") {
                    com.sualtikasifi.cizimhafiza.presentation.common.ChestWonDialog(chest = chest, onDismiss = { finish() })
                    return@CizimHafizaTheme
                }
                ChestDetailDialog(
                    chest = chest,
                    nowMillis = now,
                    anotherUnlocking = state == "busy",
                    speedupAvailable = state == "unlocking",
                    instantAvailable = state == "unlocking",
                    bubble = null,
                    onBubbleDone = {},
                    onTapChest = {},
                    onStart = {},
                    onOpen = {},
                    onSpeedup = {},
                    onInstant = {},
                    onDismiss = { finish() }
                )
            }
        }
    }
}
