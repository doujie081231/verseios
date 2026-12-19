package com.verse.explorer.app.ui.host

/**
 * 一级页面所需的平台能力契约。
 *
 * 共享 UI 只依赖这里的接口，Android / iOS 壳在启动时注入实现，
 * 页面本身不接触任何平台 API（与 [com.verse.explorer.app.ui.VersePlatformServices] 同一思路）。
 */

/** 账户摘要：两端共用展示模型 */
data class VerseAccountUi(
    /** 账户文件名 / 唯一键 */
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
    /** 版本 id；整合包为 profile:<名称> */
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
    val selected: Boolean = false
)

/** 已安装版本页：列表 / 选择 / 启动 / 删除 */
interface VerseInstalledVersionService {
    fun list(): List<VerseInstalledVersionUi>
    fun select(id: String)
    fun launch(id: String)
    fun delete(id: String)
}

object VerseInstalledVersionProvider {
    var service: VerseInstalledVersionService? = null
}

/** 账户管理：列表 / 新增离线 / 选择 / 删除 / 微软登录 */
interface VerseAccountService {
    fun list(): List<VerseAccountUi>
    fun createOffline(username: String, onResult: (Boolean, String?) -> Unit)
    fun select(username: String, onResult: (Boolean, String?) -> Unit)
    fun delete(username: String)
    fun loginMicrosoft(onResult: (Boolean, String?) -> Unit)
}

object VerseAccountProvider {
    var service: VerseAccountService? = null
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

/** 联机页平台能力：网络信息 + 多人联机开关 + 日志导出 */
interface VerseLanService {
    fun localIps(): List<String>
    fun isMultiplayerEnabled(): Boolean
    fun setMultiplayerEnabled(enabled: Boolean)
    /** 导出/分享联机日志；不支持的平台为空操作 */
    fun shareLog() = Unit
}

object VerseLanProvider {
    var service: VerseLanService? = null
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
