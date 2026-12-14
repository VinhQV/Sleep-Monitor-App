package com.example.sleepmonitor.data

import com.example.sleepmonitor.domain.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject

// Doc tung phan tra loi AI tren ket noi HTTP. cancel dong ket noi dang hoat dong.
data class ChatMessage(
    val id: String,
    val role: String,
    val text: String,
    val error: String? = null,
)

data class AssistantStatus(
    val ready: Boolean = false,
    val provider: String = "",
    val message: String = "Đang kiểm tra kết nối AI…",
    val checking: Boolean = true,
)

class AssistantApi(private val connection: Connection) {
    private val active = AtomicReference<HttpURLConnection?>()

    fun cancel() {
        active.getAndSet(null)?.disconnect()
    }

    suspend fun stream(body: JSONObject, onDelta: suspend (String) -> Unit): JSONObject {
        val http = JizyNetwork.open(URL(connection.url.trimEnd('/') + "/api/ai/chat/stream"))
        active.set(http)
        try {
            http.instanceFollowRedirects = false
            http.connectTimeout = 8000
            http.readTimeout = 150000
            http.requestMethod = "POST"
            http.doOutput = true
            http.setRequestProperty("X-API-Key", connection.key)
            http.setRequestProperty("Accept", "application/x-ndjson")
            http.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            http.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = http.responseCode
            if (status !in 200..299) {
                val raw =
                    http.errorStream
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        .orEmpty()
                val error = runCatching { JSONObject(raw).optString("error") }.getOrDefault("")
                throw ApiException(status, error.ifBlank { "Máy chủ chưa phản hồi thành công" })
            }
            return http.inputStream.bufferedReader(Charsets.UTF_8).use {
                readChatStream(it, onDelta)
            }
        } finally {
            active.compareAndSet(http, null)
            http.disconnect()
        }
    }

    fun request(path: String, body: JSONObject? = null): JSONObject {
        val http = JizyNetwork.open(URL(connection.url.trimEnd('/') + "/api/ai/" + path))
        active.set(http)
        try {
            http.instanceFollowRedirects = false
            http.connectTimeout = 8000
            http.readTimeout = if (body == null) 15000 else 150000
            http.setRequestProperty("X-API-Key", connection.key)
            if (body != null) {
                http.requestMethod = "POST"
                http.doOutput = true
                http.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                http.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = http.responseCode
            val raw =
                (if (status in 200..299) http.inputStream else http.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    .orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (status !in 200..299)
                throw ApiException(
                    status,
                    json.optString("error", "Máy chủ chưa phản hồi thành công"),
                )
            return json
        } finally {
            active.compareAndSet(http, null)
            http.disconnect()
        }
    }
}
