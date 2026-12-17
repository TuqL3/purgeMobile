package com.purge.mobile

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

// ---------- Category presentation ----------

val Category.icon: ImageVector
    get() = when (this) {
        Category.JUNK -> Icons.Outlined.CleaningServices
        Category.EMPTY_FOLDERS -> Icons.Outlined.Folder
        Category.TRASH -> Icons.Outlined.RestoreFromTrash
        Category.APKS -> Icons.Outlined.Android
        Category.OLD_DOWNLOADS -> Icons.Outlined.Download
        Category.DUPLICATES -> Icons.Outlined.ContentCopy
        Category.LARGE -> Icons.Outlined.SdStorage
    }

val Category.accent: Color
    get() = when (this) {
        Category.JUNK -> Color(0xFF1E88E5)
        Category.EMPTY_FOLDERS -> Color(0xFF8D6E63)
        Category.TRASH -> Color(0xFF546E7A)
        Category.APKS -> Color(0xFF43A047)
        Category.OLD_DOWNLOADS -> Color(0xFF5E35B1)
        Category.DUPLICATES -> Color(0xFFF4511E)
        Category.LARGE -> Color(0xFFD81B60)
    }

val Category.blurb: String
    get() = when (this) {
        Category.JUNK -> "Thumbnail caches, unfinished downloads and saves, temp and log files."
        Category.EMPTY_FOLDERS -> "Folders with nothing inside, often left by apps you removed."
        Category.TRASH -> "Photos and videos you deleted in the gallery. Android removes them within 30 days."
        Category.APKS -> "Installer files. Apps stay installed if you delete these."
        Category.OLD_DOWNLOADS -> "Files in Download you have not touched for over 90 days."
        Category.DUPLICATES -> "Identical copies, including in WhatsApp and Telegram. The oldest copy is kept."
        Category.LARGE -> "Your own files over 50 MB, such as videos and archives."
    }

/** Every rule in a category gives the same label; see Rules.classify. */
val Category.safety: Safety
    get() = if (this == Category.JUNK || this == Category.EMPTY_FOLDERS) Safety.SAFE else Safety.CHECK

val Safety.explain: String
    get() = when (this) {
        Safety.SAFE -> "Rebuilt automatically or no longer used. Nothing personal is lost."
        Safety.CHECK -> "These are your files. Tap one to preview it before you delete: deletion is permanent."
    }

fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

private fun ago(time: Long): CharSequence =
    if (System.currentTimeMillis() - time < DateUtils.MINUTE_IN_MILLIS) "just now" else DateUtils.getRelativeTimeSpanString(time)

// ---------- Shared components ----------

/** Press feedback: cards sink slightly while touched. */
@Composable
fun rememberPress(): Pair<MutableInteractionSource, Float> {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "press")
    return source to scale
}

/** Fade + rise in, staggered by [index]; only when [play] (the first time Home is shown). */
@Composable
fun Modifier.entrance(index: Int, play: Boolean): Modifier {
    val p = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (play) {
            delay(index * 55L)
            p.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        }
    }
    return graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * 36.dp.toPx()
    }
}

/** Byte count that rolls to its new value instead of jumping. */
@Composable
fun AnimatedBytes(bytes: Long, style: TextStyle, fontWeight: FontWeight? = FontWeight.Bold, color: Color = Color.Unspecified) {
    val ctx = LocalContext.current
    val v by animateFloatAsState(bytes.toFloat(), tween(700, easing = FastOutSlowInEasing), label = "bytes")
    Text(ctx.fmt(v.toLong()), style = style, fontWeight = fontWeight, color = color)
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, size: Int = 48) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 3.4f).dp)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.55f).dp)) }
}

@Composable
fun SafetyPill(s: Safety) {
    val c = s.color()
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.13f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (s == Safety.SAFE) Icons.Filled.CheckCircle else Icons.Filled.Visibility, null, Modifier.size(12.dp), tint = c)
        Spacer(Modifier.width(4.dp))
        Text(if (s == Safety.SAFE) "Safe" else "Check first", style = MaterialTheme.typography.labelSmall, color = c, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun TopBar(title: String, subtitle: String?, back: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun whiteCard() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)

// ---------- Home ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(state: CleanerState, list: LazyListState, open: (Screen) -> Unit, cleanSafe: () -> Unit, rescan: () -> Unit) {
    val safe = state.found.filter { it.verdict.safety == Safety.SAFE }
    val intro = !state.introDone
    LaunchedEffect(Unit) {
        delay(900)
        state.introDone = true
    }
    // Pull down to scan again.
    PullToRefreshBox(isRefreshing = state.scanning, onRefresh = rescan, modifier = Modifier.fillMaxSize()) {
        LazyColumn(state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            item {
                Row(Modifier.padding(start = 4.dp, bottom = 4.dp).entrance(0, intro), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Purge", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Free up space, safely", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = rescan, enabled = !state.scanning) { Icon(Icons.Outlined.Refresh, contentDescription = "Scan again") }
                }
            }
            item { Box(Modifier.entrance(1, intro)) { StorageCard(state) } }
            item { Box(Modifier.entrance(2, intro)) { CleanCard(state, safe, cleanSafe) } }
            item {
                Text(
                    "Review by category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp).entrance(3, intro),
                )
            }
            itemsIndexed(Category.entries.toList(), key = { _, c -> c.name }) { i, c ->
                val items = state.inCategory(c)
                Box(Modifier.entrance(4 + i, intro)) {
                    NavCard(
                        c.icon, c.accent, c.title, c.blurb, c.safety,
                        bytes = if (c == Category.EMPTY_FOLDERS) null else items.sumOf { it.size },
                        unit = if (c == Category.EMPTY_FOLDERS) plural(items.size, "folder") else plural(items.size, "item"),
                        loading = state.scanning && items.isEmpty(),
                    ) { open(Screen.Files(c)) }
                }
            }
            item {
                Box(Modifier.entrance(4 + Category.entries.size, intro)) {
                    NavCard(
                        Icons.Outlined.Apps, MaterialTheme.colorScheme.primary, "Apps",
                        "See which apps use the most space, clear caches or uninstall.", null, null, "", false,
                    ) { open(Screen.Apps) }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Shield, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Purge never opens Android/data, Android/obb or hidden app folders, and deletes nothing until you confirm.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun StorageCard(state: CleanerState) {
    val ctx = LocalContext.current
    val stat = remember(state.found) { StatFs(state.root.path) }
    val total = stat.totalBytes
    val free = stat.availableBytes
    val used = total - free
    val review = state.found.sumOf { it.size }.coerceAtMost(used)
    val reviewColor = Color(0xFFFFA000)
    Card(shape = RoundedCornerShape(24.dp), colors = whiteCard()) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            StorageRing(used.toFloat() / total, review.toFloat() / total, reviewColor, Modifier.size(124.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val pct by animateFloatAsState(used * 100f / total, tween(900), label = "pct")
                    Text("${pct.toInt()}%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("used", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Legend(MaterialTheme.colorScheme.primary, "Used", used - review)
                Legend(reviewColor, "Found to review", review)
                Legend(MaterialTheme.colorScheme.surfaceVariant, "Free", free)
                Text("${ctx.fmt(total)} total", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, bytes: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        AnimatedBytes(bytes, MaterialTheme.typography.bodySmall, FontWeight.SemiBold)
    }
}

/** Ring: used space in primary, the part found to review in amber, free space as the track. */
@Composable
fun StorageRing(used: Float, review: Float, reviewColor: Color, modifier: Modifier, center: @Composable () -> Unit) {
    val usedAnim by animateFloatAsState(used, tween(900), label = "used")
    val reviewAnim by animateFloatAsState(review, tween(900), label = "review")
    val track = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Butt)
            val inset = stroke.width / 2
            val topLeft = Offset(inset, inset)
            val arc = Size(size.width - stroke.width, size.height - stroke.width)
            drawArc(track, -90f, 360f, false, topLeft, arc, style = stroke)
            val usedSweep = 360f * (usedAnim - reviewAnim).coerceAtLeast(0f)
            drawArc(primary, -90f, usedSweep, false, topLeft, arc, style = stroke)
            drawArc(reviewColor, -90f + usedSweep, 360f * reviewAnim, false, topLeft, arc, style = stroke)
        }
        center()
    }
}

private enum class Phase { SCANNING, READY, FREED, TIDY }

@Composable
fun CleanCard(state: CleanerState, safe: List<Item>, cleanSafe: () -> Unit) {
    val phase = when {
        state.scanning -> Phase.SCANNING
        safe.isNotEmpty() -> Phase.READY
        state.lastFreed > 0 -> Phase.FREED
        else -> Phase.TIDY
    }
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        AnimatedContent(
            phase,
            transitionSpec = { (fadeIn(tween(300, 120)) + scaleIn(initialScale = 0.96f)) togetherWith fadeOut(tween(150)) using SizeTransform(clip = false) },
            label = "clean",
        ) { p ->
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                when (p) {
                    Phase.SCANNING -> Row(verticalAlignment = Alignment.CenterVertically) {
                        RadarScan(Modifier.size(72.dp))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Scanning your storage…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("%,d files checked".format(state.scannedFiles), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                state.scanDir.ifEmpty { "Internal storage" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                            )
                        }
                    }
                    Phase.READY -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = Safety.SAFE.color())
                            Spacer(Modifier.width(6.dp))
                            Text("Safe to clean", style = MaterialTheme.typography.labelLarge)
                        }
                        val bytes = safe.sumOf { it.size }
                        // Only empty folders left: a count says more than "0 B".
                        if (bytes > 0) AnimatedBytes(bytes, MaterialTheme.typography.displaySmall)
                        else Text(plural(safe.size, "item"), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${plural(safe.size, "item")}: caches, temp files and empty folders. Nothing personal.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = cleanSafe, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Icon(Icons.Outlined.DeleteSweep, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Clean safe items", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    Phase.FREED -> Row(verticalAlignment = Alignment.CenterVertically) {
                        BouncyCheck()
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("Freed ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                AnimatedBytes(state.lastFreed, MaterialTheme.typography.titleLarge)
                            }
                            Text("All safe items are gone. Review the categories below for more.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Phase.TIDY -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.TaskAlt, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Nothing safe to clean", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Your phone is tidy. Check the categories below for files you may not need.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

/** Rotating radar sweep with a pulsing ring, shown while scanning. */
@Composable
fun RadarScan(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "radar")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "angle")
    val pulse by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val primary = MaterialTheme.colorScheme.primary
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(primary.copy(alpha = 0.12f), radius = size.minDimension / 2 * pulse)
            drawCircle(primary.copy(alpha = 0.25f), radius = size.minDimension / 2, style = Stroke(1.5.dp.toPx()))
        }
        Canvas(Modifier.fillMaxSize().rotate(angle)) {
            drawArc(
                Brush.sweepGradient(listOf(Color.Transparent, primary.copy(alpha = 0.55f))),
                startAngle = 0f, sweepAngle = 90f, useCenter = true,
            )
        }
        Icon(Icons.Outlined.Search, null, tint = primary, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun BouncyCheck() {
    val s = remember { Animatable(0f) }
    LaunchedEffect(Unit) { s.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) }
    Icon(
        Icons.Filled.CheckCircle, null, tint = Safety.SAFE.color(),
        modifier = Modifier.size(48.dp).graphicsLayer { scaleX = s.value; scaleY = s.value },
    )
}

@Composable
fun NavCard(
    icon: ImageVector, tint: Color, title: String, blurb: String, safety: Safety?,
    bytes: Long?, unit: String, loading: Boolean, onClick: () -> Unit,
) {
    val (source, scale) = rememberPress()
    Card(
        onClick = onClick, interactionSource = source, shape = RoundedCornerShape(20.dp), colors = whiteCard(),
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, tint)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (safety != null) {
                        Spacer(Modifier.width(8.dp))
                        SafetyPill(safety)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    when {
                        loading -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        bytes != null -> AnimatedBytes(bytes, MaterialTheme.typography.titleSmall)
                    }
                    Text(unit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------- Category detail ----------

private enum class Sort(val label: String) { SIZE("Largest"), DATE("Oldest"), NAME("Name") }

@Composable
fun FilesScreen(state: CleanerState, c: Category, back: () -> Unit, delete: (List<Item>) -> Unit, preview: (Item) -> Unit) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var sort by remember { mutableStateOf(Sort.SIZE) }
    val all = state.inCategory(c).let { list ->
        when (sort) {
            Sort.SIZE -> list.sortedByDescending { it.size }
            Sort.DATE -> list.sortedBy { it.modified }
            Sort.NAME -> list.sortedBy { File(it.path).name.lowercase() }
        }
    }
    val sel = all.filter { it.path in state.selected }
    val allSelected = all.isNotEmpty() && sel.size == all.size
    // Keeps the bar's text while it slides away after the last item is deselected or deleted.
    var lastSel by remember { mutableStateOf(sel) }
    if (sel.isNotEmpty()) lastSel = sel

    Column(Modifier.fillMaxSize()) {
        TopBar(c.title, "${plural(all.size, "item")} · ${ctx.fmt(all.sumOf { it.size })}", back)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "info") {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = c.accent.copy(alpha = 0.08f))) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        IconBadge(c.icon, c.accent, 44)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(c.blurb, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            SafetyPill(c.safety)
                            Spacer(Modifier.height(4.dp))
                            Text(c.safety.explain, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (all.isNotEmpty()) item(key = "tools") {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Sort.entries.forEach { s -> FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(s.label) }) }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            val paths = all.map { it.path }.toSet()
                            state.selected = if (allSelected) state.selected - paths else state.selected + paths
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }) { Text(if (allSelected) "None" else "All") }
                    }
                    Row(Modifier.padding(start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.TouchApp, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text("Tap a file to preview it · tick to select", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (all.isEmpty()) item(key = "empty") { EmptyState(state.scanning) }
            items(all, key = { it.path }) { item ->
                FileRow(
                    item, item.path in state.selected, state.root,
                    modifier = Modifier.animateItem(),
                    onOpen = { preview(item) },
                ) {
                    state.toggle(item.path)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
        AnimatedVisibility(
            visible = sel.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            Surface(tonalElevation = 3.dp, shadowElevation = 12.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${lastSel.size} selected", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        AnimatedBytes(lastSel.sumOf { it.size }, MaterialTheme.typography.bodySmall, FontWeight.Normal, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = { delete(sel) }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                        Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(scanning: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (scanning) {
            RadarScan(Modifier.size(96.dp))
            Spacer(Modifier.height(16.dp))
            Text("Scanning…", style = MaterialTheme.typography.bodyLarge)
        } else {
            Icon(Icons.Outlined.TaskAlt, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text("Nothing here", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("No files in this category.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FileRow(item: Item, checked: Boolean, root: File, modifier: Modifier = Modifier, onOpen: () -> Unit, toggle: () -> Unit) {
    val ctx = LocalContext.current
    val f = File(item.path)
    val folder = f.parent.orEmpty().removePrefix(root.path).trimStart('/').ifEmpty { "Internal storage" }
    val bg by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        tween(250), label = "rowBg",
    )
    val (source, scale) = rememberPress()
    Card(
        onClick = onOpen, interactionSource = source, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FileThumb(item)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(displayName(f.name), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "in $folder · ${ago(item.modified)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(item.verdict.reason, style = MaterialTheme.typography.bodySmall, color = item.verdict.safety.color(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(if (f.isDirectory) "Empty" else ctx.fmt(item.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Checkbox(checked, onCheckedChange = { toggle() })
            }
        }
    }
}

/** MediaStore names trashed / pending files ".trashed-<time>-IMG.jpg"; show the original name. */
fun displayName(name: String): String =
    Regex("^\\.(trashed|pending)-\\d+-(.+)$").find(name)?.groupValues?.get(2) ?: name

// ---------- Details sheet ----------

@Composable
fun DetailsSheet(item: Item, selected: Boolean, root: File, toggle: () -> Unit) {
    val ctx = LocalContext.current
    val f = File(item.path)
    val isApk = kindOf(item) == FileKind.APK
    val apk by produceState<ApkInfo?>(null, item.path) {
        if (isApk) value = withContext(Dispatchers.IO) { apkInfo(ctx, item.path) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        LargePreview(item, Modifier.fillMaxWidth().aspectRatio(16f / 10f))
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                displayName(f.name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text(if (f.isDirectory) "Empty" else ctx.fmt(item.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SafetyPill(item.verdict.safety)
            Spacer(Modifier.width(8.dp))
            Text(item.verdict.reason, style = MaterialTheme.typography.bodySmall, color = item.verdict.safety.color())
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        DetailRow("Folder", f.parent.orEmpty().removePrefix(root.path).trimStart('/').ifEmpty { "Internal storage" })
        DetailRow("Modified", DateUtils.formatDateTime(ctx, item.modified, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR))
        if (!f.isDirectory) DetailRow("Type", mimeOf(item.path) ?: f.extension.uppercase().ifEmpty { "Unknown" })
        apk?.let {
            DetailRow("App", "${it.label} ${it.version.orEmpty()}")
            DetailRow(
                "Installed",
                when (val v = it.installedVersion) {
                    null -> "No — this file is the only copy"
                    it.version -> "Yes, same version. Safe to remove the installer"
                    else -> "Yes, version $v"
                },
            )
        }
        item.keep?.let { keep ->
            Spacer(Modifier.height(12.dp))
            Text("Identical to", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Card(shape = RoundedCornerShape(16.dp), colors = whiteCard(), onClick = { if (!openFile(ctx, keep)) noApp(ctx) }) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    FileThumb(item.copy(path = keep, keep = null), 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(File(keep).name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Kept · " + File(keep).parent.orEmpty().removePrefix(root.path).trimStart('/'), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Outlined.OpenInNew, contentDescription = "Open original", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Opening an APK would start an install, so APKs and folders get details only.
            if (!f.isDirectory && !isApk) {
                OutlinedButton(onClick = { if (!openFile(ctx, item.path)) noApp(ctx) }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Icon(Icons.Outlined.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open")
                }
            }
            val selColor by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary, label = "selBtn",
            )
            Button(
                onClick = toggle, modifier = Modifier.weight(1f).height(50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = selColor,
                    contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Delete, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (selected) "Selected" else "Select to delete")
            }
        }
    }
}

private fun noApp(ctx: Context) = Toast.makeText(ctx, "No app on this phone can open this file", Toast.LENGTH_SHORT).show()

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(96.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------- Apps ----------

data class AppInfo(
    val pkg: String, val label: String, val appBytes: Long, val dataBytes: Long, val cacheBytes: Long, val system: Boolean,
) {
    val total get() = appBytes + dataBytes + cacheBytes
}

fun hasUsageAccess(ctx: Context): Boolean =
    ctx.getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
        AppOpsManager.MODE_ALLOWED

private val ApplicationInfo.isSystem get() = (flags and ApplicationInfo.FLAG_SYSTEM) != 0

/** User apps plus preinstalled apps that show in the launcher, largest first. Sizes are 0 until usage access is granted. */
fun loadApps(ctx: Context): List<AppInfo> {
    val pm = ctx.packageManager
    val stats = ctx.getSystemService(StorageStatsManager::class.java)
    val launchable = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.packageName }.toSet()
    return pm.getInstalledApplications(0)
        .filter { it.packageName != ctx.packageName && (!it.isSystem || it.packageName in launchable) }
        .map { ai ->
            val s = runCatching { stats.queryStatsForPackage(ai.storageUuid, ai.packageName, Process.myUserHandle()) }.getOrNull()
            // StorageStats.dataBytes includes the cache; split them for display.
            val cache = s?.cacheBytes ?: 0
            AppInfo(ai.packageName, pm.getApplicationLabel(ai).toString(), s?.appBytes ?: 0, (s?.dataBytes ?: 0) - cache, cache, ai.isSystem)
        }
        .sortedWith(compareByDescending<AppInfo> { it.total }.thenBy { it.label.lowercase() })
}

@Composable
fun AppsScreen(resumes: Int, back: () -> Unit) {
    val ctx = LocalContext.current
    val usage = remember(resumes) { hasUsageAccess(ctx) }
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }
    LaunchedEffect(resumes) { apps = withContext(Dispatchers.IO) { loadApps(ctx) } }
    // Android 11+ only lets the system clear other apps' caches; this opens its confirmation dialog.
    val clearCaches = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    val list = apps.orEmpty()
    val maxTotal = list.maxOfOrNull { it.total }?.coerceAtLeast(1) ?: 1

    Column(Modifier.fillMaxSize()) {
        TopBar("Apps", apps?.let { plural(it.size, "app") + if (usage) " · ${ctx.fmt(it.sumOf { a -> a.total })}" else "" }, back)
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!usage) item {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.BarChart, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(Modifier.width(10.dp))
                            Text("See how much space each app uses", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Allow usage access so Purge can read app, data and cache sizes. Nothing leaves your phone.", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text("Allow usage access") }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(20.dp), colors = whiteCard()) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Outlined.CleaningServices, Category.JUNK.accent, 44)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("App caches", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (usage) "${ctx.fmt(list.sumOf { it.cacheBytes })} across all apps. Android clears them after you confirm."
                                else "Android clears every app's cache after you confirm.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = {
                            runCatching { clearCaches.launch(Intent(StorageManager.ACTION_CLEAR_APP_CACHE)) }
                                .onFailure { Toast.makeText(ctx, "This device does not offer clearing all caches", Toast.LENGTH_LONG).show() }
                        }) { Text("Clear") }
                    }
                }
            }
            if (apps == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            items(list, key = { it.pkg }) { a -> AppRow(a, usage, maxTotal, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun AppRow(a: AppInfo, usage: Boolean, maxTotal: Long, modifier: Modifier) {
    val ctx = LocalContext.current
    Card(shape = RoundedCornerShape(16.dp), colors = whiteCard(), modifier = modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(a.pkg)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(a.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (usage) Text(ctx.fmt(a.total), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                if (usage) {
                    Spacer(Modifier.height(6.dp))
                    val p by animateFloatAsState(a.total.toFloat() / maxTotal, tween(800, easing = FastOutSlowInEasing), label = "appBar")
                    LinearProgressIndicator(
                        progress = { p },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                        drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "App ${ctx.fmt(a.appBytes)} · Data ${ctx.fmt(a.dataBytes)} · Cache ${ctx.fmt(a.cacheBytes)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(if (a.system) "Preinstalled" else a.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
            }) { Icon(Icons.Outlined.Info, contentDescription = "App info") }
            // Preinstalled apps cannot be uninstalled; their Info screen offers Disable / Uninstall updates.
            if (!a.system) IconButton(onClick = {
                ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")))
            }) { Icon(Icons.Outlined.Delete, contentDescription = "Uninstall", tint = MaterialTheme.colorScheme.error) }
        }
    }
}
