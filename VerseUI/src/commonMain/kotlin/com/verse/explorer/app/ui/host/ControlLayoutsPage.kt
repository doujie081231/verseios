package com.verse.explorer.app.ui.host

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 触控布局页：列出已有布局文件，切换默认布局，并进入原生布局编辑器。
 * 布局文件由引擎保存在控制布局目录，拖动/缩放编辑复用紫水晶的编辑器。
 */
@Composable
fun VerseControlLayoutsPage(onBack: () -> Unit) {
    val service = VerseEngineSettingsProvider.service
    var layouts by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var current by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        layouts = runCatching { service?.controlLayouts() }.getOrNull() ?: emptyList()
        current = runCatching { service?.currentControlLayout() }.getOrNull()
    }

    LaunchedEffect(Unit) { refresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "触控布局",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = VerseColors.PcTextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "切换默认布局，或进入编辑器拖动按钮调整位置与大小",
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

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(layouts, key = { it.first }) { (file, label) ->
                val selected = file == current
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            service?.selectControlLayout(file)
                            message = "已切换到「$label」，下次进入游戏生效"
                            refresh()
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = VerseColors.PcBgCard
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                label,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VerseColors.PcTextPrimary
                            )
                            Text(
                                file,
                                fontSize = 11.sp,
                                color = VerseColors.PcTextMuted
                            )
                        }
                        if (selected) {
                            Text(
                                "当前",
                                fontSize = 11.sp,
                                color = VerseColors.PcGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = VerseColors.PcBgCard
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            if (layouts.isEmpty()) "暂未找到布局文件" else "编辑布局",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = VerseColors.PcTextPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "编辑器支持新增、拖动、缩放按钮；保存后可在上方切换为默认布局",
                            fontSize = 11.sp,
                            color = VerseColors.PcTextMuted
                        )
                        Spacer(Modifier.height(10.dp))
                        PcButton(
                            text = "打开布局编辑器",
                            onClick = {
                                service?.openCustomControls()
                                message = "保存并关闭编辑器后回到本页"
                            },
                            variant = PcButtonVariant.PRIMARY,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        message?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, fontSize = 12.sp, color = VerseColors.PcTextSecondary)
        }
    }
}
