package com.stungeye.any.ui.app

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import com.stungeye.any.runtime.PageTheme

/** The colours `assets/any/any.css` uses, named as Material names their roles. */
fun pageThemeOf(colors: ColorScheme, dark: Boolean) =
    PageTheme(
        dark = dark,
        colours =
            mapOf(
                    "primary" to colors.primary,
                    "on-primary" to colors.onPrimary,
                    "secondary" to colors.secondary,
                    "secondary-container" to colors.secondaryContainer,
                    "on-secondary-container" to colors.onSecondaryContainer,
                    "surface" to colors.surface,
                    "on-surface" to colors.onSurface,
                    "on-surface-variant" to colors.onSurfaceVariant,
                    "surface-container" to colors.surfaceContainer,
                    "surface-container-high" to colors.surfaceContainerHigh,
                    "surface-container-highest" to colors.surfaceContainerHighest,
                    "outline" to colors.outline,
                    "outline-variant" to colors.outlineVariant,
                    "error" to colors.error,
                )
                .mapValues { it.value.toArgb() },
    )
