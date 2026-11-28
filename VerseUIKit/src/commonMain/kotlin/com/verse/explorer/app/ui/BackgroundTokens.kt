package com.verse.explorer.app.ui

import androidx.compose.ui.graphics.Color
import com.verse.explorer.uikit.VerseAppearanceProvider

/**
 * 背景影响下的容器色：背景内容有效且不透明度低于 100 时，按背景不透明度给容器色叠加透明，
 * 让背景透出；其余情况保持原色。
 */
fun influencedByBackgroundColor(
    color: Color,
    influencedAlpha: Float = VerseAppearanceProvider.current.backgroundOpacity / 100f,
    enabled: Boolean = true
): Color {
    if (!enabled) return color
    return if (VerseAppearanceProvider.current.backgroundValid &&
        VerseAppearanceProvider.current.backgroundOpacity < 100
    ) {
        color.copy(alpha = influencedAlpha)
    } else {
        color
    }
}
