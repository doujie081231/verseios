package com.verse.explorer.shared.resource

import com.verse.explorer.shared.net.verseHttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 搜索结果里的单个项目（模组/整合包等共用） */
data class ModSummary(
    val id: String,
    val title: String,
    val description: String,
    val author: String,
    val downloads: Long,
    val iconUrl: String?,
    val loaders: List<String>,
    val gameVersions: List<String>
)

/** 一页搜索结果 */
data class ModSearchResult(
    val totalHits: Int = 0,
    val items: List<ModSummary> = emptyList()
)

/**
 * Modrinth 搜索：公开 API，无需鉴权。
 * 只取列表页需要的字段，搜索条件与 Android 端保持一致（项目类型 + 加载器 + 游戏版本）。
 */
object ModrinthRepository {

    private const val BASE_URL = "https://api.modrinth.com/v2"
    private const val USER_AGENT = "VerseExplorerX/1.0 (https://github.com/doujie081231/verseios)"

    suspend fun search(
        query: String,
        loader: String?,
        gameVersion: String?,
        page: Int,
        projectType: String = "mod",
        resolution: String? = null,
        pageSize: Int = 15
    ): ModSearchResult {
        val facets = buildList {
            add("[\"project_type:$projectType\"]")
            if (!loader.isNullOrBlank()) add("[\"categories:${loader.lowercase()}\"]")
            if (!gameVersion.isNullOrBlank()) add("[\"versions:$gameVersion\"]")
            if (!resolution.isNullOrBlank()) add("[\"categories:$resolution\"]")
        }

        val response: SearchResponse = verseHttpClient.get("$BASE_URL/search") {
            header(HttpHeaders.UserAgent, USER_AGENT)
            header(HttpHeaders.Accept, "application/json")
            parameter("query", query)
            parameter("limit", pageSize)
            parameter("offset", page * pageSize)
            parameter("facets", "[${facets.joinToString(",")}]")
        }.body()

        return ModSearchResult(
            totalHits = response.totalHits,
            items = response.hits.mapNotNull { hit ->
                val id = hit.projectId
                if (id.isNullOrBlank()) return@mapNotNull null
                ModSummary(
                    id = id,
                    title = hit.title.orEmpty(),
                    description = hit.description.orEmpty(),
                    author = hit.author.orEmpty(),
                    downloads = hit.downloads,
                    iconUrl = hit.iconUrl?.takeIf { it.isNotBlank() },
                    loaders = hit.categories.orEmpty(),
                    gameVersions = hit.versions.orEmpty()
                )
            }
        )
    }

    /** 项目图标等二进制资源 */
    suspend fun fetchBytes(url: String): ByteArray? = runCatching {
        verseHttpClient.get(url) {
            header(HttpHeaders.UserAgent, USER_AGENT)
        }.body<ByteArray>()
    }.getOrNull()

    @Serializable
    private data class SearchResponse(
        val hits: List<HitDto> = emptyList(),
        @SerialName("total_hits") val totalHits: Int = 0
    )

    @Serializable
    private data class HitDto(
        @SerialName("project_id") val projectId: String? = null,
        val title: String? = null,
        val description: String? = null,
        val author: String? = null,
        val downloads: Long = 0,
        @SerialName("icon_url") val iconUrl: String? = null,
        val categories: List<String>? = null,
        val versions: List<String>? = null
    )
}
