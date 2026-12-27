package com.ai7en.emu7en.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ai7en.emu7en.R
import com.ai7en.emu7en.data.Console
import com.ai7en.emu7en.data.Core
import com.ai7en.emu7en.data.CoreError
import com.ai7en.emu7en.data.CoreFiles
import com.ai7en.emu7en.data.CoreStore
import com.ai7en.emu7en.design.FilledTonalButton
import com.ai7en.emu7en.design.TextButton

/** Строки ядер: что установлено, скачать, удалить. */
@Composable
fun CoreRows(store: CoreStore, cores: List<Core>, removable: Boolean) {
    val installed by store.installed.collectAsStateWithLifecycle()
    val progress by store.progress.collectAsStateWithLifecycle()
    val errors by store.errors.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    cores.forEach { core ->
        val systems = Console.entries.filter { core in it.cores }.joinToString { it.label }
        val loading = progress[core]
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(core.label, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (core in installed) {
                            stringResource(R.string.core_installed, systems, "%.1f".format(store.size(core) / 1048576.0))
                        } else if (core.onServer) {
                            systems
                        } else {
                            systems + "\n" + stringResource(R.string.core_only_file)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                val download = stringResource(R.string.core_download_named, core.label)
                val delete = stringResource(R.string.core_delete_named, core.label)
                when {
                    loading != null -> Unit
                    core !in installed && core.onServer -> FilledTonalButton(
                        onClick = { store.download(core) },
                        modifier = Modifier.semantics { contentDescription = download },
                    ) { Text(stringResource(R.string.core_download)) }
                    core in installed && removable -> TextButton(
                        onClick = { store.remove(core) },
                        modifier = Modifier.semantics { contentDescription = delete },
                    ) { Text(stringResource(R.string.core_delete)) }
                }
            }
            if (loading != null) {
                if (loading < 0f) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { loading }, modifier = Modifier.fillMaxWidth())
                }
            }
            errors[core]?.let { failure ->
                Text(
                    stringResource(
                        when (failure.error) {
                            CoreError.Offline -> R.string.core_error_offline
                            CoreError.Network -> R.string.core_error_network
                            CoreError.Storage -> R.string.core_error_storage
                            CoreError.BadFile -> R.string.core_error_file
                        },
                    ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                failure.detail?.let {
                    Text(stringResource(R.string.core_error_detail, it), style = MaterialTheme.typography.bodySmall)
                }
                if (failure.error == CoreError.Network) {
                    val browser = stringResource(R.string.core_browser_named, core.label)
                    TextButton(
                        // Браузера может не быть — тогда кнопка просто ничего не делает.
                        onClick = { runCatching { uriHandler.openUri(CoreFiles.url(core)) } },
                        modifier = Modifier.semantics { contentDescription = browser },
                    ) { Text(stringResource(R.string.core_browser)) }
                }
            }
        }
    }
}
