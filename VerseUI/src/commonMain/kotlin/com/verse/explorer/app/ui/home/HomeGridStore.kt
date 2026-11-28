package com.verse.explorer.app.ui.home

import com.verse.explorer.cardgrid.state.GridCard
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 单张主页卡片的持久化数据 */
@Serializable
data class HomeCardSnapshot(
    val id: String = "",
    val type: String = "",
    val x: Int = 0,
    val y: Int = 0,
    val width: Int = 0,
    val height: Int = 0
)

/** 主页网格布局的持久化快照，[columns] 为保存时的网格列数 */
@Serializable
data class HomeGridSnapshot(
    val columns: Int = 0,
    val cards: List<HomeCardSnapshot> = emptyList()
)

/**
 * 主页网格布局的持久化：
 * 使用主页网格专用的存储键，与启动器设置存储分离，仅用户卡片参与持久化。
 * 实际读写由平台注入的 [VerseKeyValueStore] 完成（Android SharedPreferences / iOS NSUserDefaults）。
 */
object HomeGridStore {
    // v6：改键名丢弃既有快照。旧快照里的固定功能卡片按「贴顶」行位置持久化，
    // 改为按可视高度垂直居中播种后需重新播种才能生效。
    private const val KEY_LAYOUT = "homeCardLayout_v6"

    private val json = Json { ignoreUnknownKeys = true }

    /** 「重置主页布局」信号：设置页触发，主页收到后清空卡片并按默认布局重新播种 */
    private val _resetEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val resetEvents: SharedFlow<Unit> = _resetEvents

    /** 读取布局快照，无有效数据时返回 null */
    fun load(): HomeGridSnapshot? {
        val raw = VerseStorageProvider.store?.getString(KEY_LAYOUT) ?: return null
        if (raw.isBlank()) return null
        return runCatching {
            json.decodeFromString<HomeGridSnapshot>(raw)
        }.getOrNull()?.takeIf { it.cards.isNotEmpty() }
    }

    /** 清空布局快照 */
    fun clear() {
        VerseStorageProvider.store?.remove(KEY_LAYOUT)
    }

    /** 重置主页布局：清空快照并通知主页重新播种 */
    fun requestReset() {
        clear()
        _resetEvents.tryEmit(Unit)
    }

    /** 保存布局快照 */
    fun save(cards: List<GridCard>, columns: Int) {
        val snapshot = HomeGridSnapshot(
            columns = columns,
            cards = cards.map { card ->
                HomeCardSnapshot(
                    id = card.id,
                    type = card.type.typeId,
                    x = card.layout.x,
                    y = card.layout.y,
                    width = card.layout.width,
                    height = card.layout.height
                )
            }
        )
        VerseStorageProvider.store?.putString(
            KEY_LAYOUT,
            json.encodeToString(HomeGridSnapshot.serializer(), snapshot)
        )
    }
}
