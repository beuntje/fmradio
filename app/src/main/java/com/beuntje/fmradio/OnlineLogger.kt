package com.beuntje.fmradio

import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

/** Best-effort JSON POST of all log/info data. Never throws; failures are reported via [onLocalError]. */
object OnlineLogger {
    const val URL_STRING = "https://logger.beuntje.com/fmradio"
    private const val MAX_QUEUE = 500

    val sessionId: String = UUID.randomUUID().toString()
    val deviceId: String = "${Build.MANUFACTURER}-${Build.MODEL}"

    @Volatile
    var onLocalError: ((String) -> Unit)? = null

    private val executor = Executors.newSingleThreadExecutor()
    private val queue = ArrayDeque<JSONObject>()

    fun send(timestamp: String, type: String, message: String, data: Map<String, Any?>? = null) {
        try {
            val payload = JSONObject().apply {
                put("timestamp", timestamp)
                put("type", type)
                put("message", message)
                put("deviceId", deviceId)
                put("sessionId", sessionId)
                if (data != null) put("data", JSONObject(data))
            }
            executor.execute { flush(payload) }
        } catch (e: Throwable) {
            onLocalError?.invoke("OnlineLogger: ${e.javaClass.name}: ${e.message}")
        }
    }

    private fun flush(payload: JSONObject) {
        queue.addLast(payload)
        while (queue.size > MAX_QUEUE) queue.removeFirst()
        while (queue.isNotEmpty()) {
            try {
                post(queue.first())
                queue.removeFirst()
            } catch (e: Throwable) {
                onLocalError?.invoke("Online log mislukt (${queue.size} in wachtrij): ${e.javaClass.name}: ${e.message}")
                return
            }
        }
    }

    private fun post(json: JSONObject) {
        val conn = URL(URL_STRING).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
        } finally {
            conn.disconnect()
        }
    }
}
