package com.inboxsorter.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val darkColors = darkColorScheme(
  primary = Color(0xFF7B8CDE),
  onPrimary = Color(0xFF10152F),
  secondaryContainer = Color(0xFF283365),
  onSecondaryContainer = Color(0xFFDDE2FF),
  background = Color(0xFF08080A),
  onBackground = Color(0xFFEDEDF3),
  surface = Color(0xFF08080A),
  onSurface = Color(0xFFEDEDF3),
  surfaceContainer = Color(0xFF171821),
  onSurfaceVariant = Color(0xFFC7C6D1),
)

private val lightColors = lightColorScheme(
  primary = Color(0xFF4859AE),
  onPrimary = Color.White,
  secondaryContainer = Color(0xFFDDE2FF),
  onSecondaryContainer = Color(0xFF202B5F),
  background = Color(0xFFFAF9FE),
  onBackground = Color(0xFF1B1B24),
  surface = Color(0xFFFAF9FE),
  onSurface = Color(0xFF1B1B24),
  surfaceContainer = Color(0xFFEEEEF7),
  onSurfaceVariant = Color(0xFF494956),
)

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
