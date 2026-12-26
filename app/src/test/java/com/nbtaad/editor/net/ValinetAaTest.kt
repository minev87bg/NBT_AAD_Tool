package com.nbtaad.editor.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ValinetAaTest {
    private val rt = JjAa.RT_DIR
    private val plugin = JjAa.PLUGIN_DIR

    private fun payload(layout: String = "slots", extra: List<Pair<String, String>> = emptyList()): JjAa.Payload {
        val spec = listOf(
            "slot/native_service" to "{slot}/native_service",
            "slot/boot.sh" to "{slot}/boot.sh",
            "plugin/libNbtAndroidAuto.so" to "$plugin/libNbtAndroidAuto.so",
            "plugin/NbtAndroidAuto.manifest" to "$plugin/NbtAndroidAuto.manifest",
            "rt/car.png" to "$rt/car.png",
            "sys/libnbt_aa_guard.so" to "/var/opt/sys/libnbt_aa_guard.so",
            "sys/srm.cfg" to "/var/opt/sys/srm.cfg",
        ) + extra
        val entries = spec.map { (src, target) -> JjAa.ManifestEntry(src, target, "644", 3, "x") }
        return JjAa.Payload(JjAa.Manifest("2026.12.26.169-f82bc723", entries, layout), spec.associate { it.first to byteArrayOf(1, 2, 3) })
    }

    @Test
    fun slotPackagesAreRecognisedByTheirLayout() {
        assertTrue(ValinetAa.isSlotsPackage(payload("slots")))
        assertFalse(ValinetAa.isSlotsPackage(payload("")))
    }

    @Test
    fun stagedFilesGoUnderSlotPluginAndRtAndGetAVersionFile() {
        val rels = ValinetAa.stagedEntries(payload(), srm = false).map { it.rel }
        assertEquals(
            listOf("slot/native_service", "slot/boot.sh", "plugin/libNbtAndroidAuto.so", "plugin/NbtAndroidAuto.manifest", "rt/car.png", "slot/version"),
            rels,
        )
        val v = ValinetAa.stagedEntries(payload(), srm = false).last()
        assertEquals("2026.12.26.169-f82bc723\n", String(v.data))
    }

    @Test
    fun srmFilesAreStagedOnlyWithSrm() {
        val with = ValinetAa.stagedEntries(payload(), srm = true).map { it.rel }
        assertTrue("sys/libnbt_aa_guard.so" in with && "sys/srm.cfg" in with)
        assertEquals(listOf("/var/opt/sys/libnbt_aa_guard.so", "/var/opt/sys/srm.cfg"), ValinetAa.bootstrapEntries(payload(), srm = true).map { it.path })
    }

    @Test
    fun bootstrapWithoutSrmIsTheLoaderAndItsManifest() {
        assertEquals(
            listOf("$plugin/libNbtAndroidAuto.so", "$plugin/NbtAndroidAuto.manifest"),
            ValinetAa.bootstrapEntries(payload(), srm = false).map { it.path },
        )
    }

    @Test
    fun anUnknownTargetIsRefusedBeforeAnythingIsWritten() {
        try {
            ValinetAa.stagedEntries(payload(extra = listOf("x/evil" to "/etc/passwd")), srm = false)
            fail("expected a refusal")
        } catch (e: JjAa.PayloadError) {
            assertTrue(e.message!!.contains("/etc/passwd"))
        }
    }

    @Test
    fun aPackageWithoutTheLoaderIsRefused() {
        val p = payload()
        val noLoader = JjAa.Payload(
            JjAa.Manifest("1", p.manifest.entries.filterNot { it.target.endsWith("libNbtAndroidAuto.so") }, "slots"), p.files,
        )
        try {
            ValinetAa.bootstrapEntries(noLoader, srm = false)
            fail("expected a refusal")
        } catch (_: JjAa.PayloadError) {
        }
    }

    @Test
    fun cksumMatchesThePosixTool() {
        assertEquals(4294967295L to 0L, ValinetAa.posixCksum(ByteArray(0)))
        assertEquals(1219131554L to 3L, ValinetAa.posixCksum("abc".toByteArray()))
    }

    @Test
    fun slotNamesAreNormalised() {
        assertEquals("a", ValinetAa.normalizeSlot(" A "))
        assertEquals("b", ValinetAa.normalizeSlot("b"))
        assertEquals("auto", ValinetAa.normalizeSlot(null))
        assertEquals("auto", ValinetAa.normalizeSlot("c"))
    }

    @Test
    fun theProjectIsToldFromAGitHubAddress() {
        assertEquals(AaRepo.VALINET, AaRepo.fromUrl("https://github.com/valinet/nbt-aacp/releases/download/v1/x.zip"))
        assertEquals(AaRepo.JAYJAY, AaRepo.fromUrl("https://github.com/JayJay3071/nbt-android-auto/releases/tag/v2"))
        assertNull(AaRepo.fromUrl(null))
        assertNull(AaRepo.fromUrl("https://example.com/a.zip"))
    }
}
