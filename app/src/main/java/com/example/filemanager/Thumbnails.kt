package com.example.filemanager

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

object Thumbnails {
    private const val TARGET = 128
    private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
    private val VIDEO_EXTS = setOf("mp4", "mkv", "avi", "3gp", "webm", "mov")

    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun supports(item: FileItem): Boolean {
        if (item.isDirectory) return false
        val ext = item.name.substringAfterLast('.', "").lowercase()
        return ext in IMAGE_EXTS || ext in VIDEO_EXTS
    }

    fun load(context: Context, item: FileItem): Bitmap? {
        if (!supports(item)) return null
        val key = "${item.path}:${item.lastModified}"
        synchronized(cache) { cache.get(key)?.let { return it } }
        val bitmap = decode(File(item.path)) ?: return null
        synchronized(cache) { cache.put(key, bitmap) }
        return bitmap
    }

    private fun decode(file: File): Bitmap? = try {
        if (file.extension.lowercase() in VIDEO_EXTS) videoThumb(file) else imageThumb(file)
    } catch (e: Exception) {
        null
    }

    private fun imageThumb(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= TARGET && bounds.outHeight / (sample * 2) >= TARGET) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    private fun videoThumb(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            return scaleDown(frame)
        } finally {
            retriever.release()
        }
    }

    private fun scaleDown(bitmap: Bitmap): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= TARGET) return bitmap
        val scale = TARGET.toFloat() / maxSide
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }
}

@Composable
fun FileThumbnail(item: FileItem, modifier: Modifier = Modifier) {
    if (item.isDirectory) {
        Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier
        )
        return
    }
    if (!Thumbnails.supports(item)) {
        Icon(
            imageVector = Icons.Filled.Description,
            contentDescription = null,
            tint = Color.Gray,
            modifier = modifier
        )
        return
    }
    val context = LocalContext.current
    var bitmap by remember(item.path, item.lastModified) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.path, item.lastModified) {
        delay(60)
        bitmap = withContext(Dispatchers.IO) { Thumbnails.load(context, item) }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.Low,
            modifier = modifier.clip(RoundedCornerShape(8.dp))
        )
    } else {
        Icon(
            imageVector = Icons.Filled.Image,
            contentDescription = null,
            tint = Color.Gray,
            modifier = modifier
        )
    }
}
