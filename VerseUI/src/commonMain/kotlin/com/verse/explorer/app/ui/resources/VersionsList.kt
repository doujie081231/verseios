package com.verse.explorer.app.ui.resources

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.AssetIconCache
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.components.effects.verseItemAppear
import com.verse.explorer.app.ui.components.navButtonAvoid
import com.verse.explorer.app.ui.theme.VerseColors

/** 版本列表行的展示类别 */
enum class VersionsPageKind { RELEASE, SNAPSHOT, SPECIAL, OLD }

/**
 * 版本列表行的共享展示模型：由平台层把各自的数据模型映射过来，
 * 图标、徽章、日期等展示字段已在此确定，避免共享层依赖平台数据模型。
 */
data class VersionListItemUi(
    val id: String,
    val displayName: String,
    val kind: VersionsPageKind,
    val badgeLabel: String,
    val meta: String,
    /** 当前页签是否为「已安装」（决定尾部是删除按钮还是进入箭头） */
    val installed: Boolean = false,
    /** Rust 版（原生引擎）条目 */
    val rust: Boolean = false,
    /** 版本详情 json 地址（下载页点击进入详情时使用） */
    val manifestUrl: String = "",
    /** 平台原始版本类型（release / snapshot / old_alpha / old_beta / special），详情页跳转时透传 */
    val typeKey: String = ""
)

/**
 * 版本列表：加载态 / 错误态 / 列表三态与行样式全部共享，
 * 平台层只负责提供数据与点击行为。
 */
@Composable
fun VersionsList(
    items: List<VersionListItemUi>,
    installedTab: Boolean,
    loading: Boolean,
    error: String?,
    sourceLabel: String,
    onRetry: () -> Unit,
    onItemClick: (VersionListItemUi) -> Unit,
    onDelete: (VersionListItemUi) -> Unit,
    emptyText: String? = null,
    modifier: Modifier = Modifier
) {
    when {
        error != null -> {
            Column(modifier = modifier.fillMaxSize()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = VerseColors.PcRed.copy(alpha = 0.1f),
                    // 与状态行同样让开导航条，否则「重试」会比「刷新」更靠右，看着偏位
                    modifier = Modifier.navButtonAvoid()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Error, null, Modifier.size(16.dp), VerseColors.PcRed)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = error,
                            color = VerseColors.PcRed,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRetry) {
                            Text("重试", fontSize = 11.sp, color = VerseColors.PcAccent)
                        }
                    }
                }
            }
        }
        loading && items.isEmpty() -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RoseLoader(
                        modifier = Modifier.size(32.dp),
                        size = 32.dp,
                        color = VerseColors.PcAccent
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("从 $sourceLabel 获取版本列表...", color = VerseColors.PcTextMuted, fontSize = 12.sp)
                }
            }
        }
        else -> {
            if (items.isEmpty() && emptyText != null) {
                Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = emptyText, color = VerseColors.PcTextMuted, fontSize = 12.sp)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = modifier.fillMaxSize(),
                    // 稳定 key + contentType：切换「正式版/快照版」等页签时复用行实例，
                    // 避免整列表重建导致的一次性大批量组合
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    itemsIndexed(
                        items = items,
                        key = { _, it -> it.id },
                        contentType = { _, _ -> "version" }
                    ) { index, item ->
                        Box(modifier = Modifier.verseItemAppear(index)) {
                            VersionListRow(
                                item = item,
                                installedTab = installedTab,
                                onClick = { onItemClick(item) },
                                onDelete = { onDelete(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionListRow(
    item: VersionListItemUi,
    installedTab: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val iconBg = when (item.kind) {
        VersionsPageKind.SPECIAL,
        VersionsPageKind.SNAPSHOT -> VerseColors.PcOrange.copy(alpha = 0.15f)
        VersionsPageKind.OLD -> VerseColors.PcPurple.copy(alpha = 0.15f)
        VersionsPageKind.RELEASE -> VerseColors.PcGreen.copy(alpha = 0.15f)
    }
    val iconAssetPath = when (item.kind) {
        VersionsPageKind.SPECIAL,
        VersionsPageKind.SNAPSHOT -> "icons/version_icon_cobblestone.png"
        VersionsPageKind.OLD -> "icons/version_icon_old.png"
        VersionsPageKind.RELEASE -> "icons/version_icon_grass.png"
    }
    // 共享缓存：列表行滚出再滚回时不再重复解码 png
    val iconBitmap = remember(iconAssetPath) {
        AssetIconCache.get(iconAssetPath)
    }

    val badgeColor = if (item.rust) VerseColors.PcOrange else when (item.kind) {
        VersionsPageKind.SPECIAL,
        VersionsPageKind.SNAPSHOT -> VerseColors.PcOrange
        VersionsPageKind.OLD -> VerseColors.PcPurple
        VersionsPageKind.RELEASE -> VerseColors.PcGreen
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        color = VerseColors.PcBgCard,
        border = BorderStroke(1.dp, VerseColors.PcBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = VerseColors.PcTextPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = badgeColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = item.badgeLabel,
                            fontSize = 9.sp,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = item.meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = VerseColors.PcTextMuted,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }

            if (installedTab) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Outlined.Delete, "删除", Modifier.size(16.dp), VerseColors.PcTextMuted)
                    }
                }
            } else {
                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), VerseColors.PcTextMuted)
            }
        }
    }
}
