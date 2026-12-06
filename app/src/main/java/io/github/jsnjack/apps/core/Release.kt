package io.github.jsnjack.apps.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.format.DateTimeParseException

/** Where the install page keeps every app's APK: one asset per app, its label the version. */
const val RELEASE_API_URL = "https://api.github.com/repos/jsnjack/android-apps/releases/tags/apps"

/** Every APK download link of the apps release starts with this. */
const val RELEASE_DOWNLOAD_PREFIX = "https://github.com/jsnjack/android-apps/releases/download/apps/"

/** The largest release listing read; the real one is a few kilobytes. */
const val MAX_RELEASE_BYTES = 1L shl 20

/** The largest APK downloaded; the biggest app is about 12 MB. */
const val MAX_APK_BYTES = 200L shl 20

/** One APK on the apps release. [label] holds the app's version. */
@Serializable
data class ReleaseAsset(
    val name: String,
    val label: String? = null,
    val size: Long = 0,
    @SerialName("browser_download_url") val url: String,
    @SerialName("updated_at") val updatedAt: String = "",
) {
    /** The version from the label, or null when the label is missing or not a version. */
    val version: Version? get() = Version.parse(label)

    /** When the APK was uploaded, in epoch milliseconds, or null when GitHub's timestamp is missing or unreadable. */
    val uploadedAtMillis: Long?
        get() = try {
            Instant.parse(updatedAt).toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
}

@Serializable
private data class ReleaseJson(val assets: List<ReleaseAsset> = emptyList())

/** Thrown when the release listing is not what GitHub sends for the apps release. */
class ReleaseFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

private val json = Json { ignoreUnknownKeys = true }

/**
 * The APKs listed in a GitHub release response, sorted by file name. Assets
 * that are not APKs, are too big, or link anywhere but the apps release are
 * left out, so a changed listing can never point the manager elsewhere.
 */
fun parseRelease(body: String): List<ReleaseAsset> {
    val release = try {
        json.decodeFromString<ReleaseJson>(body)
    } catch (e: SerializationException) {
        throw ReleaseFormatException("release listing is not valid: ${e.message}", e)
    } catch (e: IllegalArgumentException) {
        throw ReleaseFormatException("release listing is not valid: ${e.message}", e)
    }
    return release.assets
        .filter { asset ->
            asset.name.endsWith(".apk") &&
                asset.name.all { it.isLetterOrDigit() || it in "._-" } &&
                asset.url == RELEASE_DOWNLOAD_PREFIX + asset.name &&
                asset.size in 1..MAX_APK_BYTES
        }
        .sortedBy { it.name }
}
