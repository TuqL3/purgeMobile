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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// ---------- Category presentation ----------

val Category.icon: ImageVector
    get() = when (this) {
        Category.JUNK -> Icons.Outlined.CleaningServices
        Category.EMPTY_FOLDERS -> Icons.Outlined.Folder
        Category.APKS -> Icons.Outlined.Android
        Category.OLD_DOWNLOADS -> Icons.Outlined.Download
        Category.DUPLICATES -> Icons.Outlined.ContentCopy
        Category.LARGE -> Icons.Outlined.SdStorage
    }

val Category.accent: Color
    get() = when (this) {
        Category.JUNK -> Color(0xFF1E88E5)
        Category.EMPTY_FOLDERS -> Color(0xFF8D6E63)
        Category.APKS -> Color(0xFF43A047)
        Category.OLD_DOWNLOADS -> Color(0xFF5E35B1)
        Category.DUPLICATES -> Color(0xFFF4511E)
        Category.LARGE -> Color(0xFFD81B60)
    }

val Category.blurb: String
    get() = when (this) {
        Category.JUNK -> "Gallery thumbnail caches, unfinished downloads, temp and log files."
        Category.EMPTY_FOLDERS -> "Folders with nothing inside, often left by apps you removed."
        Category.APKS -> "Installer files. Apps stay installed if you delete these."
        Category.OLD_DOWNLOADS -> "Files in Download you have not touched for over 90 days."
        Category.DUPLICATES -> "Identical copies. The oldest copy is kept and not listed."
        Category.LARGE -> "Your own files over 100 MB, such as videos and archives."
    }

/** Every rule in a category gives the same label; see Rules.classify. */
val Category.safety: Safety
    get() = if (this == Category.JUNK || this == Category.EMPTY_FOLDERS) Safety.SAFE else Safety.CHECK

val Safety.explain: String
    get() = when (this) {
        Safety.SAFE -> "Rebuilt automatically or no longer used. Nothing personal is lost."
        Safety.CHECK -> "These are your files. Look before you delete: deletion is permanent."
    }

fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

private fun ago(time: Long): CharSequence =
    if (System.currentTimeMillis() - time < DateUtils.MINUTE_IN_MILLIS) "just now" else DateUtils.getRelativeTimeSpanString(time)

// ---------- Shared components ----------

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

@Composable
fun HomeScreen(state: CleanerState, list: LazyListState, open: (Screen) -> Unit, cleanSafe: () -> Unit, rescan: () -> Unit) {
    val safe = state.found.filter { it.verdict.safety == Safety.SAFE }
    LazyColumn(state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.padding(start = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Purge", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Free up space, safely", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalIconButton(onClick = rescan, enabled = !state.scanning) { Icon(Icons.Outlined.Refresh, contentDescription = "Rescan") }
            }
        }
        item { StorageCard(state) }
        item { CleanCard(state, safe, cleanSafe) }
        item {
            Text(
                "Review by category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        }
        items(Category.entries.toList()) { c ->
            val list = state.inCategory(c)
            val value = if (c == Category.EMPTY_FOLDERS) "${list.size}" else LocalContext.current.fmt(list.sumOf { it.size })
            val unit = if (c == Category.EMPTY_FOLDERS) "folders" else plural(list.size, "item")
            NavCard(c.icon, c.accent, c.title, c.blurb, c.safety, if (state.scanning && list.isEmpty()) "…" else value, unit) {
                open(Screen.Files(c))
            }
        }
        item {
            NavCard(
                Icons.Outlined.Apps, MaterialTheme.colorScheme.primary, "Apps",
                "See which apps use the most space, clear caches or uninstall.", null, "", "",
            ) { open(Screen.Apps) }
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
                    Text("${used * 100 / total}%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("used", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Legend(MaterialTheme.colorScheme.primary, "Used", ctx.fmt(used - review))
                Legend(reviewColor, "Found to review", ctx.fmt(review))
                Legend(MaterialTheme.colorScheme.surfaceVariant, "Free", ctx.fmt(free))
                Text("${ctx.fmt(total)} total", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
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

@Composable
fun CleanCard(state: CleanerState, safe: List<Item>, cleanSafe: () -> Unit) {
    val ctx = LocalContext.current
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            when {
                state.scanning -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Scanning your storage…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("%,d files checked".format(state.scannedFiles), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)))
                }
                safe.isEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.TaskAlt, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("Nothing safe to clean", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Your phone is tidy. Check the categories below for files you may not need.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = Safety.SAFE.color())
                        Spacer(Modifier.width(6.dp))
                        Text("Safe to clean", style = MaterialTheme.typography.labelLarge)
                    }
                    Text(ctx.fmt(safe.sumOf { it.size }), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${plural(safe.size, "item")}: thumbnail caches, temp files and empty folders. Nothing personal.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = cleanSafe, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Icon(Icons.Outlined.DeleteSweep, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Clean safe items", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun NavCard(
    icon: ImageVector, tint: Color, title: String, blurb: String, safety: Safety?,
    value: String, unit: String, onClick: () -> Unit,
) {
    Card(onClick = onClick, shape = RoundedCornerShape(20.dp), colors = whiteCard()) {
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
            if (value.isNotEmpty()) {
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(unit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------- Category detail ----------

@Composable
fun FilesScreen(state: CleanerState, c: Category, back: () -> Unit, delete: (List<Item>) -> Unit) {
    val ctx = LocalContext.current
    val all = state.inCategory(c).sortedByDescending { it.size }
    val sel = all.filter { it.path in state.selected }
    val allSelected = all.isNotEmpty() && sel.size == all.size
    Column(Modifier.fillMaxSize()) {
        TopBar(c.title, "${plural(all.size, "item")} · ${ctx.fmt(all.sumOf { it.size })}", back)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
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
            if (all.isNotEmpty()) item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Largest first", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(start = 4.dp))
                    TextButton(onClick = {
                        val paths = all.map { it.path }.toSet()
                        state.selected = if (allSelected) state.selected - paths else state.selected + paths
                    }) { Text(if (allSelected) "Deselect all" else "Select all") }
                }
            }
            if (all.isEmpty()) item { EmptyState(state.scanning) }
            items(all, key = { it.path }) { item ->
                FileRow(item, item.path in state.selected, state.root) { state.toggle(item.path) }
            }
        }
        if (sel.isNotEmpty()) {
            Surface(tonalElevation = 3.dp, shadowElevation = 12.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${sel.size} selected", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(ctx.fmt(sel.sumOf { it.size }), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            CircularProgressIndicator()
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
fun FileRow(item: Item, checked: Boolean, root: File, toggle: () -> Unit) {
    val ctx = LocalContext.current
    val f = File(item.path)
    val folder = f.parent.orEmpty().removePrefix(root.path).trimStart('/').ifEmpty { "Internal storage" }
    val colors = if (checked) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else whiteCard()
    Card(onClick = toggle, shape = RoundedCornerShape(16.dp), colors = colors) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FileThumb(item)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(f.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

private val ApplicationInfo.isSystem get() = (flags and ApplicationInfo.FLAG_SYSTEM) != 0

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
            items(list, key = { it.pkg }) { a -> AppRow(a, usage, maxTotal) }
        }
    }
}

@Composable
private fun AppRow(a: AppInfo, usage: Boolean, maxTotal: Long) {
    val ctx = LocalContext.current
    Card(shape = RoundedCornerShape(16.dp), colors = whiteCard()) {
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
                    LinearProgressIndicator(
                        progress = { a.total.toFloat() / maxTotal },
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
