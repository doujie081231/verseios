@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.verse.explorer.shared.download

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber

actual fun openDownloadSink(path: String): DownloadSink {
    val manager = NSFileManager.defaultManager
    manager.createFileAtPath(path, contents = null, attributes = null)
    val handle = NSFileHandle.fileHandleForWritingAtPath(path)
        ?: throw IllegalStateException("无法写入 $path")
    return object : DownloadSink {
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            if (length <= 0) return
            bytes.usePinned { pinned ->
                val data = NSData.dataWithBytes(pinned.addressOf(offset), length.toULong())
                handle.writeData(data)
            }
        }

        override fun close() {
            handle.closeFile()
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
