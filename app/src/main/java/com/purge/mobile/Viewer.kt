package com.purge.mobile

import android.graphics.Bitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.widget.VideoView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import kotlin.math.max

enum class PreviewKind { IMAGE, VIDEO, AUDIO, PDF, TEXT, NONE }

private val TEXT_EXT = setOf(
    "txt", "log", "csv", "json", "xml", "md", "html", "htm", "ini", "cfg", "conf", "yaml", "yml", "properties", "srt", "vtt",
)

/** What the in-app viewer can show, from the file name. Thumbnail cache files are images without an extension. */
fun previewKindOf(path: String, isDirectory: Boolean = false): PreviewKind {
    if (isDirectory) return PreviewKind.NONE
    val name = path.substringAfterLast('/')
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        name.startsWith(".thumbdata") -> PreviewKind.NONE // packed cache, not a single image
        ext in IMAGE_EXT -> PreviewKind.IMAGE
        "/.thumbnails/" in path -> PreviewKind.IMAGE
        ext in VIDEO_EXT -> PreviewKind.VIDEO
        ext in AUDIO_EXT -> PreviewKind.AUDIO
        ext == "pdf" -> PreviewKind.PDF
        ext in TEXT_EXT -> PreviewKind.TEXT
        else -> PreviewKind.NONE
    }
}

/** First [maxChars] characters of a text file, and whether it was cut short. */
fun readHead(file: File, maxChars: Int): Pair<String, Boolean> =
    file.reader().use { r ->
        val buf = CharArray(maxChars)
        var n = 0
        while (n < maxChars) {
            val read = r.read(buf, n, maxChars - n)
            if (read < 0) break
            n += read
        }
        String(buf, 0, n) to (n == maxChars && r.read() >= 0)
    }

/** Full-screen, in-app preview. Dark chrome so photos and videos read well. */
@Composable
fun FileViewer(item: Item, selected: Boolean, selectable: Boolean, toggle: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val f = File(item.path)
    val kind = previewKindOf(item.path, f.isDirectory)
    BackHandler(onBack = onClose)
    // Light status bar icons on the black background; restore the previous look on close.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? android.app.Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val was = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { if (was != null) bars.isAppearanceLightStatusBars = was }
    }
    // Empty tap detector: touches stop here instead of reaching the screen underneath.
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp).navigationBarsPadding()) {
                when (kind) {
                    PreviewKind.IMAGE -> ImageViewer(item.path)
                    PreviewKind.VIDEO -> VideoViewer(item.path)
                    PreviewKind.AUDIO -> AudioViewer(item)
                    PreviewKind.PDF -> PdfViewer(item.path)
                    PreviewKind.TEXT -> TextViewer(item.path)
                    PreviewKind.NONE -> NoPreview(item)
                }
            }
            // Top bar over the content.
            Row(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.common_close), tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(displayName(f.name), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (f.isDirectory) stringResource(R.string.viewer_empty_folder) else ctx.fmt(item.size), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                }
                if (!f.isDirectory) {
                    IconButton(onClick = { if (!openFile(ctx, item.path)) android.widget.Toast.makeText(ctx, ctx.getString(R.string.viewer_no_app), android.widget.Toast.LENGTH_SHORT).show() }) {
                        Icon(Icons.Outlined.OpenInNew, stringResource(R.string.viewer_open_with), tint = Color.White)
                    }
                }
                // Decide while looking: select or unselect for deletion from here (listed files only).
                if (selectable) FilledIconButton(
                    onClick = toggle,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (selected) Safety.SAFE.color() else Color.White.copy(alpha = 0.15f),
                        contentColor = Color.White,
                    ),
                ) { Icon(if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Delete, stringResource(if (selected) R.string.viewer_selected else R.string.viewer_select)) }
            }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator(color = Color.White) }

@Composable
private fun CannotShow(message: String) = Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(56.dp), tint = Color.White.copy(alpha = 0.7f))
    Spacer(Modifier.height(12.dp))
    Text(message, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge)
}

// ---------- Image: pinch to zoom, drag to pan, double tap to toggle zoom ----------

@Composable
private fun ImageViewer(path: String) {
    val maxPx = with(LocalDensity.current) { 2048.dp.toPx().toInt().coerceAtMost(4096) }
    val state by produceState<Result<ImageBitmap>?>(null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
                    val longest = max(info.size.width, info.size.height)
                    if (longest > maxPx) decoder.setTargetSampleSize(longest / maxPx + 1)
                }.asImageBitmap()
            }
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val shown by animateFloatAsState(scale, label = "zoom")
    when (val r = state) {
        null -> Loading()
        else -> r.fold(
            onSuccess = { bmp ->
                Image(
                    bmp, null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 6f)
                                offset = if (scale == 1f) Offset.Zero else offset + pan
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = {
                                scale = if (scale > 1f) 1f else 2.5f
                                offset = Offset.Zero
                            })
                        }
                        .graphicsLayer { scaleX = shown; scaleY = shown; translationX = offset.x; translationY = offset.y },
                )
            },
            onFailure = { CannotShow(stringResource(R.string.viewer_err_image)) },
        )
    }
}

// ---------- Video and audio ----------

private fun time(ms: Int): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** Play/pause, elapsed time, seek bar. Polls the player because neither player reports position changes. */
@Composable
private fun PlayerControls(isPlaying: () -> Boolean, position: () -> Int, duration: Int, onPlayPause: () -> Unit, onSeek: (Int) -> Unit) {
    var pos by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            if (dragging == null) pos = position()
            playing = isPlaying()
            delay(200)
        }
    }
    Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPlayPause) {
            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, stringResource(if (playing) R.string.viewer_pause else R.string.viewer_play), tint = Color.White)
        }
        Text(time(pos), color = Color.White, style = MaterialTheme.typography.labelMedium)
        Slider(
            value = dragging ?: pos.toFloat(),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeek(it.toInt()) }
                dragging = null
            },
            valueRange = 0f..max(duration, 1).toFloat(),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text(time(duration), color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun VideoViewer(path: String) {
    var view by remember { mutableStateOf<VideoView?>(null) }
    var duration by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    if (failed) {
        CannotShow(stringResource(R.string.viewer_err_video))
        return
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { c ->
                VideoView(c).apply {
                    setVideoPath(path)
                    setOnPreparedListener {
                        duration = it.duration
                        start()
                    }
                    setOnErrorListener { _, _, _ ->
                        failed = true
                        true
                    }
                    view = this
                }
            },
            onRelease = { it.stopPlayback() },
            modifier = Modifier.align(Alignment.Center),
        )
        Box(Modifier.align(Alignment.BottomCenter)) {
            PlayerControls(
                isPlaying = { view?.isPlaying == true },
                position = { view?.currentPosition ?: 0 },
                duration = duration,
                onPlayPause = { view?.let { if (it.isPlaying) it.pause() else it.start() } },
                onSeek = { view?.seekTo(it) },
            )
        }
    }
}

@Composable
private fun AudioViewer(item: Item) {
    val player = remember { MediaPlayer() }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(item.path) {
        runCatching {
            player.setDataSource(item.path)
            player.setOnPreparedListener {
                ready = true
                it.start()
            }
            player.setOnErrorListener { _, _, _ ->
                failed = true
                true
            }
            player.prepareAsync()
        }.onFailure { failed = true }
        onDispose { player.release() }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        LargePreview(item, Modifier.padding(32.dp).fillMaxWidth().aspectRatio(1f))
        if (failed) {
            Text(stringResource(R.string.viewer_err_audio), color = Color.White.copy(alpha = 0.8f))
        } else {
            PlayerControls(
                // MediaPlayer throws if asked before it is prepared.
                isPlaying = { ready && runCatching { player.isPlaying }.getOrDefault(false) },
                position = { if (ready) runCatching { player.currentPosition }.getOrDefault(0) else 0 },
                duration = if (ready) player.duration else 0,
                onPlayPause = { if (ready) { if (player.isPlaying) player.pause() else player.start() } },
                onSeek = { if (ready) player.seekTo(it) },
            )
        }
    }
}

// ---------- PDF: pages rendered on demand as they scroll into view ----------

private class PdfDoc(path: String) : Closeable {
    private val fd = ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    val mutex = Mutex() // PdfRenderer renders one page at a time
    val pageCount = renderer.pageCount

    suspend fun render(index: Int, width: Int): ImageBitmap = mutex.withLock {
        withContext(Dispatchers.IO) {
            renderer.openPage(index).use { page ->
                val bmp = Bitmap.createBitmap(width, width * page.height / page.width, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp.asImageBitmap()
            }
        }
    }

    override fun close() {
        renderer.close()
        fd.close()
    }
}

@Composable
private fun PdfViewer(path: String) {
    val doc by produceState<Result<PdfDoc>?>(null, path) { value = withContext(Dispatchers.IO) { runCatching { PdfDoc(path) } } }
    DisposableEffect(doc) {
        val d = doc?.getOrNull()
        onDispose {
            // Close only after any page still rendering has finished.
            if (d != null) CoroutineScope(Dispatchers.IO).launch { d.mutex.withLock { d.close() } }
        }
    }
    when (val r = doc) {
        null -> Loading()
        else -> r.fold(
            onSuccess = { d ->
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val widthPx = with(LocalDensity.current) { maxWidth.toPx().toInt() }
                    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(d.pageCount) { i ->
                            val page by produceState<ImageBitmap?>(null, i) { value = runCatching { d.render(i, widthPx) }.getOrNull() }
                            val p = page
                            if (p != null) {
                                Image(p, stringResource(R.string.viewer_page, i + 1), Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.FillWidth)
                            } else {
                                Box(Modifier.fillMaxWidth().aspectRatio(0.707f).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                                    LoadingIndicator(color = Color.White)
                                }
                            }
                        }
                        item { Text(pluralStringResource(R.plurals.viewer_pages, d.pageCount, d.pageCount), color = Color.White.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth().padding(8.dp)) }
                    }
                }
            },
            onFailure = { CannotShow(stringResource(R.string.viewer_err_pdf)) },
        )
    }
}

// ---------- Text and logs ----------

private const val TEXT_LIMIT = 200_000

@Composable
private fun TextViewer(path: String) {
    val text by produceState<Result<Pair<String, Boolean>>?>(null, path) {
        value = withContext(Dispatchers.IO) { runCatching { readHead(File(path), TEXT_LIMIT) } }
    }
    when (val r = text) {
        null -> Loading()
        else -> r.fold(
            onSuccess = { (body, cut) ->
                Column(Modifier.fillMaxSize().background(Color(0xFF111614))) {
                    if (cut) Text(stringResource(R.string.viewer_truncated, TEXT_LIMIT / 1000), color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(12.dp))
                    SelectionContainer {
                        Text(
                            body.ifEmpty { stringResource(R.string.viewer_empty_file) },
                            color = Color(0xFFDEE4E1), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(12.dp),
                        )
                    }
                }
            },
            onFailure = { CannotShow(stringResource(R.string.viewer_err_text)) },
        )
    }
}

@Composable
private fun NoPreview(item: Item) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        LargePreview(item, Modifier.size(160.dp))
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.viewer_no_preview), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(mimeOf(item.path) ?: stringResource(R.string.viewer_unknown_type), color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
        if (!File(item.path).isDirectory) {
            Spacer(Modifier.height(20.dp))
            FilledTonalButton(onClick = { openFile(ctx, item.path) }) {
                Icon(Icons.Outlined.OpenInNew, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.viewer_open_with))
            }
        }
    }
}
