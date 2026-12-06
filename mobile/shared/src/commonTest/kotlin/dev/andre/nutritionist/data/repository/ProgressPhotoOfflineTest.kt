package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.remote.grpc.ProgressAlbumProto
import dev.andre.nutritionist.data.remote.grpc.ProgressPhotoGrpcServiceClient
import dev.andre.nutritionist.data.remote.grpc.ProgressPhotoProto
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.ProgressAlbum
import dev.andre.nutritionist.domain.model.ProgressPhoto
import dev.andre.nutritionist.domain.model.ProgressPose
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.PhotoCache
import dev.andre.nutritionist.domain.repository.ProgressPhotoQueue
import dev.andre.nutritionist.fake.FakeSyncScheduler
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class ProgressPhotoOfflineTest {

    private val me = UserId("me")
    private val day = LocalDate(2026, 12, 6)
    private val photo = ProgressPhoto(ImageId("photo-1"), day, ProgressPose.FRONT)

    private class Server : ProgressPhotoGrpcServiceClient {
        var isOffline = true
        val stored = mutableListOf<ProgressPhotoProto>()
        override suspend fun add(photo: ProgressPhotoProto, content: ByteArray) {
            if (isOffline) throw DomainError.NetworkUnavailable("offline")
            if (stored.none { it.id == photo.id }) stored += photo
        }
        override suspend fun list(userId: String): ProgressAlbumProto {
            if (isOffline) throw DomainError.NetworkUnavailable("offline")
            return ProgressAlbumProto(stored.toList(), sharedWithCoach = false)
        }
        override suspend fun delete(id: String) {
            if (isOffline) throw DomainError.NetworkUnavailable("offline")
            stored.removeAll { it.id == id }
        }
        override suspend fun setSharing(shared: Boolean) = Unit
    }

    private class MemoryQueue : ProgressPhotoQueue {
        val files = mutableMapOf<String, Pair<ProgressPhoto, ByteArray>>()
        var album: ProgressAlbum? = null
        override suspend fun queued(owner: UserId) = files.values.map { it.first }
        override suspend fun put(owner: UserId, photo: ProgressPhoto, content: ByteArray) {
            files[photo.id.raw] = photo to content
        }
        override suspend fun read(owner: UserId, id: ImageId) = files[id.raw]?.second
        override suspend fun remove(owner: UserId, id: ImageId) {
            files.remove(id.raw)
        }
        override suspend fun lastAlbum(owner: UserId) = album
        override suspend fun saveAlbum(owner: UserId, album: ProgressAlbum) {
            this.album = album
        }
    }

    private class MemoryCache : PhotoCache {
        val saved = mutableMapOf<String, ByteArray>()
        override suspend fun read(id: ImageId) = saved[id.raw]
        override suspend fun write(id: ImageId, content: ByteArray) {
            saved[id.raw] = content
        }
    }

    private val server = Server()
    private val queue = MemoryQueue()
    private val cache = MemoryCache()
    private val scheduler = FakeSyncScheduler()
    private val repository = ProgressPhotoRepositoryImpl(
        client = server,
        dispatchers = TestCoroutineDispatchers(UnconfinedTestDispatcher()),
        queue = queue,
        cache = cache,
        userIdProvider = UserIdProvider { me },
        syncScheduler = scheduler,
    )

    @Test
    fun photoAddedWithoutConnectionIsKeptShownAndSentLater() = runTest {
        val added = repository.add(photo, byteArrayOf(1, 2, 3))

        assertTrue(added.isSuccess)
        assertEquals(1, scheduler.scheduleCallCount)
        assertEquals(listOf(photo), repository.album(me).getOrThrow().photos)
        assertTrue(cache.saved.containsKey("photo-1"))

        server.isOffline = false
        assertTrue(repository.syncPending().isSuccess)

        assertEquals(listOf("photo-1"), server.stored.map { it.id })
        assertTrue(queue.files.isEmpty())
        assertEquals(listOf(photo), repository.album(me).getOrThrow().photos)
    }

    @Test
    fun queuedPhotoCanBeDeletedWithoutConnection() = runTest {
        repository.add(photo, byteArrayOf(1))

        assertTrue(repository.delete(photo.id).isSuccess)

        assertTrue(queue.files.isEmpty())
        assertTrue(repository.album(me).isFailure)
    }
}
