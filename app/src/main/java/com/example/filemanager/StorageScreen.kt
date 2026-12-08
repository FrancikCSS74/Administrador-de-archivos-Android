package com.example.filemanager

import android.os.Environment
import android.os.StatFs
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StorageSpace(val totalBytes: Long, val freeBytes: Long) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0)
    val usedFraction: Float
        get() = if (totalBytes > 0) usedBytes.toFloat() / totalBytes else 0f
}

fun storageSpace(): StorageSpace {
    val dir = Environment.getExternalStorageDirectory() ?: return StorageSpace(0, 0)
    return try {
        val stat = StatFs(dir.absolutePath)
        StorageSpace(stat.totalBytes, stat.availableBytes)
    } catch (e: Exception) {
        StorageSpace(0, 0)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen() {
    var space by remember { mutableStateOf<StorageSpace?>(null) }
    var categorySizes by remember { mutableStateOf<List<Pair<Category, Long>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val (loadedSpace, loadedSizes) = withContext(Dispatchers.IO) {
            val s = storageSpace()
            val sizes = Categories.all
                .filter { it.specialDir == null }
                .map { category ->
                    category to FileOps.filesForCategory(category, limit = 2000)
                        .sumOf { it.size }
                }
            s to sizes
        }
        space = loadedSpace
        categorySizes = loadedSizes
        loading = false
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Almacenamiento") }) }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val currentSpace = space
                val maxCategory = categorySizes.maxOfOrNull { it.second } ?: 0L
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("Almacenamiento interno", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { currentSpace?.usedFraction ?: 0f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Spacer(Modifier.height(8.dp))
                            if (currentSpace != null) {
                                Text(
                                    text = "${FileOps.formatSize(currentSpace.usedBytes)} usados de ${FileOps.formatSize(currentSpace.totalBytes)} · ${FileOps.formatSize(currentSpace.freeBytes)} libres",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Text("Por categorías", style = MaterialTheme.typography.titleMedium)

                    categorySizes.forEach { (category, sizeBytes) ->
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = category.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.size(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(category.label, style = MaterialTheme.typography.bodyLarge)
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = {
                                            if (maxCategory > 0) sizeBytes.toFloat() / maxCategory else 0f
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                }
                                Spacer(Modifier.size(12.dp))
                                Text(
                                    text = FileOps.formatSize(sizeBytes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
