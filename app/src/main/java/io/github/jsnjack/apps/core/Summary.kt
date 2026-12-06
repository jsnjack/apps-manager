package io.github.jsnjack.apps.core

/** How many apps are current, have an update, or are not installed: the ring on the screen. */
data class Summary(val current: Int, val toUpdate: Int, val notInstalled: Int) {
    /** All apps on the release. */
    val total: Int get() = current + toUpdate + notInstalled
}

/** Counts [states]; a newer local build and an unreadable version count as current, since nothing is offered for them. */
fun summarize(states: List<AppState>): Summary = Summary(
    current = states.count { it == AppState.UP_TO_DATE || it == AppState.NEWER_INSTALLED || it == AppState.UNKNOWN_VERSION },
    toUpdate = states.count { it == AppState.UPDATE_AVAILABLE },
    notInstalled = states.count { it == AppState.NOT_INSTALLED },
)
