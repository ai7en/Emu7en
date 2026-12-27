package com.ai7en.emu7en.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.R
import com.ai7en.emu7en.data.ScanReport
import com.ai7en.emu7en.data.SkipReason
import com.ai7en.emu7en.design.AlertDialog
import com.ai7en.emu7en.design.TextButton

private const val NAMES_SHOWN = 5
private const val TYPES_SHOWN = 8

/** Что добавилось и что пропущено, с причинами. */
@Composable
fun ScanReportDialog(report: ScanReport, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.scan_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.scan_added, report.added, report.known))
                if (report.consoles.isNotEmpty()) {
                    Text(report.consoles.entries.joinToString(" · ") { "${it.key.label}: ${it.value}" })
                }
                report.skipped.forEach { (reason, names) ->
                    val title = when (reason) {
                        SkipReason.ArchiveWithoutGame -> R.string.scan_empty_archive
                        SkipReason.NotSega -> R.string.scan_not_sega
                        SkipReason.NotCart -> R.string.scan_not_cart
                        SkipReason.TooBig -> R.string.scan_too_big
                        SkipReason.Unreadable -> R.string.scan_unreadable
                    }
                    Text(stringResource(title, names.size), style = MaterialTheme.typography.titleSmall)
                    Text(names.take(NAMES_SHOWN).joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                    if (names.size > NAMES_SHOWN) {
                        Text(stringResource(R.string.scan_more, names.size - NAMES_SHOWN), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (report.other.isNotEmpty()) {
                    Text(stringResource(R.string.scan_other, report.other.values.sum()), style = MaterialTheme.typography.titleSmall)
                    val none = stringResource(R.string.scan_no_extension)
                    val shown = report.other.entries.take(TYPES_SHOWN)
                        .joinToString(" · ") { "${if (it.key.isEmpty()) none else ".${it.key}"}: ${it.value}" }
                    val rest = report.other.size - TYPES_SHOWN
                    Text(if (rest > 0) "$shown · …" else shown, style = MaterialTheme.typography.bodySmall)
                    if ("bin" in report.other) {
                        Text(stringResource(R.string.scan_hint_bin), style = MaterialTheme.typography.bodySmall)
                    }
                    if ("7z" in report.other || "rar" in report.other) {
                        Text(stringResource(R.string.scan_hint_archive), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (report.badFolders > 0) {
                    Text(stringResource(R.string.scan_bad_folders, report.badFolders))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
