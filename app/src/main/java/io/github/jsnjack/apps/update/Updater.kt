package io.github.jsnjack.apps.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import io.github.jsnjack.apps.LOG_TAG
import io.github.jsnjack.apps.Notifier
import io.github.jsnjack.apps.core.ActivityEvent
import io.github.jsnjack.apps.core.AppEntry
import io.github.jsnjack.apps.core.AppState
import io.github.jsnjack.apps.core.Available
import io.github.jsnjack.apps.core.KnownApp
import io.github.jsnjack.apps.core.MAX_APK_BYTES
import io.github.jsnjack.apps.core.ReleaseFormatException
import io.github.jsnjack.apps.core.Version
import io.github.jsnjack.apps.core.entriesFor
import io.github.jsnjack.apps.core.newlyFound
import io.github.jsnjack.apps.core.parseRelease
import io.github.jsnjack.apps.core.stateOf
import io.github.jsnjack.apps.install.ApkInstaller
import io.github.jsnjack.apps.net.GitHubClient
import io.github.jsnjack.apps.net.ReleaseResponse
import io.github.jsnjack.apps.store.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** One app on the screen: the release's APK and what is installed. */
data class AppRow(val entry: AppEntry, val installedVersion: String?, val state: AppState)

/** The state of the last check. */
data class CheckStatus(val lastCheckMillis: Long = 0, val error: String? = null, val checking: Boolean = false)

/** What is happening to one app's install. */
sealed interface InstallProgress {
    /** Downloading the APK; [percent] from 0 to 100. */
    data class Downloading(val percent: Int) : InstallProgress

    /** Checking the APK and handing it to Android. */
    data object Installing : InstallProgress

    /** Android shows, or has notified, a confirmation the user has to accept. */
    data object WaitingForYou : InstallProgress

    /** The install failed with [message]. */
    data class Failed(val message: String) : InstallProgress
}

/**
 * Reads the apps release, works out which apps are missing or out of date,
 * and installs them one at a time: download, check the signer, hand to Android.
 * The screen and the background check share one instance.
 */
class Updater(
    private val context: Context,
    private val settings: Settings,
    private val client: GitHubClient,
    private val installer: ApkInstaller,
    private val notifier: Notifier,
) {
    private val rowsFlow = MutableStateFlow<List<AppRow>>(emptyList())
    private val statusFlow = MutableStateFlow(CheckStatus())
    private val progressFlow = MutableStateFlow<Map<String, InstallProgress>>(emptyMap())
    private val eventsFlow = MutableStateFlow<List<ActivityEvent>>(emptyList())
    private val confirmationFlow = MutableSharedFlow<Intent>(extraBufferCapacity = CONFIRMATION_BUFFER)
    private val checkLock = Mutex()
    private val installLock = Mutex()

    /** Every APK on the release with its installed version, the manager itself last. */
    val rows: StateFlow<List<AppRow>> = rowsFlow.asStateFlow()

    /** When the release was last checked, and why the last check failed. */
    val status: StateFlow<CheckStatus> = statusFlow.asStateFlow()

    /** Installs in progress or failed, by file name. */
    val progress: StateFlow<Map<String, InstallProgress>> = progressFlow.asStateFlow()

    /** What App Manager found and installed, newest first. */
    val events: StateFlow<List<ActivityEvent>> = eventsFlow.asStateFlow()

    /** Confirmation screens to show; while the screen collects these, results need no notification. */
    val confirmations: SharedFlow<Intent> = confirmationFlow

    private val screenOpen: Boolean get() = confirmationFlow.subscriptionCount.value > 0

    /** Recomputes [rows] from the last release listing and the installed packages. */
    fun refresh() {
        val assets = settings.releaseBody?.let { body ->
            try {
                parseRelease(body)
            } catch (e: ReleaseFormatException) {
                Log.w(LOG_TAG, "stored release listing unreadable: ${e.message}")
                null
            }
        }.orEmpty()
        rowsFlow.value = entriesFor(assets, settings.learnedApps()).map { entry ->
            val installed = entry.packageName?.let(::installedVersionName)
            AppRow(entry, installed, stateOf(entry.asset.version, installed))
        }
        statusFlow.update { it.copy(lastCheckMillis = settings.lastCheckMillis, error = settings.lastError) }
        eventsFlow.value = settings.events()
    }

    /** Reads the release from GitHub; false when that failed, with the reason in [status]. */
    suspend fun check(): Boolean = checkLock.withLock {
        statusFlow.update { it.copy(checking = true) }
        try {
            val etag = settings.releaseEtag.takeIf { settings.releaseBody != null }
            when (val response = withContext(Dispatchers.IO) { client.release(etag) }) {
                ReleaseResponse.NotModified -> settings.checked(System.currentTimeMillis(), null, null)
                is ReleaseResponse.Fetched -> {
                    val assets = parseRelease(response.body)
                    settings.checked(System.currentTimeMillis(), response.body, response.etag)
                    Log.i(LOG_TAG, "release lists ${assets.size} apps")
                }
            }
            true
        } catch (e: IOException) {
            checkFailed(e)
        } catch (e: ReleaseFormatException) {
            checkFailed(e)
        } finally {
            statusFlow.update { it.copy(checking = false) }
            refresh()
            recordFoundUpdates()
        }
    }

    /**
     * Downloads [entry]'s APK, checks that it is signed with the app key and is
     * the package and version the release names, and hands it to Android. The
     * result arrives later through [onInstalled] and the other callbacks.
     */
    suspend fun install(entry: AppEntry) = installLock.withLock {
        val file = entry.asset.name
        val apk = File(File(context.cacheDir, APK_DIR).apply { mkdirs() }, file)
        try {
            setProgress(file, InstallProgress.Downloading(0))
            withContext(Dispatchers.IO) {
                var lastPercent = 0
                client.download(entry.asset.url, apk, MAX_APK_BYTES) { read ->
                    val percent = (read * 100 / entry.asset.size.coerceAtLeast(1)).toInt().coerceIn(0, 100)
                    if (percent != lastPercent) {
                        lastPercent = percent
                        setProgress(file, InstallProgress.Downloading(percent))
                    }
                }
            }
            setProgress(file, InstallProgress.Installing)
            val info = withContext(Dispatchers.IO) { installer.inspect(apk) }
            if (!info.signedByAppKey) throw IOException("$file is not signed with your app key")
            if (entry.packageName != null && info.packageName != entry.packageName) {
                throw IOException("$file holds ${info.packageName}, not ${entry.packageName}")
            }
            val labelled = entry.asset.version
            if (labelled != null && Version.parse(info.versionName) != labelled) {
                throw IOException("$file is version ${info.versionName}, but the release says $labelled")
            }
            if (entry.packageName == null) settings.learn(KnownApp(file, info.packageName, info.label))
            withContext(Dispatchers.IO) { installer.install(apk, info.packageName, file) }
            Log.i(LOG_TAG, "handed $file ${info.versionName} to the installer")
        } catch (e: IOException) {
            Log.w(LOG_TAG, "installing $file failed: ${e.message}")
            onInstallFailed(file, e.message ?: e.javaClass.simpleName)
        } finally {
            apk.delete()
        }
    }

    /** Installs every update, the manager itself last because installing it ends this process; returns how many it started. */
    suspend fun installUpdates(): Int {
        val updates = rows.value.filter { it.state == AppState.UPDATE_AVAILABLE }.sortedBy { it.entry.isSelf }
        updates.forEach { install(it.entry) }
        return updates.size
    }

    /** Android needs the user to accept installing [file]: shows [confirm] on the screen, or notifies. */
    fun onConfirmationNeeded(file: String, confirm: Intent?) {
        if (confirm == null) {
            onInstallFailed(file, "Android asked for a confirmation but sent no screen for it")
            return
        }
        setProgress(file, InstallProgress.WaitingForYou)
        if (!(screenOpen && confirmationFlow.tryEmit(confirm))) notifier.needsConfirmation(file, nameOf(file), confirm)
    }

    /** [file] is installed. */
    fun onInstalled(file: String) {
        Log.i(LOG_TAG, "installed $file")
        setProgress(file, null)
        val wasInstalled = rows.value.firstOrNull { it.entry.asset.name == file }?.installedVersion != null
        refresh()
        val row = rows.value.firstOrNull { it.entry.asset.name == file }
        val kind = if (wasInstalled) ActivityEvent.Kind.UPDATED else ActivityEvent.Kind.INSTALLED
        record(ActivityEvent(System.currentTimeMillis(), kind, file, nameOf(file), row?.installedVersion, background = !screenOpen))
        if (screenOpen) notifier.cancel(file) else notifier.installed(file, nameOf(file), row?.installedVersion)
    }

    /** The user declined Android's confirmation for [file]. */
    fun onInstallCancelled(file: String) {
        setProgress(file, null)
        notifier.cancel(file)
    }

    /** Installing [file] failed with [message]. */
    fun onInstallFailed(file: String, message: String) {
        Log.w(LOG_TAG, "install of $file failed: $message")
        setProgress(file, InstallProgress.Failed(message))
        refresh()
        val version = rows.value.firstOrNull { it.entry.asset.name == file }?.entry?.asset?.label
        record(ActivityEvent(System.currentTimeMillis(), ActivityEvent.Kind.FAILED, file, nameOf(file), version, message, !screenOpen))
        if (!screenOpen) notifier.failed(file, nameOf(file), message)
    }

    /** Asks Android to uninstall [entry]'s app; Android asks the user first, then [onUninstalled] follows. */
    fun uninstall(entry: AppEntry) {
        val packageName = entry.packageName ?: return
        try {
            installer.uninstall(packageName, entry.asset.name)
        } catch (e: IOException) {
            onUninstallFailed(entry.asset.name, e.message ?: "Android refused the uninstall")
        }
    }

    /** Android asks the user to accept uninstalling [file]'s app. Only the screen starts an uninstall, so only the screen shows it. */
    fun onUninstallConfirmationNeeded(file: String, confirm: Intent?) {
        when {
            confirm == null -> onUninstallFailed(file, "Android asked for a confirmation but sent no screen for it")
            !(screenOpen && confirmationFlow.tryEmit(confirm)) -> Log.i(LOG_TAG, "uninstall of $file not asked: the screen closed")
        }
    }

    /** [file]'s app is uninstalled. */
    fun onUninstalled(file: String) {
        Log.i(LOG_TAG, "uninstalled $file")
        val version = rows.value.firstOrNull { it.entry.asset.name == file }?.installedVersion
        setProgress(file, null)
        refresh()
        record(ActivityEvent(System.currentTimeMillis(), ActivityEvent.Kind.UNINSTALLED, file, nameOf(file), version))
    }

    /** Uninstalling [file]'s app failed with [message]. */
    fun onUninstallFailed(file: String, message: String) {
        Log.w(LOG_TAG, "uninstall of $file failed: $message")
        record(ActivityEvent(System.currentTimeMillis(), ActivityEvent.Kind.UNINSTALL_FAILED, file, nameOf(file), detail = message))
    }

    private fun recordFoundUpdates() {
        val updates = rows.value.mapNotNull { row ->
            val version = row.entry.asset.version
            if (row.state == AppState.UPDATE_AVAILABLE && version != null) Available(row.entry.asset.name, row.entry.name, version) else null
        }
        record(newlyFound(updates, settings.events(), System.currentTimeMillis()))
    }

    private fun record(events: List<ActivityEvent>) {
        settings.record(events)
        eventsFlow.value = settings.events()
    }

    private fun record(event: ActivityEvent) = record(listOf(event))

    private fun checkFailed(e: Exception): Boolean {
        val message = e.message ?: e.javaClass.simpleName
        Log.w(LOG_TAG, "check failed: $message")
        settings.checkFailed(message)
        return false
    }

    private fun setProgress(file: String, progress: InstallProgress?) =
        progressFlow.update { if (progress == null) it - file else it + (file to progress) }

    private fun nameOf(file: String): String =
        rows.value.firstOrNull { it.entry.asset.name == file }?.entry?.name ?: file

    private fun installedVersionName(packageName: String): String? = try {
        context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)).versionName.orEmpty()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private companion object {
        const val APK_DIR = "apks"
        const val CONFIRMATION_BUFFER = 8
    }
}
