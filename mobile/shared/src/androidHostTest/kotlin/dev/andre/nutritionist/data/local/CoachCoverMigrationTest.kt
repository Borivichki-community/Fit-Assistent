package dev.andre.nutritionist.data.local

import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import dev.andre.nutritionist.data.local.entity.CoachCoverEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** База версии 11 переходит на 12: появляется таблица фона шапки тренера, профиль на месте. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CoachCoverMigrationTest {

    @Test
    fun databaseOfVersion11GetsCoachCoversAndKeepsProfile() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "coach_cover_migration_test.db"
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        file.delete()
        val driver = AndroidSQLiteDriver()
        val schema = JSONObject(schemaFile(11).readText()).getJSONObject("database")
        val old = driver.open(file.absolutePath)
        try {
            val entities = schema.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) {
                    for (i in 0 until indices.length()) {
                        old.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (index in 0 until setup.length()) old.execSQL(setup.getString(index))
            old.execSQL(
                "INSERT INTO `profiles` (`userId`, `profileId`, `heightCm`, `weightKg`, `gender`, `activityLevel`, " +
                    "`goalType`, `targetCalories`, `targetProteinsGrams`, `targetFatsGrams`, `targetCarbsGrams`, " +
                    "`targetWeightKg`, `weeklyBudget`, `updatedAtEpochMs`, `regionId`, `pendingSync`) VALUES " +
                    "('user-11', 'p-user-11', 170, 70.0, 'FEMALE', 'MODERATE', 'MAINTAIN', 2100, 100.0, 70.0, 250.0, " +
                    "70.0, 4000.0, 0, NULL, 0)",
            )
            old.execSQL("PRAGMA user_version = 11")
        } finally {
            old.close()
        }

        val database = AndroidDatabaseBuilder(context, name, driver).build()
        try {
            assertEquals(2100, assertNotNull(database.profileDao().observeProfile("user-11").first()).targetCalories)
            val covers = database.coachCoverDao()
            assertNull(covers.get("user-11"))
            covers.put(CoachCoverEntity("user-11", "gradient:sunset", pendingPicture = byteArrayOf(1, 2), pendingSync = true))
            assertEquals(1, covers.markSent("user-11", chosen = "gradient:sunset", sent = "gradient:sunset"))
            val stored = assertNotNull(covers.get("user-11"))
            assertEquals("gradient:sunset", stored.cover)
            assertNull(stored.pendingPicture)
        } finally {
            database.close()
        }
    }

    private fun schemaFile(version: Int): File {
        val relative = "schemas/dev.andre.nutritionist.data.local.AppDatabase/$version.json"
        return listOf(File(relative), File("mobile/shared/$relative")).first { it.exists() }
    }
}
