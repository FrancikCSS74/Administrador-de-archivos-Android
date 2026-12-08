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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (hasAllFilesAccess) {
                        AppRoot(startDirectory = externalStorageStart())
                    } else {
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

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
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
                    onToggleFavorite = ::toggleFavorite,
                    onSetShowHidden = ::setShowHidden,
                    onSetSortMode = ::setSortMode
                )
                1 -> CategoriesScreen(
                    favorites = favorites,
                    onToggleFavorite = ::toggleFavorite
                )
                else -> FavoritesScreen(
                    favorites = favorites,
                    onToggleFavorite = ::toggleFavorite
                )
            }
        }
    }
}
