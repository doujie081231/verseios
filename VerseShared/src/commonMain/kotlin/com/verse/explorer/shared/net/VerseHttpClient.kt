package com.verse.explorer.shared.net

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** 共享 JSON 配置：忽略未知字段，容忍镜像返回的非严格 JSON */
internal val verseJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/** 共享 HTTP 客户端：Android 走 OkHttp，iOS 走 Darwin，统一超时与 JSON 协商 */
internal val verseHttpClient = HttpClient {
    expectSuccess = true
    install(ContentNegotiation) {
        json(verseJson)
    }
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        requestTimeoutMillis = 20_000
        socketTimeoutMillis = 20_000
    }
}
