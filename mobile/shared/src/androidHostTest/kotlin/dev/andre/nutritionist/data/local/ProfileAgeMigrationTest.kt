package dev.andre.nutritionist.data.local

import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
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

/** База версии 7 (выпуск в Google Play) переходит на 8 с колонкой возраста и сохраняет профиль. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ProfileAgeMigrationTest {

    @Test
    fun profileOfVersion7SurvivesAndGetsEmptyAge() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "age_migration_test.db"
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val driver = AndroidSQLiteDriver()
        val schema = JSONObject(schemaFile(7).readText()).getJSONObject("database")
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
                    "('user-7', 'p-user-7', 180, 80.0, 'MALE', 'MODERATE', 'MAINTAIN', 2600, 120.0, 80.0, 300.0, " +
                    "80.0, 5000.0, 0, NULL, 0)",
            )
            old.execSQL("PRAGMA user_version = 7")
        } finally {
            old.close()
        }

        val database = AndroidDatabaseBuilder(context, name, driver).build()
        try {
            val profile = assertNotNull(database.profileDao().observeProfile("user-7").first())
            assertEquals(2600, profile.targetCalories)
            assertNull(profile.ageYears)
        } finally {
            database.close()
        }
    }

    private fun schemaFile(version: Int): File {
        val relative = "schemas/dev.andre.nutritionist.data.local.AppDatabase/$version.json"
        return listOf(File(relative), File("mobile/shared/$relative")).first { it.exists() }
    }
}
