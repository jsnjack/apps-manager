package io.github.jsnjack.apps.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AppStateTest {
    private val latest = Version(0, 24, 0)

    @Test
    fun `not installed when there is no installed version`() {
        assertEquals(AppState.NOT_INSTALLED, stateOf(latest, null))
    }

    @Test
    fun `an older installed version has an update`() {
        assertEquals(AppState.UPDATE_AVAILABLE, stateOf(latest, "0.23.9"))
        assertEquals(AppState.UPDATE_AVAILABLE, stateOf(latest, "0.0.1"))
    }

    @Test
    fun `the released version is up to date`() {
        assertEquals(AppState.UP_TO_DATE, stateOf(latest, "0.24.0"))
    }

    @Test
    fun `a newer local build is left alone`() {
        assertEquals(AppState.NEWER_INSTALLED, stateOf(latest, "0.25.0"))
    }

    @Test
    fun `no update is offered when either version is unreadable`() {
        assertEquals(AppState.UNKNOWN_VERSION, stateOf(null, "0.24.0"))
        assertEquals(AppState.UNKNOWN_VERSION, stateOf(latest, ""))
        assertEquals(AppState.UNKNOWN_VERSION, stateOf(latest, "0.2"))
    }
}
