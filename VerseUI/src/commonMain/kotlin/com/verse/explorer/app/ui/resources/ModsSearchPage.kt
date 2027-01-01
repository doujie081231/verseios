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
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.GlassCard
import com.verse.explorer.app.ui.components.PcCompactFilterBar
import com.verse.explorer.app.ui.components.PcCompactSearchField
import com.verse.explorer.app.ui.components.PcFilterSelect
import com.verse.explorer.app.ui.components.PcPagination
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.components.effects.verseItemAppear
import com.verse.explorer.app.ui.components.navButtonAvoid
import com.verse.explorer.app.ui.theme.VerseColors

/** 模组列表的筛选选项（与 Android 端一致） */
val modLoaderOptions = listOf("自动", "全部", "Fabric", "Forge", "NeoForge", "Quilt")
val modGameVersionOptions =
    listOf("自动", "全部", "1.21", "1.20.6", "1.20.4", "1.20.1", "1.19.4", "1.19.2", "1.18.2", "1.16.5")
val modSourceOptions = listOf("" to "全部", "modrinth" to "Modrinth", "curseforge" to "CurseForge")

/** 材质包列表的筛选选项（与 Android 端一致） */
val resourceGameVersionOptions = listOf("全部", "1.21", "1.20", "1.19", "1.18", "1.17", "1.16")
val resourceResolutionOptions = listOf("全部", "8x", "16x", "32x", "64x", "128x", "256x", "512x")

/**
 * 远程图片加载入口：平台层注入实现（iOS 用共享 Ktor 拉取并用平台解码器转位图），
 * 共享 UI 只负责按 URL 缓存与渲染。
 */
object RemoteImageLoader {
    var load: (suspend (url: String) -> ImageBitmap?)? = null
    private val cache = HashMap<String, ImageBitmap?>()

    suspend fun get(url: String): ImageBitmap? {
        if (cache.containsKey(url)) return cache[url]
        val image = load?.invoke(url)
        cache[url] = image
        return image
    }
}

/** 搜索结果行的展示模型 */
data class ModListItemUi(
    val id: String,
    val title: String,
    val author: String,
    val downloads: Long,
    val iconUrl: String? = null,
    val loaderLabel: String? = null,
    val versionLabel: String? = null,
    /** 汉化命中时标题被替换为中文名，这里保留英文原名作副标题（与安卓原版一致） */
    val originalTitle: String = ""
)

/**
 * 资源搜索页：搜索栏 + 分类筛选 + 结果计数 + 列表与分页。
 * 模组/整合包/材质包/光影/数据包/地图共用同一套布局与状态，平台层负责提供筛选项与查询行为。
 *
 * 各分类在原版里存在少量外观差异（右侧是页码还是「已加载 N」、有无方形动作按钮、
 * 空态与加载文案），这些差异用可选参数表达，默认值即原本 iOS 端的呈现。
 */
@Composable
fun ResourceSearchPage(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    selects: List<PcFilterSelect>,
    placeholder: String,
    countText: String,
    totalHits: Int,
    currentPage: Int,
    loading: Boolean,
    error: String?,
    items: List<ModListItemUi>,
    onRetry: () -> Unit,
    onItemClick: (ModListItemUi) -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    modifier: Modifier = Modifier,
    pageSize: Int = 15,
    /** 空态文案；传 null 表示该分类不显示空态块（原版材质包/光影页行为） */
    emptyText: String? = "未找到结果",
    emptyIcon: ImageVector = Icons.Outlined.SearchOff,
    /** 首次加载时的居中文案；null 表示只显示转圈 */
    loadingText: String? = null,
    /** 搜索框右侧的方形动作按钮（原版整合包/材质包为搜索按钮，光影为打开目录图标） */
    actionIcon: ImageVector? = null,
    onAction: (() -> Unit)? = null,
    /** 计数行右侧文字；null 时显示「已加载 N」 */
    trailingText: String? = null,
    /** 计数行右侧自定义内容（如模组页的收藏开关）；非空时替代 [trailingText] */
    headerTrailing: (@Composable () -> Unit)? = null,
    showPagination: Boolean = true
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp)
            .padding(top = 8.dp)
    ) {
        PcCompactFilterBar(
            selects = selects,
            modifier = Modifier
                .fillMaxWidth()
                .navButtonAvoid()
        ) {
            PcCompactSearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = placeholder,
                onSearch = onSearch,
                modifier = Modifier.weight(1.2f)
            )
            if (actionIcon != null) {
                Spacer(Modifier.width(6.dp))
                GlassCard(
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { onAction?.invoke() },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = null,
                            tint = VerseColors.PcTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = countText,
                style = MaterialTheme.typography.labelSmall,
                color = VerseColors.PcTextMuted,
                fontSize = 11.sp
            )
            if (headerTrailing != null) {
                headerTrailing()
            } else {
                Text(
                    text = trailingText ?: "已加载 ${items.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = VerseColors.PcTextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        when {
            loading && items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RoseLoader(
                            modifier = Modifier.size(32.dp),
                            size = 32.dp,
                            color = VerseColors.PcAccent
                        )
                        if (loadingText != null) {
                            Spacer(Modifier.height(12.dp))
                            Text(loadingText, fontSize = 12.sp, color = VerseColors.PcTextMuted)
                        }
                    }
                }
            }
            error != null && items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.CloudOff, null, Modifier.size(40.dp), VerseColors.PcTextMuted)
                        Text(error, fontSize = 13.sp, color = VerseColors.PcTextMuted)
                        OutlinedButton(
                            onClick = onRetry,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = VerseColors.PcAccent)
                        ) {
                            Icon(Icons.Outlined.Refresh, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("重试", fontSize = 13.sp)
                        }
                    }
                }
            }
            items.isEmpty() && emptyText != null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(emptyIcon, null, Modifier.size(40.dp), VerseColors.PcTextMuted)
                        Text(emptyText, fontSize = 13.sp, color = VerseColors.PcTextMuted)
                    }
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                        ModSearchRow(
                            item = item,
                            modifier = Modifier.verseItemAppear(index),
                            onClick = { onItemClick(item) }
                        )
                    }
                    if (loading) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                RoseLoader(
                                    modifier = Modifier.size(24.dp),
                                    size = 24.dp,
                                    color = VerseColors.PcAccent
                                )
                            }
                        }
                    }
                    if (showPagination) {
                        item {
                            PcPagination(
                                currentPage = currentPage,
                                totalHits = totalHits,
                                pageSize = pageSize,
                                onPrev = onPrevPage,
                                onNext = onNextPage
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModSearchRow(
    item: ModListItemUi,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var icon by remember(item.iconUrl) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.iconUrl) {
        val url = item.iconUrl
        if (!url.isNullOrBlank()) icon = RemoteImageLoader.get(url)
    }
    val metaText = remember(item.downloads, item.author) {
        "${formatDownloadCount(item.downloads)} 下载 · ${item.author}"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                    .background(VerseColors.PcBgActive),
                contentAlignment = Alignment.Center
            ) {
                icon?.let {
                    Image(
                        bitmap = it,
                        contentDescription = null,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = VerseColors.PcTextPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.originalTitle.isNotBlank()) {
                        Text(
                            text = item.originalTitle,
                            fontSize = 10.sp,
                            color = VerseColors.PcTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    item.loaderLabel?.let { loader ->
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = VerseColors.PcAccent.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = loader,
                                fontSize = 9.sp,
                                color = VerseColors.PcAccent,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    item.versionLabel?.let { version ->
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = VerseColors.PcAccent.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = version,
                                fontSize = 9.sp,
                                color = VerseColors.PcAccent,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = VerseColors.PcTextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), VerseColors.PcTextMuted)
        }
    }
}

/** 下载量缩写（与 Android 端同一算法） */
fun formatDownloadCount(count: Long): String = when {
    count >= 1_000_000 -> oneDecimal(count, 1_000_000, "M")
    count >= 1_000 -> oneDecimal(count, 1_000, "K")
    else -> count.toString()
}

private fun oneDecimal(count: Long, unit: Long, suffix: String): String {
    val tenths = (count + unit / 20) / (unit / 10)
    return "${tenths / 10}.${tenths % 10}$suffix"
}
