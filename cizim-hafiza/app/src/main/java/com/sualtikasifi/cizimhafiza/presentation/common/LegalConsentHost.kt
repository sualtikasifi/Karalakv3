package com.sualtikasifi.cizimhafiza.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.sualtikasifi.cizimhafiza.R
import com.sualtikasifi.cizimhafiza.presentation.theme.DisplayFont
import com.sualtikasifi.cizimhafiza.util.LegalConsentStore
import com.sualtikasifi.cizimhafiza.util.LegalLinks
import com.sualtikasifi.cizimhafiza.util.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import androidx.lifecycle.viewModelScope
import javax.inject.Inject

/** Whether the player may be under 13 (see LegalConsentStore.childMode), provided once at the app's root (MainActivity). */
val LocalChildMode = staticCompositionLocalOf { false }

@HiltViewModel
class LegalConsentViewModel @Inject constructor(
    private val store: LegalConsentStore,
    settingsRepository: SettingsRepository,
    private val adminStats: com.sualtikasifi.cizimhafiza.util.AdminStats
) : ViewModel() {

    /**
     * Asked once the first-run tutorial is behind the player (the tutorial is offline and uploads nothing), and before
     * the ad consent form and the notification permission, which both wait for it (see MainActivity).
     */
    val shouldShow: StateFlow<Boolean> = combine(
        flow {
            while (!settingsRepository.tutorialCompleted) delay(1_000)
            emit(true)
        },
        store.needsPromptFlow
    ) { tutorialDone, needed -> tutorialDone && needed }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun accept(date: com.sualtikasifi.cizimhafiza.util.BirthDate) {
        store.accept(date)
        // The funnel (util/Funnel): after the answer is stored, so a possible child (counting off) is never counted.
        runCatching { adminStats.reachOnce("terms_accepted") }
    }
}

/**
 * The first-run legal prompt: a neutral date-of-birth question (nothing hints at an "expected" answer, no date is
 * preselected) and acceptance of the terms of use, with both legal pages a tap away. Not dismissable: the answers decide
 * how the online features, ads and Analytics behave (LegalConsentStore), and an existing player sees it once after
 * updating as well, since the terms are new to them too.
 */
@Composable
fun LegalConsentHost(viewModel: LegalConsentViewModel = hiltViewModel()) {
    val show by viewModel.shouldShow.collectAsState()
    if (!show) return
    // Nothing else of the opening is asked in the same launch (see StartupPrompts).
    StartupPrompts.openingShownThisLaunch = true
    val context = LocalContext.current
    var dayText by rememberSaveable { mutableStateOf("") }
    var monthText by rememberSaveable { mutableStateOf("") }
    var yearText by rememberSaveable { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    val monthFocus = remember { FocusRequester() }
    val yearFocus = remember { FocusRequester() }
    val date = com.sualtikasifi.cizimhafiza.util.BirthDate(yearText.toIntOrNull() ?: 0, monthText.toIntOrNull() ?: 0, dayText.toIntOrNull() ?: 0)
    val complete = dayText.isNotEmpty() && monthText.isNotEmpty() && yearText.length == 4
    val valid = complete && date.month > 0 && date.day > 0 && LegalConsentStore.isValidBirthDate(date)

    // The game's painted window, not a plain card: this is the first thing a new player sees after the tutorial. Not
    // dismissable (no close button, back and outside taps do nothing).
    AppWindowDialog(title = stringResource(R.string.legal_title), onDismiss = {}, centerTitle = true, contentPull = 70f) {
        run {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(4.dp))
                // Day, month, year: each field hands over to the next once it is full.
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DatePart(
                        label = stringResource(R.string.legal_birth_day),
                        hint = stringResource(R.string.legal_birth_day_hint),
                        value = dayText,
                        maxLength = 2,
                        onValue = { dayText = it; showError = false; if (it.length == 2) monthFocus.requestFocus() },
                        modifier = Modifier.weight(1f)
                    )
                    DatePart(
                        label = stringResource(R.string.legal_birth_month),
                        hint = stringResource(R.string.legal_birth_month_hint),
                        value = monthText,
                        maxLength = 2,
                        onValue = { monthText = it; showError = false; if (it.length == 2) yearFocus.requestFocus() },
                        modifier = Modifier.weight(1f),
                        fieldModifier = Modifier.focusRequester(monthFocus)
                    )
                    DatePart(
                        label = stringResource(R.string.legal_birth_year),
                        hint = stringResource(R.string.legal_birth_year_hint),
                        value = yearText,
                        maxLength = 4,
                        onValue = { yearText = it; showError = false },
                        modifier = Modifier.weight(1.5f),
                        fieldModifier = Modifier.focusRequester(yearFocus)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(if (showError) R.string.legal_birth_date_invalid else R.string.legal_birth_date_why),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (showError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                val terms = stringResource(R.string.legal_terms_link)
                val privacy = stringResource(R.string.legal_privacy_link)
                val template = stringResource(R.string.legal_accept_text, "\u0001", "\u0002")
                val linkStyle = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline))
                val text = buildAnnotatedString {
                    template.forEach { c ->
                        when (c) {
                            '\u0001' -> withLink(LinkAnnotation.Clickable("terms", linkStyle) { LegalLinks.open(context, LegalLinks.termsOfUse(context)) }) { append(terms) }
                            '\u0002' -> withLink(LinkAnnotation.Clickable("privacy", linkStyle) { LegalLinks.open(context, LegalLinks.privacyPolicy(context)) }) { append(privacy) }
                            else -> append(c)
                        }
                    }
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                // Narrower than the window and lifted off its bottom edge, so it never touches the paint splashes in the corners.
                LegalContinueButton(
                    text = stringResource(R.string.legal_continue),
                    // always the full orange; an incomplete date just shows the error when it is tapped
                    enabled = true,
                    onClick = { if (valid) viewModel.accept(date) else showError = true },
                    modifier = Modifier.fillMaxWidth(0.56f)
                )
                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }
}

/**
 * Wraps a screen that is for ages 13 and up (rooms, friends, duels): for a player who may be younger,
 * a panel stands in for it, with a way back. Unlike OfflineGate the screen behind is never composed, so nothing it would
 * load or send happens at all.
 */
@Composable
fun ChildGate(onBack: () -> Unit, content: @Composable () -> Unit) {
    if (!LocalChildMode.current) {
        content()
        return
    }
    ChildLockedWindow(onBack = onBack)
}

/** One part of the date of birth: its name above a short numbers-only field. */
@Composable
private fun DatePart(
    label: String,
    hint: String,
    value: String,
    maxLength: Int,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        AppTextField(
            value = value,
            onValueChange = { v -> if (v.length <= maxLength && v.all(Char::isDigit)) onValue(v) },
            placeholder = hint,
            centered = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            modifier = fieldModifier.fillMaxWidth()
        )
    }
}


/**
 * The window's one action: an orange pill with a lit top, a darker lip underneath and a soft drop shadow. Under the finger
 * the whole button sinks (it shrinks a little, drops by its lip and loses its shadow) and springs back.
 */
@Composable
private fun LegalContinueButton(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = pressed && enabled
    val k by androidx.compose.animation.core.animateFloatAsState(
        if (down) 0.95f else 1f, androidx.compose.animation.core.spring(0.55f, 700f), label = "legalContinueScale"
    )
    val drop by androidx.compose.animation.core.animateFloatAsState(
        if (down) 3f else 0f, androidx.compose.animation.core.spring(0.7f, 800f), label = "legalContinueDrop"
    )
    val lip = 4.dp
    val height = 50.dp
    val alpha = if (enabled) 1f else 0.5f
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .height(height + lip)
            .graphicsLayer { scaleX = k; scaleY = k; translationY = drop.dp.toPx() }
            .semantics { contentDescription = text }
            .clickable(enabled = enabled, interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.TopCenter
    ) {
        // the lip and the shadow under it
        Box(
            Modifier.fillMaxWidth().height(height).offset(y = if (down) 1.dp else lip)
                .shadow(if (down) 1.dp else 9.dp, shape, ambientColor = Color(0xFF7A2E00), spotColor = Color(0xFF7A2E00))
                .background(Color(0xFFB4530C).copy(alpha = alpha), shape)
        )
        // the face
        Box(
            Modifier.fillMaxWidth().height(height).offset(y = if (down) 2.dp else 0.dp)
                .clip(shape)
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color(0xFFFFA83F), Color(0xFFF48A1E), Color(0xFFE5740F))
                    ), shape, alpha = alpha
                )
                .border(1.5.dp, Color(0xFFFFD08A).copy(alpha = 0.9f * alpha), shape),
            contentAlignment = Alignment.Center
        ) {
            // a soft gloss across the upper half
            Box(
                Modifier.align(Alignment.TopCenter).padding(horizontal = 14.dp, vertical = 3.dp).fillMaxWidth().height(height / 2 - 3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.04f))))
            )
            LetteredText(text = text, size = 22.sp, outline = Color(0xFF8A3A00), modifier = Modifier.padding(horizontal = 14.dp))
            if (down) Box(Modifier.matchParentSize().background(Color(0xFF5A2300).copy(alpha = 0.10f)))
        }
    }
}
