package com.verse.explorer.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import com.verse.explorer.app.ui.resources.ResourceCenterScreen
import com.verse.explorer.app.ui.resources.androidResourceEntries

/**
 * 资源中心：左侧 7 类分类（版本/整合包/模组/资源包/数据包/地图/光影）与视觉由共享层
 * [ResourceCenterScreen] 提供，Android 端在内容槽中复用既有资源页面。
 *
 * 分类顺序与安卓原版左栏一致，[androidResourceEntries] 是共享层里的唯一来源；
 * iOS 端在数据层接入数据包/地图后再切换到同一份列表。
 */
@Composable
fun ResourcesScreen(navController: NavHostController) {
    ResourceCenterScreen(entries = androidResourceEntries) { index, _ ->
        when (index) {
            0 -> VersionCatalogRoute(navController)
            1 -> ModpacksScreen(navController)
            2 -> ModsScreen(navController)
            3 -> ResourcePacksScreen(navController)
            4 -> DatapacksScreen(navController)
            5 -> MapsScreen(navController)
            6 -> ShadersScreen(navController)
        }
    }
}
