package com.purge.mobile

import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class Entry(
    val file: File, val label: String, val isDir: Boolean, val size: Long, val modified: Long,
    val locked: Boolean, val hidden: Boolean, val volume: Boolean = false,
)

private val FolderColor = Color(0xFF00897B)

/**
 * Read-only map of every folder with its size, largest first, hidden folders included. Deleting stays in
 * the category screens so it always goes through the safety rules. [path] "" lists the storage volumes.
 */
@Composable
fun FolderScreen(state: CleanerState, path: String, open: (String) -> Unit, up: () -> Unit, view: (Item, Boolean) -> Unit) {
    val ctx = LocalContext.current
    val listed = remember(state.found) { state.found.associateBy { it.path } }
    val entries by produceState<List<Entry>?>(null, path, state.folderSizes) {
        value = withContext(Dispatchers.IO) {
            if (path.isEmpty()) {
                state.volumes.map { Entry(it.dir, it.name, true, state.folderSizes[it.dir.path] ?: 0, 0, locked = false, hidden = false, volume = true) }
            } else {
                File(path).listFiles().orEmpty().map { f ->
                    val dir = f.isDirectory
                    Entry(
                        f, f.name, dir,
                        size = if (dir) state.folderSizes[f.path] ?: 0 else f.length(),
                        modified = f.lastModified(),
                        locked = dir && !Rules.canEnter(state.relOf(f.path)),
                        hidden = f.name.startsWith("."),
                    )
                }.sortedWith(compareByDescending<Entry> { it.size }.thenBy { it.label.lowercase() })
            }
        }
    }
    val volume = state.volumes.firstOrNull { it.dir.path == path }
    val total = if (path.isEmpty()) state.volumes.sumOf { state.folderSizes[it.dir.path] ?: 0 } else state.folderSizes[path] ?: 0
    val title = when {
        path.isEmpty() -> "Tất cả thư mục"
        volume != null -> volume.name
        else -> File(path).name
    }
    val crumb = if (path.isEmpty() || volume != null) null else state.folderLabel("$path/x")

    Column(Modifier.fillMaxSize()) {
        TopBar(title, listOfNotNull(crumb, ctx.fmt(total)).joinToString(" · "), up)
        val list = entries
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (path.isEmpty() || volume != null) item(key = "hint") {
                Text(
                    "Mọi thư mục, kể cả thư mục ẩn, lớn nhất trước. Chạm file để xem trước. " +
                        "Android khóa Android/data và Android/obb với mọi app.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
            when {
                list == null || (state.scanning && state.folderSizes.isEmpty()) -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                list.isEmpty() -> item(key = "empty") {
                    Text("Thư mục này trống.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> items(list, key = { it.file.path }) { e ->
                    val item = listed[e.file.path]
                    FolderRow(e, total, item, Modifier.animateItem()) {
                        when {
                            e.locked -> Toast.makeText(ctx, "Android không cho app mở thư mục này", Toast.LENGTH_SHORT).show()
                            e.isDir -> open(e.file.path)
                            // Files no rule lists can be previewed but not selected for deletion.
                            else -> view(item ?: Item(e.file.path, e.size, e.modified, Verdict(Category.LARGE, Safety.CHECK, "")), item != null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(e: Entry, parentSize: Long, listed: Item?, modifier: Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val (source, scale) = rememberPress()
    val share by animateFloatAsState(
        if (parentSize > 0) (e.size.toFloat() / parentSize).coerceIn(0f, 1f) else 0f,
        tween(700, easing = FastOutSlowInEasing), label = "share",
    )
    Card(
        onClick = onClick, interactionSource = source, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp).alpha(if (e.hidden || e.locked) 0.7f else 1f), verticalAlignment = Alignment.CenterVertically) {
            when {
                e.volume -> IconBadge(if (e.label == "Bộ nhớ trong") Icons.Outlined.Smartphone else Icons.Outlined.SdCard, FolderColor, 44)
                e.locked -> IconBadge(Icons.Outlined.Lock, MaterialTheme.colorScheme.outline, 44)
                e.isDir -> IconBadge(Icons.Outlined.Folder, if (e.hidden) MaterialTheme.colorScheme.outline else FolderColor, 44)
                else -> FileThumb(listed ?: Item(e.file.path, e.size, e.modified, Verdict(Category.LARGE, Safety.CHECK, "")), 44.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (e.hidden) {
                        Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Text("Ẩn", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (e.locked) {
                        Text("Android khóa", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (listed != null) {
                        Text(listed.verdict.category.title, style = MaterialTheme.typography.labelSmall, color = listed.verdict.safety.color(), fontWeight = FontWeight.SemiBold)
                    }
                }
                if (!e.locked) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { share },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
                        color = FolderColor, drawStopIndicator = {},
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(if (e.locked) "—" else ctx.fmt(e.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (e.isDir && !e.locked) Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
