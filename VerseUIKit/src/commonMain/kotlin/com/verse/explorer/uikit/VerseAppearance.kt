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
}
