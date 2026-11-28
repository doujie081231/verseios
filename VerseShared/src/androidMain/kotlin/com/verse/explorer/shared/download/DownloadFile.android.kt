package com.verse.explorer.shared.download

import java.io.File
import java.io.FileOutputStream

actual fun openDownloadSink(path: String): DownloadSink {
    val output = FileOutputStream(path)
    return object : DownloadSink {
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            output.write(bytes, offset, length)
        }

        override fun close() {
            output.close()
        }
    }
}

actual fun ensureParentDirectories(path: String) {
    File(path).parentFile?.mkdirs()
}

actual fun fileSizeOrZero(path: String): Long {
    val file = File(path)
    return if (file.exists()) file.length() else 0L
}
