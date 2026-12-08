package com.example.filemanager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File

enum class ThemeMode { SYSTEM, LIGHT, DARK }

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
            if (hasAllFilesAccess) {
                AppRoot(startDirectory = externalStorageStart())
            } else {
                MaterialTheme(
                    colorScheme = lightColorScheme(primary = Color(0xFF149C50), secondary = Color(0xFF28C870))
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        PermissionScreen(onRequest = { requestAllFilesAccess() })
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermission()
    }

    private fun externalStorageStart(): File {
        val external = Environment.getExternalStorageDirectory()
        return if (external != null && external.canRead()) external else filesDir.parentFile ?: filesDir
    }

    private fun requestAllFilesAccess() {
        val intent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName")
        )
        try {
            storagePermissionLauncher.launch(intent)
        } catch (e: Exception) {
            storagePermissionLauncher.launch(
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            )
        }
    }
}

@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FolderIcon(modifier = Modifier.size(72.dp))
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

@Composable
fun AppRoot(startDirectory: File) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("filemanager", Context.MODE_PRIVATE) }
    var tab by remember { mutableIntStateOf(0) }
    var showHidden by remember { mutableStateOf(prefs.getBoolean("show_hidden", false)) }
    var sortMode by remember {
        mutableStateOf(
            runCatching {
                SortMode.valueOf(prefs.getString("sort_mode", SortMode.NAME_ASC.name)!!)
            }.getOrDefault(SortMode.NAME_ASC)
        )
    }
    var favorites by remember {
        mutableStateOf(prefs.getStringSet("favorites", emptySet())!!.toSet())
    }
    var themeMode by remember {
        mutableStateOf(
            runCatching {
                ThemeMode.valueOf(prefs.getString("theme_mode", ThemeMode.SYSTEM.name)!!)
            }.getOrDefault(ThemeMode.SYSTEM)
        )
    }
    var showThumbnails by remember { mutableStateOf(prefs.getBoolean("show_thumbnails", false)) }
    var viewMode by remember {
        mutableStateOf(
            runCatching {
                ViewMode.valueOf(prefs.getString("view_mode", ViewMode.LIST.name)!!)
            }.getOrDefault(ViewMode.LIST)
        )
    }
    var pendingPath by remember { mutableStateOf<String?>(null) }

    fun toggleViewMode() {
        val next = if (viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
        viewMode = next
        prefs.edit().putString("view_mode", next.name).apply()
    }

    fun setShowThumbnails(value: Boolean) {
        showThumbnails = value
        prefs.edit().putBoolean("show_thumbnails", value).apply()
    }

    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    fun toggleFavorite(path: String) {
        val updated = if (path in favorites) favorites - path else favorites + path
        favorites = updated
        prefs.edit().putStringSet("favorites", updated).apply()
    }

    fun setShowHidden(value: Boolean) {
        showHidden = value
        prefs.edit().putBoolean("show_hidden", value).apply()
    }

    fun setSortMode(mode: SortMode) {
        sortMode = mode
        prefs.edit().putString("sort_mode", mode.name).apply()
    }

    fun cycleTheme() {
        val next = ThemeMode.entries[(themeMode.ordinal + 1) % ThemeMode.entries.size]
        themeMode = next
        prefs.edit().putString("theme_mode", next.name).apply()
    }

    val colorScheme = if (useDarkTheme) {
        darkColorScheme(
            primary = Color(0xFF28C870),
            secondary = Color(0xFF55D98F)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF149C50),
            secondary = Color(0xFF28C870)
        )
    }
    MaterialTheme(colorScheme = colorScheme) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { FolderIcon(modifier = Modifier.size(24.dp)) },
                        label = { Text("Explorar") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Filled.Apps, contentDescription = null) },
                        label = { Text("Categorías") }
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Icon(Icons.Filled.Star, contentDescription = null) },
                        label = { Text("Favoritos") }
                    )
                    NavigationBarItem(
                        selected = tab == 3,
                        onClick = { tab = 3 },
                        icon = { Icon(Icons.Filled.Storage, contentDescription = null) },
                        label = { Text("Espacio") }
                    )
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when (tab) {
                    0 -> FileBrowserScreen(
                        startDirectory = startDirectory,
                        showHidden = showHidden,
                        sortMode = sortMode,
                        favorites = favorites,
                        themeMode = themeMode,
                        showThumbnails = showThumbnails,
                        viewMode = viewMode,
                        navigateTarget = pendingPath,
                        onNavigateHandled = { pendingPath = null },
                        onToggleFavorite = ::toggleFavorite,
                        onSetShowHidden = ::setShowHidden,
                        onSetSortMode = ::setSortMode,
                        onCycleTheme = ::cycleTheme,
                        onSetShowThumbnails = ::setShowThumbnails,
                        onToggleViewMode = ::toggleViewMode
                    )
                    1 -> CategoriesScreen(
                        favorites = favorites,
                        showThumbnails = showThumbnails,
                        onToggleFavorite = ::toggleFavorite,
                        onOpenPath = { path ->
                            pendingPath = path
                            tab = 0
                        }
                    )
                    2 -> FavoritesScreen(
                        favorites = favorites,
                        showThumbnails = showThumbnails,
                        onToggleFavorite = ::toggleFavorite
                    )
                    else -> StorageScreen()
                }
            }
        }
    }
}
