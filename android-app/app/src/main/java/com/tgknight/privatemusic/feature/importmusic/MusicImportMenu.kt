package com.tgknight.privatemusic.feature.importmusic

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.tgknight.privatemusic.PrivateMusicApplication
import com.tgknight.privatemusic.R
import com.tgknight.privatemusic.core.designsystem.components.*
import com.tgknight.privatemusic.data.local.*
import com.tgknight.privatemusic.domain.library.*
import com.tgknight.privatemusic.feature.discovery.CollectionDialog
import com.tgknight.privatemusic.feature.discovery.MenuAction
import com.tgknight.privatemusic.feature.library.confirmRestore

internal val LocalImport = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun ImportLink() {
    val open = LocalImport.current ?: return
    MenuAction(stringResource(R.string.import_music), MusicGlyph.Device, MaterialTheme.colorScheme.primary, onClick = open)
}

@Composable
internal fun importMenu(app: PrivateMusicApplication, storage: DocumentState<CatalogSnapshot>): () -> Unit {
    val context = LocalContext.current
    val coordinator = app.imports
    var visible by rememberSaveable { mutableStateOf(false) }
    var folder by rememberSaveable { mutableStateOf(false) }
    var replacing by rememberSaveable { mutableStateOf(false) }
    var replacement by remember { mutableStateOf<CatalogEntry?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) coordinator.scan(listOf(deviceSource)) else coordinator.denied()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val selected = buildList {
                data.data?.let { add(it) }
                data.clipData?.let { clip ->
                    for (i in 0 until minOf(clip.itemCount, 513)) clip.getItemAt(i).uri?.let { add(it) }
                }
            }.distinct()
            val valid = selected.isNotEmpty() && (!replacing || (replacement != null && selected.size == 1)) &&
                (data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
            if (valid) {
                val kind = if (folder) SourceKind.TREE else SourceKind.FILE
                coordinator.scan(selected.map { MusicSource(kind, it.toString()) }, replacement, picked = true)
            } else coordinator.denied()
        }
        replacement = null
        replacing = false
    }
    fun pick(tree: Boolean, entry: CatalogEntry? = null) {
        folder = tree
        replacement = entry
        replacing = entry != null
        try {
            picker.launch(audioPicker(tree, entry == null))
        } catch (_: android.content.ActivityNotFoundException) {
            coordinator.denied()
        }
    }
    fun scan() {
        if (app.canScan()) coordinator.scan(listOf(deviceSource))
        else ask.launch(audioPermission())
    }
    val status by coordinator.state.collectAsState()
    val completed = status.message == R.string.import_finished || status.message == R.string.import_partial ||
        status.message == R.string.import_empty
    val summary = if (completed) stringResource(
        R.string.import_summary, status.imported, status.existing, status.failed
    ) else ""
    val message = when (status.message) {
        0 -> ""
        R.string.import_reading -> stringResource(status.message, status.examined)
        else -> stringResource(status.message)
    }
    var awaitingResult by rememberSaveable { mutableStateOf(false) }
    fun close() {
        awaitingResult = status.busy
        visible = false
    }
    LaunchedEffect(status, visible) {
        if (awaitingResult && !status.busy) {
            awaitingResult = false
            if (!visible && message.isNotEmpty()) {
                android.widget.Toast.makeText(context, if (completed) "$message\n$summary" else message,
                    android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    if (visible) {
        val catalog = storage.visible?.entries?.singleOrNull() ?: CatalogSnapshot()
        val missing = remember(catalog) { catalog.entries.filter { it.accessible.isEmpty() } }
        var disconnect by remember { mutableStateOf<MusicSource?>(null) }
        var relink by remember { mutableStateOf<CatalogEntry?>(null) }
        var remove by remember { mutableStateOf<CatalogEntry?>(null) }
        fun reset() { disconnect = null; relink = null; remove = null }
        CollectionDialog(::close) {
            Text(stringResource(R.string.import_title), style = MaterialTheme.typography.headlineSmall)
            val total = catalog.entries.size
            Text(pluralStringResource(R.plurals.import_count, total, total, missing.size))
            Spacer(Modifier.height(10.dp))
            if (storage == DocumentState.Loading) Text(stringResource(R.string.import_loading))
            if (storage is DocumentState.Blocked) {
                Text(stringResource(R.string.import_blocked))
                val restore = storage.problem.confirmRestore
                TextButton({ coordinator.refresh(retry = true, confirm = restore) }) {
                    Text(stringResource(if (restore) R.string.storage_restore else R.string.storage_retry))
                }
            }
            if (completed) {
                Surface(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(message, style = MaterialTheme.typography.titleSmall)
                        Text(summary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (message.isNotEmpty()) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
            if (status.busy) {
                if (status.message != R.string.import_saving) {
                    TextButton({ coordinator.cancel() }) { Text(stringResource(R.string.import_cancel)) }
                }
            } else if (storage is DocumentState.Ready) {
                if (disconnect != null || relink != null || remove != null) {
                    Text(when {
                        relink != null -> stringResource(R.string.import_relink_title, relink!!.track.title)
                        remove != null -> stringResource(R.string.import_remove_detail)
                        else -> stringResource(R.string.import_disconnect_detail)
                    })
                    TextButton({
                        disconnect?.let(coordinator::disconnect)
                        relink?.let { pick(false, it) }
                        remove?.let { coordinator.remove(it.track.id) }
                        reset()
                    }) { Text(stringResource(R.string.import_continue)) }
                    TextButton({ reset() }) { Text(stringResource(R.string.import_cancel)) }
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        item {
                            Text(stringResource(R.string.import_explain), style = MaterialTheme.typography.bodySmall)
                            MenuAction(stringResource(R.string.import_scan), MusicGlyph.Device, onClick = ::scan)
                            MenuAction(stringResource(R.string.import_files), MusicGlyph.Add, onClick = { pick(false) })
                            MenuAction(stringResource(R.string.import_tree), MusicGlyph.Library, onClick = { pick(true) })
                            if (!app.canScan()) {
                                TextButton({
                                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        ("package:" + app.packageName).toUri()))
                                }) { Text(stringResource(R.string.import_settings)) }
                            }
                            if (catalog.sources.isNotEmpty()) {
                                Text(stringResource(R.string.import_sources), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        items(catalog.sources.size) { index ->
                            val source = catalog.sources[index]
                            val title = when (source.kind) {
                                SourceKind.DEVICE -> stringResource(R.string.import_scan)
                                SourceKind.FILE -> stringResource(R.string.import_source_file, index + 1)
                                SourceKind.TREE -> stringResource(R.string.import_source_folder, index + 1)
                            }
                            Text(title, Modifier.padding(top = 8.dp))
                            val example = remember(source, catalog) {
                                catalog.entries.firstOrNull { row -> row.locations.any { it.source == source } }
                            }
                            example?.let { Text(it.track.title, style = MaterialTheme.typography.bodySmall) }
                            TextButton({
                                if (source.kind == SourceKind.DEVICE) scan() else coordinator.scan(listOf(source))
                            }) { Text(stringResource(R.string.import_rescan)) }
                            TextButton({ disconnect = source }) { Text(stringResource(R.string.import_disconnect)) }
                        }
                        if (missing.isNotEmpty()) {
                            item { Text(stringResource(R.string.import_unavailable), style = MaterialTheme.typography.titleMedium) }
                            items(missing, key = { it.track.id }) { row ->
                                Text(row.track.title)
                                Text(stringResource(row.track.availabilityLabel()), style = MaterialTheme.typography.bodySmall)
                                TextButton({ relink = row }) { Text(stringResource(R.string.import_relink)) }
                            }
                        }
                        if (catalog.entries.isNotEmpty()) {
                            item { Text(stringResource(R.string.songs), style = MaterialTheme.typography.titleMedium) }
                            items(catalog.entries.size) { i ->
                                val row = catalog.entries[i]
                                if (row.accessible.isNotEmpty()) {
                                    Text(row.track.title)
                                    TextButton({ remove = row }) { Text(stringResource(R.string.import_remove)) }
                                }
                            }
                        }
                    }
                }
            }
            TextButton(::close) { Text(stringResource(R.string.import_close)) }
        }
    }
    return remember { { visible = true } }
}
