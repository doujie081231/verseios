package com.verse.explorer.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import com.verse.explorer.app.ui.resources.ResourceCenterScreen

/**
 * 资源中心：左侧分类与视觉由共享层 [ResourceCenterScreen] 提供，
 * Android 端在内容槽中复用既有的资源页面。
 */
@Composable
fun ResourcesScreen(navController: NavHostController) {
    ResourceCenterScreen { index, _ ->
        when (index) {
            0 -> VersionCatalogRoute(navController)
            1 -> ModpacksScreen(navController)
            2 -> ModsScreen(navController)
            3 -> ResourcePacksScreen(navController)
            4 -> ShadersScreen(navController)
        }
    }
}
