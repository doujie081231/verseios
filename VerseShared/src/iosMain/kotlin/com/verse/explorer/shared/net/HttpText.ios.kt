@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.verse.explorer.shared.net

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val session: NSURLSession by lazy {
    val configuration = NSURLSessionConfiguration.defaultSessionConfiguration().apply {
        timeoutIntervalForRequest = 15.0
        timeoutIntervalForResource = 20.0
    }
    NSURLSession.sessionWithConfiguration(configuration)
}

actual suspend fun httpGetText(url: String): String = suspendCancellableCoroutine { continuation ->
    val nsUrl = NSURL.URLWithString(url)
    if (nsUrl == null) {
        continuation.resumeWithException(IllegalArgumentException("无效 URL: $url"))
        return@suspendCancellableCoroutine
    }
    val request = NSMutableURLRequest(uRL = nsUrl).apply {
        timeoutInterval = 15.0
        setValue("application/json", forHTTPHeaderField = "Accept")
        setValue("VerseExplorerX/1.0", forHTTPHeaderField = "User-Agent")
    }
    val task = session.dataTaskWithRequest(request) { data: NSData?, response: NSURLResponse?, error: NSError? ->
        when {
            error != null -> continuation.resumeWithException(
                IllegalStateException("HTTP 请求失败: ${error.localizedDescription}")
            )
            data == null -> continuation.resumeWithException(IllegalStateException("空响应"))
            else -> {
                val status = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
                if (status !in 200..299) {
                    continuation.resumeWithException(IllegalStateException("HTTP $status"))
                } else {
                    continuation.resume(data.toByteArrayCompat().decodeToString())
                }
            }
        }
    }
    continuation.invokeOnCancellation { task.cancel() }
    task.resume()
}

private fun NSData.toByteArrayCompat(): ByteArray {
    val size = length.toInt()
    if (size <= 0) return ByteArray(0)
    val pointer = bytes ?: return ByteArray(0)
    return pointer.reinterpret<ByteVar>().readBytes(size)
}
