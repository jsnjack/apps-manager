package io.github.jsnjack.apps.core

/** What the manager can do for one app on this device. */
enum class AppState {
    /** Not on this device, or its package is not known yet. */
    NOT_INSTALLED,

    /** The release has a newer version than the one installed. */
    UPDATE_AVAILABLE,

    /** The installed version is the released one. */
    UP_TO_DATE,

    /** A build newer than the release is installed, such as a local one. */
    NEWER_INSTALLED,

    /** Installed, but the release's label or the installed name is not a version. */
    UNKNOWN_VERSION,
}

/** Compares the released [latest] version with the [installed] versionName; null [installed] means not installed. */
fun stateOf(latest: Version?, installed: String?): AppState {
    if (installed == null) return AppState.NOT_INSTALLED
    val current = Version.parse(installed)
    if (latest == null || current == null) return AppState.UNKNOWN_VERSION
    return when {
        current < latest -> AppState.UPDATE_AVAILABLE
        current > latest -> AppState.NEWER_INSTALLED
        else -> AppState.UP_TO_DATE
    }
}
