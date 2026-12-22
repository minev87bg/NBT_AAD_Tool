package com.nbtaad.editor.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteConnTest {
    @Test
    fun oneSharedAddressIsUsedForBothTheGatewayAndTheHeadUnit() {
        // The user typed the shared MDiag address only in the first box.
        assertEquals("10.77.0.2" to "10.77.0.2", RemoteConn.effective("10.77.0.2", ""))
        // ... or only in the head-unit box.
        assertEquals("10.77.0.2" to "10.77.0.2", RemoteConn.effective("", "10.77.0.2"))
    }

    @Test
    fun twoAddressesAreKeptApart() {
        assertEquals("10.77.0.2" to "10.77.0.9", RemoteConn.effective("10.77.0.2", "10.77.0.9"))
    }

    @Test
    fun spacesAreTrimmedAndEmptyIsNull() {
        assertEquals("10.77.0.2" to "10.77.0.2", RemoteConn.effective("  10.77.0.2  ", ""))
        assertEquals(null to null, RemoteConn.effective("", "   "))
    }

    @Test
    fun aSharedAddressWithAPortSurvives() {
        // A relay that remaps the port is kept verbatim; SSH parses "host:port" itself.
        assertEquals("10.77.0.2:2222" to "10.77.0.2:2222", RemoteConn.effective("10.77.0.2:2222", ""))
    }
}
