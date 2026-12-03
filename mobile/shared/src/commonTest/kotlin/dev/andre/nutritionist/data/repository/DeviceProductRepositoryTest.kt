package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.asOwnCopy
import dev.andre.nutritionist.fake.FakeCatalogRemoteDataSource
import dev.andre.nutritionist.fake.FakeDeviceProductDao
import dev.andre.nutritionist.fake.FakeFavoriteProductDao
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceProductRepositoryTest {

    private val me = UserId("me")

    // Репозиторий ждёт сервер по часам своего диспетчера, поэтому они общие с runTest.
    private val scheduler = TestCoroutineScheduler()
    private val remote = FakeCatalogRemoteDataSource()
    private val device = FakeDeviceProductDao()
    private val favorites = FakeFavoriteProductDao()
    private val repository = CatalogRepositoryImpl(
        remoteDataSource = remote,
        favoriteProductDao = favorites,
        dispatchers = TestCoroutineDispatchers(UnconfinedTestDispatcher(scheduler)),
        deviceProductDao = device,
        userIdProvider = UserIdProvider { me },
    )

    private val yogurt = Product(
        id = ProductId("yogurt"),
        name = "Йогурт",
        barcode = "460000000001",
        category = "DAIRY",
        nutritionPer100g = NutritionFacts(65.0, 4.0, 1.0, 10.0),
        authorId = UserId("author"),
    )

    @Test
    fun `new product is kept on the device without network and sent later with the same id`() = runTest(scheduler) {
        remote.shouldFail = DomainError.NetworkUnavailable("offline")

        val created = repository.createProduct(yogurt.copy(id = ProductId(""), barcode = null)).getOrThrow()

        assertTrue(created.id.raw.isNotBlank())
        assertEquals(me, created.authorId)
        assertEquals(created.name, repository.getProduct(created.id).getOrThrow().name)
        assertTrue(repository.syncPendingProducts(me).isFailure)

        remote.shouldFail = null
        assertTrue(repository.syncPendingProducts(me).isSuccess)

        assertTrue(remote.products.containsKey(created.id))
        assertEquals(SyncStatus.SYNCED.name, device.getById(created.id.raw)?.syncStatus)
    }

    @Test
    fun `changing a published own product offline takes it off publication`() = runTest(scheduler) {
        val published = repository.createProduct(
            yogurt.copy(id = ProductId("mine"), visibility = ContentVisibility.PUBLIC),
        ).getOrThrow()
        remote.shouldFail = DomainError.NetworkUnavailable("offline")

        val changed = repository.updateProduct(published.copy(name = "Йогурт греческий")).getOrThrow()

        assertEquals(ContentVisibility.PRIVATE, changed.visibility)
    }

    @Test
    fun `copy replaces the original favorite and is found by the original`() = runTest(scheduler) {
        repository.saveFavoriteProductSnapshot(yogurt).getOrThrow()
        val copy = repository.createProduct(yogurt.asOwnCopy(ProductId.generate(), me)).getOrThrow()

        repository.replaceFavoriteWithCopy(yogurt.id, copy)

        assertNotEquals(yogurt.id, copy.id)
        assertNull(copy.barcode)
        assertEquals(listOf(copy.id), repository.observeFavoriteProducts().first().map { it.id })
        assertEquals(copy.id, repository.findOwnCopy(yogurt.id)?.id)
        assertEquals(setOf(yogurt.id), repository.observeCopiedProductIds().first())
    }

    @Test
    fun `slow server does not hold the confirmation and the product is sent later`() = runTest(scheduler) {
        remote.answerDelayMillis = 30_000L
        val slow = CatalogRepositoryImpl(
            remoteDataSource = remote,
            favoriteProductDao = favorites,
            dispatchers = TestCoroutineDispatchers(StandardTestDispatcher(testScheduler)),
            deviceProductDao = device,
            userIdProvider = UserIdProvider { me },
        )

        val created = slow.createProduct(yogurt.copy(id = ProductId("slow"))).getOrThrow()

        assertEquals(QUICK_SEND_MILLIS, currentTime)
        assertEquals(ProductId("slow"), created.id)
        assertEquals(SyncStatus.PENDING.name, device.getById("slow")?.syncStatus)
        // Фоновая синхронизация ждёт ответ столько, сколько нужно.
        assertTrue(slow.syncPendingProducts(me).isSuccess)
        assertEquals(SyncStatus.SYNCED.name, device.getById("slow")?.syncStatus)
    }

    @Test
    fun `refused change is not left on the device`() = runTest(scheduler) {
        remote.shouldFail = DomainError.ValidationError("barcode", "taken")

        val result = repository.createProduct(yogurt.copy(id = ProductId("refused")))

        assertTrue(result.isFailure)
        assertNull(device.getById("refused"))
    }
}
