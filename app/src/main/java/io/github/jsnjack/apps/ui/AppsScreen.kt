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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.jsnjack.apps.R
import io.github.jsnjack.apps.core.ActivityEvent
import io.github.jsnjack.apps.core.AppState
import io.github.jsnjack.apps.core.Summary
import io.github.jsnjack.apps.core.summarize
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

/** From this width (Material's "expanded" windows) the summary and the list sit side by side. */
private val TWO_COLUMNS_FROM = 840.dp

/** Narrower windows have one column, at most this wide, so rows stay readable on a portrait tablet. */
private val ONE_COLUMN_MAX = 760.dp

private const val RECENT_WIDE = 8
private const val RECENT_NARROW = 4
private const val SEP = " · "
private val CARD_SHAPE = RoundedCornerShape(22.dp)

/**
 * The dashboard (docs/prototypes.html, look C): a ring of how many apps are
 * current, what App Manager did recently, and every app with its version and
 * action. Two columns on a tablet, one on a phone.
 */
@Composable
fun AppsScreen(updater: Updater, settings: Settings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows by updater.rows.collectAsStateWithLifecycle()
    val status by updater.status.collectAsStateWithLifecycle()
    val progress by updater.progress.collectAsStateWithLifecycle()
    val events by updater.events.collectAsStateWithLifecycle()
    var autoInstall by remember { mutableStateOf(settings.autoInstall) }
    // Bumped on every resume so the setup banners notice settings changed outside the app.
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
    val summary = summarize(rows.map { it.state })
    val onCheck = { scope.launch { updater.check() }; Unit }
    val onUpdateAll = { scope.launch { updater.installUpdates() }; Unit }
    val onInstall = { row: AppRow -> scope.launch { updater.install(row.entry) }; Unit }
    val actions = RowActions(onInstall, onUninstall = { updater.uninstall(it.entry) })
    val autoSwitch: @Composable () -> Unit = {
        AutoInstallSwitch(autoInstall) {
            autoInstall = it
            settings.autoInstall = it
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= TWO_COLUMNS_FROM
            val summaryWidth = (maxWidth * 0.36f).coerceIn(340.dp, 420.dp)
            Column(if (wide) Modifier.fillMaxSize() else Modifier.fillMaxHeight().widthIn(max = ONE_COLUMN_MAX)) {
                Header(status, summary.toUpdate, onCheck, onUpdateAll, Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp))
                if (wide) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        LazyColumn(Modifier.width(summaryWidth), contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(setup) { SetupBanner(it) }
                            item { SummaryPanel(summary, events, status, rows.size, RECENT_WIDE, ringSize = 120.dp) }
                            item { autoSwitch() }
                        }
                        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            appRows(rows, progress, actions)
                        }
                    }
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(setup) { SetupBanner(it) }
                        item { SummaryPanel(summary, emptyList(), status, rows.size, 0, ringSize = 92.dp) }
                        appRows(rows, progress, actions)
                        item { RecentPanel(events, status, rows.size, RECENT_NARROW) }
                        item { autoSwitch() }
                    }
                }
            }
        }
    }
}

/** What a row's buttons and menu do. */
private class RowActions(val onInstall: (AppRow) -> Unit, val onUninstall: (AppRow) -> Unit)

private fun LazyListScope.appRows(rows: List<AppRow>, progress: Map<String, InstallProgress>, actions: RowActions) {
    items(rows, key = { it.entry.asset.name }) { row ->
        AppRowCard(row, progress[row.entry.asset.name], onInstall = { actions.onInstall(row) }, onUninstall = { actions.onUninstall(row) })
    }
}

@Composable
private fun Header(status: CheckStatus, updates: Int, onCheck: () -> Unit, onUpdateAll: () -> Unit, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            val now = System.currentTimeMillis()
            val checked = when {
                status.checking -> stringResource(R.string.checking)
                status.lastCheckMillis == 0L -> stringResource(R.string.never_checked)
                now - status.lastCheckMillis < DateUtils.MINUTE_IN_MILLIS -> stringResource(R.string.checked_just_now)
                else -> stringResource(
                    R.string.checked_at,
                    DateUtils.getRelativeTimeSpanString(status.lastCheckMillis, now, DateUtils.MINUTE_IN_MILLIS),
                )
            }
            Text(checked, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            status.error?.let {
                Text(stringResource(R.string.check_failed, it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
        FilledTonalButton(onClick = onCheck, enabled = !status.checking) { Text(stringResource(R.string.check_now)) }
        if (updates > 0) {
            Spacer(Modifier.width(8.dp))
            Button(onClick = onUpdateAll) { Text(stringResource(R.string.update_all)) }
        }
    }
}

@Composable
private fun SummaryPanel(summary: Summary, events: List<ActivityEvent>, status: CheckStatus, apps: Int, recent: Int, ringSize: Dp) {
    Column(Modifier.fillMaxWidth().clip(CARD_SHAPE).background(MaterialTheme.colorScheme.surfaceContainer).padding(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(summary, ringSize)
            Spacer(Modifier.width(22.dp))
            Column {
                Text(
                    pluralStringResource(R.plurals.summary_current, summary.current, summary.current, summary.total),
                    fontSize = if (ringSize > 100.dp) 28.sp else 24.sp, fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(6.dp))
                Legend(colorResource(R.color.am_ok), pluralStringResource(R.plurals.legend_current, summary.current, summary.current))
                Legend(MaterialTheme.colorScheme.primary, pluralStringResource(R.plurals.legend_update, summary.toUpdate, summary.toUpdate))
                Legend(colorResource(R.color.am_missing), pluralStringResource(R.plurals.legend_missing, summary.notInstalled, summary.notInstalled))
            }
        }
        if (recent > 0) {
            Spacer(Modifier.height(22.dp))
            RecentList(events, status, apps, recent)
        }
    }
}

@Composable
private fun RecentPanel(events: List<ActivityEvent>, status: CheckStatus, apps: Int, limit: Int) {
    if (events.isEmpty() && status.lastCheckMillis == 0L) return
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(CARD_SHAPE).background(MaterialTheme.colorScheme.surfaceContainer).padding(22.dp)) {
        RecentList(events, status, apps, limit)
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The ring: current in green, updates in blue, missing in grey, starting at the top. */
@Composable
private fun Ring(summary: Summary, size: Dp) {
    val parts = listOf(
        colorResource(R.color.am_ok) to summary.current,
        MaterialTheme.colorScheme.primary to summary.toUpdate,
        colorResource(R.color.am_missing) to summary.notInstalled,
    ).filter { it.second > 0 }
    val track = MaterialTheme.colorScheme.outline
    Canvas(Modifier.size(size)) {
        val stroke = this.size.minDimension * 0.12f
        val inset = stroke / 2
        val arcSize = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke)
        val topLeft = Offset(inset, inset)
        if (summary.total == 0) {
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            return@Canvas
        }
        val gap = if (parts.size > 1) 4f else 0f
        var start = -90f
        for ((color, count) in parts) {
            val sweep = 360f * count / summary.total
            drawArc(color, start + gap / 2, sweep - gap, false, topLeft, arcSize, style = Stroke(stroke))
            start += sweep
        }
    }
}

/** What App Manager did, newest first, with the latest check among the events. */
@Composable
private fun RecentList(events: List<ActivityEvent>, status: CheckStatus, apps: Int, limit: Int) {
    val context = LocalContext.current
    val checked = status.lastCheckMillis.takeIf { it > 0 }
    // The latest check is one line kept up to date rather than an entry per check.
    val items: List<Pair<Long, ActivityEvent?>> = (events.map { it.atMillis to it } + listOfNotNull(checked?.let { it to null }))
        .sortedByDescending { it.first }
        .take(limit)
    if (items.isEmpty()) return
    Text(stringResource(R.string.recent), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(10.dp))
    val line = MaterialTheme.colorScheme.outline
    Column(
        Modifier.drawBehind {
            val x = 16.dp.toPx()
            drawLine(line, Offset(x, 16.dp.toPx()), Offset(x, size.height - 16.dp.toPx()), strokeWidth = 2.dp.toPx())
        },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for ((at, event) in items) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (event != null) {
                    AppIcon(event.file, null, event.name, 32.dp)
                } else {
                    AppIcon("apps-manager.apk", null, stringResource(R.string.app_name), 32.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        if (event != null) eventText(context, event) else pluralStringResource(R.plurals.feed_checked, apps, apps),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    val time = feedTime(context, at)
                    Text(
                        if (event?.background == true) stringResource(R.string.feed_background, time) else time,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun eventText(context: Context, event: ActivityEvent): String {
    val version = event.version.orEmpty()
    return when (event.kind) {
        ActivityEvent.Kind.FOUND -> context.getString(R.string.feed_found, event.name, version)
        ActivityEvent.Kind.INSTALLED -> context.getString(R.string.feed_installed, event.name, version)
        ActivityEvent.Kind.UPDATED -> context.getString(R.string.feed_updated, event.name, version)
        ActivityEvent.Kind.FAILED -> context.getString(R.string.feed_failed, event.name) + (event.detail?.let { ": $it" } ?: "")
        ActivityEvent.Kind.UNINSTALLED -> context.getString(R.string.feed_uninstalled, event.name)
        ActivityEvent.Kind.UNINSTALL_FAILED -> context.getString(R.string.feed_uninstall_failed, event.name) + (event.detail?.let { ": $it" } ?: "")
    }
}

private fun feedTime(context: Context, at: Long): String {
    val time = DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_TIME)
    return when {
        DateUtils.isToday(at) -> context.getString(R.string.feed_today, time)
        DateUtils.isToday(at + DateUtils.DAY_IN_MILLIS) -> context.getString(R.string.feed_yesterday, time)
        else -> DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME)
    }
}

@Composable
private fun AppRowCard(row: AppRow, progress: InstallProgress?, onInstall: () -> Unit, onUninstall: () -> Unit) {
    val context = LocalContext.current
    val packageName = row.entry.packageName
    val busy = progress != null && progress !is InstallProgress.Failed
    val dot = when {
        busy || row.state == AppState.UPDATE_AVAILABLE -> MaterialTheme.colorScheme.primary
        row.state == AppState.NOT_INSTALLED -> colorResource(R.color.am_missing)
        else -> colorResource(R.color.am_ok)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            row.entry.asset.name, packageName.takeIf { row.installedVersion != null }, row.entry.name, 48.dp,
            downloadPercent = (progress as? InstallProgress.Downloading)?.percent,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
                Spacer(Modifier.width(8.dp))
                Text(row.entry.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                versionLine(context, row, progress, MaterialTheme.colorScheme.primary),
                fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                color = if (progress is InstallProgress.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        val launch = packageName?.let { context.packageManager.getLaunchIntentForPackage(it) }
        when {
            busy -> Unit
            progress is InstallProgress.Failed -> OutlinedButton(onClick = onInstall) { Text(stringResource(R.string.retry)) }
            row.state == AppState.UPDATE_AVAILABLE -> Button(onClick = onInstall) { Text(stringResource(R.string.update)) }
            row.state == AppState.NOT_INSTALLED -> FilledTonalButton(onClick = onInstall) { Text(stringResource(R.string.install)) }
            launch != null && !row.entry.isSelf -> FilledTonalButton(onClick = { context.startSafely(launch) }) { Text(stringResource(R.string.open)) }
        }
        // App Manager's own row has no menu: uninstalling it is for Android's settings.
        if (!busy && row.installedVersion != null && packageName != null && !row.entry.isSelf) {
            RowMenu(row.entry.name, onUninstall)
        }
    }
}

/** The ⋮ menu at the end of an installed app's row. */
@Composable
private fun RowMenu(name: String, onUninstall: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.more_actions, name))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.uninstall)) },
                onClick = {
                    open = false
                    onUninstall()
                },
            )
        }
    }
}

/** "0.55.0 → 0.59.8 · 3.7 MB · 2 days ago", with the new version in [brand]. */
private fun versionLine(context: Context, row: AppRow, progress: InstallProgress?, brand: Color) = buildAnnotatedString {
    val asset = row.entry.asset
    val latest = asset.label ?: "?"
    val size = Formatter.formatShortFileSize(context, asset.size)
    val age = asset.uploadedAtMillis?.let {
        DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString().replaceFirstChar(Char::lowercaseChar)
    }
    fun brandText(text: String) = withStyle(SpanStyle(color = brand, fontWeight = FontWeight.Bold)) { append(text) }
    when (progress) {
        is InstallProgress.Downloading -> { brandText(latest); append(SEP + context.getString(R.string.line_downloading, progress.percent)) }
        InstallProgress.Installing -> { brandText(latest); append(SEP + context.getString(R.string.line_installing)) }
        InstallProgress.WaitingForYou -> { brandText(latest); append(SEP + context.getString(R.string.line_waiting)) }
        is InstallProgress.Failed -> append(progress.message)
        null -> when (row.state) {
            AppState.UPDATE_AVAILABLE -> { append("${row.installedVersion} "); brandText("→ $latest"); append(SEP + size); age?.let { append(SEP + it) } }
            AppState.NOT_INSTALLED -> append(listOf(latest, size, context.getString(R.string.line_not_installed)).joinToString(SEP))
            AppState.UP_TO_DATE -> append(listOfNotNull(row.installedVersion, context.getString(R.string.line_current), age).joinToString(SEP))
            AppState.NEWER_INSTALLED -> append("${row.installedVersion}$SEP" + context.getString(R.string.line_newer, latest))
            AppState.UNKNOWN_VERSION -> append("${row.installedVersion}$SEP" + context.getString(R.string.line_release, latest))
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

/** A slim banner for one setup step, tinted with the brand colour. */
@Composable
private fun SetupBanner(need: SetupNeed) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(need.title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(need.text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = { context.startSafely(need.intent) }) { Text(stringResource(need.button), fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun AutoInstallSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
