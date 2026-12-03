package dev.andre.nutritionist.presentation.photo

import dev.andre.nutritionist.data.mapper.FavoriteProductEntityMapper.toFavoriteEntity
import dev.andre.nutritionist.data.remote.grpc.PhotoGrpcServiceClient
import dev.andre.nutritionist.data.repository.PhotoRepositoryImpl
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.PhotoCache
import dev.andre.nutritionist.domain.repository.PhotoProcessor
import dev.andre.nutritionist.fake.FakeFavoriteProductDao
import dev.andre.nutritionist.fake.FakeLocalRecipeDao
import dev.andre.nutritionist.fake.FakeSavedRecipeDao
import dev.andre.nutritionist.fake.FakeSocialRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import dev.andre.nutritionist.presentation.productdetail.ProductDetailState
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiStateMapper
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.isPendingUpload
import dev.andre.nutritionist.domain.repository.SavedAvatar
import dev.andre.nutritionist.domain.repository.AvatarStore
import dev.andre.nutritionist.domain.repository.StoredAvatar
import kotlin.test.assertNotNull
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.repository.PendingCardPhoto
import dev.andre.nutritionist.domain.repository.PendingPhotoStore
import dev.andre.nutritionist.domain.model.DRAFT_CARD_ID

class PhotoFeatureTest {

    private val product = PhotoTarget.OfProduct(ProductId("p-1"))
    private val update = PhotoUpdate()
    private val mapper = PhotoUiStateMapper()

    private val client = FakePhotoClient()
    private val cache = MemoryPhotoCache()
    private val favorites = FakeFavoriteProductDao()
    private val repository = PhotoRepositoryImpl(
        client = client,
        cache = cache,
        favoriteProductDao = favorites,
        localRecipeDao = FakeLocalRecipeDao(),
        savedRecipeDao = FakeSavedRecipeDao(),
        dispatchers = TestCoroutineDispatchers(),
        avatars = MemoryAvatarStore(),
        pendingPhotos = MemoryPendingPhotos(),
    )

    @Test
    fun `picking a photo uploads it once and reports the new image`() {
        val bound = reduce(PhotoState(), PhotoEvent.Ui.Bound(product, null))

        val picked = update.update(bound, PhotoEvent.Ui.Picked("content://photo"))
        val uploading = requireNotNull(picked.state)

        assertEquals(listOf<PhotoCommand>(PhotoCommand.Upload(product, "content://photo")), picked.commands)
        assertTrue(mapper.map(uploading).isBusy)
        assertTrue(update.update(uploading, PhotoEvent.Ui.Picked("content://other")).commands.isEmpty())

        val done = update.update(uploading, PhotoEvent.Internal.Uploaded(product, ImageId("img-1")))
        assertEquals(PhotoNews.Changed(product, ImageId("img-1")), done.news.first())
        assertEquals(PhotoRef(PhotoKind.PRODUCT, ImageId("img-1")), mapper.map(requireNotNull(done.state)).photo)
    }

    @Test
    fun `failed upload keeps the previous photo and repeated binding changes nothing`() {
        val bound = reduce(PhotoState(), PhotoEvent.Ui.Bound(product, ImageId("old")))
        val uploading = reduce(bound, PhotoEvent.Ui.Picked("content://photo"))

        assertNull(update.update(uploading, PhotoEvent.Ui.Bound(product, ImageId("old"))).state)
        val failed = reduce(uploading, PhotoEvent.Internal.Failed(product, "Ошибка"))

        assertEquals(ImageId("old"), failed.currentImageId)
        assertTrue(mapper.map(failed).canRemove)
    }

    @Test
    fun `handler removes the photo with empty content and reports unreadable files`() = runTest {
        val broken = PhotoCommandsFlowHandler(repository, FailingProcessor, FakeSocialRepository())

        val removed = broken.handle(flowOf<PhotoCommand>(PhotoCommand.Remove(product))).toList()
        val unreadable = broken.handle(flowOf<PhotoCommand>(PhotoCommand.Upload(product, "content://x"))).toList()

        assertEquals(listOf<PhotoEvent>(PhotoEvent.Internal.Uploaded(product, null)), removed)
        assertEquals(0, client.uploads.single().size)
        assertEquals(
            listOf<PhotoEvent>(PhotoEvent.Internal.Failed(product, "Не удалось открыть это изображение")),
            unreadable,
        )
    }

    @Test
    fun `handler loads the avatar of the opened profile`() = runTest {
        val userId = UserId("me")
        val social = FakeSocialRepository().apply {
            profiles[userId] = PublicProfile(userId, "Анна", isOpen = true, avatarImageId = ImageId("face"))
        }
        val handler = PhotoCommandsFlowHandler(repository, FailingProcessor, social)

        val events = handler.handle(flowOf<PhotoCommand>(PhotoCommand.LoadAvatar(userId))).toList()

        assertEquals(listOf<PhotoEvent>(PhotoEvent.Internal.AvatarLoaded(userId, ImageId("face"))), events)
    }

    @Test
    fun `repository downloads once and updates the favorite copy after upload`() = runTest {
        val ref = PhotoRef(PhotoKind.PRODUCT, ImageId("img-1"))
        assertContentEquals(client.content, repository.load(ref).getOrThrow())
        assertContentEquals(client.content, repository.load(ref).getOrThrow())
        assertEquals(1, client.downloads)

        val saved = Product(
            id = ProductId("p-1"),
            name = "Тофу",
            category = "OTHER",
            nutritionPer100g = NutritionFacts.ZERO,
        )
        favorites.upsert(saved.toFavoriteEntity())
        client.nextImageId = "img-2"

        val imageId = repository.upload(product, byteArrayOf(1)).getOrThrow()

        assertEquals(ImageId("img-2"), imageId)
        assertEquals("img-2", favorites.items.getValue("p-1").imageId)
    }

    @Test
    fun `photo of a new card waits for saving and moves to the saved card`() = runTest {
        val draft = PhotoTarget.OfProduct(ProductId(DRAFT_CARD_ID))
        val picked = assertNotNull(repository.upload(draft, byteArrayOf(3)).getOrThrow())
        assertTrue(picked.isPendingUpload)
        assertTrue(client.uploads.isEmpty())
        assertTrue(repository.syncPendingCardPhotos().isSuccess)
        assertTrue(client.uploads.isEmpty())

        val shown = PhotoState(target = draft, content = PhotoState.Content.Ready(picked))
        val saved = update.update(shown, PhotoEvent.Ui.Bound(product, null))
        assertEquals(listOf<PhotoCommand>(PhotoCommand.AdoptDraft(draft, product)), saved.commands)

        client.nextImageId = "sent"
        val events = PhotoCommandsFlowHandler(repository, FailingProcessor, FakeSocialRepository())
            .handle(flowOf(saved.commands.single())).toList()

        assertEquals(1, client.uploads.size)
        assertNull(repository.pendingCardPhoto(product))
        assertEquals(1, events.size)
    }

    @Test
    fun `card photo picked without network is shown and sent later`() = runTest {
        val dish = byteArrayOf(5, 6)
        favorites.upsert(
            Product(ProductId("p-1"), name = "Тофу", category = "OTHER", nutritionPer100g = NutritionFacts.ZERO)
                .toFavoriteEntity(),
        )
        client.failure = DomainError.NetworkUnavailable("offline")

        val picked = assertNotNull(repository.upload(product, dish).getOrThrow())

        assertTrue(picked.isPendingUpload)
        assertEquals(picked.raw, favorites.items.getValue("p-1").imageId)
        assertEquals(PendingCardPhoto(picked), repository.pendingCardPhoto(product))
        // Карточка пришла со старым фото: экран всё равно показывает выбранное.
        val bound = update.update(PhotoState(), PhotoEvent.Ui.Bound(product, ImageId("old")))
        val events = PhotoCommandsFlowHandler(repository, FailingProcessor, FakeSocialRepository())
            .handle(flowOf(bound.commands.single())).toList()
        assertEquals(listOf<PhotoEvent>(PhotoEvent.Internal.PendingFound(product, picked)), events)
        assertTrue(repository.syncPendingCardPhotos().isFailure)

        client.failure = null
        client.nextImageId = "sent"

        assertTrue(repository.syncPendingCardPhotos().isSuccess)
        assertEquals("sent", favorites.items.getValue("p-1").imageId)
        assertNull(repository.pendingCardPhoto(product))
    }

    @Test
    fun `avatar picked without network is shown and sent later`() = runTest {
        val me = UserId("me")
        val face = byteArrayOf(7, 8)
        client.failure = DomainError.NetworkUnavailable("offline")

        val picked = assertNotNull(repository.upload(PhotoTarget.OfUser(me), face).getOrThrow())

        assertTrue(picked.isPendingUpload)
        assertEquals(SavedAvatar(picked, isPending = true), repository.savedAvatar(me))
        assertContentEquals(face, repository.load(PhotoRef(PhotoKind.AVATAR, picked)).getOrThrow())
        assertTrue(repository.syncPendingAvatar(me).isFailure)
        // Ответ сервера о прежнем фото не затирает неотправленное.
        repository.rememberAvatar(me, ImageId("old"))
        assertEquals(true, repository.savedAvatar(me)?.isPending)

        client.failure = null
        client.nextImageId = "sent"

        assertTrue(repository.syncPendingAvatar(me).isSuccess)
        assertEquals(SavedAvatar(ImageId("sent"), isPending = false), repository.savedAvatar(me))
    }

    @Test
    fun `server refusal drops the queued avatar and offline profile keeps the known one`() = runTest {
        val me = UserId("me")
        repository.rememberAvatar(me, ImageId("face"))
        val social = FakeSocialRepository().apply { errorToThrow = DomainError.NetworkUnavailable("offline") }
        val events = PhotoCommandsFlowHandler(repository, FailingProcessor, social)
            .handle(flowOf<PhotoCommand>(PhotoCommand.LoadAvatar(me))).toList()
        assertEquals(listOf<PhotoEvent>(PhotoEvent.Internal.AvatarLoaded(me, ImageId("face"))), events)

        client.failure = DomainError.NetworkUnavailable("offline")
        repository.upload(PhotoTarget.OfUser(me), byteArrayOf(1)).getOrThrow()
        client.failure = DomainError.ValidationError("argument", "too large")

        assertTrue(repository.syncPendingAvatar(me).isSuccess)
        assertEquals(SavedAvatar(ImageId("face"), isPending = false), repository.savedAvatar(me))
    }

    @Test
    fun `photo changes own card, and a copy for a foreign card opened as mine`() {
        val own = ProductDetailState(
            productId = ProductId("p-1"),
            isEditable = true,
            currentUserId = UserId("me"),
            authorId = UserId("me"),
            imageId = ImageId("img"),
        )
        val detail = ProductDetailUiStateMapper()

        assertEquals(product, detail.map(own).photoTarget)
        assertNull(detail.map(own.copy(authorId = UserId("other"))).photoTarget)
        assertEquals(product, detail.map(own.copy(isEditable = false)).photoTarget)
        assertEquals(product, detail.map(own.copy(mealRecordId = MealRecordId("record"))).photoTarget)
        // Чужая карточка из дневника, планов или избранного: фото достаётся будущей копии.
        val foreign = own.copy(
            authorId = UserId("other"),
            originalProduct = Product(ProductId("p-1"), "Йогурт", category = "DAIRY", nutritionPer100g = NutritionFacts.ZERO),
            copyId = ProductId("copy-1"),
        )
        assertEquals(PhotoTarget.OfProduct(ProductId("copy-1")), detail.map(foreign).photoTarget)
        assertNull(detail.map(foreign.copy(isEditable = false)).photoTarget)
        assertEquals(ImageId("img"), detail.map(own.copy(isEditable = false)).photo?.id)
        val draft = PhotoTarget.OfProduct(ProductId(DRAFT_CARD_ID))
        assertEquals(draft, detail.map(ProductDetailState(isEditable = true)).photoTarget)
    }

    private fun reduce(state: PhotoState, event: PhotoEvent): PhotoState =
        update.update(state, event).state ?: state

    private class FakePhotoClient : PhotoGrpcServiceClient {
        val content = byteArrayOf(7, 8, 9)
        val uploads = mutableListOf<ByteArray>()
        var downloads = 0
        var nextImageId = ""
        var failure: Throwable? = null

        override suspend fun upload(target: PhotoTarget, content: ByteArray): String {
            failure?.let { throw it }
            uploads.add(content)
            return nextImageId
        }

        override suspend fun download(ref: PhotoRef): ByteArray {
            downloads++
            return content
        }
    }

    private class MemoryPhotoCache : PhotoCache {
        private val items = mutableMapOf<ImageId, ByteArray>()
        override suspend fun read(id: ImageId): ByteArray? = items[id]
        override suspend fun write(id: ImageId, content: ByteArray) {
            items[id] = content
        }
    }

    private class MemoryPendingPhotos : PendingPhotoStore {
        private val items = mutableMapOf<PhotoTarget, ByteArray>()
        override suspend fun read(target: PhotoTarget): ByteArray? = items[target]
        override suspend fun write(target: PhotoTarget, content: ByteArray?) {
            if (content == null) items.remove(target) else items[target] = content
        }
        override suspend fun targets(): List<PhotoTarget> = items.keys.toList()
    }

    private class MemoryAvatarStore : AvatarStore {
        private val items = mutableMapOf<UserId, StoredAvatar>()
        override suspend fun read(userId: UserId): StoredAvatar? = items[userId]
        override suspend fun write(userId: UserId, avatar: StoredAvatar) {
            items[userId] = avatar
        }
    }

    private object FailingProcessor : PhotoProcessor {
        override suspend fun prepareJpeg(sourceUri: String): Result<ByteArray> =
            Result.failure(IllegalStateException("cannot decode"))
    }
}
