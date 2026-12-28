package com.tide.watch.service

import android.accessibilityservice.AccessibilityService
import android.annotation.TargetApi
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.withTimeoutOrNull

internal data class HeartTarget(val offer: LikeOffer, val area: Rect, val bounds: Rect) {
    // Only for post-click readback. Dispatch requires an exact match.
    @Suppress("MagicNumber")
    fun sameButton(other: HeartTarget): Boolean {
        if (offer.copy(status = other.offer.status) != other.offer || bounds != other.bounds) return false
        val h = area.height()
        val r = other.area
        return !area.isEmpty && !r.isEmpty && bounds.contains(r) &&
            kotlin.math.abs(area.exactCenterX() - r.exactCenterX()) <= h * 0.22f &&
            kotlin.math.abs(area.exactCenterY() - r.exactCenterY()) <= h * 0.10f &&
            kotlin.math.abs(h - r.height()) <= h * 0.15f &&
            kotlin.math.abs(area.width() - r.width()) <= minOf(h * 0.45f, area.width() * 0.35f)
    }
}

internal class HeartVision(private val service: AccessibilityService) {
    private var previous: HeartTarget? = null
    private var last = 0L
    private var cached = Heart.UNKNOWN

    suspend fun read(
        target: HeartTarget,
        fresh: Boolean = false,
    ): Heart {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return Heart.UNKNOWN
        val now = SystemClock.elapsedRealtime()
        if (!fresh && now - last < INTERVAL) {
            return if (previous == target && target.offer.key.isNotEmpty()) cached else Heart.UNKNOWN
        }
        previous = target
        last = now
        cached = Heart.UNKNOWN
        val result = withTimeoutOrNull(TIMEOUT) { capture(target) } ?: return rejected(target, "TIMEOUT")
        val elapsed = SystemClock.elapsedRealtime() - now
        Log.i("TideVision", "window=${target.offer.window} action=${target.offer.action} icon=$result ms=$elapsed")
        if (previous == target) cached = result
        return result
    }

    private fun rejected(
        target: HeartTarget,
        reason: String,
    ): Heart {
        Log.i("TideVision", "window=${target.offer.window} action=${target.offer.action} reject=$reason")
        return Heart.UNKNOWN
    }

    fun reset() {
        previous = null
        cached = Heart.UNKNOWN
    }

    @TargetApi(34)
    private suspend fun capture(target: HeartTarget): Heart {
        val answer = CompletableDeferred<Heart>()
        val callback =
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    result.hardwareBuffer.use { buffer ->
                        if (!answer.isActive) return
                        val heart =
                            try {
                                val bitmap = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                                if (bitmap == null) rejected(target, "BUFFER") else bitmap.consume { crop(it, target) }
                            } catch (_: RuntimeException) {
                                rejected(target, "BITMAP")
                            }
                        answer.complete(heart)
                    }
                }

                override fun onFailure(errorCode: Int) {
                    Log.i("TideVision", "unavailable=$errorCode")
                    answer.complete(Heart.UNKNOWN)
                }
            }
        return try {
            service.takeScreenshotOfWindow(target.offer.window, Dispatchers.Default.asExecutor(), callback)
            answer.await()
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: RuntimeException) {
            rejected(target, "CAPTURE")
        } finally {
            answer.cancel()
        }
    }

    private inline fun Bitmap.consume(block: (Bitmap) -> Heart): Heart =
        try {
            block(this)
        } finally {
            recycle()
        }

    private fun crop(
        bitmap: Bitmap,
        target: HeartTarget,
    ): Heart {
        val window = target.bounds
        if (window.isEmpty || !window.contains(target.area)) return rejected(target, "BOUNDS")
        val sx = bitmap.width.toFloat() / window.width()
        val sy = bitmap.height.toFloat() / window.height()
        if (kotlin.math.abs(sx / sy - 1f) > MAX_DISTORTION) return rejected(target, "SCALE")
        val x = ((target.area.left - window.left) * sx).toInt()
        val y = ((target.area.top - window.top) * sy).toInt()
        val width = (target.area.width() * sx).toInt()
        val height = (target.area.height() * sy).toInt()
        if (width !in 16..MAX_SIZE || height !in 16..MAX_SIZE) return rejected(target, "SIZE")
        return Bitmap.createBitmap(bitmap, x, y, width, height).consume { region ->
            region.copy(Bitmap.Config.ARGB_8888, false).consume { readable ->
                val pixels = IntArray(width * height)
                readable.getPixels(pixels, 0, width, 0, 0, width, height)
                if (target.offer.action == ActionType.SAVE) {
                    StarDetector.detect(pixels, width, height) { reason ->
                        rejected(target, "$reason crop=${width}x$height")
                    }
                } else {
                    HeartDetector.detect(pixels, width, height)
                }
            }
        }
    }

    private companion object {
        const val INTERVAL = 5000L
        const val TIMEOUT = 900L
        const val MAX_SIZE = 768
        const val MAX_DISTORTION = 0.03f
    }
}
