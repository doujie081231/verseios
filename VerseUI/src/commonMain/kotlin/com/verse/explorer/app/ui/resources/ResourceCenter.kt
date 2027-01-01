package com.verse.explorer.app.ui.resources

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Flare
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.theme.VerseColors

/** 资源中心左侧分类 */
data class ResourceEntry(
    val label: String,
    val icon: ImageVector,
    val route: String
)

val resourceEntries = listOf(
    ResourceEntry("版本", Icons.Outlined.Download, "resources_versions"),
    ResourceEntry("整合包", Icons.Outlined.Inventory2, "resources_modpacks"),
    ResourceEntry("模组", Icons.Outlined.Extension, "resources_mods"),
    ResourceEntry("材质包", Icons.Outlined.Palette, "resources_resourcepacks"),
    ResourceEntry("光影", Icons.Outlined.Flare, "resources_shaders")
)

/**
 * 安卓端完整分类：在 5 类之外补上「数据包 / 地图」，并把材质包叫回安卓原版的「资源包」。
 *
 * 顺序与安卓原版左栏一致（版本/整合包/模组/资源包/数据包/地图/光影），平台壳按
 * [ResourceEntry.route] 分流内容，因此 iOS 可以先沿用 5 类，接入数据层后再切换。
 */
val androidResourceEntries = listOf(
    ResourceEntry("版本", Icons.Outlined.Download, "resources_versions"),
    ResourceEntry("整合包", Icons.Outlined.Inventory2, "resources_modpacks"),
    ResourceEntry("模组", Icons.Outlined.Extension, "resources_mods"),
    ResourceEntry("资源包", Icons.Outlined.Palette, "resources_resourcepacks"),
    ResourceEntry("数据包", Icons.Outlined.FolderZip, "resources_datapacks"),
    ResourceEntry("地图", Icons.Outlined.Map, "resources_maps"),
    ResourceEntry("光影", Icons.Outlined.Flare, "resources_shaders")
)

/**
 * 资源中心：左侧分类栏 + 右侧内容槽。
 *
 * 分类与视觉只保留黑白灰：底色卡片 + 1dp 描边，选中项「前景色填充 + 底色文字」反相，
 * 与顶部导航保持一致。平台壳负责在内容槽里放各自的页面（Android 复用既有资源页，
 * iOS 在数据层接入前展示空态骨架）。
 *
 * 注意：共享层不读 WindowInsets（iOS 上 systemBars/ime 未实现会抛 IrLinkageError），
 * 顶部/底部留白使用固定值。
 */
@Composable
fun ResourceCenterScreen(
    modifier: Modifier = Modifier,
    entries: List<ResourceEntry> = resourceEntries,
    content: @Composable (index: Int, entry: ResourceEntry) -> Unit
) {
    var selectedState by rememberSaveable { mutableIntStateOf(0) }
    // 分类列表由平台决定，切换列表（如 iOS 后续补上数据包/地图）时把选中项夹回合法范围
    val selected = selectedState.coerceIn(0, entries.lastIndex)

    Row(modifier = modifier.fillMaxSize()) {
        // 左栏：分类
        Column(
            modifier = Modifier
                .width(132.dp)
                .fillMaxHeight()
                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "资源中心",
                color = VerseColors.PcTextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)
            )
            entries.forEachIndexed { index, entry ->
                ResourceRailItem(
                    entry = entry,
                    active = selected == index,
                    onClick = { selectedState = index }
                )
            }
            Spacer(Modifier.height(8.dp))
            // 分隔线：把「下载类」与将来的收藏/历史留出位置（当前只做分隔，不放占位项）
            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(VerseColors.PcBorderSubtle)
            )
        }

        // 右栏：平台内容
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            content(selected, entries[selected])
        }
    }
}

@Composable
private fun ResourceRailItem(
    entry: ResourceEntry,
    active: Boolean,
    onClick: () -> Unit
) {
    val background = if (active) VerseColors.PcTextPrimary else Color.Transparent
    val foreground = if (active) VerseColors.PcBgPrimary else VerseColors.PcTextSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .then(
                if (active) Modifier
                else Modifier.border(1.dp, VerseColors.PcBorderSubtle, RoundedCornerShape(10.dp))
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(entry.icon, entry.label, Modifier.size(16.dp), tint = foreground)
        Text(
            text = entry.label,
            color = foreground,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
