package com.verse.explorer.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * 背景毛玻璃效果（跨平台入口）。
 *
 * 参数含义与各平台实现一致：在元素内容下方绘制启动器背景的预模糊结果，
 * 再以 [color] 着色。[enabled] 为 false 时直接返回原 Modifier。
 */
@Composable
expect fun Modifier.backgroundGlass(
    blur: Int,
    color: Color,
    enabled: Boolean = true,
): Modifier
