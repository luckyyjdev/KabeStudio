package com.bgstudio.app.ui.util

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Precision X-axis linear-motor tactile feedback engine.
 *
 * Separates tactile states across three perceptual dimensions (amplitude, sharpness,
 * and temporal rhythm) so scrubbing ticks, center detents, and hard end-stops feel
 * unmistakably distinct — inspired by camera aperture rings, Switch HD Rumble, and DualSense.
 */
object StudioHaptics {
    private const val MIN_TICK_INTERVAL_MS = 24L

    @Volatile
    private var lastTickElapsedMs: Long = 0L

    private fun getVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * 1. Feather-light, ultra-short micro-tick while scrubbing a slider ("精密表冠细颗粒").
     * Intentionally delicate (~0.20 scale) so center detents and end-stops stand out dramatically.
     */
    fun sliderStepTick(view: View) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastTickElapsedMs < MIN_TICK_INTERVAL_MS) return
        lastTickElapsedMs = now

        val vibrator = getVibrator(view.context)
        if (vibrator == null || !vibrator.hasVibrator()) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            return
        }

        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK) -> {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.22f)
                        .compose()
                    vibrator.vibrate(effect)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK) -> {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.18f)
                        .compose()
                    vibrator.vibrate(effect)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                    vibrator.vibrate(VibrationEffect.createOneShot(6L, 42))
                }
                else -> {
                    vibrator.vibrate(VibrationEffect.createOneShot(6L, 42))
                }
            }
        }.onFailure {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    /**
     * 2. Bright, crisp dual-stage mechanical latch when landing on or crossing the neutral/default
     * point ("咔-嗒" 机械卡榫落位感). High peak + 34ms micro-echo makes it unmistakable.
     */
    fun sliderDefaultDetent(view: View) {
        lastTickElapsedMs = SystemClock.elapsedRealtime() + 20L
        val vibrator = getVibrator(view.context)
        if (vibrator == null || !vibrator.hasVibrator()) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            return
        }

        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    vibrator.areAllPrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        VibrationEffect.Composition.PRIMITIVE_TICK
                    ) -> {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f, 34)
                        .compose()
                    vibrator.vibrate(effect)
                }
                else -> {
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0L, 14L, 34L, 8L),
                            intArrayOf(0, 240, 0, 150),
                            -1
                        )
                    )
                }
            }
        }.onFailure {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    /**
     * 3. Thick, heavy, low-frequency damped thump when hitting slider min/max ends
     * ("咚——" 沉重撞墙限位感). Distinctly heavier and duller than the bright center latch.
     */
    fun sliderBoundaryBump(view: View) {
        lastTickElapsedMs = SystemClock.elapsedRealtime() + 25L
        val vibrator = getVibrator(view.context)
        if (vibrator == null || !vibrator.hasVibrator()) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            return
        }

        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD) -> {
                    // Tightly stacked dual thud creates a weighty, damped physical wall-stop
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.72f, 10)
                        .compose()
                    vibrator.vibrate(effect)
                }
                else -> {
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0L, 28L, 10L, 16L),
                            intArrayOf(0, 255, 0, 140),
                            -1
                        )
                    )
                }
            }
        }.onFailure {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    /**
     * 4. Rising two-beat Switch/DualSense-style confirmation pulse for discrete actions
     * (reset value, reuse last adjustments, double-tap center).
     */
    fun confirmAction(view: View) {
        val vibrator = getVibrator(view.context)
        if (vibrator == null || !vibrator.hasVibrator()) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            return
        }

        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    vibrator.areAllPrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_CLICK
                    ) -> {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.45f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 38)
                        .compose()
                    vibrator.vibrate(effect)
                }
                else -> {
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0L, 10L, 38L, 16L),
                            intArrayOf(0, 110, 0, 230),
                            -1
                        )
                    )
                }
            }
        }.onFailure {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }
}
