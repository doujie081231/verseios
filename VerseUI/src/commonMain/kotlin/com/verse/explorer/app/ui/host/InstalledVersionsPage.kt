package com.verse.explorer.app.ui.host

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.IconTextButton
import com.verse.explorer.app.ui.components.PageHeader
import com.verse.explorer.app.ui.home.HomeLoaderBadge
import com.verse.explorer.app.ui.home.HomeVersionIcon
import com.verse.explorer.app.ui.home.HomeVersionKind
import com.verse.explorer.app.ui.home.HomeVersionUi
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 已安装版本页（与 Android 端同一套卡片语言）：
 * 顶部标题 + 安装/刷新，分类筛选（全部 / 原版 / 模组），
 * 每个版本一张卡片：选中状态、版本图标、名称与加载器徽章、基础版本/容量信息，
 * 以及「启动 / 版本设置 / 删除」操作。
 *
 * 目录管理、整合包导入、清理、排序、置顶、主页卡片这些平台附加能力全部由可选参数 /
 * [VerseInstalledVersionService] 的可选方法驱动：调用方不传（或服务用默认实现）时，
 * 页面与之前完全一致，因此 iOS 侧无需改动。
 */
@Composable
fun InstalledVersionsPage(
    refreshKey: Int,
    onInstall: () -> Unit,
    onOpenSettings: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** 顶栏「主页」入口：null = 不显示 */
    onHome: (() -> Unit)? = null,
    /** 以下目录/清理/导入/排序/置顶能力：null = 不显示对应入口 */
    onAddGameDir: (() -> Unit)? = null,
    onSwitchGameDir: ((String) -> Unit)? = null,
    onRemoveGameDir: ((String) -> Unit)? = null,
    onOpenGameDir: (() -> Unit)? = null,
    onCleanup: (() -> Unit)? = null,
    onImportModpack: (() -> Unit)? = null,
    /** 选中某个版本之后（返回值用于「选中即回主页」这类导航语义） */
    onSelectedDone: (() -> Unit)? = null,
    /** 上下移产生的新顺序（完整 id 列表） */
    onReorder: ((List<String>) -> Unit)? = null,
    /** 恢复默认排序 */
    onReorderReset: (() -> Unit)? = null,
    onTogglePinned: ((String, Boolean) -> Unit)? = null,
    onToggleHomeCard: ((String, Boolean) -> Unit)? = null
) {
    val service = VerseInstalledVersionProvider.service
    var localTick by remember { mutableIntStateOf(0) }
    var category by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<VerseInstalledVersionUi?>(null) }
    var cleanupLines by remember { mutableStateOf<List<String>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val all = remember(refreshKey, localTick) {
        runCatching { service?.list() }.getOrNull().orEmpty()
    }
    val items = remember(all, category) {
        when (category) {
            1 -> all.filter { it.loader == null && !it.isModpack }
            2 -> all.filter { it.loader != null || it.isModpack }
            else -> all
        }
    }
    val gameDirs = remember(refreshKey, localTick) {
        runCatching { service?.gameDirs() }.getOrNull().orEmpty()
    }
    val activeGameDir = remember(refreshKey, localTick) {
        runCatching { service?.activeGameDir() }.getOrNull()
    }
    val hasTools = (gameDirs.isNotEmpty() && (onSwitchGameDir != null || onRemoveGameDir != null)) ||
        onAddGameDir != null || onImportModpack != null || onCleanup != null ||
        onOpenGameDir != null || onReorderReset != null

    Column(modifier = modifier.fillMaxSize()) {
        PageHeader(title = "已安装版本", compact = true) {
            IconTextButton(
                onClick = { localTick++ },
                imageVector = Icons.Filled.Refresh,
                text = "刷新",
                iconSize = 18.dp
            )
            IconTextButton(
                onClick = onInstall,
                imageVector = Icons.Filled.Add,
                text = "安装",
                iconSize = 18.dp
            )
            if (onHome != null) {
                IconButton(onClick = onHome, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Filled.Home,
                        contentDescription = "主页",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (onBack != null) {
                IconTextButton(
                    onClick = onBack,
                    imageVector = Icons.Filled.Close,
                    text = "返回",
                    iconSize = 18.dp
                )
            }
        }
        Text(
            text = "共 ${all.size} 个版本，点击卡片切换启动版本",
            fontSize = 12.sp,
            color = VerseColors.PcTextMuted
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip("全部", all.size, category == 0) { category = 0 }
            FilterChip("原版", all.count { it.loader == null && !it.isModpack }, category == 1) { category = 1 }
            FilterChip("模组", all.count { it.loader != null || it.isModpack }, category == 2) { category = 2 }
        }
        Spacer(Modifier.height(10.dp))

        if (hasTools) {
            InstalledToolsRow(
                gameDirs = gameDirs,
                activeGameDir = activeGameDir,
                onSwitchGameDir = onSwitchGameDir,
                onRemoveGameDir = onRemoveGameDir,
                onOpenGameDir = onOpenGameDir,
                onAddGameDir = onAddGameDir,
                onImportModpack = onImportModpack,
                onCleanup = {
                    cleanupLines = runCatching { service?.cleanupPreview() }.getOrNull().orEmpty()
                },
                onReorderReset = onReorderReset
            )
            Spacer(Modifier.height(10.dp))
        }

        if (service == null) {
            EmptyHint("当前平台暂未接入版本管理")
        } else if (items.isEmpty()) {
            EmptyHint(
                if (all.isEmpty()) "还没有安装版本，去资源中心安装一个吧"
                else "该分类下暂无版本"
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(items, key = { it.id }) { version ->
                    InstalledVersionRow(
                        version = version,
                        onSelect = {
                            service.select(version.id)
                            message = "已切换到 ${version.displayName}"
                            localTick++
                            onSelectedDone?.invoke()
                        },
                        onLaunch = {
                            service.select(version.id)
                            localTick++
                            service.launch(version.id)
                        },
                        onSettings = { onOpenSettings(version.id) },
                        onDelete = { pendingDelete = version },
                        onMoveUp = onReorder?.let {
                            { moveVersion(all, version.id, -1, onReorder) }
                        },
                        onMoveDown = onReorder?.let {
                            { moveVersion(all, version.id, 1, onReorder) }
                        },
                        canMoveUp = all.indexOfFirst { it.id == version.id } > 0,
                        canMoveDown = all.indexOfFirst { it.id == version.id } in 0 until all.lastIndex,
                        onTogglePinned = onTogglePinned?.let { toggle ->
                            { pinned -> toggle(version.id, pinned) }
                        },
                        onToggleHomeCard = onToggleHomeCard?.let { toggle ->
                            { on -> toggle(version.id, on) }
                        }
                    )
                }
            }
        }

        message?.let {
            Text(
                it,
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }

    pendingDelete?.let { version ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除版本", color = VerseColors.PcTextPrimary) },
            text = {
                Text(
                    text = "确认删除「${version.displayName}」？公共库与资源文件会保留，但该版本将无法启动。",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    service?.delete(version.id) { ok, error ->
                        if (!ok) message = error ?: "删除失败"
                        localTick++
                    }
                }) { Text("删除", color = VerseColors.PcRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }

    // 清理确认：预览文案由平台给出（download 残留 / 孤立版本目录），确认后由平台执行
    cleanupLines?.let { lines ->
        val cleanupable = lines.isNotEmpty()
        AlertDialog(
            onDismissRequest = { cleanupLines = null },
            title = { Text("清理游戏文件", color = VerseColors.PcTextPrimary) },
            text = {
                Text(
                    text = if (cleanupable) lines.joinToString("") else "没有可清理的文件",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            },
            confirmButton = {
                TextButton(enabled = cleanupable, onClick = {
                    service?.cleanup()
                    cleanupLines = null
                    localTick++
                    onCleanup?.invoke()
                }) { Text("清理") }
            },
            dismissButton = {
                TextButton(onClick = { cleanupLines = null }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            },
            containerColor = VerseColors.PcBgSecondary
        )
    }
}

/** 上下移一个位置：把新顺序交给平台持久化 */
private fun moveVersion(
    all: List<VerseInstalledVersionUi>,
    id: String,
    delta: Int,
    onReorder: ((List<String>) -> Unit)?
) {
    val ids = all.map { it.id }.toMutableList()
    val from = ids.indexOf(id)
    val to = from + delta
    if (from < 0 || to !in ids.indices) return
    ids.add(to, ids.removeAt(from))
    onReorder?.invoke(ids)
}

@Composable
private fun FilterChip(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.14f) else VerseColors.PcBgTertiary,
        border = if (selected) BorderStroke(1.dp, VerseColors.PcAccent) else null,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = "$label $count",
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) VerseColors.PcAccent else VerseColors.PcTextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/** 平台附加能力工具条：只渲染调用方真正提供了实现的那几项 */
@Composable
private fun InstalledToolsRow(
    gameDirs: List<Pair<String, String>>,
    activeGameDir: String?,
    onSwitchGameDir: ((String) -> Unit)?,
    onRemoveGameDir: ((String) -> Unit)?,
    onOpenGameDir: (() -> Unit)?,
    onAddGameDir: (() -> Unit)?,
    onImportModpack: (() -> Unit)?,
    onCleanup: () -> Unit,
    onReorderReset: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (gameDirs.isNotEmpty() && (onSwitchGameDir != null || onRemoveGameDir != null)) {
            GameDirChip(
                gameDirs = gameDirs,
                activeGameDir = activeGameDir,
                onSwitchGameDir = onSwitchGameDir,
                onRemoveGameDir = onRemoveGameDir,
                onOpenGameDir = onOpenGameDir
            )
        }
        if (onAddGameDir != null) {
            IconTextButton(
                onClick = onAddGameDir,
                imageVector = Icons.Filled.Add,
                text = "添加游戏目录",
                iconSize = 16.dp
            )
        }
        if (onImportModpack != null) {
            IconTextButton(
                onClick = onImportModpack,
                imageVector = Icons.Outlined.Download,
                text = "导入整合包",
                iconSize = 16.dp
            )
        }
        if (onReorderReset != null) {
            IconTextButton(
                onClick = onReorderReset,
                imageVector = Icons.Filled.Refresh,
                text = "恢复默认",
                iconSize = 16.dp
            )
        }
        IconTextButton(
            onClick = onCleanup,
            imageVector = Icons.Filled.Delete,
            text = "清理游戏文件",
            iconSize = 16.dp
        )
    }
}

/** 游戏目录胶囊：显示当前激活目录，菜单里切换 / 移除 / 打开 */
@Composable
private fun GameDirChip(
    gameDirs: List<Pair<String, String>>,
    activeGameDir: String?,
    onSwitchGameDir: ((String) -> Unit)?,
    onRemoveGameDir: ((String) -> Unit)?,
    onOpenGameDir: (() -> Unit)?
) {
    var expanded by remember { mutableStateOf(false) }
    val label = activeGameDir
        ?.let { path -> gameDirs.firstOrNull { it.first == path }?.second ?: path }
        ?: "默认游戏目录"

    Box {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = VerseColors.PcBgTertiary,
            modifier = Modifier.clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    color = VerseColors.PcTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    Icons.Outlined.MoreVert,
                    contentDescription = "游戏目录管理",
                    tint = VerseColors.PcTextMuted,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .size(16.dp)
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("默认游戏目录", fontSize = 12.sp) },
                onClick = {
                    expanded = false
                    onSwitchGameDir?.invoke("")
                }
            )
            gameDirs.forEach { (path, name) ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(name, fontSize = 12.sp)
                            Text(
                                path,
                                fontSize = 10.sp,
                                color = VerseColors.PcTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    trailingIcon = if (onRemoveGameDir == null) null else {
                        {
                            IconButton(onClick = {
                                expanded = false
                                onRemoveGameDir(path)
                            }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "移除该目录",
                                    tint = VerseColors.PcTextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSwitchGameDir?.invoke(path)
                    }
                )
            }
            if (onOpenGameDir != null) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    text = { Text("打开游戏目录", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(Icons.Outlined.FolderOpen, null, Modifier.size(16.dp))
                    },
                    onClick = {
                        expanded = false
                        onOpenGameDir()
                    }
                )
            }
        }
    }
}

/** 强调色 key -> 实际配色；未登记的 key 回落到默认卡片配色 */
private fun accentColor(key: String?): Color? = when (key) {
    "rust" -> VerseColors.RustBlue
    else -> null
}

@Composable
private fun InstalledVersionRow(
    version: VerseInstalledVersionUi,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onSelect: () -> Unit,
    onLaunch: () -> Unit,
    onSettings: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onTogglePinned: ((Boolean) -> Unit)?,
    onToggleHomeCard: ((Boolean) -> Unit)?
) {
    val homeVersion = remember(version) {
        HomeVersionUi(
            id = version.id,
            displayName = version.displayName,
            kind = when (version.kind) {
                "snapshot" -> HomeVersionKind.SNAPSHOT
                "old" -> HomeVersionKind.OLD
                else -> HomeVersionKind.RELEASE
            },
            loaderHint = version.loader
        )
    }
    val accent = accentColor(version.accentKey)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = VerseColors.PcBgCard,
        border = if (accent != null) BorderStroke(1.5.dp, accent) else BorderStroke(1.dp, VerseColors.PcBorder),
        onClick = onSelect
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = version.selected, onClick = onSelect)
            HomeVersionIcon(version = homeVersion, size = 36.dp, reloadKey = 0)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = version.displayName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = VerseColors.PcTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(6.dp))
                    HomeLoaderBadge(version = homeVersion)
                    version.badge?.let { badge ->
                        Spacer(Modifier.width(4.dp))
                        val tone = accent ?: VerseColors.PcTextSecondary
                        Text(
                            text = badge,
                            fontSize = 9.sp,
                            color = tone,
                            modifier = Modifier
                                .background(tone.copy(alpha = 0.15f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    if (version.isModpack) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "整合包",
                            fontSize = 9.sp,
                            color = VerseColors.PcGreen,
                            modifier = Modifier
                                .background(VerseColors.PcGreen.copy(alpha = 0.15f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    if (version.pinned) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = "已置顶",
                            tint = accent ?: VerseColors.PcTextMuted,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (version.onHomeCard) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Filled.Home,
                            contentDescription = "已在主页卡片",
                            tint = VerseColors.PcTextMuted,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (version.selected) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "当前版本",
                            tint = VerseColors.PcGreen,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    version.baseVersion?.takeIf { it.isNotBlank() }?.let {
                        Text(it, fontSize = 10.sp, color = VerseColors.PcTextMuted)
                    }
                    version.loader?.let {
                        Text(it, fontSize = 10.sp, color = VerseColors.PcTextMuted)
                    }
                    Text(
                        version.info.ifBlank { "已安装" },
                        fontSize = 10.sp,
                        color = VerseColors.PcTextMuted
                    )
                }
                version.summary.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        fontSize = 10.sp,
                        color = VerseColors.PcTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onMoveUp != null) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowUp,
                        contentDescription = "上移",
                        tint = VerseColors.PcTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (onMoveDown != null) {
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "下移",
                        tint = VerseColors.PcTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconTextButton(
                onClick = onLaunch,
                imageVector = Icons.Filled.PlayArrow,
                text = "启动",
                iconSize = 18.dp
            )
            Spacer(Modifier.width(2.dp))
            IconButton(onClick = onSettings, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = "版本设置",
                    tint = VerseColors.PcTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (!version.isModpack) {
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "删除版本",
                        tint = VerseColors.PcRed.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (onTogglePinned != null || onToggleHomeCard != null) {
                var menuExpanded by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            contentDescription = "更多",
                            tint = VerseColors.PcTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        if (onTogglePinned != null) {
                            DropdownMenuItem(
                                text = { Text(if (version.pinned) "取消置顶" else "置顶") },
                                onClick = {
                                    menuExpanded = false
                                    onTogglePinned(!version.pinned)
                                }
                            )
                        }
                        if (onToggleHomeCard != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(if (version.onHomeCard) "从主页移除" else "添加到主页卡片")
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleHomeCard(!version.onHomeCard)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 12.sp, color = VerseColors.PcTextMuted)
    }
}
