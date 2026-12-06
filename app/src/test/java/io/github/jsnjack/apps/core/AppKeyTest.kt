package io.github.jsnjack.apps.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppKeyTest {
    @Test
    fun `hashes to lower-case hex SHA-256`() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc".toByteArray()))
    }

    @Test
    fun `an APK without signers or with another key is refused`() {
        assertFalse(signedByAppKey(emptyList()))
        assertFalse(signedByAppKey(listOf("another certificate".toByteArray())))
    }

    @Test
    fun `an APK signed only with the app key's certificate is accepted`() {
        // The public certificate exported from the app key (keytool -exportcert).
        val certificate = javaClass.getResourceAsStream("/app-key.der")!!.use { it.readBytes() }
        assertTrue(signedByAppKey(listOf(certificate)))
        assertFalse(signedByAppKey(listOf(certificate, "another certificate".toByteArray())))
    }
}
