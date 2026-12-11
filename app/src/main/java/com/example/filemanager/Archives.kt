package com.example.filemanager

import com.github.junrar.Archive as JunrarArchive
import com.github.luben.zstd.ZstdInputStream
import org.apache.commons.compress.archivers.ArchiveEntry
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.arj.ArjArchiveInputStream
import org.apache.commons.compress.archivers.cpio.CpioArchiveInputStream
import org.apache.commons.compress.archivers.sevenz.SevenZipFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.lzma.LZMACompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.z.ZCompressorInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile

object Archives {

    data class Entry(val path: String, val isDirectory: Boolean, val size: Long)

    private enum class Comp { GZIP, BZIP2, XZ, LZMA, ZSTD, Z }

    private val ZIP_EXTS = setOf("zip", "zipx", "jar", "mtz")
    private val SEVENZ_EXTS = setOf("7z")
    private val RAR_EXTS = setOf("rar", "rar5")
    private val TAR_EXTS = setOf("tar")
    private val CPIO_EXTS = setOf("cpio")
    private val AR_EXTS = setOf("ar", "deb")
    private val ARJ_EXTS = setOf("arj")
    private val TAR_COMPRESSED = mapOf(
        "tgz" to Comp.GZIP,
        "tbz" to Comp.BZIP2,
        "tbz2" to Comp.BZIP2,
        "txz" to Comp.XZ,
        "tzst" to Comp.ZSTD
    )
    private val SINGLE_FILE = mapOf(
        "gz" to Comp.GZIP,
        "bz2" to Comp.BZIP2,
        "xz" to Comp.XZ,
        "lzma" to Comp.LZMA,
        "zst" to Comp.ZSTD,
        "z" to Comp.Z
    )

    fun isSupported(file: File): Boolean = kindOf(file.name) != null

    private fun extOf(name: String): String = name.substringAfterLast('.', "").lowercase()

    private fun kindOf(name: String): String? {
        val ext = extOf(name)
        return when {
            ext in ZIP_EXTS -> "zip"
            ext in SEVENZ_EXTS -> "7z"
            ext in RAR_EXTS -> "rar"
            ext in TAR_EXTS || TAR_COMPRESSED.containsKey(ext) -> "tar"
            ext in CPIO_EXTS -> "cpio"
            ext in AR_EXTS -> "ar"
            ext in ARJ_EXTS -> "arj"
            SINGLE_FILE.containsKey(ext) -> "single"
            else -> null
        }
    }

    fun listEntries(file: File): List<Entry>? {
        val kind = kindOf(file.name) ?: return null
        return try {
            when (kind) {
                "zip" -> ZipFile(file).use { zf ->
                    zf.entries().asSequence()
                        .map { Entry(it.name, it.isDirectory, it.size) }
                        .toList()
                }
                "7z" -> SevenZipFile(file).use { sz ->
                    sz.entries.map { Entry(normalizeName(it.name, it.isDirectory), it.isDirectory, it.size) }
                }
                "rar" -> JunrarArchive(file).use { rar ->
                    rar.fileHeaders.map { header ->
                        Entry(
                            normalizeName(header.fileName, header.isDirectory),
                            header.isDirectory,
                            if (header.isDirectory) 0L else header.unpSize
                        )
                    }
                }
                "tar", "cpio", "ar", "arj" -> openArchiveStream(file).use { listStream(it) }
                "single" -> listOf(Entry(singleName(file.name), false, 0L))
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    fun extractAll(file: File, destDir: File): Result<File> {
        val folderName = file.nameWithoutExtension.ifEmpty { file.name }
        val targetDir = FileOps.resolveAutoRename(File(destDir, folderName))
        return try {
            targetDir.mkdirs()
            extractEntries(file, emptyList(), targetDir).map { targetDir }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun extractEntries(file: File, prefixes: List<String>, destDir: File): Result<Int> {
        val kind = kindOf(file.name)
            ?: return Result.failure(IOException("Formato no soportado: ${file.name}"))
        return try {
            val count = when (kind) {
                "zip" -> FileOps.extractZipEntries(file, prefixes, destDir)
                    .getOrElse { return Result.failure(it) }
                "7z" -> extractSevenZip(file, prefixes, destDir)
                "rar" -> extractRar(file, prefixes, destDir)
                "tar", "cpio", "ar", "arj" -> extractStreamed(file, prefixes, destDir)
                "single" -> extractSingle(file, destDir, prefixes)
                else -> return Result.failure(IOException("Formato no soportado: ${file.name}"))
            }
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun openArchiveStream(file: File): ArchiveInputStream<*> {
        val ext = extOf(file.name)
        return when {
            ext in TAR_EXTS || TAR_COMPRESSED.containsKey(ext) ->
                TarArchiveInputStream(compressorOverFile(file, TAR_COMPRESSED[ext]))
            ext in CPIO_EXTS -> CpioArchiveInputStream(BufferedInputStream(FileInputStream(file)))
            ext in AR_EXTS -> ArArchiveInputStream(BufferedInputStream(FileInputStream(file)))
            else -> ArjArchiveInputStream(BufferedInputStream(FileInputStream(file)))
        }
    }

    private fun compressorOverFile(file: File, comp: Comp?): InputStream {
        val raw = BufferedInputStream(FileInputStream(file))
        if (comp == null) return raw
        return try {
            compressorStream(raw, comp)
        } catch (e: IOException) {
            raw.close()
            throw e
        }
    }

    private fun compressorStream(input: InputStream, comp: Comp): InputStream = when (comp) {
        Comp.GZIP -> GzipCompressorInputStream(input)
        Comp.BZIP2 -> BZip2CompressorInputStream(input)
        Comp.XZ -> XZCompressorInputStream(input)
        Comp.LZMA -> LZMACompressorInputStream(input)
        Comp.ZSTD -> ZstdInputStream(input)
        Comp.Z -> ZCompressorInputStream(input)
    }

    private fun listStream(stream: ArchiveInputStream<*>): List<Entry> {
        val result = mutableListOf<Entry>()
        var next: ArchiveEntry? = stream.nextEntry
        while (next != null) {
            val name = normalizeName(next.name, next.isDirectory)
            if (name.isNotEmpty() && name != "/") {
                result.add(Entry(name, next.isDirectory, next.size))
            }
            next = stream.nextEntry
        }
        return result
    }

    private fun extractSevenZip(file: File, prefixes: List<String>, destDir: File): Int {
        var count = 0
        SevenZipFile(file).use { sz ->
            for (entry in sz.entries) {
                if (entry.isDirectory) continue
                val name = normalizeName(entry.name, false)
                if (!matches(name, prefixes)) continue
                val outFile = safeTarget(destDir, name)
                    ?: throw IOException("Entrada no permitida: ${entry.name}")
                outFile.parentFile?.mkdirs()
                sz.getInputStream(entry).use { input ->
                    BufferedOutputStream(FileOutputStream(outFile)).use { output -> input.copyTo(output) }
                }
                count++
            }
        }
        return count
    }

    private fun extractRar(file: File, prefixes: List<String>, destDir: File): Int {
        var count = 0
        JunrarArchive(file).use { rar ->
            for (header in rar.fileHeaders) {
                if (header.isDirectory) continue
                val name = normalizeName(header.fileName, false)
                if (!matches(name, prefixes)) continue
                val outFile = safeTarget(destDir, name)
                    ?: throw IOException("Entrada no permitida: ${header.fileName}")
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { rar.extractFile(header, it) }
                count++
            }
        }
        return count
    }

    private fun extractStreamed(file: File, prefixes: List<String>, destDir: File): Int {
        var count = 0
        openArchiveStream(file).use { stream ->
            var next: ArchiveEntry? = stream.nextEntry
            while (next != null) {
                val entry: ArchiveEntry = next
                val name = normalizeName(entry.name, entry.isDirectory)
                if (name.isNotEmpty() && matches(name, prefixes)) {
                    if (entry.isDirectory) {
                        File(destDir, name).mkdirs()
                    } else {
                        val outFile = safeTarget(destDir, name)
                            ?: throw IOException("Entrada no permitida: ${entry.name}")
                        outFile.parentFile?.mkdirs()
                        BufferedOutputStream(FileOutputStream(outFile)).use { output ->
                            stream.copyTo(output)
                        }
                        count++
                    }
                }
                next = stream.nextEntry
            }
        }
        return count
    }

    private fun extractSingle(file: File, destDir: File, prefixes: List<String>): Int {
        val name = singleName(file.name)
        if (!matches(name, prefixes)) return 0
        val outFile = safeTarget(destDir, name) ?: throw IOException("Entrada no permitida: $name")
        outFile.parentFile?.mkdirs()
        BufferedInputStream(FileInputStream(file)).use { raw ->
            compressorStream(raw, SINGLE_FILE.getValue(extOf(file.name))).use { input ->
                BufferedOutputStream(FileOutputStream(outFile)).use { output -> input.copyTo(output) }
            }
        }
        return 1
    }

    private fun singleName(archiveName: String): String =
        archiveName.substringBeforeLast('.').ifEmpty { "contenido" }

    private fun normalizeName(name: String, isDirectory: Boolean): String {
        var n = name.replace('\\', '/')
        while (n.startsWith("./")) n = n.substring(2)
        n = n.trimStart('/')
        if (isDirectory && !n.endsWith("/")) n += "/"
        return n
    }

    private fun matches(name: String, prefixes: List<String>): Boolean {
        if (prefixes.isEmpty()) return true
        return prefixes.any { prefix ->
            val dir = prefix.trimEnd('/')
            name.trimEnd('/') == dir || name.startsWith("$dir/")
        }
    }

    private fun safeTarget(destDir: File, entryName: String): File? {
        val canonicalDest = destDir.canonicalPath + File.separator
        val outFile = File(destDir, entryName)
        val canonical = outFile.canonicalPath
        return if (canonical == destDir.canonicalPath || canonical.startsWith(canonicalDest)) outFile else null
    }
}
