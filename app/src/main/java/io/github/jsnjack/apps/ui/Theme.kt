package io.github.jsnjack.apps.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import io.github.jsnjack.apps.R

/** The brand blue and the dashboard's surfaces (docs/prototypes.html, look C), light or dark with the system. */
@Composable
fun AppsTheme(content: @Composable () -> Unit) {
    val bg = colorResource(R.color.am_bg)
    val surface = colorResource(R.color.am_surface)
    val surface2 = colorResource(R.color.am_surface2)
    val line = colorResource(R.color.am_line)
    val fg = colorResource(R.color.am_fg)
    val muted = colorResource(R.color.am_muted)
    val brand = colorResource(R.color.am_brand)
    val ok = colorResource(R.color.am_ok)
    val base = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = brand, onPrimary = Color.White,
        background = bg, onBackground = fg,
        surface = bg, onSurface = fg, onSurfaceVariant = muted,
        surfaceContainer = surface, surfaceContainerHigh = surface2, surfaceVariant = surface2,
        secondaryContainer = surface2, onSecondaryContainer = fg,
        outline = line, outlineVariant = line,
        tertiary = ok,
    )
    MaterialTheme(colorScheme = colors, content = content)
}
