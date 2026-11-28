package com.verse.explorer.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * iOS 侧暂未接入原生毛玻璃材质：当前返回原 Modifier，容器色保持令牌定义的不透明度，
 * 视觉以设计令牌为准（后续用 UIVisualEffectView 或 Compose 自绘补齐）。
 */
@Composable
actual fun Modifier.backgroundGlass(
    blur: Int,
    color: Color,
    enabled: Boolean,
): Modifier = this
