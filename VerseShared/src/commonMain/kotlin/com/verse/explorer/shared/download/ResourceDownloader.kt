package com.verse.explorer.shared.download

import com.verse.explorer.shared.net.verseHttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable

/**
 * 资源文件下载：流式写入磁盘并按块回调进度。
 * 目标路径由调用方给出（通常落在 DownloadLocation 下的 downloads/<项目>/<文件名>）。
 */
object ResourceDownloader {

    private const val USER_AGENT = "VerseExplorerX/1.0 (https://github.com/doujie081231/verseios)"

    suspend fun download(
        url: String,
        targetPath: String,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): Long {
        ensureParentDirectories(targetPath)
        val response = verseHttpClient.get(url) {
            header(HttpHeaders.UserAgent, USER_AGENT)
        }
        val total = response.contentLength() ?: 0L
        val channel = response.bodyAsChannel()
        val sink = openDownloadSink(targetPath)
        val buffer = ByteArray(64 * 1024)
        var downloaded = 0L
        try {
            while (true) {
                val read = channel.readAvailable(buffer, 0, buffer.size)
                if (read == -1) break
                if (read > 0) {
                    sink.write(buffer, 0, read)
                    downloaded += read
                    onProgress(downloaded, total)
                }
            }
        } finally {
            sink.close()
        }
        return downloaded
    }
}
