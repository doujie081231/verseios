package com.verse.explorer.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.verse.explorer.uikit.VerseAppearanceProvider


val LightColorScheme = lightColorScheme(
    primary = Color(0xFF533AFD),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E4FF),
    onPrimaryContainer = Color(0xFF1A0050),
    secondary = Color(0xFF565E71),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDAE2F9),
    onSecondaryContainer = Color(0xFF131C2B),
    tertiary = Color(0xFF715573),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCD7FC),
    onTertiaryContainer = Color(0xFF29132E),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF061B31),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF061B31),
    surfaceVariant = Color(0xFFF1F3F8),
    onSurfaceVariant = Color(0xFF4A4A64),
    outline = Color(0xFFE5EDF5),
    outlineVariant = Color(0xFFE5EDF5),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    inverseSurface = Color(0xFF061B31),
    inverseOnSurface = Color(0xFFF8F9FC),
    inversePrimary = Color(0xFFB9B9F9),
    surfaceTint = Color(0xFF533AFD),
)

val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFB9B9F9),
    onPrimary = Color(0xFF1A0050),
    primaryContainer = Color(0xFF2E2B8C),
    onPrimaryContainer = Color(0xFFE8E4FF),
    secondary = Color(0xFFBEC6DC),
    onSecondary = Color(0xFF283041),
    secondaryContainer = Color(0xFF3E4759),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFFDEBBDD),
    onTertiary = Color(0xFF3F2843),
    tertiaryContainer = Color(0xFF573E5B),
    onTertiaryContainer = Color(0xFFFCD7FC),
    background = Color(0xFF0D0E14),
    onBackground = Color(0xFFF8F9FC),
    surface = Color(0xFF1E1F2A),
    onSurface = Color(0xFFF8F9FC),
    surfaceVariant = Color(0xFF252635),
    onSurfaceVariant = Color(0xFFB8BCC8),
    outline = Color(0xFF2A2D3A),
    outlineVariant = Color(0xFF2A2D3A),
    error = Color(0xFFEF5350),
    onError = Color.White,
    errorContainer = Color(0xFF3C1111),
    onErrorContainer = Color(0xFFEF5350),
    inverseSurface = Color(0xFFF8F9FC),
    inverseOnSurface = Color(0xFF061B31),
    inversePrimary = Color(0xFF533AFD),
    surfaceTint = Color(0xFFB9B9F9),
)

/**
 * 主题明暗三态解析：深色 / 浅色 / 跟随系统（key 包裹保证切换设置时强制重组）。
 * 黑白主题（深色/浅色两项）保留各自固有的明暗倾向：
 * 三态强制深/浅时覆盖该倾向，跟随系统时按倾向取值（与历史行为一致）；
 * 彩色主题按三态在自身 light/dark 色板间切换（跟随系统即 isSystemInDarkTheme()）。
 */
@Composable
fun isVerseInDarkTheme(): Boolean {
    val mode = VerseAppearanceProvider.current.darkMode
    val selection = colorThemeTypeFrom(VerseAppearanceProvider.current.colorTheme)
    return key(mode to selection) {
        when (mode) {
            DarkMode.ENABLE.name -> true
            DarkMode.DISABLE.name -> false
            else -> when (selection) {
                ColorThemeType.DARK -> true
                ColorThemeType.LIGHT -> false
                else -> isSystemInDarkTheme()
            }
        }
    }
}

@Composable
fun VerseExplorerTheme(
    content: @Composable () -> Unit
) {
    val darkTheme = isVerseInDarkTheme()
    val selection = colorThemeTypeFrom(VerseAppearanceProvider.current.colorTheme)
    val customSeed = Color(VerseAppearanceProvider.current.themeCustomColor)
    val customStyle = paletteStyleFrom(VerseAppearanceProvider.current.paletteStyle)

    // 动态取色按需计算：非动态主题直接取回退色板，不触发系统取色
    val dynamicScheme = rememberDynamicColorScheme(
        dark = darkTheme,
        enabled = selection == ColorThemeType.DYNAMIC
    )

    // 按选择组装配色方案：黑白两项沿用原有配色，命名色板/动态/自定义按深浅取对应方案
    val colorScheme = remember(darkTheme, selection, customSeed, customStyle, dynamicScheme) {
        when (selection) {
            ColorThemeType.DARK, ColorThemeType.LIGHT -> if (darkTheme) DarkColorScheme else LightColorScheme
            ColorThemeType.DYNAMIC -> dynamicScheme
            ColorThemeType.CUSTOM -> customColorScheme(customSeed, customStyle, darkTheme)
            else -> paletteColorScheme(selection, darkTheme)
        }
    }

    // 彩色主题的强调色/次色/三色取自配色方案的 primary/secondary/tertiary；
    // 自定义取色额外把背景与组件容器色切换到配色方案的表面色阶梯
    // （背景=scheme.background，组件取 surfaceContainer 阶梯，深浅随当前深浅模式自动适配）
    val isMonochrome = selection == ColorThemeType.DARK || selection == ColorThemeType.LIGHT
    VerseColors.isDark = darkTheme
    if (isMonochrome) {
        VerseColors.applySchemeAccents(primary = null, secondary = null, tertiary = null)
        VerseColors.clearSchemeSurfaces()
    } else {
        VerseColors.applySchemeAccents(
            primary = colorScheme.primary,
            secondary = colorScheme.secondary,
            tertiary = colorScheme.tertiary
        )
        if (selection == ColorThemeType.CUSTOM) {
            VerseColors.applySchemeSurfaces(
                bgPrimary = colorScheme.background,
                bgSecondary = colorScheme.surfaceContainerLowest,
                bgTertiary = colorScheme.surfaceContainerLow,
                bgCard = colorScheme.surfaceContainerLow,
                bgHover = colorScheme.surfaceContainer,
                bgActive = colorScheme.surfaceContainerHigh,
                glassBg = colorScheme.surfaceContainerLow.copy(alpha = 0.85f),
                glassCardBg = colorScheme.surfaceContainerLow.copy(alpha = 0.70f)
            )
        } else {
            VerseColors.clearSchemeSurfaces()
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VerseTypography,
        content = content
    )
}
