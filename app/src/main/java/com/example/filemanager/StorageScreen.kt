package com.example.filemanager

import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StorageSpace(val label: String, val totalBytes: Long, val freeBytes: Long) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0)
    val usedFraction: Float
        get() = if (totalBytes > 0) usedBytes.toFloat() / totalBytes else 0f
    val freePercent: Int
        get() = if (totalBytes > 0) ((freeBytes * 100) / totalBytes).toInt() else 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen() {
    val context = LocalContext.current
    val roots = remember { FileOps.storageRoots(context) }
    var rootIndex by remember { mutableIntStateOf(0) }
    var analysisPath by remember { mutableStateOf<String?>(null) }
    var space by remember { mutableStateOf<StorageSpace?>(null) }
    var usage by remember { mutableStateOf<List<FileOps.FolderUsage>>(emptyList()) }
    var files by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var filesMode by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var detailsTarget by remember { mutableStateOf<File?>(null) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }

    val root = roots.getOrNull(rootIndex)
    val atRoot = analysisPath == null || analysisPath == root?.path
    BackHandler(enabled = !atRoot) { analysisPath = null }

    LaunchedEffect(rootIndex, analysisPath, filesMode, refreshKey) {
        val currentRoot = roots.getOrNull(rootIndex) ?: return@LaunchedEffect
        val path = analysisPath ?: currentRoot.path
        loading = true
        space = withContext(Dispatchers.IO) {
            try {
                val stat = StatFs(currentRoot.path)
                StorageSpace(currentRoot.label, stat.totalBytes, stat.availableBytes)
            } catch (e: Exception) {
                StorageSpace(currentRoot.label, 0, 0)
            }
        }
        if (filesMode) {
            files = withContext(Dispatchers.IO) {
                try {
                    FileOps.largestFiles(File(path))
                } catch (e: Exception) {
                    emptyList()
                }
            }
        } else {
            usage = withContext(Dispatchers.IO) {
                try {
                    FileOps.folderUsage(File(path))
                } catch (e: Exception) {
                    emptyList()
                }
            }
        }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = when {
                                atRoot -> root?.label ?: "Almacenamiento"
                                else -> File(analysisPath ?: "").name
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!atRoot) {
                            Text(
                                text = analysisPath ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (!atRoot) {
                        IconButton(onClick = { analysisPath = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        FileOps.invalidateDirCache()
                        refreshKey++
                    }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Actualizar")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (roots.size > 1) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        roots.forEachIndexed { index, storageRoot ->
                            FilterChip(
                                selected = index == rootIndex,
                                onClick = {
                                    rootIndex = index
                                    analysisPath = null
                                },
                                label = { Text(storageRoot.label) }
                            )
                        }
                    }
                }
            }

            item {
                val currentSpace = space
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        if (currentSpace == null) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        } else {
                            Text(
                                text = FileOps.formatSize(currentSpace.totalBytes),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = currentSpace.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { currentSpace.usedFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "libre ${currentSpace.freePercent}% \u00B7 " +
                                    "${FileOps.formatSize(currentSpace.freeBytes)} libres de " +
                                    FileOps.formatSize(currentSpace.totalBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !filesMode,
                        onClick = { filesMode = false },
                        label = { Text("Carpetas") }
                    )
                    FilterChip(
                        selected = filesMode,
                        onClick = { filesMode = true },
                        label = { Text("Archivos") }
                    )
                }
            }

            item {
                Column {
                    Text(
                        text = if (filesMode) {
                            "Archivos más pesados"
                        } else if (atRoot) {
                            "Carpetas y archivos"
                        } else {
                            File(analysisPath ?: "").name
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (filesMode) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Ordenados por tamaño. Pulsa un archivo para ver detalles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (loading) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (filesMode) {
                if (files.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "No se encontraron archivos",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    val maxBytes = files.maxOfOrNull { it.size } ?: 0L
                    items(files, key = { it.path }) { file ->
                        StorageFileRow(
                            file = file,
                            maxBytes = maxBytes,
                            onDetails = { detailsTarget = File(file.path) },
                            onDelete = { deleteTarget = File(file.path) }
                        )
                    }
                }
            } else if (usage.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Carpeta vacía", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                val maxBytes = usage.maxOfOrNull { it.sizeBytes } ?: 0L
                items(usage, key = { it.path.ifEmpty { "aggregate-" + it.name } }) { folder ->
                    if (folder.isFile) {
                        val file = File(folder.path)
                        StorageFileRow(
                            file = file.toFileItem(),
                            maxBytes = maxBytes,
                            onDetails = { detailsTarget = file },
                            onDelete = { deleteTarget = file }
                        )
                    } else {
                        val isAggregate = folder.path.isEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isAggregate) Modifier
                                    else Modifier.clickable { analysisPath = folder.path }
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isAggregate) {
                                Icon(
                                    imageVector = Icons.Filled.InsertDriveFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp)
                                )
                            } else {
                                FolderIcon(modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.size(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = {
                                        if (maxBytes > 0) folder.sizeBytes.toFloat() / maxBytes else 0f
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = FileOps.formatSize(folder.sizeBytes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!isAggregate) {
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    ConfirmDeleteDialog(
        file = deleteTarget,
        onDismiss = { deleteTarget = null },
        onConfirm = { target ->
            deleteTarget = null
            Thread {
                val ok = try {
                    target.deleteRecursively()
                } catch (e: Exception) {
                    false
                }
                (context as? android.app.Activity)?.runOnUiThread {
                    showToast(context, if (ok) "Eliminado" else "No se pudo eliminar")
                    FileOps.invalidateDirCache()
                    FileOps.invalidateCategoryCache()
                    refreshKey++
                }
            }.start()
        }
    )

    DetailsDialog(file = detailsTarget, onDismiss = { detailsTarget = null })
}

@Composable
private fun StorageFileRow(
    file: FileItem,
    maxBytes: Long,
    onDetails: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onDetails)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${FileOps.formatSize(file.size)} \u00B7 ${FileOps.formatModified(file.lastModified)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = File(file.path).parent ?: file.path,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = {
                    if (maxBytes > 0) file.size.toFloat() / maxBytes else 0f
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
        IconButton(onClick = onDetails) {
            Icon(Icons.Filled.Info, contentDescription = "Detalles")
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = "Eliminar")
        }
    }
}
