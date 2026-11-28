package com.verse.explorer.app.ui.resources

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcTabGroup
import com.verse.explorer.app.ui.components.navButtonAvoid
import com.verse.explorer.app.ui.theme.VerseColors

/** 下载页的版本页签（最后一项为 Rust 版，与 Android 一致） */
val downloadTabs = listOf("正式版", "快照版", "愚人节版", "远古版", "已安装", "Rust 版")

/** Rust 版页签下标 */
private const val RUST_TAB = 5

/**
 * 下载页骨架：下载源/数量状态行 + 版本页签 + 内容槽。
 * 平台壳把各自的版本列表（或未接入数据时的空态）放进 [content]。
 */
@Composable
fun DownloadPageFrame(
    sourceLabel: String,
    count: Int,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        // 紧凑单行控制条：下载源 + 数量（Rust 版页签不显示）
        if (selectedTab != RUST_TAB) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .navButtonAvoid(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "源: $sourceLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = VerseColors.PcTextMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (loading) "加载中..." else "共 $count 个版本",
                    style = MaterialTheme.typography.labelSmall,
                    color = VerseColors.PcTextMuted,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(4.dp))
        }

        PcTabGroup(
            tabs = downloadTabs,
            selectedIndex = selectedTab,
            onSelected = onSelectTab,
            compact = true
        )

        Spacer(Modifier.height(4.dp))

        Box(modifier = Modifier.fillMaxSize(), content = content)
    }
}
