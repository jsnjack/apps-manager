package io.github.jsnjack.apps.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SummaryTest {
    @Test
    fun `counts current, updates and missing apps`() {
        val summary = summarize(
            listOf(
                AppState.UP_TO_DATE, AppState.UP_TO_DATE, AppState.UPDATE_AVAILABLE,
                AppState.NOT_INSTALLED, AppState.NEWER_INSTALLED, AppState.UNKNOWN_VERSION,
            ),
        )
        assertEquals(Summary(current = 4, toUpdate = 1, notInstalled = 1), summary)
        assertEquals(6, summary.total)
    }

    @Test
    fun `an empty release has nothing to count`() {
        assertEquals(Summary(0, 0, 0), summarize(emptyList()))
    }
}
