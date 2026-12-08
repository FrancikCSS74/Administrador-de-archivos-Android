package com.example.filemanager

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

data class ZipEntryInfo(val name: String, val isDirectory: Boolean, val size: Long)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZipBrowserScreen(
    zipFile: File,
    onClose: () -> Unit,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var prefix by rememberSaveable { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<ZipEntryInfo>?>(null) }
    var extractTarget by remember { mutableStateOf<ZipEntryInfo?>(null) }
    val destDir = zipFile.parentFile

    LaunchedEffect(zipFile) {
        entries = withContext(Dispatchers.IO) {
            try {
                ZipFile(zipFile).use { zf ->
                    zf.entries().asSequence()
                        .map { ZipEntryInfo(it.name, it.isDirectory, it.size) }
                        .toList()
                }
            } catch (e: Exception) {
                null
            }
        }
    }

    fun runExtract(message: String, prefixes: List<String>) {
        Thread {
            val result = destDir?.let { FileOps.extractZipEntries(zipFile, prefixes, it) }
            activity?.runOnUiThread {
                val ok = result?.getOrDefault(0) ?: 0
                showToast(context, if (ok > 0) message else "No se pudo extraer")
                onChanged()
                onClose()
            }
        }.start()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (prefix.isEmpty()) zipFile.name
                        else zipFile.name + " › " + prefix.trimEnd('/').substringAfterLast('/'),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (prefix.isEmpty()) {
                            onClose()
                        } else {
                            prefix = prefix.dropLast(1).substringBeforeLast('/').let {
                                if (it.isEmpty()) "" else "$it/"
                            }
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        Thread {
                            val result = destDir?.let { FileOps.unzip(zipFile, it) }
                            activity?.runOnUiThread {
                                showToast(
                                    context,
                                    if (result?.isSuccess == true) "Extraído" else "No se pudo extraer"
                                )
                                onChanged()
                                onClose()
                            }
                        }.start()
                    }) {
                        Icon(Icons.Filled.Unarchive, contentDescription = "Extraer todo aquí")
                    }
                }
            )
        }
    ) { padding ->
        val all = entries
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                all == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                else -> {
                    val dirs = linkedSetOf<String>()
                    val files = mutableListOf<ZipEntryInfo>()
                    all.filter { it.name.startsWith(prefix) && it.name != prefix }
                        .forEach { entry ->
                            val relative = entry.name.removePrefix(prefix)
                            if (relative.contains('/')) {
                                dirs.add(prefix + relative.substringBefore('/') + "/")
                            } else if (!entry.isDirectory) {
                                files.add(entry)
                            }
                        }
                    if (dirs.isEmpty() && files.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Carpeta vacía", style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        LazyColumn {
                            items(dirs.sorted(), key = { "dir-$it" }) { dir ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { prefix = dir }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(Modifier.size(12.dp))
                                    Text(
                                        text = dir.removePrefix(prefix).trimEnd('/'),
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                HorizontalDivider()
                            }
                            items(files, key = { "file-${it.name}" }) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { extractTarget = entry }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = Color.Gray,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(Modifier.size(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.name.removePrefix(prefix),
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = FileOps.formatSize(entry.size),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    extractTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { extractTarget = null },
            title = { Text("Extraer archivo", maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Text(
                    "Se extraerá «${entry.name.removePrefix(prefix)}» en la carpeta donde está el ZIP."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    extractTarget = null
                    runExtract("Extraído", listOf(entry.name))
                }) { Text("Extraer") }
            },
            dismissButton = {
                TextButton(onClick = { extractTarget = null }) { Text("Cancelar") }
            }
        )
    }
}
