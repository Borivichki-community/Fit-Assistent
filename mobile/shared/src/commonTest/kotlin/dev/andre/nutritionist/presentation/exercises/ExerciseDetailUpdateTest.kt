package dev.andre.nutritionist.presentation.exercises

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExerciseDetailUpdateTest {
    private val update = ExerciseDetailUpdate()
    private val mapper = ExerciseDetailUiStateMapper()
    private val day = LocalDate(2026, 12, 8)
    private val bench = ExerciseCard(
        id = ExerciseCardId("bench"),
        title = "Жим лёжа",
        met = 5.0,
        defaultSets = 3,
        defaultReps = 8,
        authorType = RecipeAuthorType.SYSTEM,
        visibility = ContentVisibility.PUBLIC,
    )

    private fun ExerciseDetailState.on(event: ExerciseDetailEvent): ExerciseDetailState = update.update(this, event).state ?: this

    @Test
    fun `last time all reps were done, so today starts 2,5 kg heavier`() {
        val last = listOf(ExerciseSet(8, 60.0), ExerciseSet(8, 60.0), ExerciseSet(8, 60.0))
        val state = ExerciseDetailState(day = day).on(ExerciseDetailEvent.Internal.Loaded(bench, UserId("me"), last, 80.0))

        assertEquals(List(3) { ExerciseDetailState.SetDraft("8", "62,5") }, state.workout.sets)
        val card = assertIs<ExerciseDetailUiState.Content.Card>(mapper.map(state).content)
        assertEquals("Прошлый раз: 3 × 8 · 60 кг", card.lastTimeLabel)
        assertTrue(card.suggestionLabel.orEmpty().startsWith("Сегодня можно 62,5 кг"))
        // Системную карточку не правят, а копируют себе.
        assertTrue(card.canCopy)
        assertNull(card.publishLabel)
    }

    @Test
    fun `logging saves the sets, minutes and calories for the day`() {
        val loaded = ExerciseDetailState(day = day).on(ExerciseDetailEvent.Internal.Loaded(bench, UserId("me"), emptyList(), 80.0))
        val edited = loaded.on(ExerciseDetailEvent.Ui.SetWeightChanged(0, "50"))
        val result = update.update(edited, ExerciseDetailEvent.Ui.LogClicked)

        val log = assertIs<ExerciseDetailCommand.Log>(result.commands.single())
        assertEquals(day, log.record.day)
        assertEquals(bench.id, log.record.cardId)
        assertEquals(listOf(ExerciseSet(8, 50.0), ExerciseSet(8, 0.0), ExerciseSet(8, 0.0)), log.record.sets)
        // 3 подхода по 2 минуты; MET 5 × 80 кг × 0,1 ч = 40 ккал.
        assertEquals(6, log.record.minutes)
        assertEquals(40, log.record.caloriesBurned)
    }

    @Test
    fun `a new card opens as a form and needs a name`() {
        val state = ExerciseDetailState(day = day).on(ExerciseDetailEvent.Internal.Loaded(null, UserId("me"), emptyList(), null))
        assertIs<ExerciseDetailUiState.Content.Editing>(mapper.map(state).content)
        val unnamed = state.on(ExerciseDetailEvent.Ui.SaveClicked)
        assertEquals("Назовите упражнение", unnamed.form?.error)

        val named = state.on(ExerciseDetailEvent.Ui.FieldChanged(ExerciseField.TITLE, "Тяга блока"))
        val save = assertIs<ExerciseDetailCommand.Save>(update.update(named, ExerciseDetailEvent.Ui.SaveClicked).commands.single())
        assertEquals("Тяга блока", save.card.title)
        assertEquals(3, save.card.defaultSets)
    }
}

class ExerciseDetailRecordEditTest {
    private val update = ExerciseDetailUpdate()
    private val day = LocalDate(2026, 12, 8)
    private val record = dev.andre.nutritionist.domain.model.ExerciseRecord(
        id = dev.andre.nutritionist.domain.model.ExerciseRecordId("r1"),
        day = LocalDate(2026, 12, 5),
        name = "Жим лёжа",
        minutes = 6,
        caloriesBurned = 40,
        cardId = ExerciseCardId("bench"),
        sets = listOf(ExerciseSet(8, 60.0), ExerciseSet(6, 60.0)),
    )
    private val bench = ExerciseCard(id = ExerciseCardId("bench"), title = "Жим лёжа", met = 5.0, defaultReps = 8)

    private fun ExerciseDetailState.on(event: ExerciseDetailEvent): ExerciseDetailState = update.update(this, event).state ?: this

    @Test
    fun `an opened workout is changed in place, on its own day, and can be removed`() {
        val loaded = ExerciseDetailState(day = day).on(ExerciseDetailEvent.Internal.Loaded(bench, UserId("me"), emptyList(), 80.0, record = record))
        assertEquals(listOf(ExerciseDetailState.SetDraft("8", "60"), ExerciseDetailState.SetDraft("6", "60")), loaded.workout.sets)

        val changed = loaded.on(ExerciseDetailEvent.Ui.SetRepsChanged(1, "8"))
        val log = assertIs<ExerciseDetailCommand.Log>(update.update(changed, ExerciseDetailEvent.Ui.LogClicked).commands.single())
        assertEquals(record.id, log.record.id)
        assertEquals(record.day, log.record.day)
        assertEquals(listOf(8, 8), log.record.sets.map { it.reps })

        val delete = update.update(loaded, ExerciseDetailEvent.Ui.DeleteRecordClicked).commands.single()
        assertEquals(ExerciseDetailCommand.DeleteRecord(record.id), delete)
    }

    @Test
    fun `a record without a card opens from the record itself`() {
        val manual = record.copy(cardId = null, sets = emptyList(), minutes = 30, caloriesBurned = 300)
        val loaded = ExerciseDetailState(day = day).on(ExerciseDetailEvent.Internal.Loaded(null, UserId("me"), emptyList(), 80.0, record = manual))
        val ui = assertIs<ExerciseDetailUiState.Content.Card>(ExerciseDetailUiStateMapper().map(loaded).content)
        assertTrue(ui.isRecordOnly)
        assertTrue(ui.isEditingRecord)
        assertEquals("30", ui.minutes)
        val log = assertIs<ExerciseDetailCommand.Log>(update.update(loaded, ExerciseDetailEvent.Ui.LogClicked).commands.single())
        assertNull(log.record.cardId)
        assertEquals(300, log.record.caloriesBurned)
    }
}
