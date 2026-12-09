package com.example.filemanager

import android.os.Environment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.graphics.vector.ImageVector
import java.io.File

data class Category(
    val label: String,
    val icon: ImageVector,
    val extensions: Set<String>? = null,
    val specialDir: File? = null
)

object Categories {
    val all: List<Category> = listOf(
        Category(
            "Imágenes", Icons.Filled.Image,
            setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic")
        ),
        Category(
            "Videos", Icons.Filled.Videocam,
            setOf("mp4", "mkv", "avi", "3gp", "webm", "mov")
        ),
        Category(
            "Audio", Icons.Filled.MusicNote,
            setOf("mp3", "wav", "ogg", "flac", "m4a", "aac")
        ),
        Category(
            "Documentos", Icons.Filled.Description,
            setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml", "epub")
        ),
        Category("APK", Icons.Filled.Android, setOf("apk")),
        Category(
            "Comprimidos", Icons.Filled.Archive,
            setOf(
                "zip", "zipx", "jar", "mtz", "rar", "rar5", "7z",
                "tar", "tgz", "tbz", "tbz2", "txz", "tzst",
                "gz", "bz2", "xz", "lzma", "zst", "cpio", "ar", "deb", "arj"
            )
        ),
        Category(
            "Descargas", Icons.Filled.Download,
            specialDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        )
    )
}
