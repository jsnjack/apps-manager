package io.github.jsnjack.apps.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    @Test
    fun `parses a monova version with or without the tag's v`() {
        assertEquals(Version(0, 24, 0), Version.parse("0.24.0"))
        assertEquals(Version(1, 2, 3), Version.parse("v1.2.3"))
        assertEquals(Version(0, 59, 8), Version.parse(" 0.59.8 "))
    }

    @Test
    fun `rejects anything that is not three numbers`() {
        listOf(null, "", "0.2", "1.2.3.4", "1.2.x", "1.2.3-beta", "latest", "1..2", "9999999.0.0").forEach {
            assertNull("\"$it\"", Version.parse(it))
        }
    }

    @Test
    fun `orders by major, then minor, then patch, numerically`() {
        assertTrue(Version(0, 10, 0) > Version(0, 9, 99))
        assertTrue(Version(1, 0, 0) > Version(0, 999, 999))
        assertTrue(Version(0, 24, 1) > Version(0, 24, 0))
        assertEquals(0, Version(2, 3, 4).compareTo(Version(2, 3, 4)))
    }
}
