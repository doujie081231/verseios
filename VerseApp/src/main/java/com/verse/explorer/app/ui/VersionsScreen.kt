package com.verse.explorer.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.verse.explorer.app.horizon.HorizonDatagenVersion
import com.verse.explorer.app.horizon.HorizonLauncher
import com.verse.explorer.app.horizon.HorizonPrep
import com.verse.explorer.app.ui.host.VerseHorizonPage
import com.verse.explorer.app.ui.resources.DownloadPageFrame
import com.verse.explorer.app.ui.resources.VersionListItemUi
import com.verse.explorer.app.ui.resources.VersionsList
import com.verse.explorer.app.ui.resources.VersionsPageKind
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.viewmodel.VersionsViewModel
import com.verse.explorer.core.version.MinecraftVersion
import com.verse.explorer.core.version.VersionType
import java.net.URLEncoder

/** 「Rust 版」页签（Horizon 安卓移植）在 tabs 里的下标 */
private const val HORIZON_TAB = 5

@Composable
fun VersionsScreen(
    navController: NavHostController
) {
    val context = LocalContext.current
    val settingsRepo = com.verse.explorer.core.data.SettingsRepository
    val downloadSource = remember { settingsRepo.getDownloadSource() }
    val sourceLabel = com.verse.explorer.app.download.DownloadSourceManager.Source.entries
        .find { it.id == downloadSource }?.label ?: "BMCLAPI 镜像"

    val viewModel = VersionsViewModel.shared(context.applicationContext as android.app.Application)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val releaseVersions by viewModel.releaseVersions.collectAsStateWithLifecycle()
    val snapshotVersions by viewModel.snapshotVersions.collectAsStateWithLifecycle()
    val specialVersions by viewModel.specialVersions.collectAsStateWithLifecycle()
    val oldVersions by viewModel.oldVersions.collectAsStateWithLifecycle()
    val localVersions by viewModel.localVersions.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    // 「已安装」页签里的 Rust 版条目：准备流程在别的 Activity 跑完，回到前台必须重算
    var horizonInstalled by remember { mutableStateOf(HorizonPrep.isInstalled(context)) }
    val horizonLifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(horizonLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                horizonInstalled = HorizonPrep.isInstalled(context)
            }
        }
        horizonLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { horizonLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var showDeleteConfirm by remember { mutableStateOf<String?>(null) }

    val displayVersions = when (selectedTab) {
        0 -> releaseVersions
        1 -> snapshotVersions
        2 -> specialVersions
        3 -> oldVersions
        // 内部 datagen 版本不对外展示（它是生成派生数据的一次性 Java 辅助）
        4 -> buildList {
            addAll(localVersions.filterNot { it.id == HorizonDatagenVersion.VERSION_ID })
            if (horizonInstalled) add(HorizonLauncher.syntheticVersion())
        }
        else -> emptyList()
    }

    val installedTab = selectedTab == 4
    val items = remember(displayVersions, installedTab) {
        displayVersions.map { it.toListItemUi(installed = installedTab) }
    }

    DownloadPageFrame(
        sourceLabel = sourceLabel,
        count = displayVersions.size,
        selectedTab = selectedTab,
        onSelectTab = { selectedTab = it },
        loading = uiState.isLoading
    ) {
        if (selectedTab == HORIZON_TAB) {
            VerseHorizonPage(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            )
        } else {
            VersionsList(
                items = items,
                installedTab = installedTab,
                loading = uiState.isLoading,
                error = uiState.error,
                sourceLabel = sourceLabel,
                onRetry = {
                    viewModel.clearError()
                    viewModel.fetchRemoteVersions(forceRefresh = true)
                },
                onItemClick = { item ->
                    val version = displayVersions.firstOrNull { it.id == item.id }
                    when {
                        item.rust -> navController.navigate(Screen.Resources.route)
                        installedTab -> navController.navigate("version_settings/${item.id}")
                        version != null -> navController.navigate(
                            "version_detail/${version.id}" +
                                "?type=${version.type.name.lowercase()}" +
                                "&url=${URLEncoder.encode(version.url, "UTF-8")}"
                        )
                    }
                },
                onDelete = { showDeleteConfirm = it.id }
            )
        }
    }

    if (showDeleteConfirm != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = null },
            containerColor = VerseColors.PcBgCard,
            titleContentColor = VerseColors.PcTextPrimary,
            textContentColor = VerseColors.PcTextSecondary,
            shape = RoundedCornerShape(12.dp),
            title = { Text("删除版本", fontWeight = FontWeight.Bold) },
            text = { Text("确定要删除 Minecraft ${showDeleteConfirm} 吗？此操作不可撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteVersion(showDeleteConfirm!!)
                        showDeleteConfirm = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = VerseColors.PcRed)
                ) {
                    Text("删除", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = null }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            }
        )
    }
}

/** 核心版本模型 -> 版本列表行的共享展示模型 */
private fun MinecraftVersion.toListItemUi(installed: Boolean): VersionListItemUi {
    val rust = HorizonLauncher.isHorizonVersion(id)
    val kind = when (type) {
        VersionType.SPECIAL -> VersionsPageKind.SPECIAL
        VersionType.SNAPSHOT -> VersionsPageKind.SNAPSHOT
        VersionType.OLD_ALPHA, VersionType.OLD_BETA -> VersionsPageKind.OLD
        else -> VersionsPageKind.RELEASE
    }
    val badgeLabel = when (type) {
        VersionType.SPECIAL -> "愚人节"
        VersionType.SNAPSHOT -> "快照"
        VersionType.OLD_ALPHA -> "Old Alpha"
        VersionType.OLD_BETA -> "Old Beta"
        else -> "正式版"
    }
    return VersionListItemUi(
        id = id,
        // Rust 版内部 id 是 horizon-rust-26.3，列表里显示成 26.3
        displayName = if (rust) "26.3" else id,
        kind = kind,
        badgeLabel = if (rust) "Rust" else badgeLabel,
        meta = if (rust) "已安装 · 原生引擎" else if (releaseTime.isNotEmpty()) releaseTime.take(10) else "",
        installed = installed,
        rust = rust
    )
}
