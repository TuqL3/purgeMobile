package com.purge.mobile

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.core.content.FileProvider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    // Bumped on every resume so permission checks and the app list refresh after Settings / uninstall.
    private var resumes by mutableIntStateOf(0)
    private var cleanSafe by mutableStateOf(false) // set by the widget / tile; App shows the SAFE confirmation after the scan

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Crashes.install(this)
        enableEdgeToEdge()
        Rules.excluded = Prefs.excluded(this) // before the first scan
        Reminder.sync(this)
        cleanSafe = intent.getBooleanExtra(EXTRA_CLEAN_SAFE, false)
        setContent { PurgeTheme { App(resumes, cleanSafe) { cleanSafe = false } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        cleanSafe = intent.getBooleanExtra(EXTRA_CLEAN_SAFE, false)
    }

    override fun onStop() {
        super.onStop()
        FreeSpaceWidget.refresh(this) // free space may have changed (delete, move)
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }
}

fun Context.fmt(bytes: Long): String = Formatter.formatShortFileSize(this, bytes)

// ---------- Theme ----------

// Blue from the logo (#1E4FE0) with its cyan streak as the secondary colour.
private val LightColors = lightColorScheme(
    primary = Color(0xFF1E4FE0), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE1FF), onPrimaryContainer = Color(0xFF00164F),
    secondary = Color(0xFF00677F), onSecondary = Color.White,
    secondaryContainer = Color(0xFFB8EAFF), onSecondaryContainer = Color(0xFF001F28),
    tertiary = Color(0xFF00658D), tertiaryContainer = Color(0xFFC6E7FF), onTertiaryContainer = Color(0xFF001E2D),
    background = Color(0xFFF7F9FF), onBackground = Color(0xFF181B23),
    surface = Color(0xFFF7F9FF), onSurface = Color(0xFF181B23),
    surfaceVariant = Color(0xFFE1E2EC), onSurfaceVariant = Color(0xFF44464F),
    outline = Color(0xFF757780), outlineVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F3FB),
    surfaceContainer = Color(0xFFEBEDF6), surfaceContainerHigh = Color(0xFFE6E8F0),
    surfaceContainerHighest = Color(0xFFE0E2EA),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB6C4FF), onPrimary = Color(0xFF00287D),
    primaryContainer = Color(0xFF0039B0), onPrimaryContainer = Color(0xFFDCE1FF),
    secondary = Color(0xFF5FD4FA), onSecondary = Color(0xFF003544),
    secondaryContainer = Color(0xFF004D61), onSecondaryContainer = Color(0xFFB8EAFF),
    tertiary = Color(0xFF82CFFF), tertiaryContainer = Color(0xFF004C6C), onTertiaryContainer = Color(0xFFC6E7FF),
    background = Color(0xFF10131B), onBackground = Color(0xFFE0E2EC),
    surface = Color(0xFF10131B), onSurface = Color(0xFFE0E2EC),
    surfaceVariant = Color(0xFF44464F), onSurfaceVariant = Color(0xFFC5C6D0),
    outline = Color(0xFF8F909A), outlineVariant = Color(0xFF44464F),
    surfaceContainerLowest = Color(0xFF0B0E15), surfaceContainerLow = Color(0xFF181B23),
    surfaceContainer = Color(0xFF1C1F27), surfaceContainerHigh = Color(0xFF272A32),
    surfaceContainerHighest = Color(0xFF31343D),
)

@Composable
fun PurgeTheme(content: @Composable () -> Unit) = MaterialExpressiveTheme(
    colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
    motionScheme = MotionScheme.expressive(),
    content = content,
)

@Composable
fun Safety.color(): Color {
    val dark = isSystemInDarkTheme()
    return when (this) {
        Safety.SAFE -> if (dark) Color(0xFF81C995) else Color(0xFF1E7B34)
        Safety.CHECK -> if (dark) Color(0xFFFFB960) else Color(0xFF9A5B00)
    }
}

// ---------- State ----------

/** A mounted storage volume: internal storage first, then SD cards and USB drives. */
data class Volume(val dir: File, val name: String)

fun storageVolumes(ctx: Context): List<Volume> {
    val vols = ctx.getSystemService(StorageManager::class.java).storageVolumes
        .filter { it.state == Environment.MEDIA_MOUNTED }
        .sortedByDescending { it.isPrimary }
        .mapNotNull { v -> v.directory?.let { Volume(it, if (v.isPrimary) ctx.getString(R.string.storage_internal) else v.getDescription(ctx)) } }
    return vols.ifEmpty { listOf(Volume(Environment.getExternalStorageDirectory(), ctx.getString(R.string.storage_internal))) }
}

class CleanerState(val volumes: List<Volume>, private val cacheDir: File) {
    val roots = volumes.map { it.dir }
    /** Bytes under every folder from the last scan; drives the folder map. */
    var folderSizes by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    private fun volumeIndex(path: String) = roots.indexOfFirst { path == it.path || path.startsWith(it.path + "/") }

    /** Path inside its volume, e.g. "DCIM/Camera/a.jpg". */
    fun relOf(path: String): String {
        val i = volumeIndex(path)
        return if (i < 0) path else path.removePrefix(roots[i].path).trimStart('/')
    }

    /** Readable folder of [path]: "Download", or "SD card/Download" on another volume. */
    fun folderLabel(path: String): String {
        val parent = File(path).parent.orEmpty()
        val i = volumeIndex(parent)
        if (i < 0) return parent
        val rel = relOf(parent)
        return when {
            rel.isEmpty() -> volumes[i].name
            i == 0 -> rel
            else -> "${volumes[i].name}/$rel"
        }
    }

    var found by mutableStateOf(emptyList<Item>())
        private set
    var scanning by mutableStateOf(false)
        private set
    var scannedFiles by mutableIntStateOf(0)
        private set
    var scanDir by mutableStateOf("")
        private set
    var selected by mutableStateOf(emptySet<String>())
    /** Bytes freed by the last delete; drives the "Freed" card. Reset by a new scan. */
    var lastFreed by mutableLongStateOf(0L)
        private set
    /** The staggered entrance on Home plays once per launch, not on every Back. */
    var introDone by mutableStateOf(false)

    fun toggle(path: String) {
        selected = if (path in selected) selected - path else selected + path
    }

    fun inCategory(c: Category) = found.filter { it.verdict.category == c }

    /** True while [found] and [folderSizes] come from the last session's cache and a real scan is replacing them. */
    var stale by mutableStateOf(false)
        private set

    private val cacheFile get() = File(cacheDir, "last-scan.tsv")

    /** Shows the last scan at once; [scan] must follow. Every delete still re-checks the disk in [Scanner.delete]. */
    suspend fun loadCached() {
        val (items, sizes) = withContext(Dispatchers.IO) { ScanCache.load(cacheFile).let { (i, s) -> ScanCache.stillValid(i) to s } }
        if (items.isEmpty() && sizes.isEmpty()) return
        found = items
        folderSizes = sizes
        stale = true
    }

    suspend fun scan(ctx: Context) {
        if (scanning) return
        scanning = true
        scannedFiles = 0
        scanDir = ""
        lastFreed = 0
        selected = emptySet()
        val editsAtStart = edits
        try {
            val scanner = Scanner(roots)
            found = withContext(Dispatchers.IO) {
                val listed = scanner.scan { n, dir ->
                    scannedFiles = n
                    scanDir = if (dir == Scanner.COMPARING) ctx.getString(R.string.main_scan_comparing) else dir
                }
                scanDir = ctx.getString(R.string.main_scan_similar)
                // A photo another category already lists is not offered twice.
                val taken = listed.mapTo(HashSet()) { it.path }
                val finder = SimilarFinder(cacheDir)
                val similar = runCatching { finder.find(scanner.photos.filter { it.path !in taken }) }.getOrDefault(emptyList())
                taken += similar.map { it.path }
                scanDir = ctx.getString(R.string.main_scan_blurry)
                listed + similar + runCatching { finder.findBlurry(scanner.photos.filter { it.path !in taken }) }.getOrDefault(emptyList())
            }
            folderSizes = scanner.folderSizes.toMap()
            // shortcut: a delete or move during the scan only drops vanished paths here; sizes catch up on the next scan.
            if (edits != editsAtStart) settle {}
            withContext(Dispatchers.IO) { runCatching { ScanCache.save(cacheFile, found, folderSizes) } }
            scans++
        } finally {
            scanning = false
            stale = false
        }
    }

    /** Ticked in the folder map, across folders: survives going in and out of folders. */
    var picked by mutableStateOf<Map<String, Item>>(emptyMap())

    /** Result card at the bottom of the screen. */
    var toast by mutableStateOf<OpResult?>(null)

    /** Bumped after rename / new folder / paste so folder listings reload at once. */
    var revision by mutableIntStateOf(0)

    /** Items to move or copy, waiting for a destination; [from] is the folder they were picked in. */
    data class Clip(val items: List<Item>, val move: Boolean, val from: String)
    var clip by mutableStateOf<Clip?>(null)

    /** Label and 0..1 while a paste runs. */
    var progress by mutableStateOf<Pair<String, Float>?>(null)

    /** Result card of the last video compression. */
    var compressed by mutableStateOf<Compressed?>(null)

    /** Writes a compressed copy next to [item]; the original stays until the user trashes it from the result card. */
    suspend fun compress(ctx: Context, item: Item) {
        val src = File(item.path)
        val out = try {
            if (!withContext(Dispatchers.IO) { FileOps(roots).canReceive(src.parentFile ?: src) }) throw MsgException(Msg("main_err_not_writable"))
            progress = ctx.getString(R.string.main_progress_compress) to 0f
            VideoCompressor.compress(src) { progress = ctx.getString(R.string.main_progress_compress) to it }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            compressed = Compressed(item, null, 0, e.msgOr(Msg("err_video_generic")))
            return
        } finally {
            progress = null
        }
        MediaScannerConnection.scanFile(ctx, arrayOf(out.path), null, null)
        compressed = Compressed(item, out, out.length(), null)
        settle { shiftSizes(this, roots, null, out.path, out.length()) }
    }

    fun takePicked(move: Boolean, from: String) {
        clip = Clip(picked.values.toList(), move, from)
        picked = emptyMap()
    }

    suspend fun paste(ctx: Context, dest: File) {
        val c = clip ?: return
        clip = null
        val op = if (c.move) Op.MOVE else Op.COPY
        val busy = ctx.getString(op.busy)
        progress = busy to 0f
        val sources = c.items.map { File(it.path) }
        val moved = mutableListOf<Triple<String, String, Long>>()
        val out = withContext(Dispatchers.IO) {
            FileOps(roots).transfer(
                sources, dest, c.move,
                moved = { src, target, bytes -> moved += Triple(src.path, target.path, bytes) },
                progress = { done, total -> progress = busy to if (total > 0) done.toFloat() / total else 1f },
            )
        }
        progress = null
        // Let the gallery forget the old paths and index the new ones (folders are scanned recursively).
        MediaScannerConnection.scanFile(ctx, (sources.map { it.path } + dest.path).toTypedArray(), null, null)
        toast = OpResult(out.done, out.failed, out.bytes, op, Msg("main_note_into", folderLabel("${dest.path}/x"), ctx.fmt(out.bytes)))
        settle { moved.forEach { (from, to, bytes) -> shiftSizes(this, roots, from, to, bytes, copy = !c.move) } }
    }

    /** Null on success, else the message to show under the name field. */
    suspend fun rename(ctx: Context, item: Item, name: String): Msg? {
        val r = withContext(Dispatchers.IO) { FileOps(roots).rename(File(item.path), name) }
        val renamed = r.getOrElse { return it.msgOr(Msg("err_rename_failed")) }
        picked = picked - item.path
        MediaScannerConnection.scanFile(ctx, arrayOf(item.path, renamed.path), null, null)
        settle { shiftSizes(this, roots, item.path, renamed.path, item.size) }
        return null
    }

    suspend fun newFolder(parent: File, name: String): Msg? {
        val r = withContext(Dispatchers.IO) { FileOps(roots).newFolder(parent, name) }
        r.exceptionOrNull()?.let { return it.msgOr(Msg("err_mkdir_failed")) }
        revision++
        return null
    }

    fun togglePicked(item: Item) {
        picked = if (item.path in picked) picked - item.path else picked + (item.path to item)
    }

    /** Deletes what the user picked in the folder map: into the trash, or for good when [permanent]. */
    suspend fun deletePicked(ctx: Context, items: List<Item>, permanent: Boolean = false): OpResult {
        val result = withContext(Dispatchers.IO) { Scanner(roots).deletePicked(items.map { it.path }, trash.takeUnless { permanent }) }
        return finish(ctx, items, if (permanent) result else 0 to 0L, if (permanent) 0 to 0L else result)
    }

    /** Rule-listed items: rebuildable ones (SAFE) are deleted for good, the rest go to the trash unless [permanent]. */
    suspend fun delete(ctx: Context, items: List<Item>, permanent: Boolean = false): OpResult {
        val (forever, toTrash) = if (permanent) items to emptyList() else items.partition { it.verdict.safety == Safety.SAFE }
        val scanner = Scanner(roots)
        val (deleted, trashedResult) = withContext(Dispatchers.IO) { scanner.delete(forever) to scanner.delete(toTrash, trash) }
        return finish(ctx, items, deleted, trashedResult)
    }

    /** After a delete: history, gallery, lists and sizes updated in place; returns the result card. */
    private suspend fun finish(ctx: Context, items: List<Item>, deleted: Pair<Int, Long>, trashedResult: Pair<Int, Long>): OpResult {
        withContext(Dispatchers.IO) {
            ctx.history().add(History.DELETED, deleted.first, deleted.second, freed = true)
            ctx.history().add(History.TRASHED, trashedResult.first, trashedResult.second, freed = false)
        }
        refreshTrash()
        val paths = items.map { it.path }.toSet()
        // Let the gallery / MediaStore forget deleted files.
        MediaScannerConnection.scanFile(ctx, (paths + trashed.filter { it.original in paths }.map { it.file.path }).toTypedArray(), null, null)
        // A folder and something inside it in one batch: only the folder's size leaves, or sizes go negative.
        val outer = items.filter { i -> items.none { i.path.startsWith(it.path + "/") } }
        settle { outer.filterNot { File(it.path).exists() }.forEach { shiftSizes(this, roots, it.path, null, it.size) } }
        lastFreed = deleted.second
        if (deleted.first + trashedResult.first > 0) Prefs.markCleaned(ctx)
        val n = deleted.first + trashedResult.first
        val bytes = deleted.second + trashedResult.second
        return if (trashedResult.first > 0) OpResult(n, items.size - n, bytes, note = Msg("main_note_trash", Trash.KEEP_DAYS))
        else OpResult(n, items.size - n, bytes)
    }

    /** Finished scans since launch; 0 means the lists may still be the cached ones. */
    var scans by mutableIntStateOf(0)
        private set

    /** Bumped by every delete / move / rename / restore, so a scan that ran meanwhile knows its lists are older. */
    private var edits = 0

    /** Instead of a full rescan: drops what left the disk from the lists, and lets [shift] fix the folder sizes. */
    private suspend fun settle(shift: MutableMap<String, Long>.() -> Unit) {
        edits++
        val before = folderSizes
        val (gone, sizes) = withContext(Dispatchers.IO) {
            (found.map { it.path } + selected + picked.keys).filterNot { File(it).exists() }.toSet() to HashMap(before).apply(shift)
        }
        found = found.filterNot { it.path in gone }
        selected = selected - gone
        picked = picked - gone
        folderSizes = sizes
        revision++
    }

    val trash = Trash(roots)
    /** Purge's trash, newest first; drives the Trash card and screen. */
    var trashed by mutableStateOf(emptyList<Trash.Entry>())
        private set

    suspend fun refreshTrash() {
        trashed = withContext(Dispatchers.IO) { trash.list() }
    }

    /** At start: what has sat in the trash longer than its time is deleted for good. */
    suspend fun purgeOldTrash(ctx: Context) {
        withContext(Dispatchers.IO) {
            val (n, bytes) = trash.purgeOlderThan(Trash.KEEP_DAYS)
            ctx.history().add(History.AUTO_PURGED, n, bytes, freed = true)
        }
        refreshTrash()
    }

    suspend fun purgeTrash(ctx: Context, entries: List<Trash.Entry>) {
        val (n, bytes) = withContext(Dispatchers.IO) {
            trash.purge(entries).also { (n, bytes) -> ctx.history().add(History.PURGED, n, bytes, freed = true) }
        }
        refreshTrash()
        toast = OpResult(n, entries.size - n, bytes, Op.PURGE)
    }

    suspend fun restore(ctx: Context, e: Trash.Entry) {
        val back = withContext(Dispatchers.IO) { trash.restore(e) }
        if (back != null) {
            MediaScannerConnection.scanFile(ctx, arrayOf(e.file.path, back.path), null, null)
            settle {
                shiftSizes(this, roots, null, back.path, e.size)
                if (e.isDir) putAll(sizesUnder(back))
            }
        }
        refreshTrash()
        toast = OpResult(if (back != null) 1 else 0, if (back != null) 0 else 1, e.size, Op.RESTORE, Msg("main_note_back", folderLabel(back?.path ?: e.original)))
    }
}

fun Context.history() = History(File(filesDir, "history.tsv"))

sealed interface Screen {
    data object Home : Screen
    data object Apps : Screen
    data class Files(val category: Category) : Screen
    /** Folder map; "" lists the storage volumes. */
    data class Folder(val path: String) : Screen
    data object Settings : Screen
    data object Trash : Screen
    /** Cleaning history; Back returns to the screen it was opened from. */
    data class History(val back: Screen) : Screen
}

/** How deep a screen sits, so transitions slide forward when going in and back when going out. */
private val Screen.depth: Int
    get() = when (this) {
        Screen.Home -> 0
        Screen.Apps, is Screen.Files, Screen.Settings, Screen.Trash -> 1
        is Screen.History -> 2
        is Screen.Folder -> 2 + path.count { it == '/' }
    }

/** One level up: folder to parent folder, volume root to the volume list (or Home), anything else to Home. */
private fun CleanerState.up(s: Screen): Screen = when {
    s is Screen.History -> s.back
    s !is Screen.Folder || s.path.isEmpty() -> Screen.Home
    s.path in roots.map { it.path } -> if (volumes.size > 1) Screen.Folder("") else Screen.Home
    else -> Screen.Folder(File(s.path).parent.orEmpty())
}

// ---------- App shell ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(resumes: Int, cleanSafe: Boolean = false, cleanSafeDone: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { CleanerState(storageVolumes(ctx), ctx.cacheDir) }
    val allFiles = remember(resumes) { Environment.isExternalStorageManager() }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var pending by remember { mutableStateOf<List<Item>?>(null) }
    var pendingPicked by remember { mutableStateOf<List<Item>?>(null) } // from the folder map
    var details by remember { mutableStateOf<Item?>(null) }
    var viewing by remember { mutableStateOf<Item?>(null) }
    var viewingFromFolders by remember { mutableStateOf(false) } // folder-map files toggle state.picked, not state.selected
    var update by remember { mutableStateOf<Update?>(null) }
    var compressJob by remember { mutableStateOf<Job?>(null) }
    // One scroll position per screen (each folder too), kept here so Back returns to the same place.
    val lists = remember { mutableMapOf<Screen, LazyListState>() }
    fun listOf(s: Screen) = lists.getOrPut(s) { LazyListState() }

    LaunchedEffect(Unit) {
        update = withContext(Dispatchers.IO) {
            File(ctx.cacheDir, "updates").deleteRecursively() // leftovers from an installed or abandoned update
            if (BuildConfig.SELF_UPDATE) Updater.check(BuildConfig.VERSION_NAME) else null
        }
    }
    LaunchedEffect(allFiles) {
        if (!allFiles) return@LaunchedEffect
        state.purgeOldTrash(ctx)
        if (state.found.isEmpty()) {
            state.loadCached()
            state.scan(ctx)
        }
    }
    LaunchedEffect(cleanSafe, allFiles) {
        if (!cleanSafe || !allFiles) return@LaunchedEffect
        // Wait for a finished scan, not just "not scanning": at launch the scan has not started yet.
        while (state.scanning || state.scans == 0) delay(200)
        cleanSafeDone()
        state.found.filter { it.verdict.safety == Safety.SAFE }.takeIf { it.isNotEmpty() }?.let { pending = it }
    }
    BackHandler(enabled = screen != Screen.Home) { screen = state.up(screen) }

    Box(Modifier.fillMaxSize()) {
    Scaffold { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            update?.let { UpdateBanner(it, resumes) { update = null } }
            Box(Modifier.weight(1f)) {
                if (!allFiles) {
                    PermissionScreen()
                } else {
                    // Detail screens slide in from the right; Back slides them out.
                    AnimatedContent(
                        screen,
                        transitionSpec = {
                            val forward = targetState.depth > initialState.depth
                            val dir = if (forward) 1 else -1
                            (slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it * dir / 3 } + fadeIn(tween(320))) togetherWith
                                (slideOutHorizontally(tween(320, easing = FastOutSlowInEasing)) { -it * dir / 3 } + fadeOut(tween(200)))
                        },
                        label = "screen",
                    ) { s ->
                        when (s) {
                            Screen.Home -> HomeScreen(
                                state,
                                listOf(s),
                                open = { screen = it },
                                cleanSafe = { pending = state.found.filter { it.verdict.safety == Safety.SAFE } },
                                rescan = { scope.launch { state.scan(ctx) } },
                            )
                            Screen.Apps -> AppsScreen(resumes, listOf(s), back = { screen = Screen.Home })
                            Screen.Settings -> SettingsScreen(
                                state, listOf(s), back = { screen = Screen.Home },
                                rescan = { scope.launch { while (state.scanning) delay(200); state.scan(ctx) } }, // app-level scope: outlives the screen
                                openHistory = { screen = Screen.History(Screen.Settings) },
                            )
                            Screen.Trash -> TrashScreen(state, listOf(s), scope, back = { screen = Screen.Home }, history = { screen = Screen.History(Screen.Trash) })
                            is Screen.History -> HistoryScreen(back = { screen = state.up(s) })
                            is Screen.Folder -> FolderScreen(
                                state, s.path, listOf(s),
                                open = { screen = Screen.Folder(it) },
                                up = { screen = state.up(s) },
                                delete = { pendingPicked = it },
                                view = { item ->
                                    viewingFromFolders = true
                                    viewing = item
                                },
                            )
                            is Screen.Files -> FilesScreen(
                                state, s.category, listOf(s), back = { screen = Screen.Home }, delete = { pending = it }, preview = { details = it }, view = { viewingFromFolders = false; viewing = it },
                            )
                        }
                    }
                }
            }
        }
    }

    details?.let { item ->
        ModalBottomSheet(onDismissRequest = { details = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            DetailsSheet(item, item.path in state.selected, state::folderLabel, onPreview = {
                details = null // the sheet is its own window and would sit above the viewer
                viewingFromFolders = false
                viewing = it
            }, onCompress = {
                details = null
                compressJob = scope.launch {
                    try { state.compress(ctx, item) } finally { compressJob = null }
                }
            }) { state.toggle(item.path) }
        }
    }

    // Full-screen preview over everything, edge to edge; zooms in from the list.
    var shown by remember { mutableStateOf<Item?>(null) }
    viewing?.let { shown = it }
    AnimatedVisibility(viewing != null, enter = fadeIn(tween(220)) + scaleIn(tween(260, easing = FastOutSlowInEasing), 0.92f), exit = fadeOut(tween(180)) + scaleOut(tween(180), 0.96f)) {
        shown?.let { item ->
            FileViewer(item, if (viewingFromFolders) item.path in state.picked else item.path in state.selected, true, toggle = { if (viewingFromFolders) state.togglePicked(item) else state.toggle(item.path) }) { viewing = null }
        }
    }
    // Destination chooser for move / copy; the transfer runs in this scope so closing the chooser can't cancel it.
    var lastClip by remember { mutableStateOf(state.clip) }
    state.clip?.let { lastClip = it }
    AnimatedVisibility(state.clip != null, enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) {
        lastClip?.let { c -> DestinationPicker(state, c) { dest -> scope.launch { state.paste(ctx, dest) } } }
    }
    state.progress?.let { (label, fraction) -> ProgressOverlay(label, fraction, compressJob?.let { j -> { j.cancel() } }) }
    DeleteToast(state.toast) { state.toast = null }
    }
    state.compressed?.let { r ->
        CompressedDialog(r, trashOriginal = {
            state.compressed = null
            scope.launch { state.toast = state.deletePicked(ctx, listOf(r.original)) } // always the trash, never for good
        }) { state.compressed = null }
    }

    pending?.let { items ->
        ConfirmDelete(
            items,
            toTrash = items.any { it.verdict.safety == Safety.CHECK },
            safeForever = true,
            onDismiss = { pending = null },
            onConfirm = { permanent ->
                pending = null
                scope.launch { state.toast = state.delete(ctx, items, permanent) }
            },
        )
    }

    pendingPicked?.let { items ->
        val folders = items.count { File(it.path).isDirectory }
        ConfirmDelete(
            items,
            note = if (folders > 0) pluralStringResource(R.plurals.main_confirm_includes_folders, folders, folders) else null,
            toTrash = true,
            onDismiss = { pendingPicked = null },
            onConfirm = { permanent ->
                pendingPicked = null
                scope.launch { state.toast = state.deletePicked(ctx, items, permanent) }
            },
        )
    }
}

/** What an [OpResult] did: its plural "Done N items", failure line and progress line. */
enum class Op(@PluralsRes val done: Int, @StringRes val failed: Int, @StringRes val busy: Int = 0) {
    DELETE(R.plurals.main_done_delete, R.string.main_failed_delete),
    PURGE(R.plurals.main_done_purge, R.string.main_failed_purge),
    MOVE(R.plurals.main_done_move, R.string.main_failed_move, R.string.main_progress_move),
    COPY(R.plurals.main_done_copy, R.string.main_failed_copy, R.string.main_progress_copy),
    RESTORE(R.plurals.main_done_restore, R.string.main_failed_restore),
}

/** Outcome of one delete / move / copy, shown by [DeleteToast]. */
data class OpResult(val done: Int, val skipped: Int, val bytes: Long, val op: Op = Op.DELETE, val note: Msg = Msg("main_note_freed"))

/** Card that slides up after a delete: pop-in check, count, space freed; red when nothing was deleted. */
@Composable
fun BoxScope.DeleteToast(result: OpResult?, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var shown by remember { mutableStateOf(result) } // keeps the content while it slides away
    if (result != null) shown = result
    LaunchedEffect(result) {
        if (result != null) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(4000)
            dismiss()
        }
    }
    AnimatedVisibility(
        result != null,
        enter = slideInVertically(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
        exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(220)),
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
    ) {
        val r = shown ?: return@AnimatedVisibility
        val ok = r.done > 0
        val bg = if (ok) Safety.SAFE.color() else MaterialTheme.colorScheme.error
        val badge = remember { Animatable(0f) }
        LaunchedEffect(r) {
            badge.snapTo(0f)
            badge.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow))
        }
        Surface(
            onClick = dismiss, shape = RoundedCornerShape(24.dp), color = bg, contentColor = Color.White,
            shadowElevation = 10.dp, modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).graphicsLayer { scaleX = badge.value; scaleY = badge.value }
                        .clip(CircleShape).background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    // Lottie: a sweep and sparkles for space freed, a drawn check for move / copy / restore.
                    if (ok) key(r) { LottieAnim(if (r.op == Op.DELETE || r.op == Op.PURGE) R.raw.anim_clean else R.raw.anim_done, Modifier.fillMaxSize()) }
                    else Icon(Icons.Filled.Close, null, Modifier.size(26.dp), tint = bg)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (ok) pluralStringResource(r.op.done, r.done, r.done) else stringResource(r.op.failed),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (ok) r.note.text() else stringResource(R.string.main_failed_why),
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f),
                    )
                    if (ok && r.skipped > 0) {
                        Text(
                            pluralStringResource(R.plurals.main_skipped, r.skipped, r.skipped),
                            style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFE0A3), fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (ok) {
                    Spacer(Modifier.width(10.dp))
                    Text(ctx.fmt(r.bytes), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Progress while files are copied or moved. Drawn inside the window, not as a Dialog: a dialog opened and
 * closed within a frame (a same-volume move is instant) can hang the render thread. Touches are blocked at
 * once; the card only appears if the work takes longer than a blink.
 */
@Composable
fun BoxScope.ProgressOverlay(label: String, fraction: Float, onCancel: (() -> Unit)? = null) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(400); visible = true }
    val shown by animateFloatAsState(fraction, label = "progress")
    Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } }) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.Center) {
                Surface(shape = RoundedCornerShape(28.dp), tonalElevation = 6.dp, modifier = Modifier.padding(32.dp).fillMaxWidth()) {
                    Column(Modifier.padding(24.dp)) {
                        Text(label, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(16.dp))
                        LinearWavyProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth(), stopSize = 0.dp)
                        Spacer(Modifier.height(8.dp))
                        Text("${(shown * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                        onCancel?.let { TextButton(onClick = it, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.common_cancel)) } }
                    }
                }
            }
        }
    }
}

/**
 * [toTrash]: the batch goes to Purge's trash unless the user ticks "delete for good"; [onConfirm] gets that tick.
 * [safeForever]: *Safe to clean* items in the batch skip the trash (rule-listed deletes), so the text splits the sizes.
 */
@Composable
fun ConfirmDelete(items: List<Item>, note: String? = null, toTrash: Boolean = false, safeForever: Boolean = false, onDismiss: () -> Unit, onConfirm: (permanent: Boolean) -> Unit) {
    val ctx = LocalContext.current
    var permanent by remember { mutableStateOf(false) }
    val trashing = toTrash && !permanent
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(if (trashing) Icons.Outlined.Delete else Icons.Outlined.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(pluralStringResource(R.plurals.main_confirm_title, items.size, items.size)) },
        text = {
            Column {
                val bytes = ctx.fmt(items.sumOf { it.size })
                val (safe, check) = if (safeForever) items.partition { it.verdict.safety == Safety.SAFE } else emptyList<Item>() to items
                Text(
                    when {
                        !trashing -> stringResource(R.string.main_confirm_free, bytes)
                        safe.isEmpty() -> stringResource(R.string.main_confirm_to_trash, bytes)
                        else -> stringResource(R.string.main_confirm_mixed, ctx.fmt(safe.sumOf { it.size }), ctx.fmt(check.sumOf { it.size }))
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        trashing -> stringResource(R.string.main_confirm_kept, Trash.KEEP_DAYS)
                        toTrash -> stringResource(R.string.main_confirm_forever)
                        else -> stringResource(R.string.main_confirm_rules)
                    },
                    color = if (trashing) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                note?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
                if (toTrash) Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp))
                        .toggleable(permanent, role = Role.Checkbox) { permanent = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(permanent, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                    Text(stringResource(R.string.main_confirm_checkbox), style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
                items.take(6).forEach {
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        FileThumb(it, 28.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(File(it.path).name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(if (it.size == 0L && File(it.path).isDirectory) stringResource(R.string.main_empty) else ctx.fmt(it.size), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (items.size > 6) {
                    Text(pluralStringResource(R.plurals.main_more_items, items.size - 6, items.size - 6), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
            }
        },
        confirmButton = {
            Button(shapes = ButtonDefaults.shapes(), onClick = { onConfirm(permanent) }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Text(stringResource(R.string.common_delete))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

private sealed interface UpdateStep {
    data object Offer : UpdateStep
    data class Downloading(val progress: Float) : UpdateStep
    data class Ready(val apk: File) : UpdateStep
    data class Failed(val message: Msg) : UpdateStep
}

private const val APK_MIME = "application/vnd.android.package-archive"

/** Downloads the update into cache/updates and checks it is a newer Purge before it is offered for install. */
private suspend fun fetchUpdate(ctx: Context, u: Update, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
    val dir = File(ctx.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
    val apk = File(dir, "purge-${u.version}.apk")
    Updater.download(u.apkUrl, apk, onProgress)
    val info = ctx.packageManager.getPackageArchiveInfo(apk.path, 0)
    if (info?.packageName != ctx.packageName) throw MsgException(Msg("main_update_not_purge"))
    if (!Updater.isNewer(info?.versionName ?: "0", BuildConfig.VERSION_NAME)) throw MsgException(Msg("main_update_not_newer"))
    apk
}

/** Hands the APK to Android's installer, which checks the signature and asks the user to confirm. */
private fun launchInstaller(ctx: Context, apk: File) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, APK_MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

@Composable
fun UpdateBanner(u: Update, resumes: Int, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<UpdateStep>(UpdateStep.Offer) }
    var awaitingPermission by remember { mutableStateOf(false) }

    fun install(apk: File) {
        if (ctx.packageManager.canRequestPackageInstalls()) {
            runCatching { launchInstaller(ctx, apk) }.onFailure { step = UpdateStep.Failed(Msg("main_update_no_installer")) }
        } else {
            // Once per phone: Android asks the user to allow installs from Purge.
            awaitingPermission = true
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
        }
    }

    fun start() {
        scope.launch {
            step = UpdateStep.Downloading(0f)
            val apk = runCatching { fetchUpdate(ctx, u) { p -> step = UpdateStep.Downloading(p) } }
                .getOrElse {
                    step = UpdateStep.Failed(it.msgOr(Msg("main_update_failed_generic")))
                    return@launch
                }
            step = UpdateStep.Ready(apk)
            install(apk)
        }
    }

    // Back from the "Install unknown apps" screen with the permission granted: carry on installing.
    LaunchedEffect(resumes) {
        val ready = step as? UpdateStep.Ready ?: return@LaunchedEffect
        if (awaitingPermission && ctx.packageManager.canRequestPackageInstalls()) {
            awaitingPermission = false
            install(ready.apk)
        }
    }

    val onColor = MaterialTheme.colorScheme.onTertiaryContainer
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        AnimatedContent(
            step,
            transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) using SizeTransform(clip = false) },
            contentKey = { it::class },
            label = "update",
        ) { s ->
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (s is UpdateStep.Failed) Icons.Outlined.ErrorOutline else Icons.Outlined.SystemUpdate, contentDescription = null, tint = onColor)
                Spacer(Modifier.width(12.dp))
                when (s) {
                    UpdateStep.Offer -> {
                        Text(stringResource(R.string.main_update_offer, u.version), Modifier.weight(1f), color = onColor, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = dismiss) { Text(stringResource(R.string.main_update_later)) }
                        Button(shapes = ButtonDefaults.shapes(), onClick = ::start) { Text(stringResource(R.string.main_update_now)) }
                    }
                    is UpdateStep.Downloading -> Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        val p by animateFloatAsState(s.progress, label = "download")
                        Text(stringResource(R.string.main_update_downloading, u.version, (p * 100).toInt()), color = onColor, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        LinearWavyProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), stopSize = 0.dp)
                    }
                    is UpdateStep.Ready -> {
                        Text(
                            if (awaitingPermission) stringResource(R.string.main_update_allow) else stringResource(R.string.main_update_ready, u.version),
                            Modifier.weight(1f), color = onColor, style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(shapes = ButtonDefaults.shapes(), onClick = { install(s.apk) }) { Text(stringResource(R.string.main_update_install)) }
                    }
                    is UpdateStep.Failed -> {
                        Text(stringResource(R.string.main_update_failed, s.message.text()), Modifier.weight(1f), color = onColor, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.apkUrl))) }
                        }) { Text(stringResource(R.string.main_update_browser)) }
                        Button(shapes = ButtonDefaults.shapes(), onClick = ::start) { Text(stringResource(R.string.main_update_retry)) }
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionScreen() {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(104.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.FolderOpen, null, Modifier.size(52.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.main_perm_title), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.main_perm_body),
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        Bullet(Icons.Outlined.Search, stringResource(R.string.main_perm_b1))
        Bullet(Icons.Outlined.Shield, stringResource(R.string.main_perm_b2))
        Bullet(Icons.Outlined.TaskAlt, stringResource(R.string.main_perm_b3))
        Spacer(Modifier.height(32.dp))
        Button(
            shapes = ButtonDefaults.shapes(),
            onClick = {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(stringResource(R.string.main_perm_grant)) }
    }
}

@Composable
private fun Bullet(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
