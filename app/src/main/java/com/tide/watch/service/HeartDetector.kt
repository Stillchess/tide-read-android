package com.tide.watch.service

import kotlin.math.abs

internal enum class Heart { FILLED, OUTLINE, UNKNOWN }

// Work only on the button crop. Check the two lobes, taper and centre of a single connected shape.
@Suppress("MagicNumber")
internal object HeartDetector {
    fun detect(
        pixels: IntArray,
        width: Int,
        height: Int,
        star: Boolean = false,
        diagnostic: ((String) -> Unit)? = null,
    ): Heart {
        if (width !in 16..768 || height !in 16..768 || pixels.size != width * height) return Heart.UNKNOWN
        val mask = IntArray(pixels.size) { tone(pixels[it], star) }
        val queue = IntArray(mask.size)
        var result = Heart.UNKNOWN
        var rejection = "NO_SHAPE"
        var largest = 0
        for (start in mask.indices) {
            val colour = mask[start]
            if (colour == 0) continue
            var left = width
            var right = 0
            var top = height
            var bottom = 0
            var count = 0
            var head = 0

            fun add(i: Int) {
                if (mask[i] == colour) {
                    mask[i] = 0
                    queue[count++] = i
                }
            }
            add(start)
            while (head < count) {
                val i = queue[head++]
                val x = i % width
                val y = i / width
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
                if (x > 0) add(i - 1)
                if (x < width - 1) add(i + 1)
                if (y > 0) add(i - width)
                if (y < height - 1) add(i + width)
            }
            val w = right - left + 1
            val h = bottom - top + 1
            if (left == 0 || right == width - 1 || top == 0 || bottom == height - 1) continue
            if (w < 14 || w.toDouble() / h !in 0.91..1.36 || w < minOf(width, height) / 5) continue
            if (abs(top + bottom - height) > height * 0.65) continue
            val shape =
                if (star) {
                    StarDetector.shape(queue, count, width, RectShape(left, top, w, h), colour) { code ->
                        if (diagnostic != null && count > largest) {
                            largest = count
                            rejection = "$code box=${w}x$h pixels=$count tone=$colour"
                        }
                    }
                } else {
                    shape(queue, count, width, left, top, w, h, colour)
                }
            if (shape == Heart.UNKNOWN) continue
            if (star && shape == Heart.OUTLINE) {
                // A separate yellow centre must never be interpreted as an empty star.
                for (row in top + h / 3..top + 2 * h / 3) {
                    for (col in left + w / 3..left + 2 * w / 3) {
                        if (tone(pixels[row * width + col], true) == 1) {
                            diagnostic?.invoke("YELLOW_CENTRE")
                            return Heart.UNKNOWN
                        }
                    }
                }
            }
            if (result != Heart.UNKNOWN) {
                diagnostic?.invoke("MULTIPLE")
                return Heart.UNKNOWN
            }
            result = shape
        }
        if (result == Heart.UNKNOWN) diagnostic?.invoke(rejection)
        return result
    }

    private fun tone(
        pixel: Int,
        star: Boolean,
    ): Int {
        if ((pixel ushr 24) < 220) return 0
        val r = pixel shr 16 and 255
        val g = pixel shr 8 and 255
        val b = pixel and 255
        return when {
            star && r >= 190 && g in 130..235 && b < 120 && r >= g && g - b >= 65 -> 1
            !star && r >= 165 && r - g >= 85 && r - b >= 65 && abs(g - b) <= 65 -> 1
            maxOf(r, g, b) - minOf(r, g, b) > 40 -> 0
            r < 122 -> 2
            r > 176 -> 3
            else -> 0
        }
    }

    private fun shape(
        queue: IntArray,
        count: Int,
        stride: Int,
        left: Int,
        top: Int,
        w: Int,
        h: Int,
        colour: Int,
    ): Heart {
        val start = IntArray(h) { w }
        val end = IntArray(h)
        val roof = IntArray(w) { h }
        var middle = 0
        for (i in 0 until count) {
            val x = queue[i] % stride - left
            val y = queue[i] / stride - top
            start[y] = minOf(start[y], x)
            end[y] = maxOf(end[y], x)
            roof[x] = minOf(roof[x], y)
            if (x in w / 3..2 * w / 3 && y in h / 3..h / 2) middle++
        }

        fun span(percent: Int): Double {
            val row = percent * h / 100
            return (end[row] - start[row] + 1).toDouble() / w
        }
        val dip = roof[w / 2] - maxOf(roof[w / 4], roof[3 * w / 4])
        if (dip < maxOf(1, h / 25) || dip > h / 3) return Heart.UNKNOWN
        if (span(35) < 0.84 || span(70) !in 0.40..0.84 || span(90) !in 0.08..0.46) return Heart.UNKNOWN
        if (abs(start[h - 1] + end[h - 1] - w) > w / 4) return Heart.UNKNOWN
        val fill = count.toDouble() / (w * h)
        return when {
            colour == 1 && fill in 0.56..0.86 && middle > w * h / 24 -> Heart.FILLED
            colour != 1 && fill in 0.10..0.46 && middle == 0 -> Heart.OUTLINE
            else -> Heart.UNKNOWN
        }
    }
}
