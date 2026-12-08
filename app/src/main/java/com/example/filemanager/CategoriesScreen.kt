package com.example.filemanager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CategoriesScreen(
    favorites: Set<String>,
    showThumbnails: Boolean,
    onToggleFavorite: (String) -> Unit,
    onOpenPath: (String) -> Unit
) {
    var selected by remember { mutableStateOf<Category?>(null) }
    val context = LocalContext.current
    val storageRoots = remember { FileOps.storageRoots(context) }
    val category = selected
    if (category == null) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text(
                        text = "Ubicaciones",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    storageRoots.forEach { root ->
                        Card(
                            onClick = { onOpenPath(root.path) },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.size(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(root.label, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = root.path,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        text = "Categorías",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
            items(Categories.all) { cat ->
                Card(
                    onClick = { selected = cat },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = cat.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    } else {
        CategoryFileList(
            category = category,
            favorites = favorites,
            showThumbnails = showThumbnails,
            onToggleFavorite = onToggleFavorite,
            onBack = { selected = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryFileList(
    category: Category,
    favorites: Set<String>,
    showThumbnails: Boolean,
    onToggleFavorite: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var files by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var forceRefresh by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<File?>(null) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    var detailsTarget by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(category, refreshKey) {
        loading = files.isEmpty()
        files = withContext(Dispatchers.IO) {
            FileOps.filesForCategory(category, forceRefresh = forceRefresh)
        }
        forceRefresh = false
        loading = false
    }

    fun deleteFile(target: File) {
        Thread {
            val ok = try {
                target.deleteRecursively()
            } catch (e: Exception) {
                false
            }
            val activity = context as? android.app.Activity
            activity?.runOnUiThread {
                showToast(context, if (ok) "Eliminado" else "No se pudo eliminar")
                FileOps.invalidateCategoryCache()
                refreshKey++
            }
        }.start()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(category.label) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        forceRefresh = true
                        refreshKey++
                    }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Actualizar")
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                files.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Sin archivos en esta categoría")
                    }
                }
                else -> {
                    LazyColumn {
                        items(files, key = { it.path }) { item ->
                            FileRow(
                                item = item,
                                favorite = item.path in favorites,
                                useThumbnails = showThumbnails,
                                onOpen = { openFileWith(context, File(item.path)) },
                                onMenu = { menuTarget = File(item.path) }
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    menuTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { menuTarget = null },
            title = { Text(target.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    MenuAction("Abrir", Icons.Filled.Description) {
                        openFileWith(context, target)
                        menuTarget = null
                    }
                    MenuAction("Compartir", Icons.Filled.Share) {
                        shareFile(context, target)
                        menuTarget = null
                    }
                    MenuAction(
                        if (target.absolutePath in favorites) "Quitar de favoritos" else "Añadir a favoritos",
                        if (target.absolutePath in favorites) Icons.Filled.StarBorder else Icons.Filled.Star
                    ) {
                        onToggleFavorite(target.absolutePath)
                        menuTarget = null
                    }
                    MenuAction("Eliminar", Icons.Filled.Delete) {
                        deleteTarget = target
                        menuTarget = null
                    }
                    MenuAction("Detalles", Icons.Filled.Info) {
                        detailsTarget = target
                        menuTarget = null
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { menuTarget = null }) { Text("Cerrar") }
            }
        )
    }

    ConfirmDeleteDialog(
        file = deleteTarget,
        onDismiss = { deleteTarget = null },
        onConfirm = { target ->
            deleteTarget = null
            deleteFile(target)
        }
    )

    DetailsDialog(file = detailsTarget, onDismiss = { detailsTarget = null })
}
