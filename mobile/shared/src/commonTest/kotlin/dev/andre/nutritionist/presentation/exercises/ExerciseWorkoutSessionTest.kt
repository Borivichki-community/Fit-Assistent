package dev.andre.nutritionist.presentation.exercises

import app.cash.turbine.test
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.DRAFT_CARD_ID
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseRecord
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.ExerciseRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.data.repository.ExerciseCardRepositoryImpl
import dev.andre.nutritionist.fake.FakeAppSettingsRepository
import dev.andre.nutritionist.fake.FakeExerciseCardDao
import dev.andre.nutritionist.fake.FakeExerciseRemote
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExerciseWorkoutSessionTest {
    private val update = ExerciseDetailUpdate()
    private val mapper = ExerciseDetailUiStateMapper()
    private val day = LocalDate(2026, 12, 11)
    private val me = UserId("me")
    private val bench = ExerciseCard(
        id = ExerciseCardId("bench"),
        title = "Жим лёжа",
        met = 5.0,
        defaultSets = 3,
        defaultReps = 8,
        authorType = RecipeAuthorType.USER,
        authorId = UserId("coach"),
        visibility = ContentVisibility.PUBLIC,
    )

    private fun ExerciseDetailState.on(event: ExerciseDetailEvent): ExerciseDetailState = update.update(this, event).state ?: this

    private fun loaded(card: ExerciseCard? = bench, quickAdd: Boolean = false, rest: Int? = null): ExerciseDetailState =
        ExerciseDetailState()
            .on(ExerciseDetailEvent.Ui.Load(card?.id, day, quickAdd = quickAdd))
            .on(ExerciseDetailEvent.Internal.Loaded(card, me, emptyList(), 80.0, restSeconds = rest))

    @Test
    fun `the check of a card opened from the day logs it there with the card norm`() {
        val state = loaded(quickAdd = true)
        val ui = assertIs<ExerciseDetailUiState.Content.Card>(mapper.map(state).content)
        assertTrue(ui.quickAdd)

        val log = assertIs<ExerciseDetailCommand.Log>(update.update(state, ExerciseDetailEvent.Ui.QuickAddClicked).commands.single())
        assertEquals(day, log.record.day)
        assertEquals(List(3) { 8 }, log.record.sets.map { it.reps })

        // Карточка без подходов и минут всё равно записывается: 10 минут по умолчанию.
        val stretch = bench.copy(id = ExerciseCardId("stretch"), defaultSets = 0, defaultReps = 0)
        val quick = assertIs<ExerciseDetailCommand.Log>(update.update(loaded(stretch, quickAdd = true), ExerciseDetailEvent.Ui.QuickAddClicked).commands.single())
        assertEquals(10, quick.record.minutes)
    }

    @Test
    fun `a set done starts the rest, the end of the rest vibrates, the summary logs only done sets`() {
        val started = loaded(rest = 75).on(ExerciseDetailEvent.Ui.StartWorkoutClicked)
        assertEquals(ExerciseDetailState.Session(), started.session)

        val first = update.update(started, ExerciseDetailEvent.Ui.SetDoneClicked(0))
        assertEquals(listOf<ExerciseDetailCommand>(ExerciseDetailCommand.StartRest(75)), first.commands)
        val resting = requireNotNull(first.state).on(ExerciseDetailEvent.Internal.RestStarted(1_000L))
        assertEquals(1, resting.session?.current)
        assertEquals(1_000L, resting.restEndsAtMs)

        val finished = update.update(resting, ExerciseDetailEvent.Internal.RestFinished(1_000L))
        assertEquals(listOf<ExerciseDetailNews>(ExerciseDetailNews.RestFinished), finished.news)
        assertNull(finished.state?.restEndsAtMs)
        // Старый отдых, заменённый новым, не вибрирует.
        assertTrue(update.update(resting, ExerciseDetailEvent.Internal.RestFinished(5L)).news.isEmpty())

        val second = requireNotNull(finished.state).on(ExerciseDetailEvent.Ui.SetDoneClicked(1))
        val session = assertIs<ExerciseDetailUiState.Content.Card>(mapper.map(second).content).session
        assertEquals("Подход 3 из 3", session?.title)
        assertEquals("Сделано 2 из 3 · 16 повт.", session?.summary)

        val log = assertIs<ExerciseDetailCommand.Log>(update.update(second, ExerciseDetailEvent.Ui.FinishWorkoutClicked).commands.single())
        assertEquals(2, log.record.sets.size)
    }

    @Test
    fun `the last set finishes the workout without a rest`() {
        val state = loaded().on(ExerciseDetailEvent.Ui.StartWorkoutClicked)
            .on(ExerciseDetailEvent.Ui.SetDoneClicked(0))
            .on(ExerciseDetailEvent.Ui.SetDoneClicked(1))
        val last = update.update(state, ExerciseDetailEvent.Ui.SetDoneClicked(2))
        assertEquals(listOf<ExerciseDetailCommand>(ExerciseDetailCommand.CancelRest), last.commands)
        assertTrue(last.state?.session?.isFinished == true)
    }

    @Test
    fun `an own rest time is typed in seconds or minutes and remembered for the exercise`() {
        val state = loaded()
        val typed = update.update(state, ExerciseDetailEvent.Ui.RestCustomEntered("1:45"))
        assertEquals(105, typed.state?.restSeconds)
        assertEquals(listOf<ExerciseDetailCommand>(ExerciseDetailCommand.SaveRest(bench.id, 105)), typed.commands)
        assertEquals(40, ExerciseLabels.parseRest("40"))
        assertNull(ExerciseLabels.parseRest("1:75"))

        val wrong = update.update(state, ExerciseDetailEvent.Ui.RestCustomEntered("полторы"))
        assertTrue(wrong.commands.isEmpty())
        assertIs<ExerciseDetailNews.ShowMessage>(wrong.news.single())

        val ui = assertIs<ExerciseDetailUiState.Content.Card>(mapper.map(requireNotNull(typed.state)).content)
        assertEquals("1:45", ui.restLabel)
        assertTrue(Triple(105, "1:45", true) in ui.restOptions)
        // Запомненное время подставляется при следующем открытии.
        assertEquals(105, loaded(rest = 105).restSeconds)
    }

    @Test
    fun `a foreign card is added to mine once, shows its author and has no camera`() {
        val state = loaded()
        val ui = assertIs<ExerciseDetailUiState.Content.Card>(mapper.map(state).content)
        assertEquals(UserId("coach"), ui.foreignAuthorId)
        assertNull(ui.photoTarget)
        assertEquals("Добавить в мои", ui.addToMineLabel)

        assertEquals(ExerciseDetailCommand.AddToMine(bench), update.update(state, ExerciseDetailEvent.Ui.AddToMineClicked).commands.single())
        val added = state.on(ExerciseDetailEvent.Internal.AddedToMine(bench.copy(id = ExerciseCardId("copy"), authorId = me)))
        val after = assertIs<ExerciseDetailUiState.Content.Card>(mapper.map(added).content)
        assertFalse(after.canAddToMine)
        assertEquals("В моих", after.addToMineLabel)
        assertTrue(update.update(added, ExerciseDetailEvent.Ui.AddToMineClicked).commands.isEmpty())
    }

    @Test
    fun `a new card keeps a draft photo until it is saved`() {
        val form = loaded(card = null)
        val editing = assertIs<ExerciseDetailUiState.Content.Editing>(mapper.map(form).content)
        assertEquals(PhotoTarget.OfExercise(ExerciseCardId(DRAFT_CARD_ID)), editing.form.photoTarget)

        val withPhoto = form.on(ExerciseDetailEvent.Ui.PhotoChanged(ImageId("pending-1")))
        val shown = assertIs<ExerciseDetailUiState.Content.Editing>(mapper.map(withPhoto).content)
        assertEquals(ImageId("pending-1"), shown.form.photo?.id)

        // После сохранения фото пишется уже в саму карточку.
        val saved = withPhoto.on(ExerciseDetailEvent.Internal.CardChanged(bench.copy(id = ExerciseCardId("mine"), authorId = me), null))
        val card = assertIs<ExerciseDetailUiState.Content.Card>(mapper.map(saved).content)
        assertEquals(PhotoTarget.OfExercise(ExerciseCardId("mine")), card.photoTarget)
    }

    @Test
    fun `form steppers and muscle chips fill the norm`() {
        val form = loaded(card = null)
            .on(ExerciseDetailEvent.Ui.FieldStepped(ExerciseField.SETS, 1))
            .on(ExerciseDetailEvent.Ui.FieldStepped(ExerciseField.MINUTES, 1))
            .on(ExerciseDetailEvent.Ui.FieldStepped(ExerciseField.MET, 1))
            .on(ExerciseDetailEvent.Ui.MuscleToggled("Грудь"))
            .on(ExerciseDetailEvent.Ui.MuscleToggled("Руки"))
            .on(ExerciseDetailEvent.Ui.MuscleToggled("Грудь"))
        assertEquals("4", form.form?.sets)
        assertEquals("5", form.form?.minutes)
        assertEquals("5,5", form.form?.met)
        assertEquals("Руки", form.form?.muscleGroup)
    }

    @Test
    fun `the rest timer waits once and reports its end`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val handler = ExerciseDetailCommandsFlowHandler(
            cards = ExerciseCardRepositoryImpl(FakeExerciseCardDao(), FakeExerciseRemote(), TestCoroutineDispatchers(dispatcher), UserIdProvider { me }),
            exercises = NoExercises,
            profiles = NoProfile,
            userIdProvider = UserIdProvider { me },
            settings = FakeAppSettingsRepository(),
            nowMillis = { testScheduler.currentTime },
        )
        val commands = MutableSharedFlow<ExerciseDetailCommand>()
        handler.handle(commands).test {
            testScheduler.runCurrent()
            commands.emit(ExerciseDetailCommand.StartRest(90))
            assertEquals(ExerciseDetailEvent.Internal.RestStarted(90_000L), awaitItem())
            advanceTimeBy(89_000L)
            expectNoEvents()
            advanceTimeBy(2_000L)
            assertEquals(ExerciseDetailEvent.Internal.RestFinished(90_000L), awaitItem())

            // Отменённый отдых не заканчивается вибрацией.
            commands.emit(ExerciseDetailCommand.StartRest(30))
            awaitItem()
            commands.emit(ExerciseDetailCommand.CancelRest)
            advanceTimeBy(60_000L)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    private object NoExercises : ExerciseRepository {
        override fun observeDay(day: LocalDate): Flow<List<ExerciseRecord>> = emptyFlow()
        override suspend fun save(record: ExerciseRecord): Result<Unit> = Result.success(Unit)
        override suspend fun delete(id: ExerciseRecordId): Result<Unit> = Result.success(Unit)
    }

    private object NoProfile : ProfileRepository {
        override fun observeProfile(userId: UserId): Flow<Profile?> = flowOf(null)
        override suspend fun getProfile(userId: UserId): Profile? = null
        override suspend fun refreshProfile(userId: UserId): Result<Unit> = Result.success(Unit)
        override suspend fun updateProfile(profile: Profile): Result<Profile> = Result.success(profile)
    }
}
