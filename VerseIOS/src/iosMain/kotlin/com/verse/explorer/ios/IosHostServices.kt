package com.verse.explorer.ios

import com.verse.explorer.app.ui.host.VerseAccountService
import com.verse.explorer.app.ui.host.VerseAccountUi
import com.verse.explorer.app.ui.host.VerseEngineSettings
import com.verse.explorer.app.ui.host.VerseEngineSettingsService
import com.verse.explorer.app.ui.host.VerseLanService
import com.verse.explorer.app.ui.host.VerseTransferService
import platform.Foundation.NSArray
import platform.Foundation.NSDictionary
import platform.Foundation.NSMutableDictionary
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSUserDefaults

/**
 * iOS 宿主服务：通过通知与 App 内的 ObjC 桥（VerseHostBridge / VerseTransferBridge）通信，
 * 共享 UI 只依赖 [com.verse.explorer.app.ui.host] 下的接口，不需要 cinterop。
 *
 * 同步请求/响应：Kotlin 侧创建一个 NSMutableDictionary 作为响应容器，放进通知的 userInfo；
 * 原生层在通知回调里直接写入该容器（通知在主线程同步派发），返回后即可读取。
 */
private const val HOST_REQUEST = "VerseHostRequest"
private const val HOST_EVENT = "VerseHostEvent"

private fun hostRequest(action: String, vararg params: Pair<String, Any?>): NSMutableDictionary {
    val response = NSMutableDictionary()
    val userInfo = mutableMapOf<Any?, Any?>("action" to action, "response" to response)
    params.forEach { (key, value) ->
        if (value != null) {
            userInfo[key] = value
        }
    }
    NSNotificationCenter.defaultCenter.postNotificationName(HOST_REQUEST, null, userInfo)
    return response
}

private fun NSDictionary.intValue(key: String, fallback: Int): Int =
    (objectForKey(key) as? NSNumber)?.intValue ?: fallback

private fun NSDictionary.boolValue(key: String, fallback: Boolean): Boolean =
    (objectForKey(key) as? NSNumber)?.boolValue ?: fallback

private fun NSDictionary.stringValue(key: String): String? = objectForKey(key) as? String

private fun NSArray.toAnyList(): List<Any?> =
    (0 until count.toInt()).map { objectAtIndex(it.toULong()) }

private fun NSDictionary.option(): Pair<String, String>? {
    val id = stringValue("id") ?: return null
    return id to (stringValue("label") ?: id)
}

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
        val array = hostRequest("accounts.list").objectForKey("result") as? NSArray
            ?: return emptyList()
        return array.toAnyList().mapNotNull { entry ->
            val map = entry as? NSDictionary ?: return@mapNotNull null
            val id = map.stringValue("id") ?: return@mapNotNull null
            VerseAccountUi(
                id = id,
                username = map.stringValue("username") ?: return@mapNotNull null,
                type = map.stringValue("type") ?: "offline",
                detail = map.stringValue("detail") ?: "",
                selected = map.boolValue("selected", false)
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
        val result = hostRequest("settings.load").objectForKey("result") as? NSDictionary
            ?: return defaultSettings()
        return VerseEngineSettings(
            memoryMb = result.intValue("memoryMb", 1024),
            resolutionPercent = result.intValue("resolutionPercent", 100).coerceIn(25, 150),
            renderer = result.stringValue("renderer")?.ifBlank { "auto" } ?: "auto",
            maxFramerate = result.boolValue("maxFramerate", true),
            performanceHud = result.boolValue("performanceHud", false),
            debugLogging = result.boolValue("debugLogging", false),
            gestureMouse = result.boolValue("gestureMouse", true),
            gyroscope = result.boolValue("gyroscope", false)
        )
    }

    override fun save(settings: VerseEngineSettings) {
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

    override fun rendererOptions(): List<Pair<String, String>> {
        val array = hostRequest("settings.renderers").objectForKey("result") as? NSArray
            ?: return emptyList()
        return array.toAnyList().mapNotNull { (it as? NSDictionary)?.option() }
    }

    override fun javaRuntimes(): List<Pair<String, String>> {
        val array = hostRequest("settings.java").objectForKey("result") as? NSArray
            ?: return emptyList()
        return array.toAnyList().mapNotNull { (it as? NSDictionary)?.option() }
    }

    override fun memoryRangeMb(): IntRange = 512..4096

    override fun openCustomControls() {
        hostRequest("ui.customControls")
    }
}

internal class IosLanService : VerseLanService {
    override fun localIps(): List<String> {
        val array = hostRequest("lan.info").objectForKey("result") as? NSArray ?: return emptyList()
        return array.toAnyList().mapNotNull { it as? String }
    }

    override fun isMultiplayerEnabled(): Boolean {
        val response = hostRequest("lan.info")
        return (response.objectForKey("multiplayer") as? NSNumber)?.boolValue ?: false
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
        saveDir ?: NSUserDefaults.standardUserDefaults.stringForKey("verse.transferSaveLabel")

    override fun receive(code: String, onProgress: (Float) -> Unit, onResult: (Boolean, String) -> Unit) {
        val dir = saveDir ?: NSUserDefaults.standardUserDefaults.stringForKey("verse.transferSaveDir")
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

/** 启动时注入所有宿主服务，供共享页面使用 */
internal fun installIosHostServices() {
    com.verse.explorer.app.ui.host.VerseAccountProvider.service = IosAccountService()
    com.verse.explorer.app.ui.host.VerseEngineSettingsProvider.service = IosEngineSettingsService()
    com.verse.explorer.app.ui.host.VerseLanProvider.service = IosLanService()
    com.verse.explorer.app.ui.host.VerseTransferProvider.service = IosTransferService()
}
