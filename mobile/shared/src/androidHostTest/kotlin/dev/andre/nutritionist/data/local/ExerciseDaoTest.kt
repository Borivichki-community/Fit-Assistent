package dev.andre.nutritionist.data.local

import androidx.room.Room
import app.cash.turbine.test
import dev.andre.nutritionist.data.local.dao.ExerciseDao
import dev.andre.nutritionist.data.local.entity.ExerciseRecordEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExerciseDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: ExerciseDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<AppDatabase>(RuntimeEnvironment.getApplication())
            .allowMainThreadQueries()
            .build()
        dao = database.exerciseDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun entity(id: String, user: String = "me", day: String = "2026-12-07", name: String = "Бег") =
        ExerciseRecordEntity(id, user, day, name, minutes = 30, caloriesBurned = 250, source = "MANUAL")

    @Test
    fun `a day shows only its own exercises of its owner`() = runTest {
        dao.upsert(entity("a"))
        dao.upsert(entity("b", day = "2026-12-08"))
        dao.upsert(entity("c", user = "other"))

        dao.observeDay("me", "2026-12-07").test {
            assertEquals(listOf("a"), awaitItem().map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saving again replaces and delete removes only the owners record`() = runTest {
        dao.upsert(entity("a", name = "Бег"))
        dao.upsert(entity("a", name = "Ходьба"))
        dao.delete("other", "a")

        dao.observeDay("me", "2026-12-07").test {
            assertEquals(listOf("Ходьба"), awaitItem().map { it.name })
            dao.delete("me", "a")
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
