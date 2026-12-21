package com.bgstudio.app.data

import android.Manifest
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    PNG("无损 PNG", "png", "image/png"),
    JPEG("高清 JPEG (98%)", "jpg", "image/jpeg")
}

enum class WallpaperTarget(val label: String) {
    HOME("桌面壁纸"),
    LOCK("锁屏壁纸"),
    BOTH("桌面与锁屏")
}

object ImageIO {
    private const val TAG = "BGStudioImageIO"

    fun needsLegacyStoragePermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    fun hasLegacyStoragePermission(context: Context): Boolean {
        if (!needsLegacyStoragePermission()) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun copyUriToFile(
        context: Context,
        uri: Uri,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            destFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: error("无法读取图片流 (uri=$uri)")
            if (!destFile.exists() || destFile.length() == 0L) {
                destFile.delete()
                error("图片文件内容为空")
            }
            destFile
        }
    }

    suspend fun loadBitmapFromFile(
        file: File,
        maxDimension: Int = 3840
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            if (!file.exists() || file.length() == 0L) {
                error("项目图片文件已丢失")
            }
            decodeFileWithExif(file, maxDimension)
        }
    }

    suspend fun loadBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 3840
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            Log.d(TAG, "Loading bitmap from uri=$uri")
            // Copy URI stream once to cache file so one-shot / MIUI content providers always work
            val tempFile = File(context.cacheDir, "picked_source_${System.currentTimeMillis()}.tmp")
            try {
                copyUriToFile(context, uri, tempFile).getOrThrow()
                decodeFileWithExif(tempFile, maxDimension)
            } finally {
                tempFile.delete()
            }
        }.onFailure { e ->
            Log.e(TAG, "Failed to load bitmap from uri=$uri", e)
        }
    }

    private fun decodeFileWithExif(file: File, maxDimension: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            error("无法解析图片尺寸，可能是不支持的格式")
        }

        var sampleSize = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / sampleSize > maxDimension) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
            ?: error("图片解码失败")

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        Log.d(TAG, "Decoded bitmap ${raw.width}x${raw.height}, exif=$orientation")
        return applyExifOrientation(raw, orientation)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    suspend fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        format: ExportFormat
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "KabeStudio_$timestamp.${format.extension}"
            val compressFormat = when (format) {
                ExportFormat.PNG -> Bitmap.CompressFormat.PNG
                ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
            }
            val quality = if (format == ExportFormat.JPEG) 98 else 100

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/KabeStudio"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("无法创建相册文件")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        if (!bitmap.compress(compressFormat, quality, out)) {
                            error("图片编码失败")
                        }
                    } ?: error("无法打开输出流")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Throwable) {
                    resolver.delete(uri, null, null)
                    throw e
                }
                "Pictures/KabeStudio/$fileName"
            } else {
                if (!hasLegacyStoragePermission(context)) {
                    error("缺少存储写入权限，无法保存到相册")
                }
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "KabeStudio"
                )
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    if (!bitmap.compress(compressFormat, quality, out)) {
                        error("图片编码失败")
                    }
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(file.absolutePath),
                    arrayOf(format.mimeType),
                    null
                )
                file.absolutePath
            }
        }
    }

    suspend fun applyWallpaper(
        context: Context,
        bitmap: Bitmap,
        target: WallpaperTarget
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            val flags = when (target) {
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            wm.setBitmap(bitmap, null, true, flags)
            Unit
        }
    }

    fun isXiaomiHyperOsDevice(context: Context): Boolean {
        val brand = Build.BRAND.orEmpty()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val isXiaomiBrand = brand.equals("Xiaomi", ignoreCase = true) ||
            brand.equals("Redmi", ignoreCase = true) ||
            brand.equals("POCO", ignoreCase = true) ||
            manufacturer.equals("Xiaomi", ignoreCase = true)
        if (!isXiaomiBrand) return false

        return runCatching {
            context.packageManager.getPackageInfo("com.android.thememanager", 0)
            true
        }.getOrDefault(false)
    }

    /**
     * Save rendered wallpaper and build the best system Wallpaper Preview & Set Intent.
     * - On Xiaomi / HyperOS: routes to HyperOS ThemeManager WallpaperDetailActivity (with real icon/lock preview).
     * - On other Android devices (or fallback): uses standard WallpaperManager.getCropAndSetWallpaperIntent.
     */
    suspend fun createSystemWallpaperIntent(
        context: Context,
        bitmap: Bitmap
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "shared_wallpapers").apply { if (!exists()) mkdirs() }
            dir.listFiles()?.forEach { it.delete() }

            // Use 98% JPEG for ultra-fast (~0.2s) system wallpaper preview handoff with visually lossless quality
            val file = File(dir, "KabeStudio_wallpaper_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 98, out)) {
                    error("壁纸临时文件编码失败")
                }
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            // 1. Xiaomi HyperOS / MIUI dedicated wallpaper preview screen
            if (isXiaomiHyperOsDevice(context)) {
                val miuiIntent = Intent("miui.intent.action.START_WALLPAPER_DETAIL").apply {
                    component = ComponentName(
                        "com.android.thememanager",
                        "com.android.thememanager.activity.WallpaperDetailActivity"
                    )
                    setDataAndType(contentUri, "image/jpeg")
                    putExtra("Wallpaper_URI", contentUri.toString())
                    putExtra(":miui:starting_window_label", "")
                    putExtra("miui.intent.extra.FROM", "gallery")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val canHandleMiui = context.packageManager.resolveActivity(
                    miuiIntent,
                    PackageManager.MATCH_DEFAULT_ONLY
                ) != null
                if (canHandleMiui) {
                    context.grantUriPermission(
                        "com.android.thememanager",
                        contentUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                    Log.d(TAG, "Using Xiaomi HyperOS WallpaperDetailActivity with uri=$contentUri")
                    return@runCatching miuiIntent
                }
            }

            // 2. Standard Android system wallpaper preview & crop intent
            val wm = WallpaperManager.getInstance(context)
            val baseIntent = runCatching {
                wm.getCropAndSetWallpaperIntent(contentUri).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }.getOrElse {
                Intent(Intent.ACTION_ATTACH_DATA).apply {
                    setDataAndType(contentUri, "image/jpeg")
                    putExtra("mimeType", "image/jpeg")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }

            val resolved = context.packageManager.queryIntentActivities(
                baseIntent,
                PackageManager.MATCH_DEFAULT_ONLY
            )
            resolved.forEach { info ->
                context.grantUriPermission(
                    info.activityInfo.packageName,
                    contentUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            if (resolved.isEmpty()) {
                val fallback = Intent(Intent.ACTION_ATTACH_DATA).apply {
                    setDataAndType(contentUri, "image/jpeg")
                    putExtra("mimeType", "image/jpeg")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.packageManager.queryIntentActivities(fallback, PackageManager.MATCH_DEFAULT_ONLY)
                    .forEach { info ->
                        context.grantUriPermission(
                            info.activityInfo.packageName,
                            contentUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                Intent.createChooser(fallback, "设为壁纸").apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                baseIntent
            }
        }
    }
}
