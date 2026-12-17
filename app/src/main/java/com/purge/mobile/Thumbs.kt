package com.purge.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.media.ThumbnailUtils
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilePresent
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections

enum class FileKind(val icon: ImageVector, val color: Color, val previewable: Boolean = false) {
    IMAGE(Icons.Outlined.Image, Color(0xFF1E88E5), previewable = true),
    VIDEO(Icons.Outlined.Movie, Color(0xFFD81B60), previewable = true),
    AUDIO(Icons.Outlined.AudioFile, Color(0xFF8E24AA), previewable = true),
    APK(Icons.Outlined.Android, Color(0xFF43A047), previewable = true),
    ARCHIVE(Icons.Outlined.FolderZip, Color(0xFF6D4C41)),
    DOCUMENT(Icons.Outlined.Description, Color(0xFF3949AB)),
    TEMP(Icons.Outlined.HourglassEmpty, Color(0xFF00897B)),
    FOLDER(Icons.Outlined.Folder, Color(0xFF8D6E63)),
    OTHER(Icons.Outlined.FilePresent, Color(0xFF546E7A)),
}

private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
private val VIDEO_EXT = setOf("mp4", "mkv", "mov", "webm", "3gp", "avi", "m4v")
private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "amr")
private val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "xz", "obb")
private val DOC_EXT = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub")
private val TEMP_EXT = setOf("crdownload", "part", "partial", "tmp", "temp", "log")

fun kindOf(item: Item): FileKind {
    if (item.verdict.category == Category.EMPTY_FOLDERS) return FileKind.FOLDER
    if ("/.thumbnails/" in item.path) return FileKind.IMAGE
    return when (item.path.substringAfterLast('.', "").lowercase()) {
        in IMAGE_EXT -> FileKind.IMAGE
        in VIDEO_EXT -> FileKind.VIDEO
        in AUDIO_EXT -> FileKind.AUDIO
        "apk", "apks", "xapk", "apkm" -> FileKind.APK
        in ARCHIVE_EXT -> FileKind.ARCHIVE
        in DOC_EXT -> FileKind.DOCUMENT
        in TEMP_EXT -> FileKind.TEMP
        else -> FileKind.OTHER
    }
}

private const val THUMB_PX = 192
private val thumbs = LruCache<String, ImageBitmap>(150)
private val noThumb: MutableSet<String> = Collections.synchronizedSet(HashSet())

fun Drawable.renderBitmap(px: Int): Bitmap =
    Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also {
        setBounds(0, 0, px, px)
        draw(Canvas(it))
    }

private fun loadThumb(ctx: Context, item: Item, kind: FileKind): ImageBitmap? = runCatching {
    val f = File(item.path)
    val size = Size(THUMB_PX, THUMB_PX)
    when (kind) {
        FileKind.IMAGE -> ThumbnailUtils.createImageThumbnail(f, size, null)
        FileKind.VIDEO -> ThumbnailUtils.createVideoThumbnail(f, size, null)
        FileKind.AUDIO -> ThumbnailUtils.createAudioThumbnail(f, size, null)
        FileKind.APK -> {
            val pm = ctx.packageManager
            pm.getPackageArchiveInfo(item.path, 0)?.applicationInfo?.let { ai ->
                ai.sourceDir = item.path
                ai.publicSourceDir = item.path
                ai.loadIcon(pm).renderBitmap(THUMB_PX)
            }
        }
        else -> null
    }?.asImageBitmap()
}.getOrNull()

/** Real preview for images, videos, album art and APK icons; a tinted type icon otherwise. */
@Composable
fun FileThumb(item: Item, size: Dp = 56.dp) {
    val ctx = LocalContext.current
    val kind = kindOf(item)
    val bmp by produceState(thumbs.get(item.path), item.path) {
        if (value == null && kind.previewable && item.path !in noThumb) {
            value = withContext(Dispatchers.IO) {
                loadThumb(ctx, item, kind)?.also { thumbs.put(item.path, it) } ?: run { noThumb += item.path; null }
            }
        }
    }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(kind.color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        if (b != null) {
            Image(b, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(kind.icon, contentDescription = null, tint = kind.color, modifier = Modifier.size(size * 0.5f))
        }
    }
}

private val appIcons = LruCache<String, ImageBitmap>(100)

@Composable
fun AppIcon(pkg: String, size: Dp = 44.dp) {
    val ctx = LocalContext.current
    val bmp by produceState(appIcons.get(pkg), pkg) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching { ctx.packageManager.getApplicationIcon(pkg).renderBitmap(THUMB_PX).asImageBitmap() }.getOrNull()
            }?.also { appIcons.put(pkg, it) }
        }
    }
    val b = bmp
    if (b != null) {
        Image(b, contentDescription = null, modifier = Modifier.size(size))
    } else {
        Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(Color(0x22888888)))
    }
}
