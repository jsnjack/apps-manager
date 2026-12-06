package io.github.jsnjack.apps.core

import kotlinx.serialization.Serializable

/** How many events the activity log keeps. */
const val MAX_EVENTS = 50

/** Something App Manager did or found, for the "Recent" list. */
@Serializable
data class ActivityEvent(
    val atMillis: Long,
    val kind: Kind,
    val file: String,
    val name: String,
    val version: String? = null,
    val detail: String? = null,
    val background: Boolean = false,
) {
    /** What happened. */
    enum class Kind {
        /** A check found a new version of an installed app. */
        FOUND,

        /** An app that was not on the device was installed. */
        INSTALLED,

        /** An installed app was updated. */
        UPDATED,

        /** An install failed; [detail] says why. */
        FAILED,

        /** An app was uninstalled from its row's menu. */
        UNINSTALLED,

        /** An uninstall failed; [detail] says why. */
        UNINSTALL_FAILED,
    }
}

/** An update offered on the release: the app's file, name and the released version. */
data class Available(val file: String, val name: String, val version: Version)

/** [log] with [events] added, newest first, keeping the newest [max]. */
fun withEvents(log: List<ActivityEvent>, events: List<ActivityEvent>, max: Int = MAX_EVENTS): List<ActivityEvent> =
    (events + log).sortedByDescending { it.atMillis }.take(max)

/** The events that mean a version reached the user: found, or installed. */
private val SEEN = setOf(ActivityEvent.Kind.FOUND, ActivityEvent.Kind.INSTALLED, ActivityEvent.Kind.UPDATED)

/** FOUND events, at [atMillis], for the [updates] that [log] has not yet recorded as found or installed. */
fun newlyFound(updates: List<Available>, log: List<ActivityEvent>, atMillis: Long): List<ActivityEvent> {
    val seen = log.filter { it.kind in SEEN }.map { it.file to it.version }.toSet()
    return updates
        .filter { (it.file to it.version.toString()) !in seen }
        .map { ActivityEvent(atMillis, ActivityEvent.Kind.FOUND, it.file, it.name, it.version.toString()) }
}
