package com.tide.watch.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.tide.watch.domain.elapsed
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PanelState(
    val message: String = "等待任务",
    val seconds: Long = 0,
    val used: Long = 0,
    val paused: Boolean = false,
    val done: Boolean = false,
    val dailyHours: Int = 0,
    val like: LikeOffer? = null,
    val likes: Int = 0,
    val saves: Int = 0,
)

@Suppress("MagicNumber")
internal class TidePanel(context: Context) : View(context) {
    var state = PanelState()
    var ball = false
    var outside: (Long) -> Unit = {}
    var onAction: (Int) -> Unit = {}
    var drag: (Int, Int, Boolean) -> Unit = { _, _, _ -> }
    private val density = resources.displayMetrics.density
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val red = 0xFFD7263D.toInt()
    private val mint = 0xFF86DEC3.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val muted = 0xFFB8C6CF.toInt()
    private val navy = 0xFF14202B.toInt()
    private var startX = 0f
    private var startY = 0f
    var touching = false
        private set
    private var moved = false
    private var action = -1
    private var pressedLike: LikeOffer? = null

    fun dp(value: Int) = (value * density).roundToInt()

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.scale(density, density)
        if (ball) drawBall(canvas) else drawPanel(canvas, width / density)
        canvas.restore()
    }

    private fun drawBall(c: Canvas) {
        c.translate(width / density / 2, height / density / 2)
        pen.style = Paint.Style.FILL
        pen.color = if (state.paused) 0xFFD4860E.toInt() else red
        c.drawCircle(0f, 0f, 23f, pen)
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = 1.5f
        pen.color = 0x99FFFFFF.toInt()
        pen.pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        c.drawCircle(0f, 0f, 26f, pen)
        pen.pathEffect = null
        pen.color = white
        pen.strokeCap = Paint.Cap.ROUND
        pen.strokeWidth = 2.5f
        for (y in listOf(-3f, 4f)) {
            val wave = Path()
            wave.moveTo(-12f, y)
            wave.cubicTo(-4f, y - 9f, 4f, y + 9f, 12f, y - 2f)
            c.drawPath(wave, pen)
        }
    }

    private fun color(
        tint: Int,
        outline: Boolean = false,
    ) {
        pen.style = if (outline) Paint.Style.STROKE else Paint.Style.FILL
        pen.strokeWidth = 1f
        pen.color = tint
    }

    private fun Canvas.label(
        value: String,
        x: Float,
        y: Float,
        size: Float,
        tint: Int,
        align: Paint.Align = Paint.Align.LEFT,
    ) {
        color(tint)
        pen.textSize = size
        pen.textAlign = align
        drawText(value, x, y, pen)
    }

    private fun drawPanel(
        c: Canvas,
        w: Float,
    ) {
        color(0xF014202B.toInt())
        c.drawRoundRect(1f, 1f, w - 1, 175f, 20f, 20f, pen)
        color(0x24FFFFFF, true)
        c.drawRoundRect(1f, 1f, w - 1, 175f, 20f, 20f, pen)
        val phase =
            when {
                state.done -> "已停止"
                state.paused -> "已暂停"
                else -> "运行中"
            }
        color(0x301EAD85)
        c.drawRoundRect(16f, 14f, 166f, 42f, 14f, 14f, pen)
        c.label("●  $phase  ${elapsed(state.seconds)}", 27f, 33f, 12f, mint)
        val offer = state.like
        if (offer != null && !state.paused && !state.done) {
            val active = offer.status.actionable
            color(if (active) red else 0x20FFFFFF)
            c.drawRoundRect(w - 136f, 8f, w - 12f, 49f, 14f, 14f, pen)
            val liked = offer.status == LikeStatus.LIKED || offer.status == LikeStatus.FILLED
            val tint = if (liked) 0xFFFF8996.toInt() else white
            val title = if (offer.action == ActionType.SAVE) "收藏当前作品" else offer.status.label
            c.label(title, w - 74f, 33f, 12f, tint, Paint.Align.CENTER)
        } else {
            c.label("潮汐 · 浏览", w - 16, 33f, 12f, muted, Paint.Align.RIGHT)
        }
        c.label("当前", 16f, 67f, 13f, muted)
        c.label(state.message, 57f, 67f, 13f, mint)
        c.label("今日浏览", 16f, 90f, 11f, muted)
        val limit = if (state.dailyHours > 0) "每日上限 ${state.dailyHours} 小时" else "不限时长"
        c.label("${elapsed(state.used)} · $limit", w - 16, 90f, 11f, muted, Paint.Align.RIGHT)
        buttons(c, w)
    }

    private fun buttons(
        c: Canvas,
        w: Float,
    ) {
        if (state.done) {
            color(white)
            c.drawRoundRect(16f, 117f, w - 16f, 161f, 12f, 12f, pen)
            c.label("回应用", w / 2, 144f, 14f, navy, Paint.Align.CENTER)
            return
        }
        val span = (w - 56) / 4
        val labels = listOf(if (state.paused) "继续" else "暂停", "收起", "急停", "回应用")
        labels.forEachIndexed { i, value ->
            val x = 16 + i * (span + 8)
            color(listOf(white, 0x20FFFFFF, red, 0x20FFFFFF)[i], i == 2)
            c.drawRoundRect(x, 117f, x + span, 161f, 12f, 12f, pen)
            val tint = listOf(navy, white, 0xFFFF7081.toInt(), white)[i]
            c.label(value, x + span / 2, 144f, 14f, tint, Paint.Align.CENTER)
        }
    }

    private fun hit(event: MotionEvent): Int {
        if (state.done) {
            val inside = event.x / density in 16f..(width / density - 16f) && event.y / density in 117f..161f
            return if (inside) HOME else -1
        }
        if (ball) return 1
        if (!state.paused && state.like?.status?.actionable == true &&
            (width - event.x) / density in 12f..136f && event.y / density in 5f..53f
        ) {
            return LIKE
        }
        val x = event.x / density - 16
        val span = (width / density - 56) / 4
        return (0..3).firstOrNull {
            event.y / density in 117f..161f && x - it * (span + 8) in 0f..span
        } ?: -1
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> outside(event.eventTime)
            MotionEvent.ACTION_DOWN -> {
                touching = true
                startX = event.rawX
                startY = event.rawY
                moved = false
                action = hit(event)
                pressedLike = state.like
            }
            MotionEvent.ACTION_MOVE -> {
                val delta = abs(startX - event.rawX) + abs(startY - event.rawY)
                if (delta > ViewConfiguration.get(context).scaledTouchSlop) moved = true
                if (ball && moved) drag(event.rawX.toInt(), event.rawY.toInt(), false)
            }
            MotionEvent.ACTION_CANCEL -> {
                touching = false
                action = -1
                moved = false
            }
            MotionEvent.ACTION_UP -> {
                touching = false
                if (ball && moved) drag(event.rawX.toInt(), event.rawY.toInt(), true)
                if (!moved && action == hit(event)) performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        val selected = action
        action = -1
        if (selected == LIKE && (pressedLike == null || pressedLike != state.like || state.paused)) return true
        if (selected >= 0 && (!state.done || selected == HOME)) onAction(selected)
        return true
    }

    private companion object {
        const val HOME = 3
        const val LIKE = 4
    }
}
