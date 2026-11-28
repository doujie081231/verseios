package com.verse.explorer.app.ui.home

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.Flow

/**
 * 平台键值存储抽象：共享层的布局持久化只依赖这个入口，
 * Android 注入 SharedPreferences 实现，iOS 注入 NSUserDefaults 实现。
 */
interface VerseKeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

/** 平台壳在启动时注入 [VerseKeyValueStore] 实现 */
object VerseStorageProvider {
    var store: VerseKeyValueStore? = null
}

/** 版本图标的展示类别，用于选择回退图标与底色 */
enum class HomeVersionKind { RELEASE, SNAPSHOT, OLD }

/**
 * 共享 UI 使用的版本信息：只保留卡片渲染需要的字段，
 * 由平台层把各自的数据模型映射过来，避免共享层依赖平台数据模型。
 */
data class HomeVersionUi(
    val id: String,
    /** 卡片上展示的名称（Rust 版等需要特殊显示时由平台层给出） */
    val displayName: String = id,
    val kind: HomeVersionKind = HomeVersionKind.RELEASE,
    val loaderHint: String? = null
)

/** 版本卡片的可用性状态（与平台数据源解耦） */
enum class HomeVersionCardStatus { LOADING, AVAILABLE, DELETED }

/** 单张版本卡片在共享 UI 中的状态 */
data class HomeVersionCardState(
    val cardId: String,
    val versionId: String,
    val status: HomeVersionCardStatus,
    val version: HomeVersionUi? = null
)

/** 一次版本卡片快照；[initialized] 为 false 时网格不得据空列表判定记录已删除 */
data class HomeVersionCardsSnapshot(
    val initialized: Boolean = true,
    val cards: List<HomeVersionCardState> = emptyList()
)

/**
 * 版本卡片数据源：主页网格以它为准补齐/清理版本卡片。
 * iOS 端暂无版本数据时不提供实现，网格只播种固定功能卡片。
 */
interface HomeVersionCardsSource {
    val snapshots: Flow<HomeVersionCardsSnapshot>
    fun removeCard(cardId: String)
}

/**
 * 版本自定义图标（整合包作者图标）的平台加载入口：
 * Android 从游戏目录读取 modpack_icon.png，iOS 无实现时回退到内置资源图标。
 */
object HomeVersionIconLoader {
    var loader: ((versionId: String) -> ImageBitmap?)? = null
}
