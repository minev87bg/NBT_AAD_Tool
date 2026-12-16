package com.nbtaad.editor.install

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * A clean head unit (SSH just opened, nothing of Android Auto yet): there is no /opt/aa, no NBTApps folder, only iDrive's
 * Plugins folder. That is "not installed yet", not "no head unit": the install makes /opt/aa.
 */
class CleanHeadUnitTest {
    private val parent = "/opt/hmi/ID5/data/ro/Plugins"

    // the scripts are shown with the car's short PATH by other tests: what these tests change is put back
    @After
    fun restorePath() {
        RemoteScripts.pathFix = RemoteScripts.PATH_FIX
    }

    private fun out(vararg lines: String) = lines.joinToString("\n") + "\n"

    @Test
    fun aUnitWithOnlyThePluginsFolderIsClean() {
        val text = out("P ", "PP $parent", "P /net/hu-omap/fs/sda0", "P /net/hu-omap")
        assertNull("no known layout", HeadUnit.layoutOf(text))
        val lay = HeadUnit.freshLayoutOf(text)!!
        assertTrue(lay.fresh)
        assertFalse(lay.nbtApps)
        assertFalse(lay.daemonHere)
        assertEquals("/opt/aa", lay.aa)
        assertNull(lay.plugin)
        assertEquals(parent, lay.pluginsParent)
        assertEquals("$parent/NbtAad", lay.pluginTarget)
    }

    @Test
    fun aUnitWithoutAPluginsFolderButWithIDrivesDataFolderIsClean() {
        // the car's log: /opt/hmi/ID5/data/ro is there (PluginsCoded, hmiplugins), Plugins is not
        val lay = HeadUnit.freshLayoutOf(out("P ", "RO /opt/hmi/ID5/data/ro", "P /net/hu-omap/fs/sda0"))!!
        assertTrue(lay.fresh)
        assertEquals("/opt/aa", lay.aa)
        assertEquals("$parent/NbtAad", lay.pluginTarget)
    }

    @Test
    fun prepareMakesThePluginsFolderOfACleanUnit() {
        assumeTrue(File("/bin/sh").canExecute())
        val root = File.createTempFile("nbt-aad-clean-pp", "").also { it.delete() }
        try {
            File(root, "opt/hmi/ID5/data/ro").mkdirs()
            val pp = File(root, "opt/hmi/ID5/data/ro/Plugins")
            RemoteScripts.pathFix = ""
            val script = RemoteScripts.prepare(File(root, "opt/aa").path, File(pp, "NbtAad").path, daemon = false, plugin = true, keepOld = false, makeAa = true, makeParent = pp.path)
            val p = ProcessBuilder("/bin/sh", "-c", script).redirectErrorStream(true).start()
            p.inputStream.readBytes()
            assertEquals(0, p.waitFor())
            assertTrue(pp.isDirectory)
            assertTrue(File(root, "opt/aa/NbtAad.new").isDirectory)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun theFolderIsMadeNextToThePluginsFolderThatWasFound() {
        val p = "/net/hu-omap/fs/sda0$parent"
        val lay = HeadUnit.freshLayoutOf(out("P ", "P /net/hu-omap/fs/sda0", "PP $p"))!!
        assertEquals("/net/hu-omap/fs/sda0/opt/aa", lay.aa)
        assertEquals("$p/NbtAad", lay.pluginTarget)
    }

    @Test
    fun aUnitThatHasAnyAndroidAutoFolderIsNotClean() {
        val id = RemoteScripts.NBTAPPS_ID
        assertNull("a left-over /opt/aa is a layout, not a clean unit", HeadUnit.freshLayoutOf(out("P ", "AA /opt/aa", "PP $parent")))
        assertNull(HeadUnit.freshLayoutOf(out("P ", "PP $parent", "NA /var/opt/nbtapp/apps/$id")))
        assertNotNull(HeadUnit.layoutOf(out("P ", "AA /opt/aa", "PP $parent")))
    }

    @Test
    fun withoutAPluginsFolderThereIsNoPlaceToInstall() {
        assertNull(HeadUnit.freshLayoutOf(out("P ", "P /net/hu-omap/fs/sda0")))
        assertNull(HeadUnit.freshLayoutOf(""))
    }

    @Test
    fun aPluginsFolderNamedUnexpectedlyIsNotGuessedAt() {
        assertNull(HeadUnit.freshLayoutOf(out("P ", "PP /somewhere/else")))
    }

    @Test
    fun theStatusKnowsItIsClean() {
        val st = RemoteScripts.parseStatus("/opt/aa", null, "ENV-NONE\n", fresh = true)
        assertTrue(st.fresh)
        assertFalse(st.hasDaemon)
        assertTrue(st.describe().contains("clean head unit"))
        assertTrue("kept when the daemon is read back", st.withDaemonFile(null).fresh)
        assertFalse(RemoteScripts.parseStatus("/opt/aa", null, "ENV-NONE\n").fresh)
    }

    @Test
    fun theFailureOfMakingTheFolderIsNamed() {
        assertTrue(RemoteScripts.exitMeaning(52).contains("/opt/aa"))
    }

    private fun runPrepare(root: File, makeAa: Boolean): Pair<Int, File> {
        val aa = File(root, "opt/aa")
        RemoteScripts.pathFix = ""
        val script = RemoteScripts.prepare(aa.path, null, daemon = false, plugin = false, keepOld = false, makeAa = makeAa)
        val p = ProcessBuilder("/bin/sh", "-c", script).redirectErrorStream(true).start()
        p.inputStream.readBytes()
        return p.waitFor() to aa
    }

    @Test
    fun prepareMakesTheFolderOfACleanUnitAndOnlyThen() {
        assumeTrue(File("/bin/sh").canExecute())
        val root = File.createTempFile("nbt-aad-clean", "").also { it.delete() }
        try {
            File(root, "opt/hmi/ID5/data/ro/Plugins").mkdirs()
            // an install that does not know the unit is clean must not invent the folder
            val (noMake, aa) = runPrepare(root, makeAa = false)
            assertEquals(51, noMake)
            assertFalse(aa.exists())
            // a clean unit: it is made, and the work goes on in it
            val (made, aa2) = runPrepare(root, makeAa = true)
            assertEquals(0, made)
            assertTrue(aa2.isDirectory)
            // and a folder that is there already is left as it is
            File(aa2, "keep.me").writeText("x")
            val (again, _) = runPrepare(root, makeAa = true)
            assertEquals(0, again)
            assertEquals("x", File(aa2, "keep.me").readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun theLocateScriptOfACleanUnitGivesTheCleanLayout() {
        assumeTrue(File("/bin/sh").canExecute())
        val root = File.createTempFile("nbt-aad-clean-locate", "").also { it.delete() }
        try {
            File(root, "opt/hmi/ID5/data/ro/Plugins").mkdirs()
            File(root, "opt/car").mkdirs()
            RemoteScripts.pathFix = ""
            fun locate(): String {
                val script = RemoteScripts.locate().replace("for p in \"\" /net/hu-omap/fs/sda0 /net/hu-omap; do", "for p in \"${root.path}\"; do")
                val p = ProcessBuilder("/bin/sh", "-c", script).redirectError(File("/dev/null")).start()
                val text = p.inputStream.readBytes().toString(Charsets.UTF_8)
                p.waitFor()
                return text
            }
            val text = locate()
            assertNull(HeadUnit.layoutOf(text))
            val lay = HeadUnit.freshLayoutOf(text)!!
            assertEquals(File(root, "opt/aa").path, lay.aa)
            assertEquals(File(root, "opt/hmi/ID5/data/ro/Plugins/NbtAad").path, lay.pluginTarget)
            // once the folder is there the unit has an ordinary layout and is no longer "clean"
            File(root, "opt/aa").mkdirs()
            val after = locate()
            assertNotNull(HeadUnit.layoutOf(after))
            assertNull(HeadUnit.freshLayoutOf(after))
        } finally {
            root.deleteRecursively()
        }
    }
}
