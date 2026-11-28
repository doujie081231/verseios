package com.verse.explorer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 启动器外壳：整屏底色 + 右上角一级导航 + 内容槽。
 * Android 端由 MainScreen 自己组合导航；iOS 端直接复用这个外壳保证视觉与交互一致。
 */
@Composable
fun LauncherShell(
    currentRoute: String,
    onNavigate: (Screen) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.fillMaxSize().background(VerseColors.PcBgPrimary)) {
        content()
        TopNavBar(
            items = mainNavItems,
            currentRoute = currentRoute,
            onSelect = onNavigate,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                )
                .padding(top = 6.dp, end = 10.dp)
        )
    }
}
