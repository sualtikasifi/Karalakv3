package com.sualtikasifi.cizimhafiza.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The maintenance switch: the `config/maintenance` document, `{on, untilMillis}`, set from the developer panel's
 * "Güncelleme" tool or, without the app, from GitHub Actions' "Maintenance mode" workflow (or the Firebase console).
 * While it is on every player sees the "Kısa bir mola" card instead of the game; `untilMillis` (0 = not said) is only
 * the return time shown on it, nothing switches off by itself.
 *
 * Fail-open like [UpdateGate]: no internet, an unreadable or missing document all mean "not in maintenance". The
 * developer's own account is never locked out (see [blocks]), so the panel that turns it off can always be reached.
 */
object MaintenanceGate {
    data class State(val on: Boolean = false, val untilMillis: Long = 0L)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Takes the `config/maintenance` document (null when it does not exist). */
    fun apply(data: Map<String, Any?>?) {
        _state.value = parse(data)
    }

    fun parse(data: Map<String, Any?>?): State = State(
        on = data?.get("on") == true,
        untilMillis = ((data?.get("untilMillis") as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
    )

    /** True when the game must stay behind the maintenance card. The reviewer account is never blocked. */
    fun blocks(state: State, isReviewer: Boolean): Boolean = state.on && !isReviewer
}
