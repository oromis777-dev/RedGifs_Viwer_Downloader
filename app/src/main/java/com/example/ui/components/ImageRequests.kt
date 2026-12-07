package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest
import coil.size.Scale

/**
 * Створює мемоізований запит Coil із фіксованим розміром декодування в пікселях та RGB_565,
 * щоб аватари й дрібні мініатюри не займали зайву оперативну пам'ять.
 */
@Composable
fun rememberSizedImageRequest(
    url: String?,
    widthPx: Int,
    heightPx: Int,
    scale: Scale = Scale.FILL
): ImageRequest? {
    if (url.isNullOrBlank()) return null
    val context = LocalContext.current
    return remember(url, widthPx, heightPx, scale) {
        ImageRequest.Builder(context)
            .data(url)
            .size(widthPx, heightPx)
            .scale(scale)
            .allowRgb565(true)
            .build()
    }
}
