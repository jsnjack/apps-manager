package io.github.jsnjack.apps.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.jsnjack.apps.R
import io.github.jsnjack.apps.core.AppState
import io.github.jsnjack.apps.store.Settings
import io.github.jsnjack.apps.update.AppRow
import io.github.jsnjack.apps.update.CheckStatus
import io.github.jsnjack.apps.update.CheckWorker
import io.github.jsnjack.apps.update.InstallProgress
import io.github.jsnjack.apps.update.Updater
import kotlinx.coroutines.launch

/** How old the last check may be before opening the app checks again. */
private const val CHECK_ON_OPEN_AFTER_MS = 15 * DateUtils.MINUTE_IN_MILLIS

/** Background checks run every six hours; a day without one means One UI is holding them back. */
private const val STALE_AFTER_MS = DateUtils.DAY_IN_MILLIS

/** The list of apps with their versions and actions, the setup the device still needs, and the automatic-install switch. */
@Composable
fun AppsScreen(updater: Updater, settings: Settings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows by updater.rows.collectAsStateWithLifecycle()
    val status by updater.status.collectAsStateWithLifecycle()
    val progress by updater.progress.collectAsStateWithLifecycle()
    var autoInstall by remember { mutableStateOf(settings.autoInstall) }
    // Bumped on every resume so the setup cards notice settings changed outside the app.
    var resumes by remember { mutableIntStateOf(0) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumes++
        updater.refresh()
        if (System.currentTimeMillis() - updater.status.value.lastCheckMillis > CHECK_ON_OPEN_AFTER_MS) {
            scope.launch { updater.check() }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            updater.confirmations.collect { context.startSafely(it) }
        }
    }

    val setup = remember(resumes, status) { setupNeeds(context, status) }
    val updates = rows.count { it.state == AppState.UPDATE_AVAILABLE }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        LazyColumn(
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Header(status, updates, onCheck = { scope.launch { updater.check() } }, onUpdateAll = { scope.launch { updater.installUpdates() } })
            }
            items(setup) { need -> SetupCard(need) }
            items(rows, key = { it.entry.asset.name }) { row ->
                AppRowItem(row, progress[row.entry.asset.name], onInstall = { scope.launch { updater.install(row.entry) } })
            }
            item {
                AutoInstallSwitch(autoInstall) {
                    autoInstall = it
                    settings.autoInstall = it
                }
            }
        }
    }
}

@Composable
private fun Header(status: CheckStatus, updates: Int, onCheck: () -> Unit, onUpdateAll: () -> Unit) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
        val checked = when {
            status.checking -> stringResource(R.string.checking)
            status.lastCheckMillis == 0L -> stringResource(R.string.never_checked)
            else -> stringResource(
                R.string.checked_at,
                DateUtils.getRelativeTimeSpanString(status.lastCheckMillis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
            )
        }
        Text(checked, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        status.error?.let {
            Text(stringResource(R.string.check_failed, it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCheck, enabled = !status.checking) { Text(stringResource(R.string.check_now)) }
            if (updates > 0) Button(onClick = onUpdateAll) { Text(stringResource(R.string.update_all, updates)) }
        }
    }
}

@Composable
private fun AppRowItem(row: AppRow, progress: InstallProgress?, onInstall: () -> Unit) {
    val context = LocalContext.current
    val packageName = row.entry.packageName
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(context, packageName.takeIf { row.installedVersion != null }, row.entry.name)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(row.entry.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    describe(context, row, progress),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (progress is InstallProgress.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (progress is InstallProgress.Downloading) {
                    LinearProgressIndicator(
                        progress = { progress.percent / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            val busy = progress != null && progress !is InstallProgress.Failed
            val launch = packageName?.let { context.packageManager.getLaunchIntentForPackage(it) }
            when {
                busy -> Unit
                row.state == AppState.NOT_INSTALLED -> Button(onClick = onInstall) { Text(stringResource(R.string.install)) }
                row.state == AppState.UPDATE_AVAILABLE -> Button(onClick = onInstall) { Text(stringResource(R.string.update)) }
                progress is InstallProgress.Failed -> OutlinedButton(onClick = onInstall) { Text(stringResource(R.string.retry)) }
                launch != null && !row.entry.isSelf -> FilledTonalButton(onClick = { context.startSafely(launch) }) { Text(stringResource(R.string.open)) }
            }
        }
    }
}

@Composable
private fun AppIcon(context: Context, installedPackage: String?, name: String) {
    val icon = remember(installedPackage) {
        installedPackage?.let {
            try {
                context.packageManager.getApplicationIcon(it).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }
    if (icon != null) {
        Image(icon, contentDescription = null, modifier = Modifier.size(48.dp))
    } else {
        Box(
            Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.take(1), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

private const val ICON_PX = 144

private fun describe(context: Context, row: AppRow, progress: InstallProgress?): String {
    val latest = row.entry.asset.label ?: "?"
    val size = Formatter.formatShortFileSize(context, row.entry.asset.size)
    return when (progress) {
        is InstallProgress.Downloading -> context.getString(R.string.downloading, progress.percent)
        InstallProgress.Installing -> context.getString(R.string.installing)
        InstallProgress.WaitingForYou -> context.getString(R.string.waiting_for_you)
        is InstallProgress.Failed -> progress.message
        null -> when (row.state) {
            AppState.NOT_INSTALLED -> context.getString(R.string.state_not_installed, latest, size)
            AppState.UPDATE_AVAILABLE -> context.getString(R.string.state_update, row.installedVersion, latest, size)
            AppState.UP_TO_DATE -> context.getString(R.string.state_up_to_date, row.installedVersion)
            AppState.NEWER_INSTALLED -> context.getString(R.string.state_newer, row.installedVersion, latest)
            AppState.UNKNOWN_VERSION -> context.getString(R.string.state_unknown, row.installedVersion, latest)
        }
    }
}

/** Something the device has to allow before updates can run without the user. */
private data class SetupNeed(val title: Int, val text: Int, val button: Int, val intent: Intent)

// Not on Play; One UI stops background work of optimised apps, and the exemption is how to ask.
@SuppressLint("BatteryLife")
private fun setupNeeds(context: Context, status: CheckStatus): List<SetupNeed> {
    val packageUri = "package:${context.packageName}".toUri()
    val needs = mutableListOf<SetupNeed>()
    if (!context.packageManager.canRequestPackageInstalls()) {
        needs += SetupNeed(
            R.string.setup_install_title, R.string.setup_install_text, R.string.allow,
            Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri),
        )
    }
    if (!context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)) {
        needs += SetupNeed(
            R.string.setup_battery_title, R.string.setup_battery_text, R.string.allow,
            Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri),
        )
    }
    if (status.lastCheckMillis != 0L && System.currentTimeMillis() - status.lastCheckMillis > STALE_AFTER_MS) {
        needs += SetupNeed(
            R.string.setup_stale_title, R.string.setup_stale_text, R.string.app_settings,
            Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )
    }
    return needs
}

@Composable
private fun SetupCard(need: SetupNeed) {
    val context = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(stringResource(need.title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(need.text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            TextButton(onClick = { context.startSafely(need.intent) }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(need.button))
            }
        }
    }
}

@Composable
private fun AutoInstallSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.auto_install), style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.auto_install_text, CheckWorker.INTERVAL_HOURS.toInt(), CheckWorker.INTERVAL_HOURS),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun Context.startSafely(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
    }
}
