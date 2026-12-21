package com.nbtaad.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RebuildPemTest {
    private val body = "A".repeat(100)

    @Test
    fun aKeyWithoutLineBreaksIsWrappedAgain() {
        val pem = rebuildPem("-----BEGIN RSA PRIVATE KEY-----$body-----END RSA PRIVATE KEY-----")!!
        val lines = pem.trim().lines()
        assertEquals("-----BEGIN RSA PRIVATE KEY-----", lines.first())
        assertEquals("-----END RSA PRIVATE KEY-----", lines.last())
        assertEquals(64, lines[1].length)
        assertEquals(36, lines[2].length)
    }

    @Test
    fun aKeyWithLineBreaksKeepsItsBody() {
        val pem = rebuildPem("-----BEGIN OPENSSH PRIVATE KEY-----\r\n${"B".repeat(64)}\r\nBBBB\r\n-----END OPENSSH PRIVATE KEY-----\r\n")!!
        assertEquals("B".repeat(68), pem.lines().drop(1).takeWhile { !it.startsWith("-----END") }.joinToString(""))
    }

    @Test
    fun otherTextIsNotAKey() {
        assertNull(rebuildPem("https://example.com"))
        assertNull(rebuildPem("-----BEGIN PRIVATE KEY----------END PRIVATE KEY-----"))
        assertNull(rebuildPem("-----BEGIN CERTIFICATE-----$body-----END CERTIFICATE-----"))
    }
}
