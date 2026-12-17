package com.purge.mobile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) { content() }
}

@Composable
fun SettingsScreen(state: CleanerState, list: LazyListState, back: () -> Unit, rescan: () -> Unit, openHistory: () -> Unit) {
    val ctx = LocalContext.current
    var excluded by remember { mutableStateOf(Prefs.excluded(ctx)) }
    var reminder by remember { mutableStateOf(Prefs.reminder(ctx)) }
    var choosing by remember { mutableStateOf(false) }

    fun setExcluded(set: Set<String>) {
        excluded = set
        Prefs.setExcluded(ctx, set)
        Rules.excluded = set
        rescan() // the scan results must forget (or regain) those folders
    }

    fun setReminder(on: Boolean) {
        reminder = on
        Prefs.setReminder(ctx, on)
        if (on) Reminder.schedule(ctx) else Reminder.cancel(ctx)
    }

    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) setReminder(true) else Toast.makeText(ctx, "Cần cho phép thông báo để nhắc dọn dẹp", Toast.LENGTH_LONG).show()
    }

    if (choosing) {
        FolderChooser(state, excluded, close = { choosing = false }) { setExcluded(excluded + it); choosing = false }
        return
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Cài đặt", null, back)
        LazyColumn(state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            item {
                Section("Thư mục loại trừ") {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(
                            "Purge không quét và không đụng tới các thư mục này.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                        excluded.sorted().forEach { rel ->
                            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(12.dp))
                                Text(rel, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                IconButton(onClick = { setExcluded(excluded - rel) }) { Icon(Icons.Outlined.Close, contentDescription = "Bỏ loại trừ $rel") }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable { choosing = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Add, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text("Thêm thư mục", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            item {
                Section("Nhắc dọn dẹp") {
                    val toggle = { on: Boolean ->
                        val needAsk = on && Build.VERSION.SDK_INT >= 33 &&
                            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        if (needAsk) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) else setReminder(on)
                    }
                    // The whole row toggles, not only the small switch.
                    Row(
                        Modifier.fillMaxWidth().toggleable(reminder, role = Role.Switch, onValueChange = toggle).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Nhắc tôi dọn dẹp", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Báo khi bộ nhớ trong còn dưới 10% hoặc đã 7 ngày chưa dọn. Tối đa một thông báo mỗi ngày.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = reminder, onCheckedChange = null)
                    }
                }
            }
            item {
                Section("Lịch sử dọn") {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(onClick = openHistory).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.History, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("Xem lịch sử dọn", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Text(
                    "Phiên bản ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
        }
    }
}

/** Browses folders (never the locked ones) and returns the chosen one as a volume-relative path. */
@Composable
private fun FolderChooser(state: CleanerState, taken: Set<String>, close: () -> Unit, pick: (String) -> Unit) {
    var at by remember { mutableStateOf(state.roots.singleOrNull()) } // null = volume list
    val here = at
    val rel = here?.let { state.relOf(it.path) }.orEmpty()
    val dirs = remember(here) {
        if (here == null) state.roots
        else here.listFiles { f -> f.isDirectory && Rules.canEnter(state.relOf(f.path)) }?.sortedBy { it.name.lowercase() }.orEmpty()
    }
    fun up() {
        at = when {
            here == null -> { close(); null }
            here in state.roots -> if (state.roots.size > 1) null else { close(); here }
            else -> here.parentFile
        }
    }
    BackHandler { up() }

    Column(Modifier.fillMaxSize()) {
        TopBar(if (here == null) "Chọn thư mục" else rel.ifEmpty { state.volumes.first { it.dir == here }.name }, rel.ifEmpty { null }, ::up)
        LazyColumn(Modifier.weight(1f)) {
            items(dirs, key = { it.path }) { f ->
                Row(Modifier.fillMaxWidth().clickable { at = f }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(state.volumes.firstOrNull { it.dir == f }?.name ?: f.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (dirs.isEmpty()) item { Text("Không có thư mục con", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        // The volume root itself can't be excluded: that would be the whole phone.
        Button(onClick = { pick(rel) }, enabled = rel.isNotEmpty() && rel !in taken, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Loại trừ thư mục này")
        }
    }
}
