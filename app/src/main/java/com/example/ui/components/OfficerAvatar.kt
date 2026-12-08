package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Composable
fun OfficerAvatar(
    name: String,
    fotoProfil: String,
    size: Dp = 46.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cleanFoto = fotoProfil.trim()
    val safeHttpsFoto = when {
        cleanFoto.startsWith("https://", ignoreCase = true) -> cleanFoto
        cleanFoto.startsWith("http://", ignoreCase = true) -> "https://" + cleanFoto.removePrefix("http://").removePrefix("HTTP://")
        else -> cleanFoto
    }
    val confinedLocalFile = remember(cleanFoto) {
        if (!cleanFoto.startsWith("/")) {
            null
        } else {
            runCatching {
                val baseCanonical = context.filesDir.canonicalPath
                val targetFile = java.io.File(cleanFoto)
                if (targetFile.canonicalPath.startsWith(baseCanonical + java.io.File.separator) && targetFile.exists()) {
                    targetFile
                } else {
                    null
                }
            }.getOrNull()
        }
    }
    val isImage = safeHttpsFoto.startsWith("https://", ignoreCase = true) ||
        cleanFoto.startsWith("content://", ignoreCase = true) ||
        confinedLocalFile != null

    val fallbackText = when {
        !isImage && !cleanFoto.startsWith("/") && !cleanFoto.startsWith("http", ignoreCase = true) && cleanFoto.isNotEmpty() -> cleanFoto
        name.isNotBlank() -> name.trim().first().uppercase()
        else -> "P"
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = modifier.size(size)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                text = fallbackText,
                fontSize = if (!isImage && fallbackText.length <= 4 && !fallbackText.all { it.isLetter() }) (size.value * 0.48f).sp else (size.value * 0.40f).sp,
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
            if (isImage) {
                val imageModel: Any = confinedLocalFile ?: safeHttpsFoto
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(imageModel)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Foto profil $name",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }
    }
}
