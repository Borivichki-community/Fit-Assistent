package dev.andre.nutritionist.data.local

import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import dev.andre.nutritionist.data.local.entity.LocalRecipeEntity
import dev.andre.nutritionist.data.repository.LocalCacheRepositoryImpl
import dev.andre.nutritionist.domain.coroutines.DefaultCoroutineDispatchers
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LocalCacheClearTest {

    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<AppDatabase>(RuntimeEnvironment.getApplication())
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun clearingRemovesOnlyDownloadedCopiesOfOtherAuthors() = runTest {
        val dao = database.localRecipeDao()
        dao.upsertRecipe(recipe("downloaded", author = "someone", status = "SYNCED"))
        dao.upsertRecipe(recipe("system", author = null, status = "SYNCED"))
        dao.upsertRecipe(recipe("mine", author = "me", status = "SYNCED"))
        dao.upsertRecipe(recipe("unsent", author = "someone", status = "PENDING"))
        var filesCleared = false
        val repository = LocalCacheRepositoryImpl(
            searchHistoryDao = database.catalogSearchHistoryDao(),
            localRecipeDao = dao,
            localMealPlanDao = database.localMealPlanDao(),
            assignedPlanDao = database.assignedPlanDao(),
            dispatchers = DefaultCoroutineDispatchers(),
            platformCache = { filesCleared = true },
        )

        repository.clear(UserId("me")).getOrThrow()

        assertNull(dao.getRawById("downloaded"))
        assertNull(dao.getRawById("system"))
        assertNotNull(dao.getRawById("mine"))
        assertNotNull(dao.getRawById("unsent"))
        assertTrue(filesCleared)
    }

    private fun recipe(id: String, author: String?, status: String) = LocalRecipeEntity(
        id = id,
        title = id,
        authorType = "USER",
        authorId = author,
        visibility = "PUBLIC",
        syncStatus = status,
        idempotencyKey = "key-$id",
        updatedAtEpochMs = 0L,
    )
}
