package com.verse.explorer.ios

import com.verse.explorer.app.ui.host.VerseAccountService
import com.verse.explorer.app.ui.host.VerseAccountUi
import com.verse.explorer.app.ui.host.VerseEngineSettings
import com.verse.explorer.app.ui.host.VerseEngineSettingsService
import com.verse.explorer.app.ui.host.VerseFeedbackLog
import com.verse.explorer.app.ui.host.VerseFeedbackProvider
import com.verse.explorer.app.ui.host.VerseFeedbackService
import com.verse.explorer.app.ui.host.VerseInstalledVersionProvider
import com.verse.explorer.app.ui.host.VerseInstalledVersionService
import com.verse.explorer.app.ui.host.VerseInstalledVersionUi
import com.verse.explorer.app.ui.host.VerseLanService
import com.verse.explorer.app.ui.host.VerseSkinProvider
import com.verse.explorer.app.ui.host.VerseSkinService
import com.verse.explorer.app.ui.host.VerseTransferService
import com.verse.explorer.app.ui.host.VerseModpackProvider
import com.verse.explorer.app.ui.host.VerseModpackService
import com.verse.explorer.app.ui.host.VerseModpackState
import com.verse.explorer.app.ui.host.VerseTunnelProvider
import com.verse.explorer.app.ui.host.VerseTunnelService
import com.verse.explorer.app.ui.host.VerseTunnelState
import com.verse.explorer.app.ui.VerseAssetProvider
import com.verse.explorer.app.ui.openExternalUrl
import com.verse.explorer.shared.feedback.FeedbackApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSJSONSerialization
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIDevice
import platform.posix.getenv

/** 当前启动版本在 NSUserDefaults 中的键（与共享层 VerseStorageProvider 的 "verse." 前缀配合） */
internal const val CURRENT_VERSION_KEY = "engine.currentVersion"

/**
 * iOS 宿主服务：通过通知与 App 内的 ObjC 桥（VerseHostBridge / VerseTransferBridge）通信，
 * 共享 UI 只依赖 [com.verse.explorer.app.ui.host] 下的接口，不需要 cinterop。
 *
 * 请求是单向的（Kotlin → ObjC），查询结果由原生层写入 NSUserDefaults，
 * 通知同步派发后立刻读取；避免把 Kotlin 集合/可变字典跨语言传递造成的桥接差异。
 */
private const val HOST_REQUEST = "VerseHostRequest"
private const val HOST_EVENT = "VerseHostEvent"

private val defaults: NSUserDefaults get() = NSUserDefaults.standardUserDefaults

private fun hostRequest(action: String, vararg params: Pair<String, Any?>) {
    val userInfo = mutableMapOf<Any?, Any?>("action" to action)
    params.forEach { (key, value) ->
        if (value != null) {
            userInfo[key] = value
        }
    }
    NSNotificationCenter.defaultCenter.postNotificationName(HOST_REQUEST, null, userInfo)
}

private val rendererOptions = listOf(
    "auto" to "自动（Metal / ANGLE）",
    "libgl4es_114.dylib" to "OpenGL 4.1（gl4es）",
    "libtinygl4angle.dylib" to "Metal（ANGLE）",
    "libmobileglues.dylib" to "MobileGlues",
    "libOSMesa.8.dylib" to "Mesa（软件渲染）"
)

/** 原生层异步事件的统一分发：回调在主线程执行 */
private object HostEvents {
    private val listeners = mutableListOf<(Map<Any?, Any?>) -> Unit>()
    private var installed = false

    fun ensureInstalled() {
        if (installed) return
        installed = true
        NSNotificationCenter.defaultCenter.addObserverForName(
            name = HOST_EVENT,
            `object` = null,
            queue = NSOperationQueue.mainQueue
        ) { notification ->
            @Suppress("UNCHECKED_CAST")
            val info = notification?.userInfo as? Map<Any?, Any?> ?: return@addObserverForName
            listeners.toList().forEach { it(info) }
        }
    }

    fun add(listener: (Map<Any?, Any?>) -> Unit) {
        ensureInstalled()
        listeners += listener
    }

    fun remove(listener: (Map<Any?, Any?>) -> Unit) {
        listeners -= listener
    }

    fun once(action: String, listener: (Map<Any?, Any?>) -> Unit) {
        lateinit var wrapper: (Map<Any?, Any?>) -> Unit
        wrapper = { info ->
            if (info["action"] == action) {
                remove(wrapper)
                listener(info)
            }
        }
        add(wrapper)
    }
}

private fun Map<Any?, Any?>.flag(key: String, fallback: Boolean): Boolean =
    (this[key] as? NSNumber)?.boolValue ?: fallback

private fun Map<Any?, Any?>.text(key: String, fallback: String = ""): String =
    this[key] as? String ?: fallback

private fun Map<Any?, Any?>.progress(): Float =
    (this["progress"] as? NSNumber)?.floatValue ?: -1f

internal class IosAccountService : VerseAccountService {
    override fun list(): List<VerseAccountUi> {
        hostRequest("accounts.list")
        val raw = defaults.stringForKey("verse.accounts.list") ?: return emptyList()
        return raw.split('\n').filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 5) return@mapNotNull null
            VerseAccountUi(
                id = parts[0],
                username = parts[1],
                type = parts[2],
                detail = parts[3],
                selected = parts[4] == "1",
                uuid = parts.getOrNull(5).orEmpty()
            )
        }
    }

    override fun createOffline(username: String, onResult: (Boolean, String?) -> Unit) {
        HostEvents.once("accounts.changed") { info ->
            onResult(info.flag("success", false), info.text("message").ifBlank { null })
        }
        hostRequest("accounts.createOffline", "username" to username)
    }

    override fun select(username: String, onResult: (Boolean, String?) -> Unit) {
        HostEvents.once("accounts.changed") { info ->
            onResult(info.flag("success", false), info.text("message").ifBlank { null })
        }
        hostRequest("accounts.select", "username" to username)
    }

    override fun delete(username: String) {
        hostRequest("accounts.delete", "username" to username)
    }

    override fun loginMicrosoft(onResult: (Boolean, String?) -> Unit) {
        HostEvents.once("accounts.changed") { info ->
            onResult(info.flag("success", false), info.text("message").ifBlank { null })
        }
        hostRequest("accounts.microsoft")
    }
}

internal class IosEngineSettingsService : VerseEngineSettingsService {
    override fun load(): VerseEngineSettings {
        hostRequest("settings.load")
        val memory = defaults.integerForKey("verse.settings.memoryMb").toInt()
        return VerseEngineSettings(
            memoryMb = if (memory > 0) memory else 1024,
            resolutionPercent = defaults.integerForKey("verse.settings.resolutionPercent")
                .toInt().coerceIn(25, 150),
            renderer = defaults.stringForKey("verse.settings.renderer") ?: "auto",
            maxFramerate = defaults.boolForKey("verse.settings.maxFramerate"),
            performanceHud = defaults.boolForKey("verse.settings.performanceHud"),
            debugLogging = defaults.boolForKey("verse.settings.debugLogging"),
            gestureMouse = defaults.boolForKey("verse.settings.gestureMouse"),
            gyroscope = defaults.boolForKey("verse.settings.gyroscope"),
            noJit = defaults.boolForKey("verse.noJit")
        )
    }

    override fun save(settings: VerseEngineSettings) {
        defaults.setBool(settings.noJit, forKey = "verse.noJit")
        hostRequest(
            "settings.save",
            "memoryMb" to settings.memoryMb,
            "resolutionPercent" to settings.resolutionPercent,
            "renderer" to settings.renderer,
            "maxFramerate" to settings.maxFramerate,
            "performanceHud" to settings.performanceHud,
            "debugLogging" to settings.debugLogging,
            "gestureMouse" to settings.gestureMouse,
            "gyroscope" to settings.gyroscope
        )
    }

    override fun rendererOptions(): List<Pair<String, String>> = rendererOptions

    override fun javaRuntimes(): List<Pair<String, String>> {
        hostRequest("settings.java")
        val raw = defaults.stringForKey("verse.java.list") ?: return emptyList()
        return raw.split(',').filter { it.isNotBlank() }.map { "Java $it" to "Java $it" }
    }

    override fun memoryRangeMb(): IntRange = 512..4096

    override fun openCustomControls() {
        hostRequest("ui.customControls")
    }

    override fun versionRenderer(versionId: String): String? =
        defaults.stringForKey("verse.versionRenderer.$versionId")

    override fun setVersionRenderer(versionId: String, renderer: String) {
        val key = "verse.versionRenderer.$versionId"
        if (renderer.isBlank()) {
            defaults.removeObjectForKey(key)
        } else {
            defaults.setObject(renderer, forKey = key)
        }
    }

    override fun controlLayouts(): List<Pair<String, String>> {
        hostRequest("controls.list")
        val raw = defaults.stringForKey("verse.controls.list") ?: return emptyList()
        return raw.split('\n').filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 2) null else parts[0] to parts[1]
        }
    }

    override fun currentControlLayout(): String? {
        hostRequest("controls.list")
        return defaults.stringForKey("verse.controls.current")?.ifBlank { null }
    }

    override fun selectControlLayout(fileName: String) {
        hostRequest("controls.select", "file" to fileName)
    }
}

internal class IosLanService : VerseLanService {
    override fun localIps(): List<String> {
        hostRequest("lan.info")
        val raw = defaults.stringForKey("verse.lan.ips") ?: return emptyList()
        return raw.split('\n').filter { it.isNotBlank() }
    }

    override fun isMultiplayerEnabled(): Boolean {
        hostRequest("lan.info")
        return defaults.boolForKey("verse.multiplayerEnabled")
    }

    override fun setMultiplayerEnabled(enabled: Boolean) {
        hostRequest("lan.multiplayer.set", "enabled" to enabled)
    }

    override fun shareLog() {
        hostRequest("lan.shareLog")
    }
}

internal class IosTransferService : VerseTransferService {
    private var saveDir: String? = null

    override fun pickAndSend(
        onName: (String) -> Unit,
        onCode: (String) -> Unit,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) {
        HostEvents.once("transfer.filePicked") { info ->
            val path = info.text("path")
            val name = info.text("name", "file")
            if (path.isBlank()) {
                onError("无法读取所选文件")
            } else {
                onName(name)
                onStatus("准备中…")
                var lastProgress = 0f
                lateinit var wrapper: (Map<Any?, Any?>) -> Unit
                wrapper = { event ->
                    if (event["action"] == "transfer.send.state") {
                        val status = event.text("status")
                        val progress = event.progress()
                        when {
                            event.flag("done", false) -> {
                                HostEvents.remove(wrapper)
                                onProgress(1f)
                                onDone()
                            }
                            event.text("error").isNotBlank() -> {
                                HostEvents.remove(wrapper)
                                onError(event.text("error"))
                            }
                            else -> {
                                if (event.text("code").isNotBlank()) onCode(event.text("code"))
                                if (status.isNotBlank()) onStatus(status)
                                if (progress >= 0f && progress - lastProgress >= 0.01f) {
                                    lastProgress = progress
                                    onProgress(progress)
                                }
                            }
                        }
                    }
                }
                HostEvents.add(wrapper)
                hostRequest("transfer.send", "path" to path, "name" to name)
            }
        }
        HostEvents.once("transfer.pickCancelled") {
            onError("已取消选择")
        }
        hostRequest("transfer.pickFile")
    }

    override fun pickSaveDirectory(onPicked: (String?) -> Unit) {
        HostEvents.once("transfer.dirPicked") { info ->
            val path = info.text("path")
            saveDir = path.ifBlank { null }
            onPicked(path.ifBlank { null })
        }
        hostRequest("transfer.pickDir")
    }

    override fun saveDirectoryLabel(): String? =
        saveDir ?: defaults.stringForKey("verse.transferSaveLabel")

    override fun receive(code: String, onProgress: (Float) -> Unit, onResult: (Boolean, String) -> Unit) {
        val dir = saveDir ?: defaults.stringForKey("verse.transferSaveDir")
        if (dir.isNullOrBlank()) {
            onResult(false, "请先选择保存位置")
            return
        }
        var lastProgress = 0f
        lateinit var wrapper: (Map<Any?, Any?>) -> Unit
        wrapper = { event ->
            if (event["action"] == "transfer.receive.state") {
                val progress = event.progress()
                if (event.flag("done", false) || event.text("error").isNotBlank()) {
                    HostEvents.remove(wrapper)
                    if (event.flag("done", false)) {
                        onProgress(1f)
                        onResult(true, event.text("message", "接收完成，校验通过"))
                    } else {
                        onResult(false, event.text("error", "接收失败"))
                    }
                } else if (progress >= 0f && progress - lastProgress >= 0.01f) {
                    lastProgress = progress
                    onProgress(progress)
                }
            }
        }
        HostEvents.add(wrapper)
        hostRequest("transfer.receive", "code" to code, "dir" to dir)
    }
}

/**
 * 已安装版本：扫描 Amethyst 实例目录 versions/<id>/<id>.json，
 * 再补上整合包 profile（custom_gamedir），与 Android 端的版本列表语义对齐。
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosInstalledVersionService : VerseInstalledVersionService {
    override fun list(): List<VerseInstalledVersionUi> {
        val gameDir = getenv("GAME_DIR")?.toKString() ?: return emptyList()
        val fm = NSFileManager.defaultManager
        val versionsDir = "$gameDir/versions"
        val current = defaults.stringForKey("verse.$CURRENT_VERSION_KEY") ?: ""
        val result = mutableListOf<VerseInstalledVersionUi>()

        val names = (fm.contentsOfDirectoryAtPath(versionsDir, null) as? List<*>)
            ?.filterIsInstance<String>()
            .orEmpty()
        for (name in names) {
            if (name == "(Default)") continue
            val jsonPath = "$versionsDir/$name/$name.json"
            if (!fm.fileExistsAtPath(jsonPath)) continue
            val json = readJson(jsonPath)
            val jarPath = "$versionsDir/$name/$name.jar"
            val jarExists = fm.fileExistsAtPath(jarPath)
            val jarSize = if (jarExists) {
                (fm.attributesOfItemAtPath(jarPath, null)?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L
            } else {
                0L
            }
            result += VerseInstalledVersionUi(
                id = name,
                displayName = name,
                kind = when (json?.get("type") as? String) {
                    "snapshot" -> "snapshot"
                    "old_alpha", "old_beta" -> "old"
                    else -> "release"
                },
                loader = detectLoader(name),
                baseVersion = json?.get("inheritsFrom") as? String,
                isModpack = false,
                info = if (jarExists) formatSize(jarSize) else "缺少客户端 jar，需重新安装",
                selected = name == current
            )
        }

        // 整合包：profile 的 gameDir 指向 custom_gamedir，按 profile 启动
        runCatching { VerseEngineBridge.modpackProfiles() }.getOrDefault(emptyList()).forEach { name ->
            result += VerseInstalledVersionUi(
                id = "profile:$name",
                displayName = name,
                isModpack = true,
                info = "整合包实例",
                selected = current == "profile:$name"
            )
        }

        return result.sortedWith(compareByDescending<VerseInstalledVersionUi> { it.selected }
            .thenByDescending { it.id })
    }

    override fun select(id: String) {
        defaults.setObject(id, forKey = "verse.$CURRENT_VERSION_KEY")
    }

    override fun launch(id: String) {
        if (id.startsWith("profile:")) {
            VerseEngineBridge.launchProfile(id.removePrefix("profile:"))
        } else {
            VerseEngineBridge.launch(id)
        }
    }

    override fun delete(id: String) {
        if (id.startsWith("profile:")) return
        val gameDir = getenv("GAME_DIR")?.toKString() ?: return
        NSFileManager.defaultManager.removeItemAtPath("$gameDir/versions/$id", null)
        if (defaults.stringForKey("verse.$CURRENT_VERSION_KEY") == id) {
            defaults.removeObjectForKey("verse.$CURRENT_VERSION_KEY")
        }
    }

    private fun detectLoader(id: String): String? {
        val lower = id.lowercase()
        return when {
            lower.contains("fabric") -> "Fabric"
            lower.contains("quilt") -> "Quilt"
            lower.contains("neoforge") -> "NeoForge"
            lower.contains("forge") -> "Forge"
            lower.contains("optifine") -> "OptiFine"
            else -> null
        }
    }

    private fun readJson(path: String): Map<*, *>? {
        val data = NSFileManager.defaultManager.contentsAtPath(path) ?: return null
        return runCatching {
            NSJSONSerialization.JSONObjectWithData(data, 0uL, null) as? Map<*, *>
        }.getOrNull()
    }

    private fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "已安装"
        val tenthsOfMb = bytes * 10 / (1024L * 1024L)
        if (tenthsOfMb <= 0L) return "已安装"
        return "客户端 ${tenthsOfMb / 10}.${tenthsOfMb % 10} MB"
    }
}

/**
 * 读取 App 包内资源（icons/、skins/ 等由 project.yml 以文件夹资源形式打包）。
 * 共享层的 AssetIconCache 依赖这个入口解码版本图标与加载器徽章。
 */
@OptIn(ExperimentalForeignApi::class)
private fun loadBundleAsset(path: String): ByteArray? {
    val full = NSBundle.mainBundle.bundlePath + "/" + path
    val data = NSFileManager.defaultManager.contentsAtPath(full) ?: return null
    val length = data.length.toInt()
    if (length <= 0) return null
    val out = ByteArray(length)
    out.usePinned { pinned ->
        platform.posix.memcpy(pinned.addressOf(0), data.bytes, data.length)
    }
    return out
}

/**
 * 问题反馈：日志采集 / 截图选择（UIDocumentPicker，通过 ObjC 桥）/
 * 验证码、签名与提交由共享层 [FeedbackApi] 完成，保证与 Android 同一协议。
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosFeedbackService : VerseFeedbackService {

    private val fm: NSFileManager get() = NSFileManager.defaultManager
    private var cachedSignKey: String? = null

    private suspend fun fetchSignKeyCached(): String =
        cachedSignKey ?: FeedbackApi.fetchSignKey().also { cachedSignKey = it }

    override fun envRows(): List<Pair<String, String>> {
        val short = (NSBundle.mainBundle.infoDictionary?.get("CFBundleShortVersionString") as? String) ?: "1.0.0"
        val device = UIDevice.currentDevice
        return listOf(
            "启动器版本" to "VerseExplorer $short",
            "操作系统" to "${device.systemName} ${device.systemVersion} · ${device.model}",
            "Java" to "内置运行时（Amethyst）"
        )
    }

    override suspend fun fetchCaptcha(): Pair<String, String> {
        val captcha = FeedbackApi.fetchCaptcha()
        return captcha.id to captcha.svg
    }

    override suspend fun fetchSignKey(): String = FeedbackApi.fetchSignKey()

    override suspend fun collectLogs(category: String): List<VerseFeedbackLog> =
        logFiles(category).map { VerseFeedbackLog(it.name, it.size) }

    override fun pickMedia(onPicked: (List<Pair<String, ByteArray>>) -> Unit) {
        HostEvents.once("feedback.media") { info ->
            val raw = info.text("items")
            val picked = raw.split('\n').filter { it.isNotBlank() }.mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size < 2) return@mapNotNull null
                val path = parts[0]
                val name = parts[1]
                val data = fm.contentsAtPath(path) ?: return@mapNotNull null
                name to data.toByteArray()
            }
            onPicked(picked)
        }
        hostRequest("feedback.pickMedia")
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
        val ts = (platform.posix.time(null) * 1000L).toString()
        val attachments = buildAttachments(logs, media)
        return FeedbackApi.submit(
            captchaId = captchaId,
            captchaInput = captchaInput,
            categoryLabel = categoryLabel,
            title = title,
            description = description,
            contact = contact,
            signKey = fetchSignKeyCached(),
            env = env,
            ts = ts,
            nonce = FeedbackApi.randomNonce(),
            attachments = attachments
        )
    }

    override fun openSite() {
        openExternalUrl("https://verselauncher.cn")
    }

    // ---- 日志 ----

    private data class LogFile(val path: String, val name: String, val size: Long)

    private fun logFiles(category: String): List<LogFile> {
        val home = getenv("AME_HOME")?.toKString() ?: return emptyList()
        val dirs = listOf(
            home,
            "$home/instances/default/logs",
            "$home/instances/default/crash-reports"
        )
        val out = mutableListOf<LogFile>()
        for (dir in dirs) {
            val names = (fm.contentsOfDirectoryAtPath(dir, null) as? List<*>)?.filterIsInstance<String>().orEmpty()
            for (name in names) {
                val path = "$dir/$name"
                val attrs = fm.attributesOfItemAtPath(path, null) ?: continue
                if ((attrs["NSFileType"] as? String) != "NSFileTypeRegular") continue
                val size = (attrs[NSFileSize] as? NSNumber)?.longLongValue ?: 0L
                if (size <= 0L || size > 20L * 1024 * 1024) continue
                val isMain = name.startsWith("latest") || name.startsWith("hs_err") ||
                    name.startsWith("download") || name.startsWith("crash-") ||
                    name.startsWith("debug") || name == "latest.log"
                val keep = isMain || (category == "launch" && name.endsWith(".log"))
                if (keep) out += LogFile(path, name, size)
            }
        }
        // 与 Android 一致：hs_err 优先，其次按名称倒序（latest 在前的文件更新）
        return out.sortedWith(
            compareByDescending<LogFile> { if (it.name.startsWith("hs_err")) 1 else 0 }
                .thenByDescending { it.name }
        ).take(8)
    }

    private fun buildAttachments(
        logs: List<VerseFeedbackLog>,
        media: List<Pair<String, ByteArray>>
    ): List<Pair<String, ByteArray>> {
        var budget = 3 * 1024 * 1024
        val out = mutableListOf<Pair<String, ByteArray>>()
        val byName = (logFiles("launch") + logFiles("download")).associateBy { it.name }
        for (log in logs) {
            if (out.size >= 10 || budget <= 0) break
            val file = byName[log.name] ?: continue
            val limit = minOf(700 * 1024, budget)
            val data = readSliced(file.path, file.name.startsWith("hs_err"), limit) ?: continue
            budget -= data.size
            val uploadName = if (file.name.endsWith(".log")) file.name + ".txt" else file.name
            out += uploadName to data
        }
        for ((name, bytes) in media) {
            if (out.size >= 10 || budget <= 0) break
            val data = if (bytes.size > budget) bytes.copyOfRange(bytes.size - budget, bytes.size) else bytes
            budget -= data.size
            out += name to data
        }
        return out
    }

    private fun readSliced(path: String, head: Boolean, limit: Int): ByteArray? {
        val data = fm.contentsAtPath(path) ?: return null
        val bytes = data.toByteArray()
        if (bytes.size <= limit) return bytes
        return if (head) {
            bytes.copyOfRange(0, limit) + "\n[日志较大，仅保留开头 ${limit / 1024}KB]\n".encodeToByteArray()
        } else {
            "[日志较大，仅保留末尾 ${limit / 1024}KB]\n".encodeToByteArray() +
                bytes.copyOfRange(bytes.size - limit, bytes.size)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun platform.Foundation.NSData.toByteArray(): ByteArray {
    val length = this.length.toInt()
    if (length <= 0) return ByteArray(0)
    val out = ByteArray(length)
    out.usePinned { pinned ->
        platform.posix.memcpy(pinned.addressOf(0), this.bytes, this.length)
    }
    return out
}

/** 启动时注入所有宿主服务，供共享页面使用 */
internal fun installIosHostServices() {
    // 共享层读取内置图片资源（版本图标、加载器徽章、默认皮肤）
    VerseAssetProvider.loader = { path -> loadBundleAsset(path) }
    com.verse.explorer.app.ui.host.VerseAccountProvider.service = IosAccountService()
    VerseInstalledVersionProvider.service = IosInstalledVersionService()
    com.verse.explorer.app.ui.host.VerseEngineSettingsProvider.service = IosEngineSettingsService()
    com.verse.explorer.app.ui.host.VerseLanProvider.service = IosLanService()
    com.verse.explorer.app.ui.host.VerseTransferProvider.service = IosTransferService()
    VerseSkinProvider.service = IosSkinService()
    VerseTunnelProvider.service = IosTunnelService()
    VerseModpackProvider.service = IosModpackService()
    VerseFeedbackProvider.service = IosFeedbackService()
    com.verse.explorer.app.ui.host.VerseHorizonProvider.service = IosHorizonService()
}

/**
 * Rust 版（Horizon）：引擎静态库随包收编，ObjC 桥（VerseHorizonBridge）负责 C 调用。
 *
 * 准备流程（约 700MB）在引擎后台线程跑，状态行格式与 Android 的 nativeStatus 一致：
 * `stage\tfilesDone\tfilesTotal\tbytesDone\tbytesTotal\tstate\terror`。
 */
internal class IosHorizonService : com.verse.explorer.app.ui.host.VerseHorizonService {

    override fun engineVersion(): String {
        hostRequest("horizon.engine")
        return defaults.stringForKey("verse.horizon.engine").orEmpty()
    }

    override fun isInstalled(): Boolean {
        hostRequest("horizon.ready")
        return defaults.boolForKey("verse.horizon.ready")
    }

    override fun install(
        onStage: (String, Float) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) {
        hostRequest("horizon.prepare")
        onStage("正在准备游戏文件（约 700MB）…", -1f)
        poll(onStage, onResult)
    }

    override fun launch() {
        hostRequest("horizon.start")
    }

    private fun poll(
        onStage: (String, Float) -> Unit,
        onResult: (Boolean, String?) -> Unit
    ) {
        hostRequest("horizon.status")
        val raw = defaults.stringForKey("verse.horizon.status").orEmpty()
        val parts = raw.split("\t")
        val stage = parts.getOrNull(0).orEmpty()
        val filesDone = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        val filesTotal = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        val bytesDone = parts.getOrNull(3)?.toLongOrNull() ?: 0L
        val bytesTotal = parts.getOrNull(4)?.toLongOrNull() ?: 0L
        val state = parts.getOrNull(5).orEmpty()
        val error = parts.getOrNull(6).orEmpty()
        val fraction = when {
            bytesTotal > 0 -> (bytesDone.toFloat() / bytesTotal).coerceIn(0f, 1f)
            filesTotal > 0 -> (filesDone.toFloat() / filesTotal).coerceIn(0f, 1f)
            else -> -1f
        }
        when (state) {
            "done" -> onResult(true, null)
            "error" -> onResult(false, error.ifBlank { "准备失败" })
            else -> {
                onStage(stageLabel(stage), fraction)
                dispatchDelay(0.6) { poll(onStage, onResult) }
            }
        }
    }

    private fun stageLabel(stage: String): String = when (stage) {
        "version" -> "检查游戏版本"
        "client" -> "下载客户端 jar"
        "index" -> "下载资源索引"
        "assets" -> "下载资源文件"
        "extract" -> "解包游戏数据"
        "derived" -> "解包派生数据"
        "done" -> "准备完成"
        else -> "正在准备游戏文件…"
    }
}

/** 主队列延时执行：准备流程的轮询用（不阻塞 UI 线程） */
@OptIn(ExperimentalForeignApi::class)
private fun dispatchDelay(seconds: Double, block: () -> Unit) {
    val nanos = (seconds * 1_000_000_000.0).toLong()
    platform.darwin.dispatch_after(
        platform.darwin.dispatch_time(0uL, nanos),
        platform.darwin.dispatch_get_main_queue()
    ) { block() }
}

/** 整合包：状态由 ObjC 安装链路写入 NSUserDefaults，这里只负责读取 */
internal class IosModpackService : VerseModpackService {
    override fun install(title: String, iconUrl: String?, fileUrl: String, fileSize: Long) {
        hostRequest(
            "modpack.install",
            "title" to title,
            "iconUrl" to (iconUrl ?: ""),
            "fileUrl" to fileUrl,
            "fileSize" to fileSize
        )
    }

    override fun dismiss() {
        hostRequest("modpack.dismiss")
    }

    override fun state(): VerseModpackState {
        val raw = defaults.stringForKey("verse.modpack.state") ?: return VerseModpackState()
        val parts = raw.split('\t')
        val phase = parts.getOrNull(0) ?: "idle"
        val progress = parts.getOrNull(1)?.toFloatOrNull() ?: -1f
        return VerseModpackState(
            visible = phase != "idle",
            phase = phase,
            progress = if (progress < 0f) -1f else progress.coerceIn(0f, 1f),
            title = parts.getOrNull(2) ?: "",
            iconUrl = parts.getOrNull(3)?.ifBlank { null },
            status = parts.getOrNull(4) ?: "",
            error = parts.getOrNull(5)?.ifBlank { null },
            profileName = parts.getOrNull(6) ?: ""
        )
    }
}

/** 联机隧道：原生层用 sculk Rust 内核（iroh/QUIC），结果写入 NSUserDefaults 后同步读取 */
internal class IosTunnelService : VerseTunnelService {
    override fun startHost(port: Int) {
        hostRequest("tunnel.host", "port" to port)
    }

    override fun startJoin(uri: String, localPort: Int) {
        hostRequest("tunnel.join", "uri" to uri, "localPort" to localPort)
    }

    override fun stop() {
        hostRequest("tunnel.stop")
    }

    override fun state(): VerseTunnelState {
        hostRequest("tunnel.state")
        val raw = defaults.stringForKey("verse.tunnel.state") ?: return VerseTunnelState()
        val parts = raw.split('\t')
        val logs = (defaults.stringForKey("verse.tunnel.log") ?: "")
            .split('\n')
            .filter { it.isNotBlank() }
            .takeLast(12)
        return VerseTunnelState(
            phase = parts.getOrNull(0) ?: "idle",
            mode = parts.getOrNull(1) ?: "",
            uri = parts.getOrNull(2) ?: "",
            localAddress = parts.getOrNull(3) ?: "",
            error = parts.getOrNull(4) ?: "",
            peers = parts.getOrNull(5)?.toIntOrNull() ?: 0,
            logs = logs
        )
    }
}

internal class IosSkinService : VerseSkinService {
    override fun selectedAccountUuid(): String? {
        hostRequest("skin.info")
        return defaults.stringForKey("verse.skin.uuid")?.ifBlank { null }
    }

    override fun canChangeSkin(): Boolean {
        hostRequest("skin.info")
        return defaults.boolForKey("verse.skin.online")
    }

    override fun pickAndUploadSkin(onResult: (Boolean, String) -> Unit) {
        HostEvents.once("skin.result") { info ->
            onResult(info.flag("success", false), info.text("message"))
        }
        hostRequest("skin.upload")
    }

    override fun openSkinLibrary() {
        openExternalUrl("https://littleskin.cn/")
    }
}
