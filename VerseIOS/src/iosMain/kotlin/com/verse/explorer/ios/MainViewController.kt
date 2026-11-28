package com.verse.explorer.ios

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.verse.explorer.app.ui.resources.DownloadPageFrame
import com.verse.explorer.app.ui.resources.ResourceCenterScreen
import com.verse.explorer.app.ui.resources.VersionListItemUi
import com.verse.explorer.app.ui.resources.VersionsList
import com.verse.explorer.app.ui.resources.VersionsPageKind
import com.verse.explorer.shared.version.CategorizedVersions
import com.verse.explorer.shared.version.RemoteVersion
import com.verse.explorer.shared.version.VersionManifest
import com.verse.explorer.shared.version.VersionManifestRepository
import kotlinx.coroutines.CancellationException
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
    // 启动即预热版本清单：首次进入资源中心直接命中缓存，避免冷启动请求失败
    LaunchedEffect(Unit) {
        runCatching { VersionManifestRepository.fetch() }
    }
    LauncherShell(
        currentRoute = currentRoute,
        onNavigate = { currentRoute = it.route }
    ) {
        when (currentRoute) {
            Screen.Home.route -> HomePageContent(gridState = gridState)
            Screen.Resources.route -> IosResourceCenter()
            else -> {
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
}

/** 资源中心：左侧分类共享，右侧在数据层接入前展示对应分类的空态骨架 */
@Composable
private fun IosResourceCenter() {
    ResourceCenterScreen { index, entry ->
        if (index == 0) {
            IosDownloadPage()
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "${entry.label} · iOS 端暂未接入",
                    fontSize = 12.sp,
                    color = VerseColors.PcTextMuted
                )
            }
        }
    }
}

@Composable
private fun IosDownloadPage() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var manifest by remember { mutableStateOf<VersionManifest?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        try {
            manifest = VersionManifestRepository.fetch(forceRefresh = reloadKey > 0)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = "获取版本列表失败: ${e.message}"
        } finally {
            loading = false
        }
    }

    val categorized = remember(manifest) {
        manifest?.let { VersionManifestRepository.categorize(it) }
    }
    val items = remember(categorized, tab) { categorized.toItems(tab) }

    DownloadPageFrame(
        sourceLabel = "BMCLAPI 镜像",
        count = items.size,
        selectedTab = tab,
        onSelectTab = { tab = it },
        loading = loading
    ) {
        if (tab == 5) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Rust 版在 iOS 端暂不可用", fontSize = 12.sp, color = VerseColors.PcTextMuted)
            }
        } else {
            VersionsList(
                items = items,
                installedTab = tab == 4,
                loading = loading,
                error = error,
                sourceLabel = "BMCLAPI 镜像",
                onRetry = { reloadKey++ },
                onItemClick = {},
                onDelete = {},
                emptyText = if (tab == 4) "暂无已安装版本" else "暂无可下载版本"
            )
        }
    }
}

/** 分类结果按页签映射为共享列表行 */
private fun CategorizedVersions?.toItems(tab: Int): List<VersionListItemUi> {
    val categorized = this ?: return emptyList()
    return when (tab) {
        0 -> categorized.release.map { it.toUiItem(VersionsPageKind.RELEASE, "正式版") }
        1 -> categorized.snapshot.map { it.toUiItem(VersionsPageKind.SNAPSHOT, "快照") }
        2 -> categorized.special.map { it.toUiItem(VersionsPageKind.SPECIAL, "愚人节") }
        3 -> categorized.old.map {
            it.toUiItem(
                VersionsPageKind.OLD,
                if (it.type == "old_beta") "Old Beta" else "Old Alpha"
            )
        }
        else -> emptyList()
    }
}

private fun RemoteVersion.toUiItem(kind: VersionsPageKind, badge: String): VersionListItemUi =
    VersionListItemUi(
        id = id,
        displayName = id,
        kind = kind,
        badgeLabel = badge,
        meta = releaseTime.take(10),
        installed = false,
        rust = false
    )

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
