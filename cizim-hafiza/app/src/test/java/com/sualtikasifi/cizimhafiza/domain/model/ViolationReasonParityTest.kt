package com.sualtikasifi.cizimhafiza.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * The reason codes are stored on penalty documents and read by both the app and the web game, so they must stay unique,
 * and the web's list (penalty.js REASONS) must hold exactly the same ones, or a reason picked in the panel would show
 * nothing in the browser.
 */
class ViolationReasonParityTest {
    @Test
    fun codesAreUnique() {
        val codes = ViolationReason.entries.map { it.code }
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test
    fun webKnowsEveryReason() {
        val js = File("../hosting/oyna/penalty.js").readText()
        val list = Regex("""const REASONS = \[([^\]]*)]""").find(js)!!.groupValues[1]
        val web = Regex(""""([a-z_]+)"""").findAll(list).map { it.groupValues[1] }.toList()
        assertEquals(ViolationReason.entries.map { it.code }, web)
    }
}
