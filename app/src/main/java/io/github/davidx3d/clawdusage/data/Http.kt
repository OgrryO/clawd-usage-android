package io.github.davidx3d.clawdusage.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class HttpResult(val code: Int, val body: String)

object Http {
    const val UA = "dot-usage-android"

    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 15000): HttpResult =
        withContext(Dispatchers.IO) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = timeoutMs
                c.readTimeout = timeoutMs
                c.setRequestProperty("User-Agent", UA)
                c.setRequestProperty("Accept", "application/json")
                for ((k, v) in headers) c.setRequestProperty(k, v)
                val code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                HttpResult(code, stream?.bufferedReader()?.use { it.readText() } ?: "")
            } finally {
                c.disconnect()
            }
        }

}
