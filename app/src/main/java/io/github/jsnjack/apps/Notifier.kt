package io.github.jsnjack.apps

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** The manager's notifications: updates waiting, a confirmation Android needs, and install results. */
class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** Creates the two channels: one for what needs a tap, one for quiet results. */
    fun createChannels() {
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_ACTION, context.getString(R.string.channel_action), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_RESULT, context.getString(R.string.channel_result), NotificationManager.IMPORTANCE_LOW),
            ),
        )
    }

    /** Updates found while automatic installs are off; a tap opens the list. */
    fun updatesAvailable(names: List<String>) = post(
        ID_UPDATES, CHANNEL_ACTION,
        context.resources.getQuantityString(R.plurals.notify_updates_title, names.size, names.size),
        names.joinToString(", "),
        openApp(),
    )

    /** Android wants the user to confirm installing [name]; a tap shows its confirmation. */
    fun needsConfirmation(file: String, name: String, confirm: Intent) = post(
        idFor(file), CHANNEL_ACTION,
        context.getString(R.string.notify_confirm_title, name),
        context.getString(R.string.notify_confirm_text),
        PendingIntent.getActivity(context, idFor(file), confirm, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
    )

    /** [name] was installed or updated in the background. */
    fun installed(file: String, name: String, version: String?) = post(
        idFor(file), CHANNEL_RESULT,
        context.getString(R.string.notify_installed_title, name),
        version?.let { context.getString(R.string.notify_installed_text, it) },
        openApp(),
    )

    /** Installing [name] in the background failed with [message]. */
    fun failed(file: String, name: String, message: String) = post(
        idFor(file), CHANNEL_ACTION,
        context.getString(R.string.notify_failed_title, name),
        message,
        openApp(),
    )

    /** Removes [file]'s notification. */
    fun cancel(file: String) = manager.cancel(idFor(file))

    private fun post(id: Int, channel: String, title: String, text: String?, tap: PendingIntent) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun idFor(file: String): Int = FIRST_FILE_ID + (file.hashCode() and 0xffff)

    private companion object {
        const val CHANNEL_ACTION = "action"
        const val CHANNEL_RESULT = "result"
        const val ID_UPDATES = 1
        const val FIRST_FILE_ID = 1000
    }
}
