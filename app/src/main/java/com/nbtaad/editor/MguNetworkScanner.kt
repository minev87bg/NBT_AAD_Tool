package com.nbtaad.editor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket

object MguNetworkScanner {

    suspend fun findMguSshHost(
        subnetPrefix: String,
        preferredIp: String? = null,
        ports: List<Int> = listOf(22, 2222),
        timeoutMs: Int = 900
    ): Pair<String, Int>? = withContext(Dispatchers.IO) {

        if (!preferredIp.isNullOrBlank()) {
            for (port in ports) {
                if (isSshBannerOpen(preferredIp, port, timeoutMs)) {
                    return@withContext preferredIp to port
                }
            }
        }

        val semaphore = Semaphore(32)
        val candidates = (1..254).map { "$subnetPrefix.$it" }
            .filter { it != preferredIp }

        val jobs = candidates.map { ip ->
            async {
                semaphore.withPermit {
                    for (port in ports) {
                        if (isSshBannerOpen(ip, port, timeoutMs)) {
                            return@withPermit ip to port
                        }
                    }
                    null
                }
            }
        }

        jobs.awaitAll().firstOrNull { it != null }
    }

    private fun isSshBannerOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                socket.soTimeout = timeoutMs
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val banner = reader.readLine()
                banner != null && banner.startsWith("SSH-", ignoreCase = true)
            }
        } catch (_: Exception) {
            false
        }
    }
}