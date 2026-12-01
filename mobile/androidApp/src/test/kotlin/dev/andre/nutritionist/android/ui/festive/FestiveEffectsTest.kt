package dev.andre.nutritionist.android.ui.festive

import org.junit.Assert.assertEquals
import org.junit.Test

class FestiveEffectsTest {

    @Test
    fun surprisesAnswerNotMoreOftenThanOnceInFourSeconds() {
        var now = 1_000L // mutable by design: часы проверки
        val effects = FestiveEffects { now }

        val answers = listOf(0L, 100L, 3_999L, 4_000L, 4_100L, 9_000L).map { passed ->
            now = 1_000L + passed
            effects.react()
        }

        assertEquals(listOf(true, false, false, true, false, true), answers)
        assertEquals(3, effects.snowStorms)
    }
}
