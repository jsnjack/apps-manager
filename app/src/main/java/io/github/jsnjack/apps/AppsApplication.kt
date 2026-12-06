package io.github.jsnjack.apps

import android.app.Application
import android.content.pm.PackageManager
import androidx.work.Configuration
import io.github.jsnjack.apps.install.ApkInstaller
import io.github.jsnjack.apps.net.GitHubClient
import io.github.jsnjack.apps.store.Settings
import io.github.jsnjack.apps.update.CheckWorker
import io.github.jsnjack.apps.update.Updater

/** Logcat tag for every log line in the app (`make logs`). */
const val LOG_TAG = "AppManager"

/** Owns the settings, notifications and the updater shared by the screen and the background check. */
class AppsApplication : Application(), Configuration.Provider {
    /** The stored release listing, check times and choices. */
    val settings: Settings by lazy { Settings(this) }

    /** The app's notifications. */
    val notifier: Notifier by lazy { Notifier(this) }

    /** Checks the release and installs apps. */
    val updater: Updater by lazy {
        val version = packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)).versionName
        Updater(this, settings, GitHubClient("AppManager/$version (Android)"), ApkInstaller(this), notifier)
    }

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        CheckWorker.schedule(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()
}
