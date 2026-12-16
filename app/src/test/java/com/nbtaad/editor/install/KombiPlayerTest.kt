package com.nbtaad.editor.install

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** kombi-player: Sq00ky's second program (v1.9.131 on), installed and swapped like nbt-aad, in the same folder. */
class KombiPlayerTest {
    @After
    fun restorePath() {
        RemoteScripts.pathFix = RemoteScripts.PATH_FIX
    }

    private fun run(script: String): Pair<Int, String> {
        val p = ProcessBuilder("/bin/sh", "-c", script).redirectErrorStream(true).start()
        val text = String(p.inputStream.readBytes())
        return p.waitFor() to text
    }

    private fun withAa(block: (File) -> Unit) {
        assumeTrue(File("/bin/sh").canExecute())
        val root = File.createTempFile("nbt-aad-kombi", "").also { it.delete() }
        try {
            val aa = File(root, "opt/aa").also { it.mkdirs() }
            RemoteScripts.pathFix = ""
            block(aa)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun exe(f: File, text: String) {
        f.writeText(text)
        f.setExecutable(true)
    }

    @Test
    fun theNameIsKnownAndATwinFromABrowserIsToo() {
        assertEquals("kombi-player", Names.canonical("kombi-player"))
        assertEquals("kombi-player", Names.canonical("Kombi-Player (1)"))
        // it is not one of the six files that make a complete build
        assertFalse("kombi-player" in Names.ALL)
        assertEquals(6, Names.ALL.size)
    }

    @Test
    fun theInspectorFindsItNextToTheDaemon() {
        val r = Inspector.inspect(listOf(SourceFile("nbt-aad", byteArrayOf(1, 2)), SourceFile("kombi-player", byteArrayOf(3, 4))))
        assertNotNull(r.payloads["kombi-player"])
        assertNotNull(r.payloads["nbt-aad"])
    }

    @Test
    fun swapKeepsTheOldOneAndRevertSwapsBack() = withAa { aa ->
        exe(File(aa, "kombi-player"), "old")
        exe(File(aa, "kombi-player.new"), "new")
        val (c1, o1) = run(RemoteScripts.swapKombi(aa.path))
        assertEquals(o1, 0, c1)
        assertEquals("new", File(aa, "kombi-player").readText())
        assertEquals("old", File(aa, "kombi-player.old").readText())
        assertFalse(File(aa, "kombi-player.new").exists())
        val (c2, o2) = run(RemoteScripts.revertKombi(aa.path))
        assertEquals(o2, 0, c2)
        assertEquals("old", File(aa, "kombi-player").readText())
        assertEquals("new", File(aa, "kombi-player.old").readText())
    }

    @Test
    fun theFirstInstallHasNoOldOne() = withAa { aa ->
        exe(File(aa, "kombi-player.new"), "new")
        val (c, o) = run(RemoteScripts.swapKombi(aa.path))
        assertEquals(o, 0, c)
        assertEquals("new", File(aa, "kombi-player").readText())
        assertFalse(File(aa, "kombi-player.old").exists())
        // nothing to go back to: not an error
        val (c2, _) = run(RemoteScripts.revertKombi(aa.path))
        assertEquals(0, c2)
        assertEquals("new", File(aa, "kombi-player").readText())
    }

    @Test
    fun prepareStagesItAndTheCheckSeesItCanBeRun() = withAa { aa ->
        val (c, o) = run(RemoteScripts.prepare(aa.path, null, daemon = false, plugin = false, keepOld = false, kombi = true))
        assertEquals(o, 0, c)
        assertTrue(File(aa, "kombi-player.new").canExecute())
        val (c2, o2) = run(RemoteScripts.check(aa.path, daemon = false, plugin = emptyList(), kombi = true))
        assertEquals(o2, 0, c2)
        assertEquals(0, RemoteScripts.parseCheck(o2).execKombi)
    }

    @Test
    fun uninstallRemovesItAndItsLeftovers() = withAa { aa ->
        for (n in listOf("nbt-aad", "kombi-player", "kombi-player.old", "kombi-player.new")) exe(File(aa, n), n)
        val (c, o) = run(RemoteScripts.uninstall(aa.path, null, null, keepEnv = true, apply = true))
        assertEquals(o, 0, c)
        for (n in listOf("nbt-aad", "kombi-player", "kombi-player.old", "kombi-player.new")) {
            assertFalse("$n is gone", File(aa, n).exists())
        }
        assertFalse(o.contains("LEFT"))
    }

    @Test
    fun theStatusListsIt() = withAa { aa ->
        exe(File(aa, "nbt-aad"), "d")
        exe(File(aa, "kombi-player"), "k")
        exe(File(aa, "kombi-player.old"), "o")
        val (_, o) = run(RemoteScripts.status(aa.path, null))
        val st = RemoteScripts.parseStatus(aa.path, null, o)
        assertTrue(st.hasKombi)
        assertTrue(st.hasPreviousKombi)
        assertTrue(st.hasPrevious)
    }
}
