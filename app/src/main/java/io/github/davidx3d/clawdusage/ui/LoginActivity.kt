package io.github.davidx3d.clawdusage.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.davidx3d.clawdusage.R
import io.github.davidx3d.clawdusage.data.ClaudeApi
import io.github.davidx3d.clawdusage.data.Lang
import io.github.davidx3d.clawdusage.data.Prefs
import kotlinx.coroutines.launch

/**
 * Sign in to claude.ai inside the app. The usage numbers then come from the same
 * endpoint claude.ai's own settings page uses, with this session - nothing in between.
 */
class LoginActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Lang.ctx(base))

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        setContent {
            ClawdTheme(prefs.wallpaperColors) {
                val scope = rememberCoroutineScope()
                var checking by remember { mutableStateOf(false) }
                var loading by remember { mutableStateOf(true) }
                fun check() {
                    val cookies = CookieManager.getInstance().getCookie("https://claude.ai") ?: ""
                    if (checking || !cookies.contains("sessionKey=")) return
                    checking = true
                    scope.launch {
                        prefs.authMode = "web"
                        prefs.orgId = ""
                        val r = ClaudeApi.fetch(this@LoginActivity, prefs, withAccount = true)
                        if (r.usage != null) {
                            prefs.snapshot = prefs.snapshot.copy(account = r.account, usageError = null)
                            setResult(RESULT_OK); finish()
                        } else {
                            prefs.authMode = ""
                            checking = false
                        }
                    }
                }
                Scaffold(topBar = {
                    TopAppBar(
                        title = { Text(stringResource(R.string.login_title)) },
                        navigationIcon = { IconButton(onClick = { finish() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } },
                    )
                }) { pad ->
                    Column(Modifier.padding(pad).fillMaxSize()) {
                        Text(
                            stringResource(R.string.login_waiting),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                        if (loading || checking) LinearWavyProgressIndicator(Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                        AndroidView(factory = { c ->
                            WebView(c).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView, url: String) { loading = false; check() }
                                    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) { check() }
                                }
                                loadUrl("https://claude.ai/login")
                            }
                        }, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}
