package com.sualtikasifi.cizimhafiza.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * firestore.rules' plausibleRuneLevels lists every rune and its top level. A rune the rules do not know would make every
 * cloud save of a player who owns it fail, so adding or removing a rune, or changing how many levels it has, has to be
 * mirrored there. This is the reminder.
 */
class RuneRulesParityTest {

    @Test
    fun `the rules know exactly the runes of the map, with their top levels`() {
        val rules = File("../firestore.rules").takeIf { it.exists() } ?: return
        val inRules = Regex("""runeLevel\(m, '([a-z0-9_]+)', (\d+)\)""").findAll(rules.readText())
            .associate { it.groupValues[1] to it.groupValues[2].toInt() }
        val inGame = RuneTree.all.associate { it.id to it.maxLevel }
        assertTrue("no runes found in firestore.rules", inRules.isNotEmpty())
        assertEquals("firestore.rules plausibleRuneLevels is out of step with RuneTree.all", inGame, inRules)
    }
}
