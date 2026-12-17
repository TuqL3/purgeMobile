package com.purge.mobile

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
        setContent {
            MaterialTheme {
                Scaffold { pad -> Box(Modifier.padding(pad)) { App(resumes) } }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }
}

private fun Context.fmt(bytes: Long): String = Formatter.formatShortFileSize(this, bytes)

private val TABS = Category.entries.map { it.title } + "Apps"

@Composable
fun App(resumes: Int) {
    val ctx = LocalContext.current
    val allFiles = remember(resumes) { Environment.isExternalStorageManager() }
    if (allFiles) {
        Cleaner(resumes)
        return
    }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Purge needs \"All files access\"", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "It scans shared storage for junk, large and duplicate files. Nothing is deleted " +
                "without your confirmation. Android/data, Android/obb and hidden app folders are never touched."
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
            )
        }) { Text("Grant access") }
    }
}

@Composable
fun Cleaner(resumes: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val root = remember { Environment.getExternalStorageDirectory() }
    var found by remember { mutableStateOf(emptyList<Item>()) }
    var scanning by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var tab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf<Safety?>(null) }
    var confirm by remember { mutableStateOf(false) }

    fun scan() = scope.launch {
        scanning = true
        selected = emptySet()
        found = withContext(Dispatchers.IO) { Scanner(root).scan { progress = it } }
        scanning = false
    }
    LaunchedEffect(Unit) { scan() }

    Column(Modifier.fillMaxSize()) {
        Overview(root, found)
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            TABS.forEachIndexed { i, title ->
                val count = Category.entries.getOrNull(i)?.let { c -> found.count { it.verdict.category == c } }
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(if (count == null) title else "$title ($count)") })
            }
        }
        val cat = Category.entries.getOrNull(tab)
        if (cat == null) {
            AppsTab(resumes)
        } else {
            Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "All", Safety.SAFE to Safety.SAFE.label, Safety.CHECK to Safety.CHECK.label).forEach { (s, label) ->
                    FilterChip(selected = filter == s, onClick = { filter = s }, label = { Text(label) })
                }
            }
            if (scanning) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    "Scanning $progress", Modifier.padding(horizontal = 8.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                )
            }
            val shown = found
                .filter { it.verdict.category == cat && (filter == null || it.verdict.safety == filter) }
                .sortedByDescending { it.size }
            LazyColumn(Modifier.weight(1f)) {
                if (shown.isEmpty() && !scanning) item { Text("Nothing here.", Modifier.padding(16.dp)) }
                items(shown, key = { it.path }) { item ->
                    ItemRow(item, item.path in selected, root) {
                        selected = if (item.path in selected) selected - item.path else selected + item.path
                    }
                }
            }
            val sel = found.filter { it.path in selected }
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scan() }, enabled = !scanning) { Text("Rescan") }
                OutlinedButton(
                    onClick = { selected = found.filter { it.verdict.safety == Safety.SAFE }.map { it.path }.toSet() },
                    enabled = !scanning,
                ) { Text("Select safe") }
                Button(onClick = { confirm = true }, enabled = sel.isNotEmpty() && !scanning) {
                    Text("Clean ${sel.size} · ${ctx.fmt(sel.sumOf { it.size })}")
                }
            }
            if (confirm) {
                AlertDialog(
                    onDismissRequest = { confirm = false },
                    title = { Text("Delete ${sel.size} items (${ctx.fmt(sel.sumOf { it.size })})?") },
                    text = {
                        Column {
                            Text("Files are deleted permanently. Android has no trash for them.")
                            Spacer(Modifier.height(8.dp))
                            sel.take(15).forEach {
                                Text(
                                    it.path.removePrefix(root.path + "/"), maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (sel.size > 15) Text("…and ${sel.size - 15} more", style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            confirm = false
                            scope.launch {
                                val (n, bytes) = withContext(Dispatchers.IO) { Scanner(root).delete(sel) }
                                // Let the gallery / MediaStore forget deleted files.
                                MediaScannerConnection.scanFile(ctx, sel.map { it.path }.toTypedArray(), null, null)
                                found = withContext(Dispatchers.IO) { found.filter { File(it.path).exists() } }
                                selected = emptySet()
                                val skipped = if (n < sel.size) ", skipped ${sel.size - n}" else ""
                                Toast.makeText(ctx, "Deleted $n, freed ${ctx.fmt(bytes)}$skipped", Toast.LENGTH_LONG).show()
                            }
                        }) { Text("Delete") }
                    },
                    dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
                )
            }
        }
    }
}

@Composable
fun Overview(root: File, found: List<Item>) {
    val ctx = LocalContext.current
    val stat = remember(found) { StatFs(root.path) }
    val total = stat.totalBytes
    val free = stat.availableBytes
    Column(Modifier.padding(16.dp)) {
        Text("Storage", style = MaterialTheme.typography.titleLarge)
        LinearProgressIndicator(
            progress = { (total - free).toFloat() / total },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Text("${ctx.fmt(total - free)} used of ${ctx.fmt(total)} · ${ctx.fmt(free)} free")
        Text(
            "Found ${ctx.fmt(found.sumOf { it.size })} to review · " +
                "${ctx.fmt(found.filter { it.verdict.safety == Safety.SAFE }.sumOf { it.size })} safe to clean",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
fun ItemRow(item: Item, checked: Boolean, root: File, toggle: () -> Unit) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = toggle).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = { toggle() })
        Column(Modifier.weight(1f)) {
            Text(File(item.path).name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                item.path.removePrefix(root.path + "/"), maxLines = 1,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "${item.verdict.safety.label} · ${item.verdict.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = if (item.verdict.safety == Safety.SAFE) Color(0xFF2E7D32) else Color(0xFFB26A00),
            )
        }
        Text(ctx.fmt(item.size))
    }
}

data class AppInfo(val pkg: String, val label: String, val appBytes: Long, val dataBytes: Long, val cacheBytes: Long) {
    val total get() = appBytes + dataBytes
}

fun hasUsageAccess(ctx: Context): Boolean =
    ctx.getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
        AppOpsManager.MODE_ALLOWED

/** User-installed apps. Sizes are 0 until usage access is granted. */
fun loadApps(ctx: Context): List<AppInfo> {
    val pm = ctx.packageManager
    val stats = ctx.getSystemService(StorageStatsManager::class.java)
    return pm.getInstalledApplications(0)
        .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != ctx.packageName }
        .map { ai ->
            val s = runCatching { stats.queryStatsForPackage(ai.storageUuid, ai.packageName, Process.myUserHandle()) }.getOrNull()
            // StorageStats.dataBytes includes the cache; split them for display.
            val cache = s?.cacheBytes ?: 0
            AppInfo(ai.packageName, pm.getApplicationLabel(ai).toString(), s?.appBytes ?: 0, (s?.dataBytes ?: 0) - cache, cache)
        }
        .sortedWith(compareByDescending<AppInfo> { it.total + it.cacheBytes }.thenBy { it.label.lowercase() })
}

@Composable
fun AppsTab(resumes: Int) {
    val ctx = LocalContext.current
    val usage = remember(resumes) { hasUsageAccess(ctx) }
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }
    LaunchedEffect(resumes) { apps = withContext(Dispatchers.IO) { loadApps(ctx) } }
    // Android 11+ only lets the system clear other apps' caches; this opens its confirmation dialog.
    val clearCaches = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    Column {
        if (!usage) {
            Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }, Modifier.padding(8.dp)) {
                Text("Grant usage access to see app sizes")
            }
        }
        OutlinedButton(
            onClick = {
                runCatching { clearCaches.launch(Intent(StorageManager.ACTION_CLEAR_APP_CACHE)) }
                    .onFailure { Toast.makeText(ctx, "This device does not offer clearing all caches", Toast.LENGTH_LONG).show() }
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Text(if (usage) "Clear all app caches (${ctx.fmt(apps.orEmpty().sumOf { it.cacheBytes })})" else "Clear all app caches")
        }
        if (apps == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn {
            items(apps.orEmpty(), key = { it.pkg }) { a ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (usage) "App ${ctx.fmt(a.appBytes)} · Data ${ctx.fmt(a.dataBytes)} · Cache ${ctx.fmt(a.cacheBytes)}" else a.pkg,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    TextButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
                    }) { Text("Info") }
                    TextButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")))
                    }) { Text("Uninstall") }
                }
            }
        }
    }
}
