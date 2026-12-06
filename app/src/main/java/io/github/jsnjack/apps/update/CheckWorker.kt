package io.github.jsnjack.apps.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.jsnjack.apps.AppsApplication
import io.github.jsnjack.apps.core.AppState
import java.util.concurrent.TimeUnit

/** The background check: reads the release, then installs updates or notifies about them. */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as AppsApplication
        // A failed check waits for the next period rather than retrying sooner.
        if (!app.updater.check()) return Result.success()
        val updates = app.updater.rows.value.filter { it.state == AppState.UPDATE_AVAILABLE }
        when {
            updates.isEmpty() -> Unit
            app.settings.autoInstall -> app.updater.installUpdates()
            else -> app.notifier.updatesAvailable(updates.map { it.entry.name })
        }
        return Result.success()
    }

    companion object {
        /** How often the release is checked in the background. */
        const val INTERVAL_HOURS = 6L
        private const val WORK_NAME = "check"

        /** Schedules the periodic check on an unmetered network, keeping an existing schedule. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CheckWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                // The screen checks when it opens; without the delay the first background run
                // installed updates the moment the app was first opened, before its setup.
                .setInitialDelay(INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
