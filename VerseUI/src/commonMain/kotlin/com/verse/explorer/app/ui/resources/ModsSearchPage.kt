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
import androidx.compose.material.icons.filled.ArrowDropDown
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val versionLabel: String? = null
)

/**
 * 模组搜索页：搜索栏 + 加载器/版本/来源筛选 + 结果计数 + 列表与分页。
 * 加载态、错误态、空态与行样式全部共享，平台层只提供查询与点击行为。
 */
@Composable
fun ModsSearchPage(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    loaderFilter: String,
    onLoaderChange: (String) -> Unit,
    versionFilter: String,
    onVersionChange: (String) -> Unit,
    sourceFilter: String,
    onSourceChange: (String) -> Unit,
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
    emptyText: String = "未找到模组"
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp)
            .padding(top = 8.dp)
    ) {
        PcCompactFilterBar(
            selects = listOf(
                PcFilterSelect(loaderFilter, modLoaderOptions.map { it to it }, onLoaderChange),
                PcFilterSelect(versionFilter, modGameVersionOptions.map { it to it }, onVersionChange),
                PcFilterSelect(sourceFilter, modSourceOptions, onSourceChange)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .navButtonAvoid()
        ) {
            PcCompactSearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "搜索模组...",
                onSearch = onSearch,
                modifier = Modifier.weight(1.2f)
            )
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
                text = "共 $totalHits 个模组",
                style = MaterialTheme.typography.labelSmall,
                color = VerseColors.PcTextMuted,
                fontSize = 11.sp
            )
            Text(
                text = "已加载 ${items.size}",
                style = MaterialTheme.typography.labelSmall,
                color = VerseColors.PcTextSecondary,
                fontSize = 11.sp
            )
        }

        Spacer(Modifier.height(4.dp))

        when {
            loading && items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    RoseLoader(
                        modifier = Modifier.size(32.dp),
                        size = 32.dp,
                        color = VerseColors.PcAccent
                    )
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
            items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.SearchOff, null, Modifier.size(40.dp), VerseColors.PcTextMuted)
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
