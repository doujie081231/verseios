package com.verse.explorer.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.verse.explorer.core.data.SettingsRepository
import com.verse.explorer.app.launch.GameLaunchController
import com.verse.explorer.app.launch.LaunchPhase
import com.verse.explorer.app.ui.components.AccountAvatar
import com.verse.explorer.app.ui.components.PcButton
import com.verse.explorer.app.ui.components.PcButtonVariant
import com.verse.explorer.app.ui.components.PcLaunchOverlay
import com.verse.explorer.app.ui.home.HomeHubState
import com.verse.explorer.app.ui.home.HomePageContent
import com.verse.explorer.app.ui.home.HomeVersionActions
import com.verse.explorer.app.ui.home.LocalHomeAvatar
import com.verse.explorer.app.ui.home.LocalHomeHub
import com.verse.explorer.app.ui.home.LocalHomeVersionActions
import com.verse.explorer.app.ui.home.LocalHomeVersionCardsSource
import com.verse.explorer.app.ui.home.AndroidHomeVersionCardsSource
import com.verse.explorer.app.ui.home.toHomeUi
import com.verse.explorer.app.ui.home.HomeLoaderBadge
import com.verse.explorer.app.ui.home.HomeVersionIcon
import com.verse.explorer.app.ui.home.VersionCardManager
import com.verse.explorer.app.horizon.HorizonLauncher
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.viewmodel.AccountsViewModel
import com.verse.explorer.cardgrid.state.rememberCardGridState
import com.verse.explorer.core.config.GameConfig
import com.verse.explorer.core.version.MinecraftVersion
import com.verse.explorer.core.version.VersionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 头像、版本选择与启动入口均为可控卡片，可拖动换位；
 * 头像支持放大缩小，版本选择与启动按钮尺寸固定。
 */
@Composable
fun HomeScreen(
    navController: NavHostController = rememberNavController(),
    onLaunchGame: (String?) -> Unit = {}
) {
    val context = LocalContext.current
    val launchController = remember { GameLaunchController(context) }
    val launchState by launchController.launchState.collectAsState()
    val scope = rememberCoroutineScope()

    var localVersions by remember { mutableStateOf<List<MinecraftVersion>>(emptyList()) }
    var selectedVersionId by remember { mutableStateOf<String?>(settingsLastVersion()) }
    var selectedAccount by remember { mutableStateOf<com.verse.explorer.core.account.Account?>(null) }
    var runningInstance by remember { mutableStateOf<RunningGame?>(null) }

    // 启动流程状态 -> 运行中卡片
    LaunchedEffect(launchState.phase) {
        when (launchState.phase) {
            LaunchPhase.LAUNCHING -> {
                if (runningInstance == null && selectedVersionId != null) {
                    runningInstance = RunningGame(
                        versionId = selectedVersionId!!,
                        pid = android.os.Process.myPid(),
                        startTime = System.currentTimeMillis()
                    )
                }
            }
            LaunchPhase.IDLE, LaunchPhase.FAILED -> runningInstance = null
            else -> {}
        }
    }

    // 账户加载
    LaunchedEffect(Unit) {
        val vm = AccountsViewModel(context.applicationContext as android.app.Application)
        vm.loadAccounts()
        vm.selectedAccount.collect { selectedAccount = it }
    }

    // 版本列表加载(返回主页时重新加载,并同步版本管理页修改的 last_version)
    LaunchedEffect(navController.currentBackStackEntry) {
        val route = navController.currentBackStackEntry?.destination?.route
        scope.launch {
            try {
                val vm = VersionManager(GameConfig.getGameDir(context))
                // 内部 datagen 版本（早期手机端自建派生包的产物）是 Java 版本，不能出现在任何列表里
                val versions = withContext(Dispatchers.IO) { vm.getLocalVersions() }
                    .filterNot { it.id == com.verse.explorer.app.horizon.HorizonDatagenVersion.VERSION_ID }
                // 主页版本选择器追加 Rust 版条目：只有准备好（引擎文件齐了）才出现，
                // 否则列表里会多出一条点进去又要下载的「假已安装」。
                // 判定是纯文件检查（HorizonPrep.isEngineReady），不加载引擎 so。
                val horizonReady = com.verse.explorer.app.horizon.HorizonPrep.isInstalled(context)
                val allVisible = if (horizonReady) {
                    versions + HorizonLauncher.syntheticVersion()
                } else {
                    versions
                }
                localVersions = allVisible
                // 从版本管理页返回后,重新读取最后选中版本
                if (route == Screen.Home.route) {
                    selectedVersionId = settingsLastVersion() ?: selectedVersionId
                }
                // 选中项必须仍在可见列表里：之前选了已清理的 datagen，会一直指着一个不存在的版本
                if (selectedVersionId == null || allVisible.none { it.id == selectedVersionId }) {
                    selectedVersionId = allVisible.firstOrNull()?.id
                }
                // 卡片列表刷新;首次使用自动固定当前版本
                VersionCardManager.initialize(context)
                VersionCardManager.refresh(context, versions)
                if (!VersionCardManager.hasSeeded(context) && versions.isNotEmpty()) {
                    val seed = settingsLastVersion()?.takeIf { last -> versions.any { it.id == last } }
                        ?: versions.first().id
                    VersionCardManager.addCard(context, seed)
                    VersionCardManager.markSeeded(context)
                }
            } catch (e: Exception) {
                // 不能静默吞：版本列表加载失败时界面会显示空，必须留下可查的痕迹
                com.verse.explorer.app.ui.VerseLogger.error(
                    "首页版本列表加载失败: ${e.javaClass.simpleName}: ${e.message}", "Home"
                )
            }
        }
    }

    val selected = localVersions.find { it.id == selectedVersionId }
    val gridState = rememberCardGridState()
    val homeActions = remember {
        HomeVersionActions(
            onLaunch = { versionId ->
                if (!launchState.isLaunching) launchController.launchGame(versionId)
            },
            onOpenVersionSettings = { versionId ->
                // Rust 版没有 Java 版设置项，跳到「Rust 版」页签
                if (HorizonLauncher.isHorizonVersion(versionId)) {
                    navController.navigate(Screen.Resources.route)
                } else {
                    navController.navigate("version_settings/$versionId")
                }
            }
        )
    }

    // 创建窗口阶段的启动提示可被用户关闭；新一轮启动开始时恢复显示
    var launchOverlayDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(launchState.isLaunching) {
        if (launchState.isLaunching) launchOverlayDismissed = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val hubState = HomeHubState(
            hasAccount = selectedAccount != null,
            currentVersion = selected?.toHomeUi(),
            currentVersionId = selectedVersionId,
            launching = launchState.isLaunching,
            onGoAccounts = { navController.navigate(Screen.Accounts.route) },
            onOpenVersions = { navController.navigate("installed_versions") },
            onLaunch = { if (!launchState.isLaunching) launchController.launchGame(selectedVersionId) }
        )
        val versionCardsSource = remember(context) { AndroidHomeVersionCardsSource(context) }
        // 账户头像由平台层注入：共享卡片只负责空态与布局
        val accountAvatar: @Composable (Modifier) -> Unit = { avatarModifier ->
            selectedAccount?.let { account ->
                AccountAvatar(account = account, modifier = avatarModifier)
            }
        }
        CompositionLocalProvider(
            LocalHomeVersionActions provides homeActions,
            LocalHomeHub provides hubState,
            LocalHomeAvatar provides accountAvatar,
            LocalHomeVersionCardsSource provides versionCardsSource
        ) {
            HomePageContent(gridState = gridState)
        }

        if (!launchOverlayDismissed &&
            (launchState.isLaunching || launchState.errors.isNotEmpty() || launchState.phase == LaunchPhase.FAILED)
        ) {
            PcLaunchOverlay(
                launchState = launchState,
                onDismiss = { launchOverlayDismissed = true },
                onRetry = {
                    // 重试前清掉已关闭标记，新一轮启动重新显示过程
                    launchOverlayDismissed = false
                    launchController.clearLaunchState()
                    launchController.launchGame(selectedVersionId)
                },
                onFeedback = {
                    launchOverlayDismissed = true
                    runCatching { navController.navigate(Screen.Console.route) }
                }
            )
        }

        // Vulkan 检测对话框：仅当所选渲染器/图形后端需要 Vulkan 时由启动流程弹出
        val vulkanGate by launchController.vulkanGateDialog.collectAsState()
        vulkanGate?.let { gate ->
            VulkanGateDialog(
                state = gate,
                onIgnore = launchController::vulkanGateIgnore,
                onDetect = launchController::vulkanGateDetect,
                onContinue = launchController::vulkanGateContinue,
                onCancel = launchController::vulkanGateCancel
            )
        }
    }
}

/**
 * Vulkan 启动前对话框（对齐 FCL）：
 * 询问是否检测 → 检测完成后展示能力报告 → 支持与否都可继续启动
 */
@Composable
private fun VulkanGateDialog(
    state: com.verse.explorer.app.launch.VulkanGateDialogState,
    onIgnore: () -> Unit,
    onDetect: () -> Unit,
    onContinue: () -> Unit,
    onCancel: () -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = {
            when (state) {
                is com.verse.explorer.app.launch.VulkanGateDialogState.Ask -> onCancel()
                is com.verse.explorer.app.launch.VulkanGateDialogState.Report -> onCancel()
            }
        }
    ) {
        Surface(
            modifier = Modifier.width(440.dp),
            shape = RoundedCornerShape(16.dp),
            color = VerseColors.PcBgSecondary
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                when (state) {
                    is com.verse.explorer.app.launch.VulkanGateDialogState.Ask -> {
                        Text(
                            "Vulkan 支持检测",
                            color = VerseColors.PcTextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "当前选择的启动方式需要设备支持 Vulkan（Zink / Vulkan 图形后端）。\n" +
                                "是否检测本机的 Vulkan 支持情况？\n\n" +
                                "· 忽略：不检测，直接启动\n" +
                                "· 检测：完成后显示能力报告，可自行决定是否继续启动",
                            color = VerseColors.PcTextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            PcButton("忽略（直接启动）", onIgnore, variant = PcButtonVariant.SECONDARY)
                            Spacer(Modifier.width(10.dp))
                            PcButton("开始检测", onDetect, variant = PcButtonVariant.PRIMARY)
                        }
                    }
                    is com.verse.explorer.app.launch.VulkanGateDialogState.Report -> {
                        val caps = state.capabilities
                        Text(
                            "Vulkan 检测报告",
                            color = VerseColors.PcTextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                            if (caps == null) {
                                Text(
                                    "检测失败：无法初始化 Vulkan，设备可能不支持（仍可选择继续启动）",
                                    color = VerseColors.PcRed,
                                    fontSize = 13.sp
                                )
                            } else {
                                Text(
                                    if (state.supported) "结论：设备满足该版本 Vulkan 依赖，可以正常启动"
                                    else "结论：设备缺少必需项，Vulkan 渲染可能无法正常启动",
                                    color = if (state.supported) VerseColors.PcTextPrimary else VerseColors.PcRed,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.height(8.dp))
                                Text("Vulkan 版本：${caps.versionString}", color = VerseColors.PcTextSecondary, fontSize = 13.sp)
                                Text(
                                    "驱动：" + if (caps.usedCustomDriver && state.useTurnip) "Turnip" else "系统驱动",
                                    color = VerseColors.PcTextSecondary,
                                    fontSize = 13.sp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "扩展/功能：支持 ${caps.extensions.size} 项扩展",
                                    color = VerseColors.PcTextSecondary,
                                    fontSize = 13.sp
                                )
                                if (state.missingRequired.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("缺少必需项（影响 Vulkan 启动）：", color = VerseColors.PcRed, fontSize = 13.sp)
                                    state.missingRequired.forEach {
                                        Text("· $it", color = VerseColors.PcRed, fontSize = 12.sp)
                                    }
                                }
                                if (state.missingOptional.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("缺少可选项（不影响启动）：", color = VerseColors.PcTextSecondary, fontSize = 13.sp)
                                    state.missingOptional.forEach {
                                        Text("· $it", color = VerseColors.PcTextSecondary, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            PcButton("取消启动", onCancel, variant = PcButtonVariant.SECONDARY)
                            Spacer(Modifier.width(10.dp))
                            PcButton("继续启动", onContinue, variant = PcButtonVariant.LAUNCH)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(title, color = VerseColors.PcTextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}

/** 运行中游戏实例 */
data class RunningGame(
    val versionId: String,
    val pid: Int,
    val startTime: Long
)

/**
 * 版本图标：共享实现见 [HomeVersionIcon]，这里只做核心模型到共享 UI 模型的转换。
 */
@Composable
internal fun VersionIcon(
    version: MinecraftVersion,
    size: androidx.compose.ui.unit.Dp,
    iconKey: Int = 0
) {
    HomeVersionIcon(version = version.toHomeUi(), size = size, reloadKey = iconKey)
}

/** 加载器徽章：共享实现见 [HomeLoaderBadge] */
@Composable
internal fun LoaderBadge(version: MinecraftVersion) {
    HomeLoaderBadge(version = version.toHomeUi())
}
