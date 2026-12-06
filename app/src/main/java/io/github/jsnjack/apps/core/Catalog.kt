package io.github.jsnjack.apps.core

import kotlinx.serialization.Serializable

/** An app known by its file on the apps release. */
@Serializable
data class KnownApp(val file: String, val packageName: String, val name: String)

/** The manager's own file on the apps release; it updates itself last. */
const val SELF_FILE = "apps-manager.apk"

/**
 * The apps published on the install page. A file missing here still shows
 * up from its name, and the manager learns its package when it installs it.
 */
val BUILT_IN_APPS: List<KnownApp> = listOf(
    KnownApp("desklink.apk", "com.desklink.client", "DeskLink"),
    KnownApp("streambox.apk", "io.github.jsnjack.streambox", "StreamBox"),
    KnownApp("wahoo-share.apk", "net.surfly.wahooshare", "Wahoo Share"),
    KnownApp("wallet.apk", "io.github.jsnjack.wallet", "Wallet"),
    KnownApp("weather-widget.apk", "net.surfly.weather.widget", "Weather Widget"),
    KnownApp("wristnav.apk", "io.github.jsnjack.wristnav", "Wristnav"),
    KnownApp(SELF_FILE, "io.github.jsnjack.apps", "App Manager"),
)

/** One APK on the release, with the app's package when it is known. */
data class AppEntry(val asset: ReleaseAsset, val packageName: String?, val name: String) {
    /** True for the manager's own APK. */
    val isSelf: Boolean get() = asset.name == SELF_FILE
}

/**
 * Matches each asset with its app: built-in apps first, then the ones learned
 * at install time ([learned], by file name). The manager itself comes last.
 */
fun entriesFor(assets: List<ReleaseAsset>, learned: Map<String, KnownApp>): List<AppEntry> {
    val builtIn = BUILT_IN_APPS.associateBy { it.file }
    return assets
        .map { asset ->
            val app = builtIn[asset.name] ?: learned[asset.name]
            AppEntry(asset, app?.packageName, app?.name ?: nameFromFile(asset.name))
        }
        .sortedWith(compareBy<AppEntry> { it.isSelf }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}

/** "weather-widget.apk" becomes "Weather Widget". */
fun nameFromFile(file: String): String =
    file.removeSuffix(".apk")
        .split('-', '_', '.')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercaseChar() } }
