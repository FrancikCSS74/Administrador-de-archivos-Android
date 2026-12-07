package com.example.filemanager

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : ComponentActivity() {

    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshPermission()
        }

    private var hasAllFilesAccess by mutableStateOf(false)

    private fun refreshPermission() {
        hasAllFilesAccess = Environment.isExternalStorageManager()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshPermission()
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (hasAllFilesAccess) {
                        FileBrowser(startDirectory = externalStorageStart())
                    } else {
                        PermissionScreen(onRequest = { requestAllFilesAccess() })
                    }
                }
            }
        }
    }

    private fun externalStorageStart(): File {
        val external = Environment.getExternalStorageDirectory()
        return if (external != null && external.canRead()) external else filesDir.parentFile ?: filesDir
    }

    private fun requestAllFilesAccess() {
        val intent = Intent(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName")
        )
        try {
            storagePermissionLauncher.launch(intent)
        } catch (e: Exception) {
            storagePermissionLauncher.launch(
                Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            )
        }
    }
}

@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.size(16.dp))
        Text(
            text = "Se necesita acceso a todos los archivos para explorar tu almacenamiento.",
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(Modifier.size(24.dp))
        Button(onClick = onRequest) {
            Text("Conceder acceso")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowser(startDirectory: File) {
    val context = LocalContext.current
    var currentDir by remember { mutableStateOf(startDirectory) }
    var entries by remember { mutableStateOf(FileOps.listSorted(currentDir)) }
    var clipboard by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<File?>(null) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }

    fun refresh() {
        entries = FileOps.listSorted(currentDir)
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun openFile(file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, FileOps.mimeTypeOf(file))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            toast("No hay una app para abrir este archivo")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = currentDir.absolutePath,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (currentDir.absolutePath != "/") {
                        IconButton(onClick = {
                            currentDir = currentDir.parentFile ?: startDirectory
                            refresh()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                        }
                    } else {
                        IconButton(onClick = {
                            currentDir = startDirectory
                            refresh()
                        }) {
                            Icon(Icons.Filled.Home, contentDescription = "Inicio")
                        }
                    }
                },
                actions = {
                    if (clipboard != null) {
                        IconButton(onClick = {
                            val (source, isMove) = clipboard!!
                            val target = File(currentDir, source.name)
                            val result = if (isMove) {
                                FileOps.moveRecursively(source, target)
                            } else {
                                FileOps.copyRecursively(source, target)
                            }
                            result.fold(
                                onSuccess = {
                                    clipboard = null
                                    refresh()
                                    toast(if (isMove) "Elemento movido" else "Elemento copiado")
                                },
                                onFailure = { toast("Error: ${it.message}") }
                            )
                        }) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = "Pegar")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateFolder = true }) {
                Icon(Icons.Filled.CreateNewFolder, contentDescription = "Nueva carpeta")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (entries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Carpeta vacía", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                LazyColumn {
                    items(entries, key = { it.absolutePath }) { file ->
                        FileRow(
                            file = file,
                            onOpen = {
                                if (file.isDirectory) {
                                    currentDir = file
                                    refresh()
                                } else {
                                    openFile(file)
                                }
                            },
                            onMenu = { menuTarget = file }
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
            title = { Text(target.name) },
            text = {
                Column {
                    if (target.isDirectory) {
                        MenuAction("Abrir") {
                            currentDir = target
                            refresh()
                            menuTarget = null
                        }
                    } else {
                        MenuAction("Abrir con otra app") {
                            openFile(target)
                            menuTarget = null
                        }
                    }
                    MenuAction("Copiar") {
                        clipboard = target to false
                        menuTarget = null
                        toast("Copia pendiente: navega y pulsa pegar")
                    }
                    MenuAction("Mover") {
                        clipboard = target to true
                        menuTarget = null
                        toast("Movimiento pendiente: navega y pulsa pegar")
                    }
                    MenuAction("Renombrar") {
                        renameTarget = target
                        menuTarget = null
                    }
                    MenuAction("Eliminar") {
                        deleteTarget = target
                        menuTarget = null
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { menuTarget = null }) { Text("Cerrar") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Renombrar") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank() && newName != target.name,
                    onClick = {
                        val renamed = File(target.parentFile, newName.trim())
                        if (renamed.exists()) {
                            toast("Ya existe un archivo con ese nombre")
                        } else if (target.renameTo(renamed)) {
                            renameTarget = null
                            refresh()
                        } else {
                            toast("No se pudo renombrar")
                        }
                    }
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancelar") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Eliminar") },
            text = { Text("¿Eliminar «${target.name}»? Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    if (target.deleteRecursively()) {
                        toast("Eliminado")
                    } else {
                        toast("No se pudo eliminar")
                    }
                    deleteTarget = null
                    refresh()
                }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancelar") }
            }
        )
    }

    if (showCreateFolder) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolder = false },
            title = { Text("Nueva carpeta") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    singleLine = true,
                    label = { Text("Nombre") }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = folderName.isNotBlank(),
                    onClick = {
                        val newDir = File(currentDir, folderName.trim())
                        if (newDir.exists()) {
                            toast("Ya existe un elemento con ese nombre")
                        } else if (newDir.mkdirs()) {
                            showCreateFolder = false
                            refresh()
                        } else {
                            toast("No se pudo crear la carpeta")
                        }
                    }
                ) { Text("Crear") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolder = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun MenuAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    )
}

@Composable
private fun FileRow(file: File, onOpen: () -> Unit, onMenu: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = fileIcon(file),
            contentDescription = null,
            tint = if (file.isDirectory) MaterialTheme.colorScheme.primary else Color.Gray,
            modifier = Modifier.size(32.dp)
        )
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (file.isDirectory) {
                    "Carpeta · ${FileOps.formatModified(file.lastModified())}"
                } else {
                    "${FileOps.formatSize(file.length())} · ${FileOps.formatModified(file.lastModified())}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onMenu) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Opciones")
        }
    }
}

private fun fileIcon(file: File): ImageVector =
    if (file.isDirectory) Icons.Filled.Folder else Icons.Filled.Description
