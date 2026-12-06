package io.github.jsnjack.apps.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import io.github.jsnjack.apps.core.signedByAppKey
import java.io.File
import java.io.IOException

/** What an APK file says about itself. */
data class ApkInfo(val packageName: String, val versionName: String?, val label: String, val signedByAppKey: Boolean)

/** Reads APK files and hands them to Android's package installer. Blocking: call from an IO thread. */
class ApkInstaller(private val context: Context) {

    /** The package, version, name and signer of [apk]. */
    fun inspect(apk: File): ApkInfo {
        val pm = context.packageManager
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val info = pm.getPackageArchiveInfo(apk.path, flags) ?: throw IOException("${apk.name} is not an Android app")
        val app = info.applicationInfo?.apply {
            sourceDir = apk.path
            publicSourceDir = apk.path
        }
        val signers = info.signingInfo?.apkContentsSigners?.map { it.toByteArray() }.orEmpty()
        return ApkInfo(
            packageName = info.packageName,
            versionName = info.versionName,
            label = app?.loadLabel(pm)?.toString() ?: info.packageName,
            signedByAppKey = signedByAppKey(signers),
        )
    }

    /**
     * Copies [apk] into an install session for [packageName] and commits it.
     * The bytes are in the session when this returns, so [apk] can go; the
     * result arrives at [InstallResultReceiver], tagged with [file].
     */
    fun install(apk: File, packageName: String, file: String) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(packageName)
            setSize(apk.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // No prompt when the manager installed the current version or updates itself, holds
            // UPDATE_PACKAGES_WITHOUT_USER_ACTION and the app targets a recent SDK (docs/updating.md).
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            // Android locks restricted settings, such as DeskLink's accessibility
            // service, for apps from downloaded or local files, not from a store.
            setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
        }
        val sessionId = installer.createSession(params)
        var committed = false
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite(SESSION_APK_NAME, 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                session.commit(resultIntent(sessionId, file).intentSender)
                committed = true
            }
        } catch (e: IOException) {
            throw IOException("handing $file to Android's installer failed: ${e.message}", e)
        } catch (e: SecurityException) {
            throw IOException("Android refused to install $file: ${e.message}", e)
        } finally {
            if (!committed) runCatching { installer.abandonSession(sessionId) }
        }
    }

    /**
     * Asks Android to uninstall [packageName], the app of the release file
     * [file]. Android always asks the user first; the result arrives at
     * [InstallResultReceiver].
     */
    fun uninstall(packageName: String, file: String) {
        // Its own action keeps this result apart from install sessions', whose request codes are session ids.
        val intent = Intent(context, InstallResultReceiver::class.java)
            .setAction(InstallResultReceiver.ACTION_UNINSTALL)
            .putExtra(InstallResultReceiver.EXTRA_FILE, file)
        val result = PendingIntent.getBroadcast(
            context, packageName.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        try {
            context.packageManager.packageInstaller.uninstall(packageName, result.intentSender)
        } catch (e: SecurityException) {
            throw IOException("Android refused to uninstall $file: ${e.message}", e)
        }
    }

    private fun resultIntent(sessionId: Int, file: String): PendingIntent {
        val intent = Intent(context, InstallResultReceiver::class.java).putExtra(InstallResultReceiver.EXTRA_FILE, file)
        // Mutable: the installer adds the status and, when it needs the user, the confirmation screen.
        return PendingIntent.getBroadcast(
            context, sessionId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }

    private companion object {
        const val SESSION_APK_NAME = "base.apk"
    }
}
