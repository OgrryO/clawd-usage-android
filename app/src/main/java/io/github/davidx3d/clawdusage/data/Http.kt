package io.github.davidx3d.clawdusage.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

class HttpResult(val code: Int, val body: String)

object Http {
    const val UA = "clawd-usage-android"

    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 15000): HttpResult =
        withContext(Dispatchers.IO) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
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

    fun webUserAgent(ctx: Context): String = try { WebSettings.getDefaultUserAgent(ctx) } catch (_: Exception) { UA }

    /**
     * GET a claude.ai API path as the signed-in browser would: with the WebView's cookies
     * and user agent. If Cloudflare answers with a challenge instead of JSON, load the URL
     * in an off-screen WebView, which passes the challenge like a normal browser.
     */
    suspend fun claudeWeb(ctx: Context, path: String): HttpResult {
        val url = "https://claude.ai$path"
        val cookies = CookieManager.getInstance().getCookie("https://claude.ai") ?: ""
        val direct = try {
            get(url, mapOf(
                "Cookie" to cookies,
                "User-Agent" to webUserAgent(ctx),
                "Referer" to "https://claude.ai/",
                "anthropic-client-platform" to "web_claude_ai",
            ))
        } catch (e: Exception) { null }
        if (direct != null && direct.code in 200..299 && looksJson(direct.body)) return direct
        if (direct != null && (direct.code == 401 || (direct.code == 403 && looksJson(direct.body)))) return direct
        val viaWeb = webViewFetch(ctx, url)
        return viaWeb ?: direct ?: HttpResult(0, "")
    }

    fun looksJson(s: String): Boolean = s.trimStart().let { it.startsWith("{") || it.startsWith("[") }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun webViewFetch(ctx: Context, url: String): HttpResult? = withTimeoutOrNull(25000) {
        suspendCancellableCoroutine { cont ->
            Handler(Looper.getMainLooper()).post {
                val wv = WebView(ctx.applicationContext)
                var done = false
                fun finish(r: HttpResult?) {
                    if (done) return
                    done = true
                    wv.stopLoading(); wv.destroy()
                    if (cont.isActive) cont.resume(r)
                }
                cont.invokeOnCancellation { Handler(Looper.getMainLooper()).post { if (!done) { done = true; wv.destroy() } } }
                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, u: String) {
                        view.evaluateJavascript("(document.body && document.body.innerText) || ''") { raw ->
                            val text = try { JSONArray("[$raw]").getString(0) } catch (_: Exception) { "" }
                            // A challenge page finishes first; the JSON comes on the next load.
                            if (looksJson(text)) finish(HttpResult(200, text))
                        }
                    }
                }
                wv.loadUrl(url)
            }
        }
    }
}
