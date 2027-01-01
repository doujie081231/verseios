package com.verse.explorer.app.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.verse.explorer.app.data.UpdateChecker
import com.verse.explorer.app.data.VersePersonalization
import com.verse.explorer.app.host.AndroidHostPickerBridge
import com.verse.explorer.app.ui.components.ModpackImportFlow
import com.verse.explorer.app.ui.components.RoseLoader
import com.verse.explorer.app.ui.components.UpdateDialog
import com.verse.explorer.app.ui.components.VersionNamingDialog
import com.verse.explorer.app.ui.host.InstalledModsPage
import com.verse.explorer.app.ui.host.InstalledVersionsPage
import com.verse.explorer.app.ui.host.LoaderInstallPage
import com.verse.explorer.app.ui.host.VerseInstalledVersionProvider
import com.verse.explorer.app.ui.host.VerseVersionCatalogProvider
import com.verse.explorer.app.ui.host.VersionFolderPage
import com.verse.explorer.app.ui.host.WorldsPage
import com.verse.explorer.app.ui.host.VerseVersionInstallPage
import com.verse.explorer.app.ui.host.VerseVersionInstallProvider
import com.verse.explorer.app.ui.host.VerseVersionSettingsPage
import com.verse.explorer.app.ui.host.VerseVersionSettingsProvider
import com.verse.explorer.app.ui.host.VerseVersionSubPage
import com.verse.explorer.app.ui.home.VersionOrderStore
import com.verse.explorer.app.ui.resources.VerseVersionCatalogPage
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.viewmodel.VersionsViewModel
import com.verse.explorer.core.config.GameConfig
import java.io.File
import java.util.zip.ZipOutputStream


@Composable
fun MainScreen(
    jreReady: Boolean = false,
    onLaunchGame: (String?) -> Unit = {},
    shareImportUri: Uri? = null,
    onShareImportHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Home.route

    if (!jreReady) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(VerseColors.PcBgPrimary),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RoseLoader(
    color = VerseColors.PcAccent
)
                Spacer(modifier = Modifier.height(16.dp))
                Text("正在初始化Java运行环境...", color = VerseColors.PcTextSecondary, fontSize = 14.sp)
                Text("首次解压JRE,请稍候", color = VerseColors.PcTextMuted, fontSize = 12.sp)
            }
        }
        return
    }

    val showSidebar = currentRoute in allSidebarRoutes

    // 启动时自动检查更新（迁移 ZL2 checkOnAppStart）：
    // 1 小时限速，避免每次启动都请求；启动检查会跳过用户已忽略的版本
    val context = LocalContext.current
    var updateInfo by remember { mutableStateOf<UpdateChecker.UpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        if (UpdateChecker.isWithinRateLimit(context, UpdateChecker.STARTUP_INTERVAL_MS)) {
            return@LaunchedEffect
        }
        val info = UpdateChecker.check()
        UpdateChecker.updateLastCheckTime(context)
        if (info == null) return@LaunchedEffect
        if (UpdateChecker.ignoredVersion(context) >= info.versionCode) return@LaunchedEffect
        updateInfo = info
    }
    updateInfo?.let { info ->
        UpdateDialog(
            versionName = "v${info.versionName}",
            releaseDate = info.releaseDate,
            items = info.changelog,
            onIgnore = {
                UpdateChecker.setIgnoredVersion(context, info.versionCode)
                updateInfo = null
            },
            onOpenGitHub = {
                runCatching {
                    // 只用远端下发的安装包直链（浏览器点击即开始下载），不打开 Release 页面
                    com.verse.explorer.app.util.IntentHelper.openUrl(
                        context,
                        info.downloadUrl ?: UpdateChecker.DEFAULT_CLOUD_DRIVE_URL
                    )
                }
            },
            onOpenPan = {
                runCatching {
                    // 网盘链接优先用远端配置下发（ZL2 cloud_drive），未配置时回退默认夸克链接
                    com.verse.explorer.app.util.IntentHelper.openUrl(
                        context,
                        info.cloudDriveUrl ?: UpdateChecker.DEFAULT_CLOUD_DRIVE_URL
                    )
                }
            }
        )
    }

    // Material 动效库的 SharedAxis 滑动距离（组合层解析一次，过渡 lambda 内不可调用组合函数）
    val navSlideDistance = rememberSlideDistance()

    // 启用自定义背景时叠加 scrim 遮罩保证前景内容可读性(仅自定义背景时生效)；
    // 不透明度语义作用于卡片容器色：不透明度越低卡片遮蔽越弱，scrim 相应增强，
    // 不透明度接近 100% 时卡片自身足够遮挡，scrim 趋近于零
    val customBgActive = VersePersonalization.backgroundStyle != "none"
    val customBgScrimAlpha =
        0.60f * (100 - VersePersonalization.backgroundOpacity) / 100f

    Box(modifier = Modifier.fillMaxSize()) {
        // 采样源层:自定义背景 + 页面内容
        Box(modifier = Modifier.fillMaxSize()) {
        // 背景:自定义背景(渐变/图片)
        AppBackground(Modifier.fillMaxSize())
        // 玻璃半透明遮罩(保证前景内容可读性,自定义背景时随不透明度减弱)
        Box(modifier = Modifier.fillMaxSize().background(
            if (customBgActive) VerseColors.PcGlassBg.copy(alpha = customBgScrimAlpha)
            else VerseColors.PcGlassBg
        )) {
        NavHost(
                    navController = navController,
            startDestination = Screen.Home.route,
            // 刘海避让由根容器统一按黑边处理，这里不再二次内缩。
            // 页面正常铺满：导航条覆盖在最上层，由各页标题行自己让出右侧空间
            // （navButtonAvoid），而不是把整页往下推
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                navEnterTransition(
                    detail = targetState.destination.route in detailRoutes,
                    pop = false,
                    slideDistance = navSlideDistance
                )
            },
            exitTransition = {
                navExitTransition(
                    detail = initialState.destination.route in detailRoutes,
                    pop = false,
                    slideDistance = navSlideDistance
                )
            },
            popEnterTransition = {
                navEnterTransition(
                    detail = targetState.destination.route in detailRoutes,
                    pop = true,
                    slideDistance = navSlideDistance
                )
            },
            popExitTransition = {
                navExitTransition(
                    detail = initialState.destination.route in detailRoutes,
                    pop = true,
                    slideDistance = navSlideDistance
                )
            }
        ) {
            composable(Screen.Home.route) { HomeScreen(navController, onLaunchGame) }
            composable(Screen.Resources.route) { ResourcesScreen(navController) }
            composable(Screen.Versions.route) { VersionCatalogRoute(navController) }
            composable(Screen.Mods.route) { ModsScreen(navController) }
            composable(Screen.Modpacks.route) { ModpacksScreen(navController) }
            composable(Screen.ResourcePacks.route) { ResourcePacksScreen(navController) }
            composable(Screen.Shaders.route) { ShadersScreen(navController) }
            composable(Screen.Settings.route) { SettingsRoute(navController) }
            composable(Screen.Accounts.route) { AccountsRoute(navController) }
            composable("skin_library") { SkinLibraryRoute(navController) }
            composable(Screen.Lan.route) { LanRoute() }
            composable(Screen.Transfer.route) { TransferScreen() }
            composable(Screen.Java.route) { JavaSettingsRoute(navController) }
            composable(Screen.Console.route) { FeedbackRoute() }
            composable("installed_versions") {
                InstalledVersionsRoute(navController = navController)
            }
            composable("version_settings/{versionId}") { backStackEntry ->
                val versionId = backStackEntry.arguments?.getString("versionId") ?: ""
                VersionSettingsRoute(navController = navController, versionId = versionId)
            }
            composable("installed_mods/{versionId}") { backStackEntry ->
                val versionId = backStackEntry.arguments?.getString("versionId") ?: ""
                val modsDirPath = remember(versionId) {
                    val gameDir = GameConfig.getGameDir(context)
                    val isolated = com.verse.explorer.core.data.VersionSettingsRepository(context)
                        .getVersionSettings(versionId).let { it.usesGlobal || it.isolateGameDir }
                    val base = if (isolated) File(GameConfig.getVersionsDir(gameDir), versionId) else gameDir
                    File(base, "mods").apply { mkdirs() }.absolutePath
                }
                InstalledModsPage(
                    versionId = versionId,
                    modIcon = { item ->
                        ModIconBox(
                            modFile = java.nio.file.Paths.get(modsDirPath, item.fileName),
                            logoPath = item.logoPath
                        )
                    }
                )
                // 独立路由下补一个返回入口（子页插槽形态不需要）
                Box(Modifier.fillMaxSize()) {
                    com.verse.explorer.app.ui.components.PcButton(
                        text = "返回",
                        onClick = { navController.navigateUp() },
                        variant = com.verse.explorer.app.ui.components.PcButtonVariant.GHOST,
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    )
                }
            }
            composable("version_detail/{versionId}?type={versionType}&url={versionUrl}") { backStackEntry ->
                val versionId = backStackEntry.arguments?.getString("versionId") ?: ""
                val versionType = backStackEntry.arguments?.getString("versionType") ?: "release"
                val versionUrl = backStackEntry.arguments?.getString("versionUrl") ?: ""
                VersionInstallRoute(navController, versionId, versionType, versionUrl)
            }
            composable("mod_detail/{projectId}?source={source}") { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                val source = backStackEntry.arguments?.getString("source") ?: "modrinth"
                ModDetailScreen(navController, projectId, "mod", source)
            }
            composable("modpack_detail/{projectId}?source={source}") { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                val source = backStackEntry.arguments?.getString("source") ?: "modrinth"
                ModDetailScreen(navController, projectId, "modpack", source)
            }
            composable("resourcepack_detail/{projectId}?source={source}") { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                val source = backStackEntry.arguments?.getString("source") ?: "modrinth"
                ModDetailScreen(navController, projectId, "resourcepack", source)
            }
            composable("shader_detail/{projectId}?source={source}") { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                val source = backStackEntry.arguments?.getString("source") ?: "modrinth"
                ModDetailScreen(navController, projectId, "shader", source)
            }
            composable("datapack_detail/{projectId}?source={source}") { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                val source = backStackEntry.arguments?.getString("source") ?: "modrinth"
                ModDetailScreen(navController, projectId, "datapack", source)
            }
            composable("world_detail/{projectId}?source={source}") { backStackEntry ->
                val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                val source = backStackEntry.arguments?.getString("source") ?: "curseforge"
                ModDetailScreen(navController, projectId, "world", source)
            }
        }
        }
        }

        // 顶部横向导航：固定右上角
        if (showSidebar) {
            TopNavBar(
                items = mainNavItems,
                currentRoute = currentRoute,
                onSelect = { screen -> navigateToTab(navController, screen.route) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 6.dp, end = 10.dp)
            )
        }
        // 挂在导航外层:无论当前处于哪个页面,分享导入弹窗都能弹出
        ModpackImportFlow(
            importSource = shareImportUri,
            onHandled = onShareImportHandled
        )
        // 协议门：首次使用与协议更新后强制确认，覆盖整个界面（不可取消）
        AgreementGate()

        // 全局下载浮层:底部总进度条 + 可展开任务面板，任意页面可见；
        // 点任务卡片可跳回任务所属页面（版本/整合包下载弹窗支持最小化-恢复）
        DownloadDock(navController = navController)
    }
}

/**
 * 「Java 管理」路由：渲染共享页 [VerseJavaSettingsPage]，数据与安装能力来自
 * [com.verse.explorer.app.ui.host.VerseJavaProvider]（Android 实现见 host/AndroidHostServices.kt）。
 *
 * 导入本地运行时需要系统选择器，只能在这里注册后转发给服务层。
 */
@Composable
private fun JavaSettingsRoute(navController: NavHostController) {
    var pendingImport by remember { mutableStateOf<((Uri?) -> Unit)?>(null) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> pendingImport?.invoke(uri); pendingImport = null }

    DisposableEffect(Unit) {
        AndroidHostPickerBridge.pickJavaArchive = { callback ->
            pendingImport = callback
            importLauncher.launch(
                arrayOf(
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/octet-stream"
                )
            )
        }
        onDispose { AndroidHostPickerBridge.pickJavaArchive = null }
    }

    com.verse.explorer.app.ui.host.VerseJavaSettingsPage(
        onBack = { navController.popBackStack() }
    )
}

/**
 * 「问题反馈」路由：渲染共享页 [com.verse.explorer.app.ui.host.VerseFeedbackPage]，
 * 数据与环境信息来自 [com.verse.explorer.app.ui.host.VerseFeedbackProvider]（Android 实现在
 * host/AndroidHostServices.kt）。截图/视频选择需要系统照片选择器，只能在这里注册后转发。
 */
@Composable
private fun FeedbackRoute() {
    var pendingPick by remember { mutableStateOf<((List<Uri>) -> Unit)?>(null) }
    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris -> pendingPick?.invoke(uris); pendingPick = null }

    DisposableEffect(Unit) {
        AndroidHostPickerBridge.pickFeedbackMedia = { callback ->
            pendingPick = callback
            mediaPicker.launch(
                androidx.activity.result.PickVisualMediaRequest(
                    ActivityResultContracts.PickVisualMedia.ImageAndVideo
                )
            )
        }
        onDispose { AndroidHostPickerBridge.pickFeedbackMedia = null }
    }

    com.verse.explorer.app.ui.host.VerseFeedbackPage()
}

/**
 * 「皮肤库」路由：渲染共享页 [com.verse.explorer.app.ui.host.VerseSkinPage]，公开皮肤列表、
 * 当前换肤账号与换肤动作来自 [com.verse.explorer.app.ui.host.VerseSkinLibraryProvider]
 * （Android 实现见 host/AndroidHostServices.kt）。
 */
@Composable
private fun SkinLibraryRoute(navController: NavHostController) {
    com.verse.explorer.app.ui.host.VerseSkinPage(onBack = { navController.navigateUp() })
}

/**
 * 「设置」路由：渲染共享页 [com.verse.explorer.app.ui.host.VerseLauncherSettingsPage]（六个子页）。
 *
 * 三块平台内容以插槽注入：布局仓库（远端市场）、鼠标指针外形、关于页的致谢与许可。
 * Java 运行时管理与渲染器插件的入口由服务层桥接回导航。
 */
@Composable
private fun SettingsRoute(navController: NavHostController) {
    DisposableEffect(Unit) {
        AndroidHostPickerBridge.openJavaSettings = { navController.navigate(Screen.Java.route) }
        onDispose { AndroidHostPickerBridge.openJavaSettings = null }
    }

    com.verse.explorer.app.ui.host.VerseLauncherSettingsPage(
        repoContent = { onLayoutsChanged ->
            ControlLayoutsContent(showLocalLayouts = false, onLayoutsChanged = onLayoutsChanged)
        },
        pointerContent = { AndroidMousePointerSection() },
        aboutContent = { AndroidAboutExtras() }
    )
}

/**
 * 「联机」路由：渲染共享页 [com.verse.explorer.app.ui.host.VerseLanPage]。
 *
 * 子页由平台能力开关驱动：陶瓦联机 / 红石联机 / 本机局域网IP / 使用说明（安卓未接入
 * sculk 隧道，故无「联机隧道」）。能力与动作来自 `VerseLanProvider` /
 * `VerseTerracottaProvider`（Android 实现见 host/AndroidHostServices.kt）。
 */
@Composable
private fun LanRoute() {
    com.verse.explorer.app.ui.host.VerseLanPage()
}

/**
 * 页签切换策略:切换时清空返回栈并定位到目标页,
 * 保证返回键行为可预期、各页签状态独立,
 * 同时避免多层返回栈导致的行为不一致问题
 */
internal fun navigateToTab(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(0) { inclusive = true }
        launchSingleTop = true
    }
}

/**
 * 「下载 / 版本列表」路由：渲染共享页 [VerseVersionCatalogPage]，数据来自
 * [VerseVersionCatalogProvider]（Android 实现见 host/AndroidHostServices.kt）。
 *
 * 版本行点击的三种去向与旧页一致：Rust 版条目回版本详情、已安装页签进版本设置、
 * 其余进版本详情页（type/url 一并透传）。
 */
@Composable
internal fun VersionCatalogRoute(navController: NavHostController) {
    val service = VerseVersionCatalogProvider.service
    val lifecycleOwner = LocalLifecycleOwner.current

    // Rust 版准备流程在别的 Activity 跑完，回到前台重算「已安装」列表
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) service?.refresh("installed")
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    VerseVersionCatalogPage(
        onOpenDetail = { item ->
            navController.navigate(
                "version_detail/${item.id}" +
                    "?type=${item.typeKey}" +
                    "&url=${java.net.URLEncoder.encode(item.manifestUrl, "UTF-8")}"
            )
        },
        onOpenSettings = { id -> navController.navigate("version_settings/$id") },
        onOpenRust = { navController.navigate(Screen.Resources.route) }
    )
}

/**
 * 「版本下载 / 安装」路由：渲染共享页 [VerseVersionInstallPage]，安装状态与动作来自
 * [VerseVersionInstallProvider]（Android 实现见 host/AndroidHostServices.kt）。
 *
 * 命名输入框是平台对话框（[VersionNamingDialog]），以插槽形式注入共享页；
 * 冲突判定（已安装重名 / 带加载器时与基础原版同名）也由服务层给结论。
 */
@Composable
private fun VersionInstallRoute(
    navController: NavHostController,
    versionId: String,
    versionType: String,
    versionUrl: String
) {
    val service = VerseVersionInstallProvider.service
    VerseVersionInstallPage(
        versionId = versionId,
        versionType = versionType,
        versionUrl = versionUrl,
        onBack = { navController.popBackStack() },
        namingDialog = { gameVersion, selectedLoaderId, onDismiss, onConfirm ->
            VersionNamingDialog(
                gameVersion = gameVersion,
                selectedLoaderId = selectedLoaderId,
                conflictsWith = { name ->
                    service?.nameConflicts(versionId, name, selectedLoaderId != null) ?: false
                },
                onDismiss = onDismiss,
                onConfirm = onConfirm
            )
        }
    )
}

/**
 * 「已安装版本」路由：渲染共享页 [InstalledVersionsPage]，并补上只有 Android 才有的
 * 平台接线（SAF 目录 / 整合包选择、游戏目录的应用内文件夹浏览）。
 *
 * 这些选择器需要 Activity 结果回调，只能挂在组合里，所以由本组合体注册到
 * [AndroidHostPickerBridge]，服务层只负责转发。
 */
@Composable
private fun InstalledVersionsRoute(navController: NavHostController) {
    val context = LocalContext.current
    val service = VerseInstalledVersionProvider.service
    var pageTick by remember { mutableIntStateOf(0) }
    var horizonTick by remember { mutableIntStateOf(0) }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var browserDir by remember { mutableStateOf<File?>(null) }

    // Rust 版（引擎内置 APK）：准备完成后才作为一条已安装版本出现，
    // 准备流程在别的 Activity 里跑完，回到前台必须重算
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) horizonTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 添加游戏目录：启动链按真实文件路径读写游戏文件，
    // 因此仅接受能还原成绝对路径的共享存储目录（内置默认目录始终可用）
    val dirPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val path = treeUriToPath(uri)
        when {
            path == null -> toast(context, "仅支持选择本机共享存储中的目录")
            !GameConfig.addGameDir(context, path) -> toast(context, "该目录不可用或已在列表中")
            else -> {
                // 目录结构校验：启动器按 <目录>/versions/<版本> 读取版本，
                // 选错层级（如选了 versions 的上一层或游戏根目录）时明确提示，而不是静默显示 0 个版本
                val versionsDir = File(path, "versions")
                when {
                    !versionsDir.isDirectory ->
                        toast(context, "该文件夹下没有 versions 目录，请选择 .minecraft 目录")
                    versionsDir.listFiles()?.any { it.isDirectory } != true ->
                        toast(context, "该目录下还没有已安装的版本")
                }
                pageTick++
            }
        }
    }

    // 本地导入整合包：SAF 打开内部存储挑选 .zip/.mrpack 文件
    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) importUri = uri }

    DisposableEffect(Unit) {
        AndroidHostPickerBridge.onPickGameDir = { dirPicker.launch(null) }
        AndroidHostPickerBridge.onImportModpack = {
            importPicker.launch(
                arrayOf(
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/octet-stream",
                    "*/*"
                )
            )
        }
        AndroidHostPickerBridge.onOpenGameDir = { browserDir = GameConfig.getGameDir(context) }
        onDispose {
            AndroidHostPickerBridge.onPickGameDir = null
            AndroidHostPickerBridge.onImportModpack = null
            AndroidHostPickerBridge.onOpenGameDir = null
        }
    }

    // 用户拖/移过顺序（存在自定义排序）后才提供「恢复默认」
    val hasCustomOrder = remember(pageTick) {
        VersionOrderStore.get(context, GameConfig.activeDirPath(context)).isNotEmpty()
    }

    InstalledVersionsPage(
        refreshKey = pageTick + horizonTick,
        onInstall = { navController.navigate(Screen.Resources.route) },
        onOpenSettings = { id -> navController.navigate("version_settings/$id") },
        onBack = { navController.navigateUp() },
        onHome = { navigateToTab(navController, Screen.Home.route) },
        onAddGameDir = { service?.addGameDir() },
        onSwitchGameDir = { path ->
            service?.switchGameDir(path)
            pageTick++
        },
        onRemoveGameDir = { path ->
            service?.removeGameDir(path)
            pageTick++
        },
        onOpenGameDir = { service?.openGameDir() },
        onCleanup = { pageTick++ },
        onImportModpack = { service?.importModpack() },
        // 选中即生效：直接回主页，主页会重读 last_version 刷新当前版本卡片
        onSelectedDone = { navigateToTab(navController, Screen.Home.route) },
        onReorder = { ids ->
            VersionOrderStore.save(context, GameConfig.activeDirPath(context), ids)
            pageTick++
        },
        onReorderReset = if (hasCustomOrder) {
            {
                VersionOrderStore.clear(context, GameConfig.activeDirPath(context))
                pageTick++
            }
        } else null,
        onTogglePinned = { id, pinned ->
            service?.setPinned(id, pinned)
            pageTick++
        },
        onToggleHomeCard = { id, on ->
            service?.setHomeCard(id, on)
            pageTick++
        }
    )

    ModpackImportFlow(
        importSource = importUri,
        onHandled = { importUri = null },
        onImported = { pageTick++ }
    )

    browserDir?.let { dir ->
        FolderBrowserDialog(title = "文件夹", startDir = dir, onDismiss = { browserDir = null })
    }
}

/**
 * 「版本设置」路由：渲染共享页 [VerseVersionSettingsPage]（概览 + 配置在共享层），
 * 模组 / 材质包 / 光影包 / 存档 / 安装加载器仍由 Android 侧以子页插槽注入。
 *
 * 图标选择、导出 zip、文件夹浏览、渲染器参数弹窗都需要 Activity 结果或本地弹窗，
 * 只能挂在组合里，所以由本组合体注册到 [AndroidHostPickerBridge]，服务层只负责转发。
 */
@Composable
private fun VersionSettingsRoute(navController: NavHostController, versionId: String) {
    val context = LocalContext.current
    val service = VerseVersionSettingsProvider.service
    var tick by remember { mutableIntStateOf(0) }
    var browserDir by remember { mutableStateOf<File?>(null) }
    var exportTarget by remember { mutableStateOf<String?>(null) }
    var iconTarget by remember { mutableStateOf<String?>(null) }
    var rendererConfig by remember { mutableStateOf<Pair<String, String>?>(null) }

    // 版本隔离开关决定「版本文件夹」等快捷操作落在 versions/<id> 还是游戏根目录
    val isolateGameDir = remember(versionId, tick) {
        service?.versionSettings(versionId)?.isolateGameDir ?: true
    }
    // 模组图标插槽需要模组目录的绝对路径
    val modsDirPath = remember(versionId) {
        val gameDir = GameConfig.getGameDir(context)
        val base = if (isolateGameDir) File(GameConfig.getVersionsDir(gameDir), versionId) else gameDir
        File(base, "mods").apply { mkdirs() }.absolutePath
    }

    // 导出整合包：把版本目录打包成 zip 写到用户选的位置
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val id = exportTarget
        exportTarget = null
        if (uri == null || id == null) return@rememberLauncherForActivityResult
        val versionDir = File(GameConfig.getVersionsDir(GameConfig.getGameDir(context)), id)
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                ZipOutputStream(out.buffered()).use { zip -> zipDirectory(versionDir, versionDir, zip) }
            } ?: error("无法写入所选位置")
        }.onSuccess {
            toast(context, "已导出 $id")
        }.onFailure {
            toast(context, "导出失败：${it.message}")
        }
    }

    // 自定义图标：写入 versions/<id>/modpack_icon.png，版本图标随之更新
    val iconPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val id = iconTarget
        iconTarget = null
        if (uri == null || id == null) return@rememberLauncherForActivityResult
        runCatching {
            val dir = File(GameConfig.getVersionsDir(GameConfig.getGameDir(context)), id)
            dir.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                File(dir, "modpack_icon.png").outputStream().use { input.copyTo(it) }
            } ?: error("无法读取所选图片")
        }.onSuccess {
            tick++
        }.onFailure {
            toast(context, "设置图标失败：${it.message}")
        }
    }

    // 实例目录 / 存档的导入导出：选择器在组合里，服务层只管把 Uri 落盘
    var pendingInstancePick by remember { mutableStateOf<((Uri?) -> Unit)?>(null) }
    var pendingWorldPick by remember { mutableStateOf<((Uri?) -> Unit)?>(null) }
    val instanceImportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val callback = pendingInstancePick
        pendingInstancePick = null
        callback?.invoke(uri)
    }
    val worldImportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val callback = pendingWorldPick
        pendingWorldPick = null
        callback?.invoke(uri)
    }
    val worldExportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val callback = pendingWorldPick
        pendingWorldPick = null
        callback?.invoke(uri)
    }

    DisposableEffect(Unit) {
        AndroidHostPickerBridge.onPickVersionIcon = { id ->
            iconTarget = id
            iconPicker.launch("image/*")
        }
        AndroidHostPickerBridge.onExportVersion = { id ->
            exportTarget = id
            exportLauncher.launch("$id.zip")
        }
        AndroidHostPickerBridge.onOpenVersionFolder = { dir -> browserDir = dir }
        AndroidHostPickerBridge.onOpenRendererConfig = { id, rendererId ->
            rendererConfig = id to rendererId
        }
        AndroidHostPickerBridge.onPickInstanceFile = { _, _, callback ->
            pendingInstancePick = callback
            instanceImportPicker.launch("*/*")
        }
        AndroidHostPickerBridge.onPickWorldFile = { _, callback ->
            pendingWorldPick = callback
            worldImportPicker.launch("*/*")
        }
        AndroidHostPickerBridge.onCreateWorldExport = { _, name, callback ->
            pendingWorldPick = callback
            worldExportPicker.launch("$name.zip")
        }
        onDispose {
            AndroidHostPickerBridge.onPickVersionIcon = null
            AndroidHostPickerBridge.onExportVersion = null
            AndroidHostPickerBridge.onOpenVersionFolder = null
            AndroidHostPickerBridge.onOpenRendererConfig = null
            AndroidHostPickerBridge.onPickInstanceFile = null
            AndroidHostPickerBridge.onPickWorldFile = null
            AndroidHostPickerBridge.onCreateWorldExport = null
        }
    }

    // 「安装加载器」子页与旧页一致：跳版本详情页的加载器安装，传入底层原版版本号
    val baseVersionId = remember(versionId) {
        val app = context.applicationContext as android.app.Application
        VersionsViewModel.shared(app).localVersions.value
            .firstOrNull { it.id == versionId }
            ?.inheritsFrom
            ?.takeIf { it.isNotBlank() }
            ?: versionId
    }

    VerseVersionSettingsPage(
        installedVersions = remember(versionId) { listOf(versionId) },
        onLaunch = {},
        onBack = { navController.navigateUp() },
        versionId = versionId,
        subPages = listOf(
            VerseVersionSubPage("loader", "安装加载器"),
            VerseVersionSubPage("mods", "模组管理"),
            VerseVersionSubPage("resourcepacks", "材质包管理"),
            VerseVersionSubPage("shaders", "光影包管理"),
            VerseVersionSubPage("saves", "存档管理")
        ),
        subPageContent = { key ->
            when (key) {
                "mods" -> InstalledModsPage(
                    versionId = versionId,
                    modIcon = { item ->
                        ModIconBox(
                            modFile = java.nio.file.Paths.get(modsDirPath, item.fileName),
                            logoPath = item.logoPath
                        )
                    }
                )
                "resourcepacks" -> VersionFolderPage(
                    versionId = versionId,
                    folder = "resourcepacks",
                    title = "材质包",
                    importLabel = "导入材质包"
                )
                "shaders" -> VersionFolderPage(
                    versionId = versionId,
                    folder = "shaderpacks",
                    title = "光影包",
                    importLabel = "导入光影包"
                )
                "saves" -> WorldsPage(
                    versionId = versionId,
                    worldIcon = { world -> WorldIcon(iconPath = world.iconPath) }
                )
                "loader" -> LoaderInstallPage(versionId = versionId)
                else -> Box(Modifier.fillMaxSize())
            }
        },
        onSubPageClick = { key ->
            if (key == "loader") {
                navController.navigate("version_detail/$baseVersionId?type=release&url=")
                true
            } else {
                false
            }
        },
        onHome = { navigateToTab(navController, Screen.Home.route) },
        // 版本隔离开关会影响「版本文件夹 / 存档 / 材质包」等子页的实际目录，改动后重算
        onSettingsChanged = { tick++ },
        refreshKey = tick
    )

    browserDir?.let { dir ->
        FolderBrowserDialog(title = "版本文件夹", startDir = dir, onDismiss = { browserDir = null })
    }

    rendererConfig?.let { (id, rendererId) ->
        RendererConfigDialog(
            rendererId = rendererId,
            rendererName = service?.rendererConfig(id)?.rendererName ?: rendererId,
            versionId = id,
            onDismiss = { rendererConfig = null }
        )
    }
}
