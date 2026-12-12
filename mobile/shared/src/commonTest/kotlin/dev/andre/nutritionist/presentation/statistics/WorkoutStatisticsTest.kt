package dev.andre.nutritionist.presentation.statistics

import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSet
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class WorkoutStatisticsTest {

    private val today = LocalDate(2026, 12, 9)
    private val update = WorkoutStatisticsUpdate()
    private val mapper = WorkoutStatisticsUiStateMapper()

    private fun WorkoutStatisticsState.on(event: WorkoutStatisticsEvent) = update.update(this, event).state ?: this

    private fun record(id: String, day: LocalDate, name: String, kcal: Int, vararg sets: ExerciseSet, card: String? = null) =
        ExerciseRecord(ExerciseRecordId(id), day, name, 10, kcal, cardId = card?.let(::ExerciseCardId), sets = sets.toList())

    @Test
    fun `opening observes the last seven days and card muscles once`() {
        val result = update.update(WorkoutStatisticsState(), WorkoutStatisticsEvent.Ui.Opened(today))

        assertEquals(
            listOf(WorkoutStatisticsCommand.Observe(LocalDate(2026, 12, 3), today), WorkoutStatisticsCommand.ObserveMuscles),
            result.commands,
        )
        assertEquals(emptyList(), update.update(requireNotNull(result.state), WorkoutStatisticsEvent.Ui.Opened(today)).commands)
    }

    @Test
    fun `a late answer for the previous period is ignored`() {
        val opened = WorkoutStatisticsState().on(WorkoutStatisticsEvent.Ui.Opened(today))
        val month = opened.on(WorkoutStatisticsEvent.Ui.PeriodSelected(WorkoutPeriod.MONTH))

        val stale = month.on(WorkoutStatisticsEvent.Internal.RecordsLoaded(LocalDate(2026, 12, 3), listOf(record("a", today, "Бег", 100))))
        assertEquals(WorkoutStatisticsState.Content.Loading, stale.content)

        val fresh = month.on(WorkoutStatisticsEvent.Internal.RecordsLoaded(LocalDate(2026, 11, 10), emptyList()))
        assertIs<WorkoutStatisticsUiState.Content.Empty>(mapper.map(fresh).content)
    }

    @Test
    fun `the week sums workouts, ranks exercises and finds records`() {
        val state = WorkoutStatisticsState()
            .on(WorkoutStatisticsEvent.Ui.Opened(today))
            .on(WorkoutStatisticsEvent.Internal.MusclesLoaded(mapOf(ExerciseCardId("bench") to "Грудь")))
            .on(
                WorkoutStatisticsEvent.Internal.RecordsLoaded(
                    LocalDate(2026, 12, 3),
                    listOf(
                        record("1", today, "Жим лёжа", 60, ExerciseSet(8, 60.0), ExerciseSet(6, 70.0), card = "bench"),
                        record("2", LocalDate(2026, 12, 7), "Жим лёжа", 50, ExerciseSet(10, 55.0), card = "bench"),
                        record("3", LocalDate(2026, 12, 7), "Бег", 300),
                    ),
                ),
            )

        val content = assertIs<WorkoutStatisticsUiState.Content.Success>(mapper.map(state).content)
        assertEquals("2 из 7", content.kpis.first { it.label == "Дней с тренировкой" }.value)
        assertEquals("1 450 кг", content.kpis.first { it.label == "Поднято всего" }.value)
        assertEquals(7, content.bars.size)
        assertEquals("Ср", content.bars.last().label)
        assertEquals("Жим лёжа", content.topExercises.first().title)
        assertEquals("2 раза · до 70 кг", content.topExercises.first().subtitle)
        assertEquals("Грудь", content.muscles.single().title)
        assertEquals("3 подхода", content.muscles.single().subtitle)
        assertEquals("Жим лёжа", content.records.single().title)
    }

    @Test
    fun `ninety days are shown as thirteen weekly bars`() {
        val state = WorkoutStatisticsState()
            .on(WorkoutStatisticsEvent.Ui.Opened(today))
            .on(WorkoutStatisticsEvent.Ui.PeriodSelected(WorkoutPeriod.QUARTER))
            .on(WorkoutStatisticsEvent.Internal.RecordsLoaded(LocalDate(2026, 9, 11), listOf(record("1", today, "Бег", 300))))

        val content = assertIs<WorkoutStatisticsUiState.Content.Success>(mapper.map(state).content)
        assertEquals(13, content.bars.size)
        assertEquals("Нагрузка по неделям", content.barsTitle)
    }
}
