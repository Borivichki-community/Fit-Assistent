package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.model.ProgressEntry
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ClientAnalyticsTest {

    private val today = LocalDate(2026, 12, 9)
    private val since = LocalDate(2026, 11, 10)
    private val update = ClientAnalyticsUpdate()
    private val mapper = ClientAnalyticsUiStateMapper { TimeZone.UTC }

    @Test
    fun `loading asks for the client's data and a retry repeats it`() {
        val loading = update.update(ClientAnalyticsState(), ClientAnalyticsEvent.Ui.Load(UserId("c"), today))
        assertEquals(listOf(ClientAnalyticsCommand.Load(UserId("c"), today)), loading.commands)
        val failed = update.update(requireNotNull(loading.state), ClientAnalyticsEvent.Internal.Failed).state
        assertIs<ClientAnalyticsUiState.Content.Failed>(mapper.map(requireNotNull(failed)).content)
        assertEquals(loading.commands, update.update(failed, ClientAnalyticsEvent.Ui.Retry).commands)
    }

    @Test
    fun `whole time together sums workouts and weight change`() {
        val loaded = ClientAnalyticsState(
            studentId = UserId("c"),
            today = today,
            content = ClientAnalyticsState.Content.Loaded(
                since = since,
                meals = emptyList(),
                workouts = listOf(
                    ExerciseRecord(ExerciseRecordId("1"), LocalDate(2026, 11, 20), "Присед", 20, 150, sets = listOf(ExerciseSet(5, 80.0))),
                    ExerciseRecord(ExerciseRecordId("2"), LocalDate(2026, 12, 1), "Присед", 25, 170, sets = listOf(ExerciseSet(5, 85.0))),
                ),
                progress = listOf(ProgressEntry(since, weightKg = 80.0), ProgressEntry(today, weightKg = 77.5)),
            ),
        )

        val content = assertIs<ClientAnalyticsUiState.Content.Success>(mapper.map(loaded).content)
        assertEquals("Вместе с 10 ноября 2026 · 30 дней", content.periodLabel)
        assertEquals("2 · 45 мин", content.kpis.first { it.label == "Тренировки" }.value)
        assertEquals("80 → 77,5 кг (-2,5)", content.kpis.first { it.label == "Вес" }.value)
        assertEquals("2 раза · до 85 кг", content.topExercises.single().subtitle)
        assertEquals(5, content.workouts.size)
    }
}
