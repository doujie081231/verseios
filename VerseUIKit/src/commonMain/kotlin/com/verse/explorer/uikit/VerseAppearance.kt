package com.verse.explorer.uikit

/**
 * 外观设置的平台无关视图。
 *
 * 主题层（`:VerseUIKit` 的 `commonMain`）只读取本接口，不直接依赖任何平台的
 * 设置存储实现；Android 端在 `Application.onCreate` 注入按 `VersePersonalization`
 * 读取的实现，iOS 端在应用壳启动时注入自己的实现。
 */
interface VerseAppearance {
    /** 明暗三态：ENABLE / DISABLE / FOLLOW_SYSTEM */
    val darkMode: String

    /** 颜色主题选择：ColorThemeType 枚举名 */
    val colorTheme: String

    /** 自定义取色的种子颜色（ARGB） */
    val themeCustomColor: Int

    /** 自定义取色的配色风格（PaletteStyle 名称） */
    val paletteStyle: String

    /** 背景不透明度（0-100） */
    val backgroundOpacity: Int

    /** 背景内容是否有效（决定容器色是否跟随背景做半透明） */
    val backgroundValid: Boolean

    /** 背景模糊半径（0 表示不模糊） */
    val backgroundBlur: Int

    /** 背景模糊类型：background（整层模糊）/ foreground（容器毛玻璃） */
    val backgroundBlurType: String

    /** 下载进度条动画风格（linear/rose/...） */
    val progressStyle: String

    /** 切换下载进度条风格并持久化 */
    fun applyProgressStyle(style: String)

    /** 页面切换动效风格（material/...） */
    val pageAnimStyle: String

    /** 页面切换动效速度倍率 */
    val pageAnimSpeed: Float

    /** 侧边栏是否使用液态玻璃材质 */
    val sidebarGlass: Boolean

    /** 侧边栏是否显示文字标签 */
    val sidebarLabels: Boolean

    /** 启动加载动画风格 */
    val loaderStyle: String
}

/**
 * 外观设置提供者：由平台侧在启动时注入实现。
 *
 * 未注入时使用与 Android 端一致的默认值，保证组件在任何时机读取都不会崩溃。
 */
object VerseAppearanceProvider {
    var current: VerseAppearance = DefaultVerseAppearance
}

private object DefaultVerseAppearance : VerseAppearance {
    override val darkMode: String = "FOLLOW_SYSTEM"
    override val colorTheme: String = "LIGHT"
    override val themeCustomColor: Int = 0xFF0000FF.toInt()
    override val paletteStyle: String = "TonalSpot"
    override val backgroundOpacity: Int = 95
    override val backgroundValid: Boolean = false
    override val backgroundBlur: Int = 0
    override val backgroundBlurType: String = "background"
    override val progressStyle: String = "linear"
    override fun applyProgressStyle(style: String) = Unit
    override val pageAnimStyle: String = "material"
    override val pageAnimSpeed: Float = 1f
    override val sidebarGlass: Boolean = false
    override val sidebarLabels: Boolean = true
    override val loaderStyle: String = "rose"
}
