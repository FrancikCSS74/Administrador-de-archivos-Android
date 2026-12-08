package com.example.filemanager

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.io.File

private const val FAVORITE_COLOR = 0xFFFFB300
private const val SEARCH_DEBOUNCE_MS = 300L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    startDirectory: File,
    showHidden: Boolean,
    sortMode: SortMode,
    favorites: Set<String>,
    themeMode: ThemeMode,
    onToggleFavorite: (String) -> Unit,
    onSetShowHidden: (Boolean) -> Unit,
    onSetSortMode: (SortMode) -> Unit,
    onCycleTheme: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val startPath = startDirectory.absolutePath
    var currentPath by rememberSaveable { mutableStateOf(startPath) }
    var cacheVersion by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var searchActive by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var clipboard by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<File?>(null) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    var detailsTarget by remember { mutableStateOf<File?>(null) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    val scrollPositions = remember { mutableStateMapOf<String, Int>() }
    val storages = remember { FileOps.storageRoots(context).filter { it.path != startPath } }

    LaunchedEffect(currentPath, showHidden, sortMode, cacheVersion) {
        loading = FileOps.peekDirCache(File(currentPath), showHidden, sortMode) == null
        withContext(Dispatchers.IO) {
            FileOps.listItemsCached(File(currentPath), showHidden, sortMode)
        }
        cacheVersion++
        loading = false
    }

    val debouncedQuery by produceState(initialValue = "") {
        snapshotFlow { query }.collectLatest { q ->
            if (q.isBlank()) {
                value = ""
            } else {
                delay(SEARCH_DEBOUNCE_MS)
                value = q
            }
        }
    }

    val searchResults by produceState<List<FileItem>?>(null, debouncedQuery, currentPath, showHidden) {
        if (debouncedQuery.isBlank()) {
            value = null
        } else {
            val term = debouncedQuery
            value = withContext(Dispatchers.IO) {
                File(currentPath).walkTopDown().maxDepth(5)
                    .filter {
                        it.isFile && (showHidden || !it.name.startsWith(".")) &&
                            it.name.contains(term, ignoreCase = true)
                    }
                    .take(300)
                    .toList()
            }.map { it.toFileItem() }
        }
    }

    fun runOp(successMessage: String, work: () -> Boolean) {
        Thread {
            val ok = try {
                work()
            } catch (e: Exception) {
                false
            }
            activity?.runOnUiThread {
                showToast(context, if (ok) successMessage else "No se pudo completar la operación")
                if (ok) {
                    FileOps.invalidateDirCache()
                    FileOps.invalidateCategoryCache()
                }
                cacheVersion++
            }
        }.start()
    }

    fun goUp() {
        val parent = File(currentPath).parentFile
        currentPath = when {
            parent == null -> startPath
            parent.absolutePath == "/" && currentPath != startPath -> startPath
            else -> parent.absolutePath
        }
    }

    BackHandler(enabled = currentPath != startPath || searchActive) {
        if (searchActive) {
            searchActive = false
            query = ""
        } else {
            goUp()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            currentPath == startPath -> "Inicio"
                            currentPath.startsWith(startPath) ->
                                currentPath.removePrefix(startPath).trim('/').substringBefore('/')
                            else -> storages.firstOrNull { currentPath.startsWith(it.path) }?.label
                                ?: currentPath
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (currentPath != "/") {
                        IconButton(onClick = { goUp() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                        }
                    } else {
                        IconButton(onClick = { currentPath = startPath }) {
                            Icon(Icons.Filled.Home, contentDescription = "Inicio")
                        }
                    }
                },
                actions = {
                    if (clipboard != null) {
                        IconButton(onClick = {
                            val (source, isMove) = clipboard!!
                            val message = if (isMove) "Elemento movido" else "Elemento copiado"
                            runOp(message) {
                                val target = File(File(currentPath), source.name)
                                val result = if (isMove) {
                                    FileOps.moveRecursively(source, target)
                                } else {
                                    FileOps.copyRecursively(source, target)
                                }
                                if (result.isSuccess) {
                                    clipboard = null
                                    true
                                } else {
                                    false
                                }
                            }
                        }) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = "Pegar")
                        }
                    }
                    IconButton(onClick = {
                        searchActive = !searchActive
                        if (!searchActive) query = ""
                    }) {
                        Icon(
                            if (searchActive) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Buscar"
                        )
                    }
                    Box {
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(Icons.Filled.Sort, contentDescription = "Ordenar")
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Nombre (A-Z)") },
                                onClick = { onSetSortMode(SortMode.NAME_ASC); sortMenuOpen = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Nombre (Z-A)") },
                                onClick = { onSetSortMode(SortMode.NAME_DESC); sortMenuOpen = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Tamaño (mayor primero)") },
                                onClick = { onSetSortMode(SortMode.SIZE_DESC); sortMenuOpen = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Fecha (reciente primero)") },
                                onClick = { onSetSortMode(SortMode.MODIFIED_DESC); sortMenuOpen = false }
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { moreMenuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Más opciones")
                        }
                        DropdownMenu(expanded = moreMenuOpen, onDismissRequest = { moreMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (showHidden) "Ocultar archivos ocultos" else "Mostrar archivos ocultos") },
                                onClick = {
                                    onSetShowHidden(!showHidden)
                                    moreMenuOpen = false
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Tema: " + when (themeMode) {
                                            ThemeMode.SYSTEM -> "Sistema"
                                            ThemeMode.LIGHT -> "Claro"
                                            ThemeMode.DARK -> "Oscuro"
                                        }
                                    )
                                },
                                onClick = {
                                    onCycleTheme()
                                    moreMenuOpen = false
                                }
                            )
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
            if (searchActive) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    singleLine = true,
                    placeholder = { Text("Buscar en esta carpeta") },
                    trailingIcon = {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Limpiar")
                        }
                    }
                )
            }
            BreadcrumbBar(
                currentPath = currentPath,
                startPath = startPath,
                onSelect = { currentPath = it }
            )
            HorizontalDivider()

            val searchList = searchResults
            if (searchList != null) {
                if (searchList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Sin resultados para «$query»", style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    LazyColumn {
                        items(searchList, key = { it.path }, contentType = { if (it.isDirectory) "dir" else "file" }) { item ->
                            FileRow(
                                item = item,
                                favorite = item.path in favorites,
                                onOpen = {
                                    if (item.isDirectory) {
                                        currentPath = item.path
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
            } else {
                AnimatedContent(
                    targetState = currentPath,
                    transitionSpec = {
                        val entering = targetState.startsWith(initialState)
                        if (entering) {
                            (slideInHorizontally(tween(200)) { it / 3 } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(200)) { -it / 3 } + fadeOut(tween(200)))
                        } else {
                            (slideInHorizontally(tween(200)) { -it / 3 } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(200)))
                        }
                    },
                    label = "folder"
                ) { path ->
                    FolderContent(
                        path = path,
                        startPath = startPath,
                        storages = storages,
                        cacheVersion = cacheVersion,
                        showHidden = showHidden,
                        sortMode = sortMode,
                        favorites = favorites,
                        loading = loading,
                        scrollPositions = scrollPositions,
                        onNavigate = { currentPath = it },
                        onOpenFile = { openFileWith(context, File(it)) },
                        onMenu = { menuTarget = File(it) }
                    )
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
                    if (target.isDirectory) {
                        MenuAction("Abrir", Icons.Filled.Folder) {
                            currentPath = target.absolutePath
                            menuTarget = null
                        }
                    } else {
                        MenuAction("Abrir", Icons.Filled.Description) {
                            openFileWith(context, target)
                            menuTarget = null
                        }
                    }
                    if (target.isFile) {
                        MenuAction("Compartir", Icons.Filled.Share) {
                            shareFile(context, target)
                            menuTarget = null
                        }
                    }
                    MenuAction("Copiar", Icons.Filled.ContentCopy) {
                        clipboard = target to false
                        menuTarget = null
                        showToast(context, "Copia pendiente: navega y pulsa pegar")
                    }
                    MenuAction("Mover", Icons.Filled.FolderCopy) {
                        clipboard = target to true
                        menuTarget = null
                        showToast(context, "Movimiento pendiente: navega y pulsa pegar")
                    }
                    MenuAction(
                        if (target.absolutePath in favorites) "Quitar de favoritos" else "Añadir a favoritos",
                        if (target.absolutePath in favorites) Icons.Filled.StarBorder else Icons.Filled.Star
                    ) {
                        onToggleFavorite(target.absolutePath)
                        menuTarget = null
                    }
                    MenuAction("Renombrar", Icons.Filled.DriveFileRenameOutline) {
                        renameTarget = target
                        menuTarget = null
                    }
                    if (target.name.endsWith(".zip", ignoreCase = true)) {
                        MenuAction("Descomprimir aquí", Icons.Filled.Unarchive) {
                            val parent = target.parentFile
                            menuTarget = null
                            if (parent != null) {
                                runOp("Descomprimido") {
                                    FileOps.unzip(target, parent).isSuccess
                                }
                            }
                        }
                    } else {
                        MenuAction("Comprimir en ZIP", Icons.Filled.Archive) {
                            val parent = target.parentFile
                            menuTarget = null
                            if (parent != null) {
                                val base = if (target.isDirectory) target.name else target.nameWithoutExtension
                                runOp("Comprimido en ZIP") {
                                    FileOps.zipFiles(target, File(parent, "$base.zip")).isSuccess
                                }
                            }
                        }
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
                            showToast(context, "Ya existe un archivo con ese nombre")
                        } else {
                            renameTarget = null
                            runOp("Renombrado") { target.renameTo(renamed) }
                        }
                    }
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancelar") }
            }
        )
    }

    ConfirmDeleteDialog(
        file = deleteTarget,
        onDismiss = { deleteTarget = null },
        onConfirm = { target ->
            deleteTarget = null
            runOp("Eliminado") { target.deleteRecursively() }
        }
    )

    DetailsDialog(file = detailsTarget, onDismiss = { detailsTarget = null })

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
                        val newDir = File(File(currentPath), folderName.trim())
                        if (newDir.exists()) {
                            showToast(context, "Ya existe un elemento con ese nombre")
                        } else {
                            showCreateFolder = false
                            runOp("Carpeta creada") { newDir.mkdirs() }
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
private fun FolderContent(
    path: String,
    startPath: String,
    storages: List<FileOps.StorageRoot>,
    cacheVersion: Int,
    showHidden: Boolean,
    sortMode: SortMode,
    favorites: Set<String>,
    loading: Boolean,
    scrollPositions: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Int>,
    onNavigate: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onMenu: (String) -> Unit
) {
    val items = remember(path, cacheVersion, showHidden, sortMode) {
        FileOps.peekDirCache(File(path), showHidden, sortMode) ?: emptyList()
    }
    val listState = remember(path) { LazyListState(scrollPositions[path] ?: 0) }
    DisposableEffect(path) {
        onDispose { scrollPositions[path] = listState.firstVisibleItemIndex }
    }

    when {
        items.isEmpty() && loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        items.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Carpeta vacía", style = MaterialTheme.typography.bodyLarge)
            }
        }
        else -> {
            LazyColumn(state = listState) {
                if (path == startPath && storages.isNotEmpty()) {
                    item("storages-title") {
                        Text(
                            text = "Ubicaciones",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(storages, key = { "storage-${it.path}" }, contentType = { "storage" }) { storage ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigate(storage.path) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SdCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(Modifier.size(12.dp))
                            Text(storage.label, style = MaterialTheme.typography.bodyLarge)
                        }
                        HorizontalDivider()
                    }
                    item("storages-divider") {
                        HorizontalDivider(thickness = 2.dp)
                    }
                }
                items(items, key = { it.path }, contentType = { if (it.isDirectory) "dir" else "file" }) { item ->
                    FileRow(
                        item = item,
                        favorite = item.path in favorites,
                        onOpen = {
                            if (item.isDirectory) onNavigate(item.path) else onOpenFile(item.path)
                        },
                        onMenu = { onMenu(item.path) }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
fun MenuAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.size(12.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun FileRow(
    item: FileItem,
    favorite: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileThumbnail(item = item, modifier = Modifier.size(40.dp))
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (favorite) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "Favorito",
                tint = Color(FAVORITE_COLOR),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.size(6.dp))
        }
        IconButton(onClick = onMenu) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Opciones")
        }
    }
}

@Composable
private fun BreadcrumbBar(currentPath: String, startPath: String, onSelect: (String) -> Unit) {
    val segments = remember(currentPath, startPath) {
        buildList {
            if (currentPath.startsWith(startPath)) {
                add(startPath to "Inicio")
                val relative = currentPath.removePrefix(startPath).trim('/')
                if (relative.isNotEmpty()) {
                    var accumulator = startPath.trimEnd('/')
                    relative.split('/').forEach { segment ->
                        accumulator = "$accumulator/$segment"
                        add(accumulator to segment)
                    }
                }
            } else {
                var accumulator = ""
                currentPath.trim('/').split('/').forEach { segment ->
                    accumulator = "$accumulator/$segment"
                    add(accumulator to segment)
                }
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        segments.forEachIndexed { index, (path, label) ->
            if (index > 0) {
                Text(
                    text = "›",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (index == segments.lastIndex) FontWeight.Bold else FontWeight.Normal
                ),
                color = if (index == segments.lastIndex) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                modifier = Modifier.clickable { onSelect(path) }
            )
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    file: File?,
    onDismiss: () -> Unit,
    onConfirm: (File) -> Unit
) {
    if (file == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Eliminar") },
        text = { Text("¿Eliminar «${file.name}»? Esta acción no se puede deshacer.") },
        confirmButton = {
            TextButton(onClick = { onConfirm(file) }) { Text("Eliminar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun DetailsDialog(file: File?, onDismiss: () -> Unit) {
    if (file == null) return
    var stats by remember(file) { mutableStateOf<DirStats?>(null) }
    LaunchedEffect(file) {
        if (file.isDirectory) {
            stats = withContext(Dispatchers.IO) { FileOps.dirStats(file) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Detalles", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailLine("Nombre", file.name)
                DetailLine("Tipo", if (file.isDirectory) "Carpeta" else "Archivo")
                if (file.isDirectory) {
                    val s = stats
                    if (s != null) {
                        DetailLine("Contenido", "${s.fileCount} archivos · ${FileOps.formatSize(s.totalBytes)}")
                    } else {
                        DetailLine("Contenido", "Calculando…")
                    }
                } else {
                    DetailLine("Tamaño", FileOps.formatSize(file.length()))
                }
                DetailLine("Modificado", FileOps.formatModified(file.lastModified()))
                DetailLine("Ruta", file.absolutePath)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}
