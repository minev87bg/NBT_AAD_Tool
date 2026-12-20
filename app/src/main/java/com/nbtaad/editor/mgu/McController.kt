package com.nbtaad.editor.mgu

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nbtaad.editor.MguKeyFinder
import com.nbtaad.editor.MguNetworkScanner
import com.nbtaad.editor.MguProfileStore
import com.nbtaad.editor.data.MguKeyStore
import com.nbtaad.editor.log.AppLog
import com.nbtaad.editor.net.CarDetector
import com.nbtaad.editor.net.MguConfig
import com.nbtaad.editor.net.MguDetector
import com.nbtaad.editor.net.NetworkBinder
import com.nbtaad.editor.net.SshSession
import com.nbtaad.editor.net.friendlyError
import com.nbtaad.editor.net.parseHostPort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The state behind the MGU (iDrive 7/8) hub's "Head unit status" card - phase one of this app's MGU support.
 * Later phases add browsing/installing apps through the Store's own deploy tool (mgu-deploy.sh); this phase only
 * proves the connection works and reports what is already on the unit, which is the thing every later phase
 * needs anyway.
 *
 * Root SSH on MGU is key-based, not this app's usual fixed NBT password, and this app does not and will not
 * enable it itself (see the "Root SSH" note the hub screen shows) - it only uses a key the person already has
 * from running that separate tool themselves.
 */
class McController(
    private val ctx: Context,
    private val scope: CoroutineScope,
    /** The head unit this app already found over the platform check, when there is one. */
    private val host: () -> String?,
) {
    private val keyStore = MguKeyStore(ctx)
    private val profileStore = MguProfileStore(ctx)

    var vin by mutableStateOf("")
    var keyPem by mutableStateOf(keyStore.readKey() ?: "")
    var hostOverride by mutableStateOf(keyStore.readHostOverride())
    var keySaved by mutableStateOf(keyStore.readKey() != null); private set

    var busy by mutableStateOf(false); private set
    var message by mutableStateOf(""); private set
    var error by mutableStateOf(false); private set

    fun saveKey() {
        val normalized = MguKeyFinder.normalizePrivateKey(keyPem)
        val pem = normalized ?: keyPem.trim()
        if (normalized != null) keyPem = normalized

        keyStore.writeHostOverride(hostOverride)
        if (pem.isEmpty()) {
            keyStore.clearKey()
            keySaved = false
        } else {
            keyStore.writeKey(pem)
            keySaved = true
        }

        val cleanVin = vin.trim().uppercase()
        val rawHost = hostOverride.trim()
        if (cleanVin.isNotEmpty() && rawHost.isNotEmpty()) {
            val (h, port) = parseHostPort(rawHost)
            profileStore.saveProfile(cleanVin, h, port, pem.ifEmpty { null })
        }
    }

    fun loadProfile() {
        val cleanVin = vin.trim().uppercase()
        if (cleanVin.isEmpty()) {
            message = "Enter a VIN first to load a saved profile."
            error = true
            return
        }
        val profile = profileStore.getProfile(cleanVin)
        if (profile == null) {
            message = "No saved profile found for VIN $cleanVin."
            error = true
            return
        }
        hostOverride = if (profile.port == 22) profile.ip else "${profile.ip}:${profile.port}"
        if (!profile.privateKey.isNullOrBlank()) {
            keyPem = profile.privateKey
        }
        error = false
        message = "Loaded profile for $cleanVin (${hostOverride})."
    }

    fun findKeyInDownloads() {
        if (busy) return
        busy = true
        error = false
        message = "Searching Downloads for a recent private key…"
        scope.launch(Dispatchers.IO) {
            try {
                val found = MguKeyFinder.findRecentPrivateKey(ctx)
                if (found != null) {
                    keyPem = found.content
                    error = false
                    message = "Found key: ${found.displayName} (${found.minutesAgo} min ago). Tap SAVE to keep it."
                } else {
                    error = true
                    message = "No valid private key found in Downloads from the last 30 minutes."
                }
            } catch (e: Exception) {
                AppLog.w("Mgu", "Key search failed: ${e.javaClass.simpleName}: ${e.message}")
                message = friendlyError(e)
                error = true
            } finally {
                busy = false
            }
        }
    }

    fun scanForSsh() {
        if (busy) return
        busy = true
        error = false
        message = "Scanning local networks for MGU SSH (ports 22, 2222)…"
        scope.launch(Dispatchers.IO) {
            try {
                NetworkBinder.bindToLocalNetwork(ctx)
                val preferredIp = hostOverride.trim().takeIf { it.isNotEmpty() }?.let { parseHostPort(it).first }
                    ?: host()?.let { parseHostPort(it).first }
                val found = scanLocalSubnets(preferredIp)
                if (found != null) {
                    val (ip, port) = found
                    hostOverride = if (port == 22) ip else "$ip:$port"
                    error = false
                    message = "Found SSH server at $hostOverride."
                } else {
                    error = true
                    message = "No open SSH server found on local networks."
                }
            } catch (e: Exception) {
                AppLog.w("Mgu", "SSH scan failed: ${e.javaClass.simpleName}: ${e.message}")
                message = friendlyError(e)
                error = true
            } finally {
                busy = false
            }
        }
    }

    private suspend fun scanLocalSubnets(preferredIp: String?): Pair<String, Int>? {
        val prefixes = mutableListOf<String>()
        try {
            val nets = CarDetector.localNetworks()
            val it = nets.javaClass.getMethod("iterator").invoke(nets) as? Iterator<*>
            // If CarDetector returns strings/InetAddresses or subnet objects, fall back cleanly below.
            if (it != null) {
                while (it.hasNext()) {
                    val s = it.next().toString()
                    val m = Regex("""(\d{1,3}\.\d{1,3}\.\d{1,3})""").find(s)
                    if (m != null && m.value !in prefixes) prefixes.add(m.value)
                }
            }
        } catch (_: Exception) {
            // Ignore reflection mismatch and use standard prefixes
        }
        if ("169.254.199" !in prefixes && preferredIp?.startsWith("169.254.") == true) {
            prefixes.add(preferredIp.substringBeforeLast('.'))
        }
        for (prefix in prefixes) {
            val hit = MguNetworkScanner.findMguSshHost(
                subnetPrefix = prefix,
                preferredIp = preferredIp
            )
            if (hit != null) return hit
        }
        return null
    }

    fun checkStatus() {
        if (busy) return
        val normalized = MguKeyFinder.normalizePrivateKey(keyPem)
        val pem = normalized ?: keyPem.trim()
        if (normalized != null) keyPem = normalized

        if (pem.isEmpty()) {
            message = "Paste the car's root SSH key first (see \"Root SSH\" below), then Save."
            error = true
            return
        }
        busy = true
        error = false
        message = "Looking for the head unit…"
        scope.launch(Dispatchers.IO) {
            try {
                NetworkBinder.bindToLocalNetwork(ctx)
                val target = hostOverride.trim().ifEmpty {
                    host()
                        ?: MguDetector.findHost(CarDetector.localNetworks())
                        ?: scanLocalSubnets(null)?.let { (ip, port) -> if (port == 22) ip else "$ip:$port" }
                }
                if (target == null) {
                    message = "No MGU head unit found. Join the car's own WiFi, connect ENET, or enter its address below."
                    error = true
                    return@launch
                }
                // "address:port" carries its own port - for a VPN/ENET-relay setup (ZeroTier, FlashXCode,
                // Turbocode and the like) that reaches the head unit through a remapped port; a plain address
                // still gets the usual root SSH port.
                val (h, port) = parseHostPort(target)
                message = "Logging in to $target…"
                SshSession(h, user = MguConfig.USER, port = port, privateKey = pem.toByteArray(Charsets.UTF_8)).use { ssh ->
                    val probe = ssh.exec("test -x ${MguConfig.DEPLOY_SH} && echo yes || echo no")
                    message = if (probe.text.trim() == "yes") {
                        val r = ssh.exec("${MguConfig.DEPLOY_SH} status --read-only", timeoutMs = 15000)
                        error = r.exit != 0
                        r.text.trim().ifEmpty { "Connected, but the deploy tool gave no output." }
                    } else {
                        "Logged in to $target as root - the connection works. " +
                            "The Store's deploy tool isn't installed on this head unit yet (next up)."
                    }
                    val cleanVin = vin.trim().uppercase()
                    if (cleanVin.isNotEmpty()) {
                        profileStore.saveProfile(cleanVin, h, port, pem)
                    }
                }
            } catch (e: Exception) {
                AppLog.w("Mgu", "Status check failed: ${e.javaClass.simpleName}: ${e.message}")
                message = friendlyError(e)
                error = true
            } finally {
                busy = false
            }
        }
    }
}
