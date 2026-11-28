package com.verse.explorer.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/**
 * 动态取色（系统壁纸取色）的跨平台入口。
 *
 * Android 端走系统动态取色（Android 12+），其余平台回落到第一套命名色板，
 * 保证两端在没有系统取色能力时观感一致。[enabled] 为 false 时直接返回回退色板，
 * 不做无谓计算。
 */
@Composable
expect fun rememberDynamicColorScheme(dark: Boolean, enabled: Boolean): ColorScheme
