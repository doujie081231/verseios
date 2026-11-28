package com.verse.explorer.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.verse.explorer.uikit.VerseAppearanceProvider

// ==================== 页面切换动画 ====================
// 默认使用 Material 动效规范：
// 顶层页签之间无强关联 → FadeThrough；详情/深入页面有层级关系 → SharedAxis X。
// 其余样式（滑动 / 淡入淡出 / 缩放 / 上下共享轴 / 无动画）用 Compose 原生动画实现，
// 全部样式都受「动画速度」倍率控制，改设置后下一次导航即生效。

/** 可选的页面切换动画样式（key 与持久化的字符串一致） */
val PageAnimOptions: List<Pair<String, String>> = listOf(
    "material" to "Material 共享轴（默认）",
    "slide" to "左右滑动",
    "fade" to "淡入淡出",
    "scale" to "缩放淡入",
    "sharedAxisY" to "上下共享轴",
    "none" to "无动画"
)

/** 可选的速度倍率（字符串用于持久化与下拉展示） */
val PageAnimSpeedOptions: List<Pair<String, String>> = listOf(
    "0.5" to "0.5x 很慢",
    "0.75" to "0.75x 慢",
    "1" to "1x 标准",
    "1.25" to "1.25x 快",
    "1.5" to "1.5x 很快",
    "2" to "2x 极快"
)

/** 深入型页面路由：与来源页存在层级关系，使用 SharedAxis X 过渡 */
val detailRoutes = setOf(
    "installed_versions",
    "version_settings/{versionId}",
    "installed_mods/{versionId}",
    "version_detail/{versionId}?type={versionType}&url={versionUrl}",
    "mod_detail/{projectId}?source={source}",
    "modpack_detail/{projectId}?source={source}",
    "resourcepack_detail/{projectId}?source={source}",
    "shader_detail/{projectId}?source={source}"
)

/** 页签过渡基础时长：略短于 Material 默认 300ms，缩短两页同帧绘制的窗口 */
private const val TAB_TRANSITION_MILLIS = 260

/** 详情页过渡基础时长：保持 Material 标准值，保留清晰的层级进入感 */
private const val DETAIL_TRANSITION_MILLIS = 300

/** Material FadeThrough 进入时长与延迟（毫秒） */
private const val FADE_THROUGH_ENTER_MILLIS = 210
private const val FADE_THROUGH_ENTER_DELAY = 90

/** Material FadeThrough 退出时长：短促淡出，让新内容尽早接管 */
private const val FADE_THROUGH_EXIT_MILLIS = 90

/** Material SharedAxis 进入延迟（毫秒） */
private const val SHARED_AXIS_ENTER_DELAY = 90

/** 共享轴滑动距离：Material 规范的 30dp，按屏幕密度换算成像素 */
@Composable
fun rememberSlideDistance(): Int {
    val density = LocalDensity.current
    return with(density) { 30.dp.roundToPx() }
}

/** 基础时长除以速度倍率：倍率越大越快，结果限制在 80~1200ms 避免极端值 */
private fun pageMillis(base: Int): Int {
    val speed = VerseAppearanceProvider.current.pageAnimSpeed.takeIf { it > 0f } ?: 1f
    return (base / speed).toInt().coerceIn(80, 1200)
}

/** Material FadeThrough 进入：延迟后淡入并从 92% 放大到 100% */
private fun fadeThroughIn(durationMillis: Int): EnterTransition {
    val spec = tween<Float>(FADE_THROUGH_ENTER_MILLIS, delayMillis = FADE_THROUGH_ENTER_DELAY, easing = FastOutSlowInEasing)
    return fadeIn(spec) + scaleIn(spec, initialScale = 0.92f)
}

/** Material FadeThrough 退出：短促淡出 */
private fun fadeThroughOut(): ExitTransition =
    fadeOut(tween(FADE_THROUGH_EXIT_MILLIS, easing = FastOutSlowInEasing))

/** Material SharedAxis X 进入：沿水平方向按共享轴距离滑入并淡入 */
private fun sharedAxisXIn(forward: Boolean, slideDistance: Int, durationMillis: Int): EnterTransition {
    val slideSpec = tween<IntOffset>(durationMillis, delayMillis = SHARED_AXIS_ENTER_DELAY, easing = FastOutSlowInEasing)
    val fadeSpec = tween<Float>(durationMillis, delayMillis = SHARED_AXIS_ENTER_DELAY, easing = FastOutSlowInEasing)
    return slideInHorizontally(slideSpec) { if (forward) slideDistance else -slideDistance } + fadeIn(fadeSpec)
}

/** Material SharedAxis X 退出：沿相反方向滑出并淡出 */
private fun sharedAxisXOut(forward: Boolean, slideDistance: Int, durationMillis: Int): ExitTransition {
    val slideSpec = tween<IntOffset>(FADE_THROUGH_EXIT_MILLIS, easing = FastOutSlowInEasing)
    val fadeSpec = tween<Float>(FADE_THROUGH_EXIT_MILLIS, easing = FastOutSlowInEasing)
    return slideOutHorizontally(slideSpec) { if (forward) -slideDistance else slideDistance } + fadeOut(fadeSpec)
}

fun navEnterTransition(
    detail: Boolean,
    pop: Boolean,
    slideDistance: Int
): EnterTransition {
    val d = pageMillis(if (detail) DETAIL_TRANSITION_MILLIS else TAB_TRANSITION_MILLIS)
    val spec = tween<Float>(d, easing = FastOutSlowInEasing)
    return when (VerseAppearanceProvider.current.pageAnimStyle) {
        "none" -> EnterTransition.None
        "slide" -> slideInHorizontally(
            animationSpec = tween(d, easing = FastOutSlowInEasing)
        ) { full -> if (pop) -full / 4 else full / 4 } + fadeIn(spec)
        "fade" -> fadeIn(spec)
        "scale" -> fadeIn(spec) + scaleIn(tween(d, easing = FastOutSlowInEasing), initialScale = 0.90f)
        "sharedAxisY" -> slideInVertically(
            animationSpec = tween(d, easing = FastOutSlowInEasing)
        ) { full -> if (pop) -full / 6 else full / 6 } + fadeIn(spec)
        else -> if (detail) {
            sharedAxisXIn(forward = !pop, slideDistance = slideDistance, durationMillis = d)
        } else {
            fadeThroughIn(d)
        }
    }
}

fun navExitTransition(
    detail: Boolean,
    pop: Boolean,
    slideDistance: Int
): ExitTransition {
    val d = pageMillis(if (detail) DETAIL_TRANSITION_MILLIS else TAB_TRANSITION_MILLIS)
    val spec = tween<Float>(d, easing = FastOutSlowInEasing)
    return when (VerseAppearanceProvider.current.pageAnimStyle) {
        "none" -> ExitTransition.None
        "slide" -> slideOutHorizontally(
            animationSpec = tween(d, easing = FastOutSlowInEasing)
        ) { full -> if (pop) full / 4 else -full / 4 } + fadeOut(spec)
        "fade" -> fadeOut(spec)
        "scale" -> fadeOut(spec) + scaleOut(tween(d, easing = FastOutSlowInEasing), targetScale = 0.94f)
        "sharedAxisY" -> slideOutVertically(
            animationSpec = tween(d, easing = FastOutSlowInEasing)
        ) { full -> if (pop) full / 6 else -full / 6 } + fadeOut(spec)
        else -> if (detail) {
            sharedAxisXOut(forward = !pop, slideDistance = slideDistance, durationMillis = d)
        } else {
            fadeThroughOut()
        }
    }
}
