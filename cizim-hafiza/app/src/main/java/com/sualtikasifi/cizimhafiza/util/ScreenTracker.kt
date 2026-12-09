package com.sualtikasifi.cizimhafiza.util

/**
 * The screen the player is on right now (the nav graph's route without its arguments), kept for the funnel's "where did
 * they leave the app" count (AdminStats.recordSessionEnd). Written by the nav graph; empty before the first screen.
 */
object ScreenTracker {
    @Volatile var route: String = ""

    /** "game/10/all?x=1" -> "game". */
    fun routeName(raw: String?): String = raw.orEmpty().substringBefore('/').substringBefore('?').substringBefore('{')
}
