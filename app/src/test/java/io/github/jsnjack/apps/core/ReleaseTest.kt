package io.github.jsnjack.apps.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class ReleaseTest {
    private fun asset(name: String, label: String? = "1.0.0", size: Long = 1000, url: String = RELEASE_DOWNLOAD_PREFIX + name) =
        """{"name":"$name",${label?.let { "\"label\":\"$it\"," } ?: ""}"size":$size,"browser_download_url":"$url","updated_at":"2026-12-06T14:56:51Z","uploader":{"login":"x"}}"""

    private fun release(vararg assets: String) = """{"tag_name":"apps","assets":[${assets.joinToString(",")}]}"""

    @Test
    fun `reads each APK's name, version, size and link, sorted by name`() {
        val assets = parseRelease(release(asset("wallet.apk", "0.24.0", 12322523), asset("desklink.apk", "0.84.1")))
        assertEquals(listOf("desklink.apk", "wallet.apk"), assets.map { it.name })
        val wallet = assets[1]
        assertEquals(Version(0, 24, 0), wallet.version)
        assertEquals(12322523L, wallet.size)
        assertEquals(RELEASE_DOWNLOAD_PREFIX + "wallet.apk", wallet.url)
    }

    @Test
    fun `reads when the APK was uploaded`() {
        val asset = parseRelease(release(asset("wallet.apk"))).single()
        assertEquals(java.time.Instant.parse("2026-12-06T14:56:51Z").toEpochMilli(), asset.uploadedAtMillis)
        assertNull(asset.copy(updatedAt = "").uploadedAtMillis)
        assertNull(asset.copy(updatedAt = "yesterday").uploadedAtMillis)
    }

    @Test
    fun `an asset without a label has no version`() {
        assertNull(parseRelease(release(asset("wallet.apk", label = null))).single().version)
    }

    @Test
    fun `leaves out files that are not APKs`() {
        val assets = parseRelease(release(asset("wallet.apk"), asset("notes.txt"), asset("watch.prg")))
        assertEquals(listOf("wallet.apk"), assets.map { it.name })
    }

    @Test
    fun `leaves out links outside the apps release`() {
        val assets = parseRelease(
            release(
                asset("evil.apk", url = "https://example.com/evil.apk"),
                asset("other.apk", url = "https://github.com/someone/else/releases/download/apps/other.apk"),
                asset("plain.apk", url = "http://github.com/jsnjack/android-apps/releases/download/apps/plain.apk"),
                asset("wallet.apk"),
            ),
        )
        assertEquals(listOf("wallet.apk"), assets.map { it.name })
    }

    @Test
    fun `leaves out names that could leave the download folder`() {
        val name = "..%2F..%2Fx.apk"
        assertTrue(parseRelease(release(asset(name))).isEmpty())
        assertTrue(parseRelease(release(asset("a b.apk"))).isEmpty())
    }

    @Test
    fun `leaves out empty and oversized APKs`() {
        assertTrue(parseRelease(release(asset("empty.apk", size = 0))).isEmpty())
        assertTrue(parseRelease(release(asset("huge.apk", size = MAX_APK_BYTES + 1))).isEmpty())
    }

    @Test
    fun `a release without assets lists nothing`() {
        assertTrue(parseRelease("""{"tag_name":"apps"}""").isEmpty())
    }

    @Test
    fun `a listing that is not a release fails with ReleaseFormatException`() {
        listOf("", "not json", "[]", """{"assets":"x"}""", """{"assets":[{"name":"a.apk"}]}""").forEach { body ->
            try {
                parseRelease(body)
                fail("accepted \"$body\"")
            } catch (_: ReleaseFormatException) {
            }
        }
    }

    @Test
    fun `random damage to a listing only ever fails with ReleaseFormatException`() {
        val good = release(asset("wallet.apk", "0.24.0"), asset("desklink.apk", "0.84.1"), asset("notes.txt"))
        val random = Random(20261206)
        repeat(5_000) {
            val chars = good.toCharArray()
            repeat(1 + random.nextInt(8)) {
                val i = random.nextInt(chars.size)
                chars[i] = when (random.nextInt(3)) {
                    0 -> "{}[]\",:0123456789aZ\\".random(random)
                    1 -> ' '
                    else -> random.nextInt(0x20, 0x7f).toChar()
                }
            }
            val body = String(chars).take(random.nextInt(1, chars.size + 1))
            try {
                parseRelease(body).forEach { assertTrue(it.name.endsWith(".apk")) }
            } catch (_: ReleaseFormatException) {
            } catch (e: Exception) {
                fail("\"$body\" failed with ${e.javaClass.name}: ${e.message}")
            }
        }
    }
}
