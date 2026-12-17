package com.purge.mobile

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Purge's trash: what was deleted in the last [Trash.KEEP_DAYS] days, to restore or delete for good. */
@Composable
fun TrashScreen(state: CleanerState, scroll: LazyListState, back: () -> Unit, history: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<List<Trash.Entry>?>(null) }
    val all = state.trashed
    Column(Modifier.fillMaxSize()) {
        TopBar("Thùng rác", "${plural(all.size, "mục")} · ${ctx.fmt(all.sumOf { it.size })}", back)
        LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "info") {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Category.TRASH.accent.copy(alpha = 0.08f))) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "Mục bạn xóa nằm đây ${Trash.KEEP_DAYS} ngày rồi tự xóa hẳn. Dung lượng chỉ được giải phóng khi mục rời thùng rác.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = history) {
                                Icon(Icons.Outlined.History, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Lịch sử dọn")
                            }
                            Button(
                                onClick = { confirm = all }, enabled = all.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            ) {
                                Icon(Icons.Outlined.DeleteSweep, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Dọn sạch thùng rác")
                            }
                        }
                    }
                }
            }
            if (all.isEmpty()) item(key = "empty") {
                Text("Thùng rác trống.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(all, key = { it.id + it.original }) { e ->
                TrashRow(
                    e, state.folderLabel(e.original), Modifier.animateItem(),
                    restore = { scope.launch { state.restore(ctx, e) } },
                    delete = { confirm = listOf(e) },
                )
            }
        }
    }

    confirm?.let { entries ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            icon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(if (entries.size == all.size && entries.size > 1) "Dọn sạch thùng rác?" else "Xóa vĩnh viễn ${plural(entries.size, "mục")}?") },
            text = { Text("Sẽ giải phóng ${ctx.fmt(entries.sumOf { it.size })}. Không khôi phục được nữa.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirm = null
                        scope.launch { state.purgeTrash(ctx, entries) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Xóa vĩnh viễn") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Hủy") } },
        )
    }
}

@Composable
private fun TrashRow(e: Trash.Entry, folder: String, modifier: Modifier, restore: () -> Unit, delete: () -> Unit) {
    val ctx = LocalContext.current
    Card(shape = RoundedCornerShape(16.dp), colors = whiteCard(), modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (e.isDir) IconBadge(Icons.Outlined.Folder, Category.EMPTY_FOLDERS.accent, 56)
                else FileThumb(Item(e.file.path, e.size, e.deletedAt, Verdict(Category.LARGE, Safety.CHECK, "")))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(File(e.original).name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("từ $folder", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("đã xóa ${ago(e.deletedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                Text(ctx.fmt(e.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = delete) {
                    Text("Xóa vĩnh viễn", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = restore) {
                    Icon(Icons.Outlined.RestoreFromTrash, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Khôi phục")
                }
            }
        }
    }
}

/** Every finished clean, newest first, with the space freed since the app was installed. */
@Composable
fun HistoryScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val records by produceState<List<History.Record>?>(null) { value = withContext(Dispatchers.IO) { ctx.history().list() } }
    val list = records
    Column(Modifier.fillMaxSize()) {
        TopBar("Lịch sử dọn", list?.let { plural(it.size, "lần") }, back)
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                        Text("Đã giải phóng tổng cộng", style = MaterialTheme.typography.labelLarge)
                        AnimatedBytes(list.orEmpty().filter { it.freed }.sumOf { it.bytes }, MaterialTheme.typography.displaySmall)
                        Text("Mục vào thùng rác được tính khi bị xóa hẳn.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            when {
                list == null -> item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                list.isEmpty() -> item { Text("Chưa dọn lần nào.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                else -> items(list) { r ->
                    Card(shape = RoundedCornerShape(16.dp), colors = whiteCard()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(if (r.freed) Icons.Outlined.DeleteForever else Icons.Outlined.Delete, if (r.freed) Safety.SAFE.color() else Category.TRASH.accent, 40)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.kind, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${plural(r.count, "mục")} · " + DateUtils.formatDateTime(ctx, r.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(ctx.fmt(r.bytes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
