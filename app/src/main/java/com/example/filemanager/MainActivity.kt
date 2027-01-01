package com.example.filemanager

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Environment
import android.os.RemoteException
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

enum class ThemeMode { SYSTEM, LIGHT, DARK }

class MainActivity : ComponentActivity() {

    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshPermission()
        }

    private val legacyStoragePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshPermission()
        }

    private var hasAllFilesAccess by mutableStateOf(false)
    private var shizukuBusy by mutableStateOf(false)
    private var shizukuMessage by mutableStateOf<String?>(null)

    private var userServiceBound = false
    private var grantAfterConnect = false
    private var storageService: IStorageService? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(packageName, StorageUserService::class.java.name)
        ).daemon(false).processNameSuffix("storage").tag("storage")
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        userServiceBound = false
        storageService = null
        grantAfterConnect = false
        if (shizukuBusy) {
            shizukuBusy = false
            shizukuMessage = "Shizuku se detuvo."
        }
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
            shizukuBusy = false
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                grantStorageWithShizuku()
            } else {
                shizukuMessage = "Permiso de Shizuku denegado."
            }
        }
    }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) {
                grantAfterConnect = false
                shizukuBusy = false
                shizukuMessage = "Shizuku devolvió un servicio vacío."
                return
            }
            userServiceBound = true
            val service = IStorageService.Stub.asInterface(binder)
            storageService = service
            if (grantAfterConnect) {
                grantAfterConnect = false
                executeStorageGrant(service)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userServiceBound = false
            storageService = null
            grantAfterConnect = false
            if (shizukuBusy) {
                shizukuBusy = false
                shizukuMessage = "Shizuku se desconectó."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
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
                        PermissionScreen(
                            onRequest = { requestAllFilesAccess() },
                            onRequestShizuku = { requestStorageWithShizuku() },
                            shizukuBusy = shizukuBusy,
                            shizukuMessage = shizukuMessage
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermission()
    }

    override fun onDestroy() {
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        if (userServiceBound || grantAfterConnect) {
            runCatching {
                Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true)
            }
            userServiceBound = false
            storageService = null
            grantAfterConnect = false
        }
        super.onDestroy()
    }

    private fun refreshPermission() {
        hasAllFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun externalStorageStart(): File {
        val external = Environment.getExternalStorageDirectory()
        return if (external != null && external.canRead()) external else filesDir.parentFile ?: filesDir
    }

    private fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            legacyStoragePermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
            return
        }
        val intent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName")
        )
        try {
            storagePermissionLauncher.launch(intent)
        } catch (e: Exception) {
            try {
                storagePermissionLauncher.launch(
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                )
            } catch (e: Exception) {
                shizukuMessage = "No se pudo abrir la configuración de almacenamiento."
            }
        }
    }

    private fun requestStorageWithShizuku() {
        if (shizukuBusy) return
        shizukuMessage = null
        try {
            if (Shizuku.isPreV11()) {
                shizukuMessage = "Esta versión de Shizuku no es compatible."
                return
            }
            if (!Shizuku.pingBinder()) {
                shizukuMessage = "Abre Shizuku e inicia el servicio, luego inténtalo de nuevo."
                return
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                if (Shizuku.shouldShowRequestPermissionRationale()) {
                    shizukuMessage = "Permiso de Shizuku denegado."
                } else {
                    shizukuBusy = true
                    Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
                }
                return
            }
            grantStorageWithShizuku()
        } catch (e: Exception) {
            shizukuBusy = false
            shizukuMessage = "No se pudo conectar con Shizuku: ${e.message}"
        }
    }

    private fun grantStorageWithShizuku() {
        if (shizukuBusy) return
        val service = storageService
        if (service != null) {
            executeStorageGrant(service)
            return
        }
        grantAfterConnect = true
        try {
            if (Shizuku.getVersion() < 10) {
                grantAfterConnect = false
                shizukuMessage = "Esta versión de Shizuku no es compatible."
                return
            }
            shizukuBusy = true
            Shizuku.bindUserService(userServiceArgs, userServiceConnection)
        } catch (e: Exception) {
            grantAfterConnect = false
            shizukuBusy = false
            shizukuMessage = "No se pudo conectar con Shizuku: ${e.message}"
        }
    }

    private fun executeStorageGrant(service: IStorageService) {
        shizukuBusy = true
        shizukuMessage = null
        lifecycleScope.launch {
            val error = withContext(Dispatchers.IO) {
                try {
                    service.grantStorageAccess(packageName)
                } catch (e: RemoteException) {
                    e.message ?: "Error de comunicación con Shizuku"
                } catch (e: Exception) {
                    e.message ?: e.javaClass.simpleName
                }
            }
            shizukuBusy = false
            refreshPermission()
            shizukuMessage = when {
                !error.isNullOrEmpty() -> "No se pudo conceder el acceso: $error"
                hasAllFilesAccess -> "Acceso de almacenamiento concedido con Shizuku."
                else -> "Shizuku ejecutó el comando, pero Android aún no reconoce el permiso."
            }
        }
    }

    companion object {
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 1001
    }
}

@Composable
fun PermissionScreen(
    onRequest: () -> Unit,
    onRequestShizuku: () -> Unit,
    shizukuBusy: Boolean,
    shizukuMessage: String?
) {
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
            Text("Conceder desde ajustes")
        }
        Spacer(Modifier.size(12.dp))
        Button(onClick = onRequestShizuku, enabled = !shizukuBusy) {
            Text(if (shizukuBusy) "Concediendo…" else "Usar Shizuku")
        }
        shizukuMessage?.takeIf { it.isNotEmpty() }?.let { message ->
            Spacer(Modifier.size(16.dp))
            Text(text = message, style = MaterialTheme.typography.bodySmall)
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
