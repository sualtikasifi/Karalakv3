package com.sualtikasifi.cizimhafiza.presentation.reports.studio

import android.content.Context
import androidx.annotation.WorkerThread
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The pictures, fonts and the how-to video that only the studio uses. They live on karalak.com (hosting/studio/files/v1/),
 * not in the APK: every player used to download ~3.7 MB of them for a panel only the developer opens (the mascot's poses
 * moved out the same way, see MascotSprites).
 *
 * Each file is fetched once into the app's own storage and kept there. It is used only when its size and SHA-256 are the
 * ones written below, so a half download, or a file changed on the site without a new version, is never drawn into a
 * video. To change a file: put it up under a new version folder (v2/) with the others, and update [VERSION] and its line
 * here (StudioFilesTest checks the two against each other).
 */
object StudioFiles {
    const val VERSION = 1
    const val BASE = "https://karalak.com/studio/files/v$VERSION/"

    class Entry(val name: String, val bytes: Long, val sha256: String)

    const val HOWTO_VIDEO = "howto_video.mp4"
    const val REAL_END_CARD = "real_end_card.webp"
    const val REAL_END_CARD_PHONE = "real_end_card_phone.webp"
    const val STORY_BILBAKALIM = "story_bilbakalim.webp"
    const val FORGOT_TEMPLATE = "forgot_template.webp"
    const val REAL_CARD = "real_card.webp"
    const val REWARD_FRAME = "reward_frame.webp"
    const val CURTIS_PAPER = "curtis_paper.webp"
    const val CURTIS_APP_ICON = "curtis_app_icon.webp"
    const val ANTON = "anton.ttf"
    const val INTER_DISPLAY_EXTRABOLD = "inter_display_extrabold.otf"
    const val INTER_DISPLAY_SEMIBOLD = "inter_display_semibold.otf"
    const val INTER_MEDIUM = "inter_medium.otf"
    const val QUICKSAND_BOLD = "quicksand_bold.ttf"

    val ALL: List<Entry> = listOf(
        Entry(HOWTO_VIDEO, 1_150_592, "f0deea09bba1f0ef6a21c1944dd4ed4f60bf98a6cb3dc245cb51368d12094ec6"),
        Entry(REAL_END_CARD, 538_226, "0ea53b9ca0e55768bc7d0e8211b04fe07ce9626ca31bad4d368fc6d846bbee06"),
        Entry(REAL_END_CARD_PHONE, 530_154, "c01a9e0def3502f415d68b3323786b8900d3ed12397f4fbc6afda33dc9589b5e"),
        Entry(STORY_BILBAKALIM, 491_830, "effe4be6020f5b961f925dd852bf0e113de4350166dd7cf49e504dae4b9d9dc6"),
        Entry(FORGOT_TEMPLATE, 169_178, "391856939541afbb59db6a1da052f6cdb3743e3ad4b6667edc39e219e7df6cbf"),
        Entry(REAL_CARD, 169_086, "2a78865689fa025eef7f9cf50f4c2b13874046f04e70b93c77a0d3c254c27bbe"),
        Entry(REWARD_FRAME, 88_436, "e7fbf53fc12dc3b38c233c9ad3a6ae796f41616f5ace3cecb63a7b57981ea7ae"),
        Entry(CURTIS_PAPER, 61_052, "087914a65e285a7b4cccfb43007da99e8a75c2576ebb34d8190f26d342f63ac6"),
        Entry(CURTIS_APP_ICON, 30_940, "1066c45d680a6fac67029800c94ab70c7b9f8197413f2e8bdb3336219c1ff4a1"),
        Entry(ANTON, 170_812, "a4ba3a92350ebb031da0cb47630ac49eb265082ca1bc0450442f4a83ab947cab"),
        Entry(INTER_DISPLAY_EXTRABOLD, 78_692, "1275d9b82dfa9e77dcebadddc39a2aae09266aa627e2f6da53e4aed1010a3610"),
        Entry(INTER_DISPLAY_SEMIBOLD, 78_400, "275b485375c628ccac70ef151de6703140000684d3d18a402dd5140441795f76"),
        Entry(INTER_MEDIUM, 78_884, "b3e3e5598c2ba2cd8361db4725eb12c4e4028c61dd67238e3d6f7eae5f4cebee"),
        Entry(QUICKSAND_BOLD, 37_660, "21132c8fe0099d608034082e64d4648d454478643c3a8d5a42b30b7f5efeb48d")
    )

    private val byName = ALL.associateBy { it.name }

    private fun dir(context: Context) = File(context.filesDir, "studio_files/v$VERSION")

    /** The file if it is already on the phone, whole; null while it is not. Cheap enough for a constructor, not for a frame. */
    fun local(context: Context, name: String): File? {
        val e = byName[name] ?: return null
        return File(dir(context), name).takeIf { it.isFile && it.length() == e.bytes }
    }

    /** The file, fetched first when it is not on the phone yet; null when that failed (no connection). Blocks: not on the main thread. */
    @WorkerThread
    fun get(context: Context, name: String): File? = synchronized(this) {
        local(context, name) ?: byName[name]?.let { runCatching { fetch(context, it) }.getOrNull() }
    }

    /**
     * Fetches every file not yet on the phone (and drops an older version's folder). Returns the names that could not be
     * fetched: empty when the studio has everything. Blocks: not on the main thread.
     */
    @WorkerThread
    fun fetchAll(context: Context): List<String> = synchronized(this) {
        File(context.filesDir, "studio_files").listFiles()
            ?.filter { it.isDirectory && it.name != "v$VERSION" }
            ?.forEach { it.deleteRecursively() }
        ALL.filter { e -> local(context, e.name) == null && runCatching { fetch(context, e) }.isFailure }.map { it.name }
    }

    /** Whether every file is on the phone. */
    fun complete(context: Context): Boolean = ALL.all { local(context, it.name) != null }

    private fun fetch(context: Context, e: Entry): File {
        val conn = (URL(BASE + e.name).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            useCaches = false
        }
        val bytes = try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
        check(bytes.size.toLong() == e.bytes && sha256(bytes) == e.sha256) { "${e.name}: the file on the site is not the expected one" }
        val target = File(dir(context).apply { mkdirs() }, e.name)
        val part = File(target.parentFile, e.name + ".part")
        part.writeBytes(bytes)
        if (!part.renameTo(target)) {
            part.delete()
            error("${e.name} could not be saved")
        }
        return target
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
