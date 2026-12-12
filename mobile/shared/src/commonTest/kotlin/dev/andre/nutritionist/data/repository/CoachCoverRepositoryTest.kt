package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.CoachCoverDao
import dev.andre.nutritionist.data.local.entity.CoachCoverEntity
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.CoachCover
import dev.andre.nutritionist.domain.model.CoachWork
import dev.andre.nutritionist.domain.model.CoverGradient
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.isPendingUpload
import dev.andre.nutritionist.domain.repository.PhotoCache
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CoachCoverRepositoryTest {
    private val me = UserId("coach-1")

    @Test
    fun `cover value survives encoding and unknown values show the default`() {
        val covers = CoverGradient.entries.map { CoachCover.Gradient(it) } + CoachCover.Picture(ImageId("abc"))
        covers.forEach { assertEquals(it, CoachCover.decode(CoachCover.encode(it))) }
        assertEquals(CoachCover.Default, CoachCover.decode(""))
        assertEquals(CoachCover.Default, CoachCover.decode("gradient:rainbow"))
        assertEquals(CoachCover.Default, CoachCover.decode("image:"))
    }

    @Test
    fun `gradient chosen offline stays on the phone and is sent later`() = runTest {
        val social = Social(online = false)
        val repository = repository(social)

        val chosen = repository.choose(me, CoachCover.Gradient(CoverGradient.SUNSET))
        assertTrue(chosen.isPending)
        // Сервер ещё отдаёт прежний фон: выбор на телефоне его не перетирает.
        assertEquals(CoachCover.Gradient(CoverGradient.SUNSET), repository.reconcile(me, CoachCover.Default).cover)

        social.online = true
        assertTrue(repository.syncPending(me).isSuccess)
        val sent = repository.saved(me)
        assertEquals(CoachCover.Gradient(CoverGradient.SUNSET), sent?.cover)
        assertFalse(sent?.isPending ?: true)
    }

    @Test
    fun `old server that does not know the field keeps the choice pending`() = runTest {
        val social = Social(online = true, knowsCover = false)
        val repository = repository(social)

        assertTrue(repository.choose(me, CoachCover.Gradient(CoverGradient.OCEAN)).isPending)
        assertTrue(repository.syncPending(me).isFailure)
        assertEquals(CoachCover.Gradient(CoverGradient.OCEAN), repository.saved(me)?.cover)
    }

    @Test
    fun `own picture is shown at once and replaced by the server id after upload`() = runTest {
        val social = Social(online = false)
        val cache = Cache()
        val repository = repository(social, cache)
        val bytes = byteArrayOf(1, 2, 3)

        val local = assertIs<CoachCover.Picture>(repository.choosePicture(me, bytes).cover)
        assertTrue(local.imageId.isPendingUpload)
        assertTrue(cache.files.containsKey(local.imageId))

        social.online = true
        repository.syncPending(me)
        val sent = assertIs<CoachCover.Picture>(repository.saved(me)?.cover)
        assertEquals(ImageId("server-img"), sent.imageId)
        assertTrue(cache.files.containsKey(sent.imageId))
        assertEquals(1, social.uploads)
    }

    @Test
    fun `server cover is remembered when nothing waits on the phone`() = runTest {
        val repository = repository(Social(online = true))
        val shown = repository.reconcile(me, CoachCover.Gradient(CoverGradient.BERRY))
        assertEquals(CoachCover.Gradient(CoverGradient.BERRY), shown.cover)
        assertFalse(shown.isPending)
        assertEquals(CoachCover.Gradient(CoverGradient.BERRY), repository.saved(me)?.cover)
    }

    private fun repository(social: Social, cache: Cache = Cache()) =
        CoachCoverRepositoryImpl(Dao(), social, TestCoroutineDispatchers(), cache)

    private class Dao : CoachCoverDao {
        val rows = mutableMapOf<String, CoachCoverEntity>()

        override suspend fun get(userId: String): CoachCoverEntity? = rows[userId]

        override suspend fun put(entity: CoachCoverEntity) {
            rows[entity.userId] = entity
        }

        override suspend fun markSent(userId: String, chosen: String, sent: String): Int {
            val row = rows[userId]?.takeIf { it.cover == chosen } ?: return 0
            rows[userId] = CoachCoverEntity(row.userId, sent)
            return 1
        }
    }

    private class Cache : PhotoCache {
        val files = mutableMapOf<ImageId, ByteArray>()

        override suspend fun read(id: ImageId): ByteArray? = files[id]

        override suspend fun write(id: ImageId, content: ByteArray) {
            files[id] = content
        }
    }

    private class Social(var online: Boolean, val knowsCover: Boolean = true) : SocialRepository {
        var uploads = 0

        private fun profile(cover: CoachCover) =
            PublicProfile(UserId("coach-1"), "Тренер", isOpen = true, coachCover = if (knowsCover) cover else CoachCover.Default)

        private fun <T> offline(): Result<T> = Result.failure(DomainError.NetworkUnavailable("offline"))

        override suspend fun setMyCoachCover(cover: CoachCover): Result<PublicProfile> =
            if (online) Result.success(profile(cover)) else offline()

        override suspend fun uploadMyCoachCover(content: ByteArray): Result<PublicProfile> {
            if (!online) return offline()
            uploads++
            return Result.success(profile(CoachCover.Picture(ImageId("server-img"))))
        }

        override suspend fun getPublicProfiles(userIds: List<UserId>): Result<List<PublicProfile>> = offline()

        override suspend fun updateMyPublicProfile(displayName: String?, isOpen: Boolean?): Result<PublicProfile> = offline()

        override suspend fun setFollow(authorId: UserId, follow: Boolean): Result<PublicProfile> = offline()

        override suspend fun updateMyCoachCard(offersCoaching: Boolean, about: String, work: CoachWork): Result<PublicProfile> =
            offline()
    }
}
