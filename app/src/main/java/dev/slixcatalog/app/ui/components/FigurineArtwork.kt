package dev.slixcatalog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.slixcatalog.app.R
import dev.slixcatalog.app.ui.theme.PedestalDark
import dev.slixcatalog.app.ui.theme.PedestalLight
import java.io.File

@Composable
fun FigurineArtwork(
    imageUrl: String?,
    localImageFile: File?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    innerPadding: Dp = 8.dp,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pedestalColor = if (isDark) PedestalDark else PedestalLight
    val placeholder = painterResource(id = R.drawable.ic_figurine_placeholder)
    val modelData: Any? = localImageFile?.takeIf { it.exists() } ?: imageUrl

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(pedestalColor),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(modelData)
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            placeholder = placeholder,
            error = placeholder,
            fallback = placeholder,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}
