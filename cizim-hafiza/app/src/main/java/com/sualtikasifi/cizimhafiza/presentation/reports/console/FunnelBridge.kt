package com.sualtikasifi.cizimhafiza.presentation.reports.console

import com.sualtikasifi.cizimhafiza.util.Funnel
import kotlinx.coroutines.flow.MutableStateFlow

/** The funnel of [this] window as text, with the roll-up's average return rates: what the AI report reads. */
fun DaySeries.funnelText(): String {
    fun avg(l: List<Double?>) = l.filterNotNull().takeIf { it.isNotEmpty() }?.average()
    val newcomers = newPlayers.filterNotNull().takeIf { it.isNotEmpty() }?.sum()
    return Funnel.toText(Funnel.sum(counts), size, avg(d1Return), avg(d3Return), avg(d7Return), newcomers)
}

/** A task another tab hands the Assistant ("Yapay zekayla yorumla" on the funnel): taken and cleared by the Assistant tab. */
object AssistantInbox {
    val task = MutableStateFlow<AiTask?>(null)
}
