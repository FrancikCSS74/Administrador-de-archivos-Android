package com.example.filemanager

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource

@Composable
fun FolderIcon(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_folder),
        contentDescription = null,
        tint = Color.Unspecified,
        modifier = modifier
    )
}
