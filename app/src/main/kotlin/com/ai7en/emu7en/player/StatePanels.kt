package com.ai7en.emu7en.player

import android.graphics.BitmapFactory
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import com.ai7en.emu7en.design.FilledTonalButton
import androidx.compose.material3.Icon
import com.ai7en.emu7en.design.IconButton
import androidx.compose.material3.MaterialTheme
import com.ai7en.emu7en.design.OutlinedTextField
import com.ai7en.emu7en.design.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ai7en.emu7en.R
import com.ai7en.emu7en.core.NativeBridge
import com.ai7en.emu7en.data.Cheat
import com.ai7en.emu7en.data.CheatStore
import com.ai7en.emu7en.data.Game
import com.ai7en.emu7en.data.PadKey
import java.io.File

private const val SLOTS = 4

@Composable
fun SlotPanel(
    saving: Boolean,
    path: (Int) -> String,
    modifier: Modifier,
    onClose: () -> Unit,
    onPick: (Int) -> Unit,
) {
    Sheet(stringResource(if (saving) R.string.save_state else R.string.load_state), modifier, onClose) {
        (1..SLOTS).forEach { slot ->
            val file = remember(slot) { File(path(slot)) }
            val preview = remember(slot) { BitmapFactory.decodeFile("${file.path}.png")?.asImageBitmap() }
            val exists = remember(slot) { file.exists() }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                    .clickable(enabled = saving || exists) { onPick(slot) }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(width = 96.dp, height = 72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    preview?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                }
                Column {
                    Text(stringResource(R.string.slot, slot), style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (exists) {
                            DateUtils.getRelativeTimeSpanString(file.lastModified()).toString()
                        } else {
                            stringResource(R.string.slot_empty)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
fun CheatPanel(store: CheatStore, game: Game, modifier: Modifier, onClose: () -> Unit) {
    var list by remember { mutableStateOf(store.list(game.id)) }
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    fun update(value: List<Cheat>) {
        list = value
        store.save(game.id, value)
        NativeBridge.setCheats(store.enabled(game.id))
    }

    Sheet(stringResource(R.string.cheats), modifier, onClose) {
        list.forEachIndexed { index, cheat ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(cheat.name)
                    Text(cheat.code, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = cheat.enabled,
                    onCheckedChange = { on -> update(list.mapIndexed { i, c -> if (i == index) c.copy(enabled = on) else c }) },
                )
                IconButton(onClick = { update(list.filterIndexed { i, _ -> i != index }) }) {
                    Icon(Icons.Rounded.Delete, stringResource(R.string.cheat_delete, cheat.name))
                }
            }
        }
        OutlinedTextField(
            name,
            { name = it },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cheat_name)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
        )
        OutlinedTextField(
            code,
            { code = it },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cheat_code)) },
            shape = RoundedCornerShape(16.dp),
        )
        Text(stringResource(R.string.cheat_hint), style = MaterialTheme.typography.bodySmall)
        FilledTonalButton(
            onClick = {
                if (code.isNotBlank()) {
                    update(list + Cheat(name.ifBlank { code }, code.trim()))
                    name = ""
                    code = ""
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.cheat_add)) }
    }
}

private val turboKeys = listOf(PadKey.A, PadKey.B, PadKey.X, PadKey.Y, PadKey.L, PadKey.R)

@Composable
fun TurboPanel(initial: Int, modifier: Modifier, onClose: () -> Unit, onChange: (Int) -> Unit) {
    var mask by remember { mutableStateOf(initial) }
    Sheet(stringResource(R.string.turbo), modifier, onClose) {
        Text(stringResource(R.string.turbo_hint), style = MaterialTheme.typography.bodySmall)
        turboKeys.forEach { key ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(key.label, Modifier.weight(1f))
                Switch(
                    checked = mask and key.mask != 0,
                    onCheckedChange = { on ->
                        mask = if (on) mask or key.mask else mask and key.mask.inv()
                        onChange(mask)
                    },
                )
            }
        }
    }
}
