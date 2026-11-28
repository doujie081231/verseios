package com.verse.explorer.app.ui.home

import android.content.Context
import com.verse.explorer.app.horizon.HorizonLauncher
import com.verse.explorer.core.version.MinecraftVersion
import com.verse.explorer.core.version.VersionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Android 键值存储实现：主页布局沿用原有的 SharedPreferences 文件与键名 */
class SharedPrefsKeyValueStore(context: Context, prefsName: String) : VerseKeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

/** 核心版本模型 -> 共享 UI 版本模型 */
fun MinecraftVersion.toHomeUi(): HomeVersionUi = HomeVersionUi(
    id = id,
    // Rust 版内部 id 是 horizon-rust-26.3，主页显示成「26.3」才和版本页一致
    displayName = if (HorizonLauncher.isHorizonVersion(id)) "26.3" else id,
    kind = when (type) {
        VersionType.SNAPSHOT -> HomeVersionKind.SNAPSHOT
        VersionType.OLD_ALPHA, VersionType.OLD_BETA -> HomeVersionKind.OLD
        else -> HomeVersionKind.RELEASE
    },
    loaderHint = loaderHint
)

/** 主页版本卡片数据源：把 VersionCardManager 的记录映射成共享 UI 状态 */
class AndroidHomeVersionCardsSource(private val context: Context) : HomeVersionCardsSource {

    override val snapshots: Flow<HomeVersionCardsSnapshot> =
        VersionCardManager.cards.map { states ->
            HomeVersionCardsSnapshot(
                initialized = VersionCardManager.isInitialized(),
                cards = states.map { state ->
                    val status = when (state.status) {
                        VersionCardStatus.Loading -> HomeVersionCardStatus.LOADING
                        is VersionCardStatus.Available -> HomeVersionCardStatus.AVAILABLE
                        VersionCardStatus.Deleted -> HomeVersionCardStatus.DELETED
                    }
                    HomeVersionCardState(
                        cardId = state.record.cardId,
                        versionId = state.record.versionId,
                        status = status,
                        version = (state.status as? VersionCardStatus.Available)?.version?.toHomeUi()
                    )
                }
            )
        }

    override fun removeCard(cardId: String) {
        VersionCardManager.removeCard(context, cardId)
    }
}
