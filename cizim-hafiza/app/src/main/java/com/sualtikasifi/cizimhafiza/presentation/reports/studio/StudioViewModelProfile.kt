package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import androidx.lifecycle.viewModelScope
import com.sualtikasifi.cizimhafiza.presentation.reports.console.AssistantViewModel
import com.sualtikasifi.cizimhafiza.presentation.reports.console.OpenRouterClient
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.Gender
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.NameStyle
import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PlayerProfiles
import com.sualtikasifi.cizimhafiza.util.SecretStore
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Random

private const val PROFILE_TRIED = 8

/**
 * "Üret" beside the player's name: the assistant (the quick analysis model) makes up one player: a name of a kind picked
 * at random, with a level, a frame and a profile picture that suit it. Pressed again, another comes.
 */
fun StudioViewModel.generatePlayerProfile(id: String) {
    val s = _state.value
    if (s.real.profileBusy != null) return
    val key = SecretStore.get(prefs(), AssistantViewModel.KEY)
    if (key.isBlank()) { _state.update { it.copy(message = "Önce Araçlar › API anahtarları sayfasında OpenRouter anahtarını gir.") }; return }
    val random = Random()
    val gender = Gender.entries[random.nextInt(Gender.entries.size)]
    val style = NameStyle.entries[random.nextInt(NameStyle.entries.size)]
    val avoid = s.real.profileTried
    updateReal { it.copy(profileBusy = id) }
    viewModelScope.launch {
        val answer = Backoff.retrying {
            OpenRouterClient(key).generate(
                "Sen bir çizim oyununun oyuncu profillerini uyduran yardımcısın. Yalnızca istenen JSON'u yazarsın.",
                PlayerProfiles.prompt(s.lang, gender, style, avoid), analysisModel(),
                webSearch = false, json = true, temperature = 1.1, maxTokens = 300
            )
        }
        val profile = answer.getOrNull()?.let { PlayerProfiles.parse(it.text, gender, avoid, random) }
        updateReal { it.copy(profileBusy = null) }
        if (profile == null) {
            _state.update { it.copy(message = answer.exceptionOrNull()?.message ?: "Profil üretilemedi, tekrar dene.") }
            return@launch
        }
        updateDrawing(id) { it.copy(nickname = profile.nickname, level = profile.level, frameId = profile.frame, avatar = profile.avatar, photo = null) }
        pruneRealMedia()
        updateReal { it.copy(profileTried = (listOf(profile.nickname) + it.profileTried).take(PROFILE_TRIED)) }
        if (_state.value.format.isCurtis) { _state.update { it.copy(video = null) }; refreshPreview() }
    }
}
