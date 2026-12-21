package com.bgstudio.app.ui.util

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.min

/**
 * Returns the physical display size in pixels normalized to portrait orientation (width <= height),
 * avoiding window-size / split-screen distortions and landscape rotation flips.
 */
fun getRealScreenSizePx(context: Context): Pair<Int, Int> {
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    if (wm != null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            if (bounds.width() > 0 && bounds.height() > 0) {
                return min(bounds.width(), bounds.height()) to max(bounds.width(), bounds.height())
            }
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay?.getRealMetrics(metrics)
            if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
                return min(metrics.widthPixels, metrics.heightPixels) to max(metrics.widthPixels, metrics.heightPixels)
            }
        }
    }
    val dm = context.resources.displayMetrics
    val w = dm.widthPixels.takeIf { it > 0 } ?: 1080
    val h = dm.heightPixels.takeIf { it > 0 } ?: 2400
    return min(w, h) to max(w, h)
}
