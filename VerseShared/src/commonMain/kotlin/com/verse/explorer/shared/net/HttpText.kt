package com.verse.explorer.shared.net

/**
 * 平台 HTTP 文本读取：共享数据层只依赖这个入口，
 * Android 用 HttpURLConnection，iOS 用 NSURLSession。
 */
expect suspend fun httpGetText(url: String): String
