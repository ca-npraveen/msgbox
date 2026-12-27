package com.inboxsorter.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

private val darkColors = darkColorScheme(
  primary = Color(0xFF92C6FF),
  onPrimary = Color(0xFF002C5B),
  primaryContainer = Color(0xFF163F70),
  onPrimaryContainer = Color(0xFFD8EBFF),
  secondary = Color(0xFF92C6FF),
  tertiaryContainer = Color(0xFF163F70),
  onTertiaryContainer = Color(0xFFD8EBFF),
  surfaceContainerHighest = Color(0xFF2E3641),
  outline = Color(0xFF7C879A),
  secondaryContainer = Color(0xFF163F70),
  onSecondaryContainer = Color(0xFFD8EBFF),
  background = Color(0xFF111418),
  onBackground = Color(0xFFEDEDF3),
  surface = Color(0xFF111418),
  onSurface = Color(0xFFEDEDF3),
  surfaceContainer = Color(0xFF1E232B),
  surfaceContainerHigh = Color(0xFF242A33),
  outlineVariant = Color(0xFF333B47),
  onSurfaceVariant = Color(0xFFC7C6D1),
)

private val lightColors = lightColorScheme(
  primary = Color(0xFF005ACF),
  onPrimary = Color.White,
  primaryContainer = Color(0xFFD9EBFF),
  onPrimaryContainer = Color(0xFF003677),
  secondary = Color(0xFF005ACF),
  tertiaryContainer = Color(0xFFD9EBFF),
  onTertiaryContainer = Color(0xFF003677),
  surfaceContainerHighest = Color(0xFFE6EBF3),
  outline = Color(0xFF76839A),
  secondaryContainer = Color(0xFFD9EBFF),
  onSecondaryContainer = Color(0xFF003677),
  background = Color.White,
  onBackground = Color(0xFF101D38),
  surface = Color(0xFFFFFFFF),
  onSurface = Color(0xFF101D38),
  surfaceContainer = Color(0xFFF1F4F9),
  surfaceContainerHigh = Color(0xFFF6F8FC),
  onSurfaceVariant = Color(0xFF455570),
  outlineVariant = Color(0xFFE2E7EF),
)

internal val ColorScheme.isDark get() = background.luminance() < .5f

private val inboxShapes = Shapes(small = CircleShape)

@Composable
fun InboxSorterTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = if (darkTheme) darkColors else lightColors,
    typography = Typography,
    shapes = inboxShapes,
    content = content,
  )
}
