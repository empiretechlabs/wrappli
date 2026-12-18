package net.wzmn.wrappli.manager

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Send a message that every installed Wrappli-made app shows under **its own** icon.
 * Optional ntfy topic: a Telegram bot (or curl) can publish there for all phones.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BroadcastScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf(EmpireBroadcast.ntfyTopic(ctx)) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.bcast_title)) },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text(stringResource(R.string.main_back)) }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.bcast_help), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                label = { Text(stringResource(R.string.bcast_field_title)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = body,
                onValueChange = { body = it.take(2000) },
                label = { Text(stringResource(R.string.bcast_field_body)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
            )
            OutlinedTextField(
                value = url,
                onValueChange = { url = it.take(500) },
                label = { Text(stringResource(R.string.bcast_field_url)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("https://…") },
            )
            Button(
                enabled = !busy && (title.isNotBlank() || body.isNotBlank()),
                onClick = {
                    busy = true
                    scope.launch {
                        val n = withContext(Dispatchers.IO) {
                            EmpireBroadcast.send(ctx, title, body, url.ifBlank { null })
                        }
                        status = ctx.getString(R.string.bcast_sent, n)
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.bcast_send)) }
            Text(stringResource(R.string.bcast_remote_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it.take(120) },
                label = { Text(stringResource(R.string.bcast_ntfy_topic)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("my-secret-topic") },
            )
            TextButton(
                enabled = !busy,
                onClick = {
                    EmpireBroadcast.setNtfyTopic(ctx, topic)
                    status = ctx.getString(R.string.bcast_topic_saved)
                    busy = true
                    scope.launch {
                        val got = withContext(Dispatchers.IO) { BroadcastRemote.pollOnce(ctx) }
                        status = if (got) ctx.getString(R.string.bcast_remote_pulled)
                        else ctx.getString(R.string.bcast_topic_saved)
                        busy = false
                    }
                },
            ) { Text(stringResource(R.string.bcast_save_topic)) }
            if (status.isNotEmpty()) {
                Text(status, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
