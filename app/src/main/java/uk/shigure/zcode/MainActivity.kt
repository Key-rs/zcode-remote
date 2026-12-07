package uk.shigure.zcode

import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.shigure.zcode.data.RecentLinksStore
import uk.shigure.zcode.ui.ConnectScreen
import uk.shigure.zcode.ui.WebViewScreen
import uk.shigure.zcode.ui.theme.ZcodeTheme
import uk.shigure.zcode.update.UpdateInfo
import uk.shigure.zcode.update.UpdateManager

private const val EXTRA_REMOTE_URL = "remote_url"

class MainActivity : ComponentActivity() {
    private val recentStore by lazy { RecentLinksStore(this) }
    private val incomingRemoteUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialUrl = RemoteUrl.resolve(intent?.dataString)
            ?: RemoteUrl.resolve(intent?.getStringExtra(EXTRA_REMOTE_URL))
            ?: RemoteUrl.DEFAULT

        setContent {
            ZcodeTheme {
                var remoteUrl by rememberSaveable { mutableStateOf<String?>(initialUrl) }
                var input by rememberSaveable { mutableStateOf(initialUrl) }
                var error by remember { mutableStateOf<String?>(null) }
                var recents by remember { mutableStateOf(recentStore.load()) }
                var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
                var downloading by remember { mutableStateOf(false) }
                var progress by remember { mutableStateOf(0f) }
                var updateError by remember { mutableStateOf<String?>(null) }
                val context = LocalContext.current
                val scope = rememberCoroutineScope()

                LaunchedEffect(Unit) {
                    val info = withContext(Dispatchers.IO) {
                        runCatching { UpdateManager.checkForUpdate() }.getOrNull()
                    }
                    if (info != null) updateInfo = info
                }

                fun connect(value: String) {
                    val resolved = RemoteUrl.resolve(value)
                    if (resolved == null) {
                        error = "只支持 zcode.z.ai 的远程链接，或 zcode://remote 深链"
                        return
                    }
                    input = resolved
                    error = null
                    recentStore.add(resolved)
                    recents = recentStore.load()
                    remoteUrl = resolved
                }

                val incoming by incomingRemoteUrl
                LaunchedEffect(incoming) {
                    if (incoming != null) {
                        connect(incoming!!)
                        incomingRemoteUrl.value = null
                    }
                }

                val scanLauncher = rememberLauncherForActivityResult(
                    contract = ScanContract(),
                ) { result ->
                    result.contents?.let { contents -> connect(contents) }
                }

                if (remoteUrl == null) {
                    ConnectScreen(
                        url = input,
                        onUrlChange = {
                            input = it
                            error = null
                        },
                        onConnect = { connect(input) },
                        onScan = {
                            scanLauncher.launch(
                                ScanOptions()
                                    .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    .setPrompt("扫描 ZCode 远程二维码")
                                    .setBeepEnabled(false)
                                    .setOrientationLocked(false),
                            )
                        },
                        recents = recents,
                        onSelectRecent = { link -> connect(link.url) },
                        onRemoveRecent = { link ->
                            recentStore.remove(link.url)
                            recents = recentStore.load()
                        },
                        error = error,
                    )
                } else {
                    WebViewScreen(
                        url = remoteUrl!!,
                        onExit = { remoteUrl = null },
                    )
                }

                updateInfo?.let { info ->
                    AlertDialog(
                        onDismissRequest = {
                            if (!downloading) updateInfo = null
                        },
                        title = { Text("发现新版本 ${info.versionName}") },
                        text = {
                            Column {
                                if (info.notes.isNotBlank()) {
                                    Text(info.notes)
                                    Spacer(modifier = androidx.compose.ui.Modifier.height(12.dp))
                                }
                                if (downloading) {
                                    LinearProgressIndicator(progress = { progress })
                                    Spacer(modifier = androidx.compose.ui.Modifier.height(8.dp))
                                    Text("${(progress * 100).toInt()}%")
                                }
                                updateError?.let { message ->
                                    Spacer(modifier = androidx.compose.ui.Modifier.height(8.dp))
                                    Text(
                                        text = message,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                enabled = !downloading,
                                onClick = {
                                    scope.launch {
                                        downloading = true
                                        updateError = null
                                        progress = 0f
                                        runCatching {
                                            val file = withContext(Dispatchers.IO) {
                                                UpdateManager.download(context, info) { value ->
                                                    progress = value
                                                }
                                            }
                                            UpdateManager.install(context, file)
                                        }.onFailure { failure ->
                                            updateError = failure.message ?: "更新失败"
                                        }
                                        downloading = false
                                    }
                                },
                            ) {
                                Text(if (downloading) "下载中…" else "下载并安装")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                enabled = !downloading,
                                onClick = { updateInfo = null },
                            ) {
                                Text("稍后")
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        RemoteUrl.resolve(intent?.dataString)?.let { incomingRemoteUrl.value = it }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }
}
