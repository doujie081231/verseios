package com.verse.explorer.ios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeUIViewController
import com.verse.explorer.app.ui.LauncherShell
import com.verse.explorer.app.ui.Screen
import com.verse.explorer.app.ui.components.PcFilterSelect
import com.verse.explorer.app.ui.VersePlatformServices
import com.verse.explorer.app.ui.decodeImageBitmap
import com.verse.explorer.app.launch.LaunchPhase
import com.verse.explorer.app.launch.LaunchState
import com.verse.explorer.app.launch.LaunchStep
import com.verse.explorer.app.ui.components.PcLaunchOverlay
import com.verse.explorer.app.ui.host.AccountSkinAvatar
import com.verse.explorer.app.ui.host.InstalledVersionsPage
import com.verse.explorer.app.ui.host.VerseInstallFlowCard
import com.verse.explorer.app.ui.host.VerseInstallUiState
import com.verse.explorer.app.ui.host.VerseFeedbackPage
import com.verse.explorer.app.ui.home.HomeHubState
import com.verse.explorer.app.ui.home.LocalHomeAvatar
import com.verse.explorer.app.ui.home.HomeVersionActions
import com.verse.explorer.app.ui.home.HomeVersionCardState
import com.verse.explorer.app.ui.home.HomeVersionCardStatus
import com.verse.explorer.app.ui.home.HomeVersionCardsSnapshot
import com.verse.explorer.app.ui.home.HomeVersionCardsSource
import com.verse.explorer.app.ui.home.LocalHomeVersionActions
import com.verse.explorer.app.ui.home.LocalHomeVersionCardsSource
import com.verse.explorer.app.ui.home.HomePageContent
import com.verse.explorer.app.ui.home.HomeVersionKind
import com.verse.explorer.app.ui.home.HomeVersionUi
import com.verse.explorer.app.ui.home.LocalHomeHub
import com.verse.explorer.app.ui.home.VerseKeyValueStore
import com.verse.explorer.app.ui.home.VerseStorageProvider
import com.verse.explorer.app.ui.host.DownloadPopup
import com.verse.explorer.app.ui.host.VerseAccountsPage
import com.verse.explorer.app.ui.host.VerseLanPage
import com.verse.explorer.app.ui.host.VerseLanProvider
import com.verse.explorer.app.ui.host.VerseModpackProvider
import com.verse.explorer.app.ui.host.VerseSettingsPage
import com.verse.explorer.app.ui.host.VerseTransferPage
import com.verse.explorer.app.ui.host.VerseVersionSettingsPage
import com.verse.explorer.app.ui.resources.DownloadPageFrame
import com.verse.explorer.app.ui.resources.ModListItemUi
import com.verse.explorer.app.ui.resources.RemoteImageLoader
import com.verse.explorer.app.ui.resources.ResourceCenterScreen
import com.verse.explorer.app.ui.resources.ResourceDetailPage
import com.verse.explorer.app.ui.resources.ResourceDetailUi
import com.verse.explorer.app.ui.resources.ResourceSearchPage
import com.verse.explorer.app.ui.resources.ResourceVersionDownloadState
import com.verse.explorer.app.ui.resources.ResourceVersionUi
import com.verse.explorer.app.ui.resources.VersionDetailPage
import com.verse.explorer.app.ui.resources.VersionDetailUi
import com.verse.explorer.app.ui.resources.VersionListItemUi
import com.verse.explorer.app.ui.resources.VersionsList
import com.verse.explorer.app.ui.resources.VersionsPageKind
import com.verse.explorer.app.ui.resources.formatFileSize
import com.verse.explorer.app.ui.resources.modGameVersionOptions
import com.verse.explorer.app.ui.resources.modLoaderOptions
import com.verse.explorer.app.ui.resources.modSourceOptions
import com.verse.explorer.app.ui.resources.resourceGameVersionOptions
import com.verse.explorer.app.ui.resources.resourceResolutionOptions
import com.verse.explorer.shared.resource.ModSummary
import com.verse.explorer.shared.resource.ModrinthRepository
import com.verse.explorer.shared.download.DownloadLocation
import com.verse.explorer.shared.download.ResourceDownloader
import com.verse.explorer.shared.download.fileSizeOrZero
import com.verse.explorer.shared.version.CategorizedVersions
import com.verse.explorer.shared.version.RemoteVersion
import com.verse.explorer.shared.version.VersionManifest
import com.verse.explorer.shared.version.VersionManifestRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.ui.theme.VerseExplorerTheme
import com.verse.explorer.cardgrid.state.rememberCardGridState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.refTo
import kotlinx.cinterop.toKString
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.posix.getenv
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell

import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController

/** 当前选择的版本在 NSUserDefaults 里的键（共享层只认这个键名） */


/** 版本设置伪路由：不属于一级页签，返回时回到主页 */
private const val VERSION_SETTINGS_ROUTE = "version_settings"

/** 已安装版本页伪路由：主页点当前版本卡片进入 */
private const val INSTALLED_VERSIONS_ROUTE = "installed_versions"

fun MainViewController(): UIViewController {
    // 主页布局持久化：iOS 使用 NSUserDefaults，键名与 Android 语义一致
    VerseStorageProvider.store = UserDefaultsKeyValueStore()
    // 账户 / 设置 / 联机 / 传输的宿主服务（通过通知与 ObjC 桥通信）
    installIosHostServices()
    // 下载根目录：Documents/VerseExplorerX（iOS 沙盒内可写区域）
    NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
        .firstOrNull()
        ?.let { DownloadLocation.root = "$it/VerseExplorerX" }
    // 远程图片：模组图标等由共享 Ktor 拉取字节，平台解码器转位图
    RemoteImageLoader.load = { url ->
        ModrinthRepository.fetchBytes(url)?.let { decodeImageBitmap(it) }
    }
    // 共享层平台能力：打开链接 / 复制文本 / 版本信息
    VersePlatformServices.openUrl = { url ->
        NSURL.URLWithString(url)?.let {
            UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null)
        }
    }
    VersePlatformServices.copyText = { text ->
        UIPasteboard.generalPasteboard.string = text
    }
    val bundleInfo = NSBundle.mainBundle.infoDictionary
    VersePlatformServices.versionName =
        bundleInfo?.get("CFBundleShortVersionString") as? String ?: "1.0.0"
    VersePlatformServices.versionCode =
        (bundleInfo?.get("CFBundleVersion") as? String)?.toIntOrNull() ?: 1
    return ComposeUIViewController {
        VerseExplorerTheme { VerseIOSRoot() }
    }
}

@Composable
private fun VerseIOSRoot() {
    var currentRoute by remember { mutableStateOf(Screen.Home.route) }
    val gridState = rememberCardGridState()
    // 引擎启动状态：失败会回到可再次点击，成功则由原生 Surface 接管窗口
    var engineLaunching by remember { mutableStateOf(false) }
    var installedVersion by remember { mutableStateOf<String?>(null) }
    var engineState by remember { mutableStateOf("") }
    var engineMessage by remember { mutableStateOf<String?>(null) }
    var engineProgress by remember { mutableStateOf(0f) }
    // 记录最近一次启动/安装动作，供启动失败弹窗里的「重试」使用
    var lastEngineTarget by remember { mutableStateOf<String?>(null) }
    var lastEngineAction by remember { mutableStateOf("launch") }
    // 安装流程卡片数据（阶段 / 当前文件 / 字节数 / 速度）
    var installStage by remember { mutableStateOf("preparing") }
    var installFile by remember { mutableStateOf("") }
    var installDownloaded by remember { mutableStateOf(0L) }
    var installTotal by remember { mutableStateOf(0L) }
    var installSpeed by remember { mutableStateOf(0L) }
    // 安装完成计数：用于刷新「已安装」页签与主页启动卡
    var installTick by remember { mutableStateOf(0) }
    // 当前账户：主页账户卡片头像使用（进入主页时刷新，账户页切换后即时生效）
    var homeAccount by remember { mutableStateOf<com.verse.explorer.app.ui.host.VerseAccountUi?>(null) }
    LaunchedEffect(currentRoute) {
        if (currentRoute == Screen.Home.route) {
            homeAccount = runCatching {
                val list = com.verse.explorer.app.ui.host.VerseAccountProvider.service?.list().orEmpty()
                list.firstOrNull { it.selected } ?: list.firstOrNull()
            }.getOrNull()
        }
    }
    // 启动即预热版本清单：首次进入资源中心直接命中缓存，避免冷启动请求失败
    LaunchedEffect(Unit) {
        // 先注册引擎状态监听，再做版本清单预热：预热是网络请求，
        // 若放在前面，预热期间引擎回传的 preparing/installed 会被漏掉。
        NSNotificationCenter.defaultCenter.addObserverForName(
            name = "VerseEngineState",
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { notification ->
            val info = notification?.userInfo
            val state = info?.get("state") as? String ?: return@addObserverForName
            engineState = state
            engineMessage = info["message"] as? String
            engineProgress = (info["progress"] as? NSNumber)?.floatValue ?: engineProgress
            if (state == "downloading") {
                (info["stage"] as? String)?.takeIf { it.isNotBlank() }?.let { installStage = it }
                installFile = info["file"] as? String ?: ""
                installDownloaded = (info["downloaded"] as? NSNumber)?.longLongValue ?: installDownloaded
                installTotal = (info["total"] as? NSNumber)?.longLongValue ?: installTotal
                installSpeed = (info["speed"] as? NSNumber)?.longLongValue ?: 0L
            } else if (state == "installed") {
                installStage = "done"
            }
            // 原生层在 preparing 里带上目标版本/profile，供失败重试
            if (state == "preparing") {
                installStage = "preparing"
                installFile = ""
                installDownloaded = 0L
                installTotal = 0L
                installSpeed = 0L
                val versionId = info["versionId"] as? String
                val profile = info["profile"] as? String
                val isLaunch = (info["launch"] as? NSNumber)?.boolValue ?: true
                if (!versionId.isNullOrBlank()) {
                    lastEngineTarget = if (profile.isNullOrBlank()) versionId else "profile:$profile"
                    lastEngineAction = if (isLaunch) "launch" else "install"
                }
            }
            if (state == "installed") {
                // 已安装完成：遮罩先保留，由下方 LaunchedEffect 延迟收起，
                // 避免「准备一下就闪退消失」的观感
                installTick++
                (info["versionId"] as? String)?.takeIf { it.isNotBlank() }?.let {
                    installedVersion = it
                    VerseStorageProvider.store?.putString(CURRENT_VERSION_KEY, it)
                }
            } else if (state == "preparing" || state == "downloading" ||
                state == "launching" || state == "waiting_jit" || state == "error"
            ) {
                engineLaunching = true
            }
        }

        runCatching { VersionManifestRepository.fetch() }
        val stored = VerseStorageProvider.store?.getString(CURRENT_VERSION_KEY)
        installedVersion = when {
            stored == null -> null
            stored.startsWith("profile:") -> stored
            VerseEngineBridge.isInstalled(stored) -> stored
            else -> null
        } ?: VerseEngineBridge.firstInstalledVersion()
    }

    // 「安装完成」短暂停留后自动收起；失败则保留弹窗，由用户选择重试/关闭
    LaunchedEffect(engineState, engineLaunching) {
        if (!engineLaunching || engineState != "installed" || lastEngineAction == "install") return@LaunchedEffect
        delay(1200)
        engineState = ""
        engineLaunching = false
    }

    // 整合包安装完成：刷新主页卡片与已安装列表
    NSNotificationCenter.defaultCenter.addObserverForName(
        name = "VerseHostEvent",
        `object` = null,
        queue = NSOperationQueue.mainQueue
    ) { notification ->
        val action = notification?.userInfo?.get("action") as? String
        if (action == "modpack.changed") {
            installTick++
        }
    }

    // 统一启动入口：普通版本直接启动，整合包按 profile 启动
    fun launchTarget(target: String) {
        if (engineLaunching) return
        lastEngineTarget = target
        lastEngineAction = "launch"
        engineState = ""
        engineMessage = null
        engineProgress = 0f
        engineLaunching = true
        VerseStorageProvider.store?.putString(CURRENT_VERSION_KEY, target)
        if (target.startsWith("profile:")) {
            VerseEngineBridge.launchProfile(target.removePrefix("profile:"))
        } else {
            VerseEngineBridge.launch(target)
        }
    }

    // 安装按钮同样加节流：避免连续点击触发两个下载任务（KVO 重复注册曾导致崩溃）
    fun installTarget(target: String) {
        if (engineLaunching) return
        lastEngineTarget = target
        lastEngineAction = "install"
        engineState = ""
        engineMessage = null
        engineProgress = 0f
        installStage = "preparing"
        installFile = ""
        installDownloaded = 0L
        installTotal = 0L
        installSpeed = 0L
        engineLaunching = true
        VerseEngineBridge.install(target)
    }

    // 未安装任何版本时先指向「最新正式版」，点击启动会自动下载安装后再开游戏
    val launchVersionId = installedVersion ?: "latest-release"
    val launchDisplayName = if (launchVersionId.startsWith("profile:")) {
        launchVersionId.removePrefix("profile:")
    } else {
        installedVersion ?: "最新正式版"
    }
    val hub = HomeHubState(
        hasAccount = homeAccount != null,
        currentVersion = HomeVersionUi(
            id = launchVersionId,
            displayName = launchDisplayName
        ),
        currentVersionId = launchVersionId,
        launching = engineLaunching,
        // 点「当前版本」卡片进入已安装版本页（与 Android 一致）
        onOpenVersions = { currentRoute = INSTALLED_VERSIONS_ROUTE },
        onGoAccounts = { currentRoute = Screen.Accounts.route },
        onLaunch = { launchTarget(launchVersionId) }
    )
    // 主页账户头像：平台注入皮肤头实现（离线账户回退内置 Steve）
    val avatarSlot: (@Composable (Modifier) -> Unit)? = homeAccount?.let { acc ->
        val slot: @Composable (Modifier) -> Unit = { modifier ->
            AccountSkinAvatar(
                account = acc,
                modifier = modifier,
                shape = RoundedCornerShape(0.dp)
            )
        }
        slot
    }
    // 主页版本卡片数据源：已安装版本各生成一张卡片，安装/删除后刷新
    val versionCardsSource = remember { IosHomeVersionCardsSource() }
    LaunchedEffect(installTick) { versionCardsSource.refresh() }
    val versionActions = HomeVersionActions(
        onLaunch = { id -> launchTarget(id) },
        onOpenVersionSettings = { currentRoute = VERSION_SETTINGS_ROUTE }
    )
    Box(Modifier.fillMaxSize()) {
    LauncherShell(
        currentRoute = currentRoute,
        onNavigate = { currentRoute = it.route }
    ) {
        when (currentRoute) {
            Screen.Home.route -> CompositionLocalProvider(
                LocalHomeHub provides hub,
                LocalHomeVersionActions provides versionActions,
                LocalHomeVersionCardsSource provides versionCardsSource,
                LocalHomeAvatar provides avatarSlot
            ) {
                HomePageContent(gridState = gridState)
            }
            Screen.Resources.route -> IosResourceCenter(
                installTick = installTick,
                onSelectVersion = { id ->
                    installedVersion = id
                    VerseStorageProvider.store?.putString(CURRENT_VERSION_KEY, id)
                },
                onInstallVersion = { id -> installTarget(id) },
                onOpenSettingsVersion = { currentRoute = VERSION_SETTINGS_ROUTE }
            )
            Screen.Console.route -> VerseFeedbackPage()
            Screen.Accounts.route -> VerseAccountsPage()
            Screen.Settings.route -> VerseSettingsPage()
            Screen.Lan.route -> VerseLanPage()
            Screen.Transfer.route -> VerseTransferPage()
            INSTALLED_VERSIONS_ROUTE -> InstalledVersionsPage(
                refreshKey = installTick,
                onInstall = { currentRoute = Screen.Resources.route },
                onOpenSettings = { currentRoute = VERSION_SETTINGS_ROUTE },
                onBack = { currentRoute = Screen.Home.route }
            )
            VERSION_SETTINGS_ROUTE -> VerseVersionSettingsPage(
                installedVersions = VerseEngineBridge.installedVersions(),
                onLaunch = { id -> launchTarget(id) },
                onBack = { currentRoute = Screen.Home.route }
            )
            else -> {
                // 其余一级页签尚未迁移：先给出明确空态，避免点进来一片空白
                val label = com.verse.explorer.app.ui.mainNavItems
                    .firstOrNull { it.screen?.route == currentRoute }?.label ?: ""
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "「$label」模块正在迁移到 iOS",
                        fontSize = 14.sp,
                        color = VerseColors.PcTextSecondary
                    )
                }
            }
        }
    }
        if (engineLaunching && lastEngineAction == "install") {
            VerseInstallFlowCard(
                state = VerseInstallUiState(
                    stage = when {
                        engineState == "installed" -> "done"
                        engineState == "error" -> "failed"
                        else -> installStage
                    },
                    progress = engineProgress,
                    downloaded = installDownloaded,
                    totalBytes = installTotal,
                    speed = installSpeed,
                    currentFile = installFile,
                    error = if (engineState == "error") {
                        engineMessage ?: "安装失败，请检查网络后重试"
                    } else null,
                    done = engineState == "installed"
                ),
                onCancel = {
                    VerseEngineBridge.cancelInstall()
                    engineLaunching = false
                    engineState = ""
                },
                onRetry = {
                    val target = lastEngineTarget
                    engineLaunching = false
                    engineState = ""
                    if (target != null) installTarget(target)
                },
                onDismiss = {
                    engineLaunching = false
                    engineState = ""
                }
            )
        } else if (engineLaunching) {
            PcLaunchOverlay(
                launchState = engineLaunchState(engineState, engineMessage, engineProgress),
                onDismiss = {
                    engineLaunching = false
                    engineState = ""
                },
                onRetry = {
                    val target = lastEngineTarget
                    engineLaunching = false
                    engineState = ""
                    if (target != null) {
                        if (lastEngineAction == "install") installTarget(target) else launchTarget(target)
                    }
                },
                onFeedback = {
                    engineLaunching = false
                    engineState = ""
                    currentRoute = Screen.Console.route
                }
            )
        }
    }
}

/** 资源中心：左侧分类共享，右侧在数据层接入前展示对应分类的空态骨架 */
@Composable
private fun IosResourceCenter(
    installTick: Int,
    onSelectVersion: (String) -> Unit,
    onInstallVersion: (String) -> Unit,
    onOpenSettingsVersion: (String) -> Unit
) {
    ResourceCenterScreen { index, entry ->
        when (index) {
            0 -> IosDownloadPage(installTick, onSelectVersion, onInstallVersion, onOpenSettingsVersion)
            1 -> IosSearchCategory(
                projectType = "modpack",
                placeholder = "搜索整合包...",
                countLabel = "整合包",
                showLoader = true,
                showVersion = true,
                showResolution = false,
                versionOptions = modGameVersionOptions
            )
            2 -> IosSearchCategory(
                projectType = "mod",
                placeholder = "搜索模组...",
                countLabel = "模组",
                showLoader = true,
                showVersion = true,
                showResolution = false,
                versionOptions = modGameVersionOptions
            )
            3 -> IosSearchCategory(
                projectType = "resourcepack",
                placeholder = "搜索材质包...",
                countLabel = "材质包",
                showLoader = false,
                showVersion = true,
                showResolution = true,
                versionOptions = resourceGameVersionOptions
            )
            4 -> IosSearchCategory(
                projectType = "shader",
                placeholder = "搜索光影包...",
                countLabel = "光影包",
                showLoader = false,
                showVersion = false,
                showResolution = false,
                versionOptions = resourceGameVersionOptions
            )
            else -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "${entry.label} · iOS 端暂未接入",
                        fontSize = 12.sp,
                        color = VerseColors.PcTextMuted
                    )
                }
            }
        }
    }
}

/** 资源搜索：模组/整合包/材质包/光影共用，Modrinth 实时数据 */
@Composable
private fun IosSearchCategory(
    projectType: String,
    placeholder: String,
    countLabel: String,
    showLoader: Boolean,
    showVersion: Boolean,
    showResolution: Boolean,
    versionOptions: List<String>
) {
    var query by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var loaderFilter by rememberSaveable { mutableStateOf("自动") }
    var versionFilter by rememberSaveable { mutableStateOf("自动") }
    var resolutionFilter by rememberSaveable { mutableStateOf("全部") }
    var sourceFilter by rememberSaveable { mutableStateOf("") }
    var page by remember { mutableIntStateOf(0) }
    var totalHits by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<ModListItemUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<ModListItemUi?>(null) }

    val selects = buildList {
        if (showLoader) {
            add(
                PcFilterSelect(loaderFilter, modLoaderOptions.map { it to it }) {
                    loaderFilter = it
                    page = 0
                }
            )
        }
        if (showVersion) {
            add(
                PcFilterSelect(versionFilter, versionOptions.map { it to it }) {
                    versionFilter = it
                    page = 0
                }
            )
        }
        if (showResolution) {
            add(
                PcFilterSelect(resolutionFilter, resourceResolutionOptions.map { it to it }) {
                    resolutionFilter = it
                    page = 0
                }
            )
        }
        add(
            PcFilterSelect(sourceFilter, modSourceOptions) {
                sourceFilter = it
                page = 0
            }
        )
    }

    LaunchedEffect(
        submittedQuery, loaderFilter, versionFilter, resolutionFilter,
        sourceFilter, page, reloadKey
    ) {
        if (sourceFilter == "curseforge") {
            loading = false
            error = null
            items = emptyList()
            totalHits = 0
            return@LaunchedEffect
        }
        loading = true
        error = null
        try {
            val result = ModrinthRepository.search(
                query = submittedQuery,
                loader = when (loaderFilter) {
                    "自动", "全部" -> null
                    else -> loaderFilter.lowercase()
                },
                gameVersion = when (versionFilter) {
                    "自动", "全部" -> null
                    else -> versionFilter
                },
                page = page,
                projectType = projectType,
                resolution = if (resolutionFilter == "全部") null else resolutionFilter
            )
            totalHits = result.totalHits
            items = result.items.map { it.toUiItem() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = "获取${countLabel}列表失败: ${e.message}"
        } finally {
            loading = false
        }
    }

    val current = selected
    if (current != null) {
        IosResourceDetail(current, projectType, onBack = { selected = null })
        return
    }

    ResourceSearchPage(
        query = query,
        onQueryChange = { query = it },
        onSearch = {
            page = 0
            submittedQuery = query
        },
        selects = selects,
        placeholder = placeholder,
        countText = "共 $totalHits 个$countLabel",
        totalHits = totalHits,
        currentPage = page,
        loading = loading,
        error = error,
        items = items,
        onRetry = { reloadKey++ },
        onItemClick = { selected = it },
        onPrevPage = { if (page > 0) page-- },
        onNextPage = { if ((page + 1) * 15 < totalHits) page++ },
        emptyText = if (sourceFilter == "curseforge") "CurseForge 在 iOS 端暂未接入" else "未找到$countLabel"
    )
}

/** 项目详情：并发拉取项目信息与文件版本列表 */
@Composable
private fun IosResourceDetail(summary: ModListItemUi, projectType: String, onBack: () -> Unit) {
    var detail by remember(summary.id) { mutableStateOf<ResourceDetailUi?>(null) }
    var loading by remember(summary.id) { mutableStateOf(true) }
    var error by remember(summary.id) { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    // 下载状态：版本 id -> (状态, 进度)
    var downloadStates by remember(summary.id) {
        mutableStateOf<Map<String, Pair<ResourceVersionDownloadState, Float>>>(emptyMap())
    }
    // 下载弹窗（与 Android 一致的淡入/缩放动画）
    var popupVisible by remember(summary.id) { mutableStateOf(false) }
    var popupModpack by remember(summary.id) { mutableStateOf(false) }
    var popupTitle by remember(summary.id) { mutableStateOf(summary.title) }
    var popupState by remember(summary.id) { mutableStateOf("准备下载") }
    var popupProgress by remember(summary.id) { mutableStateOf<Float?>(null) }
    var popupStatus by remember(summary.id) { mutableStateOf<String?>(null) }
    var popupError by remember(summary.id) { mutableStateOf<String?>(null) }
    var popupDone by remember(summary.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(summary.id, reloadKey) {
        loading = true
        error = null
        try {
            coroutineScope {
                val projectDeferred = async { ModrinthRepository.getProject(summary.id) }
                val versionsDeferred = async { ModrinthRepository.getVersions(summary.id) }
                val project = projectDeferred.await()
                val versions = versionsDeferred.await()
                detail = ResourceDetailUi(
                    title = project.title,
                    author = summary.author,
                    downloads = project.downloads,
                    iconUrl = project.iconUrl,
                    description = project.description,
                    loaders = project.loaders,
                    gameVersions = project.gameVersions,
                    versions = versions.map { version ->
                        val target = downloadPath(summary.id, version.fileName.ifBlank { version.id })
                        ResourceVersionUi(
                            id = version.id,
                            versionNumber = version.versionNumber.ifBlank { version.name },
                            name = version.name,
                            gameVersions = version.gameVersions,
                            loaders = version.loaders,
                            datePublished = version.datePublished,
                            sizeText = formatFileSize(version.fileSize),
                            fileSizeBytes = version.fileSize,
                            fileUrl = version.fileUrl,
                            fileName = version.fileName,
                            downloadState = if (fileSizeOrZero(target) > 0) {
                                ResourceVersionDownloadState.DONE
                            } else {
                                ResourceVersionDownloadState.IDLE
                            }
                        )
                    }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = "获取项目详情失败: ${e.message}"
        } finally {
            loading = false
        }
    }

    val displayDetail = detail?.let { current ->
        current.copy(
            versions = current.versions.map { version ->
                val state = downloadStates[version.id] ?: return@map version
                version.copy(downloadState = state.first, progress = state.second)
            }
        )
    }

    ResourceDetailPage(
        detail = displayDetail,
        loading = loading,
        error = error,
        onBack = onBack,
        onRetry = { reloadKey++ },
        onDownload = { version ->
            val currentState = downloadStates[version.id]?.first
            if (currentState != ResourceVersionDownloadState.DOWNLOADING &&
                currentState != ResourceVersionDownloadState.DONE &&
                version.fileUrl.isNotBlank()
            ) {
                popupTitle = detail?.title ?: summary.title
                popupModpack = projectType == "modpack"
                popupVisible = true
                popupError = null
                popupDone = false
                popupStatus = version.sizeText
                if (projectType == "modpack") {
                    popupState = "正在安装整合包"
                    popupProgress = null
                    downloadStates = downloadStates + (version.id to (ResourceVersionDownloadState.DOWNLOADING to 0f))
                    VerseModpackProvider.service?.install(
                        title = popupTitle,
                        iconUrl = summary.iconUrl,
                        fileUrl = version.fileUrl,
                        fileSize = version.fileSizeBytes
                    )
                } else {
                popupState = "正在下载"
                popupProgress = 0f
                val target = downloadPath(summary.id, version.fileName.ifBlank { version.id })
                scope.launch {
                    downloadStates = downloadStates + (version.id to (ResourceVersionDownloadState.DOWNLOADING to 0f))
                    try {
                        ResourceDownloader.download(
                            url = version.fileUrl,
                            targetPath = target
                        ) { downloaded, total ->
                            val progress = if (total > 0) downloaded.toFloat() / total else 0f
                            popupProgress = progress.coerceIn(0f, 1f)
                            downloadStates = downloadStates + (
                                version.id to (ResourceVersionDownloadState.DOWNLOADING to progress.coerceIn(0f, 1f))
                                )
                        }
                        downloadStates = downloadStates + (version.id to (ResourceVersionDownloadState.DONE to 1f))
                        popupProgress = 1f
                        popupState = "正在写入游戏目录"
                        // 下载完成后放进实例目录，进游戏直接生效
                        val installed = installResourceFile(
                            projectType = projectType,
                            sourcePath = target,
                            fileName = version.fileName.ifBlank { version.id }
                        )
                        popupDone = true
                        popupState = if (installed) "安装完成" else "已下载"
                        popupStatus = if (installed) {
                            "已放入 ${resourceFolderName(projectType)} 目录，进游戏直接生效"
                        } else {
                            "未找到游戏实例目录，请先启动一次游戏再安装"
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        downloadStates = downloadStates + (version.id to (ResourceVersionDownloadState.FAILED to 0f))
                        popupError = e.message ?: "下载失败"
                        popupState = "下载失败"
                    }
                }
                }
            }
        }
    )

    // 整合包安装进度：由原生安装链路写入，弹窗轮询展示
    LaunchedEffect(popupVisible, popupModpack) {
        if (!popupVisible || !popupModpack) return@LaunchedEffect
        while (popupVisible) {
            val state = runCatching { VerseModpackProvider.service?.state() }.getOrNull()
            if (state != null && state.visible) {
                popupProgress = if (state.progress < 0f) null else state.progress
                popupState = when (state.phase) {
                    "done" -> "安装完成"
                    "error" -> "安装失败"
                    else -> "正在安装整合包"
                }
                if (state.status.isNotBlank()) popupStatus = state.status
                popupDone = state.phase == "done"
                popupError = state.error
                val target = detail?.versions?.firstOrNull { it.fileUrl.isNotBlank() }?.id
                if (target != null) {
                    val rowState = when (state.phase) {
                        "done" -> ResourceVersionDownloadState.DONE
                        "error" -> ResourceVersionDownloadState.FAILED
                        else -> ResourceVersionDownloadState.DOWNLOADING
                    }
                    downloadStates = downloadStates + (
                        target to (rowState to if (state.progress < 0f) 0f else state.progress)
                        )
                }
                if (popupDone || popupError != null) break
            }
            delay(700)
        }
    }

    DownloadPopup(
        visible = popupVisible,
        title = popupTitle,
        stateLabel = popupState,
        iconUrl = summary.iconUrl,
        progress = popupProgress,
        status = popupStatus,
        error = popupError,
        done = popupDone,
        onDismiss = {
            popupVisible = false
            if (popupModpack) {
                VerseModpackProvider.service?.dismiss()
            }
        }
    )
}

private fun resourceFolderName(projectType: String): String = when (projectType) {
    "mod" -> "mods"
    "resourcepack" -> "resourcepacks"
    "shader" -> "shaderpacks"
    else -> "游戏"
}

private fun downloadPath(projectId: String, fileName: String): String =
    DownloadLocation.resolve("downloads", projectId, fileName)

/** 把下载好的资源放进实例目录：模组/材质/光影分别落到 mods、resourcepacks、shaderpacks */
@OptIn(ExperimentalForeignApi::class)
private fun installResourceFile(projectType: String, sourcePath: String, fileName: String): Boolean {
    val dirName = when (projectType) {
        "mod" -> "mods"
        "resourcepack" -> "resourcepacks"
        "shader" -> "shaderpacks"
        else -> return false
    }
    val gameDir = getenv("GAME_DIR")?.toKString() ?: return false
    val fileManager = NSFileManager.defaultManager
    val directory = "$gameDir/$dirName"
    fileManager.createDirectoryAtPath(
        path = directory,
        withIntermediateDirectories = true,
        attributes = null,
        error = null
    )
    val destination = "$directory/$fileName"
    fileManager.removeItemAtPath(destination, null)
    return fileManager.copyItemAtPath(sourcePath, destination, null)
}

private fun ModSummary.toUiItem(): ModListItemUi {
    val loader = loaders.firstOrNull {
        it.lowercase() in setOf("fabric", "forge", "neoforge", "quilt")
    }
    val loaderLabel = when (loader?.lowercase()) {
        "fabric" -> "Fabric"
        "forge" -> "Forge"
        "neoforge" -> "NeoForge"
        "quilt" -> "Quilt"
        else -> null
    }
    return ModListItemUi(
        id = id,
        title = title,
        author = author,
        downloads = downloads,
        iconUrl = iconUrl,
        loaderLabel = loaderLabel,
        versionLabel = gameVersions.firstOrNull()
    )
}

@Composable
private fun IosDownloadPage(
    installTick: Int,
    onSelectVersion: (String) -> Unit,
    onInstallVersion: (String) -> Unit,
    onOpenSettingsVersion: (String) -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var manifest by remember { mutableStateOf<VersionManifest?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var localTick by remember { mutableIntStateOf(0) }
    var selectedVersion by remember { mutableStateOf<VersionListItemUi?>(null) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        try {
            manifest = VersionManifestRepository.fetch(forceRefresh = reloadKey > 0)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = "获取版本列表失败: ${e.message}"
        } finally {
            loading = false
        }
    }

    val categorized = remember(manifest) {
        manifest?.let { VersionManifestRepository.categorize(it) }
    }
    // 已安装页签由 InstalledVersionsPage 自行读取实例目录，这里只需在线清单
    val items = remember(categorized, tab) {
        if (tab == 4) emptyList() else categorized.toItems(tab)
    }

    val current = selectedVersion
    if (current != null) {
        IosVersionDetail(
            current,
            onBack = { selectedVersion = null },
            onInstall = { onInstallVersion(it) }
        )
        return
    }

    DownloadPageFrame(
        sourceLabel = "BMCLAPI 镜像",
        count = if (tab == 4) VerseEngineBridge.installedVersions().size else items.size,
        selectedTab = tab,
        onSelectTab = { tab = it },
        loading = loading
    ) {
        if (tab == 5) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Rust 版在 iOS 端暂不可用", fontSize = 12.sp, color = VerseColors.PcTextMuted)
            }
        } else if (tab == 4) {
            // 已安装版本页（与 Android 同一套卡片：分类筛选 + 启动/设置/删除）
            InstalledVersionsPage(
                refreshKey = installTick + localTick,
                onInstall = { tab = 0 },
                onOpenSettings = onOpenSettingsVersion
            )
        } else {
            VersionsList(
                items = items,
                installedTab = false,
                loading = loading,
                error = error,
                sourceLabel = "BMCLAPI 镜像",
                onRetry = { reloadKey++ },
                onItemClick = {
                    if (it.manifestUrl.isNotBlank()) {
                        selectedVersion = it
                    } else if (it.installed) {
                        // 已安装页签：点按即切换当前版本（主页启动卡随之更新）
                        onSelectVersion(it.id)
                    }
                },
                onDelete = { item ->
                    VerseEngineBridge.deleteVersion(item.id)
                    localTick++
                },
                emptyText = if (tab == 4) "暂无已安装版本" else "暂无可下载版本"
            )
        }
    }
}

/** 版本详情：读取版本 json，展示 Java/依赖库/客户端等信息 */
@Composable
private fun IosVersionDetail(
    item: VersionListItemUi,
    onBack: () -> Unit,
    onInstall: (String) -> Unit
) {
    var detail by remember(item.id) { mutableStateOf<VersionDetailUi?>(null) }
    var loading by remember(item.id) { mutableStateOf(true) }
    var error by remember(item.id) { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(item.id, reloadKey) {
        loading = true
        error = null
        try {
            val info = VersionManifestRepository.fetchVersionDetail(item.manifestUrl)
            detail = VersionDetailUi(
                id = info.id.ifBlank { item.id },
                typeLabel = versionTypeLabel(info.type),
                kind = versionKindOf(info.type),
                releaseDate = info.releaseTime.take(10),
                mainClass = info.mainClass,
                inheritsFrom = info.inheritsFrom,
                javaVersion = info.javaVersion,
                librariesCount = info.librariesCount,
                clientSizeText = formatFileSize(info.clientSize),
                assetIndexId = info.assetIndexId
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = "获取版本详情失败: ${e.message}"
        } finally {
            loading = false
        }
    }

    VersionDetailPage(
        detail = detail,
        loading = loading,
        error = error,
        onBack = onBack,
        onRetry = { reloadKey++ },
        installHint = "点击下方按钮安装该版本（内置 Java 运行时），安装完成后可在主页启动。",
        onInstall = { onInstall(item.id) }
    )
}

private fun versionTypeLabel(type: String): String = when (type) {
    "snapshot" -> "快照"
    "special" -> "愚人节"
    "old_alpha" -> "Old Alpha"
    "old_beta" -> "Old Beta"
    else -> "正式版"
}

private fun versionKindOf(type: String): HomeVersionKind = when (type) {
    "snapshot", "special" -> HomeVersionKind.SNAPSHOT
    "old_alpha", "old_beta" -> HomeVersionKind.OLD
    else -> HomeVersionKind.RELEASE
}

/** 分类结果按页签映射为共享列表行 */
private fun CategorizedVersions?.toItems(tab: Int): List<VersionListItemUi> {
    val categorized = this ?: return emptyList()
    return when (tab) {
        0 -> categorized.release.map { it.toUiItem(VersionsPageKind.RELEASE, "正式版") }
        1 -> categorized.snapshot.map { it.toUiItem(VersionsPageKind.SNAPSHOT, "快照") }
        2 -> categorized.special.map { it.toUiItem(VersionsPageKind.SPECIAL, "愚人节") }
        3 -> categorized.old.map {
            it.toUiItem(
                VersionsPageKind.OLD,
                if (it.type == "old_beta") "Old Beta" else "Old Alpha"
            )
        }
        else -> emptyList()
    }
}

private fun RemoteVersion.toUiItem(kind: VersionsPageKind, badge: String): VersionListItemUi =
    VersionListItemUi(
        id = id,
        displayName = id,
        kind = kind,
        badgeLabel = badge,
        meta = releaseTime.take(10),
        installed = false,
        rust = false,
        manifestUrl = url
    )

/** NSUserDefaults 键值存储：统一加前缀，避免与系统其它键冲突 */
private class UserDefaultsKeyValueStore : VerseKeyValueStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    private fun keyOf(key: String) = "verse.$key"

    override fun getString(key: String): String? = defaults.stringForKey(keyOf(key))

    override fun putString(key: String, value: String) {
        defaults.setObject(value, forKey = keyOf(key))
    }

    override fun remove(key: String) {
        defaults.removeObjectForKey(keyOf(key))
    }
}

/**
 * iOS 引擎桥：只通过通知与原生层通信，避免 Kotlin/Native 直接依赖 App 内的 ObjC 符号。
 * 安装与启动由 VerseEngineBridge.m 执行。
 */
@OptIn(ExperimentalForeignApi::class)
object VerseEngineBridge {
    private const val LAUNCH_NOTIFICATION = "VerseEngineLaunch"
    private const val INSTALL_NOTIFICATION = "VerseEngineInstall"

    /** 读取已安装版本（Amethyst 实例目录下的 versions/<id>/<id>.json） */
    fun firstInstalledVersion(): String? =
        installedVersions().filterNot { isLoaderVersion(it) }.maxOrNull()

    /** 已安装版本列表（升序） */
    fun installedVersions(): List<String> {
        val gameDir = getenv("GAME_DIR")?.toKString() ?: return emptyList()
        val fileManager = NSFileManager.defaultManager
        val versionsDir = "$gameDir/versions"
        val names = fileManager.contentsOfDirectoryAtPath(versionsDir, null) as? List<*> ?: return emptyList()
        return names.filterIsInstance<String>()
            .filter { fileManager.fileExistsAtPath("$versionsDir/$it/$it.json") }
            .sorted()
    }

    /** Fabric/Quilt/Forge 的 loader 版本不是独立实例，主页与默认启动都应跳过 */
    fun isLoaderVersion(versionId: String): Boolean =
        versionId.contains("fabric-loader-") || versionId.contains("quilt-loader-") ||
            versionId.contains("-forge-") || versionId.contains("neoforge-") ||
            versionId == "(Default)"

    /** 指定版本是否已安装 */
    fun isInstalled(versionId: String): Boolean {
        val gameDir = getenv("GAME_DIR")?.toKString() ?: return false
        return NSFileManager.defaultManager.fileExistsAtPath("$gameDir/versions/$versionId/$versionId.json")
    }

    /** 删除已安装版本目录（保留公共库与资源文件） */
    fun deleteVersion(versionId: String) {
        val gameDir = getenv("GAME_DIR")?.toKString() ?: return
        NSFileManager.defaultManager.removeItemAtPath("$gameDir/versions/$versionId", null)
    }

    /** 请求原生层安装并启动指定版本 */
    fun launch(versionId: String) {
        NSNotificationCenter.defaultCenter.postNotificationName(LAUNCH_NOTIFICATION, versionId)
    }

    /** 只安装指定版本，完成后由原生层回报 installed 状态 */
    fun install(versionId: String) {
        NSNotificationCenter.defaultCenter.postNotificationName(INSTALL_NOTIFICATION, versionId)
    }

    /** 取消正在进行的安装/下载 */
    fun cancelInstall() {
        NSNotificationCenter.defaultCenter.postNotificationName("VerseEngineCancelInstall", null)
    }

    /** 整合包等已保存 profile 的名称（gameDir 指向 custom_gamedir） */
    fun modpackProfiles(): List<String> {
        NSNotificationCenter.defaultCenter.postNotificationName(
            "VerseHostRequest",
            null,
            mapOf<Any?, Any?>("action" to "profiles.list")
        )
        val raw = NSUserDefaults.standardUserDefaults.stringForKey("verse.profiles.list")
            ?: return emptyList()
        return raw.split('\n').filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size >= 3 && parts[2] == "1") parts[0] else null
        }
    }

    /** 按 profile 启动（保留其 gameDir 与版本） */
    fun launchProfile(profileName: String) {
        NSNotificationCenter.defaultCenter.postNotificationName("VerseEngineLaunchProfile", profileName)
    }
}

/**
 * 主页版本卡片数据源：把已安装版本映射成卡片。
 * 卡片移除只影响网格，不删除已安装版本。
 */
@OptIn(ExperimentalForeignApi::class)
private class IosHomeVersionCardsSource : HomeVersionCardsSource {
    private val state = MutableStateFlow(HomeVersionCardsSnapshot(initialized = false))

    override val snapshots: Flow<HomeVersionCardsSnapshot> = state

    fun refresh() {
        val ids = VerseEngineBridge.installedVersions()
            .filterNot { VerseEngineBridge.isLoaderVersion(it) }
        val versionCards = ids.map { id ->
            HomeVersionCardState(
                cardId = "version:$id",
                versionId = id,
                status = HomeVersionCardStatus.AVAILABLE,
                version = HomeVersionUi(id = id, displayName = id)
            )
        }
        val modpackCards = VerseEngineBridge.modpackProfiles().map { name ->
            HomeVersionCardState(
                cardId = "profile:$name",
                versionId = "profile:$name",
                status = HomeVersionCardStatus.AVAILABLE,
                version = HomeVersionUi(id = "profile:$name", displayName = name)
            )
        }
        state.value = HomeVersionCardsSnapshot(
            initialized = true,
            cards = versionCards + modpackCards
        )
    }

    override fun removeCard(cardId: String) {
        state.value = state.value.copy(cards = state.value.cards.filterNot { it.cardId == cardId })
    }
}

/** 问题反馈页：运行日志 + 崩溃分析两个子页 */
@Composable
private fun IosConsolePage() {
    var tab by remember { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf("运行日志", "崩溃分析").forEachIndexed { index, label ->
                Text(
                    label,
                    fontSize = 14.sp,
                    fontWeight = if (tab == index) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (tab == index) VerseColors.PcAccent else VerseColors.PcTextMuted,
                    modifier = Modifier
                        .clickable { tab = index }
                        .padding(end = 18.dp, top = 4.dp, bottom = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (tab == 0) IosLogView() else IosCrashView()
    }
}

/**
 * 运行日志子页：读取引擎写出的 latestlog.txt（只取末尾 512KB），每 2 秒刷新，
 * 方便在设备上直接看到启动/安装失败原因。
 */
@Composable
private fun IosLogView() {
    var logLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var showOld by remember { mutableStateOf(false) }
    LaunchedEffect(showOld) {
        while (true) {
            logLines = readLogLines(showOld).takeLast(800)
            delay(2000)
        }
    }
    // 崩溃特征行：直接顶在页头，避免用户需要翻几百行日志才能看到原因
    val crashLine = remember(logLines) {
        logLines.lastOrNull { line ->
            line.contains("Crash report", ignoreCase = true) ||
                line.contains("FATAL", ignoreCase = true) ||
                line.contains("Exception in thread", ignoreCase = true) ||
                line.contains("OutOfMemoryError", ignoreCase = true)
        }
    }
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (showOld) "上次运行日志" else "运行日志",
                color = VerseColors.PcTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${logLines.size} 行 · 每 2 秒刷新",
                color = VerseColors.PcTextMuted,
                fontSize = 10.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (showOld) "看当前" else "看上次",
                color = VerseColors.PcAccent,
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable { showOld = !showOld }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Text(
                text = "复制",
                color = VerseColors.PcAccent,
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable {
                        UIPasteboard.generalPasteboard.string = logLines.joinToString("\n")
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Text(
                text = "分享",
                color = VerseColors.PcAccent,
                fontSize = 11.sp,
                modifier = Modifier
                    .clickable { VerseLanProvider.service?.shareLog() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        crashLine?.let { line ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                color = VerseColors.PcRed.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "检测到崩溃信息：$line",
                    color = VerseColors.PcRed,
                    fontSize = 11.sp,
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        if (logLines.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (showOld) "没有上次运行的日志" else "暂无日志，启动或安装后这里会显示最新日志",
                    color = VerseColors.PcTextMuted,
                    fontSize = 12.sp
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(logLines.size) { index ->
                    val line = logLines[index]
                    val lower = line.lowercase()
                    val color = when {
                        lower.contains("error") || lower.contains("exception") ||
                            lower.contains("fatal") -> VerseColors.PcRed
                        lower.contains("warn") -> VerseColors.PcOrange
                        else -> VerseColors.PcTextSecondary
                    }
                    Text(
                        text = line,
                        color = color,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun readLogLines(showOld: Boolean): List<String> {
    val home = getenv("AME_HOME")?.toKString() ?: return emptyList()
    val name = if (showOld) "latestlog.old.txt" else "latestlog.txt"
    return readTailText("$home/$name").lines().filter { it.isNotBlank() }
}

@OptIn(ExperimentalForeignApi::class)
private fun readTailText(path: String): String {
    val file = fopen(path, "r") ?: return ""
    return try {
        fseek(file, 0, SEEK_END)
        val size = ftell(file)
        val start = if (size > 512L * 1024L) size - 512L * 1024L else 0L
        fseek(file, start, SEEK_SET)
        val buffer = ByteArray(64 * 1024)
        val builder = StringBuilder()
        while (true) {
            val read = fread(buffer.refTo(0), 1uL, buffer.size.toULong(), file).toInt()
            if (read <= 0) break
            builder.append(buffer.decodeToString(0, read))
        }
        builder.toString()
    } finally {
        fclose(file)
    }
}

/**
 * 把引擎状态映射为启动弹窗的步骤模型（与 Android 的 PcLaunchOverlay 共用同一套 UI）。
 * 步骤顺序：账户验证 → 版本检查 → 游戏文件 → 构建参数 → 启动游戏。
 */
private fun engineLaunchState(state: String, message: String?, progress: Float): LaunchState {
    val base = listOf(
        LaunchStep("账户验证", "等待", "person"),
        LaunchStep("版本检查", "等待", "check"),
        LaunchStep("游戏文件", "等待", "download"),
        LaunchStep("构建参数", "等待", "build"),
        LaunchStep("启动游戏", "等待", "play")
    )
    fun stepsAt(current: Int, status: String): List<LaunchStep> = base.mapIndexed { index, step ->
        when {
            index < current -> step.copy(status = "完成")
            index == current -> step.copy(status = status)
            else -> step
        }
    }
    return when (state) {
        "preparing" -> LaunchState(
            phase = LaunchPhase.PREPARING,
            steps = stepsAt(1, "进行中..."),
            currentStepIndex = 1,
            message = message ?: "正在准备游戏文件…",
            isLaunching = true
        )
        "downloading" -> {
            val percent = (progress.coerceIn(0f, 1f) * 100).toInt()
            LaunchState(
                phase = LaunchPhase.FILE_CHECK,
                steps = stepsAt(2, "下载中 $percent%"),
                currentStepIndex = 2,
                message = message ?: "正在下载游戏文件（$percent%）",
                isLaunching = true
            )
        }
        "launching" -> LaunchState(
            phase = LaunchPhase.BUILD_ARGS,
            steps = stepsAt(3, "完成"),
            currentStepIndex = 3,
            message = "正在启动游戏…",
            isLaunching = true
        )
        "waiting_jit" -> LaunchState(
            phase = LaunchPhase.LAUNCHING,
            steps = stepsAt(4, "等待 JIT"),
            currentStepIndex = 4,
            message = message ?: "等待 JIT 启用…",
            isLaunching = true
        )
        "installed" -> LaunchState(
            phase = LaunchPhase.IDLE,
            steps = base.map { it.copy(status = "完成") },
            currentStepIndex = 4,
            message = "安装完成",
            isLaunching = false
        )
        "error" -> LaunchState(
            phase = LaunchPhase.FAILED,
            steps = stepsAt(1, "失败"),
            currentStepIndex = 1,
            message = message ?: "启动失败",
            isLaunching = false,
            errors = listOf(message ?: "启动失败，请查看运行日志")
        )
        else -> LaunchState(
            phase = LaunchPhase.PREPARING,
            steps = stepsAt(0, "进行中..."),
            currentStepIndex = 0,
            message = message ?: "正在准备启动…",
            isLaunching = true
        )
    }
}
