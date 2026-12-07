package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.remote.CoachingRemoteDataSource
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.CoachingEvent
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachDayNoteCache
import dev.andre.nutritionist.domain.repository.CoachLinkCache
import dev.andre.nutritionist.fake.FakeRecipeRemoteDataSource
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Список связей «тренер — клиент» открывается без сети. */
class CoachLinksOfflineTest {

    // Планировщик общий у диспетчера и runTest: ожидание ответа сервера ограничено временем теста.
    private val scheduler = TestCoroutineScheduler()
    private val me = UserId("me")
    private val remote = FakeRecipeRemoteDataSource()
    private val cache = object : CoachLinkCache {
        val saved = mutableMapOf<UserId, List<CoachStudentLink>>()
        override suspend fun read(userId: UserId) = saved[userId]
        override suspend fun write(userId: UserId, links: List<CoachStudentLink>) {
            saved[userId] = links
        }
    }
    private val noteCache = object : CoachDayNoteCache {
        var saved: List<CoachDayNote>? = null
        override suspend fun read(linkId: CoachLinkId) = saved
        override suspend fun write(linkId: CoachLinkId, from: LocalDate, to: LocalDate, notes: List<CoachDayNote>) {
            saved = notes
        }
    }
    private val repository = CoachingRepositoryImpl(
        remoteDataSource = remote,
        coaching = UnusedCoaching,
        dispatchers = TestCoroutineDispatchers(UnconfinedTestDispatcher(scheduler)),
        linkCache = cache,
        userIdProvider = UserIdProvider { me },
        dayNoteCache = noteCache,
    )
    private val active = CoachStudentLink(CoachLinkId("a"), UserId("coach"), me, CoachLinkStatus.ACTIVE)
    private val pending = active.copy(id = CoachLinkId("p"), status = CoachLinkStatus.PENDING)

    @Test
    fun `saved links are shown without network and filtered by status`() = runTest(scheduler) {
        remote.coachLinks = Result.success(listOf(active, pending))
        repository.getCoachLinks().getOrThrow()

        remote.coachLinks = Result.failure(DomainError.NetworkUnavailable("offline"))

        assertEquals(listOf(active, pending), repository.getCoachLinks().getOrThrow())
        assertEquals(listOf(pending), repository.getCoachLinks(CoachLinkStatus.PENDING).getOrThrow())
    }

    @Test
    fun `never received list and a refusal stay errors`() = runTest(scheduler) {
        remote.coachLinks = Result.failure(DomainError.NetworkUnavailable("offline"))
        assertTrue(repository.getCoachLinks().isFailure)

        cache.write(me, listOf(active))
        remote.coachLinks = Result.failure(DomainError.Forbidden("closed"))
        assertTrue(repository.getCoachLinks().isFailure)
    }

    @Test
    fun `saved day notes of the asked days are shown without network`() = runTest(scheduler) {
        val monday = LocalDate(2026, 11, 23)
        val sunday = LocalDate(2026, 11, 29)
        val note = CoachDayNote(monday, "Мало белка")
        remote.dayNotes = Result.failure(DomainError.NetworkUnavailable("offline"))
        assertTrue(repository.getDayNotes(active.id, monday, sunday).isFailure)

        remote.dayNotes = Result.success(listOf(note))
        repository.getDayNotes(active.id, monday, sunday).getOrThrow()
        remote.dayNotes = Result.failure(DomainError.NetworkUnavailable("offline"))

        assertEquals(listOf(note), repository.getDayNotes(active.id, monday, sunday).getOrThrow())
        assertEquals(emptyList(), repository.getDayNotes(active.id, sunday, sunday).getOrThrow())
    }

    private object UnusedCoaching : CoachingRemoteDataSource {
        override suspend fun requestCoach(coachId: UserId, canViewDiary: Boolean): Result<CoachStudentLink> = unused()
        override suspend fun updateDiaryAccess(linkId: CoachLinkId, canViewDiary: Boolean): Result<CoachStudentLink> =
            unused()
        override suspend fun endLink(linkId: CoachLinkId): Result<CoachStudentLink> = unused()
        override suspend fun assign(
            linkId: CoachLinkId,
            planId: MealPlanTemplateId,
            note: String,
            suggestedStartDate: LocalDate?,
            dayOffsets: List<Int>,
            placeOnDate: Boolean,
        ): Result<PlanAssignment> = unused()
        override suspend fun respond(
            assignmentId: PlanAssignmentId,
            accept: Boolean,
            startDate: LocalDate?,
        ): Result<PlanAssignment> = unused()
        override suspend fun cancel(assignmentId: PlanAssignmentId): Result<PlanAssignment> = unused()
        override suspend fun listAssignments(): Result<List<PlanAssignment>> = unused()
        override suspend fun listEntitlements(): Result<List<Entitlement>> = unused()
        override suspend fun listCoachingEvents(): Result<List<CoachingEvent>> = unused()
        override suspend fun getClientTargets(clientId: UserId): Result<ClientTargets> = unused()

        private fun unused(): Nothing = error("The coaching source is not used here")
    }
}
