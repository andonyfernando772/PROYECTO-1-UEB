package com.example.scanprod.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Muestra la foto de un producto en un cuadro del tamaño indicado. */
@Composable
fun ProductImage(image: String?, size: Dp, modifier: Modifier = Modifier, cornerRadius: Dp = size / 5) {
    ProductPhoto(image, modifier.size(size), cornerRadius)
}

/** Muestra la foto de un producto en el espacio indicado; mientras no está cargada, muestra un icono. */
@Composable
fun ProductPhoto(image: String?, modifier: Modifier, cornerRadius: Dp = 0.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.secondaryContainer)
    ) {
        var loaded by remember(image) { mutableStateOf(false) }
        if (!loaded) {
            Icon(
                Icons.Filled.Inventory2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxSize(0.5f)
            )
        }
        if (image != null) {
            // Las imágenes de ejemplo vienen como android.resource://paquete/drawable/nombre
            val context = LocalContext.current
            val model: Any = remember(image) {
                if (image.startsWith("android.resource://")) {
                    context.resources.getIdentifier(image.substringAfterLast('/'), "drawable", context.packageName)
                        .takeIf { it != 0 } ?: image
                } else image
            }
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
