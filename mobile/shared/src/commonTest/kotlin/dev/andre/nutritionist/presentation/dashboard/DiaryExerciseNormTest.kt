package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.repository.ExerciseRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class DiaryExerciseNormTest {

    private val day = LocalDate(2026, 12, 7)
    private val noon = LocalDateTime(2026, 12, 7, 12, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()

    private class Exercises(burned: Int) : ExerciseRepository {
        val items = MutableStateFlow(
            listOf(ExerciseRecord(ExerciseRecordId("1"), LocalDate(2026, 12, 7), "Бег", 30, burned)),
        )
        override fun observeDay(day: LocalDate): Flow<List<ExerciseRecord>> = items.map { all -> all.filter { it.day == day } }
        override suspend fun save(record: ExerciseRecord): Result<Unit> = Result.success(Unit)
        override suspend fun delete(id: ExerciseRecordId): Result<Unit> = Result.success(Unit)
    }

    private suspend fun kotlinx.coroutines.test.TestScope.normWith(burned: Int?): Int {
        val handler = DiaryCommandsFlowHandler(
            diaryRepository = FakeDiaryRepository(),
            dispatchers = TestCoroutineDispatchers(StandardTestDispatcher(testScheduler)),
            timeZone = TimeZone.UTC,
            exerciseRepository = burned?.let { Exercises(it) },
        )
        val event = handler.handle(flowOf<DiaryCommand>(DiaryCommand.ObserveDate(noon, null)))
            .first { it is DiaryEvent.Internal.RecordsLoaded } as DiaryEvent.Internal.RecordsLoaded
        return event.targetCalories
    }

    @Test
    fun `exercise calories are added to the daily norm and the day without exercise keeps it`() = runTest {
        val plain = normWith(null)

        assertEquals(plain + 250, normWith(250))
        assertEquals(plain, normWith(0))
    }
}
