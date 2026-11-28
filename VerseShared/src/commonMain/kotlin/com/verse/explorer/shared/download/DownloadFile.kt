package com.verse.explorer.shared.download

/** 流式写入的抽象：Android 用 FileOutputStream，iOS 用 NSFileHandle */
interface DownloadSink {
    fun write(bytes: ByteArray, offset: Int, length: Int)
    fun close()
}

expect fun openDownloadSink(path: String): DownloadSink

expect fun ensureParentDirectories(path: String)

expect fun fileSizeOrZero(path: String): Long

/** 下载根目录：由平台壳注入（iOS 为 Documents，Android 为 filesDir） */
object DownloadLocation {
    var root: String? = null

    fun resolve(vararg segments: String): String {
        val base = root ?: throw IllegalStateException("下载目录未初始化")
        return (listOf(base) + segments).joinToString("/")
    }
}
