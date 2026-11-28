package com.verse.explorer.app.ui

/**
 * 共享 UI 的平台能力注入点：打开外部链接、写入剪贴板、应用版本信息。
 *
 * 两端壳在启动时写入实现，共享页面只调用这里，不直接依赖 Android/iOS API。
 * 未注入时安全降级为无操作，保证 iOS 上不会因为缺实现而崩溃。
 */
object VersePlatformServices {
    /** 打开外部链接：Android 用 Intent，iOS 用 UIApplication.openURL */
    var openUrl: ((String) -> Unit)? = null

    /** 写入系统剪贴板 */
    var copyText: ((String) -> Unit)? = null

    /** 应用版本名（Android BuildConfig / iOS CFBundleShortVersionString） */
    var versionName: String = "1.0.0"

    /** 应用版本号 */
    var versionCode: Int = 1
}

/** 打开外部链接；未注入实现时静默忽略 */
fun openExternalUrl(url: String) {
    VersePlatformServices.openUrl?.invoke(url)
}

/** 复制文本到剪贴板；未注入实现时静默忽略 */
fun copyToClipboard(text: String) {
    VersePlatformServices.copyText?.invoke(text)
}
