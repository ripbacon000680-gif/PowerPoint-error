package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
  primary = CoralPrimary,
  onPrimary = Color(0xFF1A0905),
  primaryContainer = CoralContainerDark,
  onPrimaryContainer = Color(0xFFFFDAD2),
  secondary = TealSecondary,
  onSecondary = Color(0xFF04201D),
  secondaryContainer = TealContainerDark,
  onSecondaryContainer = Color(0xFFCCFBF1),
  tertiary = AmberTertiary,
  onTertiary = Color(0xFF1F1400),
  tertiaryContainer = AmberContainerDark,
  onTertiaryContainer = Color(0xFFFDE68A),
  background = ObsidianBg,
  onBackground = IvoryText,
  surface = CarbonSurface,
  onSurface = SilverText,
  surfaceVariant = ElevatedSlate,
  onSurfaceVariant = MutedSlateText,
  outline = SlateOutline,
  error = CriticalRed,
  onError = Color.White,
  errorContainer = CriticalContainerDark,
  onErrorContainer = OnCriticalContainerDark,
)

private val LightColorScheme = lightColorScheme(
  primary = CoralPrimaryDark,
  onPrimary = Color.White,
  primaryContainer = CoralContainerLight,
  onPrimaryContainer = Color(0xFF410E00),
  secondary = TealSecondaryDark,
  onSecondary = Color.White,
  secondaryContainer = TealContainerLight,
  onSecondaryContainer = Color(0xFF042F2E),
  tertiary = AmberTertiary,
  onTertiary = Color.White,
  background = DaylightBg,
  onBackground = DaylightText,
  surface = DaylightSurface,
  onSurface = DaylightText,
  surfaceVariant = DaylightSurfaceVariant,
  onSurfaceVariant = DaylightMutedText,
  outline = DaylightOutline,
  error = CriticalRedDark,
  onError = Color.White,
  errorContainer = CriticalContainerLight,
  onErrorContainer = OnCriticalContainerLight,
)

val AppShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SlideGuardTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  MaterialTheme(
    colorScheme = colorScheme,
    typography = AppTypography,
    shapes = AppShapes,
    content = content,
  )
}
