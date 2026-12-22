package com.example.domain.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.io.File

/**
 * Computes compact 64-bit perceptual difference hashes (dHash) using tiny subsampled
 * bitmaps so similarity detection stays fast and low-memory even on older devices.
 */
object ImageHashHelper {

    fun computeDHash(context: Context, uri: Uri?, filePath: String?): Long? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val gotBounds = uri?.let {
            runCatching {
                context.contentResolver.openInputStream(it)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.isSuccess
        } ?: false
        if (!gotBounds || opts.outWidth <= 0 || opts.outHeight <= 0) {
            if (filePath != null) {
                runCatching { BitmapFactory.decodeFile(filePath, opts) }
            }
        }
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null

        var sample = 1
        val minDim = minOf(opts.outWidth, opts.outHeight)
        while (minDim / (sample * 2) >= 16) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val sampled = (uri?.let {
            runCatching {
                context.contentResolver.openInputStream(it)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            }.getOrNull()
        } ?: filePath?.let { p ->
            val f = File(p)
            if (f.exists() && f.canRead()) runCatching { BitmapFactory.decodeFile(p, decodeOpts) }.getOrNull() else null
        }) ?: return null

        return try {
            val tiny = Bitmap.createScaledBitmap(sampled, 9, 8, true)
            try {
                var hash = 0L
                var bit = 0
                for (y in 0 until 8) {
                    var prevLum = luminance(tiny.getPixel(0, y))
                    for (x in 1 until 9) {
                        val lum = luminance(tiny.getPixel(x, y))
                        if (lum > prevLum) {
                            hash = hash or (1L shl bit)
                        }
                        prevLum = lum
                        bit++
                    }
                }
                hash
            } finally {
                if (tiny !== sampled && !tiny.isRecycled) tiny.recycle()
            }
        } finally {
            if (!sampled.isRecycled) sampled.recycle()
        }
    }

    private fun luminance(pixel: Int): Int {
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        return (r * 77 + g * 150 + b * 29) shr 8
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)
}
