package com.verse.explorer.app.host

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.verse.explorer.app.MainActivity
import com.verse.explorer.app.MainLaunchCoordinator
import com.verse.explorer.app.VerseApplication
import com.verse.explorer.app.horizon.HorizonDatagenVersion
import com.verse.explorer.app.horizon.HorizonLauncher
import com.verse.explorer.app.horizon.HorizonPrep
import com.verse.explorer.app.horizon.HorizonPrepLog
import com.verse.explorer.app.ui.CleanupPlan
import com.verse.explorer.app.ui.buildCleanupPlan
import com.verse.explorer.app.ui.host.VerseFeedbackLog
import com.verse.explorer.app.ui.host.VerseFeedbackProvider
import com.verse.explorer.app.ui.host.VerseFeedbackService
import com.verse.explorer.app.ui.host.VerseGameDirUi
import com.verse.explorer.app.ui.host.VerseSettingsProvider
import com.verse.explorer.app.ui.host.VerseSettingsService
import com.verse.explorer.app.ui.host.VerseSettingsUi
import com.verse.explorer.app.ui.host.VerseUpdateUi
import com.verse.explorer.app.ui.host.VersePersonalizationProvider
import com.verse.explorer.app.ui.host.VersePersonalizationService
import com.verse.explorer.app.ui.host.VersePersonalizationUi
import com.verse.explorer.app.ui.host.VerseThemeOption
import com.verse.explorer.app.ui.host.VerseControlLayoutUi
import com.verse.explorer.app.ui.host.VerseControlLayoutsProvider
import com.verse.explorer.app.ui.host.VerseControlLayoutsService
import com.verse.explorer.app.ui.host.VerseControlSettingsProvider
import com.verse.explorer.app.ui.host.VerseControlSettingsService
import com.verse.explorer.app.ui.host.VerseControlSettingsUi
import com.verse.explorer.app.ui.host.VerseGamepadButtonUi
import com.verse.explorer.app.ui.host.VerseGamepadProvider
import com.verse.explorer.app.ui.host.VerseGamepadService
import com.verse.explorer.app.ui.host.VerseGamepadUi
import com.verse.explorer.core.data.GamepadBindingsRepository
import androidx.compose.ui.graphics.toArgb
import com.verse.explorer.app.data.VersePersonalization
import com.verse.explorer.app.ui.theme.VerseColors
import com.verse.explorer.app.ui.host.VerseHorizonProvider
import com.verse.explorer.app.ui.host.VerseHorizonService
import com.verse.explorer.app.ui.host.VerseInstalledVersionProvider
import com.verse.explorer.app.ui.host.VerseInstalledVersionService
import com.verse.explorer.app.ui.host.VerseInstalledVersionUi
import com.verse.explorer.app.ui.home.VersionCardManager
import com.verse.explorer.app.ui.home.VersionOrderStore
import com.verse.explorer.app.ui.isModdedVersion
import com.verse.explorer.app.ui.openFolderWithOtherApp
import com.verse.explorer.app.ui.renameVersion
import com.verse.explorer.app.ui.settingsLastVersion
import com.verse.explorer.app.ui.toast
import com.verse.explorer.app.ui.components.loadFullSkin
import com.verse.explorer.app.skin.SkinFigureRenderer
import com.verse.explorer.core.account.Account
import com.verse.explorer.core.account.AccountType
import com.verse.explorer.core.data.account.CapeRepository
import com.verse.explorer.core.data.account.MsSkinRepository
import com.verse.explorer.core.data.account.SkinUploadRepository
import com.verse.explorer.core.account.SkinItem
import com.verse.explorer.core.account.SkinApplier
import com.verse.explorer.core.account.SkinLibraryApi
import com.verse.explorer.core.account.VerseQuickLogin
import com.verse.explorer.app.ui.versionTypeLabel
import com.verse.explorer.app.viewmodel.AccountsViewModel
import com.verse.explorer.app.viewmodel.MicrosoftLoginState
import com.verse.explorer.app.viewmodel.VerseLoginState
import com.verse.explorer.app.viewmodel.VersionsViewModel
import com.verse.explorer.core.config.GameConfig
import com.verse.explorer.core.data.SettingsRepository
import com.verse.explorer.core.data.feedback.FeedbackRepository
import com.verse.explorer.core.data.VersionMetaRepository
import com.verse.explorer.core.data.VersionSettingsRepository
import com.verse.explorer.core.data.version.LoaderRepository
import com.verse.explorer.core.install.InstallStage
import com.verse.explorer.core.java.JavaRuntimeManager
import com.verse.explorer.core.data.java.JavaRuntimeRepository
import com.verse.explorer.app.launch.JvmArgsBuilder
import com.verse.explorer.app.ui.host.VerseJavaBuildUi
import com.verse.explorer.app.ui.host.VerseJavaProvider
import com.verse.explorer.app.ui.host.VerseJavaRuntimeUi
import com.verse.explorer.app.ui.host.VerseJavaService
import com.verse.explorer.core.version.MinecraftVersion
import com.verse.explorer.core.version.VersionType
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import com.verse.explorer.app.ui.host.VerseGlobalLaunchSummaryUi
import com.verse.explorer.app.ui.host.VerseAccountProvider
import com.verse.explorer.app.ui.host.VerseAccountService
import com.verse.explorer.app.ui.host.VerseAccountUi
import com.verse.explorer.app.ui.host.VerseAccountCapeUi
import com.verse.explorer.app.ui.host.VerseAccountDetailCapabilities
import com.verse.explorer.app.ui.host.VerseAccountDetailProvider
import com.verse.explorer.app.ui.host.VerseAccountDetailService
import com.verse.explorer.app.ui.host.VerseAccountDetailUi
import com.verse.explorer.app.ui.host.VerseAccountSkinUi
import com.verse.explorer.app.ui.host.VerseSkinLibraryItemUi
import com.verse.explorer.app.ui.host.VerseSkinLibraryPageUi
import com.verse.explorer.app.ui.host.VerseSkinLibraryProvider
import com.verse.explorer.app.ui.host.VerseSkinLibraryService
import com.verse.explorer.app.ui.host.VerseAuthlibProfileUi
import com.verse.explorer.app.ui.host.VerseAuthlibServerUi
import com.verse.explorer.app.ui.host.VerseInstanceFileUi
import com.verse.explorer.app.ui.host.VerseInstanceFilesProvider
import com.verse.explorer.app.ui.host.VerseInstanceFilesService
import com.verse.explorer.app.ui.host.VerseInstanceFilesUi
import com.verse.explorer.app.ui.host.VerseLoaderCurrentUi
import com.verse.explorer.app.ui.host.VerseLoaderInstallProvider
import com.verse.explorer.app.ui.host.VerseLoaderInstallService
import com.verse.explorer.app.ui.host.VerseLoaderOptionUi
import com.verse.explorer.app.ui.host.VerseLoaderVersionsUi
import com.verse.explorer.app.ui.host.VerseInstallLoaderUi
import com.verse.explorer.app.ui.host.VerseInstallLoaderVersionUi
import com.verse.explorer.app.ui.host.VerseVersionInstallProvider
import com.verse.explorer.app.ui.host.VerseVersionInstallService
import com.verse.explorer.app.ui.host.VerseVersionInstallUi
import com.verse.explorer.app.ui.host.verseInstallLoaderOptions
import com.verse.explorer.app.download.DownloadCenter
import com.verse.explorer.app.viewmodel.InstallState
import com.verse.explorer.core.util.NetworkUtils
import com.verse.explorer.app.ui.host.VerseModConflictResultUi
import com.verse.explorer.app.ui.host.VerseModConflictUi
import com.verse.explorer.app.ui.host.VerseModDetailUi
import com.verse.explorer.app.ui.host.VerseModItemUi
import com.verse.explorer.app.ui.host.VerseModUpdateResultUi
import com.verse.explorer.app.ui.host.VerseModUpdateUi
import com.verse.explorer.app.ui.host.VerseModsProvider
import com.verse.explorer.app.ui.host.VerseModsService
import com.verse.explorer.app.ui.host.VerseModsUi
import com.verse.explorer.app.ui.host.VerseVersionCatalogProvider
import com.verse.explorer.app.ui.host.VerseWorldBackupUi
import com.verse.explorer.app.ui.host.VerseWorldUi
import com.verse.explorer.app.ui.host.VerseWorldsProvider
import com.verse.explorer.app.ui.host.VerseWorldsService
import com.verse.explorer.app.ui.host.VerseWorldsUi
import com.verse.explorer.app.ui.host.VerseLanProvider
import com.verse.explorer.app.ui.host.VerseLanService
import com.verse.explorer.app.ui.host.VerseTerracottaProvider
import com.verse.explorer.app.ui.host.VerseTerracottaService
import com.verse.explorer.app.ui.host.VerseTerracottaUi
import com.verse.explorer.core.data.lan.LanNetworkScanner
import com.verse.explorer.app.terracotta.TerracottaController
import com.verse.explorer.app.terracotta.TerracottaMultiplayerDialog
import com.verse.explorer.app.ui.loaderLabel
import com.verse.explorer.app.ui.VerseRunGameRepository
import com.verse.explorer.app.game.LoaderTypeResolver
import com.verse.explorer.core.install.loader.FclLoaderInstaller
import com.verse.explorer.core.mod.ModConflictScanner
import com.verse.explorer.core.mod.ModLoaderManager
import com.verse.explorer.core.mod.ModLoaderType
import com.verse.explorer.core.mod.ModUpdateChecker
import com.verse.explorer.core.world.WorldManager
import com.tungsten.fclcore.mod.ModManager
import com.tungsten.fclcore.mod.ModLoaderType as FclModLoaderType
import com.verse.explorer.app.ui.queryDisplayName
import com.verse.explorer.app.ui.unzipInto
import com.verse.explorer.app.ui.host.VerseVersionCatalogService
import com.verse.explorer.app.ui.host.VerseVersionCatalogUi
import com.verse.explorer.app.ui.resources.RemoteImageLoader
import com.verse.explorer.app.ui.resources.VersionListItemUi
import com.verse.explorer.app.ui.resources.VersionsPageKind
import com.verse.explorer.app.ui.host.VerseRendererConfigUi
import com.verse.explorer.app.ui.host.VerseVersionOverviewUi
import com.verse.explorer.app.ui.host.VerseVersionSettingsProvider
import com.verse.explorer.app.ui.host.VerseVersionSettingsService
import com.verse.explorer.app.ui.host.VerseVersionSettingsUi
import com.verse.explorer.launcher.renderer.RendererManager
import com.verse.explorer.launcher.renderer.config.RendererConfigSpecs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Android 壳的宿主服务注入。
 *
 * 共享 UI（VerseUI 的 `ui/host`）只依赖 `Verse*Provider.service` 这些接口，
 * 平台细节全部收在这里。后续共享页面接入时在这里继续补实现即可，页面无需改动。
 */
internal fun installAndroidHostServices(context: Context) {
    val appContext = context.applicationContext ?: context
    VerseHorizonProvider.service = AndroidHorizonService(appContext)
    VerseInstalledVersionProvider.service = AndroidInstalledVersionService(appContext)
    VerseVersionSettingsProvider.service = AndroidVersionSettingsService(appContext)
    VerseAccountProvider.service = AndroidAccountService(appContext)
    VerseAccountDetailProvider.service = AndroidAccountDetailService(appContext)
    VerseSkinLibraryProvider.service = AndroidSkinLibraryService(appContext)
    VerseVersionCatalogProvider.service = AndroidVersionCatalogService(appContext)
    VerseInstanceFilesProvider.service = AndroidInstanceFilesService(appContext)
    VerseWorldsProvider.service = AndroidWorldsService(appContext)
    VerseModsProvider.service = AndroidModsService(appContext)
    VerseLoaderInstallProvider.service = AndroidLoaderInstallService(appContext)
    VerseVersionInstallProvider.service = AndroidVersionInstallService(appContext)
    VerseJavaProvider.service = AndroidJavaService(appContext)
    VerseFeedbackProvider.service = AndroidFeedbackService(appContext)
    VerseSettingsProvider.service = AndroidSettingsService(appContext)
    VersePersonalizationProvider.service = AndroidPersonalizationService(appContext)
    VerseControlLayoutsProvider.service = AndroidControlLayoutsService(appContext)
    VerseControlSettingsProvider.service = AndroidControlSettingsService(appContext)
    VerseGamepadProvider.service = AndroidGamepadService(appContext)
    VerseLanProvider.service = AndroidLanService(appContext)
    VerseTerracottaProvider.service = AndroidTerracottaService(appContext)
    installRemoteImageLoader(appContext)
}

/**
 * 共享页里的远程图片（账户皮肤、下载弹窗图标、资源搜索行）都通过
 * [RemoteImageLoader] 取位图；安卓侧用 Coil 实现，与旧页的 AsyncImage 共用同一套内存/磁盘缓存。
 */
private fun installRemoteImageLoader(context: Context) {
    RemoteImageLoader.load = { url ->
        runCatching {
            val request = ImageRequest.Builder(context)
                .data(url)
                // 硬件位图不能读回像素，转成 ImageBitmap 会抛异常
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request)
            (result as? SuccessResult)?.drawable?.toBitmap()?.asImageBitmap()
        }.getOrNull()
    }
}

/**
 * 系统选择器（SAF）只能由界面层注册（需要 Activity 结果回调），服务层通过这里转发：
 * 「已安装版本」「版本设置」路由在组合时挂上实现，离开页面时清空。
 */
internal object AndroidHostPickerBridge {
    var onPickGameDir: (() -> Unit)? = null
    var onImportModpack: (() -> Unit)? = null
    var onOpenGameDir: (() -> Unit)? = null

    /** 选择并写入版本图标 */
    var onPickVersionIcon: ((String) -> Unit)? = null

    /** 导出某个版本目录为 zip */
    var onExportVersion: ((String) -> Unit)? = null

    /** 在应用内文件夹浏览器打开某个目录 */
    var onOpenVersionFolder: ((File) -> Unit)? = null

    /** 打开渲染器参数配置弹窗 */
    var onOpenRendererConfig: ((String, String) -> Unit)? = null

    /** 实例目录导入：壳弹系统选择器，把选中的 Uri 交回（null = 取消） */
    var onPickInstanceFile: ((String, String, (Uri?) -> Unit) -> Unit)? = null

    /** Java 管理页导入本地运行时：壳弹系统选择器（zip），把选中的 Uri 交回（null = 取消） */
    var pickJavaArchive: (((Uri?) -> Unit) -> Unit)? = null

    /** 反馈页选择截图/视频：壳弹系统照片选择器，把选中的 Uri 列表交回 */
    var pickFeedbackMedia: (((List<Uri>) -> Unit) -> Unit)? = null

    /** 设置页「Java 运行时管理」入口：跳到 Java 管理页（导航只能由界面层执行） */
    var openJavaSettings: (() -> Unit)? = null

    /** 设置页导入渲染器插件（APK 安装器）：把结果 (是否已开始安装, 提示) 交回 */
    var pickRendererPlugin: (((Boolean, String?) -> Unit) -> Unit)? = null

    /** 个性化页导入背景：kind = image / video，把选中的 Uri 交回（null = 取消） */
    var pickBackground: ((String, (Uri?) -> Unit) -> Unit)? = null

    /** 触控布局导入：壳弹系统选择器（json），把选中的 Uri 交回（null = 取消） */
    var pickControlLayout: (((Uri?) -> Unit) -> Unit)? = null

    /** 账户详情导入皮肤 / 披风：壳弹系统图片选择器（第一个参数是 mime），把选中的 Uri 交回（null = 取消） */
    var pickAccountImage: ((String, (Uri?) -> Unit) -> Unit)? = null

    /** 存档导入：壳弹系统选择器 */
    var onPickWorldFile: ((String, (Uri?) -> Unit) -> Unit)? = null

    /** 存档导出：壳弹保存对话框，回传目标 Uri */
    var onCreateWorldExport: ((String, String, (Uri?) -> Unit) -> Unit)? = null
}

/**
 * Rust 版（Horizon）的 Android 实现：引擎 so 随 APK 收编（jniLibs/libhorizon.so）。
 *
 * 准备流程与 HorizonPrepActivity 完全一致（派生包 → 引擎下载约 700MB → 进游戏），
 * 区别只是把阶段文案/进度回吐给共享页面，由页面自己显示进度条。
 */
internal class AndroidHorizonService(private val context: Context) : VerseHorizonService {

    /** 回调统一回主线程：共享页面在回调里写 Compose 状态 */
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 准备流程比页面生命周期长（用户可能切走），用应用级作用域跑完 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * 引擎版本号：只有 so 真正随包收编时才返回版本，
     * 否则返回空串让页面走「引擎缺失」降级（与原先 isEnginePackaged 同一判定）。
     */
    override fun engineVersion(): String =
        if (HorizonLauncher.isEnginePackaged(context)) {
            HorizonLauncher.readMeta(context)?.version.orEmpty()
        } else ""

    /** 派生数据 + 26.3 游戏文件就绪（纯看磁盘标记，不加载引擎 so） */
    override fun isInstalled(): Boolean = HorizonPrep.isInstalled(context)

    override fun install(onStage: (String, Float) -> Unit, onResult: (Boolean, String?) -> Unit) {
        scope.launch {
            // ① 派生包（本地已有 → 官网/GitHub 通道 → 随包内置）
            val derived = HorizonPrep.ensureDerivedPack(context) { progress ->
                emit(onStage, progress)
            }
            if (derived.isFailure) {
                val ex = derived.exceptionOrNull()
                HorizonPrepLog.append(context, "失败: ${ex?.javaClass?.simpleName}: ${ex?.message}")
                mainHandler.post { onResult(false, ex?.message ?: "生成派生数据失败") }
                return@launch
            }
            // ② 交给引擎下载/解包游戏文件，进度来自 nativeStatus 轮询
            val engine = HorizonPrep.runEngineSetup(context) { progress ->
                emit(onStage, progress)
            }
            if (engine.isFailure) {
                val ex = engine.exceptionOrNull()
                HorizonPrepLog.append(context, "失败: ${ex?.javaClass?.simpleName}: ${ex?.message}")
                mainHandler.post { onResult(false, ex?.message ?: "准备游戏文件失败") }
                return@launch
            }
            // ③ 收尾：与准备页一致（落安装标记 → 语言表 → 媒体卫生 → 直接进游戏）
            HorizonPrep.markInstalled(context, true)
            HorizonPrep.ensureLangPack(context)
            runCatching { com.verse.explorer.app.util.MediaHygiene.ensure(context) }
            mainHandler.post {
                runCatching { HorizonLauncher.startGame(context) }
                onResult(true, null)
            }
        }
    }

    /** 已安装状态下的点击行为：进壳层 SetupActivity 启动游戏 */
    override fun launch() {
        runCatching { HorizonLauncher.startGame(context) }
    }

    /** 阶段文案 + 进度：fraction 为 0..1；无总量信息时不在这里造 -1（页面自己显示不确定进度） */
    private fun emit(onStage: (String, Float) -> Unit, progress: HorizonPrep.Progress) {
        val text = progress.text
        val fraction = progress.fraction
        mainHandler.post { onStage(text, fraction) }
    }
}

/**
 * 「已安装版本」的 Android 实现：数据与操作全部复用壳里原有实现
 * （VersionsViewModel / VersionMetaRepository / VersionCardManager / VersionOrderStore /
 * GameConfig / MainLaunchCoordinator），行为与原有 `InstalledVersionsScreen` 一致。
 */
internal class AndroidInstalledVersionService(private val context: Context) :
    VerseInstalledVersionService {

    private val viewModel: VersionsViewModel
        get() = VersionsViewModel.shared(context as Application)

    /** cleanupPreview() 与 cleanup() 之间复用同一份清理计划（预览一次、确认后执行） */
    private var pendingCleanup: CleanupPlan? = null

    override fun list(): List<VerseInstalledVersionUi> {
        // 与旧页「刷新」一致：先重扫磁盘再取列表
        runCatching { viewModel.loadLocalVersions() }
        // horizon-datagen 是生成派生数据用的一次性 Java 辅助版本，列表里必须隐藏
        val local = viewModel.localVersions.value.filterNot {
            it.id == HorizonDatagenVersion.VERSION_ID
        }
        val versions = if (HorizonPrep.isInstalled(context)) {
            local + HorizonLauncher.syntheticVersion()
        } else {
            local
        }
        val meta = versions.associate { it.id to VersionMetaRepository.get(context, it.id) }
        val selectedId = settingsLastVersion().orEmpty()
        val customOrder = VersionOrderStore.get(context, GameConfig.activeDirPath(context))
        val ordered = if (customOrder.isNotEmpty()) {
            // 用户拖过顺序后以自定义顺序为准，置顶只保留徽章、不再把图钉项拉回最前
            val rank = customOrder.withIndex().associate { it.value to it.index }
            versions.sortedWith(
                compareBy<MinecraftVersion> { rank[it.id] ?: Int.MAX_VALUE }
                    .thenBy { it.id.lowercase() }
            )
        } else {
            versions.sortedWith(
                compareByDescending<MinecraftVersion> { meta[it.id]?.pinned == true }
                    .thenBy { it.id.lowercase() }
            )
        }
        return ordered.map { version ->
            val horizon = HorizonLauncher.isHorizonVersion(version.id)
            val loader = version.loaderHint?.takeIf { it.isNotBlank() }
            val baseVersion = version.inheritsFrom?.takeIf { it.isNotBlank() }
            VerseInstalledVersionUi(
                id = version.id,
                // Rust 版内部 id 是 horizon-rust-26.3，列表里显示成 26.3
                displayName = if (horizon) "26.3" else version.id,
                kind = when (version.type) {
                    VersionType.SNAPSHOT -> "snapshot"
                    VersionType.OLD_ALPHA, VersionType.OLD_BETA -> "old"
                    else -> "release"
                },
                loader = loader,
                baseVersion = baseVersion,
                // 与旧页「模组」分类口径一致：整合包标记之外，没有加载器但 id 命中加载器/整合包
                // 关键词的版本也算模组（旧页 isModdedVersion 的兜底分支）
                isModpack = isModpackVersion(version.id) ||
                    (loader == null && isModdedVersion(version)),
                info = versionTypeLabel(version),
                selected = version.id == selectedId,
                summary = meta[version.id]?.summary.orEmpty(),
                pinned = meta[version.id]?.pinned == true,
                onHomeCard = VersionCardManager.hasCard(version.id),
                badge = if (horizon) "Rust" else null,
                accentKey = if (horizon) "rust" else null
            )
        }
    }

    /** 选中即生效：写 last_version，主页会重读它刷新当前版本卡片 */
    override fun select(id: String) {
        runCatching { SettingsRepository.setCustomSetting("last_version", id) }
    }

    /** 启动链路与主页一致（JRE 检查 / 参数注入 / 进 GameActivity 都由启动协调器负责） */
    override fun launch(id: String) {
        val activity = (context as? VerseApplication)?.currentActivity as? MainActivity
        if (activity == null) {
            HorizonPrepLog.append("启动 $id 失败：当前没有前台 MainActivity")
            return
        }
        MainLaunchCoordinator(activity).launchGame(id)
    }

    override fun delete(id: String) {
        delete(id) { _, _ -> }
    }

    override fun delete(id: String, onResult: (Boolean, String?) -> Unit) {
        val removed = runCatching { viewModel.deleteVersion(id) }.getOrDefault(false)
        if (removed) {
            runCatching { VersionMetaRepository.remove(context, id) }
            toast(context, "已删除 $id")
            onResult(true, null)
        } else {
            // 目录被占用时改名失败：不能假装删掉了，否则用户重下会撞「版本已存在」
            onResult(false, "删除失败：版本目录被占用，请关闭游戏后重试")
        }
    }

    override fun setPinned(id: String, pinned: Boolean) {
        runCatching { VersionMetaRepository.setPinned(context, id, pinned) }
    }

    override fun setHomeCard(id: String, on: Boolean) {
        runCatching {
            if (on) VersionCardManager.addCard(context, id)
            else VersionCardManager.removeByVersionId(context, id)
        }
    }

    override fun gameDirs(): List<Pair<String, String>> =
        GameConfig.getAddedDirs(context).map { path -> path to File(path).name.ifBlank { path } }

    override fun activeGameDir(): String? = GameConfig.activeDirPath(context)

    override fun switchGameDir(path: String) {
        GameConfig.setActiveDirPath(context, path.ifBlank { null })
        runCatching { viewModel.loadLocalVersions() }
    }

    override fun removeGameDir(path: String) {
        GameConfig.removeGameDir(context, path)
        runCatching { viewModel.loadLocalVersions() }
    }

    override fun addGameDir() {
        AndroidHostPickerBridge.onPickGameDir?.invoke()
    }

    override fun openGameDir() {
        AndroidHostPickerBridge.onOpenGameDir?.invoke()
    }

    override fun cleanupPreview(): List<String> {
        val plan = runCatching { buildCleanupPlan(GameConfig.getGameDir(context)) }.getOrNull()
        pendingCleanup = plan
        if (plan == null) return emptyList()
        if (plan.residue.isEmpty() && plan.orphanVersions.isEmpty()) return emptyList()
        // 与旧页清理弹窗逐字一致（页面把各行直接拼接）
        return buildList {
            add("将删除 ${plan.residue.size} 项下载残留（.part / .tmp / 分块缓存）")
            if (plan.orphanVersions.isNotEmpty()) {
                add(
                    "，以及 ${plan.orphanVersions.size} 个缺少版本 json 的版本目录：" +
                        plan.orphanVersions.take(8).joinToString("、") { it.name }
                )
            }
        }
    }

    override fun cleanup() {
        val plan = pendingCleanup ?: return
        pendingCleanup = null
        val total = plan.residue.size + plan.orphanVersions.size
        plan.residue.forEach { runCatching { it.deleteRecursively() } }
        plan.orphanVersions.forEach { runCatching { it.deleteRecursively() } }
        toast(context, "已清理 $total 项")
        runCatching { viewModel.loadLocalVersions() }
    }

    override fun importModpack() {
        AndroidHostPickerBridge.onImportModpack?.invoke()
    }

    /** 整合包版本目录里带 modpack.json（与 FCL 的 DefaultGameRepository.isModpack 同一判定） */
    private fun isModpackVersion(id: String): Boolean = runCatching {
        File(GameConfig.getVersionsDir(GameConfig.getGameDir(context)), id)
            .resolve("modpack.json")
            .isFile
    }.getOrDefault(false)
}

/**
 * 「版本设置」的 Android 实现：概览（描述/图标/重命名/导出/文件夹/删除）与
 * 版本独立配置，数据全部落在 `VersionSettingsRepository` / `VersionMetaRepository`。
 * 需要系统选择器或弹窗的动作经 [AndroidHostPickerBridge] 交给路由组合体。
 */
internal class AndroidVersionSettingsService(private val context: Context) : VerseVersionSettingsService {

    private val viewModel: VersionsViewModel
        get() = VersionsViewModel.shared(context as Application)

    private val settingsRepo: VersionSettingsRepository by lazy { VersionSettingsRepository(context) }

    override fun versionSettings(id: String): VerseVersionSettingsUi =
        settingsRepo.getVersionSettings(id).toUi()

    override fun saveVersionSettings(id: String, settings: VerseVersionSettingsUi) {
        settingsRepo.setVersionSettings(id, settings.toAndroid())
    }

    override fun specialize(id: String): VerseVersionSettingsUi = settingsRepo.specialize(id).toUi()

    override fun globalize(id: String) {
        settingsRepo.globalize(id)
    }

    override fun overview(id: String): VerseVersionOverviewUi {
        val version = runCatching {
            viewModel.localVersions.value.firstOrNull { it.id == id }
        }.getOrNull()
        val meta = runCatching { VersionMetaRepository.get(context, id) }
            .getOrDefault(VersionMetaRepository.VersionMeta())
        return VerseVersionOverviewUi(
            displayName = id,
            subtitle = version?.let { subtitleOf(it, id) }.orEmpty(),
            kind = when (version?.type) {
                VersionType.SNAPSHOT -> "snapshot"
                VersionType.OLD_ALPHA, VersionType.OLD_BETA -> "old"
                else -> "release"
            },
            loaderHint = version?.loaderHint?.takeIf { it.isNotBlank() },
            summary = meta.summary,
            customInfo = meta.customInfo
        )
    }

    override fun saveSummary(id: String, summary: String) {
        runCatching { VersionMetaRepository.setSummary(context, id, summary) }
    }

    override fun saveCustomInfo(id: String, info: String) {
        runCatching { VersionMetaRepository.setCustomInfo(context, id, info) }
    }

    override fun rename(id: String, newName: String, onResult: (Boolean, String?) -> Unit) {
        val ok = newName.isNotEmpty() && newName != id &&
            runCatching { renameVersion(context, id, newName) }.isSuccess
        if (!ok) {
            onResult(false, "重命名失败：名称不可用")
            return
        }
        runCatching {
            if (SettingsRepository.getCustomSetting("last_version") == id) {
                SettingsRepository.setCustomSetting("last_version", newName)
            }
            VersionMetaRepository.rename(context, id, newName)
        }
        onResult(true, null)
    }

    override fun setVersionIcon(id: String) {
        AndroidHostPickerBridge.onPickVersionIcon?.invoke(id)
    }

    override fun exportVersion(id: String) {
        AndroidHostPickerBridge.onExportVersion?.invoke(id)
    }

    override fun openVersionFolder(id: String, sub: String) {
        val base = versionBaseDir(id)
        AndroidHostPickerBridge.onOpenVersionFolder?.invoke(if (sub.isBlank()) base else File(base, sub))
    }

    override fun openVersionWithOtherApp(id: String) {
        runCatching { openFolderWithOtherApp(context, versionBaseDir(id)) }
    }

    override fun deleteVersion(id: String, onResult: (Boolean, String?) -> Unit) {
        val removed = runCatching { viewModel.deleteVersion(id) }.getOrDefault(false)
        if (removed) {
            runCatching { VersionMetaRepository.remove(context, id) }
            onResult(true, null)
        } else {
            onResult(false, "删除失败：版本目录被占用，请关闭游戏后重试")
        }
    }

    override fun graphicsBackendOptions(): List<Pair<String, String>> = listOf(
        "default" to "自动（默认）",
        "opengl" to "OpenGL",
        "vulkan" to "Vulkan"
    )

    override fun vulkanDriverOptions(): List<Pair<String, String>> = listOf(
        "system" to "系统驱动",
        "turnip" to "Turnip（Adreno 专用）"
    )

    /** 触控布局：CTRLMAP_PATH 下的 json（排除 Default），与旧页同一来源 */
    override fun controlLayoutChoices(): List<Pair<String, String>> = runCatching {
        val dir = File(net.kdt.pojavlaunch.Tools.CTRLMAP_PATH)
        dir.listFiles { f -> f.isFile && f.extension == "json" }
            ?.map { it.nameWithoutExtension }
            ?.filter { it != "Default" }
            ?.sorted()
            ?: emptyList()
    }.getOrDefault(emptyList()).map { it to it }

    override fun javaRuntimeChoices(): List<Pair<String, String>> = runCatching {
        JavaRuntimeManager.getInstalledRuntimes(context).map {
            it.name to "${it.name}（Java ${it.version}）"
        }
    }.getOrDefault(emptyList())

    override fun rendererChoices(): List<Pair<String, String>> = runCatching {
        RendererManager.availableRenderers(context).map { cfg -> cfg.id to cfg.displayLabel() }
    }.getOrDefault(emptyList())

    override fun globalLaunchSummary(): VerseGlobalLaunchSummaryUi {
        val backend = when (SettingsRepository.getGraphicsBackend()) {
            "opengl" -> "OpenGL"
            "vulkan" -> "Vulkan"
            else -> "自动"
        }
        val mem = SettingsRepository.getMaxMemory()
        return VerseGlobalLaunchSummaryUi(
            graphicsBackend = backend,
            renderer = SettingsRepository.getRenderer(),
            memory = if (mem > 0) "${mem} MB 上限（自动分配）" else "自动分配",
            debugLog = if (SettingsRepository.getDebugLog()) "开" else "关"
        )
    }

    override fun rendererConfig(id: String): VerseRendererConfigUi? {
        val effectiveId = versionSettings(id).renderer.ifBlank { SettingsRepository.getRenderer() }
        val renderer = runCatching { RendererManager.getRendererById(context, effectiveId) }
            .getOrNull() ?: return null
        val spec = runCatching { RendererConfigSpecs.of(effectiveId) }.getOrNull() ?: return null
        return VerseRendererConfigUi(
            rendererId = spec.rendererId,
            rendererName = renderer.displayName,
            description = "调整 ${renderer.displayName} 的驱动参数，下次启动生效"
        )
    }

    override fun openRendererConfig(id: String) {
        val cfg = rendererConfig(id) ?: return
        AndroidHostPickerBridge.onOpenRendererConfig?.invoke(id, cfg.rendererId)
    }

    /** 版本目录根：开启版本隔离时是 versions/<id>，否则是游戏根目录 */
    private fun versionBaseDir(id: String): File {
        val gameDir = GameConfig.getGameDir(context)
        return if (versionSettings(id).isolateGameDir) {
            File(GameConfig.getVersionsDir(gameDir), id)
        } else {
            gameDir
        }
    }

    /** 版本副标题：版本类型 + 基础版本 + 加载器（与旧页 versionSubtitle 一致） */
    private fun subtitleOf(version: MinecraftVersion, id: String): String {
        val base = version.inheritsFrom.orEmpty()
        val hint = version.loaderHint.orEmpty()
        return listOfNotNull(
            versionTypeLabel(version),
            if (base.isNotBlank() && base != id) "基于 $base" else null,
            hint.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
    }

    private fun VersionSettingsRepository.VersionSettings.toUi() = VerseVersionSettingsUi(
        usesGlobal = usesGlobal,
        java = java,
        maxMemory = maxMemory,
        minMemory = minMemory,
        autoMemory = autoMemory,
        javaArgs = javaArgs,
        minecraftArgs = minecraftArgs,
        notCheckJVM = notCheckJVM,
        notCheckGame = notCheckGame,
        notCheckMod = notCheckMod,
        serverIp = serverIp,
        isolateGameDir = isolateGameDir,
        graphicsBackend = graphicsBackend,
        vkDriverSystem = vkDriverSystem,
        renderer = renderer,
        driver = driver,
        debugLog = debugLog,
        forceResolution = forceResolution,
        width = width,
        height = height,
        controller = controller
    )

    private fun VerseVersionSettingsUi.toAndroid() = VersionSettingsRepository.VersionSettings(
        usesGlobal = usesGlobal,
        java = java,
        maxMemory = maxMemory,
        minMemory = minMemory,
        autoMemory = autoMemory,
        javaArgs = javaArgs,
        minecraftArgs = minecraftArgs,
        notCheckJVM = notCheckJVM,
        notCheckGame = notCheckGame,
        notCheckMod = notCheckMod,
        serverIp = serverIp,
        isolateGameDir = isolateGameDir,
        graphicsBackend = graphicsBackend,
        vkDriverSystem = vkDriverSystem,
        renderer = renderer,
        driver = driver,
        debugLog = debugLog,
        forceResolution = forceResolution,
        width = width,
        height = height,
        controller = controller
    )
}

/**
 * 「账户」的 Android 实现：包住现有的 [AccountsViewModel]（AccountManager / 微软设备码 /
 * authlib 皮肤站 / Verse 快捷登录状态机），共享页只拿到展示模型与结果回调。
 *
 * 内置浏览器的 WebView 覆盖层属于平台 UI，由路由组合体观察 [AccountsViewModel] 的状态渲染。
 */
internal class AndroidAccountService(private val context: Context) : VerseAccountService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val viewModel: AccountsViewModel
        get() = AccountsViewModel.shared(context as Application)

    /** Verse 快捷登录的状态观察任务（取消时一并停掉轮询） */
    private var verseJob: Job? = null

    override fun list(): List<VerseAccountUi> {
        // 与旧页 LaunchedEffect 一致：每次刷新都重新读库
        runCatching { kotlinx.coroutines.runBlocking { viewModel.loadAccounts() } }
        return viewModel.accounts.value.map { it.toUi() }
    }

    override fun createOffline(username: String, onResult: (Boolean, String?) -> Unit) {
        scope.launch {
            runCatching { viewModel.createOfflineAccount(username) }
                .onSuccess { onResult(true, "已添加离线账户 $username") }
                .onFailure { onResult(false, it.message ?: "添加失败") }
        }
    }

    override fun select(username: String, onResult: (Boolean, String?) -> Unit) {
        val account = viewModel.accounts.value.firstOrNull { it.username == username }
        if (account == null) {
            onResult(false, "账户不存在")
            return
        }
        scope.launch {
            runCatching { viewModel.selectAccount(account.id) }
                .onSuccess { onResult(true, null) }
                .onFailure { onResult(false, it.message ?: "切换失败") }
        }
    }

    override fun delete(username: String) {
        val account = viewModel.accounts.value.firstOrNull { it.username == username } ?: return
        scope.launch { runCatching { viewModel.removeAccount(account.id) } }
    }

    override fun loginMicrosoft(onResult: (Boolean, String?) -> Unit) {
        scope.launch {
            try {
                // 设备码 + 轮询由 ViewModel 负责；路由组合体据 Polling 状态弹出内置浏览器
                val deviceCode = viewModel.getDeviceCode()
                viewModel.startMicrosoftLogin(deviceCode)
                val terminal = viewModel.microsoftLoginState
                    .filter {
                        it is MicrosoftLoginState.Success ||
                            it is MicrosoftLoginState.Failed ||
                            it is MicrosoftLoginState.Cancelled
                    }
                    .first()
                when (terminal) {
                    is MicrosoftLoginState.Success ->
                        onResult(true, "微软账号登录成功：${terminal.account.username}")
                    is MicrosoftLoginState.Failed ->
                        onResult(false, terminal.message)
                    else -> onResult(false, "已取消登录")
                }
                viewModel.resetMicrosoftLogin()
            } catch (e: Exception) {
                onResult(false, e.message ?: "微软登录失败")
            }
        }
    }

    override fun supportsAuthlib(): Boolean = true

    override fun supportsVerseQuickLogin(): Boolean = true

    override fun authlibDefaultServer(): String =
        com.verse.explorer.core.account.VerseQuickLogin.DEFAULT_SERVER

    override fun verseQuickServerLabel(): String =
        authlibDefaultServer()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")

    override fun verifyAuthlibServer(server: String, onResult: (VerseAuthlibServerUi) -> Unit) {
        scope.launch {
            val info = runCatching { viewModel.verifyAuthlibServer(server) }.getOrNull()
            onResult(
                VerseAuthlibServerUi(
                    success = info?.success == true,
                    name = info?.serverName.orEmpty(),
                    description = info?.description.orEmpty()
                )
            )
        }
    }

    override fun loginAuthlib(
        server: String,
        username: String,
        password: String,
        onProfiles: (List<VerseAuthlibProfileUi>) -> Unit,
        onError: (String) -> Unit
    ) {
        scope.launch {
            try {
                val result = viewModel.authenticateAuthlib(server, username, password)
                val account = result.account
                val profiles = result.profiles
                when {
                    // 单角色：直接落库，无需再选角色
                    result.success && account != null -> {
                        viewModel.addAccount(account.copy(selected = true))
                        onProfiles(emptyList())
                    }
                    !profiles.isNullOrEmpty() ->
                        onProfiles(profiles.map { VerseAuthlibProfileUi(it.name, it.id) })
                    else -> onError(result.error ?: "登录失败")
                }
            } catch (e: Exception) {
                onError(e.message ?: "登录失败")
            }
        }
    }

    override fun completeAuthlib(
        server: String,
        username: String,
        password: String,
        profile: VerseAuthlibProfileUi,
        onResult: (Boolean, String?) -> Unit
    ) {
        scope.launch {
            try {
                val result = viewModel.authenticateAuthlibWithProfile(server, username, password, profile.id)
                val account = result.account
                if (result.success && account != null) {
                    viewModel.addAccount(account.copy(selected = true))
                    onResult(true, "已添加 ${profile.name}")
                } else {
                    onResult(false, result.error ?: "登录失败")
                }
            } catch (e: Exception) {
                onResult(false, e.message ?: "登录失败")
            }
        }
    }

    override fun loginVerseQuick(onState: (String, String?) -> Unit) {
        verseJob?.cancel()
        verseJob = scope.launch {
            viewModel.startVerseLogin()
            viewModel.verseLoginState.collect { state ->
                when (state) {
                    is VerseLoginState.Requesting -> onState("requesting", null)
                    is VerseLoginState.Waiting -> onState("waiting", null)
                    is VerseLoginState.Success -> {
                        onState("success", state.account.username)
                        verseJob?.cancel()
                    }
                    is VerseLoginState.Failed -> {
                        onState("failed", state.message)
                        verseJob?.cancel()
                    }
                    is VerseLoginState.Cancelled -> {
                        onState("cancelled", null)
                        verseJob?.cancel()
                    }
                    else -> Unit
                }
            }
        }
    }

    override fun cancelVerseQuick() {
        verseJob?.cancel()
        verseJob = null
        runCatching { viewModel.cancelVerseLogin() }
    }

    /**
     * 皮肤库：不再由平台页接管，共享账户页直接用同一份共享皮肤库页
     * （[VerseSkinLibraryProvider]）。Android 的账户详情仍可显式跳 `skin_library` 路由。
     */
    override fun openSkinLibrary(): Boolean = false

    /** 账户模型 → 共享展示模型 */
    private fun com.verse.explorer.core.account.Account.toUi() = VerseAccountUi(
        id = id.toString(),
        username = username,
        type = type.name.lowercase(),
        detail = when (type.name.lowercase()) {
            "microsoft" -> loginUsername.orEmpty()
            "authlib" -> serverUrl.orEmpty()
            else -> ""
        },
        selected = selected,
        uuid = uuid
    )
}

/**
 * 「账户详情」的 Android 实现：皮肤 / 披风库与微软官方换肤都由
 * [AccountsViewModel]、[CapeRepository]、[MsSkinRepository]、[SkinUploadRepository] 完成；
 * 本地图片选择需要系统选择器，经 [AndroidHostPickerBridge.pickAccountImage] 交给路由组合体。
 */
internal class AndroidAccountDetailService(private val context: Context) : VerseAccountDetailService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val viewModel: AccountsViewModel
        get() = AccountsViewModel.shared(context as Application)

    /** 共享层的账户 id 是字符串（用于跨端的稳定键），这里换回本地账户 */
    private fun findAccount(accountId: String): Account? =
        viewModel.accounts.value.firstOrNull { it.id.toString() == accountId }

    override suspend fun load(accountId: String): VerseAccountDetailUi = withContext(Dispatchers.IO) {
        val account = findAccount(accountId) ?: return@withContext VerseAccountDetailUi()
        // 3D 预览的皮肤来源解析与 FCLSkinViewer 共用同一套顺序（外置纹理 → 本地文件 → 网络 → 内置默认）
        val skin = loadFullSkin(context, account)?.asImageBitmap()
        val selectedCape = CapeRepository.selected(context, account.id)
        val capes = CapeRepository.list(context, account.id).map { cape ->
            VerseAccountCapeUi(id = cape.id, image = decodeBitmap(cape.file))
        }
        val skins = if (account.type == AccountType.MICROSOFT) {
            MsSkinRepository.list(context, account.id).map { item ->
                VerseAccountSkinUi(
                    id = item.id,
                    name = item.name,
                    model = item.model,
                    skin = MsSkinRepository.getSkinFile(context, account.id, item.id)?.let { decodeBitmap(it) }
                )
            }
        } else {
            emptyList()
        }
        VerseAccountDetailUi(
            skin = skin,
            cape = selectedCape?.let { decodeBitmap(it.file) },
            skins = skins,
            capes = capes,
            selectedCapeId = selectedCape?.id.orEmpty()
        )
    }

    override fun capabilities(): VerseAccountDetailCapabilities = VerseAccountDetailCapabilities(
        uploadOfflineSkin = true,
        importMicrosoftSkin = true,
        applyMicrosoftSkin = true,
        deleteMicrosoftSkin = true,
        importCape = true,
        fetchOfficialCape = true,
        selectCape = true
    )

    override fun canFetchOfficialCape(accountId: String): Boolean {
        val account = findAccount(accountId) ?: return false
        return !account.capeUrl.isNullOrBlank() ||
            (account.type == AccountType.AUTHLIB && !account.serverUrl.isNullOrBlank())
    }

    override suspend fun refreshSkin(accountId: String) {
        withContext(Dispatchers.IO) { runCatching { viewModel.loadAccounts() } }
    }

    override fun uploadOfflineSkin(accountId: String, onResult: (Boolean, String?) -> Unit) {
        val account = findAccount(accountId) ?: return onResult(false, "账户不存在")
        pickImage("image/png") { uri ->
            if (uri == null) return@pickImage
            scope.launch {
                val fileName = withContext(Dispatchers.IO) {
                    SkinUploadRepository.saveSkin(context, uri, account.id)
                }
                if (fileName == null) {
                    onResult(false, "皮肤保存失败")
                } else {
                    withContext(Dispatchers.IO) {
                        runCatching { viewModel.updateAccountSkin(account.id, fileName, "default") }
                    }
                    onResult(true, null)
                }
            }
        }
    }

    override fun importMicrosoftSkin(
        accountId: String,
        model: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val account = findAccount(accountId) ?: return onResult(false, "账户不存在")
        pickImage("image/*") { uri ->
            if (uri == null) return@pickImage
            scope.launch {
                val skin = withContext(Dispatchers.IO) {
                    MsSkinRepository.import(context, account.id, uri, model, "")
                }
                if (skin != null) onResult(true, null) else onResult(false, "皮肤导入失败")
            }
        }
    }

    override fun applyMicrosoftSkin(
        accountId: String,
        skinId: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val account = findAccount(accountId) ?: return onResult(false, "应用失败")
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                MsSkinRepository.apply(context, account, skinId)
            }
            if (result.success) {
                val skinUrl = result.skinUrl
                if (skinUrl != null) {
                    val model = withContext(Dispatchers.IO) {
                        MsSkinRepository.list(context, account.id).firstOrNull { it.id == skinId }?.model
                    } ?: "default"
                    withContext(Dispatchers.IO) {
                        runCatching { viewModel.updateAccountSkinUrl(account.id, skinUrl, model) }
                    }
                }
                onResult(true, "已应用到 Minecraft 官方")
            } else {
                onResult(false, result.error ?: "应用失败")
            }
        }
    }

    override fun deleteMicrosoftSkin(
        accountId: String,
        skinId: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val account = findAccount(accountId) ?: return onResult(false, "账户不存在")
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                MsSkinRepository.delete(context, account.id, skinId)
            }
            onResult(ok, if (ok) "已删除" else "删除失败")
        }
    }

    override fun importCape(accountId: String, onResult: (Boolean, String?) -> Unit) {
        val account = findAccount(accountId) ?: return onResult(false, "披风导入失败")
        pickImage("image/png") { uri ->
            if (uri == null) return@pickImage
            scope.launch {
                val capeId = withContext(Dispatchers.IO) {
                    CapeRepository.import(context, account.id, uri)
                }
                if (capeId == null) {
                    onResult(false, "披风导入失败")
                } else {
                    withContext(Dispatchers.IO) { CapeRepository.select(context, account.id, capeId) }
                    // 卡片预览用的是离屏 GL 渲染缓存，换披风后要清掉
                    runCatching { SkinFigureRenderer.clearCache() }
                    onResult(true, null)
                }
            }
        }
    }

    override fun fetchOfficialCape(accountId: String, onResult: (Boolean, String?) -> Unit) {
        val account = findAccount(accountId) ?: return onResult(false, "该账户没有官方披风")
        scope.launch {
            // 微软账户的披风来自账户记录的 capeUrl；外置登录（皮肤站）的披风在 yggdrasil
            // profile 的 textures.CAPE 里，取法对齐 ZL2 的 CapeFileDownloader
            val source = withContext(Dispatchers.IO) {
                val serverUrl = account.serverUrl
                when {
                    !account.capeUrl.isNullOrBlank() -> account
                    account.type == AccountType.AUTHLIB && !serverUrl.isNullOrBlank() -> {
                        val url = runCatching {
                            com.verse.explorer.core.account.AuthlibServices.authlibAuthenticator
                                .fetchCapeTextureUrl(serverUrl, account.uuid)
                        }.getOrNull()
                        url?.let { account.copy(capeUrl = it) } ?: account
                    }
                    else -> account
                }
            }
            val capeId = withContext(Dispatchers.IO) {
                CapeRepository.fetchOfficial(context, source)
            }
            if (capeId != null) onResult(true, null) else onResult(false, "该账户没有官方披风")
        }
    }

    override fun selectCape(accountId: String, capeId: String) {
        val account = findAccount(accountId) ?: return
        runCatching {
            CapeRepository.select(context, account.id, capeId)
            SkinFigureRenderer.clearCache()
        }
    }

    override fun toast(message: String) {
        com.verse.explorer.app.ui.toast(context, message)
    }

    /** 交给界面层弹系统图片选择器；选择器没注册时按取消处理 */
    private fun pickImage(mime: String, onPicked: (Uri?) -> Unit) {
        val pick = AndroidHostPickerBridge.pickAccountImage
        if (pick == null) onPicked(null) else pick(mime, onPicked)
    }

    private fun decodeBitmap(file: File) =
        runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
}

/**
 * 「皮肤库」的 Android 实现：公开皮肤列表来自 Verse 皮肤站（[SkinLibraryApi]），换肤直接作用于
 * 「当前选中的账号」（[SkinApplier]：微软走官方接口、外置走其验证服务器、离线落本地）。
 *
 * 站点地址的选法与旧页一致：外置登录账号用其验证服务器的 origin，其余账号回落官方皮肤站；
 * 卡片缩略图沿用 [SkinFigureRenderer] 的离屏人形渲染（与账户详情页同一套缓存）。
 */
internal class AndroidSkinLibraryService(private val context: Context) : VerseSkinLibraryService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val viewModel: AccountsViewModel
        get() = AccountsViewModel.shared(context as Application)

    private val api = SkinLibraryApi()
    private val quickLogin = VerseQuickLogin()

    /** 换肤的作用对象：当前选中的账号 */
    private fun currentAccount(): Account? = viewModel.selectedAccount.value

    override fun currentAccountName(): String? = currentAccount()?.username

    override suspend fun loadPage(page: Int): VerseSkinLibraryPageUi = withContext(Dispatchers.IO) {
        api.list(origin(), page).fold(
            onSuccess = { p ->
                VerseSkinLibraryPageUi(
                    page = p.page,
                    total = p.total,
                    items = p.items.map { it.toUi() }
                )
            },
            onFailure = { VerseSkinLibraryPageUi(page = page, error = it.message ?: "加载失败") }
        )
    }

    override suspend fun thumbnail(skin: VerseSkinLibraryItemUi): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val texture = RemoteImageLoader.get(skin.url) ?: return@withContext null
            runCatching {
                SkinFigureRenderer.renderFigure(texture.asAndroidBitmap(), null, "lib_${skin.id}")
                    ?.asImageBitmap()
            }.getOrNull()
        }

    override fun applySkin(skin: VerseSkinLibraryItemUi, onResult: (Boolean, String?) -> Unit) {
        val target = currentAccount()
        if (target == null) {
            onResult(false, "先在账户页添加一个账号")
            return
        }
        scope.launch {
            SkinApplier.apply(
                context = context,
                manager = VerseApplication.accountManager,
                account = target,
                skinUrl = skin.url,
                model = skin.model
            ).onSuccess { onResult(true, it) }
                .onFailure { onResult(false, it.message ?: "切换失败") }
        }
    }

    override fun refreshAccounts() {
        scope.launch { runCatching { viewModel.loadAccounts() } }
    }

    /** 有外置账号就用它的站点地址；离线 / 微软账号没有站点地址，回落到官方皮肤站 */
    private fun origin(): String {
        val verse = currentAccount()?.takeIf {
            it.type == AccountType.AUTHLIB && !it.serverUrl.isNullOrBlank()
        }
        return verse?.serverUrl?.let { quickLogin.originOf(it) }?.takeIf { it.isNotBlank() }
            ?: VERSE_SKIN_ORIGIN
    }

    private fun SkinItem.toUi() = VerseSkinLibraryItemUi(
        id = tid,
        name = name,
        model = model,
        url = url,
        likes = likes
    )

    private companion object {
        /** 没有外置登录账号时的回落站点（与旧页同一常量） */
        const val VERSE_SKIN_ORIGIN = "https://skin.verselauncher.cn"
    }
}

/**
 * 「下载 / 版本列表」的 Android 实现：把 [VersionsViewModel] 的远程清单与本地版本
 * 映射成共享页的展示模型，页签键与共享页一致（release / snapshot / special / old / installed）。
 */
internal class AndroidVersionCatalogService(private val context: Context) : VerseVersionCatalogService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val viewModel: VersionsViewModel
        get() = VersionsViewModel.shared(context as Application)

    /** 「已安装」页签的强制重算令牌（回到前台时 Horizon 就绪状态可能变化） */
    private val installedTick = MutableStateFlow(0)

    override fun sourceLabel(): String {
        val downloadSource = SettingsRepository.getDownloadSource()
        return com.verse.explorer.app.download.DownloadSourceManager.Source.entries
            .find { it.id == downloadSource }?.label ?: "BMCLAPI 镜像"
    }

    override fun observe(kind: String, onState: (VerseVersionCatalogUi) -> Unit): () -> Unit {
        val job = scope.launch { baseFlow(kind).collect { onState(it) } }
        return { job.cancel() }
    }

    override fun refresh(kind: String, force: Boolean) {
        if (kind == "installed") {
            runCatching { viewModel.loadLocalVersions() }
            installedTick.value++
        } else {
            viewModel.fetchRemoteVersions(forceRefresh = force)
        }
    }

    override fun delete(id: String, onResult: (Boolean, String?) -> Unit) {
        val removed = runCatching { viewModel.deleteVersion(id) }.getOrDefault(false)
        if (removed) {
            toast(context, "已删除 $id")
            onResult(true, null)
        } else {
            // 目录被占用时改名失败：不能假装删掉了，否则用户重下会撞「版本已存在」
            onResult(false, "删除失败：版本目录被占用，请关闭游戏后重试")
        }
    }

    private fun baseFlow(kind: String): Flow<VerseVersionCatalogUi> = when (kind) {
        "installed" -> combine(viewModel.localVersions, installedTick) { local, _ ->
            VerseVersionCatalogUi(items = installedItems(local))
        }
        "snapshot" -> remoteFlow(viewModel.snapshotVersions)
        "special" -> remoteFlow(viewModel.specialVersions)
        "old" -> remoteFlow(viewModel.oldVersions)
        else -> remoteFlow(viewModel.releaseVersions)
    }

    private fun remoteFlow(versions: StateFlow<List<MinecraftVersion>>): Flow<VerseVersionCatalogUi> =
        combine(viewModel.uiState, versions) { ui, list ->
            VerseVersionCatalogUi(
                loading = ui.isLoading,
                error = ui.error,
                items = list.map { it.toItemUi(installed = false) }
            )
        }

    /** 「已安装」页签：过滤内部 datagen 版本，Rust 版就绪时追加合成条目 */
    private fun installedItems(local: List<MinecraftVersion>): List<VersionListItemUi> {
        val visible = local.filterNot { it.id == HorizonDatagenVersion.VERSION_ID }
        val versions = if (HorizonPrep.isInstalled(context)) {
            visible + HorizonLauncher.syntheticVersion()
        } else {
            visible
        }
        return versions.map { it.toItemUi(installed = true) }
    }

    /** 版本模型 → 共享列表行（与旧 VersionsScreen 的 toListItemUi 逐字一致） */
    private fun MinecraftVersion.toItemUi(installed: Boolean): VersionListItemUi {
        val rust = HorizonLauncher.isHorizonVersion(id)
        val kind = when (type) {
            VersionType.SPECIAL -> VersionsPageKind.SPECIAL
            VersionType.SNAPSHOT -> VersionsPageKind.SNAPSHOT
            VersionType.OLD_ALPHA, VersionType.OLD_BETA -> VersionsPageKind.OLD
            else -> VersionsPageKind.RELEASE
        }
        val badgeLabel = when (type) {
            VersionType.SPECIAL -> "愚人节"
            VersionType.SNAPSHOT -> "快照"
            VersionType.OLD_ALPHA -> "Old Alpha"
            VersionType.OLD_BETA -> "Old Beta"
            else -> "正式版"
        }
        return VersionListItemUi(
            id = id,
            // Rust 版内部 id 是 horizon-rust-26.3，列表里显示成 26.3
            displayName = if (rust) "26.3" else id,
            kind = kind,
            badgeLabel = if (rust) "Rust" else badgeLabel,
            meta = if (rust) "已安装 · 原生引擎" else if (releaseTime.isNotEmpty()) releaseTime.take(10) else "",
            installed = installed,
            rust = rust,
            manifestUrl = url,
            typeKey = type.name.lowercase()
        )
    }
}

/** 字节数 → 人类可读体积（与旧存档页/资源页同一实现） */
private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
    else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
}

/** 毫秒时间戳 → yyyy-MM-dd HH:mm（与旧存档页一致） */
private fun formatDateTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

/** 版本（或游戏根）目录下某类资源目录的绝对路径 */
private fun instanceDirOf(context: Context, versionId: String, folder: String): File {
    val gameDir = GameConfig.getGameDir(context)
    val isolated = runCatching {
        VersionSettingsRepository(context).getVersionSettings(versionId).isolateGameDir
    }.getOrDefault(true)
    val base = if (isolated) File(GameConfig.getVersionsDir(gameDir), versionId) else gameDir
    return File(base, folder).apply { mkdirs() }
}

/**
 * 实例资源目录（材质包 / 光影包 / 模组）的 Android 实现：
 * 直接读写版本目录下的对应文件夹，导入走壳的系统选择器。
 */
internal class AndroidInstanceFilesService(private val context: Context) : VerseInstanceFilesService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ticks = mutableMapOf<String, MutableStateFlow<Int>>()

    private fun tickOf(key: String): MutableStateFlow<Int> = ticks.getOrPut(key) { MutableStateFlow(0) }

    override fun observe(
        versionId: String,
        folder: String,
        onState: (VerseInstanceFilesUi) -> Unit
    ): () -> Unit {
        val tick = tickOf("$versionId/$folder")
        val job = scope.launch {
            tick.collect {
                val snapshot = withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = instanceDirOf(context, versionId, folder)
                        val files = dir.listFiles()
                            ?.filter { it.isFile }
                            ?.sortedBy { it.name.lowercase() }
                            ?.map { file ->
                                VerseInstanceFileUi(
                                    name = file.name,
                                    sizeText = formatBytes(file.length()),
                                    enabled = !file.name.endsWith(".disabled")
                                )
                            }
                            ?: emptyList()
                        VerseInstanceFilesUi(files = files)
                    }.getOrElse {
                        VerseInstanceFilesUi(error = it.message ?: "读取目录失败")
                    }
                }
                onState(snapshot)
            }
        }
        return { job.cancel() }
    }

    override fun refresh(versionId: String, folder: String) {
        tickOf("$versionId/$folder").value++
    }

    override fun importFiles(versionId: String, folder: String, onResult: (Boolean, String?) -> Unit) {
        val pick = AndroidHostPickerBridge.onPickInstanceFile
        if (pick == null) {
            onResult(false, "当前页面不支持导入")
            return
        }
        pick(versionId, folder) { uri ->
            if (uri == null) return@pick
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = queryDisplayName(context, uri)
                        val dir = instanceDirOf(context, versionId, folder)
                        // 材质包 / 光影包允许直接拖入 zip，这里按扩展名解包到同名目录
                        if (name.endsWith(".zip", ignoreCase = true)) {
                            val target = File(dir, name.dropLast(4))
                            context.contentResolver.openInputStream(uri)?.use { unzipInto(it, target) }
                                ?: error("无法读取所选文件")
                        } else {
                            File(dir, name).outputStream().use { out ->
                                context.contentResolver.openInputStream(uri)?.use { it.copyTo(out) }
                                    ?: error("无法读取所选文件")
                            }
                        }
                        name
                    }
                }
                refresh(versionId, folder)
                result.onSuccess { onResult(true, "已导入 $it") }
                    .onFailure { onResult(false, "导入失败：${it.message ?: "未知错误"}") }
            }
        }
    }

    override fun deleteFile(
        versionId: String,
        folder: String,
        name: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { File(instanceDirOf(context, versionId, folder), name).deleteRecursively() }
                    .getOrDefault(false)
            }
            refresh(versionId, folder)
            onResult(ok, if (ok) "已删除 $name" else "删除失败：${name}")
        }
    }

    override fun toggleFile(
        versionId: String,
        folder: String,
        name: String,
        enabled: Boolean,
        onResult: (Boolean, String?) -> Unit
    ) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = instanceDirOf(context, versionId, folder)
                    val target = if (enabled) name.removeSuffix(".disabled") else "$name.disabled"
                    File(dir, name).renameTo(File(dir, target))
                }.getOrDefault(false)
            }
            refresh(versionId, folder)
            onResult(ok, if (ok) null else "操作失败")
        }
    }

    override fun openFolder(versionId: String, folder: String) {
        AndroidHostPickerBridge.onOpenVersionFolder?.invoke(instanceDirOf(context, versionId, folder))
    }

    override fun supportsToggle(folder: String): Boolean = folder == "mods"
}

/**
 * 存档页的 Android 实现：直接复用 [WorldManager]，体积/时间文案在这里格式化，
 * 导入导出走壳的系统选择器。
 */
internal class AndroidWorldsService(private val context: Context) : VerseWorldsService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tick = MutableStateFlow(0)
    private val busyTick = MutableStateFlow(false)

    private fun manager(versionId: String): WorldManager {
        val gameDir = GameConfig.getGameDir(context)
        val isolated = runCatching {
            VersionSettingsRepository(context).getVersionSettings(versionId).isolateGameDir
        }.getOrDefault(true)
        val base = if (isolated) File(GameConfig.getVersionsDir(gameDir), versionId) else gameDir
        // 备份放在版本（或游戏根）目录下的独立文件夹，不污染 saves
        return WorldManager(File(base, "saves"), File(base, "verse-world-backups"))
    }

    override fun observe(versionId: String, onState: (VerseWorldsUi) -> Unit): () -> Unit {
        val job = scope.launch {
            combine(tick, busyTick) { _, busy -> busy }.collect { busy ->
                val snapshot = withContext(Dispatchers.IO) {
                    runCatching {
                        val manager = manager(versionId)
                        VerseWorldsUi(
                            loading = false,
                            busy = busy,
                            worlds = manager.getWorlds().map { world ->
                                VerseWorldUi(
                                    id = world.folderName,
                                    name = world.name,
                                    sizeText = formatBytes(world.size),
                                    lastPlayedText = formatDateTime(world.lastPlayed),
                                    iconPath = world.iconPath
                                )
                            },
                            backups = manager.getBackups().map { backup ->
                                VerseWorldBackupUi(
                                    id = backup.id,
                                    worldName = backup.worldName,
                                    timeText = formatDateTime(backup.timestamp),
                                    sizeText = formatBytes(backup.size)
                                )
                            }
                        )
                    }.getOrElse { VerseWorldsUi(loading = false, busy = busy) }
                }
                onState(snapshot)
            }
        }
        return { job.cancel() }
    }

    override fun refresh(versionId: String) {
        tick.value++
    }

    override fun importWorld(versionId: String, onResult: (Boolean, String?) -> Unit) {
        val pick = AndroidHostPickerBridge.onPickWorldFile
        if (pick == null) {
            onResult(false, "当前页面不支持导入")
            return
        }
        pick(versionId) { uri ->
            if (uri == null) return@pick
            scope.launch {
                busyTick.value = true
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val temp = File(context.cacheDir, "world-import-${System.currentTimeMillis()}.zip")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            temp.outputStream().use { output -> input.copyTo(output) }
                        } ?: error("无法读取所选文件")
                        val importedName = manager(versionId).importWorld(temp)
                        temp.delete()
                        importedName
                    }
                }
                busyTick.value = false
                tick.value++
                result.onSuccess { name ->
                    if (name != null) onResult(true, "已导入存档：$name")
                    else onResult(false, "导入失败：文件不是有效的存档压缩包")
                }.onFailure { onResult(false, "导入失败：${it.message ?: "未知错误"}") }
            }
        }
    }

    override fun exportWorld(versionId: String, worldId: String, onResult: (Boolean, String?) -> Unit) {
        val create = AndroidHostPickerBridge.onCreateWorldExport
        if (create == null) {
            onResult(false, "当前页面不支持导出")
            return
        }
        val worldName = runCatching {
            manager(versionId).getWorlds().firstOrNull { it.folderName == worldId }?.name
        }.getOrNull() ?: return
        create(versionId, worldName) { uri ->
            if (uri == null) return@create
            scope.launch {
                busyTick.value = true
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val temp = File(context.cacheDir, "$worldName-export.zip")
                        val zipped = manager(versionId).exportWorld(worldName, temp)
                        if (zipped) {
                            context.contentResolver.openOutputStream(uri)?.use { output ->
                                temp.inputStream().use { input -> input.copyTo(output) }
                            }
                            temp.delete()
                            true
                        } else {
                            temp.delete()
                            false
                        }
                    }.getOrDefault(false)
                }
                busyTick.value = false
                tick.value++
                onResult(ok, if (ok) "已导出：$worldName" else "导出失败")
            }
        }
    }

    override fun backupWorld(versionId: String, worldId: String, onResult: (Boolean, String?) -> Unit) {
        val worldName = runCatching {
            manager(versionId).getWorlds().firstOrNull { it.folderName == worldId }?.name
        }.getOrNull() ?: return onResult(false, "存档不存在")
        runBusy({
            val ok = manager(versionId).createBackup(worldName) != null
            ok to (if (ok) "已备份：$worldName" else "备份失败")
        }, onResult)
    }

    override fun restoreBackup(versionId: String, backupId: String, onResult: (Boolean, String?) -> Unit) {
        val timeText = runCatching {
            manager(versionId).getBackups().firstOrNull { it.id == backupId }?.let {
                formatDateTime(it.timestamp)
            }
        }.getOrNull()
        runBusy({
            val ok = manager(versionId).restoreBackup(backupId)
            ok to (if (ok) "已恢复到 ${timeText.orEmpty()}" else "恢复失败")
        }, onResult)
    }

    override fun renameWorld(
        versionId: String,
        worldId: String,
        newName: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val oldName = runCatching {
            manager(versionId).getWorlds().firstOrNull { it.folderName == worldId }?.name
        }.getOrNull() ?: return onResult(false, "存档不存在")
        runBusy({
            val ok = manager(versionId).renameWorld(oldName, newName)
            ok to (if (ok) "已重命名为 $newName" else "重命名失败：名字已存在或不可用")
        }, onResult)
    }

    override fun deleteWorld(versionId: String, worldId: String, onResult: (Boolean, String?) -> Unit) {
        val worldName = runCatching {
            manager(versionId).getWorlds().firstOrNull { it.folderName == worldId }?.name
        }.getOrNull() ?: return onResult(false, "存档不存在")
        runBusy({
            val ok = manager(versionId).deleteWorld(worldName)
            ok to (if (ok) "已删除 $worldName" else "删除失败")
        }, onResult)
    }

    override fun deleteBackup(versionId: String, backupId: String, onResult: (Boolean, String?) -> Unit) {
        runBusy({
            val ok = manager(versionId).deleteBackup(backupId)
            ok to (if (ok) "已删除备份" else "删除失败")
        }, onResult)
    }

    private fun runBusy(
        block: suspend () -> Pair<Boolean, String?>,
        onResult: (Boolean, String?) -> Unit
    ) {
        scope.launch {
            busyTick.value = true
            val outcome = withContext(Dispatchers.IO) { runCatching { block() }.getOrElse { false to (it.message ?: "操作失败") } }
            busyTick.value = false
            tick.value++
            onResult(outcome.first, outcome.second)
        }
    }
}

/**
 * 模组页的 Android 实现：包住 [ModManager]（列表/启停/删除/回滚/导入）、
 * [ModConflictScanner]（冲突）与 [ModUpdateChecker]（更新检查与批量下载替换）。
 */
internal class AndroidModsService(private val context: Context) : VerseModsService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tick = MutableStateFlow(0)
    private var lastUpdates: List<ModUpdateChecker.ModUpdate> = emptyList()

    private fun runDirOf(versionId: String): File {
        val gameDir = GameConfig.getGameDir(context)
        val settings = VersionSettingsRepository(context).getVersionSettings(versionId)
        val isolated = settings.usesGlobal || settings.isolateGameDir
        return if (isolated) File(File(gameDir, "versions"), versionId) else gameDir
    }

    private fun manager(versionId: String): ModManager {
        val gameDir = GameConfig.getGameDir(context)
        return ModManager(VerseRunGameRepository(gameDir, runDirOf(versionId)), versionId)
    }

    private fun modsDir(versionId: String) = File(runDirOf(versionId), "mods")

    override fun observe(versionId: String, query: String, onState: (VerseModsUi) -> Unit): () -> Unit {
        val job = scope.launch {
            tick.collect {
                val snapshot = withContext(Dispatchers.IO) {
                    runCatching {
                        val manager = manager(versionId)
                        manager.repository.refreshVersions()
                        manager.refreshMods()
                        val keyword = query.trim()
                        val list = manager.mods
                            .filter { mod ->
                                keyword.isEmpty() ||
                                    (mod.name ?: "").contains(keyword, ignoreCase = true) ||
                                    (mod.fileName?.toString() ?: "").contains(keyword, ignoreCase = true)
                            }
                            .map { mod ->
                                VerseModItemUi(
                                    fileName = mod.fileName?.toString().orEmpty(),
                                    displayName = com.verse.explorer.app.data.ModTranslationMapper.translateFileName(
                                        mod.fileName?.toString().orEmpty()
                                    ) ?: (mod.name ?: mod.fileName)?.ifBlank { null } ?: "未知模组",
                                    loaderHint = loaderLabelOf(mod.modLoaderType),
                                    version = mod.version ?: "",
                                    authors = mod.authors ?: "",
                                    description = mod.description?.toString() ?: "",
                                    enabled = mod.isActive,
                                    logoPath = mod.logoPath
                                )
                            }
                        VerseModsUi(loading = false, mods = list)
                    }.getOrElse { VerseModsUi(loading = false, error = it.message ?: "模组列表加载失败") }
                }
                onState(snapshot)
            }
        }
        return { job.cancel() }
    }

    override fun refresh(versionId: String) {
        tick.value++
    }

    override fun importMods(versionId: String, onResult: (Boolean, String?) -> Unit) {
        val pick = AndroidHostPickerBridge.onPickInstanceFile
        if (pick == null) {
            onResult(false, "当前页面不支持导入")
            return
        }
        pick(versionId, "mods") { uri ->
            if (uri == null) return@pick
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = queryDisplayName(context, uri)
                        if (!name.endsWith(".jar", true) && !name.endsWith(".zip", true) &&
                            !name.endsWith(".litemod", true)
                        ) {
                            error("仅支持 .jar / .zip / .litemod 模组文件")
                        }
                        val dir = modsDir(versionId).apply { mkdirs() }
                        File(dir, name).outputStream().use { out ->
                            context.contentResolver.openInputStream(uri)?.use { it.copyTo(out) }
                                ?: error("无法读取所选文件")
                        }
                        name
                    }
                }
                tick.value++
                result.onSuccess { onResult(true, "已导入 $it") }
                    .onFailure { onResult(false, "导入失败：${it.message ?: "未知错误"}") }
            }
        }
    }

    override fun setEnabled(
        versionId: String,
        fileName: String,
        enabled: Boolean,
        onResult: (Boolean, String?) -> Unit
    ) {
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val manager = manager(versionId)
                    manager.repository.refreshVersions()
                    manager.refreshMods()
                    val target = manager.mods.firstOrNull { it.fileName?.toString() == fileName }
                        ?: error("模组不存在")
                    target.setActive(enabled)
                }
            }
            tick.value++
            outcome.onSuccess { onResult(true, null) }
                .onFailure { onResult(false, "操作失败：${it.message ?: "未知错误"}") }
        }
    }

    override fun deleteMod(versionId: String, fileName: String, onResult: (Boolean, String?) -> Unit) {
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val manager = manager(versionId)
                    manager.repository.refreshVersions()
                    manager.refreshMods()
                    val target = manager.mods.firstOrNull { it.fileName?.toString() == fileName }
                        ?: error("模组不存在")
                    manager.removeMods(target)
                }
            }
            tick.value++
            outcome.onSuccess { onResult(true, "已删除") }
                .onFailure { onResult(false, "删除失败：${it.message ?: "未知错误"}") }
        }
    }

    override fun detail(versionId: String, fileName: String): VerseModDetailUi? {
        val mod = runCatching {
            val manager = manager(versionId)
            manager.repository.refreshVersions()
            manager.refreshMods()
            manager.mods.firstOrNull { it.fileName?.toString() == fileName }
        }.getOrNull() ?: return null
        val rows = buildList {
            add("Mod ID" to (mod.id ?: ""))
            (mod.version ?: "").takeIf { it.isNotBlank() }?.let { add("版本" to it) }
            (mod.gameVersion ?: "").takeIf { it.isNotBlank() }?.let { add("游戏版本" to it) }
            (mod.authors ?: "").takeIf { it.isNotBlank() }?.let { add("作者" to it) }
            (mod.description?.toString() ?: "").takeIf { it.isNotBlank() }?.let { add("简介" to it) }
            add("文件" to (mod.file.fileName?.toString() ?: fileName))
            add("状态" to if (mod.isActive) "已启用" else "已禁用")
        }
        return VerseModDetailUi(
            title = (mod.name ?: mod.fileName)?.ifBlank { null } ?: "未知模组",
            subtitle = loaderLabelOf(mod.modLoaderType),
            rows = rows,
            oldFiles = mod.mod.oldFiles.mapNotNull { it.file?.fileName?.toString() }
        )
    }

    override fun rollback(
        versionId: String,
        fileName: String,
        oldFile: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val manager = manager(versionId)
                    manager.repository.refreshVersions()
                    manager.refreshMods()
                    val target = manager.mods.firstOrNull { it.fileName?.toString() == fileName }
                        ?: error("模组不存在")
                    val old = target.mod.oldFiles.firstOrNull { it.file?.fileName?.toString() == oldFile }
                        ?: error("旧版本已不存在")
                    manager.rollback(target, old)
                }
            }
            tick.value++
            outcome.onSuccess { onResult(true, "已回滚") }
                .onFailure { onResult(false, "回滚失败：${it.message ?: "未知错误"}") }
        }
    }

    override fun checkConflicts(versionId: String, onResult: (VerseModConflictResultUi) -> Unit) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ModConflictScanner.scan(modsDir(versionId)) }.getOrNull()
            }
            onResult(
                VerseModConflictResultUi(
                    hasConflict = result?.hasConflict == true,
                    modCount = result?.mods?.size ?: 0,
                    conflicts = result?.conflicts?.map {
                        VerseModConflictUi(it.kind.displayName, it.detail, it.files)
                    } ?: emptyList()
                )
            )
        }
    }

    override fun checkUpdates(versionId: String, onResult: (VerseModUpdateResultUi?, String?) -> Unit) {
        scope.launch {
            val gameDir = GameConfig.getGameDir(context)
            val jsonFile = File(File(GameConfig.getVersionsDir(gameDir), versionId), "$versionId.json")
            val json = runCatching {
                com.google.gson.JsonParser.parseString(jsonFile.readText()).asJsonObject
            }.getOrNull()
            val info = LoaderTypeResolver.resolve(json, versionId)
            val scanned = withContext(Dispatchers.IO) {
                runCatching { ModConflictScanner.scan(modsDir(versionId)) }.getOrNull()
            } ?: return@launch onResult(null, "检查更新失败：模组扫描失败")
            // 用「基础版本 + 实际加载器」筛选，避免拿加载器版本身的 id 去查导致空结果
            val result = ModUpdateChecker.checkUpdates(
                mods = scanned.mods,
                mcVersion = info.baseVersionId,
                loader = info.loaderType ?: "fabric"
            )
            result.onSuccess { r ->
                lastUpdates = r.updates
                onResult(
                    VerseModUpdateResultUi(
                        updates = r.updates.map {
                            VerseModUpdateUi(it.name, it.currentVersion, it.newVersion)
                        },
                        unknownCount = r.unknownCount
                    ),
                    null
                )
            }.onFailure { onResult(null, "检查更新失败：${it.message ?: "网络错误"}") }
        }
    }

    override fun applyUpdates(
        versionId: String,
        names: List<String>,
        onProgress: (Int, Int) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) {
        val updates = lastUpdates.filter { it.name in names }
        if (updates.isEmpty()) {
            onResult(false, "没有可更新的模组")
            return
        }
        scope.launch {
            val dir = modsDir(versionId)
            var success = 0
            val failed = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                updates.forEachIndexed { index, update ->
                    val temp = File(dir, "${update.fileName}.download")
                    val ok = runCatching {
                        val client = okhttp3.OkHttpClient.Builder()
                            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                            .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                            .build()
                        val request = okhttp3.Request.Builder()
                            .url(update.downloadUrl)
                            .header("User-Agent", "VerseExplorerX/0.1")
                            .build()
                        client.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) error("HTTP ${response.code}")
                            response.body?.byteStream()?.use { input ->
                                temp.outputStream().use { output -> input.copyTo(output) }
                            } ?: error("空响应")
                        }
                        if (temp.length() <= 0L) error("下载内容为空")
                        // 下载成功后才动旧文件，避免下载失败时丢模组
                        val target = File(dir, update.fileName)
                        val old = File(dir, update.currentFile)
                        if (target.exists() && target.name != update.currentFile) target.delete()
                        if (old.exists() && old.name != target.name) old.delete()
                        if (target.exists()) target.delete()
                        if (!temp.renameTo(target)) error("无法写入目标文件")
                        true
                    }.getOrElse {
                        temp.delete()
                        failed += "${update.name}（${it.message ?: "失败"}）"
                        false
                    }
                    if (ok) success++
                    withContext(Dispatchers.Main) { onProgress(index + 1, updates.size) }
                }
            }
            tick.value++
            val message = buildString {
                append("更新完成：成功 $success 个")
                if (failed.isNotEmpty()) append("，失败 ${failed.size} 个：${failed.joinToString("；")}")
            }
            onResult(true, message)
        }
    }

    private fun loaderLabelOf(type: FclModLoaderType?): String = loaderLabel(type)
}

/** 加载器安装页的 Android 实现：复用 FclLoaderInstaller 与 ModLoaderManager */
internal class AndroidLoaderInstallService(private val context: Context) : VerseLoaderInstallService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val loaderManager = ModLoaderManager()

    override fun current(versionId: String): VerseLoaderCurrentUi {
        val gameDir = GameConfig.getGameDir(context)
        val jsonFile = File(File(GameConfig.getVersionsDir(gameDir), versionId), "$versionId.json")
        val json = runCatching {
            com.google.gson.JsonParser.parseString(jsonFile.readText()).asJsonObject
        }.getOrNull()
        val info = LoaderTypeResolver.resolve(json, versionId)
        return VerseLoaderCurrentUi(
            versionId = versionId,
            baseVersionId = info.baseVersionId,
            installedLoaderLabel = LoaderTypeResolver.displayName(info.loaderType)
        )
    }

    override fun loaders(): List<VerseLoaderOptionUi> = listOf(
        ModLoaderType.FORGE,
        ModLoaderType.NEOFORGE,
        ModLoaderType.FABRIC,
        ModLoaderType.QUILT,
        ModLoaderType.OPTIFINE
    ).map { VerseLoaderOptionUi(it.apiId, it.displayName) }

    override fun targetVersionId(versionId: String, loaderId: String, loaderVersion: String): String {
        val base = current(versionId).baseVersionId
        return LoaderTypeResolver.targetVersionId(base, loaderId, loaderVersion)
    }

    override fun observeVersions(
        versionId: String,
        loaderId: String,
        onState: (VerseLoaderVersionsUi) -> Unit
    ): () -> Unit {
        val base = current(versionId).baseVersionId
        val type = loaderTypeOf(loaderId) ?: return {}
        val job = scope.launch {
            onState(VerseLoaderVersionsUi(loading = true))
            val result = withContext(Dispatchers.IO) {
                runCatching { loaderManager.fetchAvailableVersions(type, base) }
            }
            result.onSuccess { versions ->
                onState(
                    VerseLoaderVersionsUi(
                        loading = false,
                        error = if (versions.isEmpty()) "该加载器没有适用于 $base 的版本" else null,
                        versions = versions.map { VerseLoaderOptionUi(it.version, it.version) },
                        selected = versions.firstOrNull { it.stable }?.version
                            ?: versions.firstOrNull()?.version.orEmpty()
                    )
                )
            }.onFailure {
                onState(
                    VerseLoaderVersionsUi(
                        loading = false,
                        error = "获取版本列表失败：${it.message ?: "网络错误"}"
                    )
                )
            }
        }
        return { job.cancel() }
    }

    override fun install(
        versionId: String,
        loaderId: String,
        loaderVersion: String,
        onStage: (String, Float) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) {
        val gameDir = GameConfig.getGameDir(context)
        val base = current(versionId).baseVersionId
        val targetId = LoaderTypeResolver.targetVersionId(base, loaderId, loaderVersion)
        val targetDir = File(GameConfig.getVersionsDir(gameDir), targetId)
        // 已存在的同名加载器版本不重复安装，避免覆盖玩家可能已调好的配置
        if (targetDir.exists()) {
            onResult(false, "版本 $targetId 已存在，请直接在版本列表中切换使用")
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                FclLoaderInstaller.installFcl(
                    gameDir = gameDir,
                    versionId = base,
                    loaderType = loaderId,
                    loaderVersion = loaderVersion,
                    baseVersionId = base,
                    newVersionId = targetId,
                    progress = { message, value ->
                        onStage(message, value.coerceIn(0f, 1f))
                    }
                )
            }
            result.onSuccess {
                runCatching { VersionsViewModel.shared(context as Application).loadLocalVersions() }
                onResult(true, "已创建版本 $targetId，可在版本列表中切换使用")
            }.onFailure {
                onResult(false, "安装失败：${it.message ?: "未知错误"}")
            }
        }
    }

    private fun loaderTypeOf(loaderId: String): ModLoaderType? =
        listOf(
            ModLoaderType.FORGE,
            ModLoaderType.NEOFORGE,
            ModLoaderType.FABRIC,
            ModLoaderType.QUILT,
            ModLoaderType.OPTIFINE
        ).firstOrNull { it.apiId == loaderId }
}

/**
 * 「版本下载 / 安装」页的 Android 实现：安装状态与动作来自 [VersionsViewModel]，
 * 加载器可用版本来自 [LoaderRepository]，独占下载判断与最小化来自 [DownloadCenter]，
 * 移动数据判断来自 [NetworkUtils]。
 */
internal class AndroidVersionInstallService(private val context: Context) : VerseVersionInstallService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val viewModel: VersionsViewModel
        get() = VersionsViewModel.shared(context as Application)

    override fun observe(versionId: String, onState: (VerseVersionInstallUi) -> Unit): () -> Unit {
        val job = scope.launch {
            combine(viewModel.installState, DownloadCenter.minimizedKeys) { state, minimized ->
                state to minimized
            }.collect { (state, minimized) ->
                onState(state.toUi(minimized))
            }
        }
        return { job.cancel() }
    }

    /** 与共享页内置的六项同一份列表（避免两处文案漂移） */
    override fun loaders(): List<VerseInstallLoaderUi> = verseInstallLoaderOptions

    override fun fetchLoaderVersions(
        versionId: String,
        loaderId: String,
        onResult: (List<VerseInstallLoaderVersionUi>?, String?) -> Unit
    ) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when (loaderId) {
                        "fabric" -> LoaderRepository.fetchFabricVersions(versionId)
                        "forge" -> LoaderRepository.fetchForgeVersions(versionId)
                        "neoforge" -> LoaderRepository.fetchNeoForgeVersions(versionId)
                        "quilt" -> LoaderRepository.fetchQuiltVersions(versionId)
                        "optifine" -> LoaderRepository.fetchOptiFineVersions(versionId)
                        else -> emptyList()
                    }
                }
            }
            result.onSuccess { versions ->
                onResult(
                    versions.map { VerseInstallLoaderVersionUi(version = it.version, type = it.type) },
                    null
                )
            }.onFailure {
                // 与旧页一致：拉取失败只给一句「加载失败」
                onResult(null, "加载失败")
            }
        }
    }

    override fun canStartInstall(): Boolean = DownloadCenter.canStart(exclusive = true)

    override fun startInstall(
        versionId: String,
        versionType: String,
        versionUrl: String,
        installName: String,
        loaderId: String,
        loaderVersion: String?
    ) {
        // 与旧页一致：下载源选择不参与安装语义，这里同样不下发
        viewModel.installVersion(
            com.verse.explorer.core.version.MinecraftVersion(
                id = versionId,
                type = VersionType.entries.find { it.name.equals(versionType, ignoreCase = true) }
                    ?: VersionType.RELEASE,
                url = versionUrl,
                releaseTime = ""
            ),
            installName = installName.ifBlank { versionId },
            loaderType = loaderId.takeIf { it.isNotEmpty() },
            loaderVersion = loaderVersion
        )
    }

    override fun cancelInstall() {
        viewModel.cancelInstall()
    }

    override fun resetInstallState() {
        viewModel.resetInstallState()
    }

    override fun nameConflicts(versionId: String, name: String, hasLoader: Boolean): Boolean =
        // 已安装版本重名，或带加载器时与基础原版目录（真实 MC 版本号）同名：
        // 后者会让实例 versions/<name>/ 覆盖基础版本目录，必须禁止
        viewModel.versionIdConflicts(name) || (hasLoader && name == versionId)

    override fun isMobileNetwork(): Boolean = NetworkUtils.isMobileDataConnected(context)

    override fun minimize() {
        val state = viewModel.installState.value
        DownloadCenter.minimize("version-install:${state.installName.ifBlank { state.versionId }}")
    }

    override fun markResultNotified() {
        viewModel.markInstallResultNotified()
    }

    override fun openFolder(versionId: String) {
        AndroidHostPickerBridge.onOpenVersionFolder?.invoke(
            File(GameConfig.getVersionsDir(GameConfig.getGameDir(context)), versionId)
        )
    }

    /** 安装状态 → 共享页快照（阶段键与共享安装流程卡片一致） */
    private fun InstallState.toUi(minimized: Set<String>) = VerseVersionInstallUi(
        versionId = versionId,
        installing = isInstalling,
        completed = isCompleted,
        failed = isFailed,
        progressText = message,
        error = error,
        stage = when (stage) {
            InstallStage.PREPARING -> "preparing"
            InstallStage.DOWNLOADING_VERSION -> "version"
            InstallStage.DOWNLOADING_CLIENT -> "client"
            InstallStage.DOWNLOADING_LIBRARIES -> "libraries"
            InstallStage.DOWNLOADING_ASSETS -> "assets"
            InstallStage.EXTRACTING_NATIVES -> "files"
            InstallStage.COMPLETED -> "done"
            InstallStage.FAILED -> "failed"
        },
        progress = progress,
        downloaded = downloaded,
        totalBytes = totalBytes,
        speed = speed,
        currentFile = currentFile,
        installName = installName.ifBlank { versionId },
        minimized = minimized.any { it.startsWith("version-install:") },
        resultNotified = resultNotified
    )
}

/**
 * Java 管理页的安卓实现：运行时清单来自 [JavaRuntimeRepository]，
 * 默认版本/GC/自定义参数持久化在 [SettingsRepository]，安装走 [JavaRuntimeManager.installJre]，
 * 导入本地 zip 交给界面层注册的系统选择器（[AndroidHostPickerBridge.pickJavaArchive]）。
 */
internal class AndroidJavaService(private val context: Context) : VerseJavaService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun builds(): List<VerseJavaBuildUi> = listOf(
        VerseJavaBuildUi("8", "Java 8", "Minecraft 1.7 - 1.16"),
        VerseJavaBuildUi("17", "Java 17", "Minecraft 1.18 - 1.20.4"),
        VerseJavaBuildUi("21", "Java 21", "Minecraft 1.20.5 - 1.21.x"),
        VerseJavaBuildUi("25", "Java 25", "Minecraft 1.22+, 快照")
    )

    override fun installedRuntimes(): List<VerseJavaRuntimeUi> =
        JavaRuntimeRepository.loadInstalledRuntimes(context).map {
            VerseJavaRuntimeUi(
                version = it.version,
                name = it.name,
                arch = it.arch,
                path = it.path.absolutePath
            )
        }

    override fun selectedVersion(): String = SettingsRepository.getJavaVersion()

    override fun setSelectedVersion(version: String) {
        SettingsRepository.setJavaVersion(version)
    }

    override fun gcType(): String = SettingsRepository.getGcType()

    override fun setGcType(gc: String) {
        SettingsRepository.setGcType(gc)
    }

    override fun gcOptions(javaVersion: String): List<String> {
        val versionNum = javaVersion.toIntOrNull() ?: 17
        return JvmArgsBuilder.SUPPORTED_GC[versionNum] ?: listOf("G1GC")
    }

    override fun jvmArgsPreview(javaVersion: String, gcType: String): List<String> {
        val versionNum = javaVersion.toIntOrNull() ?: 17
        return JvmArgsBuilder.getJvmArgsPreview(versionNum, gcType)
    }

    override fun customJvmArgs(): String = SettingsRepository.getCustomJvmArgs()

    override fun setCustomJvmArgs(args: String) {
        SettingsRepository.setCustomJvmArgs(args)
    }

    override fun supportsInstall(): Boolean = true

    override fun supportsImport(): Boolean = true

    override fun install(
        version: String,
        onProgress: (String) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) {
        scope.launch {
            runCatching {
                onProgress("正在安装...")
                JavaRuntimeManager.installJre(context, "java$version") { progress ->
                    onProgress(progress.message)
                }
            }.onSuccess { result ->
                if (result.isSuccess) {
                    SettingsRepository.setJavaVersion(version)
                    onResult(true, null)
                } else {
                    onResult(false, "安装失败: ${result.exceptionOrNull()?.message ?: "未知错误"}")
                }
            }.onFailure {
                onResult(false, "安装异常: ${it.message}")
            }
        }
    }

    override fun importRuntime(
        onProgress: (String) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) {
        val picker = AndroidHostPickerBridge.pickJavaArchive
        if (picker == null) {
            onResult(false, "当前界面暂不支持选择文件")
            return
        }
        picker { uri ->
            if (uri == null) {
                onResult(false, "已取消")
            } else {
                scope.launch {
                    onProgress("正在导入 Java...")
                    runCatching {
                        val displayName = context.contentResolver
                            .query(uri, null, null, null, null)?.use { cursor ->
                                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                            } ?: uri.lastPathSegment ?: "imported-java"
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw Exception("无法读取所选文件")
                        input.use { JavaRuntimeManager.importJava(context, it, displayName) }
                    }.onSuccess { runtime ->
                        onResult(true, "导入完成：${runtime.name}（${runtime.arch}）")
                    }.onFailure {
                        onResult(false, "导入失败: ${it.message}")
                    }
                }
            }
        }
    }

    override fun refresh() = Unit
}

/**
 * 问题反馈页的安卓实现：环境信息、站点验证码与签名密钥、日志采集、截图选择、提交通道
 * 全部沿用 [FeedbackRepository]；选图交给界面层注册的系统照片选择器
 * （[AndroidHostPickerBridge.pickFeedbackMedia]）。
 */
internal class AndroidFeedbackService(private val context: Context) : VerseFeedbackService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 最近一次采集的日志文件：提交时按名字还原成 File */
    private var lastLogFiles: List<File> = emptyList()

    /** 页面加载时取过一次，提交时复用（与原版一致：只取一次） */
    private var signKey: String = ""

    override fun envRows(): List<Pair<String, String>> {
        val versionName = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "未知"
        return listOf(
            "启动器版本" to "VerseExplorer $versionName",
            "操作系统" to "Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MODEL}",
            "Java" to "Java ${SettingsRepository.getJavaVersion()}"
        )
    }

    override suspend fun fetchCaptcha(): Pair<String, String> = FeedbackRepository.fetchCaptcha()

    override suspend fun fetchSignKey(): String {
        val key = FeedbackRepository.fetchSignKey()
        signKey = key
        return key
    }

    override suspend fun collectLogs(category: String): List<VerseFeedbackLog> {
        val files = withContext(Dispatchers.IO) {
            FeedbackRepository.collectLogs(context.applicationContext, category)
        }
        lastLogFiles = files
        return files.map { VerseFeedbackLog(it.name, it.length()) }
    }

    override fun pickMedia(onPicked: (List<Pair<String, ByteArray>>) -> Unit) {
        val picker = AndroidHostPickerBridge.pickFeedbackMedia
        if (picker == null) {
            onPicked(emptyList())
            return
        }
        picker { uris ->
            scope.launch {
                val read = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        runCatching {
                            val name = displayNameOf(uri)
                            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                ?: return@runCatching null
                            name to bytes
                        }.getOrNull()
                    }
                }
                onPicked(read)
            }
        }
    }

    override suspend fun submit(
        captchaId: String,
        captchaInput: String,
        category: String,
        categoryLabel: String,
        title: String,
        description: String,
        contact: String,
        env: String,
        logs: List<VerseFeedbackLog>,
        media: List<Pair<String, ByteArray>>
    ): String? {
        val keys = if (signKey.isBlank()) fetchSignKey() else signKey
        // 日志按名字映射回文件；名字对不上（采集后被清理）时跳过，避免整单失败
        val logFiles = logs.mapNotNull { log -> lastLogFiles.firstOrNull { it.name == log.name && it.exists() } }
        return withContext(Dispatchers.IO) {
            runCatching {
                FeedbackRepository.submitFeedback(
                    captchaId = captchaId,
                    captchaInput = captchaInput.trim(),
                    category = category,
                    categoryLabel = categoryLabel,
                    title = title.trim(),
                    description = description.trim(),
                    contact = contact.trim(),
                    signKey = keys,
                    env = env,
                    logFiles = logFiles,
                    mediaFiles = media
                )
            }.getOrElse { "提交失败：${it.message}" }
        }
    }

    override fun openSite() {
        runCatching {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    Uri.parse("https://verselauncher.cn")
                )
            )
        }
    }

    private fun displayNameOf(uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        return queried ?: uri.lastPathSegment ?: "attachment"
    }
}

/**
 * 启动器设置页的安卓实现：字段全部读写 [SettingsRepository] 的同名键，
 * 仅对带副作用的项（忽略刘海、启动器全屏）做差异应用，避免每次编辑都重建窗口。
 */
internal class AndroidSettingsService(private val context: Context) : VerseSettingsService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun load(): VerseSettingsUi = VerseSettingsUi(
        ignoreNotch = com.verse.explorer.app.ui.DisplayNotch.ignoreNotch,
        versexRenderer = SettingsRepository.getVersexRenderer(),
        versexPipelineCache = SettingsRepository.getVersexPipelineCache(),
        graphicsBackend = SettingsRepository.getGraphicsBackend(),
        vkDriver = if (SettingsRepository.getVkDriverSystem()) "system" else "turnip",
        notCheckGame = SettingsRepository.getNotCheckGame(),
        debugLog = SettingsRepository.getDebugLog(),
        requestMicPermission = SettingsRepository.getRequestMicPermission(),
        // 原版「显示快照版本」只是页面内开关，未持久化：这里保持一致，重新进页面即复位
        showSnapshots = false,
        launcherVisibility = SettingsRepository.getLauncherVisibility(),
        windowTitle = SettingsRepository.getWindowTitle(),
        keepScreenOn = SettingsRepository.getKeepScreenOn(),
        showFps = SettingsRepository.getShowFps(),
        autoSetChinese = SettingsRepository.isAutoSetChinese(),
        fullscreen = SettingsRepository.getFullscreen(),
        launcherFullScreen = com.verse.explorer.app.data.VersePersonalization.launcherFullScreen,
        gameWidth = SettingsRepository.getGameWidth().toString(),
        gameHeight = SettingsRepository.getGameHeight().toString(),
        renderScalePercent = (com.tungsten.fcl.setting.MenuSetting.windowScale * 100).toInt().coerceIn(25, 300),
        renderer = SettingsRepository.getRenderer(),
        javaVersion = SettingsRepository.getJavaVersion(),
        gcType = SettingsRepository.getGcType(),
        maxMemoryMb = SettingsRepository.getMaxMemory().toFloat(),
        customJvmArgs = SettingsRepository.getCustomJvmArgs(),
        launchMethod = SettingsRepository.getLaunchMethod(),
        downloadSource = SettingsRepository.getDownloadSource(),
        debugMode = SettingsRepository.getDebugMode()
    )

    override fun save(settings: VerseSettingsUi) {
        val cur = load()

        if (settings.ignoreNotch != cur.ignoreNotch) {
            // 只改存储与配置；窗口模式由 MainActivity 的 LaunchedEffect 在下次重建时应用
            com.verse.explorer.app.ui.DisplayNotch.updateIgnoreNotch(settings.ignoreNotch)
        }
        if (settings.launcherFullScreen != cur.launcherFullScreen) {
            com.verse.explorer.app.data.VersePersonalization.applyLauncherFullScreen(settings.launcherFullScreen)
        }
        if (settings.versexPipelineCache != cur.versexPipelineCache) {
            SettingsRepository.setVersexPipelineCache(settings.versexPipelineCache)
        }
        if (settings.graphicsBackend != cur.graphicsBackend) {
            SettingsRepository.setGraphicsBackend(settings.graphicsBackend)
        }
        if (settings.vkDriver != cur.vkDriver) {
            SettingsRepository.setVkDriverSystem(settings.vkDriver == "system")
        }
        if (settings.notCheckGame != cur.notCheckGame) SettingsRepository.setNotCheckGame(settings.notCheckGame)
        if (settings.debugLog != cur.debugLog) SettingsRepository.setDebugLog(settings.debugLog)
        if (settings.requestMicPermission != cur.requestMicPermission) {
            SettingsRepository.setRequestMicPermission(settings.requestMicPermission)
        }
        if (settings.showSnapshots != cur.showSnapshots) {
            // 原版不持久化：这里也不写存储（见 load 的说明）
        }
        if (settings.launcherVisibility != cur.launcherVisibility) {
            SettingsRepository.setLauncherVisibility(settings.launcherVisibility)
        }
        if (settings.windowTitle != cur.windowTitle) SettingsRepository.setWindowTitle(settings.windowTitle)
        if (settings.keepScreenOn != cur.keepScreenOn) SettingsRepository.setKeepScreenOn(settings.keepScreenOn)
        if (settings.showFps != cur.showFps) SettingsRepository.setShowFps(settings.showFps)
        if (settings.autoSetChinese != cur.autoSetChinese) SettingsRepository.setAutoSetChinese(settings.autoSetChinese)
        if (settings.fullscreen != cur.fullscreen) SettingsRepository.setFullscreen(settings.fullscreen)
        if (settings.gameWidth != cur.gameWidth) {
            settings.gameWidth.toIntOrNull()?.let { SettingsRepository.setGameWidth(it) }
        }
        if (settings.gameHeight != cur.gameHeight) {
            settings.gameHeight.toIntOrNull()?.let { SettingsRepository.setGameHeight(it) }
        }
        if (settings.renderScalePercent != cur.renderScalePercent) {
            com.tungsten.fcl.setting.MenuSetting.windowScale = settings.renderScalePercent / 100.0
        }
        if (settings.renderer != cur.renderer && settings.renderer.isNotBlank()) {
            SettingsRepository.setRenderer(settings.renderer)
        }
        if (settings.javaVersion != cur.javaVersion) SettingsRepository.setJavaVersion(settings.javaVersion)
        if (settings.gcType != cur.gcType) SettingsRepository.setGcType(settings.gcType)
        if (settings.maxMemoryMb != cur.maxMemoryMb) {
            SettingsRepository.setMaxMemory(settings.maxMemoryMb.toInt())
        }
        if (settings.customJvmArgs != cur.customJvmArgs) SettingsRepository.setCustomJvmArgs(settings.customJvmArgs)
        if (settings.launchMethod != cur.launchMethod) SettingsRepository.setLaunchMethod(settings.launchMethod)
        if (settings.downloadSource != cur.downloadSource) SettingsRepository.setDownloadSource(settings.downloadSource)
        if (settings.debugMode != cur.debugMode) SettingsRepository.setDebugMode(settings.debugMode)
    }

    override fun rendererOptions(): List<Pair<String, String>> = runCatching {
        kotlinx.coroutines.runBlocking(Dispatchers.IO) {
            com.verse.explorer.launcher.renderer.RendererPluginManager.load(context, force = true)
            com.verse.explorer.launcher.renderer.RendererManager.availableRenderers(context)
                .map { cfg -> cfg.id to cfg.displayLabel() }
        }
    }.getOrDefault(emptyList())

    override fun supportsRendererPluginImport(): Boolean = true

    override fun importRendererPlugin(onResult: (Boolean, String?) -> Unit) {
        val picker = AndroidHostPickerBridge.pickRendererPlugin
        if (picker == null) {
            onResult(false, "当前界面暂不支持选择文件")
            return
        }
        picker { ok, message -> onResult(ok, message) }
    }

    override fun gameDir(): VerseGameDirUi {
        val dir = GameConfig.getGameDir(context)
        val externalRoot = runCatching { GameConfig.getExternalGameDir(context).absolutePath }.getOrDefault("")
        val accessible = externalRoot.isNotBlank() && dir.absolutePath.startsWith(externalRoot)
        return VerseGameDirUi(
            path = dir.absolutePath,
            accessible = accessible,
            hint = if (accessible) {
                "位于应用专属外部目录，MT 管理器等工具可直接进入，可自行放入 mod、取出存档"
            } else {
                "位于应用私有目录，文件管理器看不到。迁移到可访问目录后即可直接管理文件"
            }
        )
    }

    override fun supportsGameDirMigration(): Boolean = true

    override fun migrateGameDir(
        onProgress: (percent: Int, copied: Int, total: Int, currentName: String) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) {
        scope.launch {
            val from = GameConfig.getGameDir(context)
            val target = java.io.File(GameConfig.getExternalGameDir(context).absolutePath)
            val result = com.verse.explorer.core.config.GameDirMigrator.migrate(
                from = from,
                to = target,
                isCancelled = { false },
                onProgress = { snapshot ->
                    onProgress(snapshot.percent, snapshot.copiedFiles, snapshot.totalFiles, snapshot.currentName)
                }
            )
            result.onSuccess {
                onResult(true, null)
            }.onFailure {
                onResult(false, "迁移失败：${it.message}")
            }
        }
    }

    override fun openJavaSettings() {
        AndroidHostPickerBridge.openJavaSettings?.invoke()
    }

    override suspend fun checkUpdate(): VerseUpdateUi? {
        val info = com.verse.explorer.app.data.UpdateChecker.check() ?: return null
        return VerseUpdateUi(
            versionName = info.versionName,
            releaseDate = info.releaseDate,
            changelog = info.changelog,
            downloadUrl = info.downloadUrl ?: ""
        )
    }

    override fun backgroundUpdateHint(): String? {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager ?: return null
        val ignored = runCatching {
            pm.isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)
        return if (ignored) {
            "后台更新检查：已允许（每 6 小时一次）"
        } else {
            "后台更新检查可能被系统限制，建议点下方按钮允许后台运行"
        }
    }

    override fun needsBackgroundUpdatePermission(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager ?: return false
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }
            .getOrDefault(true).not()
    }

    override fun requestBackgroundUpdatePermission() {
        runCatching {
            context.startActivity(
                android.content.Intent(
                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }
    }

    override fun resetAll() {
        SettingsRepository.resetToDefaults()
        com.verse.explorer.app.ui.DisplayNotch.updateIgnoreNotch(false)
        com.verse.explorer.app.ui.theme.VerseColors.customAccent = null
        SettingsRepository.setThemeAccent("")
        VersePersonalization.setStyle("none")
        VersePersonalization.setOpacity(95)
        VersePersonalization.applyBackgroundBlur(0)
        VersePersonalization.applyBackgroundBlurType("background")
        VersePersonalization.applyVideoVolume(0)
        VersePersonalization.applyColorTheme("LIGHT")
        VersePersonalization.applyThemeCustomColor(0xFF0000FF.toInt())
        VersePersonalization.applyPaletteStyle("TonalSpot")
        VersePersonalization.applyDarkMode("FOLLOW_SYSTEM")
        VersePersonalization.applyLauncherFullScreen(true)
        VersePersonalization.clear(context, "image")
        VersePersonalization.clear(context, "video")
    }
}

/**
 * 个性化页的安卓实现：主题 / 明暗 / 背景全部读写 [VersePersonalization]，
 * 背景图片与视频的导入交给界面层注册的系统选择器（[AndroidHostPickerBridge.pickBackground]）。
 */
internal class AndroidPersonalizationService(private val context: Context) : VersePersonalizationService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun argbOf(color: androidx.compose.ui.graphics.Color): Long =
        (color.toArgb().toLong() and 0xFFFFFFFFL)

    override fun load(): VersePersonalizationUi = VersePersonalizationUi(
        colorTheme = VersePersonalization.colorTheme,
        paletteStyle = VersePersonalization.paletteStyle,
        darkMode = VersePersonalization.darkMode,
        customAccentArgb = VerseColors.customAccent?.let { argbOf(it) },
        backgroundStyle = VersePersonalization.backgroundStyle,
        hasBackgroundImage = VersePersonalization.backgroundImagePath != null,
        hasBackgroundVideo = VersePersonalization.backgroundVideoPath != null,
        backgroundValid = VersePersonalization.backgroundValid,
        backgroundOpacity = VersePersonalization.backgroundOpacity,
        backgroundBlur = VersePersonalization.backgroundBlur,
        backgroundBlurType = VersePersonalization.backgroundBlurType,
        videoVolume = VersePersonalization.videoVolume,
        pageAnimStyle = VersePersonalization.pageAnimStyle,
        pageAnimSpeed = VersePersonalization.pageAnimSpeed
    )

    override fun themeOptions(): List<VerseThemeOption> {
        // 顺序与安卓原版色板一致：黑白 + 动态/自定义，再是七套命名色板
        val labels = listOf(
            com.verse.explorer.app.ui.theme.ColorThemeType.DARK to "深色",
            com.verse.explorer.app.ui.theme.ColorThemeType.LIGHT to "浅色",
            com.verse.explorer.app.ui.theme.ColorThemeType.DYNAMIC to "动态取色",
            com.verse.explorer.app.ui.theme.ColorThemeType.CUSTOM to "自定义取色",
            com.verse.explorer.app.ui.theme.ColorThemeType.EMBERMIRE to "烬火",
            com.verse.explorer.app.ui.theme.ColorThemeType.VELVET_ROSE to "绯玫",
            com.verse.explorer.app.ui.theme.ColorThemeType.MISTWAVE to "雾波",
            com.verse.explorer.app.ui.theme.ColorThemeType.GLACIER to "冰川",
            com.verse.explorer.app.ui.theme.ColorThemeType.VERDANT_FIELD to "翠野",
            com.verse.explorer.app.ui.theme.ColorThemeType.URBAN_ASH to "都市灰",
            com.verse.explorer.app.ui.theme.ColorThemeType.VERDANT_DAWN to "翠晨"
        )
        return labels.map { (type, label) ->
            val color = when (type) {
                com.verse.explorer.app.ui.theme.ColorThemeType.DARK -> VerseColors.PcTextPrimary
                com.verse.explorer.app.ui.theme.ColorThemeType.LIGHT -> VerseColors.PcBgPrimary
                com.verse.explorer.app.ui.theme.ColorThemeType.DYNAMIC -> VerseColors.PcAccent
                com.verse.explorer.app.ui.theme.ColorThemeType.CUSTOM ->
                    androidx.compose.ui.graphics.Color(VersePersonalization.themeCustomColor)
                else -> com.verse.explorer.app.ui.theme.paletteSwatch(type)
            }
            VerseThemeOption(key = type.name, label = label, colorArgb = argbOf(color))
        }
    }

    override fun paletteStyles(): List<Pair<String, String>> =
        com.materialkolor.PaletteStyle.entries.map {
            it.name to com.verse.explorer.app.ui.theme.paletteStyleLabel(it)
        }

    override fun darkModes(): List<Pair<String, String>> = listOf(
        com.verse.explorer.app.ui.theme.DarkMode.FOLLOW_SYSTEM.name to "跟随系统",
        com.verse.explorer.app.ui.theme.DarkMode.ENABLE.name to "深色",
        com.verse.explorer.app.ui.theme.DarkMode.DISABLE.name to "浅色"
    )

    override fun pageAnimStyles(): List<Pair<String, String>> =
        com.verse.explorer.app.ui.PageAnimOptions

    override fun pageAnimSpeeds(): List<Pair<String, String>> =
        com.verse.explorer.app.ui.PageAnimSpeedOptions

    override fun applyColorTheme(key: String) = VersePersonalization.applyColorTheme(key)

    override fun applyPaletteStyle(key: String) = VersePersonalization.applyPaletteStyle(key)

    override fun applyDarkMode(key: String) = VersePersonalization.applyDarkMode(key)

    override fun applyCustomAccent(argb: Long) {
        // 自定义主题：写入种子色驱动配色方案；黑白主题：直接覆盖强调色（与原版一致）
        if (VersePersonalization.colorTheme ==
            com.verse.explorer.app.ui.theme.ColorThemeType.CUSTOM.name
        ) {
            VersePersonalization.applyThemeCustomColor(argb.toInt())
        }
        VerseColors.customAccent = androidx.compose.ui.graphics.Color(argb)
        SettingsRepository.setThemeAccent(String.format("%08X", argb.toInt()))
    }

    override fun clearCustomAccent() {
        VerseColors.customAccent = null
        SettingsRepository.setThemeAccent("")
    }

    override fun applyPageAnimStyle(key: String) = VersePersonalization.applyPageAnimStyle(key)

    override fun applyPageAnimSpeed(value: Float) = VersePersonalization.applyPageAnimSpeed(value)

    override fun setBackgroundStyle(style: String) = VersePersonalization.setStyle(style)

    override fun importBackground(kind: String, onResult: (Boolean, String?) -> Unit) {
        val picker = AndroidHostPickerBridge.pickBackground
        if (picker == null) {
            onResult(false, "当前界面暂不支持选择文件")
            return
        }
        picker(kind) { uri ->
            if (uri == null) {
                onResult(false, "已取消")
            } else {
                scope.launch {
                    val ok = kotlinx.coroutines.withContext(Dispatchers.IO) {
                        if (kind == "video") VersePersonalization.importVideo(context, uri)
                        else VersePersonalization.importImage(context, uri)
                    }
                    onResult(ok, if (ok) null else "导入失败")
                }
            }
        }
    }

    override fun setBackgroundOpacity(value: Int) = VersePersonalization.setOpacity(value)

    override fun setBackgroundBlur(value: Int) = VersePersonalization.applyBackgroundBlur(value)

    override fun setBackgroundBlurType(value: String) = VersePersonalization.applyBackgroundBlurType(value)

    override fun setVideoVolume(value: Int) = VersePersonalization.applyVideoVolume(value)

    override fun clearBackground() {
        VersePersonalization.clear(context, "image")
        VersePersonalization.clear(context, "video")
    }
}

/**
 * 控制设置的安卓实现：全部字段读写 [com.tungsten.fcl.setting.MenuSetting]（与游戏内控制面板共用
 * 同一份 menu_setting.json），陀螺仪相关项同时同步到 [LauncherPreferences]，物品栏改动后
 * 通知 `HotbarOverlayView` 重新测量。
 */
internal class AndroidControlSettingsService(private val context: Context) : VerseControlSettingsService {

    private val menu = com.tungsten.fcl.setting.MenuSetting

    private fun launcherPrefs() =
        context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    override fun load(): VerseControlSettingsUi {
        net.kdt.pojavlaunch.prefs.LauncherPreferences.init(context)
        return VerseControlSettingsUi(
            mouseMoveMode = menu.mouseMoveMode,
            mouseSensitivity = (menu.mouseSensitivity * 100).toInt(),
            mouseSensitivityCursor = (menu.mouseSensitivityCursor * 100).toInt(),
            mouseSize = menu.mouseSize,
            mouseOffsetX = menu.mouseOffsetX,
            mouseOffsetY = menu.mouseOffsetY,
            physicalMouseMode = menu.isPhysicalMouseMode,
            mouseLongPressDelay = menu.mouseLongPressDelay,
            disableGesture = menu.isDisableGesture,
            disableBEGesture = menu.isDisableBEGesture,
            gestureMode = menu.gestureMode,
            disableLeftTouch = menu.isDisableLeftTouch,
            gestureControl = menu.isGestureControl,
            gestureTapAction = menu.gestureTapMouseAction,
            gestureLongPressAction = menu.gestureLongPressMouseAction,
            gestureLongPressDelay = menu.gestureLongPressDelay,
            enableGyroscope = menu.isEnableGyroscope,
            invertGyroscope = menu.isInvertGyroscope,
            gyroscopeSensitivity = menu.gyroscopeSensitivity.coerceIn(0, 100),
            gyroscopeSampleRate = menu.gyroscopeSampleRate,
            gyroscopeSmoothing = menu.isGyroscopeSmoothing,
            gyroscopeSmoothingWindow = menu.gyroscopeSmoothingWindow,
            showMenuBall = menu.showMenuBall,
            menuBallOpacity = menu.menuBallOpacity,
            lockMenuView = menu.isLockMenuView,
            hideMenuView = menu.isHideMenuView,
            showMemory = menu.isShowMemory,
            showLog = menu.isShowLog,
            autoShowLog = menu.isAutoShowLog,
            disableSoftKeyAdjust = menu.isDisableSoftKeyAdjust,
            performanceMode = menu.isPerformanceMode,
            itemBarRule = if (menu.itemBarRule == menu.ITEM_BAR_RULE_CUSTOM) "custom" else "auto",
            itemBarWidth = menu.itemBarWidth,
            itemBarHeight = menu.itemBarHeight,
            itemBarDoubleTap = menu.itemBarDoubleTap,
            itemBarLongPress = menu.itemBarLongPress,
            cursorOffset = menu.cursorOffset.toInt(),
            gamepadInputMode = launcherPrefs().getString("gamepad_input_mode", "MAPPED") ?: "MAPPED",
            gamepadDeadzone = (menu.gamepadDeadzone * 100).toInt(),
            autoFit = menu.isAutoFit,
            autoFitDist = menu.autoFitDist,
            itemBarLongPressDelay = menu.itemBarLongPressDelay
        )
    }

    override fun save(settings: VerseControlSettingsUi) {
        val cur = load()

        fun persist(key: String) = menu.notifyChange(key)

        if (settings.mouseMoveMode != cur.mouseMoveMode) {
            menu.mouseMoveMode = settings.mouseMoveMode; persist(com.tungsten.fcl.setting.MenuSetting.Key.MOUSE_MOVE_MODE)
        }
        if (settings.mouseSensitivity != cur.mouseSensitivity) {
            menu.mouseSensitivity = settings.mouseSensitivity / 100.0; persist(com.tungsten.fcl.setting.MenuSetting.Key.MOUSE_SENSITIVITY)
        }
        if (settings.mouseSensitivityCursor != cur.mouseSensitivityCursor) {
            menu.mouseSensitivityCursor = settings.mouseSensitivityCursor / 100.0
            persist(com.tungsten.fcl.setting.MenuSetting.Key.MOUSE_SENSITIVITY_CURSOR)
        }
        if (settings.mouseSize != cur.mouseSize) {
            menu.mouseSize = settings.mouseSize; persist(com.tungsten.fcl.setting.MenuSetting.Key.MOUSE_SIZE)
        }
        if (settings.mouseOffsetX != cur.mouseOffsetX) {
            menu.mouseOffsetX = settings.mouseOffsetX; persist(com.tungsten.fcl.setting.MenuSetting.Key.MOUSE_OFFSET_X)
        }
        if (settings.mouseOffsetY != cur.mouseOffsetY) {
            menu.mouseOffsetY = settings.mouseOffsetY; persist(com.tungsten.fcl.setting.MenuSetting.Key.MOUSE_OFFSET_Y)
        }
        if (settings.physicalMouseMode != cur.physicalMouseMode) {
            menu.isPhysicalMouseMode = settings.physicalMouseMode; persist(com.tungsten.fcl.setting.MenuSetting.Key.PHYSICAL_MOUSE_MODE)
        }
        if (settings.mouseLongPressDelay != cur.mouseLongPressDelay) {
            menu.mouseLongPressDelay = settings.mouseLongPressDelay; persist(com.tungsten.fcl.setting.MenuSetting.Key.MOUSE_LONG_PRESS_DELAY)
        }
        if (settings.disableGesture != cur.disableGesture) {
            menu.isDisableGesture = settings.disableGesture; persist(com.tungsten.fcl.setting.MenuSetting.Key.DISABLE_GESTURE)
        }
        if (settings.disableBEGesture != cur.disableBEGesture) {
            menu.isDisableBEGesture = settings.disableBEGesture; persist(com.tungsten.fcl.setting.MenuSetting.Key.DISABLE_BE_GESTURE)
        }
        if (settings.gestureMode != cur.gestureMode) {
            menu.gestureMode = settings.gestureMode; persist(com.tungsten.fcl.setting.MenuSetting.Key.GESTURE_MODE)
        }
        if (settings.disableLeftTouch != cur.disableLeftTouch) {
            menu.isDisableLeftTouch = settings.disableLeftTouch; persist(com.tungsten.fcl.setting.MenuSetting.Key.DISABLE_LEFT_TOUCH)
        }
        if (settings.gestureControl != cur.gestureControl) {
            menu.isGestureControl = settings.gestureControl; persist(com.tungsten.fcl.setting.MenuSetting.Key.GESTURE_CONTROL)
        }
        if (settings.gestureTapAction != cur.gestureTapAction) {
            menu.gestureTapMouseAction = settings.gestureTapAction
            persist(com.tungsten.fcl.setting.MenuSetting.Key.GESTURE_TAP_MOUSE_ACTION)
        }
        if (settings.gestureLongPressAction != cur.gestureLongPressAction) {
            menu.gestureLongPressMouseAction = settings.gestureLongPressAction
            persist(com.tungsten.fcl.setting.MenuSetting.Key.GESTURE_LONG_PRESS_MOUSE_ACTION)
        }
        if (settings.gestureLongPressDelay != cur.gestureLongPressDelay) {
            menu.gestureLongPressDelay = settings.gestureLongPressDelay
            persist(com.tungsten.fcl.setting.MenuSetting.Key.GESTURE_LONG_PRESS_DELAY)
        }
        if (settings.enableGyroscope != cur.enableGyroscope) {
            menu.isEnableGyroscope = settings.enableGyroscope; persist(com.tungsten.fcl.setting.MenuSetting.Key.ENABLE_GYROSCOPE)
        }
        if (settings.invertGyroscope != cur.invertGyroscope) {
            menu.isInvertGyroscope = settings.invertGyroscope; persist(com.tungsten.fcl.setting.MenuSetting.Key.INVERT_GYROSCOPE)
            runCatching {
                net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_GYRO_INVERT_X = settings.invertGyroscope
                net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_GYRO_INVERT_Y = settings.invertGyroscope
            }
        }
        if (settings.gyroscopeSensitivity != cur.gyroscopeSensitivity) {
            menu.gyroscopeSensitivity = settings.gyroscopeSensitivity
            persist(com.tungsten.fcl.setting.MenuSetting.Key.GYROSCOPE_SENSITIVITY)
            runCatching {
                net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_GYRO_SENSITIVITY = menu.gyroFactor()
            }
        }
        if (settings.gyroscopeSampleRate != cur.gyroscopeSampleRate) {
            menu.gyroscopeSampleRate = settings.gyroscopeSampleRate
            persist(com.tungsten.fcl.setting.MenuSetting.Key.GYROSCOPE_SAMPLE_RATE)
            runCatching {
                net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_GYRO_SAMPLE_RATE = settings.gyroscopeSampleRate
            }
        }
        if (settings.gyroscopeSmoothing != cur.gyroscopeSmoothing) {
            menu.isGyroscopeSmoothing = settings.gyroscopeSmoothing
            persist(com.tungsten.fcl.setting.MenuSetting.Key.GYROSCOPE_SMOOTHING)
            runCatching {
                net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_GYRO_SMOOTHING = settings.gyroscopeSmoothing
            }
        }
        if (settings.gyroscopeSmoothingWindow != cur.gyroscopeSmoothingWindow) {
            menu.gyroscopeSmoothingWindow = settings.gyroscopeSmoothingWindow
            persist(com.tungsten.fcl.setting.MenuSetting.Key.GYROSCOPE_SMOOTHING_WINDOW)
            runCatching {
                net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_GYRO_SMOOTHING_WINDOW =
                    settings.gyroscopeSmoothingWindow
            }
        }
        if (settings.showMenuBall != cur.showMenuBall) {
            menu.showMenuBall = settings.showMenuBall; persist(com.tungsten.fcl.setting.MenuSetting.Key.SHOW_MENU_BALL)
        }
        if (settings.menuBallOpacity != cur.menuBallOpacity) {
            menu.menuBallOpacity = settings.menuBallOpacity; persist(com.tungsten.fcl.setting.MenuSetting.Key.MENU_BALL_OPACITY)
        }
        if (settings.lockMenuView != cur.lockMenuView) {
            menu.isLockMenuView = settings.lockMenuView; persist(com.tungsten.fcl.setting.MenuSetting.Key.LOCK_MENU_VIEW)
        }
        if (settings.hideMenuView != cur.hideMenuView) {
            menu.isHideMenuView = settings.hideMenuView; persist(com.tungsten.fcl.setting.MenuSetting.Key.HIDE_MENU_VIEW)
        }
        if (settings.showMemory != cur.showMemory) {
            menu.isShowMemory = settings.showMemory; persist(com.tungsten.fcl.setting.MenuSetting.Key.SHOW_MEMORY)
        }
        if (settings.showLog != cur.showLog) {
            menu.isShowLog = settings.showLog; persist(com.tungsten.fcl.setting.MenuSetting.Key.SHOW_LOG)
        }
        if (settings.autoShowLog != cur.autoShowLog) {
            menu.isAutoShowLog = settings.autoShowLog; persist(com.tungsten.fcl.setting.MenuSetting.Key.AUTO_SHOW_LOG)
        }
        if (settings.disableSoftKeyAdjust != cur.disableSoftKeyAdjust) {
            menu.isDisableSoftKeyAdjust = settings.disableSoftKeyAdjust
            persist(com.tungsten.fcl.setting.MenuSetting.Key.DISABLE_SOFT_KEY_ADJUST)
        }
        if (settings.performanceMode != cur.performanceMode) {
            menu.isPerformanceMode = settings.performanceMode; persist(com.tungsten.fcl.setting.MenuSetting.Key.PERFORMANCE_MODE)
        }
        if (settings.itemBarRule != cur.itemBarRule) {
            val rule = if (settings.itemBarRule == "custom") menu.ITEM_BAR_RULE_CUSTOM
            else menu.ITEM_BAR_RULE_AUTO
            menu.itemBarRule = rule
            persist(com.tungsten.fcl.setting.MenuSetting.Key.ITEM_BAR_RULE)
            com.verse.explorer.app.ui.game.HotbarOverlayView.requestFeedback()
        }
        if (settings.itemBarWidth != cur.itemBarWidth) {
            menu.itemBarWidth = settings.itemBarWidth; persist(com.tungsten.fcl.setting.MenuSetting.Key.ITEM_BAR_WIDTH)
            com.verse.explorer.app.ui.game.HotbarOverlayView.requestFeedback()
        }
        if (settings.itemBarHeight != cur.itemBarHeight) {
            menu.itemBarHeight = settings.itemBarHeight; persist(com.tungsten.fcl.setting.MenuSetting.Key.ITEM_BAR_HEIGHT)
            com.verse.explorer.app.ui.game.HotbarOverlayView.requestFeedback()
        }
        if (settings.itemBarDoubleTap != cur.itemBarDoubleTap) {
            menu.itemBarDoubleTap = settings.itemBarDoubleTap; persist(com.tungsten.fcl.setting.MenuSetting.Key.ITEM_BAR_DOUBLE_TAP)
        }
        if (settings.itemBarLongPress != cur.itemBarLongPress) {
            menu.itemBarLongPress = settings.itemBarLongPress; persist(com.tungsten.fcl.setting.MenuSetting.Key.ITEM_BAR_LONG_PRESS)
        }
        if (settings.cursorOffset != cur.cursorOffset) {
            menu.cursorOffset = settings.cursorOffset.toDouble(); persist(com.tungsten.fcl.setting.MenuSetting.Key.CURSOR_OFFSET)
        }
        if (settings.gamepadInputMode != cur.gamepadInputMode) {
            launcherPrefs().edit().putString("gamepad_input_mode", settings.gamepadInputMode).apply()
        }
        if (settings.gamepadDeadzone != cur.gamepadDeadzone) {
            menu.gamepadDeadzone = settings.gamepadDeadzone / 100.0; persist(com.tungsten.fcl.setting.MenuSetting.Key.GAMEPAD_DEADZONE)
        }
        if (settings.autoFit != cur.autoFit) {
            menu.isAutoFit = settings.autoFit; persist(com.tungsten.fcl.setting.MenuSetting.Key.AUTO_FIT)
        }
        if (settings.autoFitDist != cur.autoFitDist) {
            menu.autoFitDist = settings.autoFitDist; persist(com.tungsten.fcl.setting.MenuSetting.Key.AUTO_FIT_DIST)
        }
    }
}

/**
 * 手柄设置页的安卓实现：映射档案与按键绑定都在 [GamepadBindingsRepository] 里，
 * 「游戏内 / 菜单内」两套映射通过 [GamepadBindingsRepository.Mode] 区分。
 */
internal class AndroidGamepadService(private val context: Context) : VerseGamepadService {

    private fun modeOf(mode: String): GamepadBindingsRepository.Mode =
        if (mode == "menu") GamepadBindingsRepository.Mode.MENU else GamepadBindingsRepository.Mode.IN_GAME

    override fun load(): VerseGamepadUi {
        fun rows(mode: GamepadBindingsRepository.Mode) = GamepadBindingsRepository.buttons.map { button ->
            val targets = GamepadBindingsRepository.get(context, mode, button.keyCode)
            VerseGamepadButtonUi(
                keyCode = button.keyCode,
                label = button.label,
                targets = targets.map { GamepadBindingsRepository.targetLabel(it) }
            )
        }
        return VerseGamepadUi(
            enabled = GamepadBindingsRepository.isEnabled(context),
            profile = GamepadBindingsRepository.currentProfile(context),
            profiles = GamepadBindingsRepository.profiles(context),
            defaultProfile = GamepadBindingsRepository.DEFAULT_PROFILE,
            bindableKeys = GamepadBindingsRepository.bindableKeys,
            buttons = mapOf(
                "in_game" to rows(GamepadBindingsRepository.Mode.IN_GAME),
                "menu" to rows(GamepadBindingsRepository.Mode.MENU)
            )
        )
    }

    override fun setEnabled(enabled: Boolean) =
        GamepadBindingsRepository.setEnabled(context, enabled)

    override fun setProfile(name: String) =
        GamepadBindingsRepository.setCurrentProfile(context, name)

    override fun createProfile(name: String): Boolean =
        GamepadBindingsRepository.createProfile(context, name)

    override fun deleteProfile(name: String) =
        GamepadBindingsRepository.deleteProfile(context, name)

    override fun toggle(mode: String, buttonKeyCode: Int, targetKeyCode: Int) =
        GamepadBindingsRepository.toggle(context, modeOf(mode), buttonKeyCode, targetKeyCode)

    override fun clear(mode: String, buttonKeyCode: Int) =
        GamepadBindingsRepository.reset(context, modeOf(mode), buttonKeyCode)

    override fun reset(mode: String, buttonKeyCode: Int) =
        GamepadBindingsRepository.reset(context, modeOf(mode), buttonKeyCode)

    override fun resetAll(mode: String) =
        GamepadBindingsRepository.resetAll(context, modeOf(mode))
}

// ==================== 联机页（VerseLanPage） ====================

/** 陶瓦联机开关与用户须知在 SharedPreferences 里的键（与迁移前设置页一致） */
private const val TERRACOTTA_PREFS = "third_party"
private const val KEY_TERRACOTTA_ENABLED = "terracotta"
private const val KEY_TERRACOTTA_NOTICE = "terracotta_user_notice"

private fun terracottaPrefs(context: Context) =
    context.getSharedPreferences(TERRACOTTA_PREFS, Context.MODE_PRIVATE)

/**
 * 联机页的安卓实现：局域网 IP、多人联机开关与联机日志分享，以及三个子页的能力开关。
 *
 * 陶瓦 / 红石在安卓均已接入，sculk 隧道尚未接入 → 「联机隧道」子页不出现。
 */
internal class AndroidLanService(private val context: Context) : VerseLanService {

    /** 分享日志会走系统 chooser，必须拿 Activity 上下文（应用上下文会抛 NEW_TASK 异常） */
    private fun activityContext(): Context =
        (context as? VerseApplication)?.currentActivity ?: context

    override fun localIps(): List<String> =
        runCatching { LanNetworkScanner.getLocalIPs() }.getOrDefault(emptyList())

    override fun isMultiplayerEnabled(): Boolean =
        terracottaPrefs(context).getBoolean(KEY_TERRACOTTA_ENABLED, false)

    override fun setMultiplayerEnabled(enabled: Boolean) {
        terracottaPrefs(context).edit().putBoolean(KEY_TERRACOTTA_ENABLED, enabled).apply()
    }

    /** 与迁移前的「导出联机核心日志」卡片一致：仍由 [TerracottaMultiplayerDialog] 分享 */
    override fun shareLog() {
        runCatching { TerracottaMultiplayerDialog.shareLogFile(activityContext()) }
    }

    override fun supportsTerracotta(): Boolean = true

    override fun supportsRedstone(): Boolean = true

    override fun supportsTunnel(): Boolean = false
}

/**
 * 陶瓦联机页的安卓实现：开关 / 用户须知 / 日志导出 / 官网入口。
 *
 * 开关与须知版本的 localStorage 与迁移前完全一致（`third_party` 里的
 * `terracotta` 与 `terracotta_user_notice`），房间的创建/加入仍在游戏内联机菜单。
 */
internal class AndroidTerracottaService(private val context: Context) : VerseTerracottaService {

    private fun activityContext(): Context =
        (context as? VerseApplication)?.currentActivity ?: context

    override fun state(): VerseTerracottaUi {
        val prefs = terracottaPrefs(context)
        return VerseTerracottaUi(
            enabled = prefs.getBoolean(KEY_TERRACOTTA_ENABLED, false),
            acceptedNoticeVersion = prefs.getInt(KEY_TERRACOTTA_NOTICE, 0),
            noticeVersion = runCatching { TerracottaController.getUserNoticeVersion() }.getOrDefault(0)
        )
    }

    override fun setEnabled(enabled: Boolean) {
        terracottaPrefs(context).edit().putBoolean(KEY_TERRACOTTA_ENABLED, enabled).apply()
        if (enabled) requestNotificationPermission()
    }

    override fun acceptNotice() {
        terracottaPrefs(context).edit()
            .putInt(
                KEY_TERRACOTTA_NOTICE,
                runCatching { TerracottaController.getUserNoticeVersion() }.getOrDefault(0)
            )
            .apply()
        setEnabled(true)
    }

    override fun shareLog() {
        runCatching { TerracottaMultiplayerDialog.shareLogFile(activityContext()) }
    }

    override fun openHomepage() {
        runCatching {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    Uri.parse("https://easytier.cn/")
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** 与迁移前一致：Android 13+ 开启联机时申请通知权限（联机状态靠前台通知展示） */
    private fun requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return
        val activity = (context as? VerseApplication)?.currentActivity ?: return
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            activity,
            android.Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) return
        runCatching {
            androidx.core.app.ActivityCompat.requestPermissions(
                activity,
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                0x4C4E
            )
        }
    }
}

/**
 * 触控布局（本地）的安卓实现：布局文件在 `Tools.CTRLMAP_PATH` 下，
 * 默认布局记在 [LauncherPreferences.PREF_DEFAULTCTRL_PATH]；导入时校验 json
 * 并把 ZL2（layers + editorVersion）格式转换成当前格式后再落盘。
 */
internal class AndroidControlLayoutsService(private val context: Context) : VerseControlLayoutsService {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 直接从本页进入时两处静态路径都还没初始化，读写前先幂等 init */
    private fun ensureInit() {
        net.kdt.pojavlaunch.Tools.init(context)
        net.kdt.pojavlaunch.prefs.LauncherPreferences.init(context)
    }

    private fun layoutDir(): File = File(net.kdt.pojavlaunch.Tools.CTRLMAP_PATH)

    override fun layouts(): List<VerseControlLayoutUi> {
        ensureInit()
        val defaultPath = net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_DEFAULTCTRL_PATH ?: ""
        val files = runCatching {
            layoutDir().listFiles { f -> f.isFile && f.extension == "json" }?.toList().orEmpty()
        }.getOrDefault(emptyList())
        return files
            .sortedBy { it.nameWithoutExtension.lowercase(java.util.Locale.ROOT) }
            .map { file ->
                val isDefault = file.absolutePath == defaultPath ||
                    (file.name == "Default.json" && defaultPath.isBlank())
                VerseControlLayoutUi(
                    fileName = file.name,
                    name = file.nameWithoutExtension,
                    isDefault = isDefault,
                    detail = if (isDefault) "默认布局" else "${file.length() / 1024} KB",
                    deletable = file.name != "Default.json"
                )
            }
    }

    override fun setDefault(fileName: String) {
        ensureInit()
        val file = File(layoutDir(), fileName)
        net.kdt.pojavlaunch.prefs.LauncherPreferences.DEFAULT_PREF.edit()
            .putString("defaultCtrl", file.absolutePath).apply()
        net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_DEFAULTCTRL_PATH = file.absolutePath
    }

    override fun delete(fileName: String) {
        if (fileName == "Default.json") return
        runCatching { File(layoutDir(), fileName).delete() }
    }

    override fun openEditor(fileName: String) {
        val file = File(layoutDir(), fileName)
        com.verse.explorer.app.ui.game.LayoutEditorActivity.start(context, file.absolutePath)
    }

    override fun detail(fileName: String): List<Pair<String, String>> {
        val file = File(layoutDir(), fileName)
        if (!file.exists()) return emptyList()
        val time = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date(file.lastModified()))
        return listOf(
            "文件名" to file.name,
            "路径" to file.absolutePath,
            "大小" to "${file.length() / 1024} KB",
            "修改时间" to time
        )
    }

    override fun importLayout(onResult: (Boolean, String?) -> Unit) {
        val picker = AndroidHostPickerBridge.pickControlLayout
        if (picker == null) {
            onResult(false, "当前界面暂不支持选择文件")
            return
        }
        picker { uri ->
            if (uri == null) {
                onResult(false, "已取消")
            } else {
                scope.launch {
                    val result = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    runCatching {
                        ensureInit()
                        val display = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                            val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                        }
                        val base = (display ?: "imported").removeSuffix(".json")
                        val dest = File(layoutDir(), base.replace(Regex("""[\\/:*?"<>|]"""), "_") + ".json")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            dest.outputStream().use { output -> input.copyTo(output) }
                        } ?: error("无法读取所选文件")
                        val raw = dest.readText()
                        com.google.gson.Gson().fromJson(raw, Map::class.java) ?: error("不是有效的布局文件")
                        val converted = runCatching {
                            if (!com.mio.controlconverter.CcConverter.isZl2Layout(raw)) {
                                false
                            } else {
                                val fcl = com.mio.controlconverter.CcConverter.convertZlToFcl(
                                    com.google.gson.JsonParser.parseString(raw).asJsonObject,
                                    stripMeta = true
                                )
                                dest.writeText(fcl.toString())
                                true
                            }
                        }.getOrElse { error ->
                            dest.delete()
                            throw IllegalStateException("ZL2 布局转换失败：${error.message ?: "格式不受支持"}")
                        }
                        dest to converted
                    }
                    }
                    result.onSuccess { (file, converted) ->
                        onResult(
                            true,
                            if (converted) "已从 ZL2 格式转换并导入 ${file.nameWithoutExtension}"
                            else "已导入 ${file.nameWithoutExtension}"
                        )
                    }.onFailure {
                        onResult(false, "导入失败：${it.message}")
                    }
                }
            }
        }
    }
}

