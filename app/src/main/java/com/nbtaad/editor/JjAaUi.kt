package com.nbtaad.editor.net

import android.content.Context
import com.nbtaad.editor.install.AssetInfo
import com.nbtaad.editor.install.Level
import com.nbtaad.editor.install.ReleaseInfo
import com.nbtaad.editor.install.ReleasesApi
import com.nbtaad.editor.install.Reporter
import com.nbtaad.editor.log.AppLog
import com.nbtaad.editor.update.UpdateLogic
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream
import org.json.JSONObject

/**
 * Installs JayJay3071's "NBT Android Auto" package - Android Auto and CarPlay for the ORIGINAL BMW NBT (QNX,
 * ~2012-07 to 2015-09). This is a DIFFERENT head unit generation from NBT Evo: the project's own README says
 * plainly that "NBT Evo uses a different DSI library and is not supported", and [preflight] below refuses rather
 * than guess if the checks that tell the two apart do not come back as expected. Keep this separate from the
 * app's NBT-AAD/EVO flows (net/Ssh.kt's EnvRemote, install/HeadUnit.kt) - different hardware, different protocol,
 * different files on the head unit.
 *
 * Ported from that project's own installer/nbt_aa_installer.py: the same two target folders, the same atomic
 * tmp-write / verify / chmod / rename per file (its sshd has no reliable SFTP either), the same manifest-driven
 * file list and the same special-casing (iap.sh enables sound, decoder.hw only on a first install, nbt_reset's
 * gateway file is only ever stored here, never used to send a reset - the head unit's own nbt_reset program does
 * that, from its iDrive page, exactly as AGENTS.md requires: never a direct shutdown/reset from this app).
 *
 * Licensing: a release's finished files are under the PolyForm Noncommercial License 1.0.0 (no commercial use).
 * Valentin Radu's own permission for his programs inside it (nbt_decoder, nbt_carplay, nbt_reset) is granted to
 * JayJay3071 for "the resulting binary releases of nbt-android-auto" specifically and may not be transferred or
 * sublicensed (see PERMISSION-valinet-binary-releases.txt) - so this app must never bundle or redistribute that
 * payload itself. It only reads whatever official release zip the person already downloaded from
 * https://github.com/JayJay3071/nbt-android-auto/releases (the same "...-Python-....zip" their own installer
 * uses) and pushes its files to the head unit over SSH; nothing from it is kept in this app's own repository or
 * APK. [CREDITS] and [permissionText] must be shown wherever this feature shows "About"/"Credits" information -
 * that is condition 3 of Valentin Radu's permission.
 */
object JjAa {
    const val PROJECT_URL = "https://github.com/JayJay3071/nbt-android-auto"
    const val RELEASES_LIST_URL = "https://api.github.com/repos/JayJay3071/nbt-android-auto/releases"
    const val DEFAULT_HOST = "169.254.199.99"

    const val RT_DIR = "/var/opt/hmi/data/rw/NbtAndroidAutoRT"
    const val PLUGIN_DIR = "/var/opt/hmi/data/rw/Plugins/NbtAndroidAuto"

    const val CREDITS =
        "Sharp picture and hardware decoding (nbt_decoder), CarPlay (nbt_carplay) and the head unit reset " +
            "(nbt_reset): Copyright (c) 2026 Valentin Radu <valentin.radu@valinet.ro>, " +
            "https://github.com/valinet/nbt-android-auto\n" +
            "Android Auto core and controller code: NBT-AAD, Copyright (c) 2026 nanaisu, " +
            "https://github.com/Sq00ky/Supra-iDrive6-Android-Auto\n" +
            "Source of everything, licenses: $PROJECT_URL\n\n" +
            "The finished files of a release are under the PolyForm Noncommercial License 1.0.0: free for private " +
            "and other noncommercial use, no commercial use."

    /** The project's own releases (what a person would see browsing its GitHub Releases page), newest first. */
    fun releases(ctx: Context): List<ReleaseInfo> = ReleasesApi.listFrom(ctx, RELEASES_LIST_URL)

    /**
     * The asset of a release this app can read: the cross-platform Python zip (script + payload/ folder), not the
     * Windows .exe - that one is a PyInstaller archive with the payload packed inside it in a way this app does not
     * parse.
     */
    fun payloadAsset(release: ReleaseInfo): AssetInfo? =
        release.assets.firstOrNull { it.name.endsWith(".zip", ignoreCase = true) && it.name.contains("python", ignoreCase = true) }

    // ---- payload: the official release zip, read and checked, never bundled by this app ----

    data class ManifestEntry(val source: String, val target: String, val mode: String, val size: Long, val sha256: String)
    data class Manifest(val version: String, val entries: List<ManifestEntry>)

    /** A verified payload: the manifest, and every file it lists, by its manifest "source" name. */
    class Payload(val manifest: Manifest, val files: Map<String, ByteArray>) {
        /** The full text of Valentin Radu's permission, read from the release's own copy so it can never drift
         * from what the project actually ships (condition 3 of that permission wants it shown verbatim). */
        val permissionText: String
            get() = files.entries.firstOrNull { it.key.endsWith("PERMISSION-valinet-binary-releases.txt") }
