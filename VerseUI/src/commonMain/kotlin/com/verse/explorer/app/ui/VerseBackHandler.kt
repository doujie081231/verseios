package com.verse.explorer.app.ui

import androidx.compose.runtime.Composable

/**
 * 系统返回事件（返回键/返回手势）的跨平台入口。
 */
@Composable
expect fun VerseBackHandler(enabled: Boolean = true, onBack: () -> Unit)
