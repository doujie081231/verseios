package com.verse.explorer.app.ui.host

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.VersePlatformServices
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcCard
import com.verse.explorer.app.ui.components.PcDropdownRow
import com.verse.explorer.app.ui.components.PcSliderRow
import com.verse.explorer.app.ui.components.PcSwitchRow
import com.verse.explorer.app.ui.theme.VerseColors

/**
 * 设置页：与 Android 相同的左侧 160dp 子页导航 + 右侧卡片布局，
 * 只保留 iOS 引擎实际支持的项（内存、分辨率、渲染器、控制、关于）。
 */
@Composable
fun VerseSettingsPage() {
    val service = VerseEngineSettingsProvider.service
    val pages = listOf("启动设置", "显示与性能", "控制", "关于")
    var page by remember { mutableIntStateOf(0) }
    var draft by remember {
        mutableStateOf(
            runCatching { service?.load() }.getOrNull() ?: VerseEngineSettings()
        )
    }
    var savedTip by remember { mutableStateOf<String?>(null) }
    var showControls by remember { mutableStateOf(false) }

    if (showControls) {
        VerseControlLayoutsPage(onBack = { showControls = false })
        return
    }

    fun save() {
        service?.save(draft)
        savedTip = "设置已保存，下次启动游戏生效"
    }

    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(160.dp)
                .fillMaxHeight()
                .background(VerseColors.PcBgSecondary)
                .verticalScroll(rememberScrollState())
                .padding(top = 56.dp, start = 8.dp, end = 8.dp)
        ) {
            pages.forEachIndexed { index, label ->
                val selected = page == index
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) VerseColors.PcAccent.copy(alpha = 0.1f) else Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clickable { page = index }
                ) {
                    Text(
                        label,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) VerseColors.PcAccent else VerseColors.PcTextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(VerseColors.PcBgPrimary),
            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    pages[page],
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerseColors.PcTextPrimary
                )
            }

            if (service == null) {
                item {
                    PcCard(title = "暂不可用") {
                        Text(
                            "当前平台暂未接入引擎设置",
                            fontSize = 12.sp,
                            color = VerseColors.PcTextMuted
                        )
                    }
                }
            } else when (page) {
                0 -> {
                    item {
                        PcCard(title = "Java 内存") {
                            val range = service.memoryRangeMb()
                            PcSliderRow(
                                label = "最大内存",
                                value = draft.memoryMb,
                                valueRange = range,
                                suffix = " MB",
                                description = "分配过多可能被系统回收，建议 1024-2048MB"
                            ) { draft = draft.copy(memoryMb = it) }
                        }
                    }
                    item {
                        PcCard(title = "Java 运行时") {
                            val runtimes = service.javaRuntimes()
                            if (runtimes.isEmpty()) {
                                Text(
                                    "使用内置运行时（Java 8 / 17 / 21 / 25 自动选择）",
                                    fontSize = 12.sp,
                                    color = VerseColors.PcTextMuted
                                )
                            } else {
                                runtimes.forEach { (_, label) ->
                                    Text(
                                        label,
                                        fontSize = 13.sp,
                                        color = VerseColors.PcTextSecondary,
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        PcCard(title = "画面") {
                            PcSliderRow(
                                label = "渲染分辨率",
                                value = draft.resolutionPercent,
                                valueRange = 25..150,
                                suffix = "%",
                                description = "降低比例可缓解卡顿，100% 为原生分辨率"
                            ) { draft = draft.copy(resolutionPercent = it) }
                            PcDropdownRow(
                                "渲染器",
                                draft.renderer,
                                service.rendererOptions()
                            ) { draft = draft.copy(renderer = it) }
                        }
                    }
                    item {
                        PcCard(title = "性能") {
                            PcSwitchRow(
                                "高刷新率",
                                "允许游戏以设备最高刷新率渲染",
                                draft.maxFramerate
                            ) { draft = draft.copy(maxFramerate = it) }
                            PcSwitchRow(
                                "性能悬浮窗",
                                "游戏内显示帧率与内存占用",
                                draft.performanceHud
                            ) { draft = draft.copy(performanceHud = it) }
                            PcSwitchRow(
                                "输出调试日志",
                                "记录详细日志，便于排查启动问题",
                                draft.debugLogging
                            ) { draft = draft.copy(debugLogging = it) }
                            PcSwitchRow(
                                "无 JIT 解释执行",
                                "不依赖调试器直接启动（速度很慢，仅用于无法开启 JIT 时）",
                                draft.noJit
                            ) { draft = draft.copy(noJit = it) }
                        }
                    }
                }
                2 -> {
                    item {
                        PcCard(title = "触控布局") {
                            Text(
                                "打开原生布局编辑器，拖动按钮调整位置与大小；保存后作为默认触控布局",
                                fontSize = 12.sp,
                                color = VerseColors.PcTextMuted
                            )
                            Spacer(Modifier.height(10.dp))
                            PcButton(
                                text = "管理触控布局",
                                onClick = { showControls = true },
                                variant = PcButtonVariant.OUTLINE,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    item {
                        PcCard(title = "控制") {
                            PcSwitchRow(
                                "手势鼠标",
                                "双指手势控制视角与点击",
                                draft.gestureMouse
                            ) { draft = draft.copy(gestureMouse = it) }
                            PcSwitchRow(
                                "陀螺仪视角",
                                "使用陀螺仪转动视角",
                                draft.gyroscope
                            ) { draft = draft.copy(gyroscope = it) }
                        }
                    }
                }
                else -> {
                    item {
                        PcCard(title = "版本信息") {
                            Text(
                                "Verse Explorer X for iOS",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VerseColors.PcTextPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "版本 v${VersePlatformServices.versionName} (${VersePlatformServices.versionCode})",
                                fontSize = 12.sp,
                                color = VerseColors.PcTextSecondary
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "引擎：紫水晶启动器（Amethyst）核心，UI 与 Android 端保持一致",
                                fontSize = 12.sp,
                                color = VerseColors.PcTextMuted
                            )
                        }
                    }
                    item {
                        PcCard(title = "帮助") {
                            Text(
                                "启动失败时可在「反馈」页查看运行日志",
                                fontSize = 12.sp,
                                color = VerseColors.PcTextMuted
                            )
                            Spacer(Modifier.height(10.dp))
                            PcButton(
                                text = "打开项目主页",
                                onClick = {
                                    com.verse.explorer.app.ui.openExternalUrl(
                                        "https://github.com/doujie081231/verseios"
                                    )
                                },
                                variant = PcButtonVariant.OUTLINE,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (page != 3) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PcButton(
                            text = "恢复默认",
                            onClick = {
                                draft = service?.defaultSettings() ?: VerseEngineSettings()
                                savedTip = null
                            },
                            variant = PcButtonVariant.OUTLINE
                        )
                        Spacer(Modifier.weight(1f))
                        PcButton(
                            text = "保存设置",
                            onClick = { save() },
                            variant = PcButtonVariant.PRIMARY
                        )
                    }
                }
            }
            savedTip?.let {
                item {
                    Text(it, fontSize = 12.sp, color = VerseColors.PcGreen)
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}
