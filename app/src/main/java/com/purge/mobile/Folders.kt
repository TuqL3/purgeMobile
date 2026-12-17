package com.purge.mobile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class Entry(
    val file: File, val label: String, val isDir: Boolean, val size: Long, val modified: Long,
    val locked: Boolean, val hidden: Boolean, val volume: Boolean = false,
    /** Can be ticked for deletion: not a volume, not locked, not a protected top-level folder. */
    val pickable: Boolean = false,
) {
    fun toItem(listed: Item?) = listed ?: Item(
        file.path, size, modified,
        Verdict(if (isDir) Category.EMPTY_FOLDERS else Category.LARGE, Safety.CHECK, ""), // category only picks the icon
    )
}

private val FolderColor = Color(0xFF00897B)

/** Last listing of each folder: Back shows it at once, so the list keeps its scroll position. */
private val listingCache = HashMap<String, List<Entry>>()

/**
 * Map of every folder with its size, largest first, hidden folders included. Files and folders can be
 * ticked and deleted by hand (see [Rules.canPick]); a folder goes with everything inside it.
 * [path] "" lists the storage volumes.
 */
@Composable
fun FolderScreen(state: CleanerState, path: String, scroll: LazyListState, open: (String) -> Unit, up: () -> Unit, delete: (List<Item>) -> Unit, view: (Item, Boolean) -> Unit) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val listed = remember(state.found) { state.found.associateBy { it.path } }
    val scope = rememberCoroutineScope()
    var naming by remember { mutableStateOf<Naming?>(null) }
    val entries by produceState(listingCache[path], path, state.folderSizes, state.revision) {
        value = withContext(Dispatchers.IO) {
            if (path.isEmpty()) {
                state.volumes.map { Entry(it.dir, it.name, true, state.folderSizes[it.dir.path] ?: 0, 0, locked = false, hidden = false, volume = true) }
            } else {
                val root = state.roots.firstOrNull { path == it.path || path.startsWith(it.path + "/") }
                File(path).listFiles().orEmpty().map { f ->
                    val dir = f.isDirectory
                    Entry(
                        f, f.name, dir,
                        size = if (dir) state.folderSizes[f.path] ?: 0 else f.length(),
                        modified = f.lastModified(),
                        locked = dir && !Rules.canEnter(state.relOf(f.path)),
                        hidden = f.name.startsWith("."),
                        pickable = root != null && Rules.canPick(root, f),
                    )
                }.sortedWith(compareByDescending<Entry> { it.size }.thenBy { it.label.lowercase() })
            }
        }.also { listingCache[path] = it }
    }
    val volume = state.volumes.firstOrNull { it.dir.path == path }
    val total = if (path.isEmpty()) state.volumes.sumOf { state.folderSizes[it.dir.path] ?: 0 } else state.folderSizes[path] ?: 0
    val title = when {
        path.isEmpty() -> "Tất cả thư mục"
        volume != null -> volume.name
        else -> File(path).name
    }
    val crumb = if (path.isEmpty() || volume != null) null else state.folderLabel("$path/x")

    val list = entries
    // Everything ticked, in this folder or others: the bar deletes all of it at once.
    val sel = state.picked.values.toList()

    Column(Modifier.fillMaxSize()) {
        TopBar(title, listOfNotNull(crumb, ctx.fmt(total)).joinToString(" · "), up)
        LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (path.isEmpty() || volume != null) item(key = "hint") {
                Text(
                    "Mọi thư mục, kể cả thư mục ẩn, lớn nhất trước. Chạm để mở, tick để chọn xóa. " +
                        "Thư mục hệ thống (DCIM, Download…) được bảo vệ; Android khóa Android/data và Android/obb.",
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
                    FolderRow(
                        e, total, item, e.file.path in state.picked, Modifier.animateItem(),
                        toggle = {
                            state.togglePicked(e.toItem(item))
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                    ) {
                        when {
                            e.locked -> Toast.makeText(ctx, "Android không cho app mở thư mục này", Toast.LENGTH_SHORT).show()
                            e.isDir -> open(e.file.path)
                            // Files no rule lists can be previewed but not selected for deletion.
                            else -> view(e.toItem(item), item != null)
                        }
                    }
                }
            }
        }
        val clip = state.clip
        val here = File(path)
        if (clip != null) {
            ClipBar(
                clip,
                canPaste = path.isNotEmpty() && FileOps(state.roots).canReceive(here),
                cancel = { state.clip = null },
                newFolder = { naming = Naming("Tạo thư mục", "Thư mục mới") { state.newFolder(here, it) } },
                paste = { scope.launch { state.paste(ctx, here) } },
            )
        } else {
            FolderBar(
                sel,
                move = { state.takePicked(move = true) },
                copy = { state.takePicked(move = false) },
                rename = {
                    val item = sel.single()
                    naming = Naming("Đổi tên", File(item.path).name) { state.rename(ctx, item, it) }
                },
                delete = { delete(sel) },
            )
        }
    }

    naming?.let { n -> NameDialog(n) { naming = null } }
}

/** A name to ask for: dialog title, starting text, and what to do with it (null = done, else the error). */
private class Naming(val title: String, val initial: String, val submit: suspend (String) -> String?)

@Composable
private fun NameDialog(n: Naming, dismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    // Select the name without its extension, the part people usually change.
    val dot = n.initial.lastIndexOf('.').takeIf { it > 0 } ?: n.initial.length
    var field by remember { mutableStateOf(TextFieldValue(n.initial, TextRange(0, dot))) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun submit() = scope.launch {
        val e = n.submit(field.text)
        if (e == null) dismiss() else error = e
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(n.title) },
        text = {
            OutlinedTextField(
                field, { field = it; error = null },
                singleLine = true, isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { Button(onClick = { submit() }) { Text("Lưu") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Hủy") } },
    )
}

/** Selection actions in the folder map: move, copy, rename (one item), delete. */
@Composable
private fun FolderBar(sel: List<Item>, move: () -> Unit, copy: () -> Unit, rename: () -> Unit, delete: () -> Unit) {
    var last by remember { mutableStateOf(sel) } // keeps the text while the bar slides away
    if (sel.isNotEmpty()) last = sel
    AnimatedVisibility(sel.isNotEmpty(), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        Surface(tonalElevation = 3.dp, shadowElevation = 12.dp) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Đã chọn ${last.size}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    AnimatedBytes(last.sumOf { it.size }, MaterialTheme.typography.bodySmall, FontWeight.Normal, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    BarAction(Icons.Outlined.DriveFileMove, "Di chuyển", onClick = move)
                    BarAction(Icons.Outlined.ContentCopy, "Sao chép", onClick = copy)
                    BarAction(Icons.Outlined.DriveFileRenameOutline, "Đổi tên", enabled = last.size == 1, onClick = rename)
                    BarAction(Icons.Outlined.Delete, "Xóa", tint = MaterialTheme.colorScheme.error, onClick = delete)
                }
            }
        }
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, enabled: Boolean = true, tint: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    val c = if (enabled) tint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = c)
        Text(label, style = MaterialTheme.typography.labelMedium, color = c)
    }
}

/** While items wait to be pasted: open the target folder, then paste (or make a folder first). */
@Composable
private fun ClipBar(clip: CleanerState.Clip, canPaste: Boolean, cancel: () -> Unit, newFolder: () -> Unit, paste: () -> Unit) {
    Surface(tonalElevation = 3.dp, shadowElevation = 12.dp, color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                "${if (clip.move) "Di chuyển" else "Sao chép"} ${plural(clip.items.size, "mục")} · ${LocalContext.current.fmt(clip.items.sumOf { it.size })}",
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (canPaste) "Mở thư mục đích rồi bấm Dán vào đây" else "Mở một thư mục để dán vào",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = cancel) { Text("Hủy") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = newFolder, enabled = canPaste) {
                    Icon(Icons.Outlined.CreateNewFolder, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tạo thư mục")
                }
                Button(onClick = paste, enabled = canPaste) {
                    Icon(Icons.Outlined.ContentPaste, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Dán vào đây")
                }
            }
        }
    }
}

@Composable
private fun FolderRow(e: Entry, parentSize: Long, listed: Item?, checked: Boolean, modifier: Modifier, toggle: () -> Unit, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val bg by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceContainerLowest, label = "rowBg",
    )
    val (source, scale) = rememberPress()
    val share by animateFloatAsState(
        if (parentSize > 0) (e.size.toFloat() / parentSize).coerceIn(0f, 1f) else 0f,
        tween(700, easing = FastOutSlowInEasing), label = "share",
    )
    Card(
        onClick = onClick, interactionSource = source, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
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
                    } else if (!e.volume && !e.pickable) {
                        Text("Được bảo vệ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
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
            if (e.pickable) Checkbox(checked, onCheckedChange = { toggle() })
        }
    }
}
