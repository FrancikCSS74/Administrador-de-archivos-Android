package com.example.filemanager

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    favorites: Set<String>,
    showThumbnails: Boolean,
    onToggleFavorite: (String) -> Unit
) {
    val context = LocalContext.current
    var refreshKey by remember { mutableIntStateOf(0) }
    var files by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var menuTarget by remember { mutableStateOf<File?>(null) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    var detailsTarget by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(favorites, refreshKey) {
        files = withContext(Dispatchers.IO) {
            favorites.mapNotNull { path ->
                File(path).takeIf { it.exists() }
            }.map { it.toFileItem() }.sortedBy { it.name.lowercase() }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Favoritos") }) }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (files.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Marca archivos o carpetas como favoritos para verlos aquí")
                }
            } else {
                LazyColumn {
                    items(files, key = { it.path }) { item ->
                        FileRow(
                            item = item,
                            favorite = true,
                            useThumbnails = showThumbnails,
                            onOpen = {
                                if (item.isDirectory) {
                                    showToast(context, "Los favoritos se abren desde Explorar")
                                } else {
                                    openFileWith(context, File(item.path))
                                }
                            },
                            onMenu = { menuTarget = File(item.path) }
                        )
                        HorizontalDivider()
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
                    MenuAction("Copiar ruta", Icons.Filled.ContentCopy) {
                        val clipboardManager =
                            context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                        clipboardManager.setPrimaryClip(
                            android.content.ClipData.newPlainText("ruta", target.absolutePath)
                        )
                        showToast(context, "Ruta copiada")
                        menuTarget = null
                    }
                    MenuAction("Quitar de favoritos", Icons.Filled.StarBorder) {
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
            Thread {
                val ok = try {
                    target.deleteRecursively()
                } catch (e: Exception) {
                    false
                }
                val activity = context as? android.app.Activity
                activity?.runOnUiThread {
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
