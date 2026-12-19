package com.verse.explorer.app.ui.host

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.AssetIconCache
import com.verse.explorer.app.ui.openExternalUrl
import com.verse.explorer.app.ui.theme.VerseColors

/** Horizon 官方项目主页（详情卡里的「项目主页」链接） */
private const val HorizonSiteUrl = "https://playhorizon.dev/"

/**
 * 「Rust 版」页签（对齐 Android 的 HorizonScreen）：
 * 只放一张 26.3 的版本卡片 + 说明卡，卡片样式与下载页的版本行一致，
 * 这样它在版本列表里看起来就是「一个版本」而不是另一种东西。
 *
 * 引擎（Horizon 原生移植）在 iOS 尚未内置：卡片按 Android 的「引擎缺失」分支降级，
 * 右侧动作置灰，说明卡补一句提示；引擎注册到 [VerseHorizonProvider] 后自动变为可下载。
 */
@Composable
fun VerseHorizonPage(modifier: Modifier = Modifier) {
    val service = VerseHorizonProvider.service
    val engineVersion = service?.engineVersion().orEmpty()
    val engineOk = engineVersion.isNotBlank()

    var installed by remember(engineVersion) { mutableStateOf(service?.isInstalled() == true) }
    var preparing by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(-1f) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Rust 版 · Horizon（Java 26.3 原生重写）",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
        }

        Spacer(Modifier.height(6.dp))

        HorizonVersionCard(
            installed = installed,
            engineOk = engineOk,
            engineVersion = engineVersion,
            preparing = preparing,
            onClick = {
                if (!engineOk || preparing) return@HorizonVersionCard
                if (installed) {
                    service?.launch()
                    return@HorizonVersionCard
                }
                preparing = true
                message = null
                stage = "正在准备..."
                progress = -1f
                service?.install(
                    onStage = { text, value ->
                        stage = text
                        progress = value
                    },
                    onResult = { ok, error ->
                        preparing = false
                        installed = ok
                        message = if (ok) null else error
                    }
                )
            }
        )

        if (preparing) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = VerseColors.PcBgTertiary
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = stage.ifBlank { "正在准备..." },
                        fontSize = 11.sp,
                        color = VerseColors.PcTextSecondary
                    )
                    Spacer(Modifier.height(6.dp))
                    if (progress < 0f) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = VerseColors.RustBlue,
                            trackColor = VerseColors.PcBorder
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = VerseColors.RustBlue,
                            trackColor = VerseColors.PcBorder
                        )
                    }
                }
            }
        }

        message?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, fontSize = 11.sp, color = VerseColors.PcRed)
        }

        Spacer(Modifier.height(10.dp))

        HorizonNoticeCard(engineOk = engineOk)
    }
}

/**
 * 26.3 版本卡片：与下载页版本行同一套尺寸与配色。
 *
 * 一行布局：36dp 图标块（绿底 + 草方块）/ 名称 + Rust 标签 + 说明 / 右侧状态。
 */
@Composable
private fun HorizonVersionCard(
    installed: Boolean,
    engineOk: Boolean,
    engineVersion: String,
    preparing: Boolean,
    onClick: () -> Unit
) {
    val iconBitmap = remember { AssetIconCache.get("icons/version_icon_grass.png") }
    val badgeColor = VerseColors.RustBlue

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = engineOk && !preparing, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = VerseColors.PcBgCard,
        border = BorderStroke(1.5.dp, VerseColors.RustBlue)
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
                    .background(VerseColors.PcGreen.copy(alpha = 0.15f)),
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
            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "26.3",
                    color = VerseColors.PcTextPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = badgeColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = "Rust",
                            fontSize = 9.sp,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            !engineOk -> "引擎缺失：iOS 端暂未内置 Rust 引擎"
                            preparing -> "正在准备派生数据与游戏文件"
                            installed -> "已安装 · 引擎 ${engineVersion.ifBlank { "?" }}"
                            else -> "Horizon 原生重写 · 首次准备约 700MB"
                        },
                        color = VerseColors.PcTextMuted,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            when {
                !engineOk -> Text(
                    text = "不可用",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = VerseColors.PcTextMuted
                )
                preparing -> Text(
                    text = "准备中",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = VerseColors.PcTextMuted
                )
                installed -> Text(
                    text = "已安装",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = VerseColors.PcTextMuted
                )
                else -> Text(
                    text = "下载",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcBgPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(VerseColors.PcTextPrimary)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}

/** 合规与预期说明：非官方项目、需要正版账号、Java 模组不运行 */
@Composable
private fun HorizonNoticeCard(engineOk: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(VerseColors.PcBgTertiary.copy(alpha = 0.6f))
            .border(1.dp, VerseColors.PcBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = "什么是 Rust 版？",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = VerseColors.PcTextPrimary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Horizon 是社区用 Rust 从零重写的 Minecraft Java 26.3（非官方、与 Mojang/微软无关）。" +
                "首次进入需要准备设备上的 26.3 数据（启动器内自动完成），单人不需要账号，" +
                "加入验证账号的服务器需要 Java Edition 正版。Fabric / Forge 模组不支持。" +
                if (engineOk) "" else "iOS 端要等引擎随包内置后才能下载与启动。",
            fontSize = 10.sp,
            color = VerseColors.PcTextSecondary
        )
        Spacer(Modifier.height(6.dp))
        Row {
            Text(
                text = "项目主页",
                fontSize = 10.sp,
                color = VerseColors.PcAccent,
                modifier = Modifier.clickable { openExternalUrl(HorizonSiteUrl) }
            )
        }
    }
}
