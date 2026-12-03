package com.sualtikasifi.cizimhafiza.presentation.reports

import com.sualtikasifi.cizimhafiza.domain.model.DrawingReportReason
import com.sualtikasifi.cizimhafiza.domain.model.GhostRuns
import com.sualtikasifi.cizimhafiza.domain.model.PendingDailyChallenge
import com.sualtikasifi.cizimhafiza.domain.model.PendingRun
import com.sualtikasifi.cizimhafiza.domain.model.ResultItem

/** What kind of thing waits in the review queue, in the order they are worked through. */
enum class QueueKind(val label: String) { Report("Şikayet"), Daily("Günlük"), Room("Arkadaşla"), Quick("Hızlı Eşleş") }

/**
 * One card of the review deck: a reported drawing, a daily-challenge attempt or a round, drawn the same way whichever it is.
 * Only one of [run], [daily] and [report] is set; the deck hands the card back and the ViewModel acts on that one.
 * A round's [id] is the run's own id, so the "write refused" bookkeeping of the deck (see swipeFailedIds) keeps working.
 */
data class QueueCard(
    val id: String,
    val kind: QueueKind,
    val title: String,
    val createdAtMillis: Long,
    val drawings: List<ResultItem>,
    /** One line under the title (a report's reason), or null. */
    val note: String? = null,
    val level: Int? = null,
    val correct: Int? = null,
    val xp: Int = 0,
    val run: PendingRun? = null,
    val daily: PendingDailyChallenge? = null,
    val report: ReportedDrawing? = null
) {
    companion object {
        fun of(run: PendingRun) = QueueCard(
            id = run.id,
            kind = if (run.source == GhostRuns.SOURCE_ROOM) QueueKind.Room else QueueKind.Quick,
            title = run.nickname, createdAtMillis = run.createdAtMillis, drawings = run.items,
            level = run.level, correct = run.correctCount, xp = run.xpEarned, run = run
        )

        fun of(item: PendingDailyChallenge) = QueueCard(
            id = "d:" + item.id, kind = QueueKind.Daily, title = item.nickname, createdAtMillis = item.createdAtMillis,
            drawings = item.items, correct = item.correctCount, xp = item.xpEarned, daily = item
        )

        fun of(entry: ReportedDrawing) = QueueCard(
            id = "p:" + entry.report.id, kind = QueueKind.Report, title = "Şikayet edilen çizim",
            createdAtMillis = entry.report.submittedAtMillis,
            drawings = listOf(ResultItem(word = entry.report.word, isCorrect = false, strokes = entry.strokes)),
            note = when (entry.report.reason) {
                DrawingReportReason.MEANINGLESS -> "Sebep: anlamsız çizim"
                DrawingReportReason.WRITTEN -> "Sebep: yazı yazılmış"
                DrawingReportReason.OFFENSIVE -> "Sebep: uygunsuz içerik"
            },
            report = entry
        )
    }
}
