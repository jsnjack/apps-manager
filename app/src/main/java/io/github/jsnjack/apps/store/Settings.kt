package io.github.jsnjack.apps.store

import android.content.Context
import androidx.core.content.edit
import io.github.jsnjack.apps.core.ActivityEvent
import io.github.jsnjack.apps.core.KnownApp
import io.github.jsnjack.apps.core.withEvents
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The last release listing, check times, the automatic-install choice and the apps learned at install time. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The release listing from the last successful check, for showing the list without the network. */
    val releaseBody: String? get() = prefs.getString(KEY_RELEASE_BODY, null)

    /** GitHub's ETag for [releaseBody]; an unchanged release then costs no rate limit. */
    val releaseEtag: String? get() = prefs.getString(KEY_RELEASE_ETAG, null)

    /** When the release was last read or confirmed unchanged, in epoch milliseconds; 0 for never. */
    val lastCheckMillis: Long get() = prefs.getLong(KEY_LAST_CHECK, 0)

    /** Why the last check failed, or null after a successful one. */
    val lastError: String? get() = prefs.getString(KEY_LAST_ERROR, null)

    /** Whether background checks install updates themselves, or only notify. */
    var autoInstall: Boolean
        get() = prefs.getBoolean(KEY_AUTO_INSTALL, true)
        set(value) = prefs.edit { putBoolean(KEY_AUTO_INSTALL, value) }

    /** Records a successful check; [body] and [etag] are null when the release was unchanged. */
    fun checked(atMillis: Long, body: String?, etag: String?) = prefs.edit {
        putLong(KEY_LAST_CHECK, atMillis)
        remove(KEY_LAST_ERROR)
        if (body != null) {
            putString(KEY_RELEASE_BODY, body)
            if (etag != null) putString(KEY_RELEASE_ETAG, etag) else remove(KEY_RELEASE_ETAG)
        }
    }

    /** Records a failed check. */
    fun checkFailed(message: String) = prefs.edit { putString(KEY_LAST_ERROR, message) }

    /** Apps learned from installed APKs, by file name. */
    fun learnedApps(): Map<String, KnownApp> {
        val text = prefs.getString(KEY_LEARNED, null) ?: return emptyMap()
        return try {
            json.decodeFromString<List<KnownApp>>(text).associateBy { it.file }
        } catch (_: SerializationException) {
            emptyMap()
        }
    }

    /** Remembers which package [app]'s file installs, so the next check can tell whether it is installed. */
    fun learn(app: KnownApp) {
        val apps = learnedApps() + (app.file to app)
        prefs.edit { putString(KEY_LEARNED, json.encodeToString(apps.values.toList())) }
    }

    /** What App Manager found and installed, newest first. */
    fun events(): List<ActivityEvent> {
        val text = prefs.getString(KEY_EVENTS, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<ActivityEvent>>(text)
        } catch (_: SerializationException) {
            emptyList()
        }
    }

    /** Adds [events] to the activity log, which keeps the newest ones. */
    fun record(events: List<ActivityEvent>) {
        if (events.isEmpty()) return
        prefs.edit { putString(KEY_EVENTS, json.encodeToString(withEvents(events(), events))) }
    }

    private companion object {
        const val FILE = "manager"
        const val KEY_RELEASE_BODY = "release_body"
        const val KEY_RELEASE_ETAG = "release_etag"
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_LAST_ERROR = "last_error"
        const val KEY_AUTO_INSTALL = "auto_install"
        const val KEY_LEARNED = "learned_apps"
        const val KEY_EVENTS = "events"
        val json = Json { ignoreUnknownKeys = true }
    }
}
