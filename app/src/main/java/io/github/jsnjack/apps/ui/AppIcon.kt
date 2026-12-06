package io.github.jsnjack.apps.ui

import android.content.pm.PackageManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import io.github.jsnjack.apps.R

/** The install page apps' icons, rendered into the APK by `make icons`, by release file name. */
private val BUNDLED_ICONS = mapOf(
    "desklink.apk" to R.drawable.app_icon_desklink,
    "streambox.apk" to R.drawable.app_icon_streambox,
    "wahoo-share.apk" to R.drawable.app_icon_wahoo_share,
    "wallet.apk" to R.drawable.app_icon_wallet,
    "weather-widget.apk" to R.drawable.app_icon_weather_widget,
    "wristnav.apk" to R.drawable.app_icon_wristnav,
    "apps-manager.apk" to R.drawable.app_icon_apps_manager,
)

private val ICON_SHAPE = RoundedCornerShape(percent = 24)
private const val ICON_PX = 144

/**
 * An app's icon: the bundled one for apps on the install page, otherwise the
 * installed app's own, otherwise its first letter. With [downloadPercent], a
 * ring around it shows the download.
 */
@Composable
fun AppIcon(file: String, installedPackage: String?, name: String, size: Dp, downloadPercent: Int? = null) {
    val context = LocalContext.current
    val bundled = BUNDLED_ICONS[file]
    val installed = remember(installedPackage, bundled) {
        if (bundled != null || installedPackage == null) {
            null
        } else {
            try {
                context.packageManager.getApplicationIcon(installedPackage).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }
    val ring = downloadPercent != null
    Box(Modifier.size(if (ring) size + 10.dp else size), contentAlignment = Alignment.Center) {
        val iconModifier = Modifier.size(size).clip(ICON_SHAPE)
        when {
            bundled != null -> Image(painterResource(bundled), contentDescription = null, modifier = iconModifier)
            installed != null -> Image(installed, contentDescription = null, modifier = iconModifier)
            else -> Box(iconModifier.background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Text(name.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.45f).sp)
            }
        }
        if (downloadPercent != null) {
            Box(Modifier.size(size).clip(ICON_SHAPE).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Text("$downloadPercent%", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }
            val brand = MaterialTheme.colorScheme.primary
            Canvas(Modifier.size(size + 10.dp)) {
                val stroke = 3.dp.toPx()
                drawArc(Color.White.copy(alpha = 0.15f), 0f, 360f, false, style = Stroke(stroke))
                drawArc(brand, -90f, 360f * downloadPercent / 100f, false, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
    }
}
