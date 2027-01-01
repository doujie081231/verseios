package com.verse.explorer.app.ui.host

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcCard
import com.verse.explorer.app.ui.components.PcDropdownRow
import com.verse.explorer.app.ui.components.PcSwitchRow
import com.verse.explorer.app.ui.components.PcTextInput
import com.verse.explorer.app.ui.components.PcTextInputRow
import com.verse.explorer.app.ui.theme.VerseColors

/** 已迁移到共享层的子页标题（按左栏顺序；未迁移的子页暂不出现在共享页里） */
private val launcherSettingsPages = listOf("启动设置")

/**
 * 启动器设置页（安卓原版 6 个子页中的「启动设置」已迁移）：
 * 左栏 160dp 子页导航 + 右侧卡片列表，字段与文案与安卓 `SettingsScreen` 逐条对应。
 *
 * 平台能力（渲染器插件导入、游戏目录迁移、Java 管理页跳转）由 [VerseSettingsProvider] 提供，
 * 未接入的平台对应入口不出现。
 */
@Composable
fun VerseLauncherSettingsPage(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val service = VerseSettingsProvider.service
    var page by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf(service?.load() ?: VerseSettingsUi()) }
    var rendererOptions by remember { mutableStateOf(service?.rendererOptions().orEmpty()) }

    fun update(transform: (VerseSettingsUi) -> VerseSettingsUi) {
        val next = transform(draft)
        draft = next
        service?.save(next)
    }

    Row(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(160.dp)
                .fillMaxHeight()
                .background(VerseColors.PcBgSecondary)
                .verticalScroll(rememberScrollState())
                .padding(top = 56.dp, start = 8.dp, end = 8.dp)
        ) {
            launcherSettingsPages.forEachIndexed { index, label ->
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
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (page) {
                0 -> launchSettingsItems(service, draft, rendererOptions, ::update) {
                    rendererOptions = service?.rendererOptions().orEmpty()
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** 「启动设置」子页的卡片序列（顺序与原版一致：启动选项 → 视频设置 → Java 设置 → 启动方式） */
private fun androidx.compose.foundation.lazy.LazyListScope.launchSettingsItems(
    service: VerseSettingsService?,
    draft: VerseSettingsUi,
    rendererOptions: List<Pair<String, String>>,
    update: ((VerseSettingsUi) -> VerseSettingsUi) -> Unit,
    onPluginImported: () -> Unit
) {
    item {
        PcCard(title = "启动选项") {
            PcSwitchRow(
                "忽略刘海屏（全屏）",
                "忽略屏幕刘海区域全屏显示；关闭时游戏画面避让刘海缩小",
                draft.ignoreNotch
            ) { on -> update { it.copy(ignoreNotch = on) } }

            // 原版：VerseX 渲染器开发中，开关置灰禁用（保留设置存储）
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("VerseX 渲染器", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = VerseColors.PcTextMuted)
                    Text("暂不可用", fontSize = 12.sp, color = VerseColors.PcTextMuted)
                }
                androidx.compose.material3.Switch(
                    checked = draft.versexRenderer,
                    onCheckedChange = null,
                    enabled = false,
                    colors = androidx.compose.material3.SwitchDefaults.colors(
                        checkedTrackColor = VerseColors.PcAccent.copy(alpha = 0.4f),
                        uncheckedTrackColor = VerseColors.PcBgTertiary
                    )
                )
            }
            PcSwitchRow("VerseX Pipeline 缓存", "缓存已编译的渲染管线对象，消除世界加载/切场景编译卡顿", draft.versexPipelineCache) { on ->
                update { it.copy(versexPipelineCache = on) }
            }
            PcDropdownRow(
                "图形 API",
                draft.graphicsBackend,
                listOf(
                    "default" to "自动（默认）",
                    "opengl" to "OpenGL",
                    "vulkan" to "Vulkan"
                )
            ) { v -> update { it.copy(graphicsBackend = v) } }
            PcDropdownRow(
                "Vulkan 驱动器",
                draft.vkDriver,
                listOf(
                    "system" to "系统驱动",
                    "turnip" to "Turnip（Adreno 专用）"
                )
            ) { v -> update { it.copy(vkDriver = v) } }
            PcSwitchRow("不检查游戏完整性", "跳过启动前的游戏文件完整性检查以加快启动", draft.notCheckGame) { on ->
                update { it.copy(notCheckGame = on) }
            }
            PcSwitchRow("输出调试日志", "游戏内输出详细调试日志，便于排查问题", draft.debugLog) { on ->
                update { it.copy(debugLog = on) }
            }
            PcSwitchRow("请求麦克风权限", "启动游戏时请求麦克风权限（用于语音聊天模组）", draft.requestMicPermission) { on ->
                update { it.copy(requestMicPermission = on) }
            }
            PcSwitchRow("显示快照版本", "在版本列表中显示快照版本", draft.showSnapshots) { on ->
                update { it.copy(showSnapshots = on) }
            }
            PcDropdownRow(
                "启动器可见性",
                draft.launcherVisibility,
                listOf(
                    "keep" to "始终可见",
                    "hide" to "启动后隐藏",
                    "close" to "启动后关闭"
                )
            ) { v -> update { it.copy(launcherVisibility = v) } }
            Spacer(Modifier.height(8.dp))
            PcTextInputRow("游戏窗口标题", draft.windowTitle, "Minecraft") { v ->
                update { it.copy(windowTitle = v) }
            }
            PcSwitchRow("保持屏幕常亮", "游戏运行时保持屏幕常亮", draft.keepScreenOn) { on ->
                update { it.copy(keepScreenOn = on) }
            }
            PcSwitchRow("显示 FPS", "运行时显示帧率信息", draft.showFps) { on ->
                update { it.copy(showFps = on) }
            }
            PcSwitchRow("自动设置为中文", "启动游戏时自动将游戏语言设置为简体中文", draft.autoSetChinese) { on ->
                update { it.copy(autoSetChinese = on) }
            }
            PcSwitchRow("全屏启动", "启动游戏时自动全屏", draft.fullscreen) { on ->
                update { it.copy(fullscreen = on) }
            }
            PcSwitchRow(
                "启动器全屏",
                "启动器沉浸式全屏（隐藏状态栏与导航栏）；刘海区域是否延伸由上方「忽略刘海屏」单独决定",
                draft.launcherFullScreen
            ) { on -> update { it.copy(launcherFullScreen = on) } }

            Spacer(Modifier.height(8.dp))
            GameDirSection(service)
        }
    }

    item {
        PcCard(title = "视频设置") {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    "游戏分辨率",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NumberField(
                        label = "宽度",
                        value = draft.gameWidth,
                        modifier = Modifier.weight(1f)
                    ) { v -> update { it.copy(gameWidth = v) } }
                    NumberField(
                        label = "高度",
                        value = draft.gameHeight,
                        modifier = Modifier.weight(1f)
                    ) { v -> update { it.copy(gameHeight = v) } }
                }
                Spacer(Modifier.height(12.dp))
                // 预设分辨率：与原版一致，仅把宽高填进输入框
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple("480p", "854", "480"),
                        Triple("720p", "1280", "720"),
                        Triple("1080p", "1920", "1080")
                    ).forEach { (label, w, h) ->
                        val active = draft.gameWidth == w && draft.gameHeight == h
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) VerseColors.PcAccent else VerseColors.PcBgTertiary,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (active) VerseColors.PcAccent else VerseColors.PcBorder
                            ),
                            modifier = Modifier.clickable {
                                update { it.copy(gameWidth = w, gameHeight = h) }
                            }
                        ) {
                            Text(
                                label,
                                fontSize = 11.sp,
                                color = if (active) VerseColors.PcAccentText else VerseColors.PcTextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "渲染分辨率比例",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(6.dp))
                val scaleOptions = listOf(100, 85, 70, 55)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    scaleOptions.forEach { v ->
                        val active = draft.renderScalePercent == v
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) VerseColors.PcAccent else VerseColors.PcBgTertiary,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (active) VerseColors.PcAccent else VerseColors.PcBorder
                            ),
                            modifier = Modifier.clickable { update { it.copy(renderScalePercent = v) } }
                        ) {
                            Text(
                                "$v%",
                                fontSize = 11.sp,
                                color = if (active) VerseColors.PcAccentText else VerseColors.PcTextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(8.dp))
            PcDropdownRow("渲染器", draft.renderer, rendererOptions) { v ->
                update { it.copy(renderer = v) }
            }
            if (service?.supportsRendererPluginImport() == true) {
                Spacer(Modifier.height(8.dp))
                var pluginMessage by remember { mutableStateOf<String?>(null) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            service.importRendererPlugin { ok, message ->
                                pluginMessage = if (ok) "插件已导入" else (message ?: "导入失败")
                                if (ok) onPluginImported()
                            }
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "导入渲染器插件",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = VerseColors.PcTextPrimary
                        )
                        Text(
                            "选择已下载的插件 APK 安装，安装完成后自动识别并出现在上方列表",
                            fontSize = 11.sp,
                            color = VerseColors.PcTextSecondary
                        )
                        pluginMessage?.let {
                            Text(it, fontSize = 11.sp, color = VerseColors.PcTextMuted)
                        }
                    }
                    Text("导入", fontSize = 12.sp, color = VerseColors.PcAccent)
                }
            }
        }
    }

    item {
        PcCard(title = "Java 设置") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { service?.openJavaSettings() }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Java 运行时管理",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = VerseColors.PcTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text("安装 / 默认版本", fontSize = 11.sp, color = VerseColors.PcTextMuted)
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = VerseColors.PcTextMuted
                )
            }
            HorizontalDivider(color = VerseColors.PcBorder, thickness = 1.dp)
            Spacer(Modifier.height(6.dp))
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    "内存分配",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "最大内存: ${draft.maxMemoryMb.toInt() / 1024}GB",
                    fontSize = 11.sp,
                    color = VerseColors.PcTextMuted
                )
                Slider(
                    value = draft.maxMemoryMb,
                    onValueChange = { v -> update { it.copy(maxMemoryMb = v) } },
                    valueRange = 2048f..12288f,
                    colors = SliderDefaults.colors(
                        thumbColor = VerseColors.PcAccent,
                        activeTrackColor = VerseColors.PcAccent,
                        inactiveTrackColor = VerseColors.PcBgTertiary
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("2GB", fontSize = 11.sp, color = VerseColors.PcTextMuted)
                    Text(
                        "${draft.maxMemoryMb.toInt() / 1024}GB",
                        fontSize = 13.sp,
                        color = VerseColors.PcAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("12GB", fontSize = 11.sp, color = VerseColors.PcTextMuted)
                }
            }
            Spacer(Modifier.height(8.dp))
            PcDropdownRow(
                "Java 版本",
                draft.javaVersion,
                listOf(
                    "8" to "Java 8",
                    "17" to "Java 17",
                    "21" to "Java 21",
                    "25" to "Java 25"
                )
            ) { v -> update { it.copy(javaVersion = v) } }
            PcDropdownRow(
                "GC 类型",
                draft.gcType,
                listOf(
                    "G1GC" to "G1GC",
                    "ZGC" to "ZGC",
                    "ParallelGC" to "ParallelGC"
                )
            ) { v -> update { it.copy(gcType = v) } }
            Spacer(Modifier.height(8.dp))
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "JVM 参数",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = VerseColors.PcTextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    PcButton(
                        text = "恢复默认",
                        onClick = { update { it.copy(customJvmArgs = "") } },
                        variant = PcButtonVariant.OUTLINE
                    )
                }
                Spacer(Modifier.height(6.dp))
                PcTextInput(
                    value = draft.customJvmArgs,
                    onValueChange = { v -> update { it.copy(customJvmArgs = v) } },
                    placeholder = "-Xmx6G -Xms4G",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    item {
        PcCard(title = "启动方式") {
            PcDropdownRow(
                "启动方式",
                draft.launchMethod,
                listOf(
                    "pojav" to "Pojav",
                    "boat" to "Boat"
                )
            ) { v -> update { it.copy(launchMethod = v) } }
            PcDropdownRow(
                "下载源",
                draft.downloadSource,
                listOf(
                    "bmclapi" to "BMCLAPI",
                    "official" to "官方源",
                    "mojang" to "Mojang"
                )
            ) { v -> update { it.copy(downloadSource = v) } }
        }
    }
}

/** 游戏目录：路径 / 可访问性提示 / 迁移到可访问目录（带进度） */
@Composable
private fun GameDirSection(service: VerseSettingsService?) {
    val dir = remember(service) { service?.gameDir() ?: VerseGameDirUi() }
    var migrating by remember { mutableStateOf(false) }
    var progressText by remember { mutableStateOf<String?>(null) }
    var percent by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            "游戏目录",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = VerseColors.PcTextPrimary
        )
        Spacer(Modifier.height(2.dp))
        Text(dir.path, fontSize = 11.sp, color = VerseColors.PcTextMuted, lineHeight = 15.sp)
        Spacer(Modifier.height(4.dp))
        if (dir.hint.isNotBlank()) {
            Text(dir.hint, fontSize = 11.sp, color = VerseColors.PcTextMuted, lineHeight = 15.sp)
        }

        if (migrating) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(VerseColors.PcBgTertiary)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(percent / 100f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(VerseColors.PcAccent)
                )
            }
            progressText?.let {
                Spacer(Modifier.height(4.dp))
                Text(
                    it,
                    fontSize = 10.sp,
                    color = VerseColors.PcTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("迁移期间请保持前台，游戏目录较大时需要几分钟", fontSize = 10.sp, color = VerseColors.PcTextMuted)
            }
        }

        message?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, fontSize = 11.sp, color = VerseColors.PcTextSecondary, lineHeight = 15.sp)
        }

        if (!dir.accessible && service?.supportsGameDirMigration() == true) {
            Spacer(Modifier.height(10.dp))
            PcButton(
                text = if (migrating) "迁移中…" else "迁移到可访问目录",
                onClick = {
                    if (migrating) return@PcButton
                    migrating = true
                    message = null
                    service.migrateGameDir(
                        onProgress = { p, copied, total, name ->
                            percent = p.coerceIn(0, 100)
                            progressText = "$p% · $copied/$total 个文件 · $name"
                        },
                        onResult = { ok, err ->
                            migrating = false
                            message = if (ok) "迁移完成，游戏目录已切换到可访问目录" else (err ?: "迁移失败")
                        }
                    )
                },
                variant = PcButtonVariant.PRIMARY
            )
        }
    }
}

/** 数字输入框（宽/高），与原版一致只收数字键盘 */
@Composable
private fun NumberField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedBorderColor = VerseColors.PcAccent.copy(alpha = 0.4f),
            unfocusedBorderColor = VerseColors.PcBorder,
            focusedContainerColor = VerseColors.PcBgTertiary,
            unfocusedContainerColor = VerseColors.PcBgTertiary,
            focusedTextColor = VerseColors.PcTextPrimary,
            unfocusedTextColor = VerseColors.PcTextPrimary,
            cursorColor = VerseColors.PcAccent
        ),
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
    )
}

/** 数字输入框（宽/高），与原版一致只收数字键盘 */
