package dev.andre.nutritionist.presentation.progressphotos

import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.ProgressAlbum
import dev.andre.nutritionist.domain.model.ProgressPhoto
import dev.andre.nutritionist.domain.model.ProgressPose
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.PhotoProcessor
import dev.andre.nutritionist.domain.repository.ProgressPhotoRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

private class FakeProgressPhotoRepository : ProgressPhotoRepository {
    var isOffline = false
    val sent = mutableListOf<ProgressPhoto>()

    override suspend fun album(userId: UserId): Result<ProgressAlbum> = answer(ProgressAlbum(sent.toList()))

    override suspend fun add(photo: ProgressPhoto, content: ByteArray): Result<Unit> {
        if (!isOffline) sent.add(photo)
        return answer(Unit)
    }

    override suspend fun delete(id: ImageId): Result<Unit> = answer(Unit)

    override suspend fun setSharedWithCoach(shared: Boolean): Result<Unit> = answer(Unit)

    private fun <T> answer(value: T): Result<T> =
        if (isOffline) Result.failure(IllegalStateException("offline")) else Result.success(value)
}

class ProgressPhotosTest {

    private val me = UserId("me")
    private val update = ProgressPhotosUpdate()
    private val mapper = ProgressPhotosUiStateMapper()
    private val photo = ProgressPhoto(ImageId("p"), LocalDate(2026, 12, 4), ProgressPose.SIDE)

    private fun ProgressPhotosState.on(event: ProgressPhotosEvent) = update.update(this, event).state ?: this

    private fun loaded(isOwn: Boolean, album: ProgressAlbum) = ProgressPhotosState()
        .on(ProgressPhotosEvent.Ui.Load(me, isOwn))
        .on(ProgressPhotosEvent.Internal.Loaded(me, album))

    @Test
    fun `a failed upload is repeated with the same photo`() = runTest {
        val repository = FakeProgressPhotoRepository()
        val processor = object : PhotoProcessor {
            override suspend fun prepareJpeg(sourceUri: String): Result<ByteArray> = Result.success(ByteArray(1))
        }
        val handler = ProgressPhotosCommandsFlowHandler(repository, processor)
        repository.isOffline = true

        val failed = handler.handle(flowOf(ProgressPhotosCommand.Upload("uri", ProgressPose.BACK))).toList().single()
        val pending = requireNotNull((failed as ProgressPhotosEvent.Internal.UploadFailed).pending)
        val state = loaded(isOwn = true, ProgressAlbum()).on(failed)
        assertTrue(mapper.map(state).canRetryUpload)
        assertEquals(
            ProgressPhotosCommand.Retry(pending),
            update.update(state, ProgressPhotosEvent.Ui.RetryUpload).commands.single(),
        )

        repository.isOffline = false
        handler.handle(flowOf(ProgressPhotosCommand.Retry(pending))).toList()
        assertEquals(listOf(pending.photo), repository.sent)
    }

    @Test
    fun `a failed refresh keeps the photos and a coach without permission is told so`() {
        val own = loaded(isOwn = true, ProgressAlbum(listOf(photo)))
        val offline = own.on(ProgressPhotosEvent.Ui.Refresh).on(ProgressPhotosEvent.Internal.LoadFailed(me))
        assertEquals(listOf("Сбоку"), mapper.map(offline).days.single().photos.map { it.poseLabel })

        val coach = mapper.map(loaded(isOwn = false, ProgressAlbum()))
        assertEquals("Клиент пока не показывает вам фото", coach.message)
        assertTrue(!coach.canEdit && !coach.canShare)
    }
}
