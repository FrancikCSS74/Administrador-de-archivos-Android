package com.example.filemanager

import android.content.Context
import android.os.Environment
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class SortMode { NAME_ASC, NAME_DESC, SIZE_DESC, MODIFIED_DESC }

data class DirStats(val fileCount: Int, val totalBytes: Long)

@androidx.compose.runtime.Immutable
data class FileItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val subtitle: String
)

fun File.toFileItem(): FileItem {
    val subtitle = if (isDirectory) {
        "Carpeta \u00B7 ${FileOps.formatModified(lastModified())}"
    } else {
        "${FileOps.formatSize(length())} \u00B7 ${FileOps.formatModified(lastModified())}"
    }
    return FileItem(absolutePath, name, isDirectory, length(), lastModified(), subtitle)
}

object FileOps {

    data class StorageRoot(val label: String, val path: String)

    fun storageRoots(context: Context): List<StorageRoot> {
        val result = mutableListOf<StorageRoot>()
        val primary = Environment.getExternalStorageDirectory()
        if (primary != null && primary.canRead()) {
            result.add(StorageRoot("Interno", primary.absolutePath))
        }
        var sdCount = 0
        context.getExternalFilesDirs(null).forEach { filesDir ->
            var root: File? = filesDir
            repeat(4) { root = root?.parentFile }
            val r = root
            if (r != null && r.exists() && r.canRead() &&
                r.absolutePath != primary?.absolutePath &&
                result.none { it.path == r.absolutePath }
            ) {
                sdCount++
                val label = if (sdCount == 1) "Tarjeta SD" else "Tarjeta SD $sdCount"
                result.add(StorageRoot(label, r.absolutePath))
            }
        }
        return result
    }

    data class FolderUsage(
        val path: String,
        val name: String,
        val sizeBytes: Long,
        val isFile: Boolean = false
    )

    private const val FOLDER_USAGE_CACHE_TTL_MS = 60_000L
    private val folderUsageCache = HashMap<String, Pair<Long, List<FolderUsage>>>()

    fun invalidateFolderUsageCache() {
        synchronized(folderUsageCache) { folderUsageCache.clear() }
    }

    fun folderUsage(dir: File, limit: Int = 40, forceRefresh: Boolean = false): List<FolderUsage> {
        val key = dir.absolutePath
        if (!forceRefresh) {
            synchronized(folderUsageCache) {
                folderUsageCache[key]?.let { (timestamp, cached) ->
                    if (System.currentTimeMillis() - timestamp < FOLDER_USAGE_CACHE_TTL_MS) {
                        return cached
                    }
                }
            }
        }
        val children = dir.listFiles() ?: return emptyList()
        val folders = mutableListOf<FolderUsage>()
        val files = mutableListOf<FolderUsage>()
        for (child in children) {
            if (child.isDirectory) {
                if (child.name.startsWith(".")) continue
                folders.add(
                    FolderUsage(child.absolutePath, child.name, dirStats(child, limit = 200_000).totalBytes)
                )
            } else {
                files.add(
                    FolderUsage(child.absolutePath, child.name, child.length(), isFile = true)
                )
            }
        }
        folders.sortByDescending { it.sizeBytes }
        if (folders.size > limit) {
            val kept = folders.take(limit).toMutableList()
            val otherBytes = folders.drop(limit).sumOf { it.sizeBytes }
            if (otherBytes > 0) {
                kept.add(FolderUsage("", "Otras carpetas", otherBytes))
            }
            folders.clear()
            folders.addAll(kept)
        }
        folders.addAll(files)
        folders.sortByDescending { it.sizeBytes }
        val result = folders.toList()
        synchronized(folderUsageCache) { folderUsageCache[key] = System.currentTimeMillis() to result }
        return result
    }

    fun largestFiles(dir: File, limit: Int = 200): List<FileItem> {
        if (limit <= 0 || !dir.isDirectory) return emptyList()
        val largest = java.util.PriorityQueue<File>(limit, compareBy<File> { it.length() })
        dir.walkTopDown().filter { it.isFile }.forEach { file ->
            if (largest.size < limit) {
                largest.add(file)
            } else if (file.length() > largest.peek().length()) {
                largest.poll()
                largest.add(file)
            }
        }
        return largest.sortedByDescending { it.length() }.map { it.toFileItem() }
    }

    private val dirCache = HashMap<String, List<FileItem>>()

    private fun dirCacheKey(dir: File, showHidden: Boolean, sort: SortMode): String =
        "${dir.absolutePath}|$showHidden|${sort.name}"

    fun peekDirCache(dir: File, showHidden: Boolean, sort: SortMode): List<FileItem>? =
        synchronized(dirCache) { dirCache[dirCacheKey(dir, showHidden, sort)] }

    fun listItemsCached(dir: File, showHidden: Boolean, sort: SortMode): List<FileItem> {
        val key = dirCacheKey(dir, showHidden, sort)
        synchronized(dirCache) { dirCache[key]?.let { return it } }
        val items = listSorted(dir, showHidden, sort).map { it.toFileItem() }
        synchronized(dirCache) {
            if (dirCache.size > 80) dirCache.clear()
            dirCache[key] = items
        }
        return items
    }

    fun invalidateDirCache() {
        synchronized(folderUsageCache) { folderUsageCache.clear() }
        synchronized(dirCache) { dirCache.clear() }
    }

    fun listSorted(dir: File, showHidden: Boolean, sort: SortMode = SortMode.NAME_ASC): List<File> {
        val entries = dir.listFiles { f -> f != null && (showHidden || !f.name.startsWith(".")) }
            ?: return emptyList()
        val comparator: Comparator<File> = when (sort) {
            SortMode.NAME_ASC -> compareBy { it.name.lowercase(Locale.getDefault()) }
            SortMode.NAME_DESC -> compareByDescending { it.name.lowercase(Locale.getDefault()) }
            SortMode.SIZE_DESC -> compareByDescending<File> {
                if (it.isFile) it.length() else Long.MAX_VALUE
            }
            SortMode.MODIFIED_DESC -> compareByDescending { it.lastModified() }
        }
        return entries.sortedWith(
            compareByDescending<File> { it.isDirectory }.then(comparator)
        )
    }

    fun copyRecursively(source: File, target: File): Result<File> {
        val destination = resolveAutoRename(target)
        return try {
            val sourceCanon = source.canonicalPath
            val destCanon = destination.canonicalPath
            if (destCanon == sourceCanon || destCanon.startsWith(sourceCanon + File.separator)) {
                return Result.failure(IOException("No se puede copiar una carpeta dentro de sí misma"))
            }
            if (source.isDirectory) {
                destination.mkdirs()
                source.walk().filter { it != source }.forEach { child ->
                    val relative = child.absolutePath.removePrefix(source.absolutePath)
                    val dest = File(destination, relative.trimStart('/'))
                    if (child.isDirectory) dest.mkdirs() else child.copyTo(dest, overwrite = false)
                }
            } else {
                source.copyTo(destination, overwrite = false)
            }
            Result.success(destination)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    fun moveRecursively(source: File, target: File): Result<File> {
        val destination = resolveAutoRename(target)
        val sourceCanon = source.canonicalPath
        if (source.isDirectory &&
            (destination.canonicalPath == sourceCanon ||
                destination.canonicalPath.startsWith(sourceCanon + File.separator))
        ) {
            return Result.failure(IOException("No se puede mover una carpeta dentro de sí misma"))
        }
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

    fun zipFiles(source: File, target: File): Result<File> = zipFilesList(listOf(source), target)

    fun zipFilesList(sources: List<File>, target: File): Result<File> {
        val out = resolveAutoRename(target)
        return try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(out))).use { zos ->
                sources.forEach { source ->
                    if (source.isFile) {
                        putZipEntry(zos, source, source.name)
                    } else {
                        val root = source.parentFile?.absolutePath ?: source.absolutePath
                        source.walk().filter { it.isFile }.forEach { child ->
                            val rel = child.absolutePath.removePrefix(root).trimStart('/')
                            putZipEntry(zos, child, rel.ifEmpty { child.name })
                        }
                    }
                }
            }
            Result.success(out)
        } catch (e: IOException) {
            out.delete()
            Result.failure(e)
        }
    }

    private fun putZipEntry(zos: ZipOutputStream, file: File, entryName: String) {
        zos.putNextEntry(ZipEntry(entryName))
        if (file.isFile) {
            FileInputStream(file).use { it.copyTo(zos) }
        }
        zos.closeEntry()
    }

    fun extractZipEntries(zip: File, prefixes: List<String>, destDir: File): Result<Int> {
        return try {
            var count = 0
            val canonicalDest = destDir.canonicalPath + File.separator
            ZipFile(zip).use { zf ->
                val zipEntries = zf.entries()
                while (zipEntries.hasMoreElements()) {
                    val entry = zipEntries.nextElement()
                    if (entry.isDirectory) continue
                    val matches = prefixes.isEmpty() || prefixes.any { p ->
                        val dir = p.trimEnd('/')
                        entry.name.trimEnd('/') == dir || entry.name.startsWith("$dir/")
                    }
                    if (!matches) continue
                    val outFile = File(destDir, entry.name)
                    val canonical = outFile.canonicalPath
                    if (canonical != destDir.canonicalPath && !canonical.startsWith(canonicalDest)) {
                        throw IOException("Entrada ZIP no permitida: ${entry.name}")
                    }
                    outFile.parentFile?.mkdirs()
                    zf.getInputStream(entry).use { input ->
                        FileOutputStream(outFile).use { output -> input.copyTo(output) }
                    }
                    count++
                }
            }
            Result.success(count)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    fun unzip(zip: File, destDir: File): Result<File> {
        val targetDir = resolveAutoRename(File(destDir, zip.nameWithoutExtension))
        return try {
            targetDir.mkdirs()
            val canonicalDest = targetDir.canonicalPath + File.separator
            ZipInputStream(BufferedInputStream(FileInputStream(zip))).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val outFile = File(targetDir, entry.name)
                    val canonical = outFile.canonicalPath
                    if (canonical != targetDir.canonicalPath && !canonical.startsWith(canonicalDest)) {
                        throw IOException("Entrada ZIP no permitida: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { zis.copyTo(it) }
                    }
                    entry = zis.nextEntry
                }
            }
            Result.success(targetDir)
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    fun resolveAutoRename(target: File): File {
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

    fun dirStats(dir: File, limit: Int = 5000): DirStats {
        var count = 0
        var bytes = 0L
        dir.walkTopDown().take(limit).forEach { f ->
            if (f.isFile) {
                count++
                bytes += f.length()
            }
        }
        return DirStats(count, bytes)
    }

    private const val CATEGORY_CACHE_TTL_MS = 30_000L
    private val categoryCache = mutableMapOf<String, Pair<Long, List<FileItem>>>()

    fun invalidateCategoryCache() {
        synchronized(categoryCache) { categoryCache.clear() }
    }

    fun filesForCategory(
        category: Category,
        limit: Int = 300,
        forceRefresh: Boolean = false
    ): List<FileItem> {
        val key = category.label
        if (!forceRefresh) {
            synchronized(categoryCache) {
                categoryCache[key]?.let { (timestamp, cached) ->
                    if (System.currentTimeMillis() - timestamp < CATEGORY_CACHE_TTL_MS) {
                        return cached
                    }
                }
            }
        }
        val result = scanCategory(category, limit)
        synchronized(categoryCache) { categoryCache[key] = System.currentTimeMillis() to result }
        return result
    }

    private fun scanCategory(category: Category, limit: Int): List<FileItem> {
        category.specialDir?.let { dir ->
            return (dir.listFiles { f -> f.isFile && !f.name.startsWith(".") } ?: emptyArray())
                .sortedByDescending { it.lastModified() }
                .take(limit)
                .map { it.toFileItem() }
        }
        val extensions = category.extensions ?: return emptyList()
        val root = Environment.getExternalStorageDirectory() ?: return emptyList()
        return root.walkTopDown().maxDepth(8)
            .filter {
                it.isFile && !it.name.startsWith(".") &&
                    it.extension.lowercase(Locale.getDefault()) in extensions
            }
            .take(3000)
            .toList()
            .sortedByDescending { it.lastModified() }
            .take(limit)
            .map { it.toFileItem() }
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024))
        else -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    }

    private val dateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    }

    fun formatModified(millis: Long): String = dateFormat.get().format(Date(millis))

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
