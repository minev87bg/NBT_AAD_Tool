package com.nbtaad.editor.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IpConfigParseTest {
    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test
    fun readsIpNetmaskAndGateway() {
        val r = Hsfz.parseIpConfig(b(0x62, 0x17, 0x2A, 0, 10, 230, 1, 60, 255, 255, 255, 0, 10, 230, 1, 1))
        assertEquals(Hsfz.IpConfig("10.230.1.60", "255.255.255.0", "10.230.1.1"), r)
    }

    @Test
    fun rejectsIpv6TooShortWrongEchoAndEmptyAddress() {
        assertNull(Hsfz.parseIpConfig(b(0x62, 0x17, 0x2A, 1, 10, 230, 1, 60, 255, 255, 255, 0, 10, 230, 1, 1)))
        assertNull(Hsfz.parseIpConfig(b(0x62, 0x17, 0x2A, 0, 10, 230, 1, 60)))
        assertNull(Hsfz.parseIpConfig(b(0x62, 0x17, 0x2B, 0, 10, 230, 1, 60, 255, 255, 255, 0, 10, 230, 1, 1)))
        assertNull(Hsfz.parseIpConfig(b(0x62, 0x17, 0x2A, 0, 0, 0, 0, 0, 255, 255, 255, 0, 10, 230, 1, 1)))
    }
}
