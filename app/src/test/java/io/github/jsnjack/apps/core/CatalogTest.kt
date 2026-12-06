package io.github.jsnjack.apps.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    private fun asset(name: String) = ReleaseAsset(name, "1.0.0", 1000, RELEASE_DOWNLOAD_PREFIX + name)

    @Test
    fun `names built-in apps and their packages`() {
        val entry = entriesFor(listOf(asset("weather-widget.apk")), emptyMap()).single()
        assertEquals("Weather Widget", entry.name)
        assertEquals("net.surfly.weather.widget", entry.packageName)
    }

    @Test
    fun `an unknown file gets a name from the file and no package`() {
        val entry = entriesFor(listOf(asset("photo-frame.apk")), emptyMap()).single()
        assertEquals("Photo Frame", entry.name)
        assertNull(entry.packageName)
    }

    @Test
    fun `an app learned at install time keeps its package and name`() {
        val learned = mapOf("photo-frame.apk" to KnownApp("photo-frame.apk", "io.example.frame", "Frame"))
        val entry = entriesFor(listOf(asset("photo-frame.apk")), learned).single()
        assertEquals("Frame", entry.name)
        assertEquals("io.example.frame", entry.packageName)
    }

    @Test
    fun `the built-in list wins over a learned entry for the same file`() {
        val learned = mapOf("wallet.apk" to KnownApp("wallet.apk", "io.example.other", "Other"))
        assertEquals("io.github.jsnjack.wallet", entriesFor(listOf(asset("wallet.apk")), learned).single().packageName)
    }

    @Test
    fun `sorts by name with the manager itself last`() {
        val entries = entriesFor(listOf(asset(SELF_FILE), asset("wristnav.apk"), asset("desklink.apk"), asset("wallet.apk")), emptyMap())
        assertEquals(listOf("DeskLink", "Wallet", "Wristnav", "App Manager"), entries.map { it.name })
        assertTrue(entries.last().isSelf)
        assertFalse(entries.first().isSelf)
    }

    @Test
    fun `built-in files and packages are unique`() {
        assertEquals(BUILT_IN_APPS.size, BUILT_IN_APPS.map { it.file }.toSet().size)
        assertEquals(BUILT_IN_APPS.size, BUILT_IN_APPS.map { it.packageName }.toSet().size)
    }

    @Test
    fun `file names become words`() {
        assertEquals("Wahoo Share", nameFromFile("wahoo-share.apk"))
        assertEquals("My App 2", nameFromFile("my_app.2.apk"))
        assertEquals("", nameFromFile(".apk"))
    }
}
