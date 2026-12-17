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
import android.util.Log
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Screenshot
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
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
        Category.SCREENSHOTS -> Icons.Outlined.Screenshot
        Category.BLURRY -> Icons.Outlined.BlurOn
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
        Category.SCREENSHOTS -> Color(0xFF00ACC1)
        Category.BLURRY -> Color(0xFF6D4C41)
    }

/** Every rule in a category gives the same label; see Rules.classify. */
val Category.safety: Safety
    get() = if (this == Category.JUNK || this == Category.EMPTY_FOLDERS) Safety.SAFE else Safety.CHECK

internal fun ago(ctx: Context, time: Long): CharSequence =
    if (System.currentTimeMillis() - time < DateUtils.MINUTE_IN_MILLIS) ctx.getString(R.string.screens_just_now) else DateUtils.getRelativeTimeSpanString(time)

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
        Text(stringResource(if (s == Safety.SAFE) R.string.screens_pill_safe else R.string.screens_pill_check), style = MaterialTheme.typography.labelSmall, color = c, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

@Composable
fun TopBar(title: String, subtitle: String?, back: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back)) }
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
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(stringResource(if (state.stale) R.string.screens_updating else R.string.screens_tagline), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = { open(Screen.Settings) }) { Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.common_settings)) }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalIconButton(onClick = rescan, enabled = !state.scanning) { Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.screens_rescan)) }
                }
            }
            item { Box(Modifier.entrance(1, intro)) { StorageCard(state) } }
            item { Box(Modifier.entrance(2, intro)) { CleanCard(state, safe, cleanSafe) } }
            item {
                Text(
                    stringResource(R.string.screens_by_group), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp).entrance(3, intro),
                )
            }
            itemsIndexed(Category.entries.toList(), key = { _, c -> c.name }) { i, c ->
                val items = state.inCategory(c)
                Box(Modifier.entrance(4 + i, intro)) {
                    NavCard(
                        c.icon, c.accent, c.titleMsg.text(), c.blurbMsg.text(), c.safety,
                        bytes = if (c == Category.EMPTY_FOLDERS) null else items.sumOf { it.size },
                        unit = if (c == Category.EMPTY_FOLDERS) pluralStringResource(R.plurals.n_folders, items.size, items.size) else pluralStringResource(R.plurals.n_items, items.size, items.size),
                        loading = state.scanning && items.isEmpty(),
                    ) { open(Screen.Files(c)) }
                }
            }
            item {
                Box(Modifier.entrance(4 + Category.entries.size, intro)) {
                    NavCard(
                        Icons.Outlined.FolderOpen, Color(0xFF2F6BFF), stringResource(R.string.common_all_folders),
                        stringResource(R.string.screens_all_folders_blurb), null,
                        bytes = state.roots.sumOf { state.folderSizes[it.path] ?: 0 },
                        unit = if (state.volumes.size > 1) pluralStringResource(R.plurals.n_volumes, state.volumes.size, state.volumes.size) else stringResource(R.string.storage_internal),
                        loading = state.scanning && state.folderSizes.isEmpty(),
                    ) { open(Screen.Folder(if (state.volumes.size > 1) "" else state.roots.first().path)) }
                }
            }
            item {
                Box(Modifier.entrance(5 + Category.entries.size, intro)) {
                    NavCard(
                        Icons.Outlined.Delete, Category.TRASH.accent, stringResource(R.string.common_trash),
                        stringResource(R.string.screens_trash_blurb, Trash.KEEP_DAYS), null,
                        bytes = state.trashed.sumOf { it.size }, unit = pluralStringResource(R.plurals.n_items, state.trashed.size, state.trashed.size), loading = false,
                    ) { open(Screen.Trash) }
                }
            }
            item {
                Box(Modifier.entrance(5 + Category.entries.size, intro)) {
                    NavCard(
                        Icons.Outlined.Apps, MaterialTheme.colorScheme.primary, stringResource(R.string.common_apps),
                        stringResource(R.string.screens_apps_blurb), null, null, "", false,
                    ) { open(Screen.Apps) }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Shield, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.screens_privacy),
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
                    Text(stringResource(R.string.screens_pct_used), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.screens_storage), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Legend(MaterialTheme.colorScheme.primary, stringResource(R.string.screens_legend_used), used - review)
                Legend(reviewColor, stringResource(R.string.screens_legend_review), review)
                Legend(MaterialTheme.colorScheme.surfaceVariant, stringResource(R.string.screens_legend_free), free)
                Text(stringResource(R.string.screens_total, ctx.fmt(total)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        state.scanning && !state.stale -> Phase.SCANNING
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
                        LottieAnim(R.raw.anim_scan, Modifier.size(72.dp), loop = true, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.screens_scanning_storage), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(pluralStringResource(R.plurals.screens_files_checked, state.scannedFiles.coerceAtLeast(0), "%,d".format(state.scannedFiles)), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                state.scanDir.ifEmpty { stringResource(R.string.storage_internal) }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                            )
                        }
                    }
                    Phase.READY -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = Safety.SAFE.color())
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.safety_SAFE), style = MaterialTheme.typography.labelLarge)
                        }
                        val bytes = safe.sumOf { it.size }
                        // Only empty folders left: a count says more than "0 B".
                        if (bytes > 0) AnimatedBytes(bytes, MaterialTheme.typography.displaySmall)
                        else Text(pluralStringResource(R.plurals.n_items, safe.size, safe.size), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                        Text(
                            pluralStringResource(R.plurals.screens_ready_detail, safe.size, safe.size),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(shapes = ButtonDefaults.shapes(), onClick = cleanSafe, enabled = !state.stale, modifier = Modifier.fillMaxWidth().height(52.dp)) { // cached list: wait for the real scan
                            Icon(Icons.Outlined.DeleteSweep, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.screens_clean_safe), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    Phase.FREED -> Row(verticalAlignment = Alignment.CenterVertically) {
                        LottieAnim(R.raw.anim_done, Modifier.size(64.dp))
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(stringResource(R.string.screens_freed), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(6.dp))
                                AnimatedBytes(state.lastFreed, MaterialTheme.typography.titleLarge)
                            }
                            Text(stringResource(R.string.screens_freed_note), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Phase.TIDY -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.TaskAlt, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(stringResource(R.string.screens_tidy_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.screens_tidy_note), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

/**
 * One of the app's own Lottie animations (res/raw/anim_*.json). [tint] recolours every shape, so one file follows the
 * light and dark primary. With system animations off ("Remove animations") the last frame is shown, still.
 */
@Composable
fun LottieAnim(@RawRes res: Int, modifier: Modifier, loop: Boolean = false, tint: Color? = null) {
    val ctx = LocalContext.current
    val result = rememberLottieComposition(LottieCompositionSpec.RawRes(res))
    LaunchedEffect(result.isFailure) { result.error?.let { Log.w("Purge", "Lottie ${ctx.resources.getResourceEntryName(res)} failed", it) } }
    val still = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val progress by animateLottieCompositionAsState(result.value, iterations = if (loop) LottieConstants.IterateForever else 1, isPlaying = !still)
    val argb = tint?.toArgb()
    val dynamic = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(LottieProperty.COLOR, argb, "**"),
        rememberLottieDynamicProperty(LottieProperty.STROKE_COLOR, argb, "**"),
    )
    LottieAnimation(result.value, { if (still) 1f else progress }, modifier, dynamicProperties = if (argb != null) dynamic else null)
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
                        loading -> LoadingIndicator(Modifier.size(24.dp))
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

private enum class Sort(@StringRes val label: Int) { SIZE(R.string.screens_sort_size), DATE(R.string.screens_sort_date), NAME(R.string.screens_sort_name) }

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
        TopBar(c.titleMsg.text(), "${pluralStringResource(R.plurals.n_items, all.size, all.size)} · ${ctx.fmt(all.sumOf { it.size })}", back)
        LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "info") {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = c.accent.copy(alpha = 0.08f))) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        IconBadge(c.icon, c.accent, 44)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(c.blurbMsg.text(), style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            SafetyPill(c.safety)
                            Spacer(Modifier.height(4.dp))
                            Text(c.safety.explainMsg.text(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (all.isNotEmpty()) item(key = "tools") {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Sort.entries.forEach { s -> FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(stringResource(s.label)) }) }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            val paths = all.map { it.path }.toSet()
                            state.selected = if (allSelected) state.selected - paths else state.selected + paths
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }) { Text(stringResource(if (allSelected) R.string.screens_deselect_all else R.string.screens_select_all)) }
                    }
                    Row(Modifier.padding(start = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.TouchApp, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.screens_tap_hint), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    Text(stringResource(R.string.screens_selected_count, lastSel.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    AnimatedBytes(lastSel.sumOf { it.size }, MaterialTheme.typography.bodySmall, FontWeight.Normal, MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(shapes = ButtonDefaults.shapes(), onClick = { delete(sel) }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.common_delete))
                }
            }
        }
    }
}

@Composable
private fun EmptyState(scanning: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (scanning) {
            LottieAnim(R.raw.anim_scan, Modifier.size(96.dp), loop = true, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.screens_scanning), style = MaterialTheme.typography.bodyLarge)
        } else {
            Icon(Icons.Outlined.TaskAlt, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.screens_nothing), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.screens_group_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    stringResource(R.string.screens_in_folder, folder, ago(ctx, item.modified)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(item.verdict.reason.text(), style = MaterialTheme.typography.bodySmall, color = item.verdict.safety.color(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(if (f.isDirectory) stringResource(R.string.screens_empty_size) else ctx.fmt(item.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
fun DetailsSheet(item: Item, selected: Boolean, folderOf: (String) -> String, onPreview: (Item) -> Unit, onCompress: () -> Unit = {}, toggle: () -> Unit) {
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
            Text(if (f.isDirectory) stringResource(R.string.screens_empty_size) else ctx.fmt(item.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SafetyPill(item.verdict.safety)
            Spacer(Modifier.width(8.dp))
            Text(item.verdict.reason.text(), style = MaterialTheme.typography.bodySmall, color = item.verdict.safety.color())
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        DetailRow(stringResource(R.string.screens_d_folder), folderOf(item.path))
        DetailRow(stringResource(R.string.screens_d_modified), DateUtils.formatDateTime(ctx, item.modified, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR))
        if (!f.isDirectory) DetailRow(stringResource(R.string.screens_d_type), mimeOf(item.path) ?: f.extension.uppercase().ifEmpty { stringResource(R.string.screens_d_unknown) })
        apk?.let {
            DetailRow(stringResource(R.string.screens_d_app), "${it.label} ${it.version.orEmpty()}")
            DetailRow(
                stringResource(R.string.screens_d_installed),
                when (val v = it.installedVersion) {
                    null -> stringResource(R.string.screens_d_not_installed)
                    it.version -> stringResource(R.string.screens_d_same_version)
                    else -> stringResource(R.string.screens_d_other_version, v)
                },
            )
        }
        item.keep?.let { keep ->
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.screens_d_identical), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Card(shape = RoundedCornerShape(16.dp), colors = whiteCard(), onClick = { onPreview(item.copy(path = keep, keep = null)) }) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    FileThumb(item.copy(path = keep, keep = null), 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(File(keep).name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.screens_d_kept, folderOf(keep)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Outlined.OpenInNew, contentDescription = stringResource(R.string.screens_cd_view_original), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        CompressAction(item, onCompress)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (canPreview) {
                OutlinedButton(onClick = { onPreview(item) }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Icon(Icons.Outlined.Visibility, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.screens_preview))
                }
            } else if (!f.isDirectory && !isApk) {
                // Opening an APK would start an install, so APKs and folders get details only.
                OutlinedButton(onClick = { if (!openFile(ctx, item.path)) noApp(ctx) }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Icon(Icons.Outlined.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.screens_open_with))
                }
            }
            val selColor by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary, label = "selBtn",
            )
            Button(
                shapes = ButtonDefaults.shapes(),
                onClick = toggle, modifier = Modifier.weight(1f).height(50.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = selColor,
                    contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(if (selected) Icons.Filled.CheckCircle else Icons.Outlined.Delete, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (selected) R.string.screens_btn_selected else R.string.screens_btn_select_delete))
            }
        }
    }
}

private fun noApp(ctx: Context) = Toast.makeText(ctx, ctx.getString(R.string.screens_no_app), Toast.LENGTH_SHORT).show()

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
            Toast.makeText(ctx, if (usage) ctx.getString(R.string.screens_cache_cleared_size, ctx.fmt(freed)) else ctx.getString(R.string.screens_cache_cleared), Toast.LENGTH_SHORT).show()
        }
    }
    val list = apps.orEmpty()
    val maxTotal = list.maxOfOrNull { it.total }?.coerceAtLeast(1) ?: 1
    var onlyUnused by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val shown = if (onlyUnused && usage) list.filter { !it.system && daysUnused(it.lastUsed, now) != null } else list // list is sorted by size

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.common_apps), apps?.let { pluralStringResource(R.plurals.n_apps, it.size, it.size) + if (usage) " · ${ctx.fmt(it.sumOf { a -> a.total })}" else "" }, back)
        LazyColumn(state = scroll, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!usage) item {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.BarChart, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.screens_usage_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.screens_usage_body), style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        Button(shapes = ButtonDefaults.shapes(), onClick = { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text(stringResource(R.string.screens_usage_grant)) }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(20.dp), colors = whiteCard()) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Outlined.CleaningServices, Category.JUNK.accent, 44)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.screens_app_cache), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (usage) stringResource(R.string.screens_cache_all_size, ctx.fmt(list.sumOf { it.cacheBytes })) else stringResource(R.string.screens_cache_all),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = {
                            runCatching { clearCaches.launch(Intent(StorageManager.ACTION_CLEAR_APP_CACHE)) }
                                .onFailure { Toast.makeText(ctx, ctx.getString(R.string.screens_cache_unsupported), Toast.LENGTH_LONG).show() }
                        }) { Text(stringResource(R.string.common_delete)) }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !onlyUnused, onClick = { onlyUnused = false }, label = { Text(stringResource(R.string.screens_filter_all)) })
                    FilterChip(selected = onlyUnused, onClick = { onlyUnused = true }, label = { Text(stringResource(R.string.screens_filter_unused)) })
                }
            }
            if (onlyUnused && !usage) item {
                Text(stringResource(R.string.screens_unused_need_access), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (apps == null) item { LinearWavyProgressIndicator(Modifier.fillMaxWidth()) }
            else if (onlyUnused && usage && shown.isEmpty()) item {
                Text(stringResource(R.string.screens_no_unused, UNUSED_DAYS), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        stringResource(R.string.screens_app_breakdown, ctx.fmt(a.appBytes), ctx.fmt(a.dataBytes), ctx.fmt(a.cacheBytes)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val idle = if (a.system) null else daysUnused(a.lastUsed, System.currentTimeMillis())
                    if (idle != null) Text(unusedLabel(idle).text(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    // Android has no API for this; App info → Storage → Clear cache is the only way.
                    if (a.cacheBytes > 0) TextButton(
                        onClick = {
                            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
                            Toast.makeText(ctx, ctx.getString(R.string.screens_clear_cache_hint), Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp),
                    ) { Text(stringResource(R.string.screens_clear_cache, ctx.fmt(a.cacheBytes)), style = MaterialTheme.typography.labelLarge) }
                } else {
                    Text(if (a.system) stringResource(R.string.screens_preinstalled) else a.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
            }) { Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.screens_cd_info)) }
            // Preinstalled apps cannot be uninstalled; their Info screen offers Disable / Uninstall updates.
            if (!a.system) IconButton(onClick = {
                ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")))
            }) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.screens_cd_uninstall), tint = MaterialTheme.colorScheme.error) }
        }
    }
}
