package dev.andre.nutritionist.android.ui.festive

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val FLAKE_COUNT = 48
private const val CRYSTAL_EVERY = 7
private const val FADE_IN_SECONDS = 1.5f
private const val NANOS_PER_SECOND = 1_000_000_000f
private const val TURN = (2 * PI).toFloat()
private const val ARMS = 6
private const val SEED = 2027
private const val STORM_COUNT = 110
private const val STORM_SPEED = 3f
private const val STORM_SECONDS = 3.5f
private const val GREETING_SECONDS = 6f
private const val GREETING_FADE_SECONDS = 1.5f
private const val STORM_RISE_SECONDS = 0.5f
private const val STORM_FALL_SECONDS = 1.2f
private const val LONGEST_FRAME_SECONDS = 0.05f

/** Снежинка: положение в долях экрана, скорость в долях высоты за секунду. */
private class Snowflake(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val fallPerSecond: Float,
    val swayDp: Float,
    val swaySpeed: Float,
    val phase: Float,
    val alpha: Float,
    val isCrystal: Boolean,
)

/** Чем снежинка «ближе», тем она крупнее, ярче и быстрее — так снег выглядит объёмным. */
private fun snowflakes(random: Random, count: Int, speed: Float = 1f): List<Snowflake> = List(count) { index ->
    val depth = random.nextFloat()
    val isCrystal = index % CRYSTAL_EVERY == 0
    Snowflake(
        x = random.nextFloat(),
        y = random.nextFloat(),
        radiusDp = if (isCrystal) 4f + 3f * depth else 1f + 2f * depth,
        fallPerSecond = (0.025f + 0.045f * depth) * speed,
        swayDp = 6f + 18f * random.nextFloat(),
        swaySpeed = 0.35f + 0.65f * random.nextFloat(),
        phase = random.nextFloat() * TURN,
        alpha = 0.35f + 0.45f * depth,
        isCrystal = isCrystal,
    )
}

/**
 * Падающий снег поверх приложения: только рисуется и не перехватывает нажатия. Просьбы о снегопаде
 * читаются из [effects] в цикле кадров, поэтому нажатие на сюрприз не пересобирает экраны.
 * При выключенных в системе анимациях снег не показывается.
 */
@Composable
fun SnowfallOverlay(effects: FestiveEffects, modifier: Modifier = Modifier) {
    if (!remember { ValueAnimator.areAnimatorsEnabled() }) return
    // На светлом фоне белый снег не виден, поэтому он голубоватый.
    val color = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color(0xFF7FB2E5) else Color.White
    val flakes = remember { snowflakes(Random(SEED), FLAKE_COUNT) }
    val storm = remember { snowflakes(Random(SEED + 1), STORM_COUNT, STORM_SPEED) }
    var seconds by remember { mutableFloatStateOf(0f) } // mutable by design: часы анимации
    var strength by remember { mutableFloatStateOf(0f) } // mutable by design: сила снегопада
    LaunchedEffect(effects) {
        var previous = withFrameNanos { it } // mutable by design: время прошлого кадра
        var seen = effects.snowStorms // mutable by design: уже показанные просьбы
        var left = 0f // mutable by design: сколько ещё идёт снегопад
        while (true) {
            withFrameNanos { now ->
                // Долгая пауза (приложение было свёрнуто) не заставляет снег прыгать.
                val passed = ((now - previous) / NANOS_PER_SECOND).coerceIn(0f, LONGEST_FRAME_SECONDS)
                previous = now
                if (effects.snowStorms != seen) {
                    seen = effects.snowStorms
                    left = STORM_SECONDS
                }
                left = (left - passed).coerceAtLeast(0f)
                strength = if (left > 0f) {
                    (strength + passed / STORM_RISE_SECONDS).coerceAtMost(1f)
                } else {
                    (strength - passed / STORM_FALL_SECONDS).coerceAtLeast(0f)
                }
                seconds += passed
            }
        }
    }
    // Время читается только при рисовании: кадры не пересобирают экран.
    Canvas(modifier = modifier.fillMaxSize().testTag("snowfall")) {
        val time = seconds
        val boost = strength
        // Обычный снег идёт несколько секунд после открытия и вместе со снегопадом, потом его не видно.
        val greeting = ((GREETING_SECONDS - time) / GREETING_FADE_SECONDS).coerceIn(0f, 1f)
        val appeared = (time / FADE_IN_SECONDS).coerceAtMost(1f) * maxOf(greeting, boost)
        if (appeared > 0f) {
            flakes.forEach { flake -> draw(flake, time, color.copy(alpha = flake.alpha * appeared)) }
        }
        if (boost > 0f) storm.forEach { flake -> draw(flake, time, color.copy(alpha = flake.alpha * boost)) }
    }
}

private fun DrawScope.draw(flake: Snowflake, time: Float, color: Color) {
    val radius = flake.radiusDp.dp.toPx()
    val margin = radius * 2
    val progress = (flake.y + flake.fallPerSecond * time) % 1f
    val sway = sin(time * flake.swaySpeed + flake.phase) * flake.swayDp.dp.toPx()
    val center = Offset(flake.x * size.width + sway, progress * (size.height + margin * 2) - margin)
    if (!flake.isCrystal) {
        drawCircle(color = color.copy(alpha = color.alpha * 0.25f), radius = radius * 2, center = center)
        drawCircle(color = color, radius = radius, center = center)
        return
    }
    val width = 1.1.dp.toPx()
    // Крупные снежинки медленно кружатся.
    rotate(degrees = time * flake.swaySpeed * 30f + flake.phase * 57f, pivot = center) {
        repeat(ARMS) { arm ->
            val angle = TURN * arm / ARMS
            val direction = Offset(cos(angle), sin(angle))
            drawLine(color, center, center + direction * radius, strokeWidth = width, cap = StrokeCap.Round)
            val joint = center + direction * (radius * 0.55f)
            drawBranch(color, joint, angle - TURN / ARMS, radius, width)
            drawBranch(color, joint, angle + TURN / ARMS, radius, width)
        }
    }
}

private fun DrawScope.drawBranch(color: Color, joint: Offset, angle: Float, radius: Float, width: Float) {
    val end = joint + Offset(cos(angle), sin(angle)) * (radius * 0.35f)
    drawLine(color, joint, end, strokeWidth = width * 0.8f, cap = StrokeCap.Round)
}
