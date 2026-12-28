package io.github.davidx3d.clawdusage.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.davidx3d.clawdusage.R
import io.github.davidx3d.clawdusage.data.DotUsageApi
import io.github.davidx3d.clawdusage.data.Lang
import io.github.davidx3d.clawdusage.data.Prefs

/** Configuration for a private, read-only usage relay; no OpenAI password or token. */
class LoginActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Lang.ctx(base))
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        val prefs = Prefs(this)
        setContent {
            ClawdTheme(false) {
                var url by remember { mutableStateOf(prefs.relayUrl) }
                var key by remember { mutableStateOf(prefs.relayKey) }
                var failed by remember { mutableStateOf(false) }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.relay_setup), style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.relay_warning))
                        OutlinedTextField(url, { url = it.trim() }, label = { Text(stringResource(R.string.relay_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(key, { key = it.trim() }, label = { Text(stringResource(R.string.relay_key)) }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                        Button(enabled = DotUsageApi.validUrl(url) && key.length >= 32, onClick = {
                            try {
                                prefs.signOut(); prefs.relayUrl = url; prefs.relayKey = key; prefs.authMode = "relay"
                                setResult(RESULT_OK); finish()
                            } catch (_: Exception) { prefs.signOut(); failed = true }
                        }) { Text(stringResource(R.string.save)) }
                        if (failed) Text(stringResource(R.string.err_net), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { finish() }) { Text(stringResource(R.string.cancel)) }
                    }
                }
            }
        }
    }
}
