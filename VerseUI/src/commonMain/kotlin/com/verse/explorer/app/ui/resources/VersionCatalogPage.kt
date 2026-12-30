package com.verse.explorer.app.ui.resources

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.host.VerseHorizonPage
import com.verse.explorer.app.ui.host.VerseVersionCatalogProvider
import com.verse.explorer.app.ui.host.VerseVersionCatalogUi
import com.verse.explorer.app.ui.theme.VerseColors

/** 页签下标 → 数据页签键（与 downloadTabs 一一对应） */
private fun catalogKindOf(tab: Int): String = when (tab) {
    1 -> "snapshot"
    2 -> "special"
    3 -> "old"
    4 -> "installed"
    else -> "release"
}

/**
 * 「下载 / 版本列表」页（资源中心的「版本」分类与版本页签共用）：
 * 顶部骨架与页签由 [DownloadPageFrame] 提供，列表沿用 [VersionsList]，
 * 数据来源是 [VerseVersionCatalogProvider] 的平台实现；第 6 个页签复用共享的
 * [VerseHorizonPage]（Rust 版）。
 *
 * 平台没有接入服务时列表为空，行为与「未接入数据」一致，不影响 iOS 的下载页。
 */
@Composable
fun VerseVersionCatalogPage(
    onOpenDetail: (VersionListItemUi) -> Unit = {},
    onOpenSettings: (String) -> Unit = {},
    onOpenRust: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val service = VerseVersionCatalogProvider.service
    var tab by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf(VerseVersionCatalogUi()) }
    var pendingDelete by remember { mutableStateOf<VersionListItemUi?>(null) }
    val kind = catalogKindOf(tab)
    val sourceLabel = remember(tab) { runCatching { service?.sourceLabel() }.getOrNull().orEmpty() }

    // 切换页签即换订阅；首次进入触发一次加载
    DisposableEffect(tab) {
        val cancel = service?.observe(kind) { state = it } ?: {}
        service?.refresh(kind, false)
        onDispose { cancel() }
    }

    DownloadPageFrame(
        sourceLabel = sourceLabel,
        count = state.items.size,
        selectedTab = tab,
        onSelectTab = { tab = it },
        modifier = modifier,
        loading = state.loading
    ) {
        if (tab == 5) {
            VerseHorizonPage()
        } else {
            VersionsList(
                items = state.items,
                installedTab = tab == 4,
                loading = state.loading,
                error = state.error,
                sourceLabel = sourceLabel,
                onRetry = { service?.refresh(kind, true) },
                onItemClick = { item ->
                    when {
                        item.rust -> onOpenRust()
                        tab == 4 -> onOpenSettings(item.id)
                        else -> onOpenDetail(item)
                    }
                },
                onDelete = { pendingDelete = it }
            )
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = VerseColors.PcBgCard,
            titleContentColor = VerseColors.PcTextPrimary,
            textContentColor = VerseColors.PcTextSecondary,
            shape = RoundedCornerShape(12.dp),
            title = { Text("删除版本", fontSize = 18.sp, color = VerseColors.PcTextPrimary) },
            text = { Text("确定要删除 Minecraft ${item.id} 吗？此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    service?.delete(item.id) { _, _ -> }
                    service?.refresh(kind, true)
                }) { Text("删除", color = VerseColors.PcRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消", color = VerseColors.PcTextSecondary)
                }
            }
        )
    }
}
