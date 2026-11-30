package dev.andre.nutritionist.android.ui.festive

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.max
import kotlin.math.sin

/**
 * Новогодняя гирлянда экрана запуска: две провисающие нити, лампочки зажигаются по очереди
 * и дальше плавно переливаются волной. При выключенных анимациях горят ровно.
 */
class GarlandView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private class Bulb(val x: Float, val y: Float, val colorIndex: Int, val scale: Float, val order: Int)

    private val density = resources.displayMetrics.density
    private val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = WIRE_COLOR
    }
    private val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CAP_COLOR }
    private val bulbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    // Свечение каждого цвета нарисовано вокруг начала координат и переносится к лампочке.
    private val glowPaints = BULB_COLORS.map { color ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f,
                0f,
                GLOW_RADIUS * density,
                intArrayOf(withAlpha(color, GLOW_CORE_ALPHA), withAlpha(color, 0)),
                null,
                Shader.TileMode.CLAMP,
            )
        }
    }
    private val wires = Path()
    private val body = RectF()
    private var bulbs: List<Bulb> = emptyList() // mutable by design: зависит от ширины экрана
    private var startedAt = 0L // mutable by design: начало анимации

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startedAt = SystemClock.uptimeMillis()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        wires.reset()
        val strands = strand(width, top = 4f, sag = 34f, shift = 0f, scale = 1f, firstColor = 0) +
            strand(width, top = 26f, sag = 30f, shift = 0.5f, scale = 0.75f, firstColor = 2)
        // Лампочки зажигаются слева направо по обеим нитям сразу.
        bulbs = strands.sortedBy { it.x }.mapIndexed { order, bulb ->
            Bulb(bulb.x, bulb.y, bulb.colorIndex, bulb.scale, order)
        }
    }

    /** Нить из одинаковых провисаний; возвращает места лампочек на ней. */
    private fun strand(
        width: Int,
        top: Float,
        sag: Float,
        shift: Float,
        scale: Float,
        firstColor: Int,
    ): List<Bulb> {
        val spans = max(2, (width / (SPAN_WIDTH * density)).toInt())
        val span = width.toFloat() / spans
        val topY = top * density
        val controlY = topY + sag * density * 2
        val result = mutableListOf<Bulb>()
        for (index in 0..spans) {
            val from = (index - shift) * span
            wires.moveTo(from, topY)
            wires.quadTo(from + span / 2, controlY, from + span, topY)
            BULB_PLACES.forEach { t ->
                val x = from + span * t
                if (x in 0f..width.toFloat()) {
                    // Точка квадратичной кривой: по высоте провисает сильнее всего в середине.
                    val y = topY + (controlY - topY) * 2 * t * (1 - t)
                    result += Bulb(x, y, (firstColor + result.size) % BULB_COLORS.size, scale, 0)
                }
            }
        }
        return result
    }

    override fun onDraw(canvas: Canvas) {
        val isAnimated = ValueAnimator.areAnimatorsEnabled()
        val millis = SystemClock.uptimeMillis() - startedAt
        canvas.drawPath(wires, wirePaint)
        bulbs.forEach { bulb ->
            val lit = if (isAnimated) ((millis - bulb.order * TURN_ON_STEP) / TURN_ON_MILLIS).coerceIn(0f, 1f) else 1f
            val wave = if (isAnimated) 0.5f + 0.5f * sin(millis / WAVE_MILLIS - bulb.order * WAVE_STEP) else 1f
            drawBulb(canvas, bulb, lit * (MIN_GLOW + (1 - MIN_GLOW) * wave * wave))
        }
        if (isAnimated) postInvalidateOnAnimation()
    }

    private fun drawBulb(canvas: Canvas, bulb: Bulb, brightness: Float) {
        val unit = density * bulb.scale
        canvas.save()
        canvas.translate(bulb.x, bulb.y)

        val glow = glowPaints[bulb.colorIndex]
        glow.alpha = (brightness * FULL_ALPHA).toInt()
        canvas.save()
        canvas.translate(0f, 11f * unit)
        canvas.scale(bulb.scale, bulb.scale)
        canvas.drawCircle(0f, 0f, GLOW_RADIUS * density, glow)
        canvas.restore()

        canvas.drawRoundRect(-2.5f * unit, -1f * unit, 2.5f * unit, 5f * unit, unit, unit, capPaint)

        bulbPaint.color = withAlpha(BULB_COLORS[bulb.colorIndex], (DIM_ALPHA + (FULL_ALPHA - DIM_ALPHA) * brightness).toInt())
        body.set(-4.5f * unit, 4f * unit, 4.5f * unit, 18f * unit)
        canvas.drawOval(body, bulbPaint)

        shinePaint.alpha = (SHINE_ALPHA * brightness).toInt()
        canvas.drawCircle(-1.6f * unit, 8.5f * unit, 1.3f * unit, shinePaint)
        canvas.restore()
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    private companion object {
        val BULB_COLORS = listOf(
            0xFFFF4D5A.toInt(),
            0xFFFFC23D.toInt(),
            0xFF2ED47A.toInt(),
            0xFF4DA3FF.toInt(),
            0xFFFF77D4.toInt(),
        )
        val BULB_PLACES = listOf(0.18f, 0.5f, 0.82f)
        const val WIRE_COLOR = 0xFF3F6B52.toInt()
        const val CAP_COLOR = 0xFF52606D.toInt()
        const val SPAN_WIDTH = 132f
        const val GLOW_RADIUS = 22f
        const val GLOW_CORE_ALPHA = 150
        const val FULL_ALPHA = 255
        const val DIM_ALPHA = 110
        const val SHINE_ALPHA = 170
        const val MIN_GLOW = 0.3f
        const val TURN_ON_STEP = 40L
        const val TURN_ON_MILLIS = 350f
        const val WAVE_MILLIS = 330f
        const val WAVE_STEP = 0.7f
    }
}
