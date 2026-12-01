package dev.andre.nutritionist.android.ui.festive

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.domain.settings.daysUntilNewYear
import kotlinx.coroutines.launch

private val hatRed = Color(0xFFE0434F)
private val trim = Color(0xFFF4F9FF)
private val trimEdge = Color(0xFFA9C6E6)
private val gold = Color(0xFFFFC23D)
private const val SWAY_DEGREES = 7f
private const val KICK_DEGREES = 32f
private const val REACT_EVERY_MILLIS = 4_000L

/** Общие новогодние эффекты: сюрприз просит снегопад, а слой снега его показывает. */
@Stable
class FestiveEffects(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    var snowStorms by mutableIntStateOf(0) // mutable by design: счётчик просьб о снегопаде
        private set
    private var reactedAt: Long? = null // mutable by design: время последнего ответа на нажатие

    /**
     * Сюрпризы отвечают не чаще раза в несколько секунд, как бы часто по ним ни нажимали.
     * Возвращает false, если нажатие пропущено; иначе начинает снегопад.
     */
    fun react(): Boolean {
        val now = clock()
        val last = reactedAt
        if (last != null && now - last < REACT_EVERY_MILLIS) return false
        reactedAt = now
        snowStorms++
        return true
    }
}

/** null вне новогоднего сезона, при выключенном оформлении и в проверках экранов: украшений нет. */
val LocalFestive = staticCompositionLocalOf<FestiveEffects?> { null }

/** Содержимое с новогодним колпаком на левом верхнем углу; нажатие на колпак усиливает снегопад. */
@Composable
fun FestiveHatCorner(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val festive = LocalFestive.current
    Box(modifier = modifier) {
        content()
        if (festive != null) {
            Swinging(
                description = stringResource(R.string.festive_hat),
                onClick = festive::react,
                pivot = TransformOrigin(0.5f, 0.8f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-12).dp, y = (-20).dp)
                    .testTag("festive_hat"),
            ) {
                SantaHat(Modifier.size(width = 46.dp, height = 38.dp))
            }
        }
    }
}

/** Ёлочный шар на нитке: качается, а после нажатия желает что-нибудь весёлое. */
@Composable
fun FestiveBauble(modifier: Modifier = Modifier) {
    val festive = LocalFestive.current ?: return
    val wish = rememberWish()
    Swinging(
        description = stringResource(R.string.festive_surprise),
        onClick = { festive.react().also { if (it) wish() } },
        pivot = TransformOrigin(0.5f, 0f),
        modifier = modifier.testTag("festive_bauble"),
    ) {
        Canvas(Modifier.size(width = 30.dp, height = 46.dp)) {
            val radius = size.width * 0.4f
            val center = Offset(size.width / 2, size.height - radius - 2.dp.toPx())
            drawLine(trimEdge, Offset(center.x, 0f), Offset(center.x, center.y - radius), 1.dp.toPx())
            drawRoundRect(
                color = gold,
                topLeft = Offset(center.x - radius * 0.3f, center.y - radius * 1.25f),
                size = Size(radius * 0.6f, radius * 0.45f),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
            drawCircle(hatRed, radius, center)
            drawLine(gold, center - Offset(radius * 0.92f, 0f), center + Offset(radius * 0.92f, 0f), 2.dp.toPx())
            drawCircle(Color.White.copy(alpha = 0.65f), radius * 0.2f, center - Offset(radius * 0.4f, radius * 0.4f))
        }
    }
}

/** Новогодний значок (подарок, ёлка): сначала считает дни до Нового года, потом желает весёлое. */
@Composable
fun FestiveEmoji(emoji: String, modifier: Modifier = Modifier) {
    val festive = LocalFestive.current ?: return
    val wish = rememberWish()
    Swinging(
        description = stringResource(R.string.festive_surprise),
        onClick = { festive.react().also { if (it) wish() } },
        pivot = TransformOrigin(0.5f, 1f),
        modifier = modifier.testTag("festive_emoji"),
    ) {
        Text(text = emoji, fontSize = 26.sp)
    }
}

/** Показывает очередное пожелание: каждое нажатие — следующее по кругу. */
@Composable
private fun rememberWish(): () -> Unit {
    val context = LocalContext.current
    val wishes = stringArrayResource(R.array.festive_wishes)
    val days = remember { daysUntilNewYear() }
    val countdown = if (days > 0) {
        stringResource(R.string.festive_countdown, days)
    } else {
        stringResource(R.string.festive_new_year)
    }
    // Тост вмещает две строки, поэтому отсчёт и пожелания показываются по очереди.
    val next = remember { intArrayOf(0) }
    return {
        val messages = listOf(countdown) + wishes
        Toast.makeText(context, messages[next[0] % messages.size], Toast.LENGTH_LONG).show()
        next[0]++
    }
}

/** Лёгкое покачивание; нажатие даёт толчок, который плавно затухает. */
@Composable
private fun Swinging(
    description: String,
    onClick: () -> Boolean,
    pivot: TransformOrigin,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val sway = rememberInfiniteTransition(label = "sway").animateFloat(
        initialValue = -SWAY_DEGREES,
        targetValue = SWAY_DEGREES,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_700), RepeatMode.Reverse),
        label = "sway",
    )
    val kick = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        modifier = modifier
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (onClick()) {
                    scope.launch {
                        kick.snapTo(KICK_DEGREES)
                        kick.animateTo(0f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessLow))
                    }
                }
            }
            // Угол читается только при отрисовке слоя: покачивание не пересобирает экран.
            .graphicsLayer {
                transformOrigin = pivot
                rotationZ = sway.value + kick.value
            }
            .semantics { contentDescription = description },
    ) {
        content()
    }
}

@Composable
private fun SantaHat(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cone = Path().apply {
            moveTo(w * 0.1f, h * 0.78f)
            quadraticTo(w * 0.25f, -h * 0.05f, w * 0.72f, h * 0.18f)
            quadraticTo(w * 0.92f, h * 0.28f, w * 0.9f, h * 0.55f)
            quadraticTo(w * 0.76f, h * 0.38f, w * 0.66f, h * 0.42f)
            quadraticTo(w * 0.8f, h * 0.6f, w * 0.8f, h * 0.78f)
            close()
        }
        drawPath(cone, hatRed)
        val bandTop = Offset(w * 0.02f, h * 0.68f)
        val band = Size(w * 0.86f, h * 0.28f)
        drawRoundRect(trimEdge, bandTop, band, CornerRadius(h * 0.14f))
        val inset = 1.dp.toPx()
        drawRoundRect(
            color = trim,
            topLeft = bandTop + Offset(inset, inset),
            size = Size(band.width - inset * 2, band.height - inset * 2),
            cornerRadius = CornerRadius(h * 0.12f),
        )
        drawCircle(trimEdge, h * 0.15f, Offset(w * 0.9f, h * 0.6f))
        drawCircle(trim, h * 0.15f - inset, Offset(w * 0.9f, h * 0.6f))
    }
}
