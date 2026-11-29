package com.verse.explorer.app.ui.resources

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.components.VerseProgressBar
import com.verse.explorer.app.ui.components.effects.verseItemAppear
import com.verse.explorer.app.ui.components.navButtonAvoid
import com.verse.explorer.app.ui.theme.VerseColors

/** 文件版本的下载状态 */
enum class ResourceVersionDownloadState { IDLE, DOWNLOADING, DONE, FAILED }

/** 详情页里的单个文件版本 */
data class ResourceVersionUi(
    val id: String,
    val versionNumber: String,
    val name: String,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val datePublished: String,
    val sizeText: String,
    /** 原始字节数：整合包安装等场景需要真实大小，未知时为 0 */
    val fileSizeBytes: Long = 0L,
    val fileUrl: String = "",
    val fileName: String = "",
    val downloadState: ResourceVersionDownloadState = ResourceVersionDownloadState.IDLE,
    val progress: Float = 0f
)

/** 项目详情展示模型 */
data class ResourceDetailUi(
    val title: String,
    val author: String,
    val downloads: Long,
    val iconUrl: String?,
    val description: String,
    val loaders: List<String>,
    val gameVersions: List<String>,
    val versions: List<ResourceVersionUi>
)

/**
 * 资源详情页：返回按钮 + 项目信息 + 文件版本列表。
 * 加载态、错误态与列表样式全部共享，平台层负责拉取数据。
 */
@Composable
fun ResourceDetailPage(
    detail: ResourceDetailUi?,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onDownload: (ResourceVersionUi) -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navButtonAvoid()
                .padding(start = 4.dp, top = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = VerseColors.PcTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = "项目详情",
                color = VerseColors.PcTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        when {
            loading && detail == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    RoseLoader(
                        modifier = Modifier.size(32.dp),
                        size = 32.dp,
                        color = VerseColors.PcAccent
                    )
                }
            }
            error != null && detail == null -> {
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
            detail != null -> {
                DetailContent(detail, onDownload)
            }
        }
    }
}

@Composable
private fun DetailContent(detail: ResourceDetailUi, onDownload: (ResourceVersionUi) -> Unit) {
    var icon by remember(detail.iconUrl) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(detail.iconUrl) {
        val url = detail.iconUrl
        if (!url.isNullOrBlank()) icon = RemoteImageLoader.get(url)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = VerseColors.PcBgCard,
                border = BorderStroke(1.dp, VerseColors.PcBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(VerseColors.PcBgActive),
                            contentAlignment = Alignment.Center
                        ) {
                            icon?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = detail.title,
                                color = VerseColors.PcTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${formatDownloadCount(detail.downloads)} 下载 · ${detail.author}",
                                color = VerseColors.PcTextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (detail.description.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = detail.description,
                            color = VerseColors.PcTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val chips = (detail.loaders + detail.gameVersions).distinct()
                    if (chips.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            chips.take(4).forEach { chip ->
                                Surface(
                                    shape = RoundedCornerShape(3.dp),
                                    color = VerseColors.PcAccent.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = chip,
                                        fontSize = 9.sp,
                                        color = VerseColors.PcAccent,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "版本 (${detail.versions.size})",
                color = VerseColors.PcTextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp)
            )
        }

        if (detail.versions.isEmpty()) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("暂无可用版本", color = VerseColors.PcTextMuted, fontSize = 12.sp)
                }
            }
        }

        itemsIndexed(detail.versions, key = { _, it -> it.id }) { index, version ->
            Box(modifier = Modifier.verseItemAppear(index)) {
                VersionCard(version, onDownload)
            }
        }
    }
}

@Composable
private fun VersionCard(version: ResourceVersionUi, onDownload: (ResourceVersionUi) -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        shape = RoundedCornerShape(8.dp),
        color = VerseColors.PcBgCard,
        border = BorderStroke(1.dp, VerseColors.PcBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = version.versionNumber.ifBlank { version.name },
                    color = VerseColors.PcTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = version.datePublished,
                    color = VerseColors.PcTextMuted,
                    fontSize = 10.sp
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val labels = (version.gameVersions.take(2) + version.loaders.take(2))
                labels.forEach { label ->
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = VerseColors.PcAccent.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = label,
                            fontSize = 9.sp,
                            color = VerseColors.PcAccent,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = version.sizeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = VerseColors.PcTextMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                VersionDownloadControl(version, onDownload)
            }
        }
    }
}

/** 版本行尾部的下载状态：未下载显示按钮，下载中显示进度，完成显示勾选 */
@Composable
private fun VersionDownloadControl(
    version: ResourceVersionUi,
    onDownload: (ResourceVersionUi) -> Unit
) {
    when (version.downloadState) {
        ResourceVersionDownloadState.DOWNLOADING -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VerseProgressBar(
                    progress = version.progress.coerceIn(0f, 1f),
                    modifier = Modifier.width(52.dp),
                    height = 5.dp,
                    color = VerseColors.PcAccent,
                    trackColor = VerseColors.PcBgActive
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "${(version.progress.coerceIn(0f, 1f) * 100).toInt()}%",
                    color = VerseColors.PcTextMuted,
                    fontSize = 10.sp
                )
            }
        }
        ResourceVersionDownloadState.DONE -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Check, null, Modifier.size(13.dp), VerseColors.PcGreen)
                Spacer(Modifier.width(4.dp))
                Text("已下载", color = VerseColors.PcGreen, fontSize = 10.sp)
            }
        }
        ResourceVersionDownloadState.IDLE,
        ResourceVersionDownloadState.FAILED -> {
            IconButton(
                onClick = { onDownload(version) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Outlined.Download,
                    contentDescription = "下载",
                    tint = if (version.downloadState == ResourceVersionDownloadState.FAILED)
                        VerseColors.PcOrange else VerseColors.PcTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/** 字节大小缩写 */
fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> {
        val tenths = (bytes * 10 / (1024L * 1024L + 524288L))
        "${tenths / 10}.${tenths % 10} MB"
    }
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}
