package com.verse.explorer.app.ui.host

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.IconTextButton
import com.verse.explorer.app.ui.components.MarqueeText
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcCard
import com.verse.explorer.app.ui.components.PcDropdownRow
import com.verse.explorer.app.ui.components.PcSwitchRow
import com.verse.explorer.app.ui.components.PcTextInputRow
import com.verse.explorer.app.ui.components.pcTextFieldColors
import com.verse.explorer.app.ui.home.HomeVersionIcon
import com.verse.explorer.app.ui.home.HomeVersionKind
import com.verse.explorer.app.ui.home.HomeVersionUi
import com.verse.explorer.app.ui.theme.VerseColors

/** 管理台内置子页键：概览 / 配置由共享层实现 */
private const val MANAGE_OVERVIEW = "overview"
private const val MANAGE_CONFIG = "config"

/** 快捷操作文件夹：标签 → 版本目录下的子目录名（与 Android 逐字一致） */
private val QUICK_FOLDERS = listOf(
    "版本文件夹" to "",
    "存档文件夹" to "saves",
    "资源包文件夹" to "resourcepacks",
    "光影包文件夹" to "shaderpacks",
    "模组文件夹" to "mods",
    "屏幕截图文件夹" to "screenshots",
    "日志文件夹" to "logs",
    "崩溃报告文件夹" to "crash-reports"
)

/**
 * 版本设置：
 * - [versionId] 为空：为每个已安装版本单独指定渲染器（跟随全局 / 各渲染器实现），iOS 现有形态。
 * - [versionId] 非空：单版本管理台（版本概览 + 版本配置），其余子页由平台通过
 *   [subPages] / [subPageContent] 注入，[onSubPageClick] 返回 true 表示平台已接管（如跳转外部页）。
 */
@Composable
fun VerseVersionSettingsPage(
    installedVersions: List<String>,
    onLaunch: (String) -> Unit,
    onBack: () -> Unit,
    versionId: String = "",
    subPages: List<VerseVersionSubPage> = emptyList(),
    subPageContent: (@Composable (String) -> Unit)? = null,
    onSubPageClick: ((String) -> Boolean)? = null,
    onHome: (() -> Unit)? = null,
    /** 独立设置保存后回调（壳可用它同步依赖该设置的其它页面数据，如版本隔离） */
    onSettingsChanged: (() -> Unit)? = null,
    refreshKey: Int = 0
) {
    if (versionId.isBlank()) {
        VersionRendererList(
            installedVersions = installedVersions,
            onLaunch = onLaunch,
            onBack = onBack
        )
    } else {
        VersionManageConsole(
            versionId = versionId,
            onBack = onBack,
            onHome = onHome,
            subPages = subPages,
            subPageContent = subPageContent,
            onSubPageClick = onSubPageClick,
            onSettingsChanged = onSettingsChanged,
            refreshKey = refreshKey
        )
    }
}

/** 渲染器列表（原有行为，逐版本指定渲染器） */
@Composable
private fun VersionRendererList(
    installedVersions: List<String>,
    onLaunch: (String) -> Unit,
    onBack: () -> Unit
) {
    val service = VerseEngineSettingsProvider.service
    val options = remember {
        listOf("" to "跟随全局设置") + (service?.rendererOptions() ?: emptyList())
    }
    var versionRenderers by remember {
        mutableStateOf(
            installedVersions.associateWith { id ->
                runCatching { service?.versionRenderer(id) }.getOrNull() ?: ""
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "版本设置",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = VerseColors.PcTextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "为不同版本指定渲染器；新版游戏建议自动，1.16 及更早建议 gl4es",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            }
            PcButton(
                text = "返回",
                onClick = onBack,
                variant = PcButtonVariant.OUTLINE
            )
        }
        Spacer(Modifier.height(16.dp))

        if (installedVersions.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = VerseColors.PcBgCard
            ) {
                Text(
                    "还没有已安装版本，请先到「资源 → 下载」安装一个版本",
                    fontSize = 12.sp,
                    color = VerseColors.PcTextMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(installedVersions, key = { it }) { id ->                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = VerseColors.PcBgCard
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                id,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VerseColors.PcTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(10.dp))
                            PcDropdownRow(
                                "渲染器",
                                versionRenderers[id] ?: "",
                                options
                            ) { selected ->
                                versionRenderers = versionRenderers + (id to selected)
                                service?.setVersionRenderer(id, selected)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PcButton(
                                    text = "启动",
                                    onClick = { onLaunch(id) },
                                    variant = PcButtonVariant.PRIMARY
                                )
                                PcButton(
                                    text = "跟随全局",
                                    onClick = {
                                        versionRenderers = versionRenderers + (id to "")
                                        service?.setVersionRenderer(id, "")
                                    },
                                    variant = PcButtonVariant.OUTLINE
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 单版本管理台：左子页导航 + 右侧内容（概览 / 配置共享实现，其余子页由平台注入） */
@Composable
private fun VersionManageConsole(
    versionId: String,
    onBack: () -> Unit,
    onHome: (() -> Unit)?,
    subPages: List<VerseVersionSubPage>,
    subPageContent: (@Composable (String) -> Unit)?,
    onSubPageClick: ((String) -> Boolean)?,
    onSettingsChanged: (() -> Unit)?,
    refreshKey: Int
) {
    val service = VerseVersionSettingsProvider.service
    var page by remember(versionId) { mutableStateOf(MANAGE_OVERVIEW) }
    var settings by remember(versionId) {
        mutableStateOf(service?.versionSettings(versionId) ?: VerseVersionSettingsUi())
    }
    var overview by remember(versionId, refreshKey) {
        mutableStateOf(service?.overview(versionId) ?: VerseVersionOverviewUi(displayName = versionId))
    }
    var message by remember { mutableStateOf<String?>(null) }
    var showDescription by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var renameText by remember(versionId) { mutableStateOf(versionId) }

    val pageLabel = when (page) {
        MANAGE_OVERVIEW -> "版本概览"
        MANAGE_CONFIG -> "版本配置"
        else -> subPages.firstOrNull { it.key == page }?.label.orEmpty()
    }

    fun update(transform: (VerseVersionSettingsUi) -> VerseVersionSettingsUi) {
        val next = transform(settings)
        settings = next
        service?.saveVersionSettings(versionId, next)
        onSettingsChanged?.invoke()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "管理版本 - $pageLabel",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = VerseColors.PcTextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    versionId,
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onHome != null) {
                IconButton(onClick = onHome, modifier = Modifier.padding(end = 4.dp)) {
                    Icon(
                        Icons.Filled.Home,
                        contentDescription = "主页",
                        tint = VerseColors.PcTextSecondary
                    )
                }
            }
            PcButton(
                text = "返回",
                onClick = onBack,
                variant = PcButtonVariant.OUTLINE
            )
        }
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(104.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ManageRailItem("版本概览", page == MANAGE_OVERVIEW) { page = MANAGE_OVERVIEW }
                ManageRailItem("版本配置", page == MANAGE_CONFIG) { page = MANAGE_CONFIG }
                subPages.forEach { sub ->
                    ManageRailItem(sub.label, page == sub.key) {
                        val consumed = onSubPageClick?.invoke(sub.key) == true
                        if (!consumed) page = sub.key
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (page) {
                    MANAGE_OVERVIEW -> VersionOverviewSection(
                        versionId = versionId,
                        overview = overview,
                        refreshKey = refreshKey,
                        onEditIcon = { service?.setVersionIcon(versionId) },
                        onEditDescription = { showDescription = true },
                        onRename = {
                            renameText = versionId
                            showRename = true
                        },
                        onExport = { service?.exportVersion(versionId) },
                        onDelete = { showDelete = true },
                        onOpenFolder = { sub -> service?.openVersionFolder(versionId, sub) },
                        onOpenWithOtherApp = { service?.openVersionWithOtherApp(versionId) }
                    )

                    MANAGE_CONFIG -> VersionConfigSection(
                        versionId = versionId,
                        settings = settings,
                        onUpdate = ::update,
                        onSpecialize = {
                            settings = service?.specialize(versionId) ?: settings
                            onSettingsChanged?.invoke()
                        },
                        onGlobalize = {
                            service?.globalize(versionId)
                            settings = service?.versionSettings(versionId) ?: settings.copy(usesGlobal = true)
                            onSettingsChanged?.invoke()
                        }
                    )

                    else -> if (subPageContent != null) {
                        subPageContent(page)
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "该子页由平台提供",
                                fontSize = 12.sp,
                                color = VerseColors.PcTextMuted
                            )
                        }
                    }
                }
            }
        }

        message?.let {
            Text(
                text = it,
                fontSize = 11.sp,
                color = VerseColors.PcRed,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }

    // 编辑描述：版本摘要与自定义信息，仅展示用，不受独立设置开关影响
    if (showDescription) {
        var summaryText by remember(overview.summary) { mutableStateOf(overview.summary) }
        var infoText by remember(overview.customInfo) { mutableStateOf(overview.customInfo) }
        AlertDialog(
            onDismissRequest = { showDescription = false },
            title = { Text("编辑描述", color = VerseColors.PcTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = summaryText,
                        onValueChange = { summaryText = it.take(120) },
                        label = { Text("版本摘要") },
                        placeholder = { Text("一句话描述，显示在版本列表", fontSize = 12.sp) },
                        shape = RoundedCornerShape(8.dp),
                        colors = pcTextFieldColors()
                    )
                    OutlinedTextField(
                        value = infoText,
                        onValueChange = { infoText = it.take(500) },
                        label = { Text("自定义信息") },
                        placeholder = { Text("版本备注", fontSize = 12.sp) },
                        shape = RoundedCornerShape(8.dp),
                        colors = pcTextFieldColors()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    service?.saveSummary(versionId, summaryText)
                    service?.saveCustomInfo(versionId, infoText)
                    overview = service?.overview(versionId) ?: overview
                    showDescription = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showDescription = false }) { Text("取消") }
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }

    // 重命名版本：目录、版本 json 文件名与 json 内 id 字段、当前选中记录、元数据一并迁移
    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("重命名版本", color = VerseColors.PcTextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { v -> renameText = v.filter { c -> !c.isWhitespace() }.take(64) },
                    label = { Text("新名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = pcTextFieldColors()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val newId = renameText.trim()
                    showRename = false
                    val svc = service
                    if (svc == null || newId.isEmpty() || newId == versionId) {
                        message = "重命名失败：名称不可用"
                    } else {
                        svc.rename(versionId, newId) { ok, error ->
                            if (ok) onBack() else message = error ?: "重命名失败：名称不可用"
                        }
                    }
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("取消") }
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("删除版本", color = VerseColors.PcTextPrimary) },
            text = { Text("确定要删除 Minecraft $versionId 吗？此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    val svc = service
                    if (svc == null) {
                        message = "删除失败"
                    } else {
                        svc.deleteVersion(versionId) { ok, error ->
                            if (ok) onBack() else message = error ?: "删除失败"
                        }
                    }
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("取消") }
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }
}

/** 左侧子页导航条目 */
@Composable
private fun ManageRailItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.14f) else VerseColors.PcBgTertiary
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) VerseColors.PcAccent else VerseColors.PcTextSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        )
    }
}

/** 版本概览：版本头行 + 版本管理 + 快捷操作 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VersionOverviewSection(
    versionId: String,
    overview: VerseVersionOverviewUi,
    refreshKey: Int,
    onEditIcon: () -> Unit,
    onEditDescription: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenWithOtherApp: () -> Unit
) {
    val homeVersion = remember(versionId, overview.displayName, overview.kind, overview.loaderHint) {
        HomeVersionUi(
            id = versionId,
            displayName = overview.displayName.ifBlank { versionId },
            kind = when (overview.kind) {
                "snapshot" -> HomeVersionKind.SNAPSHOT
                "old" -> HomeVersionKind.OLD
                else -> HomeVersionKind.RELEASE
            },
            loaderHint = overview.loaderHint
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PcCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HomeVersionIcon(
                    version = homeVersion,
                    size = 38.dp,
                    reloadKey = overview.iconReloadKey + refreshKey
                )
                Column(modifier = Modifier.weight(1f)) {
                    MarqueeText(text = versionId, style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = overview.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = VerseColors.PcTextMuted
                    )
                }
                IconTextButton(
                    onClick = onEditIcon,
                    imageVector = Icons.Outlined.Image,
                    text = "自定义图标"
                )
            }
        }

        PcCard(modifier = Modifier.fillMaxWidth(), title = "版本管理") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ManageActionPill(text = "编辑描述", onClick = onEditDescription)
                ManageActionPill(text = "重命名版本", onClick = onRename)
                ManageActionPill(text = "导出整合包", onClick = onExport)
                ManageActionPill(text = "运行日志", enabled = false) {}
                ManageActionPill(text = "删除版本", onClick = onDelete)
            }
        }

        PcCard(modifier = Modifier.fillMaxWidth(), title = "快捷操作") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QUICK_FOLDERS.forEach { (label, sub) ->
                    ManageActionPill(text = label) { onOpenFolder(sub) }
                }
                ManageActionPill(text = "用其他应用打开") { onOpenWithOtherApp() }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** 药丸操作按钮（与 Android 版本概览同一形态） */
@Composable
private fun ManageActionPill(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit = {}
) {
    Surface(
        modifier = modifier,
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgTertiary
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) VerseColors.PcTextPrimary else VerseColors.PcTextMuted
        )
    }
}

/** 版本配置：该版本的独立启动设置 */
@Composable
private fun VersionConfigSection(
    versionId: String,
    settings: VerseVersionSettingsUi,
    onUpdate: ((VerseVersionSettingsUi) -> VerseVersionSettingsUi) -> Unit,
    onSpecialize: () -> Unit,
    onGlobalize: () -> Unit
) {
    val service = VerseVersionSettingsProvider.service
    val rendererOptions = remember(settings.renderer) {
        // 渲染器候选 = 跟随全局 + 内置 + 已安装插件；已选插件被卸载时保留原值便于提示
        val base = listOf("" to "跟随全局设置") + (service?.rendererChoices() ?: emptyList())
        if (settings.renderer.isNotEmpty() && base.none { it.first == settings.renderer }) {
            base + (settings.renderer to settings.renderer)
        } else {
            base
        }
    }
    val backendOptions = remember {
        service?.graphicsBackendOptions()?.takeIf { it.isNotEmpty() } ?: listOf(
            "default" to "自动（默认）",
            "opengl" to "OpenGL",
            "vulkan" to "Vulkan"
        )
    }
    val vkOptions = remember {
        service?.vulkanDriverOptions()?.takeIf { it.isNotEmpty() } ?: listOf(
            "system" to "系统驱动",
            "turnip" to "Turnip（Adreno 专用）"
        )
    }
    val javaOptions = remember { service?.javaRuntimeChoices() ?: emptyList() }
    val controllerChoices = remember { service?.controlLayoutChoices() ?: emptyList() }
    val globalSummary = remember(settings.usesGlobal) { service?.globalLaunchSummary() }
    val rendererConfig = remember(settings.renderer) { service?.rendererConfig(versionId) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PcCard(title = "独立设置") {
            PcSwitchRow(
                "启用版本独立设置",
                if (settings.usesGlobal) "当前跟随全局启动设置" else "以下设置仅对本版本生效",
                !settings.usesGlobal
            ) { enable ->
                if (enable) onSpecialize() else onGlobalize()
            }
            if (settings.usesGlobal && globalSummary != null) {
                Spacer(Modifier.height(4.dp))
                ConfigSummaryLine("图形 API", globalSummary.graphicsBackend)
                ConfigSummaryLine("渲染器", globalSummary.renderer)
                ConfigSummaryLine("内存", globalSummary.memory)
                ConfigSummaryLine("调试日志", globalSummary.debugLog)
            }
        }

        if (!settings.usesGlobal) {
            GroupTitle("版本设置")
            PcCard {
                PcSwitchRow(
                    "版本隔离",
                    "该版本使用独立运行目录（saves/mods 等随版本存放）",
                    settings.isolateGameDir
                ) { onUpdate { s -> s.copy(isolateGameDir = it) } }
                PcSwitchRow(
                    "不检查游戏完整性",
                    "跳过启动前的游戏文件完整性检查以加快启动",
                    settings.notCheckGame
                ) { onUpdate { s -> s.copy(notCheckGame = it) } }
                PcSwitchRow(
                    "不检查模组",
                    "启动时不对模组文件做完整性校验",
                    settings.notCheckMod
                ) { onUpdate { s -> s.copy(notCheckMod = it) } }
            }
            PcCard {
                PcDropdownRow(
                    "渲染器",
                    settings.renderer,
                    rendererOptions
                ) { onUpdate { s -> s.copy(renderer = it) } }
                if (rendererConfig != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "渲染器配置",
                                fontSize = 13.sp,
                                color = VerseColors.PcTextPrimary
                            )
                            Text(
                                rendererConfig.description,
                                fontSize = 11.sp,
                                color = VerseColors.PcTextMuted
                            )
                        }
                        PcButton(
                            text = "配置",
                            onClick = { service?.openRendererConfig(versionId) },
                            variant = PcButtonVariant.SECONDARY
                        )
                    }
                }
                PcDropdownRow(
                    "Vulkan 驱动器",
                    if (settings.vkDriverSystem) "system" else "turnip",
                    vkOptions
                ) { onUpdate { s -> s.copy(vkDriverSystem = it == "system") } }
                PcDropdownRow(
                    "图形 API",
                    settings.graphicsBackend,
                    backendOptions
                ) { onUpdate { s -> s.copy(graphicsBackend = it) } }
            }
            if (controllerChoices.isNotEmpty() || settings.forceResolution) {
                PcCard {
                    if (controllerChoices.isNotEmpty()) {
                        PcDropdownRow(
                            "触控布局",
                            settings.controller,
                            listOf("" to "默认布局") + controllerChoices
                        ) { onUpdate { s -> s.copy(controller = it) } }
                    }
                    PcSwitchRow(
                        "强制分辨率",
                        "使用固定窗口尺寸启动，不跟随窗口比例缩放",
                        settings.forceResolution
                    ) { onUpdate { s -> s.copy(forceResolution = it) } }
                    if (settings.forceResolution) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = if (settings.width > 0) settings.width.toString() else "",
                                onValueChange = { v ->
                                    onUpdate { s ->
                                        s.copy(width = v.filter { c -> c.isDigit() }.take(5).toIntOrNull() ?: 0)
                                    }
                                },
                                label = { Text("宽度", fontSize = 12.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                colors = pcTextFieldColors()
                            )
                            OutlinedTextField(
                                value = if (settings.height > 0) settings.height.toString() else "",
                                onValueChange = { v ->
                                    onUpdate { s ->
                                        s.copy(height = v.filter { c -> c.isDigit() }.take(5).toIntOrNull() ?: 0)
                                    }
                                },
                                label = { Text("高度", fontSize = 12.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                colors = pcTextFieldColors()
                            )
                        }
                    }
                }
            }

            GroupTitle("游戏设置")
            PcCard {
                PcDropdownRow(
                    "Java 运行时",
                    settings.java,
                    listOf("Auto" to "自动选择") + javaOptions
                ) { onUpdate { s -> s.copy(java = it) } }
                PcSwitchRow(
                    "不检查 JVM",
                    "跳过启动前对定向 Java 运行时的完整性校验",
                    settings.notCheckJVM
                ) { onUpdate { s -> s.copy(notCheckJVM = it) } }
                PcSwitchRow(
                    "自动分配内存",
                    "按启动时的实时可用内存自动计算",
                    settings.autoMemory
                ) { onUpdate { s -> s.copy(autoMemory = it) } }
                if (!settings.autoMemory) {
                    ConfigMemoryField("最大内存 (MB)", settings.maxMemory) {
                        onUpdate { s -> s.copy(maxMemory = it) }
                    }
                    ConfigMemoryField("最小内存 (MB)", settings.minMemory) {
                        onUpdate { s -> s.copy(minMemory = it) }
                    }
                }
            }
            PcCard {
                PcTextInputRow(
                    "JVM 参数（空格分隔）",
                    settings.javaArgs,
                    "-Xmx1024m ..."
                ) { onUpdate { s -> s.copy(javaArgs = it) } }
                PcTextInputRow(
                    "游戏参数（空格分隔）",
                    settings.minecraftArgs,
                    "--width 1280 ..."
                ) { onUpdate { s -> s.copy(minecraftArgs = it) } }
                PcTextInputRow(
                    "启动后进入服务器",
                    settings.serverIp,
                    "ip 或 ip:端口"
                ) { onUpdate { s -> s.copy(serverIp = it) } }
            }

            GroupTitle("其他")
            PcCard {
                PcSwitchRow(
                    "输出调试日志",
                    "游戏内输出详细调试日志，便于排查问题",
                    settings.debugLog
                ) { onUpdate { s -> s.copy(debugLog = it) } }
            }

            GroupTitle("操作")
            PcCard {
                PcSwitchRow(
                    "恢复跟随全局",
                    "清除本版本的全部独立设置，回到全局启动设置",
                    false,
                    onToggle = { _ -> onGlobalize() }
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** 设置分组标题（主题色小字，统领下方卡片组） */
@Composable
private fun GroupTitle(text: String) {
    Text(
        text = text,
        color = VerseColors.PcAccent,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
    )
}

/** 内存输入：纯数字、最多 5 位，空 = 自动 */
@Composable
private fun ConfigMemoryField(label: String, value: Int, onChange: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(if (value > 0) value.toString() else "") }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = VerseColors.PcTextSecondary
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { v ->
                text = v.filter { c -> c.isDigit() }.take(5)
                onChange(text.toIntOrNull() ?: 0)
            },
            placeholder = { Text("自动", fontSize = 12.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
            colors = pcTextFieldColors()
        )
    }
}

/** 只读摘要行（跟随全局时展示） */
@Composable
private fun ConfigSummaryLine(key: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(key, fontSize = 12.sp, color = VerseColors.PcTextMuted)
        Spacer(Modifier.weight(1f))
        Text(value, fontSize = 12.sp, color = VerseColors.PcTextSecondary)
    }
}
