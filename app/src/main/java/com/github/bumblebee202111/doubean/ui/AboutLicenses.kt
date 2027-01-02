package com.github.bumblebee202111.doubean.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.BuildConfig
import com.github.bumblebee202111.doubean.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Local resources only. No browser navigation, device identifiers or account data.
@Composable
internal fun AboutLicenses() {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("关于与开源许可") }
    if (!open) return
    val scroll = rememberScrollState()
    val resources = LocalContext.current.resources
    var license by rememberSaveable { mutableIntStateOf(0) }
    val file = if (license == 0) R.raw.doubean_mit else R.raw.apache_2
    val notice by key(file) {
        produceState<String?>(null, resources) {
            value = withContext(Dispatchers.IO) {
                resources.openRawResource(file).bufferedReader().use { it.readText() }
            }
        }
    }
    val close: () -> Unit = { open = false }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("关于与开源许可") },
        text = {
            val theme = MaterialTheme.colorScheme
            Column(Modifier.fillMaxWidth().motionRate(scroll.isScrollInProgress).verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.app_name) + "  " + BuildConfig.VERSION_NAME,
                    style = MaterialTheme.typography.titleMedium, color = theme.primary)
                Text("供个人浏览图书、电影和电视剧的第三方客户端。作品资料、评分与评论来自豆瓣。")
                HorizontalDivider()
                Text("Doubean · Bumblebee202111\njsoup · Jonathan Hedley\nMIT License")
                Text("AndroidX、Jetpack Compose、Kotlin、Coil 与 OkHttp\nApache License 2.0")
                Segments(listOf("MIT", "Apache 2.0"), license) { license = it }
                if (notice == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else SelectionContainer {
                    Text(notice.orEmpty(), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("关闭") } }
    )
}
