package com.nbtaad.editor.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LicParseTest {
    @Test
    fun aWrappedLicWithLineBreaksGivesItsPid() {
        val body = "MIACAQMwgAYJKoZIhvcNAQcBoIAkgASC\nBAAwgDCABgkqhkiG9w0BBwGggCSABIIE\nAAAA\n"
        val xml = """<?xml version="1.0" encoding="UTF-8"?><tld xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" pid="0" Version="01.00.00">
$body</tld>"""
        val (pid, der) = PsdzKeyRecovery.parseLic(xml.toByteArray())
        assertEquals("0", pid)
        assertEquals(true, der.isNotEmpty() && der[0] == 0x30.toByte())
    }

    @Test
    fun aBareFileHasNoPid() {
        val (pid, _) = PsdzKeyRecovery.parseLic(byteArrayOf(0x30, 0x82.toByte(), 1, 2))
        assertNull(pid)
    }
}
