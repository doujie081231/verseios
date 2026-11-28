package com.verse.explorer.app.ui

import androidx.compose.runtime.Composable

/**
 * iOS 上系统返回手势由导航容器负责，页面内暂不拦截返回事件。
 */
@Composable
actual fun VerseBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
