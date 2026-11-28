package com.verse.explorer.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * iOS 无系统壁纸取色能力：固定回落第一套命名色板，与 Android 12 以下的兜底一致。
 */
@Composable
actual fun rememberDynamicColorScheme(dark: Boolean, enabled: Boolean): ColorScheme =
    remember(dark, enabled) { paletteColorScheme(ColorThemeType.EMBERMIRE, dark) }
