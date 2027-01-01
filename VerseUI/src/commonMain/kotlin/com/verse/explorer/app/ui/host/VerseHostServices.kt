package com.verse.explorer.app.ui.host

/**
 * 一级页面所需的平台能力契约。
 *
 * 共享 UI 只依赖这里的接口，Android / iOS 壳在启动时注入实现，
 * 页面本身不接触任何平台 API（与 [com.verse.explorer.app.ui.VersePlatformServices] 同一思路）。
 */

/** 账户摘要：两端共用展示模型 */
data class VerseAccountUi(    /** 账户文件名 / 唯一键 */
    val id: String,
    val username: String,
    /** microsoft / offline */
    val type: String,
    /** 线上账户显示 Xbox 玩家代号，离线账户显示说明文字 */
    val detail: String = "",
    val selected: Boolean = false,
    /** 正版账户 UUID：用于加载皮肤头像与预览；离线账户为空 */
    val uuid: String = ""
)

/** 已安装版本（原版 / 加载器 / 整合包）的展示模型 */
data class VerseInstalledVersionUi(
    /** 版本 id；整合包为 profile:<名称>（仅 isModpack=true 时的展示约定，不用于平台判断） */
    val id: String,
    val displayName: String = id,
    /** release / snapshot / old */
    val kind: String = "release",
    /** Fabric / Forge / Quilt / NeoForge；null 表示原版 */
    val loader: String? = null,
    /** 加载器或整合包依赖的基础游戏版本 */
    val baseVersion: String? = null,
    /** 是否为整合包实例（按 profile 启动） */
    val isModpack: Boolean = false,
    /** 卡片信息行：安装体积 / 状态说明 */
    val info: String = "",
    /** 是否为当前选中的启动版本 */
    val selected: Boolean = false,
    /** 版本摘要（平台元数据里的一句话描述）；空串表示没写 */
    val summary: String = "",
    /** 是否置顶：列表里优先展示 */
    val pinned: Boolean = false,
    /** 是否已添加到主页卡片 */
    val onHomeCard: Boolean = false,
    /** 名称后的标签文字，如「Rust」；null 表示不加标签 */
    val badge: String? = null,
    /** 强调色 key（共享层映射到 VerseColors，目前支持 "rust"）；null 表示用默认卡片配色 */
    val accentKey: String? = null
)

/** 已安装版本页：列表 / 选择 / 启动 / 删除 */
interface VerseInstalledVersionService {
    fun list(): List<VerseInstalledVersionUi>
    fun select(id: String)
    fun launch(id: String)
    fun delete(id: String)

    // ---- 以下为可选能力：不实现时共享页不显示对应入口，iOS 侧无需改动 ----

    /** 置顶开关（列表排序由实现的 [list] 决定） */
    fun setPinned(id: String, pinned: Boolean) = Unit

    /** 添加到主页卡片 / 从主页移除 */
    fun setHomeCard(id: String, on: Boolean) = Unit

    /** 删除并回报结果：失败原因回给页面（如「版本目录被占用」）；默认转调 [delete] 并视为成功 */
    fun delete(id: String, onResult: (Boolean, String?) -> Unit) {
        delete(id)
        onResult(true, null)
    }

    /** 可切换的游戏目录（绝对路径 -> 展示名）；空表示该平台没有多目录概念 */
    fun gameDirs(): List<Pair<String, String>> = emptyList()

    /** 当前激活的游戏目录；null 表示内置默认目录 */
    fun activeGameDir(): String? = null

    /** 切换游戏目录；空串表示回到内置默认目录 */
    fun switchGameDir(path: String) = Unit

    /** 移除已添加的游戏目录（不删文件） */
    fun removeGameDir(path: String) = Unit

    /** 弹出系统目录选择器，添加一个游戏目录 */
    fun addGameDir() = Unit

    /** 在文件浏览器里打开游戏目录根；不支持的平台为空操作 */
    fun openGameDir() = Unit

    /** 可清理项预览文案（逐行，页面对话框原样拼接）；空表示没有可清理内容 */
    fun cleanupPreview(): List<String> = emptyList()

    /** 执行清理：作用于上一次 [cleanupPreview] 的结果 */
    fun cleanup() = Unit

    /** 弹出系统文件选择器导入整合包 */
    fun importModpack() = Unit
}

object VerseInstalledVersionProvider {
    var service: VerseInstalledVersionService? = null
}

/**
 * 单个版本的独立启动设置。
 *
 * 字段与 Android 的 `VersionSettingsRepository.VersionSettings` 一一对应，默认值逐字一致，
 * 这样平台侧只需做字段搬运，页面不需要知道任何平台默认值。
 */
data class VerseVersionSettingsUi(
    /** 是否跟随全局启动设置（false = 本版本独立设置生效） */
    val usesGlobal: Boolean = true,
    /** 定向 Java 运行时名；"Auto" 表示自动选择 */
    val java: String = "Auto",
    val maxMemory: Int = 0,
    val minMemory: Int = 0,
    val autoMemory: Boolean = true,
    val javaArgs: String = "",
    val minecraftArgs: String = "",
    val notCheckJVM: Boolean = false,
    val notCheckGame: Boolean = false,
    val notCheckMod: Boolean = false,
    /** 启动后直接进入的服务器（ip 或 ip:端口） */
    val serverIp: String = "",
    val isolateGameDir: Boolean = true,
    /** default / opengl / vulkan */
    val graphicsBackend: String = "default",
    /** true = 系统驱动，false = turnip */
    val vkDriverSystem: Boolean = false,
    val renderer: String = "",
    val driver: String = "",
    val debugLog: Boolean = false,
    val forceResolution: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    /** 触控布局文件名；空 = 默认布局 */
    val controller: String = ""
)

/** 版本概览数据：标题 / 副标题 / 描述与图标刷新令牌 */
data class VerseVersionOverviewUi(
    val displayName: String = "",
    val subtitle: String = "",
    /** release / snapshot / old：决定版本图标与配色 */
    val kind: String = "release",
    /** 加载器提示：决定版本图标上的加载器标志 */
    val loaderHint: String? = null,
    /** 版本摘要（≤120 字） */
    val summary: String = "",
    /** 自定义信息（≤500 字） */
    val customInfo: String = "",
    /** 图标缓存令牌：变化时重新读取版本图标 */
    val iconReloadKey: Int = 0
)

/** 跟随全局时展示的全局启动设置摘要 */
data class VerseGlobalLaunchSummaryUi(
    val graphicsBackend: String = "",
    val renderer: String = "",
    val memory: String = "",
    val debugLog: String = ""
)

/** 可配置渲染器（目前是 MobileGlues）的驱动参数入口 */
data class VerseRendererConfigUi(
    val rendererId: String = "",
    val rendererName: String = "",
    val description: String = ""
)

/** 版本设置页的可选子页：页面只负责导航，内容由平台注入 */
data class VerseVersionSubPage(
    /** 子页键，回传给 subPageContent / onSubPageClick */
    val key: String,
    val label: String
)

/**
 * 「版本设置」页的平台能力：概览（描述/图标/重命名/导出/文件夹/删除）与
 * 版本独立配置（渲染器 / 图形 API / Java / 内存 / 参数 …）。
 *
 * 全部方法都有默认实现：平台不接入时页面只显示共享层能自解释的部分（iOS 保持现状）。
 */
interface VerseVersionSettingsService {
    /** 读取某个版本的独立设置 */
    fun versionSettings(id: String): VerseVersionSettingsUi = VerseVersionSettingsUi()

    /** 保存某个版本的独立设置 */
    fun saveVersionSettings(id: String, settings: VerseVersionSettingsUi) = Unit

    /** 从全局设置派生一份独立设置并返回（「启用版本独立设置」开关） */
    fun specialize(id: String): VerseVersionSettingsUi = versionSettings(id)

    /** 清除该版本的全部独立设置，回到跟随全局 */
    fun globalize(id: String) = Unit

    /** 概览数据（标题/副标题/摘要/自定义信息） */
    fun overview(id: String): VerseVersionOverviewUi = VerseVersionOverviewUi(displayName = id)

    fun saveSummary(id: String, summary: String) = Unit

    fun saveCustomInfo(id: String, info: String) = Unit

    /** 重命名版本（目录 + 版本 json + 选中记录 + 元数据一并迁移）；失败原因回给页面 */
    fun rename(id: String, newName: String, onResult: (Boolean, String?) -> Unit) = onResult(false, null)

    /** 选择并写入自定义版本图标 */
    fun setVersionIcon(id: String) = Unit

    /** 导出该版本目录为 zip */
    fun exportVersion(id: String) = Unit

    /** 打开版本目录（sub 为空 = 版本根目录，否则为 saves/mods 等子目录） */
    fun openVersionFolder(id: String, sub: String) = Unit

    /** 用其它应用打开版本目录 */
    fun openVersionWithOtherApp(id: String) = Unit

    /** 删除版本；失败原因回给页面 */
    fun deleteVersion(id: String, onResult: (Boolean, String?) -> Unit) = onResult(false, null)

    /** 图形 API 选项（id -> 展示名） */
    fun graphicsBackendOptions(): List<Pair<String, String>> = emptyList()

    /** Vulkan 驱动器选项（id -> 展示名） */
    fun vulkanDriverOptions(): List<Pair<String, String>> = emptyList()

    /** 触控布局选项（文件名 -> 展示名，不含「默认布局」项） */
    fun controlLayoutChoices(): List<Pair<String, String>> = emptyList()

    /** Java 运行时选项（运行时名 -> 展示名，不含「自动选择」项） */
    fun javaRuntimeChoices(): List<Pair<String, String>> = emptyList()

    /** 内存输入的建议范围（MB）；仅作提示，不做强制截断 */
    fun memoryRange(): IntRange = 512..4096

    /** 渲染器选项（id -> 展示名，不含「跟随全局设置」项） */
    fun rendererChoices(): List<Pair<String, String>> = emptyList()

    /** 跟随全局时的只读摘要 */
    fun globalLaunchSummary(): VerseGlobalLaunchSummaryUi = VerseGlobalLaunchSummaryUi()

    /** 可配置渲染器的入口信息；null = 当前生效渲染器没有可调参数 */
    fun rendererConfig(id: String): VerseRendererConfigUi? = null

    /** 打开渲染器参数配置（平台弹窗） */
    fun openRendererConfig(id: String) = Unit
}

object VerseVersionSettingsProvider {
    var service: VerseVersionSettingsService? = null
}

/** 版本下载页单个页签的快照（kind：release / snapshot / special / old / installed） */
data class VerseVersionCatalogUi(
    val loading: Boolean = false,
    val error: String? = null,
    val items: List<com.verse.explorer.app.ui.resources.VersionListItemUi> = emptyList()
)

/**
 * 「下载 / 版本列表」页的数据与操作：远程清单分页签、已安装列表、删除、刷新。
 *
 * 全部方法都有默认实现：平台不接入时页面只显示空列表（iOS 用自己的下载页，不受影响）。
 */
interface VerseVersionCatalogService {
    /** 当前下载源展示名（如 BMCLAPI 镜像） */
    fun sourceLabel(): String = ""

    /** 订阅某个页签的数据；返回取消订阅函数 */
    fun observe(kind: String, onState: (VerseVersionCatalogUi) -> Unit): () -> Unit = { }

    /** 触发刷新：force = 跳过缓存重新拉取（远程页签才有意义） */
    fun refresh(kind: String, force: Boolean = false) = Unit

    /** 删除已安装版本 */
    fun delete(id: String, onResult: (Boolean, String?) -> Unit) = onResult(false, null)
}

object VerseVersionCatalogProvider {
    var service: VerseVersionCatalogService? = null
}

/** 实例目录（材质包 / 光影包 / 模组）中的一行 */
data class VerseInstanceFileUi(
    val name: String = "",
    /** 已格式化的大小文案（由平台侧格式化，保证两端一致） */
    val sizeText: String = "",
    /** 附加信息：模组的 modid/版本、存档的最后游玩时间等 */
    val metaText: String = "",
    /** 是否启用（仅模组有意义） */
    val enabled: Boolean = true
)

/** 实例目录快照 */
data class VerseInstanceFilesUi(
    val loading: Boolean = false,
    val error: String? = null,
    val files: List<VerseInstanceFileUi> = emptyList()
)

/**
 * 实例文件浏览器：材质包 / 光影包（以及后续的模组）共用的目录读写能力。
 * 平台不接入时列表为空，页面显示空态。
 */
interface VerseInstanceFilesService {
    /** 订阅目录内容；返回取消订阅函数 */
    fun observe(
        versionId: String,
        folder: String,
        onState: (VerseInstanceFilesUi) -> Unit
    ): () -> Unit = { }

    /** 触发重新扫描（外部写入文件后调用） */
    fun refresh(versionId: String, folder: String) = Unit

    /** 导入（壳负责弹系统选择器）；folder 决定是否按 zip 解包 */
    fun importFiles(versionId: String, folder: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, null)

    fun deleteFile(versionId: String, folder: String, name: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, null)

    /** 启用 / 停用（模组改名 .jar ↔ .jar.disabled） */
    fun toggleFile(
        versionId: String,
        folder: String,
        name: String,
        enabled: Boolean,
        onResult: (Boolean, String?) -> Unit
    ) = onResult(false, null)

    /** 在平台的文件浏览器里打开该目录 */
    fun openFolder(versionId: String, folder: String) = Unit

    /** 该目录是否支持启停（模组） */
    fun supportsToggle(folder: String): Boolean = false

    /** 导入按钮文案；空串 = 用页面默认文案 */
    fun importLabel(folder: String): String = ""
}

object VerseInstanceFilesProvider {
    var service: VerseInstanceFilesService? = null
}

/** 存档行 */
data class VerseWorldUi(
    val id: String = "",
    val name: String = "",
    val sizeText: String = "",
    val lastPlayedText: String = "",
    val iconPath: String? = null
)

/** 存档备份行 */
data class VerseWorldBackupUi(
    val id: String = "",
    val worldName: String = "",
    val timeText: String = "",
    val sizeText: String = ""
)

/** 存档页快照：存档列表 + 备份列表；busy 用于导入/导出/恢复这类耗时操作的进度条 */
data class VerseWorldsUi(
    val loading: Boolean = false,
    val busy: Boolean = false,
    val worlds: List<VerseWorldUi> = emptyList(),
    val backups: List<VerseWorldBackupUi> = emptyList()
)

/** 存档页：列表 / 导入 / 导出 / 备份 / 恢复 / 重命名 / 删除 */
interface VerseWorldsService {
    fun observe(versionId: String, onState: (VerseWorldsUi) -> Unit): () -> Unit = { }

    fun refresh(versionId: String) = Unit

    fun importWorld(versionId: String, onResult: (Boolean, String?) -> Unit) = onResult(false, null)

    fun exportWorld(versionId: String, worldId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, null)

    fun backupWorld(versionId: String, worldId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, null)

    fun restoreBackup(versionId: String, backupId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, null)

    fun renameWorld(
        versionId: String,
        worldId: String,
        newName: String,
        onResult: (Boolean, String?) -> Unit
    ) = onResult(false, null)

    fun deleteWorld(versionId: String, worldId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, null)

    fun deleteBackup(versionId: String, backupId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, null)
}

object VerseWorldsProvider {
    var service: VerseWorldsService? = null
}

/** 模组列表行（显示文案由平台解析后填入） */
data class VerseModItemUi(
    val fileName: String = "",
    val displayName: String = "",
    /** 加载器标签：Fabric / Forge / Quilt … */
    val loaderHint: String = "",
    val version: String = "",
    val authors: String = "",
    val description: String = "",
    val enabled: Boolean = true,
    /** 模组包内图标路径（供平台图标插槽使用） */
    val logoPath: String? = null
)

data class VerseModsUi(
    val loading: Boolean = false,
    val error: String? = null,
    val mods: List<VerseModItemUi> = emptyList()
)

/** 模组详情：标题 + 副标题（加载器）+ 键值行 + 可回滚的旧版本文件 */
data class VerseModDetailUi(
    val title: String = "",
    val subtitle: String = "",
    val rows: List<Pair<String, String>> = emptyList(),
    val oldFiles: List<String> = emptyList()
)

data class VerseModConflictUi(
    val kind: String = "",
    val detail: String = "",
    val files: List<String> = emptyList()
)

data class VerseModConflictResultUi(
    val hasConflict: Boolean = false,
    val modCount: Int = 0,
    val conflicts: List<VerseModConflictUi> = emptyList()
)

data class VerseModUpdateUi(
    val name: String = "",
    val currentVersion: String = "",
    val newVersion: String = ""
)

data class VerseModUpdateResultUi(
    val updates: List<VerseModUpdateUi> = emptyList(),
    val unknownCount: Int = 0
)

/**
 * 模组页：列表（含搜索）/ 启停 / 导入 / 删除 / 详情与回滚 / 冲突检查 / 更新检查与批量更新。
 * 平台不接入时页面为空态（iOS 目前不展示该子页）。
 */
interface VerseModsService {
    /** 订阅模组列表；query 非空时由平台按文件名/模组名过滤 */
    fun observe(versionId: String, query: String, onState: (VerseModsUi) -> Unit): () -> Unit = { }

    fun refresh(versionId: String) = Unit

    fun importMods(versionId: String, onResult: (Boolean, String?) -> Unit) = onResult(false, null)

    fun setEnabled(
        versionId: String,
        fileName: String,
        enabled: Boolean,
        onResult: (Boolean, String?) -> Unit
    ) = onResult(false, null)

    fun deleteMod(versionId: String, fileName: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, null)

    /** 模组详情；null = 该文件解析不出元数据 */
    fun detail(versionId: String, fileName: String): VerseModDetailUi? = null

    /** 回滚到旧版本文件 */
    fun rollback(
        versionId: String,
        fileName: String,
        oldFile: String,
        onResult: (Boolean, String?) -> Unit
    ) = onResult(false, null)

    fun checkConflicts(versionId: String, onResult: (VerseModConflictResultUi) -> Unit) =
        onResult(VerseModConflictResultUi())

    /** 检查更新；失败时第二个参数是错误文案 */
    fun checkUpdates(versionId: String, onResult: (VerseModUpdateResultUi?, String?) -> Unit) =
        onResult(null, "当前平台不支持检查更新")

    /** 批量更新；onProgress 回传（已完成, 总数） */
    fun applyUpdates(
        versionId: String,
        names: List<String>,
        onProgress: (Int, Int) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) = onResult(false, null)
}

object VerseModsProvider {
    var service: VerseModsService? = null
}

/** 加载器选项（id -> 展示名） */
data class VerseLoaderOptionUi(val id: String = "", val label: String = "")

/** 当前版本信息（加载器安装页顶部） */
data class VerseLoaderCurrentUi(
    val versionId: String = "",
    val baseVersionId: String = "",
    val installedLoaderLabel: String = ""
)

/** 某加载器对当前基础版本的可用版本 */
data class VerseLoaderVersionsUi(
    val loading: Boolean = false,
    val error: String? = null,
    val versions: List<VerseLoaderOptionUi> = emptyList(),
    val selected: String = ""
)

/** 加载器安装页 */
interface VerseLoaderInstallService {
    fun current(versionId: String): VerseLoaderCurrentUi = VerseLoaderCurrentUi(versionId = versionId)

    /** 可选加载器（Forge / NeoForge / Fabric / Quilt / OptiFine） */
    fun loaders(): List<VerseLoaderOptionUi> = emptyList()

    /** 目标版本 id（「安装为新版本 X」里的 X） */
    fun targetVersionId(versionId: String, loaderId: String, loaderVersion: String): String = ""

    /** 订阅某加载器的可用版本；返回取消订阅函数 */
    fun observeVersions(
        versionId: String,
        loaderId: String,
        onState: (VerseLoaderVersionsUi) -> Unit
    ): () -> Unit = { }

    /** 安装：onStage 回传（阶段文案, 0..1 进度） */
    fun install(
        versionId: String,
        loaderId: String,
        loaderVersion: String,
        onStage: (String, Float) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) = onResult(false, null)
}

object VerseLoaderInstallProvider {
    var service: VerseLoaderInstallService? = null
}

/** 外置登录（authlib / 皮肤站）账号下的可选角色 */
data class VerseAuthlibProfileUi(
    val name: String = "",
    val id: String = ""
)

/** 外置登录服务器验证结果 */
data class VerseAuthlibServerUi(
    val success: Boolean = false,
    val name: String = "",
    val description: String = ""
)

/** 账户管理：列表 / 新增离线 / 选择 / 删除 / 微软登录 */
interface VerseAccountService {
    fun list(): List<VerseAccountUi>
    fun createOffline(username: String, onResult: (Boolean, String?) -> Unit)
    fun select(username: String, onResult: (Boolean, String?) -> Unit)
    fun delete(username: String)
    fun loginMicrosoft(onResult: (Boolean, String?) -> Unit)

    // ---- 以下为可选能力：不实现时共享页不显示对应入口，iOS 侧无需改动 ----

    /** 是否支持外置登录（authlib / 皮肤站） */
    fun supportsAuthlib(): Boolean = false

    /** 是否支持 Verse 皮肤站快捷登录（设备码 + 内置浏览器授权） */
    fun supportsVerseQuickLogin(): Boolean = false

    /** 外置登录地址的预填值（通常是皮肤站的 yggdrasil 根） */
    fun authlibDefaultServer(): String = ""

    /** 快捷登录展示用的服务器主机名（如 verselabs.cn） */
    fun verseQuickServerLabel(): String = ""

    /** 验证外置登录服务器；[onResult] 回传服务器名称与描述 */
    fun verifyAuthlibServer(server: String, onResult: (VerseAuthlibServerUi) -> Unit) =
        onResult(VerseAuthlibServerUi())

    /** 账号密码登录，取回该账号下的可选角色 */
    fun loginAuthlib(
        server: String,
        username: String,
        password: String,
        onProfiles: (List<VerseAuthlibProfileUi>) -> Unit,
        onError: (String) -> Unit
    ) = onError("外置登录不可用")

    /** 选定角色完成登录 */
    fun completeAuthlib(
        server: String,
        username: String,
        password: String,
        profile: VerseAuthlibProfileUi,
        onResult: (Boolean, String?) -> Unit
    ) = onResult(false, "外置登录不可用")

    /**
     * Verse 皮肤站快捷登录：授权在平台的内置浏览器里完成，状态通过 [onState] 回传。
     * phase：requesting / waiting / success / failed / cancelled，message：失败原因或成功账户名。
     */
    fun loginVerseQuick(onState: (String, String?) -> Unit) = Unit

    /** 取消快捷登录（关闭内置浏览器时调用） */
    fun cancelVerseQuick() = Unit

    /** 皮肤库入口：返回 true 表示平台自己接管（页面不再展示内置皮肤库） */
    fun openSkinLibrary(): Boolean = false
}

object VerseAccountProvider {
    var service: VerseAccountService? = null
}

/** 「账户详情」页里的一件本地皮肤（微软账户的本地皮肤库） */
data class VerseAccountSkinUi(
    /** 库内皮肤 id（应用 / 删除时回传） */
    val id: String = "",
    val name: String = "",
    /** default / slim */
    val model: String = "default",
    /** 整张皮肤位图（页面自己裁头像预览）；null 时页面显示名称首字占位 */
    val skin: androidx.compose.ui.graphics.ImageBitmap? = null
)

/** 「账户详情」页里的一件本地披风 */
data class VerseAccountCapeUi(
    /** 披风 id（装备时回传；空串始终表示「未装备」） */
    val id: String = "",
    /** 披风 PNG 位图；null 时页面显示占位 */
    val image: androidx.compose.ui.graphics.ImageBitmap? = null
)

/** 「账户详情」页的数据快照 */
data class VerseAccountDetailUi(
    /** 3D 预览用的整张皮肤：平台按「本地皮肤 → 网络皮肤 → 默认皮肤」解析；null = 没有预览 */
    val skin: androidx.compose.ui.graphics.ImageBitmap? = null,
    /** 当前装备的披风（共享 3D 组件不绘制披风，仅用于状态与缩略图） */
    val cape: androidx.compose.ui.graphics.ImageBitmap? = null,
    /** 本地皮肤库（仅微软账户有内容） */
    val skins: List<VerseAccountSkinUi> = emptyList(),
    /** 本地披风库 */
    val capes: List<VerseAccountCapeUi> = emptyList(),
    /** 当前装备的披风 id；空串 = 未装备 */
    val selectedCapeId: String = ""
)

/**
 * 「账户详情」页的能力开关。
 *
 * 全为 false 时页面退化为只读：皮肤 / 披风的编辑区块整块隐藏（iOS 不接也不崩）。
 */
data class VerseAccountDetailCapabilities(
    /** 离线账户：从本地图片上传皮肤 */
    val uploadOfflineSkin: Boolean = false,
    /** 微软账户：导入本地皮肤到本地皮肤库 */
    val importMicrosoftSkin: Boolean = false,
    /** 微软账户：把本地皮肤应用到 Minecraft 官方 */
    val applyMicrosoftSkin: Boolean = false,
    /** 微软账户：删除本地皮肤 */
    val deleteMicrosoftSkin: Boolean = false,
    /** 导入本地披风并装备 */
    val importCape: Boolean = false,
    /** 拉取账户官方披风并装备 */
    val fetchOfficialCape: Boolean = false,
    /** 装备 / 卸下披风 */
    val selectCape: Boolean = false
)

/**
 * 「账户详情」页的平台能力：皮肤 / 披风库的读取与编辑、刷新皮肤、提示。
 *
 * 全部方法都有默认实现：平台不接入时页面只显示只读信息（iOS 保持现状）。
 * 需要系统图片选择器的动作由平台壳弹选择器，选完再回调结果。
 */
interface VerseAccountDetailService {
    /** 读取详情快照（3D 预览皮肤 + 本地皮肤库 + 披风库） */
    suspend fun load(accountId: String): VerseAccountDetailUi = VerseAccountDetailUi()

    /** 能力开关；默认全关 */
    fun capabilities(): VerseAccountDetailCapabilities = VerseAccountDetailCapabilities()

    /** 「获取账户披风」是否可点（账户自带披风地址，或外置登录服务器能给出纹理） */
    fun canFetchOfficialCape(accountId: String): Boolean = false

    /** 刷新皮肤（重新拉取账户信息）；默认空操作 */
    suspend fun refreshSkin(accountId: String) = Unit

    /** 离线账户上传皮肤；失败原因回给页面 */
    fun uploadOfflineSkin(accountId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持上传皮肤")

    /** 微软账户导入本地皮肤到本地皮肤库；model = default / slim */
    fun importMicrosoftSkin(accountId: String, model: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持导入皮肤")

    /** 微软账户把本地皮肤应用到 Minecraft 官方；第二个参数是页面内联提示文案 */
    fun applyMicrosoftSkin(accountId: String, skinId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持应用皮肤")

    /** 微软账户删除本地皮肤 */
    fun deleteMicrosoftSkin(accountId: String, skinId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持删除皮肤")

    /** 导入本地披风并装备 */
    fun importCape(accountId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持导入披风")

    /** 拉取账户官方披风并装备 */
    fun fetchOfficialCape(accountId: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持获取官方披风")

    /** 装备 / 卸下披风（capeId 空串 = 卸下） */
    fun selectCape(accountId: String, capeId: String) = Unit

    /** 平台提示（文案由页面传入，与安卓原版逐字一致） */
    fun toast(message: String) = Unit
}

object VerseAccountDetailProvider {
    var service: VerseAccountDetailService? = null
}

/** 皮肤站皮肤库里的一件公开皮肤（展示模型） */
data class VerseSkinLibraryItemUi(
    /** 皮肤站 tid（应用皮肤时回传给平台） */
    val id: Int = 0,
    val name: String = "",
    /** classic / slim，对应皮肤站的 steve / alex */
    val model: String = "classic",
    /** 皮肤图片直链：由服务端给出，页面不自己拼地址 */
    val url: String = "",
    val likes: Int = 0
) {
    val isSlim: Boolean get() = model == "slim"
}

/** 皮肤库一页数据：分页信息 + 总数；[error] 非空表示这一页加载失败 */
data class VerseSkinLibraryPageUi(
    val page: Int = 0,
    val total: Int = 0,
    val items: List<VerseSkinLibraryItemUi> = emptyList(),
    val error: String? = null
)

/**
 * 「皮肤库」页的平台能力：公开皮肤列表（分页）、当前换肤账号、应用皮肤、卡片缩略图。
 *
 * 账号类型判定、站点地址选择、换肤请求下发都在平台侧，页面只消费展示模型。
 * 全部方法都有默认实现：平台不接入时页面按「加载失败」降级（iOS 不接也不崩）。
 */
interface VerseSkinLibraryService {
    /** 当前要换肤的账号名；null = 还没有账号（页面显示「先添加一个账号」） */
    fun currentAccountName(): String? = null

    /** 读取一页公开皮肤（page 从 1 开始）；失败时把文案放进 [VerseSkinLibraryPageUi.error] */
    suspend fun loadPage(page: Int): VerseSkinLibraryPageUi =
        VerseSkinLibraryPageUi(page = page, error = "当前平台不支持皮肤库")

    /** 卡片缩略图：平台有离屏渲染时给预渲染的人形位图；null 时页面用共享 3D 组件渲染 */
    suspend fun thumbnail(skin: VerseSkinLibraryItemUi): androidx.compose.ui.graphics.ImageBitmap? = null

    /** 把皮肤应用到当前账号；message 是给用户看的说明，页面拼成「「名称」说明」 */
    fun applySkin(skin: VerseSkinLibraryItemUi, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持切换皮肤")

    /** 换肤成功后刷新账号列表（头像 / 皮肤缓存已失效） */
    fun refreshAccounts() = Unit
}

object VerseSkinLibraryProvider {
    var service: VerseSkinLibraryService? = null
}

/** 引擎设置快照（iOS 侧对应 Amethyst 的 launcher_preferences） */
data class VerseEngineSettings(
    val memoryMb: Int = 1024,
    val resolutionPercent: Int = 100,
    val renderer: String = "auto",
    val maxFramerate: Boolean = true,
    val performanceHud: Boolean = false,
    val debugLogging: Boolean = false,
    val gestureMouse: Boolean = true,
    val gyroscope: Boolean = false,
    /** 无 JIT 解释执行：不依赖调试器直接启动（速度很慢，仅作兼容模式） */
    val noJit: Boolean = false
)

interface VerseEngineSettingsService {
    fun load(): VerseEngineSettings
    fun save(settings: VerseEngineSettings)
    fun defaultSettings(): VerseEngineSettings = VerseEngineSettings()
    fun rendererOptions(): List<Pair<String, String>>
    /** 已安装的 Java 运行时（版本号 -> 展示名） */
    fun javaRuntimes(): List<Pair<String, String>> = emptyList()
    fun memoryRangeMb(): IntRange = 512..4096
    /** 打开平台自带的触控布局编辑器；不支持的平台为空操作 */
    fun openCustomControls() = Unit
    /** 某个已安装版本单独指定的渲染器；null/空串表示跟随全局 */
    fun versionRenderer(versionId: String): String? = null
    fun setVersionRenderer(versionId: String, renderer: String) = Unit
    /** 已安装的触控布局文件（文件名 -> 展示名） */
    fun controlLayouts(): List<Pair<String, String>> = emptyList()
    fun currentControlLayout(): String? = null
    fun selectControlLayout(fileName: String) = Unit
}

object VerseEngineSettingsProvider {
    var service: VerseEngineSettingsService? = null
}

/**
 * Java 管理页的数据契约。
 *
 * 安卓：四个大版本（8/17/21/25）各自可下载安装、可导入本地 zip；
 * iOS：运行时随包内置，[supportsInstall]/[supportsImport] 返回 false，
 * 页面只展示内置运行时并允许切换默认版本与 JVM 参数。
 */
data class VerseJavaBuildUi(
    /** 存储/文件名里用的大版本号（"8" / "17" / "21" / "25"） */
    val version: String = "",
    val displayName: String = "",
    /** 支持的 Minecraft 版本区间文案 */
    val mcVersions: String = ""
)

data class VerseJavaRuntimeUi(
    val version: Int = 0,
    val name: String = "",
    val arch: String = "",
    val path: String = ""
)

interface VerseJavaService {
    /** 平台支持的 Java 大版本列表（决定页面展示几行） */
    fun builds(): List<VerseJavaBuildUi> = emptyList()
    fun installedRuntimes(): List<VerseJavaRuntimeUi> = emptyList()
    /** 当前默认的 Java 大版本号 */
    fun selectedVersion(): String = ""
    fun setSelectedVersion(version: String) = Unit
    fun gcType(): String = "G1GC"
    fun setGcType(gc: String) = Unit
    /** 指定 Java 版本可用的垃圾回收器；平台未接入时为空 */
    fun gcOptions(javaVersion: String): List<String> = emptyList()
    /** 实际下发的 JVM 参数预览 */
    fun jvmArgsPreview(javaVersion: String, gcType: String): List<String> = emptyList()
    fun customJvmArgs(): String = ""
    fun setCustomJvmArgs(args: String) = Unit
    /** 是否支持下载安装 / 导入本地运行时（iOS 内置运行时，两者均为 false） */
    fun supportsInstall(): Boolean = false
    fun supportsImport(): Boolean = false
    /**
     * 安装指定大版本：[onProgress] 收阶段性文案，[onResult] 收最终结果（成功与否 + 错误文案）。
     * 回调可能在后台线程触发，调用方须自行切回 UI 线程。
     */
    fun install(version: String, onProgress: (String) -> Unit, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持安装 Java 运行时")
    /** 导入本地 Java 包（平台负责弹选择器）；语义同 [install] */
    fun importRuntime(onProgress: (String) -> Unit, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持导入 Java 运行时")
    /** 重新扫描已安装运行时 */
    fun refresh() = Unit
}

object VerseJavaProvider {
    var service: VerseJavaService? = null
}

/**
 * 启动器设置（全局）的展示模型：与安卓 `SettingsScreen` 的「启动设置」子页逐字段对应。
 *
 * 平台适配器负责把它读写到各自的持久化键上；未接入的字段保持默认值即可。
 */
data class VerseSettingsUi(
    /** 忽略刘海屏（全屏） */
    val ignoreNotch: Boolean = false,
    /** VerseX 渲染器开关（安卓侧暂不可用，仅展示） */
    val versexRenderer: Boolean = false,
    /** VerseX 渲染管线缓存 */
    val versexPipelineCache: Boolean = true,
    /** 图形 API：default / opengl / vulkan */
    val graphicsBackend: String = "default",
    /** Vulkan 驱动器：system / turnip */
    val vkDriver: String = "system",
    val notCheckGame: Boolean = false,
    val debugLog: Boolean = false,
    val requestMicPermission: Boolean = true,
    val showSnapshots: Boolean = false,
    /** 启动器可见性：keep / hide / close */
    val launcherVisibility: String = "keep",
    val windowTitle: String = "Minecraft",
    val keepScreenOn: Boolean = true,
    val showFps: Boolean = false,
    val autoSetChinese: Boolean = true,
    val fullscreen: Boolean = true,
    /** 启动器沉浸式全屏 */
    val launcherFullScreen: Boolean = false,
    /** 游戏窗口宽高（字符串，允许用户手输） */
    val gameWidth: String = "1280",
    val gameHeight: String = "720",
    /** 渲染分辨率比例：100 / 85 / 70 / 55 */
    val renderScalePercent: Int = 100,
    val renderer: String = "",
    val javaVersion: String = "17",
    val gcType: String = "G1GC",
    /** 最大内存（MB），安卓原版滑杆范围 2048..12288 */
    val maxMemoryMb: Float = 4096f,
    val customJvmArgs: String = "",
    /** 启动方式：pojav / boat */
    val launchMethod: String = "pojav",
    /** 下载源：bmclapi / official / mojang */
    val downloadSource: String = "bmclapi",
    /** 调试模式（额外调试信息与日志） */
    val debugMode: Boolean = false
)

/** 检查更新结果（关于页展示版本更新弹窗用） */
data class VerseUpdateUi(
    val versionName: String = "",
    val releaseDate: String = "",
    val changelog: List<String> = emptyList(),
    val downloadUrl: String = ""
)

/** 游戏目录信息（安卓可迁移到应用专属外部目录；iOS 沙盒无此概念） */
data class VerseGameDirUi(
    val path: String = "",
    /** 是否位于「文件管理器可见」的外部目录 */
    val accessible: Boolean = false,
    val hint: String = ""
)

interface VerseSettingsService {
    fun load(): VerseSettingsUi = VerseSettingsUi()
    fun save(settings: VerseSettingsUi) = Unit
    /** 可用渲染器（库存在 + 已装插件）；空表示平台不提供切换 */
    fun rendererOptions(): List<Pair<String, String>> = emptyList()
    /** 是否支持导入渲染器插件 APK */
    fun supportsRendererPluginImport(): Boolean = false
    fun importRendererPlugin(onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持导入渲染器插件")
    fun gameDir(): VerseGameDirUi = VerseGameDirUi()
    /** 是否支持把游戏目录迁移到可访问目录 */
    fun supportsGameDirMigration(): Boolean = false
    fun migrateGameDir(
        onProgress: (percent: Int, copied: Int, total: Int, currentName: String) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) = onResult(false, "当前平台不支持迁移游戏目录")
    /** 打开平台的 Java 运行时管理页 */
    fun openJavaSettings() = Unit
    /** 手动检查更新：null 表示已是最新（或不做检查） */
    suspend fun checkUpdate(): VerseUpdateUi? = null
    /** 后台更新检查的状态提示；null 表示平台没有后台检查能力 */
    fun backgroundUpdateHint(): String? = null
    /** 是否还需要用户去允许后台运行（安卓的电池优化） */
    fun needsBackgroundUpdatePermission(): Boolean = false
    fun requestBackgroundUpdatePermission() = Unit
    /** 恢复默认设置 */
    fun resetAll() = Unit
}

object VerseSettingsProvider {
    var service: VerseSettingsService? = null
}

/** 主题色板项：key 为平台主题键（ColorThemeType.name），colorArgb 用于色块展示 */
data class VerseThemeOption(
    val key: String = "",
    val label: String = "",
    val colorArgb: Long = 0L
)

/** 个性化页的展示状态（与安卓 `VersePersonalization` 的取值一一对应） */
data class VersePersonalizationUi(
    val colorTheme: String = "",
    val paletteStyle: String = "",
    val darkMode: String = "",
    /** 自定义强调色（ARGB）；null 表示未设置 */
    val customAccentArgb: Long? = null,
    /** 背景风格：none / image / video */
    val backgroundStyle: String = "none",
    val hasBackgroundImage: Boolean = false,
    val hasBackgroundVideo: Boolean = false,
    /** 背景可用（图片/视频文件存在且风格不是 none） */
    val backgroundValid: Boolean = false,
    val backgroundOpacity: Int = 100,
    val backgroundBlur: Int = 0,
    /** 模糊类型：background（整层模糊）/ foreground（前景毛玻璃） */
    val backgroundBlurType: String = "background",
    val videoVolume: Int = 100,
    val pageAnimStyle: String = "",
    val pageAnimSpeed: Float = 1f
)

interface VersePersonalizationService {
    fun load(): VersePersonalizationUi = VersePersonalizationUi()
    /** 主题色板（顺序即页面展示顺序，按 4 个一行铺） */
    fun themeOptions(): List<VerseThemeOption> = emptyList()
    fun paletteStyles(): List<Pair<String, String>> = emptyList()
    fun darkModes(): List<Pair<String, String>> = emptyList()
    fun pageAnimStyles(): List<Pair<String, String>> = emptyList()
    fun pageAnimSpeeds(): List<Pair<String, String>> = emptyList()
    fun applyColorTheme(key: String) = Unit
    fun applyPaletteStyle(key: String) = Unit
    fun applyDarkMode(key: String) = Unit
    fun applyCustomAccent(argb: Long) = Unit
    fun clearCustomAccent() = Unit
    fun applyPageAnimStyle(key: String) = Unit
    fun applyPageAnimSpeed(value: Float) = Unit
    fun setBackgroundStyle(style: String) = Unit
    /** 导入背景资源：kind = image / video，由平台弹选择器并落盘 */
    fun importBackground(kind: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "当前平台不支持导入背景")
    fun setBackgroundOpacity(value: Int) = Unit
    fun setBackgroundBlur(value: Int) = Unit
    fun setBackgroundBlurType(value: String) = Unit
    fun setVideoVolume(value: Int) = Unit
    fun clearBackground() = Unit
}

object VersePersonalizationProvider {
    var service: VersePersonalizationService? = null
}

/** 触控布局文件（本地） */
data class VerseControlLayoutUi(
    val fileName: String = "",
    val name: String = "",
    val isDefault: Boolean = false,
    /** 附加说明（版本/作者、文件大小等，平台可留空） */
    val detail: String = "",
    /** 是否允许删除（如内置 Default.json 不允许） */
    val deletable: Boolean = true
)

interface VerseControlLayoutsService {
    fun layouts(): List<VerseControlLayoutUi> = emptyList()
    fun setDefault(fileName: String) = Unit
    fun delete(fileName: String) = Unit
    /** 打开平台的布局编辑器；不支持的平台为空操作 */
    fun openEditor(fileName: String) = Unit
    /** 详情弹窗的键值行；空表示平台不提供详情 */
    fun detail(fileName: String): List<Pair<String, String>> = emptyList()
    /** 导入布局 json：平台弹选择器、校验并落盘（安卓会把 ZL2 布局转成 FCL 格式） */
    fun importLayout(onResult: (Boolean, String?) -> Unit) = onResult(false, "当前平台不支持导入布局")
}

object VerseControlLayoutsProvider {
    var service: VerseControlLayoutsService? = null
}

/** 控制设置（鼠标/手势/陀螺仪/菜单/物品栏/手柄/控制面板）的全部字段 */
data class VerseControlSettingsUi(
    // 鼠标
    val mouseMoveMode: Int = 0,
    val mouseSensitivity: Int = 100,
    val mouseSensitivityCursor: Int = 100,
    val mouseSize: Int = 12,
    val mouseOffsetX: Int = 0,
    val mouseOffsetY: Int = 0,
    val physicalMouseMode: Boolean = false,
    val mouseLongPressDelay: Int = 300,
    // 手势
    val disableGesture: Boolean = false,
    val disableBEGesture: Boolean = false,
    val gestureMode: Int = 0,
    val disableLeftTouch: Boolean = false,
    val gestureControl: Boolean = false,
    val gestureTapAction: Int = 0,
    val gestureLongPressAction: Int = 0,
    val gestureLongPressDelay: Int = 300,
    // 陀螺仪
    val enableGyroscope: Boolean = false,
    val invertGyroscope: Boolean = false,
    val gyroscopeSensitivity: Int = 50,
    val gyroscopeSampleRate: Int = 20,
    val gyroscopeSmoothing: Boolean = true,
    val gyroscopeSmoothingWindow: Int = 5,
    // 显示与菜单
    val showMenuBall: Boolean = false,
    val menuBallOpacity: Int = 100,
    val lockMenuView: Boolean = false,
    val hideMenuView: Boolean = false,
    val showMemory: Boolean = false,
    val showLog: Boolean = false,
    val autoShowLog: Boolean = false,
    val disableSoftKeyAdjust: Boolean = false,
    val performanceMode: Boolean = false,
    /** 物品栏判定方式：auto（跟随游戏 GUI 缩放）/ custom（自定义尺寸） */
    val itemBarRule: String = "auto",
    val itemBarWidth: Int = 0,
    val itemBarHeight: Int = 0,
    val itemBarDoubleTap: Boolean = true,
    val itemBarLongPress: Boolean = true,
    val cursorOffset: Int = 0,
    // 手柄
    val gamepadInputMode: String = "MAPPED",
    val gamepadDeadzone: Int = 10,
    // 控制面板
    val autoFit: Boolean = true,
    val autoFitDist: Int = 2,
    /** 「长按丢弃」说明文案里插值的延迟（毫秒） */
    val itemBarLongPressDelay: Int = 300
)

interface VerseControlSettingsService {
    fun load(): VerseControlSettingsUi = VerseControlSettingsUi()
    fun save(settings: VerseControlSettingsUi) = Unit
}

object VerseControlSettingsProvider {
    var service: VerseControlSettingsService? = null
}

/** 手柄单个按键的绑定状态 */
data class VerseGamepadButtonUi(
    val keyCode: Int = 0,
    val label: String = "",
    /** 已绑定的目标按键名称（可多选） */
    val targets: List<String> = emptyList()
)

data class VerseGamepadUi(
    val enabled: Boolean = false,
    val profile: String = "",
    val profiles: List<String> = emptyList(),
    val defaultProfile: String = "",
    /** 可绑定的目标键：名称 -> keyCode */
    val bindableKeys: List<Pair<String, Int>> = emptyList(),
    /** 按模式（in_game / menu）给出的按键行 */
    val buttons: Map<String, List<VerseGamepadButtonUi>> = emptyMap()
)

interface VerseGamepadService {
    fun load(): VerseGamepadUi = VerseGamepadUi()
    fun setEnabled(enabled: Boolean) = Unit
    fun setProfile(name: String) = Unit
    /** 新建档案，重名等失败返回 false */
    fun createProfile(name: String): Boolean = false
    fun deleteProfile(name: String) = Unit
    /** 切换某按键在指定模式下的目标键（已是目标则移除，与原版一致） */
    fun toggle(mode: String, buttonKeyCode: Int, targetKeyCode: Int) = Unit
    fun clear(mode: String, buttonKeyCode: Int) = Unit
    fun reset(mode: String, buttonKeyCode: Int) = Unit
    fun resetAll(mode: String) = Unit
}

object VerseGamepadProvider {
    var service: VerseGamepadService? = null
}

/**
 * 联机页平台能力：网络信息 + 多人联机开关 + 日志导出。
 *
 * 左栏子页由能力开关驱动：「陶瓦联机」「红石联机」「联机隧道」分别对应
 * [supportsTerracotta] / [supportsRedstone] / [supportsTunnel]，
 * 平台不接入时共享页自动隐藏对应入口；「本机局域网IP」「使用说明」始终展示。
 */
interface VerseLanService {
    fun localIps(): List<String>
    fun isMultiplayerEnabled(): Boolean
    fun setMultiplayerEnabled(enabled: Boolean)
    /** 导出/分享联机日志；不支持的平台为空操作 */
    fun shareLog() = Unit

    // ---- 以下为能力开关：默认按平台是否注册了对应服务推断 ----

    /**
     * 是否支持陶瓦联机（Terracotta）：出现「陶瓦联机」子页。
     * 默认跟随 [VerseTerracottaProvider] 是否注入实现。
     */
    fun supportsTerracotta(): Boolean = VerseTerracottaProvider.service != null

    /** 是否支持红石联机（RedStone 中转隧道）：出现「红石联机」子页；默认不支持 */
    fun supportsRedstone(): Boolean = false

    /**
     * 是否支持 P2P 联机隧道（sculk / iroh）：出现「联机隧道」子页。
     * 默认跟随 [VerseTunnelProvider] 是否注入实现（iOS 已接入，行为保持不变）。
     */
    fun supportsTunnel(): Boolean = VerseTunnelProvider.service != null
}

object VerseLanProvider {
    var service: VerseLanService? = null
}

/** 陶瓦联机页的状态快照（启动器侧只承载开关与用户须知） */
data class VerseTerracottaUi(
    /** 是否已启用多人联机 */
    val enabled: Boolean = false,
    /** 已经确认过的用户须知版本；小于 [noticeVersion] 时需要弹用户须知 */
    val acceptedNoticeVersion: Int = 0,
    /** 当前用户须知版本（平台内置） */
    val noticeVersion: Int = 0
)

/**
 * 陶瓦联机页的平台能力：联机开关 / 用户须知 / 日志导出 / 官网入口。
 *
 * 房间的创建与加入需要游戏进程与 VPN 授权上下文，由平台自己的联机菜单承载
 * （安卓为游戏内联机菜单），启动器页只负责开关、教程与日志。
 * 全部方法都有默认实现：平台不接入时页面自动隐藏（iOS 行为不变）。
 */
interface VerseTerracottaService {
    /** 读取当前状态（开关 + 用户须知版本） */
    fun state(): VerseTerracottaUi = VerseTerracottaUi()

    /** 设置多人联机开关：平台负责持久化，开启时顺带申请通知权限 */
    fun setEnabled(enabled: Boolean) = Unit

    /** 确认用户须知并启用联机 */
    fun acceptNotice() = Unit

    /** 导出 / 分享联机核心日志 */
    fun shareLog() = Unit

    /** 打开官网（「关于 EasyTier」卡片） */
    fun openHomepage() = Unit
}

object VerseTerracottaProvider {
    var service: VerseTerracottaService? = null
}

/** 联机隧道状态快照 */
data class VerseTunnelState(
    /** idle / starting / active / stopping */
    val phase: String = "idle",
    /** host / join / 空 */
    val mode: String = "",
    /** 房主可分享的 sculk:// 联机码 */
    val uri: String = "",
    /** 房客本地监听地址，如 127.0.0.1:25565 */
    val localAddress: String = "",
    val error: String = "",
    val peers: Int = 0,
    val logs: List<String> = emptyList()
)

/** P2P 联机隧道（Minecraft 多人）：建房 / 加入 / 停止 / 状态查询 */
interface VerseTunnelService {
    fun startHost(port: Int)
    fun startJoin(uri: String, localPort: Int)
    fun stop()
    fun state(): VerseTunnelState
}

object VerseTunnelProvider {
    var service: VerseTunnelService? = null
}

/** 整合包下载 / 安装弹窗状态 */
data class VerseModpackState(
    val visible: Boolean = false,
    /** download / install / done / error */
    val phase: String = "idle",
    /** -1 表示未知总量 */
    val progress: Float = -1f,
    val title: String = "",
    val iconUrl: String? = null,
    val status: String = "",
    val error: String? = null,
    val profileName: String = ""
)

/** 整合包安装（复用引擎的 mrpack 安装链路） */
interface VerseModpackService {
    fun install(title: String, iconUrl: String?, fileUrl: String, fileSize: Long)
    fun dismiss()
    fun state(): VerseModpackState
}

object VerseModpackProvider {
    var service: VerseModpackService? = null
}

/** 传输页平台能力：选择文件、保存位置、点对点收发 */
interface VerseTransferService {
    fun pickAndSend(
        onName: (String) -> Unit,
        onCode: (String) -> Unit,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit
    )

    fun pickSaveDirectory(onPicked: (String?) -> Unit)

    /** 已选保存位置的展示文案；未选择时为 null */
    fun saveDirectoryLabel(): String?

    fun receive(code: String, onProgress: (Float) -> Unit, onResult: (Boolean, String) -> Unit)
}

object VerseTransferProvider {
    var service: VerseTransferService? = null
}

/**
 * Rust 版（Horizon 原生引擎）平台能力。
 *
 * Android 的引擎以 libhorizon.so 形式内置在 APK 里；iOS 目前没有对应的引擎构建，
 * 因此不注入实现，页面按「引擎缺失」降级（与 Android 引擎未随包收编时同一分支）。
 * 引擎就绪后只需在这里注册实现，页面无需改动。
 */
interface VerseHorizonService {
    /** 已内置的引擎版本号；空串表示引擎缺失 */
    fun engineVersion(): String

    /** 派生数据 + 26.3 游戏文件是否已准备完成 */
    fun isInstalled(): Boolean

    /** 开始准备：阶段文案 + 进度（-1 表示总量未知） */
    fun install(onStage: (String, Float) -> Unit, onResult: (Boolean, String?) -> Unit)

    /** 启动 Rust 版游戏 */
    fun launch()
}

object VerseHorizonProvider {
    var service: VerseHorizonService? = null
}

/** 「下载源」区块的一行选项 */
data class VerseInstallSourceUi(
    val id: String = "",
    val name: String = "",
    val desc: String = ""
)

/** 「模组加载器」区块的一行选项：id 为空串表示「不安装（原版）」 */
data class VerseInstallLoaderUi(
    val id: String = "",
    val name: String = "",
    val desc: String = "",
    /** 图标资源路径（icons/loader_icon_*.png）：共享层按路径解码，平台不参与绘制 */
    val iconAsset: String = ""
)

/** 某加载器对当前基础版本可用的一个版本 */
data class VerseInstallLoaderVersionUi(
    /** 版本号（回传给 [VerseVersionInstallService.startInstall]） */
    val version: String = "",
    /** 展示名；留空时页面显示「加载器名 + 版本号」 */
    val label: String = "",
    /** 加载器标注（如 release / latest）；空串不显示第二行 */
    val type: String = ""
)

/**
 * 版本安装页的状态快照。
 *
 * 静态部分（类型标签 / 图标 / 选项列表）平台留空时由共享页按版本类型与内置选项兜底；
 * 安装状态部分由平台适配器从各自的安装任务映射而来。
 */
data class VerseVersionInstallUi(
    /** 当前快照对应的版本 id：页面只用同 id 的快照，避免串版本 */
    val versionId: String = "",
    /** 类型标签（如「快照版」）；留空时页面按 versionType 自行映射 */
    val typeLabel: String = "",
    /** 类型图标资源路径；留空时页面按 versionType 自行映射 */
    val typeIconAsset: String = "",
    /** 下载源选项；空表示用共享页内置的两项 */
    val sources: List<VerseInstallSourceUi> = emptyList(),
    /** 模组加载器选项；空表示用共享页内置的六项 */
    val loaders: List<VerseInstallLoaderUi> = emptyList(),
    /** 平台预置选中的加载器；留空表示由用户选择 */
    val selectedLoader: String = "",
    /** 加载器可用版本（平台也可由页面调用 fetchLoaderVersions 自行拉取） */
    val loaderVersions: List<VerseInstallLoaderVersionUi> = emptyList(),
    val loaderLoading: Boolean = false,
    val loaderError: String? = null,
    /** 安装状态 */
    val installing: Boolean = false,
    val completed: Boolean = false,
    val failed: Boolean = false,
    /** 安装进度文案（阶段说明） */
    val progressText: String = "",
    val error: String? = null,
    /** 安装流程卡片：preparing / version / client / libraries / assets / files / done / failed */
    val stage: String = "preparing",
    val progress: Float = 0f,
    val downloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speed: Long = 0L,
    /** 当前下载的文件名 */
    val currentFile: String = "",
    /** 实际安装目录名（命名弹窗里用户填的名字） */
    val installName: String = "",
    /** 安装弹窗是否已最小化到下载小窗 */
    val minimized: Boolean = false,
    /** 安装结果（完成/失败）是否已经提示过 */
    val resultNotified: Boolean = false
)

/**
 * 「版本下载 / 安装」页的平台能力：安装状态订阅、加载器版本拉取、安装下发与取消、
 * 命名冲突判断、移动网络提示、最小化与结果提示记账。
 *
 * 全部方法都有默认实现：平台不接入时页面只展示只读信息（iOS 目前不展示该页）。
 */
interface VerseVersionInstallService {
    /** 订阅安装状态；返回取消订阅函数 */
    fun observe(versionId: String, onState: (VerseVersionInstallUi) -> Unit): () -> Unit = { }

    /** 可选加载器（含「不安装（原版）」）；空表示用共享页内置选项 */
    fun loaders(): List<VerseInstallLoaderUi> = emptyList()

    /** 拉取某加载器对该版本的可用版本：失败时给错误文案 */
    fun fetchLoaderVersions(
        versionId: String,
        loaderId: String,
        onResult: (List<VerseInstallLoaderVersionUi>?, String?) -> Unit
    ) = onResult(emptyList(), null)

    /** 现在能否开始下载（下载是独占任务：其它下载进行中时为 false） */
    fun canStartInstall(): Boolean = false

    /** 下发安装任务；loaderId 为空串表示原版 */
    fun startInstall(
        versionId: String,
        versionType: String,
        versionUrl: String,
        installName: String,
        loaderId: String,
        loaderVersion: String?
    ) = Unit

    /** 取消安装并清理本次残留 */
    fun cancelInstall() = Unit

    /** 清掉安装状态（结果弹窗关闭后调用，避免重进页面再弹） */
    fun resetInstallState() = Unit

    /** 安装名是否冲突：已安装版本重名，或带加载器时与基础原版目录同名 */
    fun nameConflicts(versionId: String, name: String, hasLoader: Boolean): Boolean = false

    /** 当前是否在使用移动数据网络（下载前确认） */
    fun isMobileNetwork(): Boolean = false

    /** 把安装弹窗最小化到下载小窗 */
    fun minimize() = Unit

    /** 标记安装结果已经提示过 */
    fun markResultNotified() = Unit

    /** 在平台的文件浏览器里打开版本目录；不支持的平台为空操作 */
    fun openFolder(versionId: String) = Unit

    /** 是否支持安装（iOS 只读时为 false） */
    fun supportsInstall(): Boolean = true
}

object VerseVersionInstallProvider {
    var service: VerseVersionInstallService? = null
}
