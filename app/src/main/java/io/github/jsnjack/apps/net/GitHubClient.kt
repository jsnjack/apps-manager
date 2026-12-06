package io.github.jsnjack.apps.net

import io.github.jsnjack.apps.core.MAX_RELEASE_BYTES
import io.github.jsnjack.apps.core.RELEASE_API_URL
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI

/** The answer to a release request. */
sealed interface ReleaseResponse {
    /** The release is unchanged since the ETag sent. */
    data object NotModified : ReleaseResponse

    /** The release listing and its ETag. */
    data class Fetched(val body: String, val etag: String?) : ReleaseResponse
}

/** Reads the apps release from GitHub's API without a token, and downloads its APKs. Blocking: call from an IO thread. */
class GitHubClient(private val userAgent: String) {

    /** The release listing, or [ReleaseResponse.NotModified] when it still matches [etag]. */
    fun release(etag: String?): ReleaseResponse {
        val conn = open(RELEASE_API_URL)
        try {
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("X-GitHub-Api-Version", API_VERSION)
            if (etag != null) conn.setRequestProperty("If-None-Match", etag)
            return when (val status = conn.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> ReleaseResponse.NotModified
                HttpURLConnection.HTTP_OK -> ReleaseResponse.Fetched(
                    conn.inputStream.use { readLimited(it, MAX_RELEASE_BYTES) }.decodeToString(),
                    conn.getHeaderField("ETag"),
                )
                HttpURLConnection.HTTP_FORBIDDEN, HTTP_TOO_MANY_REQUESTS ->
                    throw IOException("GitHub's limit of 60 requests an hour is used up; the next check will try again")
                else -> throw IOException("reading the apps release failed: HTTP $status")
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Downloads [url] to [target] through a temporary file in the same folder,
     * refusing more than [maxBytes]. [onProgress] gets the bytes read so far.
     */
    fun download(url: String, target: File, maxBytes: Long, onProgress: (Long) -> Unit) {
        val conn = open(url)
        val part = File(target.parentFile, target.name + ".part")
        try {
            val status = conn.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("downloading ${target.name} failed: HTTP $status")
            if (conn.contentLengthLong > maxBytes) throw IOException("${target.name} is larger than ${maxBytes shr 20} MB")
            conn.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) throw IOException("${target.name} is larger than ${maxBytes shr 20} MB")
                        output.write(buffer, 0, n)
                        onProgress(total)
                    }
                }
            }
            if (!part.renameTo(target)) throw IOException("could not move the download of ${target.name} into place")
        } finally {
            part.delete()
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", userAgent)
        }

    private fun readLimited(input: InputStream, maxBytes: Long): ByteArray {
        val bytes = input.readNBytes((maxBytes + 1).toInt())
        if (bytes.size > maxBytes) throw IOException("the release listing is larger than ${maxBytes shr 10} KB")
        return bytes
    }

    private companion object {
        const val API_VERSION = "2022-11-28"
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val TIMEOUT_MS = 20_000
        const val BUFFER_BYTES = 64 * 1024
    }
}
