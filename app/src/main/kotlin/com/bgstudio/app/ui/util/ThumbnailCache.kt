package com.bgstudio.app.ui.util

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Process-wide in-memory LRU cache for project card thumbnails so scrolling
 * HomeScreen and ProjectsScreen never re-decodes JPEG files on every recomposition.
 */
object ThumbnailCache {
    // 16 MB cap (each 300x380 ARGB_8888 thumbnail is ~450 KB -> holds ~35 thumbnails)
    private const val MAX_CACHE_KB = 16 * 1024

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
        }
    }

    private fun cacheKey(path: String, updatedAt: Long): String = "$path#$updatedAt"

    fun getCached(path: String, updatedAt: Long): ImageBitmap? =
        cache.get(cacheKey(path, updatedAt))

    suspend fun load(path: String, updatedAt: Long): ImageBitmap? {
        val key = cacheKey(path, updatedAt)
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                BitmapFactory.decodeFile(path)?.asImageBitmap()
            }.getOrNull()?.also { img ->
                cache.put(key, img)
            }
        }
    }

    fun clear() {
        cache.evictAll()
    }
}
