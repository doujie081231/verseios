package com.verse.explorer.app.ui.host

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcDropdownRow
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 版本设置：为每个已安装版本单独指定渲染器（跟随全局 / 各渲染器实现）。
 * 选择结果由平台层保存，下次启动对应版本时生效。
 */
@Composable
fun VerseVersionSettingsPage(
    installedVersions: List<String>,
    onLaunch: (String) -> Unit,
    onBack: () -> Unit
) {
    val service = VerseEngineSettingsProvider.service
    val options = remember {
        listOf("" to "跟随全局设置") + (service?.rendererOptions() ?: emptyList())
    }
    var versionRenderers by remember {
        mutableStateOf(
            installedVersions.associateWith { id ->
                runCatching { service?.versionRenderer(id) }.getOrNull() ?: ""
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "版本设置",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = VerseColors.PcTextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "为不同版本指定渲染器；新版游戏建议自动，1.16 及更早建议 gl4es",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            }
            PcButton(
                text = "返回",
                onClick = onBack,
                variant = PcButtonVariant.OUTLINE
            )
        }
        Spacer(Modifier.height(16.dp))

        if (installedVersions.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = VerseColors.PcBgCard
            ) {
                Text(
                    "还没有已安装版本，请先到「资源 → 下载」安装一个版本",
                    fontSize = 12.sp,
                    color = VerseColors.PcTextMuted,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(installedVersions, key = { it }) { versionId ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = VerseColors.PcBgCard
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                versionId,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VerseColors.PcTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(10.dp))
                            PcDropdownRow(
                                "渲染器",
                                versionRenderers[versionId] ?: "",
                                options
                            ) { selected ->
                                versionRenderers = versionRenderers + (versionId to selected)
                                service?.setVersionRenderer(versionId, selected)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PcButton(
                                    text = "启动",
                                    onClick = { onLaunch(versionId) },
                                    variant = PcButtonVariant.PRIMARY
                                )
                                PcButton(
                                    text = "跟随全局",
                                    onClick = {
                                        versionRenderers = versionRenderers + (versionId to "")
                                        service?.setVersionRenderer(versionId, "")
                                    },
                                    variant = PcButtonVariant.OUTLINE
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
