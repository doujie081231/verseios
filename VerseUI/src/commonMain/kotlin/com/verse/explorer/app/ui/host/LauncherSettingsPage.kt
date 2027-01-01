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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.verse.explorer.app.ui.VersePlatformServices
import com.verse.explorer.app.ui.openExternalUrl
import kotlinx.coroutines.launch
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcCard
import com.verse.explorer.app.ui.components.PcDropdownRow
import com.verse.explorer.app.ui.components.PcSliderRow
import com.verse.explorer.app.ui.components.PcSwitchRow
import com.verse.explorer.app.ui.components.PcTextInput
import com.verse.explorer.app.ui.components.PcTextInputRow
import com.verse.explorer.app.ui.theme.VerseColors

/** 已迁移到共享层的子页标题（按左栏顺序；未迁移的子页暂不出现在共享页里） */
private val launcherSettingsPages =
    listOf("启动设置", "个性化", "触控布局", "控制设置", "手柄设置", "关于")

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
    modifier: Modifier = Modifier,
    /** 布局仓库（远端市场）暂由平台提供；回调用于下载完成后刷新本地列表 */
    repoContent: (@Composable (onLayoutsChanged: () -> Unit) -> Unit)? = null,
    /** 鼠标指针外形（含自定义图片导入）暂由平台提供 */
    pointerContent: (@Composable () -> Unit)? = null,
    /** 致谢 / 开源许可 / 安装包校验等纯展示内容由平台提供 */
    aboutContent: (@Composable () -> Unit)? = null
) {
    val service = VerseSettingsProvider.service
    var page by remember { mutableIntStateOf(0) }
    var draft by remember { mutableStateOf(service?.load() ?: VerseSettingsUi()) }
    var rendererOptions by remember { mutableStateOf(service?.rendererOptions().orEmpty()) }
    var controlLayouts by remember {
        mutableStateOf(VerseControlLayoutsProvider.service?.layouts().orEmpty())
    }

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
                1 -> personalizationItems(VersePersonalizationProvider.service)
                2 -> {
                    // 本地布局列表状态提到页级：布局仓库下载完成后需要刷新它
                    val reloadLayouts = {
                        controlLayouts = VerseControlLayoutsProvider.service?.layouts().orEmpty()
                    }
                    controlLayoutItems(controlLayouts, reloadLayouts)
                    if (repoContent != null) {
                        item { repoContent(reloadLayouts) }
                    }
                }
                3 -> {
                    controlSettingsItems(pointerContent)
                }
                4 -> gamepadItems()
                else -> {
                    aboutItems(service, draft, ::update)
                    if (aboutContent != null) {
                        item { aboutContent() }
                    }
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

/**
 * 「个性化」子页：主题外观 / 界面效果 / 主页布局 / 背景设置。
 * 取值与操作全部来自 [VersePersonalizationProvider]；未接入的平台只显示空状态。
 */
private fun androidx.compose.foundation.lazy.LazyListScope.personalizationItems(
    service: VersePersonalizationService?
) {
    item {
        var state by remember(service) { mutableStateOf(service?.load() ?: VersePersonalizationUi()) }
        var showPicker by remember { mutableStateOf(false) }

        fun apply(transform: (VersePersonalizationUi) -> VersePersonalizationUi) {
            state = transform(state)
        }

        val themeOptions = remember(service) { service?.themeOptions().orEmpty() }
        val customThemeKey = themeOptions.firstOrNull { it.key.endsWith("CUSTOM") }?.key.orEmpty()
        val darkKey = themeOptions.firstOrNull { it.key.endsWith("DARK") }?.key.orEmpty()
        val lightKey = themeOptions.firstOrNull { it.key.endsWith("LIGHT") }?.key.orEmpty()

        PcCard(title = "主题外观") {
            Text(
                "主题颜色",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = VerseColors.PcTextSecondary
            )
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                themeOptions.chunked(4).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { option ->
                            ThemeColorOption(
                                label = option.label,
                                color = Color(option.colorArgb),
                                selected = state.colorTheme == option.key,
                                modifier = Modifier.weight(1f)
                            ) {
                                service?.applyColorTheme(option.key)
                                apply { it.copy(colorTheme = option.key) }
                                if (option.key == customThemeKey) showPicker = true
                            }
                        }
                        // 末行不足 4 个时补空位，保持色块等宽
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            if (state.colorTheme == customThemeKey && customThemeKey.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                PcDropdownRow(
                    "配色风格",
                    state.paletteStyle,
                    service?.paletteStyles().orEmpty()
                ) { key ->
                    service?.applyPaletteStyle(key)
                    apply { it.copy(paletteStyle = key) }
                }
            }

            // 黑白主题下保留「自定义强调色」覆盖（与原版一致）
            if (state.colorTheme == darkKey || state.colorTheme == lightKey) {
                Spacer(Modifier.height(10.dp))
                PcButton(
                    text = "自定义强调色",
                    onClick = { showPicker = true },
                    variant = PcButtonVariant.OUTLINE
                )
                if (state.customAccentArgb != null) {
                    Spacer(Modifier.height(10.dp))
                    PcButton(
                        text = "恢复默认强调色",
                        onClick = {
                            service?.clearCustomAccent()
                            apply { it.copy(customAccentArgb = null) }
                        },
                        variant = PcButtonVariant.OUTLINE
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            PcDropdownRow(
                "主题明暗",
                state.darkMode,
                service?.darkModes().orEmpty()
            ) { key ->
                service?.applyDarkMode(key)
                apply { it.copy(darkMode = key) }
            }
        }

        if (showPicker) {
            ColorPickerDialog(
                initialArgb = state.customAccentArgb ?: 0xFF7C4DFF,
                onDismiss = { showPicker = false },
                onConfirm = { argb ->
                    service?.applyCustomAccent(argb)
                    apply { it.copy(customAccentArgb = argb) }
                    showPicker = false
                }
            )
        }
    }

    item {
        var state by remember { mutableStateOf(VersePersonalizationProvider.service?.load() ?: VersePersonalizationUi()) }
        val service = VersePersonalizationProvider.service
        PcCard(title = "界面效果") {
            com.verse.explorer.app.ui.components.ProgressStylePicker()
            PcDropdownRow(
                "页面切换动画",
                state.pageAnimStyle,
                service?.pageAnimStyles().orEmpty()
            ) { key ->
                service?.applyPageAnimStyle(key)
                state = state.copy(pageAnimStyle = key)
            }
            val speedOptions = service?.pageAnimSpeeds().orEmpty()
            PcDropdownRow(
                "页面切换速度",
                state.pageAnimSpeed.toString().substringBefore(".0"),
                speedOptions
            ) { key ->
                key.toFloatOrNull()?.let { v ->
                    service?.applyPageAnimSpeed(v)
                    state = state.copy(pageAnimSpeed = v)
                }
            }
            Text(
                "顶部导航：固定停靠在右上角，选中项显示名称。下载已并入「资源」，" +
                    "左侧分类切换版本 / 整合包 / 模组 / 材质包 / 光影。",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
        }
    }

    item {
        PcCard(title = "主页布局") {
            Text(
                "主页卡片支持长按拖动与缩放，位置会自动保存；排乱了可以在这里恢复默认布局",
                fontSize = 12.sp,
                color = VerseColors.PcTextMuted
            )
            Spacer(Modifier.height(10.dp))
            var resetTip by remember { mutableStateOf<String?>(null) }
            PcButton(
                text = "重置主页布局",
                onClick = {
                    com.verse.explorer.app.ui.home.HomeGridStore.requestReset()
                    resetTip = "主页布局已重置为默认"
                },
                variant = PcButtonVariant.OUTLINE
            )
            resetTip?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, fontSize = 11.sp, color = VerseColors.PcGreen)
            }
        }
    }

    item {
        val service = VersePersonalizationProvider.service
        var state by remember(service) { mutableStateOf(service?.load() ?: VersePersonalizationUi()) }
        var tip by remember { mutableStateOf<String?>(null) }

        PcCard(title = "背景设置") {
            Text(
                "背景风格",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = VerseColors.PcTextSecondary
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BackgroundStyleOption("无背景", state.backgroundStyle == "none") {
                    service?.setBackgroundStyle("none")
                    state = state.copy(backgroundStyle = "none", backgroundValid = false)
                }
                BackgroundStyleOption("图片背景", state.backgroundStyle == "image") {
                    if (!state.hasBackgroundImage) {
                        service?.importBackground("image") { ok, msg ->
                            tip = if (ok) "背景图片已导入" else (msg ?: "背景图片导入失败")
                            state = service.load()
                        }
                    } else {
                        service?.setBackgroundStyle("image")
                        state = state.copy(backgroundStyle = "image", backgroundValid = true)
                    }
                }
                BackgroundStyleOption("视频背景", state.backgroundStyle == "video") {
                    if (!state.hasBackgroundVideo) {
                        service?.importBackground("video") { ok, msg ->
                            tip = if (ok) "背景视频已导入" else (msg ?: "背景视频导入失败")
                            state = service.load()
                        }
                    } else {
                        service?.setBackgroundStyle("video")
                        state = state.copy(backgroundStyle = "video", backgroundValid = true)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PcButton(
                    text = "导入图片",
                    onClick = {
                        service?.importBackground("image") { ok, msg ->
                            tip = if (ok) "背景图片已导入" else (msg ?: "背景图片导入失败")
                            state = service.load()
                        }
                    },
                    variant = PcButtonVariant.OUTLINE,
                    modifier = Modifier.weight(1f)
                )
                PcButton(
                    text = "导入视频",
                    onClick = {
                        service?.importBackground("video") { ok, msg ->
                            tip = if (ok) "背景视频已导入" else (msg ?: "背景视频导入失败")
                            state = service.load()
                        }
                    },
                    variant = PcButtonVariant.OUTLINE,
                    modifier = Modifier.weight(1f)
                )
            }

            tip?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, fontSize = 11.sp, color = VerseColors.PcTextSecondary)
            }

            Spacer(Modifier.height(12.dp))
            PercentSlider(
                label = "背景透明度",
                value = state.backgroundOpacity,
                enabled = true
            ) { v ->
                service?.setBackgroundOpacity(v)
                state = state.copy(backgroundOpacity = v)
            }

            PercentSlider(
                label = "背景模糊",
                value = state.backgroundBlur,
                max = 40,
                suffix = "Dp",
                enabled = state.backgroundValid
            ) { v ->
                service?.setBackgroundBlur(v)
                state = state.copy(backgroundBlur = v)
            }

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(
                    "模糊类型",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = VerseColors.PcTextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PcButton(
                        text = "背景模糊",
                        onClick = {
                            service?.setBackgroundBlurType("background")
                            state = state.copy(backgroundBlurType = "background")
                        },
                        variant = if (state.backgroundBlurType == "background") PcButtonVariant.PRIMARY
                        else PcButtonVariant.SECONDARY,
                        enabled = state.backgroundValid,
                        modifier = Modifier.weight(1f)
                    )
                    PcButton(
                        text = "前景毛玻璃",
                        onClick = {
                            service?.setBackgroundBlurType("foreground")
                            state = state.copy(backgroundBlurType = "foreground")
                        },
                        variant = if (state.backgroundBlurType == "foreground") PcButtonVariant.PRIMARY
                        else PcButtonVariant.SECONDARY,
                        enabled = state.backgroundValid,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (state.backgroundStyle == "video") {
                PercentSlider(
                    label = "视频音量",
                    value = state.videoVolume,
                    enabled = true
                ) { v ->
                    service?.setVideoVolume(v)
                    state = state.copy(videoVolume = v)
                }
            }

            Spacer(Modifier.height(8.dp))
            PcButton(
                text = "移除背景",
                onClick = {
                    service?.clearBackground()
                    state = service?.load() ?: state
                },
                variant = PcButtonVariant.OUTLINE
            )
        }
    }
}

/**
 * 「触控布局」子页的本地布局管理：列表 + 设为默认 + 删除 + 导入。
 * 布局仓库（远端市场）由平台通过 [VerseLauncherSettingsPage] 的 repoContent 插槽提供。
 */
private fun androidx.compose.foundation.lazy.LazyListScope.controlLayoutItems(
    layouts: List<VerseControlLayoutUi>,
    reload: () -> Unit
) {
    item {
        val service = VerseControlLayoutsProvider.service
        var tip by remember { mutableStateOf<String?>(null) }
        var deleteTarget by remember { mutableStateOf<VerseControlLayoutUi?>(null) }
        var detailTarget by remember { mutableStateOf<VerseControlLayoutUi?>(null) }

        PcCard(title = "本地布局") {
            if (layouts.isEmpty()) {
                Text(
                    "还没有导入布局，点下方「导入布局」选择 .json 布局文件",
                    fontSize = 12.sp,
                    color = VerseColors.PcTextMuted
                )
            } else {
                layouts.forEachIndexed { index, layout ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    layout.name.ifBlank { layout.fileName },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = VerseColors.PcTextPrimary
                                )
                                if (layout.isDefault) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = VerseColors.PcAccent.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            "默认",
                                            fontSize = 10.sp,
                                            color = VerseColors.PcAccent,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            if (layout.detail.isNotBlank()) {
                                Text(layout.detail, fontSize = 11.sp, color = VerseColors.PcTextMuted)
                            }
                        }
                        if (!layout.isDefault) {
                            Text(
                                "编辑",
                                fontSize = 12.sp,
                                color = VerseColors.PcAccent,
                                modifier = Modifier
                                    .clickable { service?.openEditor(layout.fileName) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                        if (service != null) {
                            Text(
                                "详情",
                                fontSize = 12.sp,
                                color = VerseColors.PcTextSecondary,
                                modifier = Modifier
                                    .clickable { detailTarget = layout }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                        if (!layout.isDefault) {
                            Text(
                                "设为默认",
                                fontSize = 12.sp,
                                color = VerseColors.PcAccent,
                                modifier = Modifier
                                    .clickable {
                                        service?.setDefault(layout.fileName)
                                        reload()
                                        tip = "已将「${layout.name.ifBlank { layout.fileName }}」设为默认布局"
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                        if (layout.deletable) {
                            Text(
                                "删除",
                                fontSize = 12.sp,
                                color = VerseColors.PcRed,
                                modifier = Modifier
                                    .clickable { deleteTarget = layout }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (index < layouts.size - 1) {
                        HorizontalDivider(color = VerseColors.PcBorder, thickness = 1.dp)
                    }
                }
            }

            tip?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, fontSize = 11.sp, color = VerseColors.PcGreen)
            }

            Spacer(Modifier.height(10.dp))
            PcButton(
                text = "导入布局",
                onClick = {
                    service?.importLayout { ok, message ->
                        tip = if (ok) "布局已导入" else (message ?: "导入失败")
                        reload()
                    }
                },
                variant = PcButtonVariant.OUTLINE
            )
            Text(
                "Z世代（ZL2）布局会在导入时自动转换为当前格式",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
        }

        detailTarget?.let { target ->
            val rows = service?.detail(target.fileName).orEmpty()
            if (rows.isNotEmpty()) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { detailTarget = null },
                    containerColor = VerseColors.PcBgCard,
                    titleContentColor = VerseColors.PcTextPrimary,
                    textContentColor = VerseColors.PcTextSecondary,
                    shape = RoundedCornerShape(12.dp),
                    title = { Text(target.name.ifBlank { target.fileName }, fontWeight = FontWeight.SemiBold) },
                    text = {
                        Column {
                            rows.forEach { (key, value) ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                    Text(
                                        key,
                                        fontSize = 12.sp,
                                        color = VerseColors.PcTextMuted,
                                        modifier = Modifier.width(88.dp)
                                    )
                                    Text(value, fontSize = 12.sp, color = VerseColors.PcTextSecondary)
                                }
                            }
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = { detailTarget = null }) {
                            Text("关闭", color = VerseColors.PcAccent)
                        }
                    }
                )
            }
        }

        deleteTarget?.let { target ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { deleteTarget = null },
                containerColor = VerseColors.PcBgCard,
                titleContentColor = VerseColors.PcTextPrimary,
                textContentColor = VerseColors.PcTextSecondary,
                shape = RoundedCornerShape(12.dp),
                title = { Text("删除布局", fontWeight = FontWeight.SemiBold) },
                text = { Text("确定要删除「${target.name.ifBlank { target.fileName }}」吗？此操作不可撤销。") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        service?.delete(target.fileName)
                        reload()
                        tip = null
                        deleteTarget = null
                    }) { Text("删除", color = VerseColors.PcRed) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { deleteTarget = null }) {
                        Text("取消", color = VerseColors.PcTextSecondary)
                    }
                }
            )
        }
    }
}

/**
 * 「控制设置」子页：鼠标 / 指针外形（平台插槽）/ 手势 / 陀螺仪 / 显示与菜单 / 手柄 / 控制面板。
 * 字段与文案与安卓 `ControlSettingsContent` 逐条对应，全部写入 [VerseControlSettingsProvider]。
 */
private fun androidx.compose.foundation.lazy.LazyListScope.controlSettingsItems(
    pointerContent: (@Composable () -> Unit)?
) {
    item {
        val service = VerseControlSettingsProvider.service
        var s by remember(service) { mutableStateOf(service?.load() ?: VerseControlSettingsUi()) }

        fun update(transform: (VerseControlSettingsUi) -> VerseControlSettingsUi) {
            val next = transform(s)
            s = next
            service?.save(next)
        }

        PcCard(title = "鼠标") {
            PcDropdownRow(
                "鼠标控制模式",
                s.mouseMoveMode.toString(),
                listOf("0" to "点击", "1" to "拖动")
            ) { v -> update { it.copy(mouseMoveMode = v.toIntOrNull() ?: 0) } }
            PcSliderRow("鼠标灵敏度", s.mouseSensitivity, 100..1000, suffix = "%") { v ->
                update { it.copy(mouseSensitivity = v) }
            }
            PcSliderRow("鼠标灵敏度（当指针可见时）", s.mouseSensitivityCursor, 100..1000, suffix = "%") { v ->
                update { it.copy(mouseSensitivityCursor = v) }
            }
            PcSliderRow("鼠标尺寸", s.mouseSize, 0..30, suffix = "dp") { v ->
                update { it.copy(mouseSize = v) }
            }
            PcSliderRow("鼠标偏移 X", s.mouseOffsetX, -30..30, suffix = "dp") { v ->
                update { it.copy(mouseOffsetX = v) }
            }
            PcSliderRow("鼠标偏移 Y", s.mouseOffsetY, -30..30, suffix = "dp") { v ->
                update { it.copy(mouseOffsetY = v) }
            }
            PcSwitchRow(
                "实体鼠标控制",
                "使用外接鼠标的相对移动控制视角，关闭时由触屏模拟光标",
                s.physicalMouseMode
            ) { on -> update { it.copy(physicalMouseMode = on) } }
            PcSliderRow("鼠标长按延迟", s.mouseLongPressDelay, 100..1000, suffix = "ms") { v ->
                update { it.copy(mouseLongPressDelay = v) }
            }
        }

        pointerContent?.invoke()

        PcCard(title = "手势") {
            PcSwitchRow("禁用手势", "关闭所有触屏手势操作", s.disableGesture) { on ->
                update { it.copy(disableGesture = on) }
            }
            PcSwitchRow("禁用仿基岩版手势", "关闭仿基岩版的双击/长按等手势", s.disableBEGesture) { on ->
                update { it.copy(disableBEGesture = on) }
            }
            PcDropdownRow(
                "触控模式",
                s.gestureMode.toString(),
                listOf("0" to "建筑模式", "1" to "战斗模式")
            ) { v -> update { it.copy(gestureMode = v.toIntOrNull() ?: 0) } }
            PcSwitchRow("禁用左半屏触控", "屏蔽屏幕左半区域的触摸输入", s.disableLeftTouch) { on ->
                update { it.copy(disableLeftTouch = on) }
            }
            PcSwitchRow("手势控制", "开启后点击/长按手势发送下方指定的鼠标按键动作", s.gestureControl) { on ->
                update { it.copy(gestureControl = on) }
            }
            PcDropdownRow(
                "单击动作",
                s.gestureTapAction.toString(),
                listOf("0" to "鼠标右键", "1" to "鼠标左键")
            ) { v -> update { it.copy(gestureTapAction = v.toIntOrNull() ?: 0) } }
            PcDropdownRow(
                "长按动作",
                s.gestureLongPressAction.toString(),
                listOf("0" to "鼠标右键", "1" to "鼠标左键")
            ) { v -> update { it.copy(gestureLongPressAction = v.toIntOrNull() ?: 0) } }
            PcSliderRow(
                "手势长按延迟",
                s.gestureLongPressDelay,
                100..1000,
                suffix = "ms",
                enabled = s.gestureControl
            ) { v -> update { it.copy(gestureLongPressDelay = v) } }
        }

        PcCard(title = "陀螺仪") {
            PcSwitchRow("陀螺仪", "开启后转动设备即可控制视角", s.enableGyroscope) { on ->
                update { it.copy(enableGyroscope = on) }
            }
            PcSwitchRow("反转陀螺仪", "反转陀螺仪的 X / Y 轴方向", s.invertGyroscope) { on ->
                update { it.copy(invertGyroscope = on) }
            }
            PcSliderRow("陀螺仪灵敏度", s.gyroscopeSensitivity, 0..100) { v ->
                update { it.copy(gyroscopeSensitivity = v) }
            }
            PcSliderRow("采样率", s.gyroscopeSampleRate, 5..50, suffix = "ms") { v ->
                update { it.copy(gyroscopeSampleRate = v) }
            }
            PcSwitchRow("平滑陀螺仪数据", "对陀螺仪读数取移动平均，减少抖动", s.gyroscopeSmoothing) { on ->
                update { it.copy(gyroscopeSmoothing = on) }
            }
            PcSliderRow(
                "平滑窗口",
                s.gyroscopeSmoothingWindow,
                2..10,
                enabled = s.gyroscopeSmoothing
            ) { v -> update { it.copy(gyroscopeSmoothingWindow = v) } }
        }

        PcCard(title = "显示与菜单") {
            PcSwitchRow("显示菜单悬浮球", "用可拖动的应用图标悬浮球打开游戏菜单；启用后停用双指下滑", s.showMenuBall) { on ->
                update { it.copy(showMenuBall = on) }
            }
            PcSliderRow("悬浮球不透明度", s.menuBallOpacity, 20..100, enabled = s.showMenuBall) { v ->
                update { it.copy(menuBallOpacity = v) }
            }
            PcSwitchRow("锁定菜单键", "锁定后菜单键不可拖动", s.lockMenuView) { on ->
                update { it.copy(lockMenuView = on) }
            }
            PcSwitchRow("隐藏菜单键", "隐藏游戏内菜单按键，按音量键唤出", s.hideMenuView) { on ->
                update { it.copy(hideMenuView = on) }
            }
            PcSwitchRow("显示内存", "在游戏内显示内存占用信息", s.showMemory) { on ->
                update { it.copy(showMemory = on) }
            }
            PcSwitchRow("显示日志", "在游戏内显示日志窗口", s.showLog) { on ->
                update { it.copy(showLog = on) }
            }
            PcSwitchRow("自动显示日志", "启动游戏时自动展开日志窗口", s.autoShowLog) { on ->
                update { it.copy(autoShowLog = on) }
            }
            PcSwitchRow("禁用软键盘自适应", "软键盘弹出时不自动调整控件布局", s.disableSoftKeyAdjust) { on ->
                update { it.copy(disableSoftKeyAdjust = on) }
            }
            PcSwitchRow("持续性能模式", "启用系统持续性能模式以稳定帧率", s.performanceMode) { on ->
                update { it.copy(performanceMode = on) }
            }
            PcDropdownRow(
                "物品栏判定方式",
                s.itemBarRule,
                listOf(
                    "auto" to "自动（跟随游戏 GUI 缩放）",
                    "custom" to "自定义尺寸"
                )
            ) { v -> update { it.copy(itemBarRule = v) } }
            if (s.itemBarRule == "custom") {
                PcSliderRow("物品栏缩放 - 宽度", s.itemBarWidth, 0..100, suffix = "%") { v ->
                    update { it.copy(itemBarWidth = v) }
                }
                PcSliderRow("物品栏缩放 - 高度", s.itemBarHeight, 0..100, suffix = "%") { v ->
                    update { it.copy(itemBarHeight = v) }
                }
            }
            PcSwitchRow("双击交换主副手", "同一格连点两次发送 F，交换主手与副手物品", s.itemBarDoubleTap) { on ->
                update { it.copy(itemBarDoubleTap = on) }
            }
            PcSwitchRow(
                "长按丢弃",
                "按住某一格 ${s.itemBarLongPressDelay}ms 发送 Q 丢弃该格物品",
                s.itemBarLongPress
            ) { on -> update { it.copy(itemBarLongPress = on) } }
            Text(
                "自动模式按游戏 GUI 缩放计算 9 格尺寸，无需手动调；点按即切到该格、左右滑动跟手切格。" +
                    "自定义模式下两个百分比都为 0 表示关闭该触控层（不拦截自定义布局）",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
            PcSliderRow("光标偏移", s.cursorOffset, -150..150) { v ->
                update { it.copy(cursorOffset = v) }
            }
        }

        PcCard(title = "手柄") {
            PcDropdownRow(
                "手柄输入模式",
                s.gamepadInputMode,
                listOf(
                    "SDL_DIRECT" to "SDL 直通",
                    "MAPPED" to "控制布局映射（预留）"
                )
            ) { v -> update { it.copy(gamepadInputMode = v) } }
            Text(
                "手柄事件由 SDL 游戏层直通处理；死区随游戏内控制面板同步。",
                fontSize = 11.sp,
                color = VerseColors.PcTextMuted
            )
            PcSliderRow("手柄死区", s.gamepadDeadzone, 0..100, suffix = "%") { v ->
                update { it.copy(gamepadDeadzone = v) }
            }
        }

        PcCard(title = "控制面板") {
            PcSwitchRow("自动吸附", "控件边缘自动对齐屏幕与相邻控件", s.autoFit) { on ->
                update { it.copy(autoFit = on) }
            }
            PcSliderRow("自动吸附间距", s.autoFitDist, 0..10, suffix = "dp", enabled = s.autoFit) { v ->
                update { it.copy(autoFitDist = v) }
            }
        }
    }
}

/**
 * 「手柄设置」子页：总开关 / 映射档案（切换·新建·删除）/ 游戏内·菜单内两套映射表 /
 * 每个按键的绑定与恢复默认。数据来自 [VerseGamepadProvider]。
 */
private fun androidx.compose.foundation.lazy.LazyListScope.gamepadItems() {
    item {
        val service = VerseGamepadProvider.service
        var state by remember(service) { mutableStateOf(service?.load() ?: VerseGamepadUi()) }
        var mode by remember { mutableStateOf("in_game") }
        var picking by remember { mutableStateOf<VerseGamepadButtonUi?>(null) }
        var showSwitch by remember { mutableStateOf(false) }
        var showCreate by remember { mutableStateOf(false) }
        var tip by remember { mutableStateOf<String?>(null) }

        fun reload() {
            state = service?.load() ?: state
        }

        PcCard(title = "手柄控制") {
            PcSwitchRow("手柄控制", "开启后手柄按键按下方映射表下发到游戏", state.enabled) { on ->
                service?.setEnabled(on)
                state = state.copy(enabled = on)
            }
        }

        PcCard(title = "映射配置档案") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("当前档案", fontSize = 13.sp, color = VerseColors.PcTextMuted)
                Spacer(Modifier.width(10.dp))
                Surface(shape = RoundedCornerShape(12.dp), color = VerseColors.PcBgTertiary) {
                    Text(
                        state.profile,
                        fontSize = 12.sp,
                        color = VerseColors.PcTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                PcButton(text = "切换", onClick = { showSwitch = true }, variant = PcButtonVariant.OUTLINE)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PcButton(
                    text = "新建档案",
                    onClick = { showCreate = true },
                    variant = PcButtonVariant.SECONDARY
                )
                PcButton(
                    text = "删除档案",
                    onClick = {
                        service?.deleteProfile(state.profile)
                        reload()
                        tip = "已删除档案「${state.profile}」"
                    },
                    variant = PcButtonVariant.DANGER,
                    enabled = state.profile.isNotBlank() && state.profile != state.defaultProfile
                )
            }
            tip?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, fontSize = 11.sp, color = VerseColors.PcTextSecondary)
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeTab("游戏内", mode == "in_game") { mode = "in_game" }
            ModeTab("菜单内", mode == "menu") { mode = "menu" }
        }
        Spacer(Modifier.height(10.dp))

        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (state.enabled) 1f else 0.45f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val rows = state.buttons[mode].orEmpty()
            if (rows.isEmpty()) {
                Text("当前平台未提供手柄映射", fontSize = 12.sp, color = VerseColors.PcTextMuted)
            }
            rows.forEach { button ->
                GamepadBindingRow(
                    button = button,
                    enabled = state.enabled,
                    onPick = { picking = button },
                    onReset = {
                        service?.reset(mode, button.keyCode)
                        reload()
                    }
                )
            }
            Spacer(Modifier.height(2.dp))
            PcButton(
                text = "恢复默认绑定",
                onClick = {
                    service?.resetAll(mode)
                    reload()
                },
                variant = PcButtonVariant.OUTLINE,
                enabled = state.enabled,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (showSwitch) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showSwitch = false },
                containerColor = VerseColors.PcBgSecondary,
                titleContentColor = VerseColors.PcTextPrimary,
                title = { Text("选择映射配置档案", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column {
                        state.profiles.forEach { name ->
                            val active = name == state.profile
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        service?.setProfile(name)
                                        reload()
                                        showSwitch = false
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    name,
                                    fontSize = 13.sp,
                                    color = if (active) VerseColors.PcAccent else VerseColors.PcTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (active) Text("当前", fontSize = 11.sp, color = VerseColors.PcAccent)
                            }
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { showSwitch = false }) {
                        Text("取消", color = VerseColors.PcTextSecondary)
                    }
                }
            )
        }

        if (showCreate) {
            var name by remember { mutableStateOf("") }
            var error by remember { mutableStateOf<String?>(null) }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showCreate = false },
                containerColor = VerseColors.PcBgSecondary,
                titleContentColor = VerseColors.PcTextPrimary,
                title = { Text("新建映射配置档案", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column {
                        PcTextInput(
                            value = name,
                            onValueChange = {
                                name = it
                                error = null
                            },
                            placeholder = "档案名称",
                            modifier = Modifier.fillMaxWidth()
                        )
                        error?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, fontSize = 11.sp, color = VerseColors.PcRed)
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            error = "档案名称不能为空"
                            return@TextButton
                        }
                        val ok = service?.createProfile(trimmed) ?: false
                        if (ok) {
                            reload()
                            showCreate = false
                        } else {
                            error = "创建失败：名称可能已存在"
                        }
                    }) { Text("创建", color = VerseColors.PcAccent) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { showCreate = false }) {
                        Text("取消", color = VerseColors.PcTextSecondary)
                    }
                }
            )
        }

        picking?.let { button ->
            // 勾选状态直接来自当前绑定（reload 后即时反映），避免与本地副本不同步
            val currentTargets = state.buttons[mode]
                ?.firstOrNull { it.keyCode == button.keyCode }
                ?.targets
                .orEmpty()
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { picking = null },
                containerColor = VerseColors.PcBgSecondary,
                titleContentColor = VerseColors.PcTextPrimary,
                title = { Text("为「${button.label}」绑定按键", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        KeyPickItem("清空绑定", selected = false) {
                            service?.clear(mode, button.keyCode)
                            reload()
                        }
                        state.bindableKeys.forEach { (name, code) ->
                            KeyPickItem(name, selected = currentTargets.contains(name)) {
                                service?.toggle(mode, button.keyCode, code)
                                reload()
                            }
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { picking = null }) {
                        Text("完成", color = VerseColors.PcAccent)
                    }
                }
            )
        }
    }
}

/** 页签：游戏内 / 菜单内 */
@Composable
private fun ModeTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.12f) else VerseColors.PcBgCard,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) VerseColors.PcAccent else VerseColors.PcBorder
        ),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Filled.Check,
                    null,
                    Modifier.size(16.dp),
                    VerseColors.PcAccent
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = if (selected) VerseColors.PcAccent else VerseColors.PcTextMuted
            )
        }
    }
}

/** 单个手柄按键的绑定行 */
@Composable
private fun GamepadBindingRow(
    button: VerseGamepadButtonUi,
    enabled: Boolean,
    onPick: () -> Unit,
    onReset: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = VerseColors.PcBgCard,
        border = androidx.compose.foundation.BorderStroke(1.dp, VerseColors.PcBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { onPick() }
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(VerseColors.PcAccent.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Text(button.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Text("已绑定:", fontSize = 13.sp, color = VerseColors.PcTextMuted)
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (button.targets.isNotEmpty()) VerseColors.PcAccent.copy(alpha = 0.18f)
                else VerseColors.PcBgTertiary
            ) {
                Text(
                    text = if (button.targets.isNotEmpty()) button.targets.joinToString(" · ") else "未绑定",
                    fontSize = 12.sp,
                    color = if (button.targets.isNotEmpty()) VerseColors.PcAccent else VerseColors.PcTextMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            androidx.compose.material3.IconButton(onClick = onReset, enabled = enabled) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Outlined.Refresh,
                    "恢复默认绑定",
                    Modifier.size(20.dp),
                    VerseColors.PcTextSecondary
                )
            }
            androidx.compose.material3.IconButton(onClick = onPick, enabled = enabled) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Outlined.ChevronRight,
                    "选择按键",
                    Modifier.size(20.dp),
                    VerseColors.PcTextSecondary
                )
            }
        }
    }
}

/** 目标键勾选项 */
@Composable
private fun KeyPickItem(name: String, selected: Boolean, onPick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            name,
            fontSize = 13.sp,
            color = if (selected) VerseColors.PcAccent else VerseColors.PcTextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Filled.Check,
                null,
                Modifier.size(16.dp),
                VerseColors.PcAccent
            )
        }
    }
}

/**
 * 「关于」子页：通用（调试模式）/ 版本信息 / 版本更新 / 恢复默认设置。
 * 致谢、开源许可、安装包校验等纯展示内容由平台以 [aboutExtras] 插槽补在最后。
 */
private fun androidx.compose.foundation.lazy.LazyListScope.aboutItems(
    service: VerseSettingsService?,
    draft: VerseSettingsUi,
    update: ((VerseSettingsUi) -> VerseSettingsUi) -> Unit
) {
    item {
        PcCard(title = "通用") {
            PcSwitchRow("调试模式", "启用额外的调试信息和日志", draft.debugMode) { on ->
                update { it.copy(debugMode = on) }
            }
        }
    }

    item {
        PcCard(title = "版本") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Verse App",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = VerseColors.PcTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "v${com.verse.explorer.app.ui.VersePlatformServices.versionName} " +
                        "(${com.verse.explorer.app.ui.VersePlatformServices.versionCode})",
                    fontSize = 13.sp,
                    color = VerseColors.PcTextSecondary
                )
            }
            Text(
                "新一代 Minecraft 启动器",
                fontSize = 12.sp,
                color = VerseColors.PcTextMuted
            )
        }
    }

    item {
        var checking by remember { mutableStateOf(false) }
        var result by remember { mutableStateOf<VerseUpdateUi?>(null) }
        var tip by remember { mutableStateOf<String?>(null) }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val hint = remember(service) { service?.backgroundUpdateHint() }
        var needPermission by remember(service) {
            mutableStateOf(service?.needsBackgroundUpdatePermission() == true)
        }

        PcCard(title = "版本更新") {
            Text(
                "当前版本 v${com.verse.explorer.app.ui.VersePlatformServices.versionName}",
                fontSize = 12.sp,
                color = VerseColors.PcTextSecondary
            )
            hint?.let {
                Spacer(Modifier.height(10.dp))
                Text(
                    it,
                    fontSize = 11.sp,
                    color = if (needPermission) VerseColors.PcOrange else VerseColors.PcTextMuted
                )
            }
            if (needPermission) {
                Spacer(Modifier.height(8.dp))
                PcButton(
                    text = "允许后台检查",
                    onClick = {
                        service?.requestBackgroundUpdatePermission()
                        needPermission = service?.needsBackgroundUpdatePermission() == true
                    },
                    variant = PcButtonVariant.OUTLINE
                )
            }
            Spacer(Modifier.height(10.dp))
            PcButton(
                text = if (checking) "检查中..." else "检查更新",
                onClick = {
                    if (checking) return@PcButton
                    checking = true
                    tip = null
                    scope.launch {
                        val info = service?.checkUpdate()
                        checking = false
                        if (info == null) {
                            tip = "当前已是最新版本"
                        } else {
                            result = info
                        }
                    }
                },
                enabled = !checking,
                variant = PcButtonVariant.OUTLINE,
                modifier = Modifier.fillMaxWidth()
            )
            tip?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, fontSize = 11.sp, color = VerseColors.PcTextMuted)
            }
        }

        result?.let { info ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { result = null },
                containerColor = VerseColors.PcBgSecondary,
                titleContentColor = VerseColors.PcTextPrimary,
                title = { Text("发现新版本 v${info.versionName}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())
                    ) {
                        if (info.releaseDate.isNotBlank()) {
                            Text(
                                "发布日期：${info.releaseDate}",
                                fontSize = 12.sp,
                                color = VerseColors.PcTextSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        info.changelog.forEach { line ->
                            Text(line, fontSize = 12.sp, color = VerseColors.PcTextSecondary)
                            Spacer(Modifier.height(2.dp))
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        result = null
                        if (info.downloadUrl.isNotBlank()) {
                            com.verse.explorer.app.ui.openExternalUrl(info.downloadUrl)
                        }
                    }) { Text("前往下载", color = VerseColors.PcAccent) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { result = null }) {
                        Text("稍后", color = VerseColors.PcTextSecondary)
                    }
                }
            )
        }
    }

    item {
        var tip by remember { mutableStateOf<String?>(null) }
        PcButton(
            text = "恢复默认设置",
            onClick = {
                service?.resetAll()
                tip = "已恢复默认设置"
            },
            variant = PcButtonVariant.OUTLINE,
            modifier = Modifier.fillMaxWidth()
        )
        tip?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, fontSize = 11.sp, color = VerseColors.PcGreen)
        }
    }
}

/** 百分比 / 数值滑杆（左标签 + 右数值 + 0/上限刻度） */
@Composable
private fun PercentSlider(
    label: String,
    value: Int,
    enabled: Boolean,
    min: Int = 0,
    max: Int = 100,
    suffix: String = "%",
    onChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = VerseColors.PcTextSecondary)
            Text(
                "$value$suffix",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = VerseColors.PcAccent
            )
        }
        androidx.compose.material3.Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = min.toFloat()..max.toFloat(),
            enabled = enabled,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = VerseColors.PcAccent,
                activeTrackColor = VerseColors.PcAccent,
                inactiveTrackColor = VerseColors.PcBgTertiary,
                disabledThumbColor = VerseColors.PcTextMuted,
                disabledActiveTrackColor = VerseColors.PcTextMuted
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("$min$suffix", fontSize = 11.sp, color = VerseColors.PcTextMuted)
            Text("$max$suffix", fontSize = 11.sp, color = VerseColors.PcTextMuted)
        }
    }
}

/** 主题色块：色点在左、名称在下，选中项加描边（与原版一致） */
@Composable
private fun ThemeColorOption(
    label: String,
    color: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.08f) else VerseColors.PcBgTertiary,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) VerseColors.PcAccent else VerseColors.PcBorder
        ),
        modifier = modifier.clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(color)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                fontSize = 11.sp,
                color = if (selected) VerseColors.PcAccent else VerseColors.PcTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 背景风格选项行：右侧选中标记 */
@Composable
private fun BackgroundStyleOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) VerseColors.PcAccent.copy(alpha = 0.08f) else VerseColors.PcBgTertiary,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) VerseColors.PcAccent else VerseColors.PcBorder
        ),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                fontSize = 13.sp,
                color = if (selected) VerseColors.PcAccent else VerseColors.PcTextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Text("已选择", fontSize = 11.sp, color = VerseColors.PcAccent)
            }
        }
    }
}

/**
 * 自定义强调色取色器（共享实现）：色相 + 饱和度 + 明度三条滑杆加实时预览。
 * 安卓原版用的是 Pojav 自带的取色面板，外观不同但结果一致（见差异表）。
 */
@Composable
private fun ColorPickerDialog(
    initialArgb: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initial = remember(initialArgb) { hsvOf(initialArgb) }
    var hue by remember { mutableStateOf(initial[0]) }
    var saturation by remember { mutableStateOf(initial[1]) }
    var brightness by remember { mutableStateOf(initial[2]) }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(14.dp), color = VerseColors.PcBgCard) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("自定义强调色", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = VerseColors.PcTextPrimary)
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(hsvToArgb(hue, saturation, brightness)))
                )
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..360f)
                androidx.compose.material3.Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..1f)
                androidx.compose.material3.Slider(value = brightness, onValueChange = { brightness = it }, valueRange = 0f..1f)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PcButton(
                        text = "取消",
                        onClick = onDismiss,
                        variant = PcButtonVariant.OUTLINE,
                        modifier = Modifier.weight(1f)
                    )
                    PcButton(
                        text = "确定",
                        onClick = { onConfirm(hsvToArgb(hue, saturation, brightness)) },
                        variant = PcButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** ARGB → [h(0..360), s(0..1), v(0..1)] */
private fun hsvOf(argb: Long): FloatArray {
    val a = (argb shr 24 and 0xFF) / 255f
    if (a == 0f) return floatArrayOf(0f, 0f, 1f)
    val r = (argb shr 16 and 0xFF) / 255f
    val g = (argb shr 8 and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val h = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    return floatArrayOf(if (h < 0) h + 360f else h, if (max == 0f) 0f else delta / max, max)
}

/** HSV → ARGB（不透明） */
private fun hsvToArgb(h: Float, s: Float, v: Float): Long {
    val c = v * s
    val x = c * (1 - kotlin.math.abs(((h / 60f) % 2f) - 1))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val r = ((r1 + m) * 255).toInt().coerceIn(0, 255)
    val g = ((g1 + m) * 255).toInt().coerceIn(0, 255)
    val b = ((b1 + m) * 255).toInt().coerceIn(0, 255)
    return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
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
