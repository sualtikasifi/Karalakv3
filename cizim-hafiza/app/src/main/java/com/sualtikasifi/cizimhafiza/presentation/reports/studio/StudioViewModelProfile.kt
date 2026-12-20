package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import com.sualtikasifi.cizimhafiza.presentation.reports.studio.real.PlayerProfiles
import kotlinx.coroutines.flow.update

private const val PROFILE_TRIED = 8

/**
 * "Üret" / "Başka" beside the player's name: one made-up player from the phone's own name lists (no assistant, so it is
 * instant and free): a name of a random kind with a level, a frame and a profile picture that suit it. Pressed again,
 * another comes (the last few names are not given again).
 */
fun StudioViewModel.generatePlayerProfile(id: String) {
    val s = _state.value
    val profile = PlayerProfiles.local(s.lang, s.real.profileTried)
    updateDrawing(id) { it.copy(nickname = profile.nickname, level = profile.level, frameId = profile.frame, avatar = profile.avatar, photo = null) }
    pruneRealMedia()
    updateReal { it.copy(profileTried = (listOf(profile.nickname) + it.profileTried).take(PROFILE_TRIED)) }
    if (_state.value.format.isCurtis) { _state.update { it.copy(video = null) }; refreshPreview() }
}

/** A "Tom Curtis" drawing that comes in without a player name gets a made-up player at once, so that step is already done. */
internal fun StudioViewModel.autoPlayerProfile(id: String) {
    if (!_state.value.format.isCurtis) return
    val d = _state.value.real.project?.drawing(id) ?: return
    if (d.nickname.isNotBlank()) return
    generatePlayerProfile(id)
}
