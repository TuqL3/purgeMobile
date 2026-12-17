package com.purge.mobile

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
import androidx.compose.material.icons.outlined.DeleteForever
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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    // Bumped on every resume so permission checks and the app list refresh after Settings / uninstall.
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PurgeTheme { App(resumes) } }
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }
}

fun Context.fmt(bytes: Long): String = Formatter.formatShortFileSize(this, bytes)

// ---------- Theme ----------

private val LightColors = lightColorScheme(
    primary = Color(0xFF006C5B), onPrimary = Color.White,
    primaryContainer = Color(0xFF9EF2DB), onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4A635D), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCE8E0), onSecondaryContainer = Color(0xFF06201B),
    tertiary = Color(0xFF436278), tertiaryContainer = Color(0xFFC9E6FF), onTertiaryContainer = Color(0xFF001E2F),
    background = Color(0xFFF5FBF8), onBackground = Color(0xFF171D1B),
    surface = Color(0xFFF5FBF8), onSurface = Color(0xFF171D1B),
    surfaceVariant = Color(0xFFDBE5E0), onSurfaceVariant = Color(0xFF3F4945),
    outline = Color(0xFF6F7975), outlineVariant = Color(0xFFBFC9C4),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFEFF5F2),
    surfaceContainer = Color(0xFFE9EFEC), surfaceContainerHigh = Color(0xFFE4EAE7),
    surfaceContainerHighest = Color(0xFFDEE4E1),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF82D5C0), onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF005144), onPrimaryContainer = Color(0xFF9EF2DB),
    secondary = Color(0xFFB1CCC4), onSecondary = Color(0xFF1C3530),
    secondaryContainer = Color(0xFF334B45), onSecondaryContainer = Color(0xFFCCE8E0),
    tertiary = Color(0xFFABCAE4), tertiaryContainer = Color(0xFF2B4A5F), onTertiaryContainer = Color(0xFFC9E6FF),
    background = Color(0xFF0F1513), onBackground = Color(0xFFDEE4E1),
    surface = Color(0xFF0F1513), onSurface = Color(0xFFDEE4E1),
    surfaceVariant = Color(0xFF3F4945), onSurfaceVariant = Color(0xFFBFC9C4),
    outline = Color(0xFF89938F), outlineVariant = Color(0xFF3F4945),
    surfaceContainerLowest = Color(0xFF0A0F0E), surfaceContainerLow = Color(0xFF171D1B),
    surfaceContainer = Color(0xFF1B211F), surfaceContainerHigh = Color(0xFF252B2A),
    surfaceContainerHighest = Color(0xFF303634),
)

@Composable
fun PurgeTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)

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
        .mapNotNull { v -> v.directory?.let { Volume(it, if (v.isPrimary) "Bộ nhớ trong" else v.getDescription(ctx)) } }
    return vols.ifEmpty { listOf(Volume(Environment.getExternalStorageDirectory(), "Bộ nhớ trong")) }
}

class CleanerState(val volumes: List<Volume>) {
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

    suspend fun scan() {
        if (scanning) return
        scanning = true
        scannedFiles = 0
        scanDir = ""
        lastFreed = 0
        selected = emptySet()
        try {
            val scanner = Scanner(roots)
            found = withContext(Dispatchers.IO) {
                scanner.scan { n, dir ->
                    scannedFiles = n
                    scanDir = dir
                }
            }
            folderSizes = scanner.folderSizes.toMap()
        } finally {
            scanning = false
        }
    }

    /** Deletes what the user picked in the folder map, then rescans so sizes and lists match the disk. */
    suspend fun deletePicked(ctx: Context, items: List<Item>): Pair<Int, Long> {
        val result = withContext(Dispatchers.IO) { Scanner(roots).deletePicked(items.map { it.path }) }
        MediaScannerConnection.scanFile(ctx, items.map { it.path }.toTypedArray(), null, null)
        selected = selected.filter { File(it).exists() }.toSet()
        scan()
        lastFreed = result.second
        return result
    }

    suspend fun delete(ctx: Context, items: List<Item>): Pair<Int, Long> {
        val result = withContext(Dispatchers.IO) { Scanner(roots).delete(items) }
        // Let the gallery / MediaStore forget deleted files.
        MediaScannerConnection.scanFile(ctx, items.map { it.path }.toTypedArray(), null, null)
        found = withContext(Dispatchers.IO) { found.filter { File(it.path).exists() } }
        selected = selected - items.map { it.path }.toSet()
        lastFreed = result.second
        return result
    }
}

sealed interface Screen {
    data object Home : Screen
    data object Apps : Screen
    data class Files(val category: Category) : Screen
    /** Folder map; "" lists the storage volumes. */
    data class Folder(val path: String) : Screen
}

/** How deep a screen sits, so transitions slide forward when going in and back when going out. */
private val Screen.depth: Int
    get() = when (this) {
        Screen.Home -> 0
        Screen.Apps, is Screen.Files -> 1
        is Screen.Folder -> 2 + path.count { it == '/' }
    }

/** One level up: folder to parent folder, volume root to the volume list (or Home), anything else to Home. */
private fun CleanerState.up(s: Screen): Screen = when {
    s !is Screen.Folder || s.path.isEmpty() -> Screen.Home
    s.path in roots.map { it.path } -> if (volumes.size > 1) Screen.Folder("") else Screen.Home
    else -> Screen.Folder(File(s.path).parent.orEmpty())
}

// ---------- App shell ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(resumes: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val state = remember { CleanerState(storageVolumes(ctx)) }
    val allFiles = remember(resumes) { Environment.isExternalStorageManager() }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var pending by remember { mutableStateOf<List<Item>?>(null) }
    var pendingPicked by remember { mutableStateOf<List<Item>?>(null) } // from the folder map
    var details by remember { mutableStateOf<Item?>(null) }
    var viewing by remember { mutableStateOf<Item?>(null) }
    var viewingSelectable by remember { mutableStateOf(true) }
    var update by remember { mutableStateOf<Update?>(null) }
    val homeList = rememberLazyListState() // kept here so Back returns to the same scroll position

    LaunchedEffect(Unit) {
        update = withContext(Dispatchers.IO) {
            File(ctx.cacheDir, "updates").deleteRecursively() // leftovers from an installed or abandoned update
            Updater.check(BuildConfig.VERSION_NAME)
        }
    }
    LaunchedEffect(allFiles) { if (allFiles && state.found.isEmpty()) state.scan() }
    BackHandler(enabled = screen != Screen.Home) { screen = state.up(screen) }

    Box(Modifier.fillMaxSize()) {
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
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
                                homeList,
                                open = { screen = it },
                                cleanSafe = { pending = state.found.filter { it.verdict.safety == Safety.SAFE } },
                                rescan = { scope.launch { state.scan() } },
                            )
                            Screen.Apps -> AppsScreen(resumes, back = { screen = Screen.Home })
                            is Screen.Folder -> FolderScreen(
                                state, s.path,
                                open = { screen = Screen.Folder(it) },
                                up = { screen = state.up(s) },
                                delete = { pendingPicked = it },
                                view = { item, selectable ->
                                    viewingSelectable = selectable
                                    viewing = item
                                },
                            )
                            is Screen.Files -> FilesScreen(
                                state, s.category, back = { screen = Screen.Home }, delete = { pending = it }, preview = { details = it }, view = { viewingSelectable = true; viewing = it },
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
                viewingSelectable = true
                viewing = it
            }) { state.toggle(item.path) }
        }
    }

    // Full-screen preview over everything, edge to edge; zooms in from the list.
    var shown by remember { mutableStateOf<Item?>(null) }
    viewing?.let { shown = it }
    AnimatedVisibility(viewing != null, enter = fadeIn(tween(220)) + scaleIn(tween(260, easing = FastOutSlowInEasing), 0.92f), exit = fadeOut(tween(180)) + scaleOut(tween(180), 0.96f)) {
        shown?.let { item ->
            FileViewer(item, item.path in state.selected, viewingSelectable, toggle = { state.toggle(item.path) }) { viewing = null }
        }
    }
    }

    pending?.let { items ->
        ConfirmDelete(
            items,
            onDismiss = { pending = null },
            onConfirm = {
                pending = null
                scope.launch {
                    val (n, bytes) = state.delete(ctx, items)
                    val skipped = if (n < items.size) " · bỏ qua ${items.size - n}" else ""
                    snackbar.showSnackbar("Đã giải phóng ${ctx.fmt(bytes)} · đã xóa ${plural(n, "mục")}$skipped")
                }
            },
        )
    }

    pendingPicked?.let { items ->
        val folders = items.count { File(it.path).isDirectory }
        ConfirmDelete(
            items,
            note = if (folders > 0) "Gồm ${plural(folders, "thư mục")} và mọi thứ bên trong." else null,
            onDismiss = { pendingPicked = null },
            onConfirm = {
                pendingPicked = null
                scope.launch {
                    val (n, bytes) = state.deletePicked(ctx, items)
                    val skipped = if (n < items.size) " · không xóa được ${items.size - n}" else ""
                    snackbar.showSnackbar("Đã giải phóng ${ctx.fmt(bytes)} · đã xóa ${plural(n, "mục")}$skipped")
                }
            },
        )
    }
}

@Composable
fun ConfirmDelete(items: List<Item>, note: String? = null, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Xóa ${plural(items.size, "mục")}?") },
        text = {
            Column {
                Text("Sẽ giải phóng ${ctx.fmt(items.sumOf { it.size })}.", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Xóa vĩnh viễn. Android không có thùng rác cho các file này.",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
                note?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(12.dp))
                items.take(6).forEach {
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        FileThumb(it, 28.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(File(it.path).name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(if (it.size == 0L && File(it.path).isDirectory) "Trống" else ctx.fmt(it.size), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (items.size > 6) {
                    Text("…và ${items.size - 6} mục khác", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Text("Xóa")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
    )
}

private sealed interface UpdateStep {
    data object Offer : UpdateStep
    data class Downloading(val progress: Float) : UpdateStep
    data class Ready(val apk: File) : UpdateStep
    data class Failed(val message: String) : UpdateStep
}

private const val APK_MIME = "application/vnd.android.package-archive"

/** Downloads the update into cache/updates and checks it is a newer Purge before it is offered for install. */
private suspend fun fetchUpdate(ctx: Context, u: Update, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
    val dir = File(ctx.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
    val apk = File(dir, "purge-${u.version}.apk")
    Updater.download(u.apkUrl, apk, onProgress)
    val info = ctx.packageManager.getPackageArchiveInfo(apk.path, 0)
    check(info?.packageName == ctx.packageName) { "file tải về không phải bản cập nhật của Purge" }
    check(Updater.isNewer(info?.versionName ?: "0", BuildConfig.VERSION_NAME)) { "the file is not newer than this version" }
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
            runCatching { launchInstaller(ctx, apk) }.onFailure { step = UpdateStep.Failed("máy không có trình cài đặt") }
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
                    step = UpdateStep.Failed(it.message ?: "tải về thất bại")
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
                        Text("Đã có phiên bản ${u.version}", Modifier.weight(1f), color = onColor, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = dismiss) { Text("Để sau") }
                        Button(onClick = ::start) { Text("Cập nhật") }
                    }
                    is UpdateStep.Downloading -> Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        val p by animateFloatAsState(s.progress, label = "download")
                        Text("Đang tải ${u.version}… ${(p * 100).toInt()}%", color = onColor, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
                    }
                    is UpdateStep.Ready -> {
                        Text(
                            if (awaitingPermission) "Cho phép Purge cài ứng dụng, rồi quay lại" else "Phiên bản ${u.version} đã sẵn sàng",
                            Modifier.weight(1f), color = onColor, style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(onClick = { install(s.apk) }) { Text("Cài đặt") }
                    }
                    is UpdateStep.Failed -> {
                        Text("Cập nhật thất bại: ${s.message}", Modifier.weight(1f), color = onColor, style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.apkUrl))) }
                        }) { Text("Trình duyệt") }
                        Button(onClick = ::start) { Text("Thử lại") }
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
            "Cho phép truy cập file", style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Purge cần quyền \u201cTruy cập mọi tệp\u201d để tìm file rác, file lớn và file trùng.",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        Bullet(Icons.Outlined.Search, "Quét mọi thư mục trên máy, kể cả thẻ nhớ và thư mục ẩn")
        Bullet(Icons.Outlined.Shield, "Không bao giờ mở Android/data, Android/obb (dữ liệu riêng của app khác)")
        Bullet(Icons.Outlined.TaskAlt, "Không xóa gì cho tới khi bạn xem lại và xác nhận")
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Cấp quyền") }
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
