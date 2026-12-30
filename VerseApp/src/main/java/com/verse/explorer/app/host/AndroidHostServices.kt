package com.verse.explorer.app.host

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.verse.explorer.app.MainActivity
import com.verse.explorer.app.MainLaunchCoordinator
import com.verse.explorer.app.VerseApplication
import com.verse.explorer.app.horizon.HorizonDatagenVersion
import com.verse.explorer.app.horizon.HorizonLauncher
import com.verse.explorer.app.horizon.HorizonPrep
import com.verse.explorer.app.horizon.HorizonPrepLog
import com.verse.explorer.app.ui.CleanupPlan
import com.verse.explorer.app.ui.buildCleanupPlan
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
import com.verse.explorer.app.ui.versionTypeLabel
import com.verse.explorer.app.viewmodel.AccountsViewModel
import com.verse.explorer.app.viewmodel.MicrosoftLoginState
import com.verse.explorer.app.viewmodel.VerseLoginState
import com.verse.explorer.app.viewmodel.VersionsViewModel
import com.verse.explorer.core.config.GameConfig
import com.verse.explorer.core.data.SettingsRepository
import com.verse.explorer.core.data.VersionMetaRepository
import com.verse.explorer.core.data.VersionSettingsRepository
import com.verse.explorer.core.java.JavaRuntimeManager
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
import com.verse.explorer.app.ui.host.VerseAuthlibProfileUi
import com.verse.explorer.app.ui.host.VerseAuthlibServerUi
import com.verse.explorer.app.ui.host.VerseVersionCatalogProvider
import com.verse.explorer.app.ui.host.VerseVersionCatalogService
import com.verse.explorer.app.ui.host.VerseVersionCatalogUi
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
import java.io.File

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
    VerseVersionCatalogProvider.service = AndroidVersionCatalogService(appContext)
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

    /** 打开皮肤库（Android 的 SkinLibraryScreen） */
    var onOpenSkinLibrary: (() -> Unit)? = null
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

    override fun openSkinLibrary(): Boolean {
        val open = AndroidHostPickerBridge.onOpenSkinLibrary ?: return false
        open()
        return true
    }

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

