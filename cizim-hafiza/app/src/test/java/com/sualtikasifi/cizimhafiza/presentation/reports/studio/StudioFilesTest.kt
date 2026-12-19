package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The studio's files are served from hosting/studio/files/v<VERSION>/ and used only when they are exactly the ones
 * StudioFiles names: a file changed on the site without its line changing here would never be used, and one listed
 * here but not put up could never be fetched.
 */
class StudioFilesTest {
    private val dir = File("../hosting/studio/files/v${StudioFiles.VERSION}")

    @Test
    fun everyListedFileIsUpWithItsSizeAndHash() {
        assertTrue("missing folder ${dir.path}", dir.isDirectory)
        StudioFiles.ALL.forEach { e ->
            val f = File(dir, e.name)
            assertTrue("${e.name} is not in ${dir.path}", f.isFile)
            val bytes = f.readBytes()
            assertEquals("${e.name}: size", e.bytes, bytes.size.toLong())
            assertEquals("${e.name}: SHA-256", e.sha256, StudioFiles.sha256(bytes))
        }
    }

    @Test
    fun nothingIsUpThatTheAppDoesNotList() {
        val listed = StudioFiles.ALL.map { it.name }.toSet()
        val up = dir.listFiles().orEmpty().map { it.name }.toSet()
        assertEquals(listed, up)
    }

    @Test
    fun theAddressIsTheFolder() {
        assertEquals("https://karalak.com/studio/files/v${StudioFiles.VERSION}/", StudioFiles.BASE)
        assertEquals(StudioFiles.ALL.size, StudioFiles.ALL.map { it.name }.toSet().size)
    }
}
