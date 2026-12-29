package id.vern.zetagram.core.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import id.vern.zetagram.core.common.AccountLocalSettings
import id.vern.zetagram.core.ui.AccentPreset
import id.vern.zetagram.core.ui.IncognitoKeyboard
import id.vern.zetagram.core.ui.LocalAnimationsEnabled
import id.vern.zetagram.core.ui.components.LocalMediaAnimationEnabled

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceContainerHighDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    inverseSurface = InverseSurfaceDark,
    inverseOnSurface = InverseOnSurfaceDark,
    inversePrimary = InversePrimaryDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceContainerHighLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    inverseSurface = InverseSurfaceLight,
    inverseOnSurface = InverseOnSurfaceLight,
    inversePrimary = InversePrimaryLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
)

private val MonogramShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Material 3 Expressive theme. Surfaces stay opaque.
 * Motion uses [MotionScheme.expressive] from the installed Material3 artifact.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MonogramTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    accentPreset: AccentPreset = AccentPreset.Monogram,
    fontWeightDelta: Int = 0,
    fontWidth: Int = 100,
    fontRoundness: Int = 0,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val targetScheme = remember(darkTheme, dynamicColor, accentPreset) {
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColorScheme.withAccent(accentPreset, dark = true)
            else -> LightColorScheme.withAccent(accentPreset, dark = false)
        }
    }
    // Animations setting: off snaps every Material 3 motion spec through
    // the motion scheme and publishes LocalAnimationsEnabled so custom
    // screen/panel transitions drop to no animation as well. The media
    // loop local is published here too, so every render path (active
    // dialog, expanded home, sheets) parks looping media when off;
    // narrower providers may still hold loops for covered screens.
    val animations by AccountLocalSettings.state.collectAsState()
    val motionScheme = remember(animations.animations) {
        if (animations.animations) {
            MotionScheme.expressive()
        } else {
            object : MotionScheme {
                override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
            }
        }
    }
    val typography = remember(fontWeightDelta, fontWidth, fontRoundness) {
        expressiveTypography(fontWeightDelta, fontWidth, fontRoundness)
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !darkTheme
            insets.isAppearanceLightNavigationBars = !darkTheme
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
        }
    }

    MaterialTheme(
        colorScheme = targetScheme,
        typography = typography,
        shapes = MonogramShapes,
        motionScheme = motionScheme,
    ) {
        IncognitoKeyboard {
            CompositionLocalProvider(
                LocalAnimationsEnabled provides animations.animations,
                LocalMediaAnimationEnabled provides animations.animations,
            ) {
                content()
            }
        }
    }
}
