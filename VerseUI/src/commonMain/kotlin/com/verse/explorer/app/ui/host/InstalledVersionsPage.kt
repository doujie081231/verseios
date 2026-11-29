package com.verse.explorer.app.ui.host

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.IconTextButton
import com.verse.explorer.app.ui.components.PageHeader
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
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
 */
@Composable
fun InstalledVersionsPage(
    refreshKey: Int,
    onInstall: () -> Unit,
    onOpenSettings: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val service = VerseInstalledVersionProvider.service
    var localTick by remember { mutableIntStateOf(0) }
    var category by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<VerseInstalledVersionUi?>(null) }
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
                        },
                        onLaunch = {
                            service.select(version.id)
                            localTick++
                            service.launch(version.id)
                        },
                        onSettings = { onOpenSettings(version.id) },
                        onDelete = { pendingDelete = version }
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
                    service?.delete(version.id)
                    pendingDelete = null
                    localTick++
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

@Composable
private fun InstalledVersionRow(
    version: VerseInstalledVersionUi,
    onSelect: () -> Unit,
    onLaunch: () -> Unit,
    onSettings: () -> Unit,
    onDelete: () -> Unit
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
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = VerseColors.PcBgCard,
        border = BorderStroke(1.dp, VerseColors.PcBorder),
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
