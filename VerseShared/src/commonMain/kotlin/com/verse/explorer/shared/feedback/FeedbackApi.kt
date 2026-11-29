package com.verse.explorer.shared.feedback

import com.verse.explorer.shared.net.verseHttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 问题反馈站点 API（verselauncher.cn，与 Android 端同一套协议）：
 * 验证码 / 签名密钥 / multipart 提交 + HMAC-SHA256 防伪签名。
 * 放在共享层供 iOS 复用，签名与表单编码两端完全一致。
 */
object FeedbackApi {

    private const val SITE = "https://verselauncher.cn"
    private const val CLIENT_NAME = "手机端"

    data class Captcha(val id: String, val svg: String)

    suspend fun fetchCaptcha(): Captcha {
        val text = verseHttpClient.get("$SITE/api/feedback/captcha").bodyAsText()
        val obj = Json.parseToJsonElement(text).jsonObject
        val id = obj["id"]?.jsonPrimitive?.content ?: throw IllegalStateException(text)
        val svg = obj["svg"]?.jsonPrimitive?.content ?: throw IllegalStateException(text)
        return Captcha(id, svg)
    }

    suspend fun fetchSignKey(): String {
        val text = verseHttpClient.get("$SITE/api/feedback/signinfo").bodyAsText()
        return Json.parseToJsonElement(text).jsonObject["key"]?.jsonPrimitive?.content
            ?: throw IllegalStateException(text)
    }

    /**
     * 提交反馈；返回 null 表示成功，否则是可展示的错误信息。
     * [ts] 由平台层提供（epoch 毫秒），避免共享层依赖日期库。
     */
    suspend fun submit(
        captchaId: String,
        captchaInput: String,
        categoryLabel: String,
        title: String,
        description: String,
        contact: String,
        signKey: String,
        env: String,
        ts: String,
        nonce: String,
        attachments: List<Pair<String, ByteArray>>
    ): String? {
        val desc = description + if (env.isNotBlank()) "\n\n【环境信息】$env" else ""
        val payload = listOf(
            "verse-feedback-v1", captchaId, nonce, ts, CLIENT_NAME, categoryLabel, title, desc
        ).joinToString("|")
        val sig = hmacSha256Hex(signKey, payload)

        val fields = listOf(
            "client" to CLIENT_NAME,
            "title" to title,
            "description" to desc,
            "category" to categoryLabel,
            "email" to contact,
            "captchaId" to captchaId,
            "captchaAnswer" to captchaInput,
            "nonce" to nonce,
            "ts" to ts,
            "sig" to sig
        )

        return try {
            val response = verseHttpClient.submitFormWithBinaryData(
                url = "$SITE/api/feedback",
                formData = formData {
                    fields.forEach { (key, value) -> append(key, value) }
                    attachments.take(10).forEachIndexed { index, (name, bytes) ->
                        val safeName = name.replace("\"", "").ifBlank { "file$index.txt" }
                        append(
                            key = "file$index",
                            value = bytes,
                            headers = Headers.build {
                                append(HttpHeaders.ContentType, "application/octet-stream")
                                append(
                                    HttpHeaders.ContentDisposition,
                                    "form-data; name=\"file$index\"; filename=\"$safeName\""
                                )
                            }
                        )
                    }
                }
            )
            val body = response.bodyAsText()
            if (response.status.value in 200..299) null else describeError(body)
        } catch (e: ResponseException) {
            runCatching { describeError(e.response.bodyAsText()) }
                .getOrElse { "提交失败（HTTP ${e.response.status.value}），请稍后重试" }
        } catch (e: Exception) {
            "网络连接失败（${e.message ?: e::class.simpleName}），请检查网络后重试"
        }
    }

    private fun describeError(body: String): String = when {
        body.contains("daily limit") -> "今天这个网络已提交过反馈（每天有上限，同一 WiFi / 运营商出口共用额度）"
        body.contains("invalid form") -> "附件过多导致提交失败，请减少日志后重试"
        body.contains("file too large") -> "单个附件超过 20 MB，请清理日志后重试"
        body.contains("too many files") -> "附件数量超过 10 个，请减少后重试"
        body.contains("captcha incorrect") -> "验证码不正确，请刷新验证码后重试"
        body.contains("invalid signature") -> "提交校验失败，请刷新验证码后重试"
        body.contains("replay denied") -> "请勿重复提交，请刷新验证码后重试"
        body.contains("title and description required") -> "标题或描述为空，请补充后重试"
        else -> "提交失败（$body），请稍后重试"
    }

    // ---- HMAC-SHA256（纯 Kotlin，避免依赖平台加密库） ----

    private val K = longArrayOf(
        0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1,
        0x923f82a4, 0xab1c5ed5, 0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3,
        0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174, 0xe49b69c1, 0xefbe4786,
        0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147,
        0x06ca6351, 0x14292967, 0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
        0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85, 0xa2bfe8a1, 0xa81a664b,
        0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a,
        0x5b9cca4f, 0x682e6ff3, 0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208,
        0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
    ).map { it.toInt() }.toIntArray()

    private val H0 = intArrayOf(
        0x6a09e667, -0x4498517b, 0x3c6ef372, -0x5ab00ac6,
        0x510e527f, -0x64fa9774, 0x1f83d9ab, 0x5be0cd19
    )

    private fun sha256(input: ByteArray): ByteArray {
        val h = H0.copyOf()
        val ml = input.size.toLong() * 8
        val padLen = ((56 - (input.size + 1) % 64) + 64) % 64
        val msg = ByteArray(input.size + 1 + padLen + 8)
        input.copyInto(msg)
        msg[input.size] = 0x80.toByte()
        for (i in 0..7) msg[msg.size - 1 - i] = ((ml ushr (8 * i)) and 0xff).toByte()

        val w = IntArray(64)
        var offset = 0
        while (offset < msg.size) {
            for (i in 0..15) {
                val j = offset + i * 4
                w[i] = ((msg[j].toInt() and 0xff) shl 24) or
                    ((msg[j + 1].toInt() and 0xff) shl 16) or
                    ((msg[j + 2].toInt() and 0xff) shl 8) or
                    (msg[j + 3].toInt() and 0xff)
            }
            for (i in 16..63) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
            var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (i in 0..63) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = hh + s1 + ch + K[i] + w[i]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = s0 + maj
                hh = g; g = f; f = e; e = d + t1
                d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d
            h[4] += e; h[5] += f; h[6] += g; h[7] += hh
            offset += 64
        }
        val out = ByteArray(32)
        for (i in 0..7) {
            out[i * 4] = (h[i] ushr 24).toByte()
            out[i * 4 + 1] = (h[i] ushr 16).toByte()
            out[i * 4 + 2] = (h[i] ushr 8).toByte()
            out[i * 4 + 3] = h[i].toByte()
        }
        return out
    }

    private fun Int.rotateRight(bits: Int): Int = (this ushr bits) or (this shl (32 - bits))

    private fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val blockSize = 64
        val k = if (key.size > blockSize) sha256(key) else key
        val ipad = ByteArray(blockSize) { 0x36 }
        val opad = ByteArray(blockSize) { 0x5c }
        for (i in k.indices) {
            ipad[i] = (ipad[i].toInt() xor (k[i].toInt() and 0xff)).toByte()
            opad[i] = (opad[i].toInt() xor (k[i].toInt() and 0xff)).toByte()
        }
        return sha256(opad + sha256(ipad + message))
    }

    fun hmacSha256Hex(key: String, message: String): String {
        val digest = hmacSha256(key.encodeToByteArray(), message.encodeToByteArray())
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xff
            sb.append(HEX[v ushr 4]).append(HEX[v and 0x0f])
        }
        return sb.toString()
    }

    private const val HEX = "0123456789abcdef"

    fun randomNonce(): String {
        val bytes = ByteArray(16)
        for (i in bytes.indices) bytes[i] = (kotlin.random.Random.nextInt(0, 256)).toByte()
        val sb = StringBuilder(32)
        for (b in bytes) {
            val v = b.toInt() and 0xff
            sb.append(HEX[v ushr 4]).append(HEX[v and 0x0f])
        }
        return sb.toString()
    }
}
