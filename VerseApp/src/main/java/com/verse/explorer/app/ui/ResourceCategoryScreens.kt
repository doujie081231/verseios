package com.verse.explorer.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.verse.explorer.app.data.ModTranslationMapper
import com.verse.explorer.app.ui.components.PcFilterSelect
import com.verse.explorer.app.ui.resources.ModListItemUi
import com.verse.explorer.app.ui.resources.ResourceSearchPage
import com.verse.explorer.app.ui.resources.modGameVersionOptions
import com.verse.explorer.app.ui.resources.modLoaderOptions
import com.verse.explorer.app.ui.resources.modSourceOptions
import com.verse.explorer.app.ui.resources.resourceGameVersionOptions
import com.verse.explorer.app.ui.resources.resourceResolutionOptions
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.viewmodel.ResourceUiState
import com.verse.explorer.app.viewmodel.ResourceViewModel
import com.verse.explorer.core.resource.ModrinthSearchHit
import kotlinx.coroutines.delay

/**
 * 资源中心各分类的安卓适配层。
 *
 * 页面外观、状态机、空态/错误态、分页全部来自共享 [ResourceSearchPage]，
 * 这里只做三件事：把 [ResourceViewModel] 的状态喂进去、把筛选项按分类配好、
 * 把「装到哪/点开谁」这类平台跳转接上。原版各页的外观差异（页码还是「已加载 N」、
 * 有无方形动作按钮、空态与加载文案）通过共享页的可选参数表达。
 */

/** 模组：加载器/游戏版本/来源三筛选 + 收藏过滤（原版能力，收编后仍由收藏仓库驱动） */
@Composable
fun ModsScreen(navController: NavHostController) {
    val context = LocalContext.current
    val viewModel = ResourceViewModel.shared(context.applicationContext as android.app.Application, "mod")
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var favOnly by remember { mutableStateOf(false) }
    val favHits = remember(favOnly) {
        com.verse.explorer.core.data.FavoritesRepository.list(context).map { f ->
            ModrinthSearchHit(
                projectId = f.id,
                title = f.title,
                description = f.description,
                downloads = f.downloads,
                iconUrl = f.iconUrl,
                source = f.source,
                loaders = f.loaders,
                gameVersions = f.gameVersions,
                author = f.source
            )
        }
    }

    // 「自动」筛选用当前实例的 MC 版本 + 已装加载器
    LaunchedEffect(Unit) {
        val versionId = settingsLastVersion()
        if (versionId.isNullOrBlank()) return@LaunchedEffect
        val filter = com.verse.explorer.app.game.ModFilterResolver.forVersion(
            context.applicationContext, versionId
        )
        viewModel.setAutoFilter(filter.mcVersion, filter.loaders)
    }

    val display = if (favOnly) favHits else results
    ResourceCategoryList(
        viewModel = viewModel,
        uiState = uiState,
        searchQuery = searchQuery,
        onQueryChange = { searchQuery = it },
        selects = listOf(
            PcFilterSelect(uiState.selectedLoader, modLoaderOptions.map { it to it }) { viewModel.setSelectedLoader(it) },
            PcFilterSelect(uiState.selectedVersion, modGameVersionOptions.map { it to it }) { viewModel.setSelectedVersion(it) },
            PcFilterSelect(uiState.selectedSource, modSourceOptions) { viewModel.setSelectedSource(it) }
        ),
        placeholder = "搜索模组...",
        countLabel = "模组",
        countText = if (favOnly) "我的收藏 (${favHits.size})" else null,
        hits = display,
        emptyText = if (favOnly) "暂无收藏模组，去详情页点击" else "未找到模组",
        emptyIcon = if (favOnly) Icons.Filled.Favorite else Icons.Outlined.SearchOff,
        showPagination = !favOnly,
        headerTrailing = { FavoriteChip(favOnly) { favOnly = !favOnly } },
        onOpenDetail = { hit -> navController.navigate("mod_detail/${hit.projectId}?source=${hit.source}") }
    )
}

/** 整合包：加载器/游戏版本/来源三筛选 + 右侧搜索按钮 */
@Composable
fun ModpacksScreen(navController: NavHostController) {
    val viewModel = ResourceViewModel.shared(LocalContext.current.applicationContext as android.app.Application, "modpack")
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val loaders = listOf("全部", "Fabric", "Forge", "NeoForge", "Quilt", "Vanilla")
    val versions = listOf("全部", "1.21", "1.20", "1.19", "1.18", "1.17", "1.16")
    var searchQuery by remember { mutableStateOf("") }

    ResourceCategoryList(
        viewModel = viewModel,
        uiState = uiState,
        searchQuery = searchQuery,
        onQueryChange = { searchQuery = it },
        selects = listOf(
            PcFilterSelect(uiState.selectedLoader, loaders.map { it to it }) { viewModel.setSelectedLoader(it) },
            PcFilterSelect(uiState.selectedVersion, versions.map { it to it }) { viewModel.setSelectedVersion(it) },
            PcFilterSelect(uiState.selectedSource, modSourceOptions) { viewModel.setSelectedSource(it) }
        ),
        placeholder = "搜索整合包...",
        countLabel = "整合包",
        hits = results,
        emptyText = "没有找到整合包",
        emptyIcon = Icons.Outlined.Inventory2,
        trailingText = "已加载 ${results.size}",
        actionIcon = Icons.Outlined.Search,
        onOpenDetail = { hit -> navController.navigate("modpack_detail/${hit.projectId}?source=${hit.source}") }
    )
}

/** 材质包：游戏版本/分辨率/来源三筛选 + 右侧搜索按钮 + 「1/N」页码 */
@Composable
fun ResourcePacksScreen(navController: NavHostController) {
    val viewModel = ResourceViewModel.shared(LocalContext.current.applicationContext as android.app.Application, "resourcepack")
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    // 分辨率筛选与安卓原版一致：只影响下拉显示，不参与查询参数
    var selectedResolution by remember { mutableStateOf("全部") }
    val totalPages = if (uiState.totalHits > 0) (uiState.totalHits + 14) / 15 else 1

    ResourceCategoryList(
        viewModel = viewModel,
        uiState = uiState,
        searchQuery = searchQuery,
        onQueryChange = { searchQuery = it },
        selects = listOf(
            PcFilterSelect(uiState.selectedVersion, resourceGameVersionOptions.map { it to it }) { viewModel.setSelectedVersion(it) },
            PcFilterSelect(selectedResolution, resourceResolutionOptions.map { it to it }) { selectedResolution = it },
            PcFilterSelect(uiState.selectedSource, modSourceOptions) { viewModel.setSelectedSource(it) }
        ),
        placeholder = "搜索材质包...",
        countLabel = "材质包",
        hits = results,
        // 原版材质包页没有空态块，只有列表与分页
        emptyText = null,
        loadingText = "加载材质包中...",
        trailingText = "${uiState.currentPage + 1}/$totalPages",
        actionIcon = Icons.Outlined.Search,
        onOpenDetail = { hit -> navController.navigate("resourcepack_detail/${hit.projectId}?source=${hit.source}") }
    )
}

/** 光影：来源筛选 + 输入停顿 500ms 自动搜索 + 右侧打开目录图标（原版即无响应） */
@Composable
fun ShadersScreen(navController: NavHostController) {
    val viewModel = ResourceViewModel.shared(LocalContext.current.applicationContext as android.app.Application, "shader")
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(searchQuery) {
        delay(500)
        viewModel.search(searchQuery)
    }

    ResourceCategoryList(
        viewModel = viewModel,
        uiState = uiState,
        searchQuery = searchQuery,
        onQueryChange = { searchQuery = it },
        selects = listOf(
            PcFilterSelect(uiState.selectedSource, modSourceOptions) { viewModel.setSelectedSource(it) }
        ),
        placeholder = "搜索光影包...",
        countLabel = "光影包",
        hits = results,
        emptyText = null,
        loadingText = "正在加载光影包...",
        trailingText = "已加载 ${results.size} 个",
        actionIcon = Icons.Outlined.FolderOpen,
        onOpenDetail = { hit -> navController.navigate("shader_detail/${hit.projectId}?source=${hit.source}") }
    )
}

/**
 * 数据包：Modrinth + CurseForge 双源（projectType=datapack），
 * 下载的是 zip 数据包，详情页安装时按版本隔离规则落进 `datapacks/`。
 */
@Composable
fun DatapacksScreen(navController: NavHostController) {
    val viewModel = ResourceViewModel.shared(LocalContext.current.applicationContext as android.app.Application, "datapack")
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(searchQuery) {
        delay(500)
        viewModel.search(searchQuery)
    }

    ResourceCategoryList(
        viewModel = viewModel,
        uiState = uiState,
        searchQuery = searchQuery,
        onQueryChange = { searchQuery = it },
        selects = listOf(
            PcFilterSelect(uiState.selectedVersion, resourceGameVersionOptions.map { it to it }) { viewModel.setSelectedVersion(it) },
            PcFilterSelect(uiState.selectedSource, modSourceOptions) { viewModel.setSelectedSource(it) }
        ),
        placeholder = "搜索数据包...",
        countLabel = "数据包",
        hits = results,
        emptyText = "未找到数据包",
        onOpenDetail = { hit ->
            navController.navigate("datapack_detail/${hit.projectId}?source=${hit.source.ifBlank { "modrinth" }}")
        }
    )
}

/**
 * 地图（世界）：只接 CurseForge（Modrinth 没有「世界」项目类型），
 * 下载的是 zip 存档包，详情页安装时解压成 `saves/<世界名>/level.dat`。
 */
@Composable
fun MapsScreen(navController: NavHostController) {
    val viewModel = ResourceViewModel.shared(LocalContext.current.applicationContext as android.app.Application, "world")
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(searchQuery) {
        delay(500)
        viewModel.search(searchQuery)
    }

    ResourceCategoryList(
        viewModel = viewModel,
        uiState = uiState,
        searchQuery = searchQuery,
        onQueryChange = { searchQuery = it },
        selects = listOf(
            PcFilterSelect(uiState.selectedVersion, resourceGameVersionOptions.map { it to it }) { viewModel.setSelectedVersion(it) }
        ),
        placeholder = "搜索地图...",
        countLabel = "地图",
        hits = results,
        emptyText = "未找到地图",
        onOpenDetail = { hit ->
            navController.navigate("world_detail/${hit.projectId}?source=${hit.source.ifBlank { "curseforge" }}")
        }
    )
}

/**
 * 分类列表的公共接线：把 ViewModel 状态与命中列表喂给共享搜索页，
 * 命中行点击时回传原始 [ModrinthSearchHit]（导航需要 source）。
 */
@Composable
private fun ResourceCategoryList(
    viewModel: ResourceViewModel,
    uiState: ResourceUiState,
    searchQuery: String,
    onQueryChange: (String) -> Unit,
    selects: List<PcFilterSelect>,
    placeholder: String,
    countLabel: String,
    hits: List<ModrinthSearchHit>,
    onOpenDetail: (ModrinthSearchHit) -> Unit,
    countText: String? = null,
    emptyText: String? = "未找到$countLabel",
    emptyIcon: ImageVector = Icons.Outlined.SearchOff,
    loadingText: String? = null,
    trailingText: String? = null,
    headerTrailing: (@Composable () -> Unit)? = null,
    actionIcon: ImageVector? = null,
    showPagination: Boolean = true
) {
    val byId = remember(hits) { hits.associateBy { it.projectId } }
    ResourceSearchPage(
        query = searchQuery,
        onQueryChange = onQueryChange,
        onSearch = { viewModel.search(searchQuery) },
        selects = selects,
        placeholder = placeholder,
        countText = countText ?: "共 ${uiState.totalHits} 个$countLabel",
        totalHits = uiState.totalHits,
        currentPage = uiState.currentPage,
        loading = uiState.isLoading,
        error = uiState.error,
        items = hits.map { it.toListItem() },
        onRetry = { viewModel.search(searchQuery) },
        onItemClick = { item -> byId[item.id]?.let(onOpenDetail) },
        onPrevPage = { viewModel.goToPage(uiState.currentPage - 1) },
        onNextPage = { viewModel.goToPage(uiState.currentPage + 1) },
        emptyText = emptyText,
        emptyIcon = emptyIcon,
        loadingText = loadingText,
        trailingText = trailingText,
        headerTrailing = headerTrailing,
        actionIcon = actionIcon,
        onAction = { viewModel.search(searchQuery) },
        showPagination = showPagination
    )
}

/** 模组页的收藏开关：原版位于计数行右侧，选中态用强调色反相 */
@Composable
private fun FavoriteChip(active: Boolean, onToggle: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (active) VerseColors.PcOrange.copy(alpha = 0.16f) else VerseColors.PcBgCard,
        border = if (active) BorderStroke(1.dp, VerseColors.PcOrange.copy(alpha = 0.35f)) else null,
        modifier = Modifier.clickable { onToggle() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            Icon(
                Icons.Filled.Favorite,
                null,
                Modifier.size(11.dp),
                if (active) VerseColors.PcOrange else VerseColors.PcTextMuted
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (active) "查看全部" else "收藏",
                fontSize = 10.sp,
                color = if (active) VerseColors.PcOrange else VerseColors.PcTextMuted
            )
        }
    }
}

/** 搜索命中 → 共享行模型：汉化名作标题、原版名作副标题，加载器/版本作徽章 */
private fun ModrinthSearchHit.toListItem(): ModListItemUi {
    val zh = ModTranslationMapper.translateBySlug(slug)
    return ModListItemUi(
        id = projectId,
        title = zh ?: title,
        originalTitle = if (zh != null) title else "",
        author = author,
        downloads = downloads,
        iconUrl = iconUrl,
        loaderLabel = loaders.firstOrNull()?.replaceFirstChar { it.uppercase() },
        versionLabel = gameVersions.firstOrNull()
    )
}
