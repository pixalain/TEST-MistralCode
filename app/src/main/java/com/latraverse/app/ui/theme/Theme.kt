package com.latraverse.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Palette issue du visuel officiel « La Traverse Cléon »
val TraverseEmerald = Color(0xFF126E65)   // vert émeraude profond
val TraverseMint = Color(0xFF73B5AA)      // vert doux
val TraverseNavy = Color(0xFF2A2746)      // bleu nuit
val TraverseDeepTeal = Color(0xFF204352)  // sarcelle foncée
val TraverseBlack = Color(0xFF000000)
val TraverseWhite = Color(0xFFFFFFFF)
val TraverseGrey = Color(0xFF515151)

// Alias rétro-compatible utilisé pour les accents (cœur, trophée, vainqueur)
val TraverseAccent = TraverseMint
val TraverseDarkSurface = Color(0xFF232134)

private val DarkColors = darkColorScheme(
    primary = TraverseMint,
    onPrimary = TraverseBlack,
    primaryContainer = Color(0xFF1B4740),
    onPrimaryContainer = TraverseMint,
    secondary = TraverseMint,
    onSecondary = TraverseBlack,
    background = TraverseNavy,
    onBackground = TraverseWhite,
    surface = TraverseDarkSurface,
    onSurface = TraverseWhite,
    surfaceVariant = Color(0xFF33304E),
    onSurfaceVariant = Color(0xFFC9CFCC),
    outline = Color(0xFF6B687F)
)

private val LightColors = lightColorScheme(
    primary = TraverseEmerald,
    onPrimary = TraverseWhite,
    primaryContainer = TraverseMint,
    onPrimaryContainer = TraverseBlack,
    secondary = TraverseEmerald,
    onSecondary = TraverseWhite,
    background = TraverseWhite,
    onBackground = TraverseBlack,
    surface = TraverseWhite,
    onSurface = TraverseBlack,
    surfaceVariant = Color(0xFFE8F2EF),
    onSurfaceVariant = Color(0xFF4F5A56),
    outline = Color(0xFFB9C4C0)
)

@Composable
fun LaTraverseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = LaTraverseTypography,
        content = content
    )
}
