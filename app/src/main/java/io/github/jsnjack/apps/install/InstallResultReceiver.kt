package io.github.jsnjack.apps.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import io.github.jsnjack.apps.AppsApplication

/** Receives the package installer's result for each install session and passes it to the updater. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val file = intent.getStringExtra(EXTRA_FILE) ?: return
        val updater = (context.applicationContext as AppsApplication).updater
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                updater.onConfirmationNeeded(file, intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
            PackageInstaller.STATUS_SUCCESS -> updater.onInstalled(file)
            PackageInstaller.STATUS_FAILURE_ABORTED -> updater.onInstallCancelled(file)
            else -> updater.onInstallFailed(file, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status")
        }
    }

    companion object {
        /** The release file name an install session belongs to. */
        const val EXTRA_FILE = "io.github.jsnjack.apps.FILE"
    }
}
