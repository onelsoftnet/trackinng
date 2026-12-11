package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

private val DarkColorScheme = darkColorScheme(
  primary = ElectricBlue500,
  onPrimary = PureWhite,
  primaryContainer = Navy700,
  onPrimaryContainer = ElectricBlue100,
  secondary = ElectricBlue400,
  onSecondary = Navy950,
  secondaryContainer = Navy800,
  onSecondaryContainer = Slate100,
  tertiary = SafetyEmerald,
  onTertiary = Navy950,
  tertiaryContainer = SafetyEmeraldDarkContainer,
  onTertiaryContainer = SafetyEmeraldContainer,
  error = SosCrimson,
  onError = PureWhite,
  errorContainer = SosCrimsonDarkContainer,
  onErrorContainer = SosCrimsonContainer,
  background = Navy950,
  onBackground = Slate50,
  surface = Navy900,
  onSurface = Slate50,
  surfaceVariant = Navy800,
  onSurfaceVariant = Slate400,
  outline = Navy600,
  outlineVariant = Navy800,
)

private val LightColorScheme = lightColorScheme(
  primary = ElectricBlue600,
  onPrimary = PureWhite,
  primaryContainer = ElectricBlue100,
  onPrimaryContainer = Navy900,
  secondary = Navy700,
  onSecondary = PureWhite,
  secondaryContainer = Slate100,
  onSecondaryContainer = Navy900,
  tertiary = SafetyEmerald,
  onTertiary = PureWhite,
  tertiaryContainer = SafetyEmeraldContainer,
  onTertiaryContainer = Navy900,
  error = SosCrimsonDark,
  onError = PureWhite,
  errorContainer = SosCrimsonContainer,
  onErrorContainer = SosCrimsonDarkContainer,
  background = Slate50,
  onBackground = Slate900,
  surface = PureWhite,
  onSurface = Slate900,
  surfaceVariant = Slate100,
  onSurfaceVariant = Slate500,
  outline = Slate200,
  outlineVariant = Slate100,
)

val KinCircleShapes = Shapes(
  extraSmall = RoundedCornerShape(10.dp),
  small = RoundedCornerShape(14.dp),
  medium = RoundedCornerShape(20.dp),
  large = RoundedCornerShape(26.dp),
  extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun KinCircleTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  content: @Composable () -> Unit,
) {
  val darkTheme = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
  }
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = KinCircleTypography,
    shapes = KinCircleShapes,
    content = content,
  )
}
