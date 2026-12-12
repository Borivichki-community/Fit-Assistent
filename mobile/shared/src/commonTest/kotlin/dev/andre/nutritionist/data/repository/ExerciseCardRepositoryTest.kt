package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseSourceFilter
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeExerciseCardDao
import dev.andre.nutritionist.fake.FakeExerciseRemote
import dev.andre.nutritionist.fake.FakeSyncScheduler
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExerciseCardRepositoryTest {
    private val me = UserId("me")
    private val dao = FakeExerciseCardDao()
    private val remote = FakeExerciseRemote()
    private val scheduler = FakeSyncScheduler()
    // Общий планировщик: иначе ожидание сервера (withTimeoutOrNull) в репозитории не заканчивается.
    private val testScheduler = TestCoroutineScheduler()
    private val repository = ExerciseCardRepositoryImpl(
        dao, remote, TestCoroutineDispatchers(UnconfinedTestDispatcher(testScheduler)), UserIdProvider { me }, scheduler,
    )

    private val squat = ExerciseCard(id = ExerciseCardId("squat"), title = "Гоблет", defaultSets = 4, defaultReps = 8)

    @Test
    fun `a card made offline works on the device and reaches the server later`() = runTest(testScheduler) {
        remote.online = false
        val saved = repository.save(squat).getOrThrow()
        assertTrue(saved.isPendingSync)
        assertEquals(me, saved.authorId)
        assertTrue("Гоблет" in repository.observeCards().first().map { it.title })
        assertEquals(1, scheduler.scheduleCallCount)

        remote.online = true
        repository.syncPending().getOrThrow()
        assertEquals("Гоблет", remote.cards["squat"]?.title)
        assertFalse(repository.get(squat.id).getOrThrow().isPendingSync)
    }

    @Test
    fun `liking a community card keeps it in favorites and counts the like`() = runTest(testScheduler) {
        val foreign = squat.copy(id = ExerciseCardId("foreign"), authorId = UserId("other"), visibility = ContentVisibility.PUBLIC)
        remote.cards["foreign"] = foreign
        val liked = repository.setFavorite(foreign, favorite = true).getOrThrow()
        assertTrue(liked.isFavorite)
        assertEquals(1, liked.likesCount)
        assertTrue("foreign" in remote.likes)
    }

    @Test
    fun `a copy is a private own card that remembers the original`() = runTest(testScheduler) {
        val system = squat.copy(id = ExerciseCardId("system"), authorType = RecipeAuthorType.SYSTEM, visibility = ContentVisibility.PUBLIC)
        val copy = repository.copyToMine(system).getOrThrow()
        assertEquals(ExerciseCardId("system"), copy.originId)
        assertEquals(me, copy.authorId)
        assertEquals(ContentVisibility.PRIVATE, copy.visibility)
        assertEquals(listOf(copy.id), repository.search("", ExerciseSourceFilter.MINE, null).getOrThrow().filter { it.authorId == me }.map { it.id })
    }

    @Test
    fun `offline search looks among the cards on the device`() = runTest(testScheduler) {
        repository.save(squat).getOrThrow()
        remote.online = false
        assertEquals(listOf("Гоблет"), repository.search("гоб", ExerciseSourceFilter.ALL, null).getOrThrow().map { it.title })
        // Системные упражнения есть на телефоне и без связи.
        assertTrue(repository.search("", ExerciseSourceFilter.SYSTEM, null).getOrThrow().size >= 12)
    }

    @Test
    fun `a photo not yet sent stays on the card when the server answers without it`() = runTest(testScheduler) {
        repository.save(squat).getOrThrow()
        // Фото выбрано без связи: на телефоне у карточки «неотправленное» фото, сервер о нём не знает.
        dao.upsert(requireNotNull(dao.getById("squat")).copy(imageId = "pending-42"))

        repository.search("", ExerciseSourceFilter.ALL, null).getOrThrow()
        repository.syncPending().getOrThrow()

        assertEquals("pending-42", repository.observeCards().first().first { it.id == squat.id }.imageId?.raw)
    }
}
