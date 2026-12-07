package com.rheerkens.androidkeyboard.companion.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class OpStudioAddressesTest {
    @Test
    fun theCreditLinksToLowkeysSubdomain() {
        assertEquals("https://lowkey.opstudio.eu", OPSTUDIO_URL)
    }

    @Test
    fun everyOpStudioAddressInTheAppUsesLowkeysSubdomain() {
        val host = Regex("""\b(?:[a-z0-9-]+\.)*opstudio\.eu\b""")
        val found = File("src/main").walk()
            .filter { it.isFile && it.extension in setOf("kt", "xml") }
            .flatMap { file -> host.findAll(file.readText()).map { file.name to it.value } }
            .toList()
        assertTrue("no OpStudio addresses found", found.isNotEmpty())
        assertEquals(emptyList<Pair<String, String>>(), found.filter { it.second != "lowkey.opstudio.eu" })
    }
}
