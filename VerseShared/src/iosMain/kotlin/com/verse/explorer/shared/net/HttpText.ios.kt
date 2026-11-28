@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.verse.explorer.shared.net

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSURL

actual suspend fun httpGetText(url: String): String = withContext(Dispatchers.Default) {
    val nsUrl = NSURL.URLWithString(url)
        ?: throw IllegalArgumentException("无效 URL: $url")
    // 同步读取返回 nil 表示网络失败或非 2xx 响应
    val data = NSData.dataWithContentsOfURL(nsUrl) as? NSData
        ?: throw IllegalStateException("无法获取 $url")
    val text = data.toByteArrayCompat().decodeToString()
    if (text.isBlank()) throw IllegalStateException("空响应")
    text
}

private fun NSData.toByteArrayCompat(): ByteArray {
    val size = length.toInt()
    if (size <= 0) return ByteArray(0)
    val pointer = bytes ?: return ByteArray(0)
    return pointer.reinterpret<ByteVar>().readBytes(size)
}
