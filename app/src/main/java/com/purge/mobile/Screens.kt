package com.purge.mobile

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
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
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Visibility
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
        Category.MESSAGING -> Icons.Outlined.Forum
        Category.SIMILAR -> Icons.Outlined.PhotoLibrary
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
        Category.MESSAGING -> Color(0xFF00897B)
        Category.SIMILAR -> Color(0xFF8E24AA)
    }

val Category.blurb: String
    get() = when (this) {
        Category.JUNK -> "Cache ảnh thu nhỏ, file tải dở, file tạm và file log."
        Category.EMPTY_FOLDERS -> "Thư mục không chứa gì, thường do app đã gỡ để lại."
        Category.TRASH -> "Ảnh và video đã xóa trong thư viện. Android tự xóa hẳn sau 30 ngày."
        Category.APKS -> "File cài đặt. Xóa file này không gỡ app."
        Category.OLD_DOWNLOADS -> "File trong Download không đụng tới hơn 90 ngày."
        Category.DUPLICATES -> "Bản sao giống hệt nhau, kể cả trong WhatsApp và Telegram. Luôn giữ lại một bản."
        Category.LARGE -> "File của bạn trên 50 MB, như video và file nén."
        Category.MESSAGING -> "Ảnh, video WhatsApp, Telegram, Zalo đã nhận hoặc gửi hơn 30 ngày. Thường vẫn còn trong cuộc trò chuyện."
        Category.SIMILAR -> "Ảnh chụp liên tiếp gần giống nhau. Luôn giữ lại tấm lớn nhất trong mỗi nhóm."
    }

/** Every rule in a category gives the same label; see Rules.classify. */
val Category.safety: Safety
    get() = if (this == Category.JUNK || this == Category.EMPTY_FOLDERS) Safety.SAFE else Safety.CHECK

val Safety.explain: String
    get() = when (this) {
        Safety.SAFE -> "Sẽ tự tạo lại hoặc không còn dùng. Không mất dữ liệu cá nhân."
        Safety.CHECK -> "Đây là file của bạn. Chạm để xem trước khi xóa. File xóa nằm trong thùng rác ${Trash.KEEP_DAYS} ngày."
    }

fun plural(n: Int, word: String) = "$n $word" // Vietnamese nouns have no plural form

internal fun ago(time: Long): CharSequence =
    if (System.currentTimeMillis() - time < DateUtils.MINUTE_IN_MILLIS) "vừa xong" else DateUtils.getRelativeTimeSpanString(time)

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
        Text(if (s == Safety.SAFE) "An toàn" else "Cần xem", style = MaterialTheme.typography.labelSmall, color = c, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

@Composable
fun TopBar(title: String, subtitle: String?, back: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại") }
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun whiteCard() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)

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
                        Text("Giải phóng dung lượng an toàn", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = { open(Screen.Settings) }) { Icon(Icons.Outlined.Settings, contentDescription = "Cài đặt") }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalIconButton(onClick = rescan, enabled = !state.scanning) { Icon(Icons.Outlined.Refresh, contentDescription = "Quét lại") }
                }
            }
            item { Box(Modifier.entrance(1, intro)) { StorageCard(state) } }
            item { Box(Modifier.entrance(2, intro)) { CleanCard(state, safe, cleanSafe) } }
            item {
                Text(
                    "Xem theo nhóm", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp).entrance(3, intro),
                )
            }
            itemsIndexed(Category.entries.toList(), key = { _, c -> c.name }) { i, c ->
                val items = state.inCategory(c)
                Box(Modifier.entrance(4 + i, intro)) {
                    NavCard(
                        c.icon, c.accent, c.title, c.blurb, c.safety,
                        bytes = if (c == Category.EMPTY_FOLDERS) null else items.sumOf { it.size },
                        unit = if (c == Category.EMPTY_FOLDERS) plural(items.size, "thư mục") else plural(items.size, "mục"),
                        loading = state.scanning && items.isEmpty(),
                    ) { open(Screen.Files(c)) }
                }
            }
            item {
                Box(Modifier.entrance(4 + Category.entries.size, intro)) {
                    NavCard(
                        Icons.Outlined.FolderOpen, Color(0xFF2F6BFF), "Tất cả thư mục",
                        "Mọi thư mục trên máy và dung lượng của chúng, kể cả thư mục ẩn.", null,
                        bytes = state.roots.sumOf { state.folderSizes[it.path] ?: 0 },
                        unit = if (state.volumes.size > 1) "${state.volumes.size} bộ nhớ" else "Bộ nhớ trong",
                        loading = state.scanning && state.folderSizes.isEmpty(),
                    ) { open(Screen.Folder(if (state.volumes.size > 1) "" else state.roots.first().path)) }
                }
            }
            item {
                Box(Modifier.entrance(5 + Category.entries.size, intro)) {
                    NavCard(
                        Icons.Outlined.Delete, Category.TRASH.accent, "Thùng rác",
                        "Mục đã xóa nằm đây ${Trash.KEEP_DAYS} ngày, khôi phục được, rồi tự xóa hẳn.", null,
                        bytes = state.trashed.sumOf { it.size }, unit = plural(state.trashed.size, "mục"), loading = false,
                    ) { open(Screen.Trash) }
                }
            }
            item {
                Box(Modifier.entrance(5 + Category.entries.size, intro)) {
                    NavCard(
                        Icons.Outlined.Apps, MaterialTheme.colorScheme.primary, "Ứng dụng",
                        "Xem app nào tốn chỗ nhất, xóa cache hoặc gỡ cài đặt.", null, null, "", false,
                    ) { open(Screen.Apps) }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Shield, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Purge không bao giờ mở Android/data, Android/obb, và không xóa gì cho tới khi bạn xác nhận.",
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
    // All volumes together: internal storage plus any SD card or USB drive.
    val stats = remember(state.found) { state.roots.map { StatFs(it.path) } }
    val total = stats.sumOf { it.totalBytes }
    val free = stats.sumOf { it.availableBytes }
    val used = total - free
    val review = state.found.sumOf { it.size }.coerceAtMost(used)
    val reviewColor = Color(0xFFFFA000)
    Card(shape = RoundedCornerShape(24.dp), colors = whiteCard()) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            StorageRing(used.toFloat() / total, review.toFloat() / total, reviewColor, Modifier.size(124.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val pct by animateFloatAsState(used * 100f / total, tween(900), label = "pct")
                    Text("${pct.toInt()}%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("đã dùng", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bộ nhớ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Legend(MaterialTheme.colorScheme.primary, "Đã dùng", used - review)
                Legend(reviewColor, "Cần xem lại", review)
                Legend(MaterialTheme.colorScheme.surfaceVariant, "Còn trống", free)
                Text("Tổng ${ctx.fmt(total)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            Text("Đang quét bộ nhớ…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("%,d files checked".format(state.scannedFiles), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                state.scanDir.ifEmpty { "Bộ nhớ trong" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                            )
                        }
                    }
                    Phase.READY -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = Safety.SAFE.color())
                            Spacer(Modifier.width(6.dp))
                            Text("Dọn an toàn", style = MaterialTheme.typography.labelLarge)
                        }
                        val bytes = safe.sumOf { it.size }
                        // Only empty folders left: a count says more than "0 B".
                        if (bytes > 0) AnimatedBytes(bytes, MaterialTheme.typography.displaySmall)
                        else Text(plural(safe.size, "mục"), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${plural(safe.size, "mục")}: cache, file tạm và thư mục rỗng. Không có dữ liệu cá nhân.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = cleanSafe, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Icon(Icons.Outlined.DeleteSweep, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Dọn mục an toàn", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    Phase.FREED -> Row(verticalAlignment = Alignment.CenterVertically) {
                        BouncyCheck()
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("Đã giải phóng ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                AnimatedBytes(state.lastFreed, MaterialTheme.typography.titleLarge)
                            }
                            Text("Đã dọn hết mục an toàn. Xem các nhóm bên dưới để dọn thêm.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Phase.TIDY -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.TaskAlt, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Không có gì cần dọn", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Máy đã gọn. Xem các nhóm bên dưới để tìm file có thể không cần.", style = MaterialTheme.typography.bodyMedium)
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
                    // Title gives way to the pill on narrow rows, so the safety label is always whole.
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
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

private enum class Sort(val label: String) { SIZE("Lớn nhất"), DATE("Cũ nhất"), NAME("Tên") }

@Composable
fun FilesScreen(state: CleanerState, c: Category, scroll: LazyListState, back: () -> Unit, delete: (List<Item>) -> Unit, preview: (Item) -> Unit, view: (Item) -> Unit) {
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
    Column(Modifier.fillMaxSize()) {
        TopBar(c.title, "${plural(all.size, "mục")} · ${ctx.fmt(all.sumOf { it.size })}", back)
        LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        }) { Text(if (allSelected) "Bỏ chọn" else "Chọn hết") }
                    }
                    Row(Modifier.padding(start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.TouchApp, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text("Chạm file để xem trước · tick để chọn", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (all.isEmpty()) item(key = "empty") { EmptyState(state.scanning) }
            items(all, key = { it.path }) { item ->
                FileRow(
                    item, item.path in state.selected, state.folderLabel(item.path),
                    modifier = Modifier.animateItem(),
                    onOpen = { preview(item) },
                    onThumb = { view(item) },
                ) {
                    state.toggle(item.path)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
        DeleteBar(sel, delete)
    }
}

/** Slides up while something is selected: count, size and the red Delete button. */
@Composable
fun DeleteBar(sel: List<Item>, delete: (List<Item>) -> Unit) {
    var lastSel by remember { mutableStateOf(sel) } // keeps the text while the bar slides away
    if (sel.isNotEmpty()) lastSel = sel
    AnimatedVisibility(
        visible = sel.isNotEmpty(),
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Surface(tonalElevation = 3.dp, shadowElevation = 12.dp) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Đã chọn ${lastSel.size}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    AnimatedBytes(lastSel.sumOf { it.size }, MaterialTheme.typography.bodySmall, FontWeight.Normal, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = { delete(sel) }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Xóa")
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
            Text("Đang quét…", style = MaterialTheme.typography.bodyLarge)
        } else {
            Icon(Icons.Outlined.TaskAlt, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text("Không có gì", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Nhóm này không có file nào.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FileRow(item: Item, checked: Boolean, folder: String, modifier: Modifier = Modifier, onOpen: () -> Unit, onThumb: () -> Unit, toggle: () -> Unit) {
    val ctx = LocalContext.current
    val f = File(item.path)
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
            // The thumbnail jumps straight to the full-screen preview; the rest of the row opens details.
            Box(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onThumb)) { FileThumb(item) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(displayName(f.name), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "trong $folder · ${ago(item.modified)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(item.verdict.reason, style = MaterialTheme.typography.bodySmall, color = item.verdict.safety.color(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(if (f.isDirectory) "Trống" else ctx.fmt(item.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
fun DetailsSheet(item: Item, selected: Boolean, folderOf: (String) -> String, onPreview: (Item) -> Unit, toggle: () -> Unit) {
    val ctx = LocalContext.current
    val f = File(item.path)
    val isApk = kindOf(item) == FileKind.APK
    val canPreview = previewKindOf(item.path, f.isDirectory) != PreviewKind.NONE
    val apk by produceState<ApkInfo?>(null, item.path) {
        if (isApk) value = withContext(Dispatchers.IO) { apkInfo(ctx, item.path) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        LargePreview(
            item,
            Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(24.dp))
                .then(if (canPreview) Modifier.clickable { onPreview(item) } else Modifier),
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                displayName(f.name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text(if (f.isDirectory) "Trống" else ctx.fmt(item.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SafetyPill(item.verdict.safety)
            Spacer(Modifier.width(8.dp))
            Text(item.verdict.reason, style = MaterialTheme.typography.bodySmall, color = item.verdict.safety.color())
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        DetailRow("Thư mục", folderOf(item.path))
        DetailRow("Sửa lúc", DateUtils.formatDateTime(ctx, item.modified, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR))
        if (!f.isDirectory) DetailRow("Loại", mimeOf(item.path) ?: f.extension.uppercase().ifEmpty { "Không rõ" })
        apk?.let {
            DetailRow("Ứng dụng", "${it.label} ${it.version.orEmpty()}")
            DetailRow(
                "Đã cài",
                when (val v = it.installedVersion) {
                    null -> "Chưa — file này là bản duy nhất"
                    it.version -> "Có, cùng phiên bản. Xóa file cài đặt được"
                    else -> "Có, phiên bản $v"
                },
            )
        }
        item.keep?.let { keep ->
            Spacer(Modifier.height(12.dp))
            Text("Giống hệt", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Card(shape = RoundedCornerShape(16.dp), colors = whiteCard(), onClick = { onPreview(item.copy(path = keep, keep = null)) }) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    FileThumb(item.copy(path = keep, keep = null), 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(File(keep).name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Được giữ · " + folderOf(keep), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Outlined.OpenInNew, contentDescription = "Xem bản gốc", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (canPreview) {
                OutlinedButton(onClick = { onPreview(item) }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Icon(Icons.Outlined.Visibility, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Xem trước")
                }
            } else if (!f.isDirectory && !isApk) {
                // Opening an APK would start an install, so APKs and folders get details only.
                OutlinedButton(onClick = { if (!openFile(ctx, item.path)) noApp(ctx) }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Icon(Icons.Outlined.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Mở bằng")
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
                Text(if (selected) "Đã chọn" else "Chọn để xóa")
            }
        }
    }
}

private fun noApp(ctx: Context) = Toast.makeText(ctx, "Không có app nào mở được file này", Toast.LENGTH_SHORT).show()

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
    val lastUsed: Long = 0, // 0 = no record in the last 90 days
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
    val now = System.currentTimeMillis()
    // Without usage data nobody may look "unused": pretend every app was just used.
    val used = if (hasUsageAccess(ctx)) runCatching {
        ctx.getSystemService(UsageStatsManager::class.java).queryAndAggregateUsageStats(now - USAGE_WINDOW_DAYS * Rules.DAY, now)
    }.getOrNull() else null
    return pm.getInstalledApplications(0)
        .filter { it.packageName != ctx.packageName && (!it.isSystem || it.packageName in launchable) }
        .map { ai ->
            val s = runCatching { stats.queryStatsForPackage(ai.storageUuid, ai.packageName, Process.myUserHandle()) }.getOrNull()
            // StorageStats.dataBytes includes the cache; split them for display.
            val cache = s?.cacheBytes ?: 0
            AppInfo(ai.packageName, pm.getApplicationLabel(ai).toString(), s?.appBytes ?: 0, ((s?.dataBytes ?: 0) - cache).coerceAtLeast(0), cache, ai.isSystem,
                lastUsed = if (used == null) now else used[ai.packageName]?.lastTimeUsed ?: 0)
        }
        .sortedWith(compareByDescending<AppInfo> { it.total }.thenBy { it.label.lowercase() })
}

@Composable
fun AppsScreen(resumes: Int, scroll: LazyListState, back: () -> Unit) {
    val ctx = LocalContext.current
    val usage = remember(resumes) { hasUsageAccess(ctx) }
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }
    LaunchedEffect(resumes) { apps = withContext(Dispatchers.IO) { loadApps(ctx) } }
    val scope = rememberCoroutineScope()
    // The system dialog only empties caches in shared storage (Android/data/*/cache). Caches inside each
    // app need CLEAR_APP_CACHE, which only system apps get since Android 8: those go through App info.
    val clearCaches = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val before = apps.orEmpty().sumOf { it.cacheBytes }
        scope.launch {
            apps = withContext(Dispatchers.IO) { loadApps(ctx) }
            val freed = (before - apps.orEmpty().sumOf { it.cacheBytes }).coerceAtLeast(0)
            Toast.makeText(ctx, if (usage) "Đã xóa ${ctx.fmt(freed)} cache" else "Đã xóa cache", Toast.LENGTH_SHORT).show()
        }
    }
    val list = apps.orEmpty()
    val maxTotal = list.maxOfOrNull { it.total }?.coerceAtLeast(1) ?: 1
    var onlyUnused by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val shown = if (onlyUnused && usage) list.filter { !it.system && daysUnused(it.lastUsed, now) != null } else list // list is sorted by size

    Column(Modifier.fillMaxSize()) {
        TopBar("Ứng dụng", apps?.let { plural(it.size, "ứng dụng") + if (usage) " · ${ctx.fmt(it.sumOf { a -> a.total })}" else "" }, back)
        LazyColumn(state = scroll, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!usage) item {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.BarChart, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(Modifier.width(10.dp))
                            Text("Xem mỗi app dùng bao nhiêu dung lượng", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Cấp quyền truy cập dữ liệu sử dụng để Purge đọc dung lượng app, dữ liệu và cache. Không gì rời khỏi máy.", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text("Cấp quyền truy cập sử dụng") }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(20.dp), colors = whiteCard()) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Outlined.CleaningServices, Category.JUNK.accent, 44)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Cache ứng dụng", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (usage) "${ctx.fmt(list.sumOf { it.cacheBytes })} trên mọi app" else "Dọn cache của mọi app",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = {
                            runCatching { clearCaches.launch(Intent(StorageManager.ACTION_CLEAR_APP_CACHE)) }
                                .onFailure { Toast.makeText(ctx, "Máy này không hỗ trợ xóa toàn bộ cache", Toast.LENGTH_LONG).show() }
                        }) { Text("Xóa") }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !onlyUnused, onClick = { onlyUnused = false }, label = { Text("Tất cả") })
                    FilterChip(selected = onlyUnused, onClick = { onlyUnused = true }, label = { Text("Lâu không dùng") })
                }
            }
            if (onlyUnused && !usage) item {
                Text("Cần cấp quyền truy cập sử dụng để biết app nào lâu không dùng.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (apps == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (onlyUnused && usage && shown.isEmpty()) item {
                Text("Không có app nào bỏ không quá $UNUSED_DAYS ngày.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shown, key = { it.pkg }) { a -> AppRow(a, usage, maxTotal, Modifier.animateItem()) }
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
                        "App ${ctx.fmt(a.appBytes)} · Dữ liệu ${ctx.fmt(a.dataBytes)} · Cache ${ctx.fmt(a.cacheBytes)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val idle = if (a.system) null else daysUnused(a.lastUsed, System.currentTimeMillis())
                    if (idle != null) Text(unusedLabel(idle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    // Android has no API for this; App info → Storage → Clear cache is the only way.
                    if (a.cacheBytes > 0) TextButton(
                        onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
                            Toast.makeText(ctx, "Bộ nhớ → Xóa bộ nhớ đệm", Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp),
                    ) { Text("Xóa cache ${ctx.fmt(a.cacheBytes)}", style = MaterialTheme.typography.labelLarge) }
                } else {
                    Text(if (a.system) "Cài sẵn" else a.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
            }) { Icon(Icons.Outlined.Info, contentDescription = "Thông tin") }
            // Preinstalled apps cannot be uninstalled; their Info screen offers Disable / Uninstall updates.
            if (!a.system) IconButton(onClick = {
                ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")))
            }) { Icon(Icons.Outlined.Delete, contentDescription = "Gỡ cài đặt", tint = MaterialTheme.colorScheme.error) }
        }
    }
}
