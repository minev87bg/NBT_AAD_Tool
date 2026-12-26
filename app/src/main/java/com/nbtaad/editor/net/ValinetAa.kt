package com.nbtaad.editor.net

import com.nbtaad.editor.install.Level
import com.nbtaad.editor.install.Reporter
import java.io.IOException

/** The two projects the "NBT Android Auto (original NBT)" page can take its package from. */
enum class AaRepo(val label: String, val owner: String, val projectUrl: String, val releasesUrl: String) {
    VALINET(
        "valinet", "valinet",
        "https://github.com/valinet/nbt-aacp",
        "https://api.github.com/repos/valinet/nbt-aacp/releases",
    ),
    JAYJAY(
        "JayJay3071", "JayJay3071",
        "https://github.com/JayJay3071/nbt-android-auto",
        "https://api.github.com/repos/JayJay3071/nbt-android-auto/releases",
    );

    companion object {
        /** Which project a GitHub address belongs to, or null (a file from the phone has none). */
        fun fromUrl(url: String?): AaRepo? {
            val u = url?.lowercase() ?: return null
            return entries.firstOrNull { u.contains("/${it.owner.lowercase()}/") }
        }
    }
}

/**
 * valinet's NBT Android Auto / CarPlay package (https://github.com/valinet/nbt-aacp), installed the way its own
 * installer (installer/nbt_aa_installer.py) does it over SSH: the whole package is staged under
 * NbtAndroidAutoUpdate/ and a `request` file is written LAST ("install auto|a|b"); the head unit's boot service then
 * swaps the chosen slot (slot-a or slot-b of NbtAndroidAutoRT) in at the next start and keeps the other one as the way
 * back. Only the small loader and its manifest in Plugins/NbtAndroidAuto are written directly, because they must be
 * there for the service to run at all. Every file goes under a temporary name, is checked and then renamed.
 * Like [JjAa], this app only reads the project's own release zip; it never bundles or redistributes it.
 */
object ValinetAa {
    const val RT_DIR = JjAa.RT_DIR
    const val PLUGIN_DIR = JjAa.PLUGIN_DIR
    const val UPDATE_DIR = "/var/opt/hmi/data/rw/NbtAndroidAutoUpdate"
    const val SLOT_FILE = "$RT_DIR/slot"
    const val SLOT_INFO = "/fs/ram3/nbt-aa-slot-info"
    const val SLOT_LINK = "/fs/ram3/nbt-aa-slot"
    const val SRM_DIR = "/var/opt/sys"
    const val SRM_CFG = "$SRM_DIR/srm.cfg"
    const val SRM_GUARD = "$SRM_DIR/libnbt_aa_guard.so"
    const val SRM_HOOK_LEGACY = "$SRM_DIR/libnbt_aa_hook.so"
    val SRM_FILES = listOf(SRM_GUARD, SRM_CFG)

    const val CREDITS =
        "NBT Android Auto / CarPlay: the NBT Android Auto contributors, led by Valentin Radu (valinet), " +
            "https://github.com/valinet/nbt-aacp\n" +
            "Built on NBT-AAD, Copyright (c) 2026 nanaisu, https://github.com/Sq00ky/Supra-iDrive6-Android-Auto, " +
            "and on https://github.com/JayJay3071/nbt-android-auto\n\n" +
            "Licensed under the PolyForm Noncommercial License 1.0.0 (private and other noncommercial use, no " +
            "commercial use); CarPlay, the decoder and the other files listed in the project's NOTICE.md are under " +
            "the GNU GPL version 3. This app only downloads the release the person picks and installs it."

    /** A package made for the slot installer (`"layout": "slots"` in its manifest). */
    fun isSlotsPackage(p: JjAa.Payload): Boolean = p.manifest.layout == "slots"

    fun normalizeSlot(slot: String?): String {
        val s = slot?.trim()?.lowercase().orEmpty()
        return if (s == "a" || s == "b") s else "auto"
    }

    private fun SshSession.putAtomic(data: ByteArray, target: String, mode: String) = JjAa.putFile(this, data, target, mode)

    class Staged(val rel: String, val mode: String, val data: ByteArray)

    /** What goes under NbtAndroidAutoUpdate/: slot/…, plugin/…, rt/… (and sys/… with SRM) plus slot/version. */
    fun stagedEntries(payload: JjAa.Payload, srm: Boolean): List<Staged> {
        val out = ArrayList<Staged>()
        for (e in payload.manifest.entries) {
            val data = payload.files.getValue(e.source)
            val t = e.target
            val rel = when {
                t.startsWith("{slot}/") -> "slot/" + t.removePrefix("{slot}/")
                t.startsWith("$PLUGIN_DIR/") -> "plugin/" + t.removePrefix("$PLUGIN_DIR/")
                t.startsWith("$RT_DIR/") -> "rt/" + t.removePrefix("$RT_DIR/")
                t in SRM_FILES -> if (srm) "sys/" + t.substringAfterLast('/') else continue
                else -> throw JjAa.PayloadError("This package puts a file at $t, which this installer does not know how to place.")
            }
            out += Staged(rel, e.mode, data)
        }
        out += Staged("slot/version", "644", (payload.manifest.version + "\n").toByteArray(Charsets.US_ASCII))
        return out
    }

    class Target(val path: String, val mode: String, val data: ByteArray)

    /** The files written straight to their place so the service can run at the next start: the SRM pair, or the loader and its manifest. */
    fun bootstrapEntries(payload: JjAa.Payload, srm: Boolean): List<Target> {
        val entries = payload.manifest.entries
        if (srm) {
            val found = entries.filter { it.target in SRM_FILES }
            if (SRM_FILES.any { f -> found.none { it.target == f } }) {
                throw JjAa.PayloadError("This package has no SRM files (guard and srm.cfg), so \"Install with SRM\" is not possible.")
            }
            return found.map { Target(it.target, it.mode, payload.files.getValue(it.source)) }
        }
        val plugin = entries.filter { it.target.startsWith("$PLUGIN_DIR/") }
        if (plugin.none { it.target.endsWith("/libNbtAndroidAuto.so") } || plugin.none { it.target.endsWith("/NbtAndroidAuto.manifest") }) {
            throw JjAa.PayloadError("The package is missing the loader or its manifest.")
        }
        return plugin.map { Target(it.target, it.mode, payload.files.getValue(it.source)) }
    }

    private val CRC_TABLE = IntArray(256) { i ->
        var c = i shl 24
        repeat(8) { c = if (c and 0x80000000.toInt() != 0) (c shl 1) xor 0x04C11DB7 else c shl 1 }
        c
    }

    /** The POSIX `cksum` of [data]: (CRC, length), as the head unit's own `cksum` prints them. */
    fun posixCksum(data: ByteArray): Pair<Long, Long> {
        var crc = 0
        for (b in data) crc = (crc shl 8) xor CRC_TABLE[((crc ushr 24) xor (b.toInt() and 0xFF)) and 0xFF]
        var n = data.size.toLong()
        while (n != 0L) {
            crc = (crc shl 8) xor CRC_TABLE[((crc ushr 24) xor (n and 0xFF).toInt()) and 0xFF]
            n = n ushr 8
        }
        return (crc.inv().toLong() and 0xFFFFFFFFL) to data.size.toLong()
    }

    /** {path: (crc, size)} of what is on the head unit already, from one `cksum` call; empty if it has none. */
    private fun installedSums(ssh: SshSession, paths: List<String>): Map<String, Pair<Long, Long>> {
        if (paths.isEmpty()) return emptyMap()
        val r = ssh.exec("cksum " + paths.joinToString(" ") { "'$it'" } + " 2>/dev/null", timeoutMs = 20_000)
        val out = HashMap<String, Pair<Long, Long>>()
        for (line in r.text.lines()) {
            val p = line.trim().split(Regex("\\s+"), limit = 3)
            if (p.size == 3 && p[0].all { it.isDigit() } && p[1].all { it.isDigit() }) out[p[2]] = p[0].toLong() to p[1].toLong()
        }
        return out
    }

    class Outcome(val version: String, val filesStaged: Int, val slot: String, val srm: Boolean)

    fun install(
        host: String,
        password: String,
        payload: JjAa.Payload,
        rep: Reporter,
        port: Int = SshConfig.PORT,
        slot: String = "auto",
        srm: Boolean = false,
    ): Outcome {
        val reqSlot = normalizeSlot(slot)
        // build both lists first: a package this app cannot place is refused before the head unit is touched
        val staged = stagedEntries(payload, srm)
        val boot = bootstrapEntries(payload, srm)
        rep.say("Logging in to $host${if (port != SshConfig.PORT) ":$port" else ""}…", Level.INFO)
        return SshSession(host, password, port = port).use { ssh ->
            rep.say("Logged in.", Level.INFO)
            JjAa.preflight(ssh) { line -> rep.say(line, if (line.startsWith("  warning")) Level.WARN else Level.INFO) }
            rep.say("Package ${payload.manifest.version}, ${payload.manifest.entries.size} files", Level.INFO)
            if (srm && ssh.exec("test -d '$SRM_DIR'").exit != 0) {
                throw IOException("The SRM folder $SRM_DIR was not found on the head unit.")
            }
            ssh.exec("chmod 700 '$RT_DIR'")
            rep.say("Slot: " + if (reqSlot == "auto") "the one that is not running" else reqSlot.uppercase(), Level.INFO)
            // 1. the whole package, staged; the request comes last, so a lost connection is never applied
            ssh.exec("rm -r '$UPDATE_DIR'")
            ssh.exec("mkdir -p '$UPDATE_DIR'")
            for (d in staged.map { "$UPDATE_DIR/" + it.rel.substringBeforeLast('/', "") }.distinct()) ssh.exec("mkdir -p '$d'")
            val total = staged.sumOf { it.data.size.toLong() }.coerceAtLeast(1L)
            var done = 0L
            for (s in staged) {
                val name = s.rel.substringAfterLast('/')
                rep.say("  stage $name (${s.data.size} bytes)", Level.INFO)
                ssh.putAtomic(s.data, "$UPDATE_DIR/${s.rel}", s.mode)
                done += s.data.size
                rep.progress(name, done, total)
            }
            // 2. what has to exist before the boot service can run
            if (srm) {
                rep.say("SRM support:", Level.INFO)
                for (t in boot) {
                    rep.say("  write ${t.path.substringAfterLast('/')} (${t.data.size} bytes)", Level.INFO)
                    ssh.putAtomic(t.data, t.path, t.mode)
                }
                ssh.exec("rm -f '$SRM_HOOK_LEGACY'")
                rep.say("SRM: the guard loads the package into iDrive at the next start. A srm.cfg that was there is replaced.", Level.WARN)
            } else {
                installPluginFolder(ssh, boot, rep)
            }
            // 3. the request, last
            ssh.putAtomic("install $reqSlot\n".toByteArray(Charsets.US_ASCII), "$UPDATE_DIR/request", "644")
            rep.say(
                if (reqSlot == "auto") "Staged for the slot that is not running." else "Staged for slot ${reqSlot.uppercase()}.",
                Level.OK,
            )
            rep.say("Done. Now restart the head unit: the new version is put in place at its start.", Level.OK)
            Outcome(payload.manifest.version, staged.size, reqSlot, srm)
        }
    }

    /** Plugins/NbtAndroidAuto holds the loader and its manifest only: left alone when it has exactly these; else both go
     * into plugin.new and are swapped in with one command, so iDrive finds the old pair, no folder, or the new pair. */
    private fun installPluginFolder(ssh: SshSession, boot: List<Target>, rep: Reporter) {
        val names = boot.map { it.path.substringAfterLast('/') }.sorted()
        val present = ssh.exec("ls '$PLUGIN_DIR'").text.split(Regex("\\s+")).filter { it.isNotEmpty() && it != "." && it != ".." }.sorted()
        val sums = installedSums(ssh, boot.map { it.path })
        if (present == names && boot.all { sums[it.path] == posixCksum(it.data) }) {
            for (n in names) rep.say("  same  $n", Level.INFO)
            return
        }
        val staging = "$RT_DIR/plugin.new"
        val old = "$RT_DIR/plugin.old"
        ssh.exec("rm -rf '$staging' '$old' && mkdir -p '$staging'")
        for (t in boot) {
            val name = t.path.substringAfterLast('/')
            rep.say("  write $name (${t.data.size} bytes)", Level.INFO)
            ssh.putAtomic(t.data, "$staging/$name", t.mode)
        }
        val swap = ssh.exec(
            "(test ! -d '$PLUGIN_DIR' || mv '$PLUGIN_DIR' '$old') && mv '$staging' '$PLUGIN_DIR' && rm -rf '$old'",
            timeoutMs = 20_000,
        )
        if (swap.exit != 0) throw IOException("Could not swap the loader into $PLUGIN_DIR: ${swap.err.trim().ifEmpty { "exit ${swap.exit}" }}")
        rep.say("  $PLUGIN_DIR: the loader and its manifest swapped in", Level.INFO)
    }

    /** Does the package on the head unit apply a queued request at its next start (the SRM guard, or a loader with the boot service)? */
    private fun readsRequests(ssh: SshSession): Boolean {
        if (ssh.exec("test -f '$SRM_GUARD'").exit == 0) return true
        val g = ssh.exec("grep -c NbtAndroidAutoUpdate '$PLUGIN_DIR/libNbtAndroidAuto.so'")
        if (g.exit == 0) return true
        if (g.exit != 127) return false
        return ssh.exec("cat '$PLUGIN_DIR/libNbtAndroidAuto.so'", timeoutMs = 30_000).text.contains("NbtAndroidAutoUpdate")
    }

    class UninstallOutcome(val queued: Boolean, val notRemoved: List<String>)

    fun uninstall(host: String, password: String, rep: Reporter, port: Int = SshConfig.PORT): UninstallOutcome {
        rep.say("Logging in to $host${if (port != SshConfig.PORT) ":$port" else ""}…", Level.INFO)
        return SshSession(host, password, port = port).use { ssh ->
            rep.say("Logged in.", Level.INFO)
            if (ssh.exec("test -d '/var/opt/hmi/data/rw'").exit != 0) {
                throw IOException("HMI data directory not found - this does not look like the original NBT.")
            }
            rep.say("Stopping the Android Auto service…", Level.INFO)
            for (p in listOf("native_service", "nbt_cluster", "nbt_remote")) ssh.exec("slay -f -Q -s TERM $p")
            Thread.sleep(3000)
            if (readsRequests(ssh)) {
                ssh.exec("mkdir -p '$UPDATE_DIR'")
                ssh.putAtomic("uninstall\n".toByteArray(Charsets.US_ASCII), "$UPDATE_DIR/request", "644")
                rep.say("Uninstall queued: the head unit removes everything at its next start.", Level.OK)
                return@use UninstallOutcome(true, emptyList())
            }
            // a package from before the boot service reads no request: removed now, as the old installer did
            rep.say("  a package from before the boot service: removed now", Level.INFO)
            ssh.exec("test -d '$RT_DIR' && touch '$RT_DIR/disabled'")
            ssh.exec("rm -f '$SLOT_LINK' '$SLOT_INFO'")
            val notRemoved = ArrayList<String>()
            for (dir in listOf(PLUGIN_DIR, RT_DIR, UPDATE_DIR)) {
                ssh.exec("rm -r '$dir'")
                val still = ssh.exec("test -e '$dir'").exit == 0
                rep.say("  ${if (still) "NOT removed" else "removed"} $dir", if (still) Level.WARN else Level.OK)
                if (still) notRemoved += dir
            }
            UninstallOutcome(false, notRemoved)
        }
    }

    /** What is on the head unit: which slot starts, which one runs, the version in each, a waiting update, SRM. */
    class SlotStatus(
        val selected: String,
        val running: String?,
        val versionA: String?,
        val versionB: String?,
        val updateWaiting: Boolean,
        val srm: Boolean,
    )

    /** Reads the slot state; null when this head unit has no slot layout at all (nothing, or the older flat package). */
    fun readSlots(ssh: SshSession): SlotStatus? {
        val a = ssh.exec("test -d '$RT_DIR/slot-a'").exit == 0
        val b = ssh.exec("test -d '$RT_DIR/slot-b'").exit == 0
        val waiting = ssh.exec("test -f '$UPDATE_DIR/request'").exit == 0
        if (!a && !b && !waiting) return null
        fun first(path: String) = ssh.exec("sed 1q '$path'").takeIf { it.exit == 0 }?.text?.trim()?.ifEmpty { null }
        val selected = if (first(SLOT_FILE)?.lowercase()?.startsWith("b") == true) "b" else "a"
        val running = ssh.exec("cat '$SLOT_INFO'").text.lines()
            .firstOrNull { it.startsWith("running=") }?.removePrefix("running=")?.trim()?.takeIf { it == "a" || it == "b" }
        return SlotStatus(
            selected, running,
            if (a) first("$RT_DIR/slot-a/version") else null,
            if (b) first("$RT_DIR/slot-b/version") else null,
            waiting,
            ssh.exec("test -f '$SRM_GUARD'").exit == 0,
        )
    }

    /** Restarts the head unit through the package's own `nbt_reset` (the way its installer's "Reboot head unit" does). */
    fun reboot(host: String, password: String, port: Int = SshConfig.PORT): Boolean = SshSession(host, password, port = port).use { ssh ->
        val cmd = "R='$RT_DIR'; S='$SLOT_LINK'; test -x \$S/nbt_reset || S=\$R/slot-`sed 1q \$R/slot 2>/dev/null`; " +
            "test -x \$S/nbt_reset || S=\$R; test -x \$S/nbt_reset || exit 127; " +
            "LD_LIBRARY_PATH=/opt/sys/lib:/lib:/usr/lib \$S/nbt_reset"
        try {
            ssh.exec(cmd, timeoutMs = 30_000).exit != 127
        } catch (_: IOException) {
            true // the connection dropped because the head unit is restarting
        }
    }
}
