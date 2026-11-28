package com.verse.explorer.app.ui

import androidx.compose.ui.graphics.ImageBitmap

/**
 * 平台资源读取：Android 从 assets 读取，iOS 从 bundle 读取。
 * 由平台壳在启动时注入实现，共享层只依赖这个读写入口。
 */
object VerseAssetProvider {
    var loader: ((String) -> ByteArray?)? = null
}

fun loadVerseAsset(path: String): ByteArray? = VerseAssetProvider.loader?.invoke(path)

/**
 * 字节流解码为位图（各平台用各自的解码器）。
 */
expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?
