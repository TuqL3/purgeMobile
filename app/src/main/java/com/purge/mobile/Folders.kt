package com.purge.mobile

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.FlowRow
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.LoadingIndicator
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
import androidx.compose.material.icons.outlined.Search
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.text.Normalizer

private data class Entry(
    val file: File, val label: String, val isDir: Boolean, val size: Long, val modified: Long,
    val locked: Boolean, val hidden: Boolean, val volume: Boolean = false,
    /** Containing folder, shown only in search results. */
    val where: String? = null,
    /** Can be ticked for deletion: not a volume, not locked, not a protected top-level folder. */
    val pickable: Boolean = false,
) {
    fun toItem(listed: Item?) = listed ?: Item(
        file.path, size, modified,
        Verdict(if (isDir) Category.EMPTY_FOLDERS else Category.LARGE, Safety.CHECK, Msg("")), // category only picks the icon
    )
}

private enum class FolderSort(@StringRes val label: Int) { SIZE(R.string.folders_sort_size), NAME(R.string.folders_sort_name), NEWEST(R.string.folders_sort_newest) }

/** Remembered across folders for the session. */
private var sortMode by mutableStateOf(FolderSort.SIZE)

private fun List<Entry>.sortedBy(sort: FolderSort): List<Entry> = when (sort) {
    FolderSort.SIZE -> sortedWith(compareByDescending<Entry> { it.size }.thenBy { it.label.lowercase() })
    FolderSort.NAME -> sortedBy { it.label.lowercase() }
    FolderSort.NEWEST -> sortedByDescending { it.modified }
}

/** Lower case without diacritics, so "anh dep" finds "Ảnh Đẹp". */
internal fun fold(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('đ', 'd').replace('Đ', 'D').lowercase()
        .replace(Regex("[_\\-.]+"), " ") // "bao cao" finds Báo_cáo-2024.txt

/**
 * Files and folders under [root] whose name contains [query] (breadth first, so shallow hits come first),
 * at most [limit]. Folders [canEnter] rejects are neither listed into nor followed; symlinks are not followed.
 */
internal fun searchTree(root: File, query: String, canEnter: (File) -> Boolean, limit: Int = 300, active: () -> Boolean = { true }): List<File> {
    val q = fold(query.trim())
    if (q.isEmpty()) return emptyList()
    val hits = ArrayList<File>()
    val queue = ArrayDeque(listOf(root))
    while (queue.isNotEmpty() && hits.size < limit && active()) {
        for (f in queue.removeFirst().listFiles().orEmpty()) {
            if (q in fold(f.name)) { hits += f; if (hits.size >= limit) break }
            if (f.isDirectory && canEnter(f) && !java.nio.file.Files.isSymbolicLink(f.toPath())) queue.addLast(f)
        }
    }
    return hits
}

private val FolderColor = Color(0xFF2F6BFF)

/** Last listing of each folder: Back shows it at once, so the list keeps its scroll position. */
private val listingCache = HashMap<String, List<Entry>>()

/**
 * Map of every folder with its size, largest first, hidden folders included. Files and folders can be
 * ticked and deleted by hand (see [Rules.canPick]); a folder goes with everything inside it.
 * [path] "" lists the storage volumes.
 */
@Composable
fun FolderScreen(state: CleanerState, path: String, scroll: LazyListState, open: (String) -> Unit, up: () -> Unit, delete: (List<Item>) -> Unit, view: (Item) -> Unit) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val listed = remember(state.found) { state.found.associateBy { it.path } }
    val scope = rememberCoroutineScope()
    var naming by remember { mutableStateOf<Naming?>(null) }
    val ops = remember(state.roots) { FileOps(state.roots) }
    val canCreate = path.isNotEmpty() && remember(path, state.revision) { ops.canReceive(File(path)) }
    // null = search closed.
    var query by remember(path) { mutableStateOf<String?>(null) }
    var debounced by remember(path) { mutableStateOf("") }
    LaunchedEffect(query) { delay(300); debounced = query.orEmpty() }
    val sort = sortMode
    fun entryOf(f: File, where: String? = null): Entry {
        val root = state.roots.firstOrNull { f.path.startsWith(it.path + "/") }
        val dir = f.isDirectory
        return Entry(
            f, f.name, dir,
            size = if (dir) state.folderSizes[f.path] ?: 0 else f.length(),
            modified = f.lastModified(),
            locked = dir && !Rules.canEnter(state.relOf(f.path)),
            hidden = f.name.startsWith("."),
            where = where,
            pickable = root != null && Rules.canPick(root, f),
        )
    }
    val entries by produceState(listingCache[path], path, state.folderSizes, state.revision) {
        value = withContext(Dispatchers.IO) {
            if (path.isEmpty()) {
                state.volumes.map { Entry(it.dir, it.name, true, state.folderSizes[it.dir.path] ?: 0, 0, locked = false, hidden = false, volume = true) }
            } else {
                File(path).listFiles().orEmpty().filter { state.relOf(it.path) != Trash.DIR }.map { entryOf(it) }
            }
        }.also { listingCache[path] = it }
    }
    val found by produceState<List<Entry>?>(null, path, debounced, state.revision) {
        value = if (query == null || debounced.isBlank()) emptyList() else withContext(Dispatchers.IO) {
            searchTree(File(path), debounced, { Rules.canEnter(state.relOf(it.path)) }, active = { isActive }).map { entryOf(it, state.folderLabel(it.path)) }
        }
    }
    val volume = state.volumes.firstOrNull { it.dir.path == path }
    val total = if (path.isEmpty()) state.volumes.sumOf { state.folderSizes[it.dir.path] ?: 0 } else state.folderSizes[path] ?: 0
    val title = when {
        path.isEmpty() -> stringResource(R.string.common_all_folders)
        volume != null -> volume.name
        else -> File(path).name
    }
    val crumb = if (path.isEmpty() || volume != null) null else state.folderLabel("$path/x")

    val searching = query != null
    val list = (if (searching) found else entries)?.let { l -> remember(l, sort) { l.sortedBy(sort) } }
    // Everything ticked, in this folder or others: the bar deletes all of it at once.
    val sel = state.picked.values.toList()

    Column(Modifier.fillMaxSize()) {
        TopBar(title, listOfNotNull(crumb, ctx.fmt(total)).joinToString(" · "), up)
        if (path.isNotEmpty()) {
            if (query == null) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FolderSort.entries.forEach { s -> FilterChip(sort == s, { sortMode = s }, { Text(stringResource(s.label)) }) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Search, stringResource(R.string.folders_search)) }
                    IconButton(onClick = { naming = Naming(ctx.getString(R.string.folders_new_folder), ctx.getString(R.string.folders_new_folder_default)) { state.newFolder(File(path), it) } }, enabled = canCreate) { Icon(Icons.Outlined.CreateNewFolder, stringResource(R.string.folders_new_folder)) }
                }
            } else {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    query.orEmpty(), { query = it }, singleLine = true, placeholder = { Text(stringResource(R.string.folders_search_in, title)) },
                    trailingIcon = { IconButton(onClick = { query = null }) { Icon(Icons.Outlined.Close, stringResource(R.string.folders_search_close)) } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
                )
            }
        }
        LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (path.isEmpty() || volume != null) item(key = "hint") {
                Text(
                    stringResource(R.string.folders_hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                )
            }
            when {
                list == null || (state.scanning && state.folderSizes.isEmpty()) -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                }
                list.isEmpty() -> item(key = "empty") {
                    Text(stringResource(if (searching) (if (debounced.isBlank()) R.string.folders_type_to_search else R.string.folders_not_found) else R.string.folders_empty), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            e.locked -> Toast.makeText(ctx, ctx.getString(R.string.folders_locked_toast), Toast.LENGTH_SHORT).show()
                            e.isDir -> open(e.file.path)
                            else -> view(e.toItem(item))
                        }
                    }
                }
            }
        }
        FolderBar(
            sel,
            move = { state.takePicked(move = true, from = path) },
            copy = { state.takePicked(move = false, from = path) },
            rename = {
                val item = sel.single()
                naming = Naming(ctx.getString(R.string.folders_rename), File(item.path).name) { state.rename(ctx, item, it) }
            },
            delete = { delete(sel) },
        )
    }

    naming?.let { n -> NameDialog(n) { naming = null } }
}

/** A name to ask for: dialog title, starting text, and what to do with it (null = done, else the error: a [Msg] or text). */
private class Naming(val title: String, val initial: String, val submit: suspend (String) -> Any?)

@Composable
private fun NameDialog(n: Naming, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Select the name without its extension, the part people usually change.
    val dot = n.initial.lastIndexOf('.').takeIf { it > 0 } ?: n.initial.length
    var field by remember { mutableStateOf(TextFieldValue(n.initial, TextRange(0, dot))) }
    var error by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.err_rename_failed)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun submit() = scope.launch {
        val e = n.submit(field.text)
        if (e == null) dismiss() else error = (e as? Msg)?.text(ctx) ?: e.toString().ifBlank { failed }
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
        confirmButton = { Button(shapes = ButtonDefaults.shapes(), onClick = { submit() }) { Text(stringResource(R.string.folders_save)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.common_cancel)) } },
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
                    Text(stringResource(R.string.folders_selected, last.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    AnimatedBytes(last.sumOf { it.size }, MaterialTheme.typography.bodySmall, FontWeight.Normal, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    BarAction(Icons.Outlined.DriveFileMove, stringResource(R.string.folders_move), onClick = move)
                    BarAction(Icons.Outlined.ContentCopy, stringResource(R.string.folders_copy), onClick = copy)
                    BarAction(Icons.Outlined.DriveFileRenameOutline, stringResource(R.string.folders_rename), enabled = last.size == 1, onClick = rename)
                    BarAction(Icons.Outlined.Delete, stringResource(R.string.common_delete), tint = MaterialTheme.colorScheme.error, onClick = delete)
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

/** Shortcuts shown above the folder list: the usual places on the main storage. */
private val SHORTCUTS = listOf("Download", "Documents", "Pictures", "DCIM", "Music", "Movies")

/**
 * Full-screen destination chooser for move / copy: folders only, shortcuts, the current path, up, and
 * new folder. Starts in the folder the items were picked in. [confirm] runs the transfer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DestinationPicker(state: CleanerState, clip: CleanerState.Clip, confirm: (File) -> Unit) {
    val ctx = LocalContext.current
    val ops = remember(state.roots) { FileOps(state.roots) }
    var at by remember(clip) { mutableStateOf(clip.from) } // "" = list of storage volumes
    var revision by remember { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf<Naming?>(null) }
    val sources = remember(clip) { clip.items.map { File(it.path).canonicalPath } }

    val isVolume = state.roots.any { it.path == at }
    val atTop = at.isEmpty() || (isVolume && state.volumes.size == 1)
    fun goUp() { at = if (isVolume) "" else File(at).parent.orEmpty() }
    BackHandler { if (atTop) state.clip = null else goUp() }

    val dir = File(at)
    val canonical = remember(at) { runCatching { dir.canonicalPath }.getOrDefault(at) }
    val intoItself = sources.any { canonical == it || canonical.startsWith("$it/") }
    val sameFolder = clip.move && at == clip.from
    val canHere = at.isNotEmpty() && !intoItself && remember(at, revision) { ops.canReceive(dir) }

    val folders by produceState<List<File>?>(null, at, revision) {
        value = withContext(Dispatchers.IO) {
            if (at.isEmpty()) state.roots
            else dir.listFiles().orEmpty().filter { it.isDirectory && state.relOf(it.path) != Trash.DIR }
                .sortedWith(compareBy<File>({ it.name.startsWith(".") }, { it.name.lowercase() }))
        }
    }
    val main = state.roots.first()
    val shortcuts = remember(main) { SHORTCUTS.map { File(main, it) }.filter { it.isDirectory } }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { state.clip = null }) { Icon(Icons.Outlined.Close, stringResource(R.string.common_cancel)) }
                Column(Modifier.weight(1f)) {
                    Text(pluralStringResource(if (clip.move) R.plurals.folders_move_title else R.plurals.folders_copy_title, clip.items.size, clip.items.size), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        clip.items.joinToString { File(it.path).name } + " · " + ctx.fmt(clip.items.sumOf { it.size }),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Shortcuts to the usual places.
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shortcuts.forEach { f ->
                    FilterChip(
                        selected = at == f.path, onClick = { at = f.path },
                        label = { Text(f.name) },
                        leadingIcon = { Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp)) },
                    )
                }
            }
            // Where we are, with a way up.
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { goUp() }, enabled = !atTop) { Icon(Icons.Outlined.ArrowUpward, stringResource(R.string.folders_up)) }
                Text(
                    when {
                        at.isEmpty() -> stringResource(R.string.folders_pick_storage)
                        isVolume -> state.volumes.first { it.dir.path == at }.name
                        else -> state.folderLabel("$at/x")
                    },
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider()
            val list = folders
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 4.dp)) {
                when {
                    list == null -> item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
                    list.isEmpty() -> item {
                        Text(stringResource(R.string.folders_no_subfolders), Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> items(list, key = { it.path }) { f ->
                        val path = remember(f) { runCatching { f.canonicalPath }.getOrDefault(f.path) }
                        val picked = path in sources
                        val open = !picked && (at.isEmpty() || remember(f) { Rules.canEnter(state.relOf(f.path)) })
                        val name = if (at.isEmpty()) state.volumes.first { it.dir == f }.name else f.name
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = open) { at = f.path }.padding(horizontal = 16.dp, vertical = 12.dp)
                                .alpha(if (open) 1f else 0.45f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconBadge(if (open || picked) Icons.Outlined.Folder else Icons.Outlined.Lock, if (f.name.startsWith(".")) MaterialTheme.colorScheme.outline else FolderColor, 40)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                when {
                                    picked -> Text(stringResource(R.string.folders_picked), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    !open -> Text(stringResource(R.string.folders_locked), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (open) Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Surface(tonalElevation = 3.dp, shadowElevation = 12.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    val hint = when {
                        at.isEmpty() -> stringResource(R.string.folders_hint_pick)
                        intoItself -> stringResource(R.string.folders_hint_itself)
                        sameFolder -> stringResource(R.string.folders_hint_same)
                        !canHere -> stringResource(R.string.folders_hint_cannot)
                        else -> null
                    }
                    hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { naming = Naming(ctx.getString(R.string.folders_new_folder), ctx.getString(R.string.folders_new_folder_default)) { name -> state.newFolder(dir, name).also { if (it == null) { revision++; at = File(dir, name.trim()).path } } } },
                            enabled = canHere,
                        ) {
                            Icon(Icons.Outlined.CreateNewFolder, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.folders_new_folder))
                        }
                        Spacer(Modifier.width(10.dp))
                        Button(shapes = ButtonDefaults.shapes(), onClick = { confirm(dir) }, enabled = canHere && !sameFolder, modifier = Modifier.weight(1f)) {
                            Icon(if (clip.move) Icons.Outlined.DriveFileMove else Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(if (clip.move) R.string.folders_move_here else R.string.folders_copy_here), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    naming?.let { n -> NameDialog(n) { naming = null } }
}

@Composable
private fun FolderRow(e: Entry, parentSize: Long, listed: Item?, checked: Boolean, modifier: Modifier, toggle: () -> Unit, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val internal = stringResource(R.string.storage_internal)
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
                e.volume -> IconBadge(if (e.label == internal) Icons.Outlined.Smartphone else Icons.Outlined.SdCard, FolderColor, 44)
                e.locked -> IconBadge(Icons.Outlined.Lock, MaterialTheme.colorScheme.outline, 44)
                e.isDir -> IconBadge(Icons.Outlined.Folder, if (e.hidden) MaterialTheme.colorScheme.outline else FolderColor, 44)
                else -> FileThumb(listed ?: Item(e.file.path, e.size, e.modified, Verdict(Category.LARGE, Safety.CHECK, Msg(""))), 44.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                e.where?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (e.hidden) {
                        Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.folders_hidden), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (e.locked) {
                        Text(stringResource(R.string.folders_locked), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (!e.volume && !e.pickable) {
                        Text(stringResource(R.string.folders_protected), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (listed != null) {
                        Text(listed.verdict.category.titleMsg.text(), style = MaterialTheme.typography.labelSmall, color = listed.verdict.safety.color(), fontWeight = FontWeight.SemiBold)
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
