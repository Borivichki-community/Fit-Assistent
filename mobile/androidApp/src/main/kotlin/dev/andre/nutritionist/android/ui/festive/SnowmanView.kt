package dev.andre.nutritionist.android.ui.festive

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import dev.andre.nutritionist.android.R
import kotlin.math.min
import kotlin.math.sin

/**
 * Снеговик экрана запуска: значок приложения поднимается и становится головой, под ним плавно
 * вырастают два снежных кома, появляются руки, шарф и колпак, и снеговик машет рукой.
 */
class SnowmanView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private val logo = ContextCompat.getDrawable(context, R.drawable.ic_splash_logo)
    private val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            -35f,
            -40f,
            170f,
            intArrayOf(Color.WHITE, Color.WHITE, SNOW_SHADE),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = SNOW_EDGE
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private var startedAt = 0L // mutable by design: начало анимации

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startedAt = SystemClock.uptimeMillis()
    }

    override fun onDraw(canvas: Canvas) {
        val isAnimated = ValueAnimator.areAnimatorsEnabled()
        val millis = if (isAnimated) SystemClock.uptimeMillis() - startedAt else FINISHED_MILLIS
        // Рисунок задан в своих единицах и вписывается в отведённое место.
        val scale = min(width / DESIGN_WIDTH, height / DESIGN_HEIGHT)
        canvas.save()
        canvas.translate((width - DESIGN_WIDTH * scale) / 2, (height - DESIGN_HEIGHT * scale) / 2)
        canvas.scale(scale, scale)

        val base = progress(millis, start = 200, length = 600)
        val torso = progress(millis, start = 350, length = 600)
        drawShadow(canvas, base)
        drawSnowball(canvas, y = 326f, radius = 88f, appeared = base)
        drawArms(canvas, progress(millis, start = 800, length = 450), if (isAnimated) millis else 0L)
        drawSnowball(canvas, y = 216f, radius = 66f, appeared = torso)
        drawButtons(canvas, progress(millis, start = 750, length = 400))

        // Значок начинает в середине экрана и поднимается на место головы.
        val headDrop = (1f - progress(millis, start = 0, length = 650)) * HEAD_RISE
        drawHead(canvas, headDrop)
        drawScarf(canvas, progress(millis, start = 700, length = 450))
        drawHat(canvas, progress(millis, start = 900, length = 550))
        canvas.restore()
        if (isAnimated) postInvalidateOnAnimation()
    }

    /** От 0 до 1 с мягким окончанием. */
    private fun progress(millis: Long, start: Long, length: Long): Float {
        val raw = ((millis - start).toFloat() / length).coerceIn(0f, 1f)
        return 1f - (1f - raw) * (1f - raw) * (1f - raw)
    }

    private fun drawShadow(canvas: Canvas, appeared: Float) {
        fill.color = withAlpha(SNOW_EDGE, (110 * appeared).toInt())
        canvas.drawOval(34f, 400f, 246f, 420f, fill)
    }

    private fun drawSnowball(canvas: Canvas, y: Float, radius: Float, appeared: Float) {
        if (appeared <= 0f) return
        val size = radius / 100f * (0.65f + 0.35f * appeared)
        canvas.save()
        canvas.translate(CENTER, y + (1f - appeared) * 60f)
        canvas.scale(size, size)
        snowPaint.alpha = (255 * appeared).toInt()
        canvas.drawCircle(0f, 0f, 100f, snowPaint)
        edgePaint.strokeWidth = 1.8f / size
        edgePaint.alpha = (255 * appeared).toInt()
        canvas.drawCircle(0f, 0f, 100f, edgePaint)
        canvas.restore()
    }

    private fun drawHead(canvas: Canvas, drop: Float) {
        val y = HEAD_Y + drop
        val unit = HEAD_RADIUS / LOGO_RADIUS
        canvas.save()
        path.reset()
        path.addCircle(CENTER, y, HEAD_RADIUS, Path.Direction.CW)
        canvas.clipPath(path)
        // Из значка берётся только цветной круг: тонкие кольца вокруг него отсекаются.
        logo?.setBounds(
            (CENTER - LOGO_CENTER_X * unit).toInt(),
            (y - LOGO_CENTER_Y * unit).toInt(),
            (CENTER + (LOGO_SIZE - LOGO_CENTER_X) * unit).toInt(),
            (y + (LOGO_SIZE - LOGO_CENTER_Y) * unit).toInt(),
        )
        logo?.draw(canvas)
        canvas.restore()
        edgePaint.strokeWidth = 4f
        edgePaint.alpha = 255
        canvas.drawCircle(CENTER, y, HEAD_RADIUS, edgePaint)
    }

    private fun drawArms(canvas: Canvas, appeared: Float, millis: Long) {
        if (appeared <= 0f) return
        drawArm(canvas, shoulderX = 88f, shoulderY = 206f, dx = -62f, dy = 34f, angle = 0f, length = appeared)
        // Машет правой рукой, когда снеговик уже собрался.
        val wave = if (millis > WAVE_AFTER) sin((millis - WAVE_AFTER) / 150f) * 20f else 0f
        drawArm(canvas, shoulderX = 192f, shoulderY = 196f, dx = 52f, dy = -58f, angle = wave, length = appeared)
    }

    private fun drawArm(
        canvas: Canvas,
        shoulderX: Float,
        shoulderY: Float,
        dx: Float,
        dy: Float,
        angle: Float,
        length: Float,
    ) {
        canvas.save()
        canvas.translate(shoulderX, shoulderY)
        canvas.rotate(angle)
        canvas.scale(length, length)
        line.color = WOOD
        line.strokeWidth = 8f
        canvas.drawLine(0f, 0f, dx, dy, line)
        line.strokeWidth = 5f
        canvas.drawLine(dx * 0.62f, dy * 0.62f, dx * 0.66f + dy * 0.24f, dy * 0.66f - dx * 0.24f, line)
        // Варежка с большим пальцем.
        fill.color = RED
        canvas.drawCircle(dx * 1.08f, dy * 1.08f, 15f, fill)
        canvas.drawCircle(dx * 1.08f - dy * 0.2f, dy * 1.08f + dx * 0.2f, 7f, fill)
        canvas.restore()
    }

    private fun drawButtons(canvas: Canvas, appeared: Float) {
        fill.color = withAlpha(COAL, (255 * appeared).toInt())
        listOf(200f, 228f).forEach { canvas.drawCircle(CENTER, it, 6.5f, fill) }
        listOf(296f, 330f).forEach { canvas.drawCircle(CENTER, it, 8f, fill) }
    }

    private fun drawScarf(canvas: Canvas, appeared: Float) {
        if (appeared <= 0f) return
        line.color = withAlpha(RED, (255 * appeared).toInt())
        line.strokeWidth = 19f
        path.reset()
        path.moveTo(98f, 158f)
        path.quadTo(CENTER, 188f, 182f, 158f)
        canvas.drawPath(path, line)
        line.strokeWidth = 17f
        canvas.drawLine(166f, 172f, 176f, 172f + 44f * appeared, line)
        line.color = withAlpha(Color.WHITE, (200 * appeared).toInt())
        line.strokeWidth = 3f
        canvas.drawLine(168f, 196f, 180f, 194f, line)
        canvas.drawLine(170f, 206f, 182f, 204f, line)
    }

    private fun drawHat(canvas: Canvas, appeared: Float) {
        if (appeared <= 0f) return
        val alpha = (255 * min(1f, appeared * 2)).toInt()
        canvas.save()
        // Колпак падает сверху и садится чуть набок.
        canvas.translate(0f, -(1f - appeared) * 70f)
        canvas.rotate(-10f, CENTER, 56f)
        fill.color = withAlpha(RED, alpha)
        path.reset()
        path.moveTo(94f, 62f)
        path.quadTo(112f, -4f, 176f, 14f)
        path.quadTo(196f, 20f, 198f, 40f)
        path.quadTo(178f, 30f, 168f, 32f)
        path.quadTo(184f, 48f, 186f, 62f)
        path.close()
        canvas.drawPath(path, fill)
        fill.color = withAlpha(Color.WHITE, alpha)
        canvas.drawRoundRect(86f, 52f, 194f, 74f, 11f, 11f, fill)
        canvas.drawCircle(199f, 44f, 13f, fill)
        edgePaint.strokeWidth = 1.5f
        edgePaint.alpha = alpha
        canvas.drawRoundRect(86f, 52f, 194f, 74f, 11f, 11f, edgePaint)
        canvas.drawCircle(199f, 44f, 13f, edgePaint)
        canvas.restore()
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    private companion object {
        const val DESIGN_WIDTH = 280f
        const val DESIGN_HEIGHT = 424f
        const val CENTER = 140f
        const val HEAD_Y = 108f
        const val HEAD_RADIUS = 62f
        const val HEAD_RISE = 100f
        const val LOGO_SIZE = 180f
        const val LOGO_CENTER_X = 90f
        const val LOGO_CENTER_Y = 82f
        const val LOGO_RADIUS = 45f
        const val WAVE_AFTER = 1_200L
        const val FINISHED_MILLIS = 5_000L
        const val SNOW_SHADE = 0xFFCFE1F5.toInt()
        const val SNOW_EDGE = 0xFFA9C6E6.toInt()
        const val WOOD = 0xFF8B5E3C.toInt()
        const val RED = 0xFFE0434F.toInt()
        const val COAL = 0xFF27313F.toInt()
    }
}
