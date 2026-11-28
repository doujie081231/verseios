package com.verse.explorer.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeUIViewController
import com.verse.explorer.app.ui.LauncherShell
import com.verse.explorer.app.ui.Screen
import com.verse.explorer.app.ui.home.HomePageContent
import com.verse.explorer.app.ui.home.VerseKeyValueStore
import com.verse.explorer.app.ui.home.VerseStorageProvider
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.ui.theme.VerseExplorerTheme
import com.verse.explorer.cardgrid.state.rememberCardGridState
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    // 主页布局持久化：iOS 使用 NSUserDefaults，键名与 Android 语义一致
    VerseStorageProvider.store = UserDefaultsKeyValueStore()
    return ComposeUIViewController {
        VerseExplorerTheme { VerseIOSRoot() }
    }
}

@Composable
private fun VerseIOSRoot() {
    var currentRoute by remember { mutableStateOf(Screen.Home.route) }
    val gridState = rememberCardGridState()
    LauncherShell(
        currentRoute = currentRoute,
        onNavigate = { currentRoute = it.route }
    ) {
        if (currentRoute == Screen.Home.route) {
            HomePageContent(gridState = gridState)
        } else {
            // 其余一级页签尚未迁移：先给出明确空态，避免点进来一片空白
            val label = com.verse.explorer.app.ui.mainNavItems
                .firstOrNull { it.screen?.route == currentRoute }?.label ?: ""
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "「$label」模块正在迁移到 iOS",
                    fontSize = 14.sp,
                    color = VerseColors.PcTextSecondary
                )
            }
        }
    }
}

/** NSUserDefaults 键值存储：统一加前缀，避免与系统其它键冲突 */
private class UserDefaultsKeyValueStore : VerseKeyValueStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    private fun keyOf(key: String) = "verse.$key"

    override fun getString(key: String): String? = defaults.stringForKey(keyOf(key))

    override fun putString(key: String, value: String) {
        defaults.setObject(value, forKey = keyOf(key))
    }

    override fun remove(key: String) {
        defaults.removeObjectForKey(keyOf(key))
    }
}
