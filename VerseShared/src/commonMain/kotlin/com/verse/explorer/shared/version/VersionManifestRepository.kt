package com.verse.explorer.shared.version

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
        "https://piston-meta.mojang.com/mc/game/version_manifest.json"
    )

    private val jsonFormat = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client = HttpClient {
        expectSuccess = true
        install(ContentNegotiation) {
            json(jsonFormat)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 15_000
            socketTimeoutMillis = 15_000
        }
    }

    private var cachedManifest: VersionManifest? = null
    private var cachedAt: TimeSource.Monotonic.ValueTimeMark? = null

    suspend fun fetch(forceRefresh: Boolean = false): VersionManifest {
        val mark = cachedAt
        val cached = cachedManifest
        if (!forceRefresh && cached != null && mark != null && mark.elapsedNow() < 10.minutes) {
            return cached
        }

        val manifest = coroutineScope {
            val attempts = manifestUrls.map { url ->
                async { runCatching { fetchFrom(url) } }
            }
            var firstSuccess: VersionManifest? = null
            var lastFailure: Throwable? = null
            for (attempt in attempts) {
                val result = attempt.await()
                result.onSuccess { if (firstSuccess == null) firstSuccess = it }
                result.onFailure { lastFailure = it }
                if (firstSuccess != null) break
            }
            firstSuccess ?: throw IllegalStateException(
                lastFailure?.message ?: "无法获取版本清单",
                lastFailure
            )
        }

        cachedManifest = manifest
        cachedAt = TimeSource.Monotonic.markNow()
        return manifest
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
        val dto: ManifestDto = client.get(url) {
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
}
