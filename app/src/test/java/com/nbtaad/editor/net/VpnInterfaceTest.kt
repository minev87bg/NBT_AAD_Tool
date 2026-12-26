package com.nbtaad.editor.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnInterfaceTest {
    @Test
    fun vpnAppsInterfacesAreRecognised() {
        listOf("tun0", "wg0", "tailscale0", "ppp0", "ztabcdef", "TUN1").forEach { assertTrue(it, CarDetector.isVpnInterface(it)) }
    }

    @Test
    fun wifiEthernetAndMobileAreNot() {
        listOf("wlan0", "eth0", "rmnet_data1", "lo", "v4-rmnet0").forEach { assertFalse(it, CarDetector.isVpnInterface(it)) }
    }
}
