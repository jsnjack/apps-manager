package io.github.jsnjack.apps.core

import io.github.jsnjack.apps.core.ActivityEvent.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityTest {
    private fun event(at: Long, kind: Kind = Kind.UPDATED, file: String = "wallet.apk", version: String? = "1.0.0") =
        ActivityEvent(at, kind, file, "Wallet", version)

    @Test
    fun `new events go first and the oldest fall off`() {
        val log = (1L..5L).map { event(it) }
        val result = withEvents(log, listOf(event(10)), max = 3)
        assertEquals(listOf(10L, 5L, 4L), result.map { it.atMillis })
    }

    @Test
    fun `events are kept newest first whatever order they come in`() {
        assertEquals(listOf(3L, 2L, 1L), withEvents(listOf(event(2)), listOf(event(1), event(3))).map { it.atMillis })
    }

    @Test
    fun `an update is found once per version`() {
        val updates = listOf(Available("wallet.apk", "Wallet", Version(0, 24, 0)))
        val first = newlyFound(updates, emptyList(), atMillis = 100)
        assertEquals(1, first.size)
        assertEquals(Kind.FOUND, first.single().kind)
        assertEquals("0.24.0", first.single().version)
        assertTrue(newlyFound(updates, first, atMillis = 200).isEmpty())
    }

    @Test
    fun `a newer version of the same app is found again`() {
        val log = listOf(event(1, Kind.FOUND, version = "0.24.0"))
        val found = newlyFound(listOf(Available("wallet.apk", "Wallet", Version(0, 25, 0))), log, atMillis = 2)
        assertEquals(listOf("0.25.0"), found.map { it.version })
    }

    @Test
    fun `a failed install does not count as found`() {
        val log = listOf(event(1, Kind.FAILED, version = "0.24.0"))
        assertEquals(1, newlyFound(listOf(Available("wallet.apk", "Wallet", Version(0, 24, 0))), log, atMillis = 2).size)
    }

    @Test
    fun `an uninstall or a failed one does not count as found`() {
        val log = listOf(event(1, Kind.UNINSTALLED, version = "0.24.0"), event(2, Kind.UNINSTALL_FAILED, version = "0.24.0"))
        assertEquals(1, newlyFound(listOf(Available("wallet.apk", "Wallet", Version(0, 24, 0))), log, atMillis = 3).size)
    }
}
