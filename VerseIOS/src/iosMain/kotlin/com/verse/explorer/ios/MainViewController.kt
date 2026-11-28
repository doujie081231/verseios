package com.verse.explorer.ios

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.ui.theme.VerseExplorerTheme
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController {
    VerseExplorerTheme { VerseIOSRoot() }
}

@Composable
private fun VerseIOSRoot() {
    Box(
        modifier = Modifier.fillMaxSize().background(VerseColors.PcBgPrimary),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RoseLoader(color = VerseColors.PcAccent)
            Spacer(Modifier.height(16.dp))
            Text("Verse iOS", color = VerseColors.PcTextPrimary)
            Text("共享 UI 管线已接通", color = VerseColors.PcTextSecondary)
        }
    }
}
