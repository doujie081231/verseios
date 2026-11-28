package com.verse.explorer.shared.version

import com.verse.explorer.shared.net.verseHttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** 版本清单中的单个版本（列表页只需要 id / 类型 / 发布时间 / 详情地址） */
data class RemoteVersion(
    val id: String,
    /** Mojang 清单里的原始类型：release / snapshot / old_alpha / old_beta */
    val type: String,
    val url: String,
    val releaseTime: String
)

/** 版本清单 */
data class VersionManifest(
    val latestRelease: String = "",
    val latestSnapshot: String = "",
    val versions: List<RemoteVersion> = emptyList()
)

/** 版本详情（来自版本 json） */
data class VersionDetailInfo(
    val id: String,
    val type: String,
    val releaseTime: String,
    val mainClass: String,
    val inheritsFrom: String?,
    val javaVersion: String?,
    val librariesCount: Int,
    val clientSize: Long,
    val assetIndexId: String?
)

/** 按页签分类后的版本清单 */
data class CategorizedVersions(
    val release: List<RemoteVersion> = emptyList(),
    val snapshot: List<RemoteVersion> = emptyList(),
    val special: List<RemoteVersion> = emptyList(),
    val old: List<RemoteVersion> = emptyList()
)

/**
 * 版本清单数据源：BMCLAPI 镜像与 Mojang 官方并发拉取，先成功者胜出；
 * 成功结果在内存中缓存 10 分钟，避免来回切页签反复联网。
 */
object VersionManifestRepository {

    private val manifestUrls = listOf(
        "https://bmclapi2.bangbang93.com/mc/game/version_manifest.json",
        "https://piston-meta.mojang.com/mc/game/version_manifest.json",
        // 旧官方域名：部分网络下 piston-meta 不可达时可兜底
        "https://launchermeta.mojang.com/mc/game/version_manifest.json"
    )

    /** 并发下载去重：启动预热与页面首帧可能同时触发，避免重复联网 */
    private val mutex = Mutex()

    private var cachedManifest: VersionManifest? = null
    private var cachedAt: TimeSource.Monotonic.ValueTimeMark? = null

    suspend fun fetch(forceRefresh: Boolean = false): VersionManifest {
        if (!forceRefresh) cachedIfFresh()?.let { return it }

        return mutex.withLock {
            if (!forceRefresh) cachedIfFresh()?.let { return@withLock it }
            val manifest = loadWithRetry()
            cachedManifest = manifest
            cachedAt = TimeSource.Monotonic.markNow()
            manifest
        }
    }

    private fun cachedIfFresh(): VersionManifest? {
        val mark = cachedAt ?: return null
        val cached = cachedManifest ?: return null
        return cached.takeIf { mark.elapsedNow() < 10.minutes }
    }

    /**
     * 首次打开时可能遇到镜像冷启动或瞬时 502：失败后短暂等待再完整重试一轮，
     * 仍失败才把错误交给界面。
     */
    private suspend fun loadWithRetry(): VersionManifest {
        var lastFailure: Throwable? = null
        repeat(2) { attempt ->
            if (attempt > 0) delay(600)
            val result = runCatching { loadFromMirrors() }
            result.getOrNull()?.let { return it }
            lastFailure = result.exceptionOrNull()
        }
        throw IllegalStateException(
            lastFailure?.message ?: "无法获取版本清单",
            lastFailure
        )
    }

    /** 所有镜像并发请求，先成功者即刻返回，慢源取消，避免首屏被阻塞 */
    private suspend fun loadFromMirrors(): VersionManifest = coroutineScope {
        val attempts = manifestUrls.map { url ->
            async { runCatching { fetchFrom(url) } }
        }
        val pending = attempts.toMutableList()
        var success: VersionManifest? = null
        var lastFailure: Throwable? = null
        while (pending.isNotEmpty() && success == null) {
            val selection = select<Pair<Deferred<Result<VersionManifest>>, Result<VersionManifest>>> {
                pending.forEach { deferred ->
                    deferred.onAwait { deferred to it }
                }
            }
            pending.remove(selection.first)
            selection.second.onSuccess { success = it }.onFailure { lastFailure = it }
        }
        pending.forEach { it.cancel() }
        success ?: throw IllegalStateException(
            lastFailure?.message ?: "无法获取版本清单",
            lastFailure
        )
    }

    /** 按页签分类：愚人节版本归入「愚人节版」，旧版本合并 alpha/beta */
    fun categorize(manifest: VersionManifest): CategorizedVersions {
        val release = ArrayList<RemoteVersion>()
        val snapshot = ArrayList<RemoteVersion>()
        val special = ArrayList<RemoteVersion>()
        val old = ArrayList<RemoteVersion>()
        manifest.versions.forEach { version ->
            when {
                version.id in aprilFoolsIds || version.type == "special" -> special += version
                version.type == "release" -> release += version
                version.type == "snapshot" -> snapshot += version
                version.type == "old_alpha" || version.type == "old_beta" -> old += version
            }
        }
        return CategorizedVersions(
            release = release,
            snapshot = snapshot,
            special = special,
            old = old
        )
    }

    private suspend fun fetchFrom(url: String): VersionManifest {
        val dto: ManifestDto = verseHttpClient.get(url) {
            header(HttpHeaders.Accept, "application/json")
            header(HttpHeaders.UserAgent, "VerseExplorerX/1.0")
        }.body()
        return VersionManifest(
            latestRelease = dto.latest?.release.orEmpty(),
            latestSnapshot = dto.latest?.snapshot.orEmpty(),
            versions = dto.versions.orEmpty().mapNotNull { item ->
                val id = item.id
                if (id.isNullOrBlank()) return@mapNotNull null
                RemoteVersion(
                    id = id,
                    type = item.type ?: "release",
                    url = item.url.orEmpty(),
                    releaseTime = item.releaseTime.orEmpty()
                )
            }
        )
    }

    /** 读取单个版本的详情 json */
    suspend fun fetchVersionDetail(url: String): VersionDetailInfo {
        if (url.isBlank()) throw IllegalArgumentException("版本详情地址为空")
        val dto: VersionJsonDto = verseHttpClient.get(url) {
            header(HttpHeaders.Accept, "application/json")
            header(HttpHeaders.UserAgent, "VerseExplorerX/1.0")
        }.body()
        val java = dto.javaVersion
        return VersionDetailInfo(
            id = dto.id.orEmpty(),
            type = dto.type ?: "release",
            releaseTime = dto.releaseTime.orEmpty(),
            mainClass = dto.mainClass.orEmpty(),
            inheritsFrom = dto.inheritsFrom?.takeIf { it.isNotBlank() },
            javaVersion = java?.let { info ->
                val major = info.majorVersion
                if (major != null && major > 0) {
                    info.component?.takeIf { it.isNotBlank() }?.let { "$major ($it)" } ?: "$major"
                } else {
                    info.component
                }
            },
            librariesCount = dto.libraries?.size ?: 0,
            clientSize = dto.downloads?.client?.size ?: 0L,
            assetIndexId = dto.assetIndex?.id?.takeIf { it.isNotBlank() }
        )
    }

    /** 愚人节版本在清单里仍标记为 release/snapshot，需要按 id 单独归类 */
    private val aprilFoolsIds = setOf(
        "26.1.1", "26w14a", "25w14craftmine", "24w14potato",
        "23w13a_or_b", "22w13oneblockatatime", "20w14infinite",
        "3D Shareware v1.34", "15w14a", "1.RV-Pre1"
    )

    @Serializable
    private data class ManifestDto(
        val latest: LatestDto? = null,
        val versions: List<VersionDto>? = null
    )

    @Serializable
    private data class LatestDto(
        val release: String? = null,
        val snapshot: String? = null
    )

    @Serializable
    private data class VersionDto(
        val id: String? = null,
        val type: String? = null,
        val url: String? = null,
        val releaseTime: String? = null
    )

    @Serializable
    private data class VersionJsonDto(
        val id: String? = null,
        val type: String? = null,
        val releaseTime: String? = null,
        val mainClass: String? = null,
        val inheritsFrom: String? = null,
        val javaVersion: JavaVersionDto? = null,
        val libraries: List<kotlinx.serialization.json.JsonElement>? = null,
        val assetIndex: AssetIndexDto? = null,
        val downloads: DownloadsDto? = null
    )

    @Serializable
    private data class JavaVersionDto(
        val component: String? = null,
        val majorVersion: Int? = null
    )

    @Serializable
    private data class AssetIndexDto(
        val id: String? = null
    )

    @Serializable
    private data class DownloadsDto(
        val client: ClientDto? = null
    )

    @Serializable
    private data class ClientDto(
        val size: Long = 0
    )
}
