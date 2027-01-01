package com.verse.explorer.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.verse.explorer.app.data.ModTranslationMapper
import com.verse.explorer.app.ui.components.PcFilterSelect
import com.verse.explorer.app.ui.resources.ModListItemUi
import com.verse.explorer.app.ui.resources.ResourceSearchPage
import com.verse.explorer.app.ui.resources.resourceGameVersionOptions
import com.verse.explorer.app.viewmodel.ResourceViewModel
import com.verse.explorer.core.resource.ModrinthSearchHit
import kotlinx.coroutines.delay

/**
 * 数据包下载页：数据源同时接 Modrinth 与 CurseForge（projectType=datapack）。
 * 下载下来的是 zip 数据包，详情页安装时按版本隔离规则落进 `datapacks/`。
 */
@Composable
fun DatapacksScreen(navController: NavHostController) {
    ResourceCategoryScreen(
        projectType = "datapack",
        placeholder = "搜索数据包...",
        countLabel = "数据包",
        showSource = true,
        onOpenDetail = { hit ->
            navController.navigate("datapack_detail/${hit.projectId}?source=${hit.source.ifBlank { "modrinth" }}")
        }
    )
}

/**
 * 地图（世界）下载页：数据源只接 CurseForge（Modrinth 没有「世界」项目类型），
 * 下载下来的是 zip 存档包，详情页安装时解压成 `saves/<世界名>/level.dat`。
 */
@Composable
fun MapsScreen(navController: NavHostController) {
    ResourceCategoryScreen(
        projectType = "world",
        placeholder = "搜索地图...",
        countLabel = "地图",
        showSource = false,
        onOpenDetail = { hit ->
            navController.navigate("world_detail/${hit.projectId}?source=${hit.source.ifBlank { "curseforge" }}")
        }
    )
}

/**
 * 资源分类搜索页的安卓适配层：把 [ResourceViewModel] 的状态接到共享的
 * [ResourceSearchPage] 上，页面外观与状态机只保留共享层一份实现。
 *
 * 与安卓原版一致：输入停顿 500ms 自动搜索，回车/点放大镜立即搜索。
 */
@Composable
private fun ResourceCategoryScreen(
    projectType: String,
    placeholder: String,
    countLabel: String,
    showSource: Boolean,
    onOpenDetail: (ModrinthSearchHit) -> Unit
) {
    val context = LocalContext.current
    val viewModel = ResourceViewModel.shared(context.applicationContext as android.app.Application, projectType)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    LaunchedEffect(searchQuery) {
        delay(500)
        viewModel.search(searchQuery)
    }

    val selects = buildList {
        add(
            PcFilterSelect(uiState.selectedVersion, resourceGameVersionOptions.map { it to it }) {
                viewModel.setSelectedVersion(it)
            }
        )
        if (showSource) {
            add(
                PcFilterSelect(uiState.selectedSource, listOf("" to "全部", "modrinth" to "Modrinth", "curseforge" to "CurseForge")) {
                    viewModel.setSelectedSource(it)
                }
            )
        }
    }

    ResourceSearchPage(
        query = searchQuery,
        onQueryChange = { searchQuery = it },
        onSearch = { viewModel.search(searchQuery) },
        selects = selects,
        placeholder = placeholder,
        countText = "共 ${uiState.totalHits} 个$countLabel",
        totalHits = uiState.totalHits,
        currentPage = uiState.currentPage,
        loading = uiState.isLoading,
        error = uiState.error,
        items = results.map { it.toListItem() },
        onRetry = { viewModel.search(searchQuery) },
        onItemClick = { item -> results.firstOrNull { it.projectId == item.id }?.let(onOpenDetail) },
        onPrevPage = { viewModel.goToPage(uiState.currentPage - 1) },
        onNextPage = { viewModel.goToPage(uiState.currentPage + 1) },
        emptyText = "未找到$countLabel"
    )
}

/** 搜索命中 → 共享行模型：汉化名优先（与原版行组件一致），加载器/版本作徽章 */
private fun ModrinthSearchHit.toListItem(): ModListItemUi = ModListItemUi(
    id = projectId,
    title = ModTranslationMapper.translateBySlug(slug) ?: title,
    author = author,
    downloads = downloads,
    iconUrl = iconUrl,
    loaderLabel = loaders.firstOrNull()?.replaceFirstChar { it.uppercase() },
    versionLabel = gameVersions.firstOrNull()
)
