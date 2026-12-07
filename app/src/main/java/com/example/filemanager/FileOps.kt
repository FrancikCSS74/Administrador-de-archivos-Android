package com.example.filemanager

import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileOps {

    fun listSorted(dir: File, showHidden: Boolean = false): List<File> {
        val entries = dir.listFiles { f ->
            showHidden || !f.name.startsWith(".")
        } ?: return emptyList()
        return entries.sortedWith(
            compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase(Locale.getDefault()) }
        )
    }

    fun copyRecursively(source: File, target: File): Result<File> {
        val destination = resolveAutoRename(target)
        return try {
            source.copyTo(destination, overwrite = false)
            if (source.isDirectory) {
                source.walk().filter { it != source }.forEach { child ->
                    val relative = child.absolutePath.removePrefix(source.absolutePath)
                    val dest = File(destination, relative.trimStart('/'))
                    if (child.isDirectory) dest.mkdirs() else child.copyTo(dest, overwrite = false)
                }
            }
            Result.success(destination)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    fun moveRecursively(source: File, target: File): Result<File> {
        val destination = resolveAutoRename(target)
        val result = if (source.renameTo(destination)) {
            Result.success(destination)
        } else {
            copyRecursively(source, destination).mapCatching { copied ->
                if (!source.deleteRecursively()) {
                    copied.deleteRecursively()
                    throw IOException("No se pudo eliminar el origen: ${source.absolutePath}")
                }
                copied
            }
        }
        return result
    }

    private fun resolveAutoRename(target: File): File {
        if (!target.exists()) return target
        val parent = target.parentFile ?: return target
        val name = target.name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var candidate = File(parent, "$base (1)$ext")
        var counter = 1
        while (candidate.exists()) {
            counter++
            candidate = File(parent, "$base ($counter)$ext")
        }
        return candidate
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024))
        else -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    }

    fun formatModified(millis: Long): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(millis))

    fun mimeTypeOf(file: File): String {
        val ext = file.extension.lowercase(Locale.getDefault())
        return when (ext) {
            "jpg", "jpeg", "png", "gif", "webp", "bmp" -> "image/*"
            "mp4", "mkv", "avi", "3gp", "webm" -> "video/*"
            "mp3", "wav", "ogg", "flac", "m4a" -> "audio/*"
            "pdf" -> "application/pdf"
            "zip", "rar", "7z" -> "application/zip"
            "txt", "md", "log", "json", "xml", "csv" -> "text/plain"
            "apk" -> "application/vnd.android.package-archive"
            else -> "*/*"
        }
    }
}
