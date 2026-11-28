@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.verse.explorer.shared.download

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite

actual fun openDownloadSink(path: String): DownloadSink {
    val file = fopen(path, "wb") ?: throw IllegalStateException("无法写入 $path")
    return object : DownloadSink {
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            if (length <= 0) return
            bytes.usePinned { pinned ->
                val written = fwrite(pinned.addressOf(offset), 1uL, length.toULong(), file)
                if (written.toInt() != length) throw IllegalStateException("写入失败: $path")
            }
        }

        override fun close() {
            fclose(file)
        }
    }
}

actual fun ensureParentDirectories(path: String) {
    val parent = path.substringBeforeLast('/', "")
    if (parent.isNotEmpty()) {
        NSFileManager.defaultManager.createDirectoryAtPath(
            path = parent,
            withIntermediateDirectories = true,
            attributes = null,
            error = null
        )
    }
}

actual fun fileSizeOrZero(path: String): Long {
    val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(path, error = null)
    val size = attributes?.get(NSFileSize) as? NSNumber
    return size?.longLongValue ?: 0L
}
