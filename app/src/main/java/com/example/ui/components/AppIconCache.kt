package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight bounded in-memory icon cache so scrolling through hundreds of apps
 * stays fluid even on older low-RAM devices.
 */
object AppIconCache {
    private const val MAX_ICON_PX = 96
    private val cache = object : LruCache<String, ImageBitmap>(120) {}

    fun get(packageName: String): ImageBitmap? = cache.get(packageName)

    suspend fun load(context: Context, packageName: String): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            cache.get(packageName)?.let { return@withContext it }
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bmp = drawableToScaledBitmap(drawable, MAX_ICON_PX)
                val image = bmp.asImageBitmap()
                cache.put(packageName, image)
                image
            }.getOrNull()
        }
    }

    private fun drawableToScaledBitmap(drawable: Drawable, maxPx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            if (src.width <= maxPx && src.height <= maxPx) return src
            val scale = maxPx.toFloat() / maxOf(src.width, src.height).toFloat()
            val w = (src.width * scale).toInt().coerceAtLeast(1)
            val h = (src.height * scale).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(src, w, h, true)
        }
        val rawW = drawable.intrinsicWidth.coerceAtLeast(1)
        val rawH = drawable.intrinsicHeight.coerceAtLeast(1)
        val scale = if (maxOf(rawW, rawH) > maxPx) {
            maxPx.toFloat() / maxOf(rawW, rawH).toFloat()
        } else {
            1f
        }
        val w = (rawW * scale).toInt().coerceAtLeast(1)
        val h = (rawH * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }
}

@Composable
fun CachedAppIcon(
    packageName: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val initial = AppIconCache.get(packageName)
    val bitmap by produceState(initialValue = initial, packageName) {
        if (value == null) {
            value = AppIconCache.load(context, packageName)
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = packageName,
            modifier = modifier.clip(RoundedCornerShape(12.dp)),
        )
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {}
    }
}
