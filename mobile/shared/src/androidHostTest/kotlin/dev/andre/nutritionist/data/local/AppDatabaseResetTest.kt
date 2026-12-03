package dev.andre.nutritionist.data.local

import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertNull

/** Пока приложение в стадии MVP, база прежней версии заменяется новой без ошибки при запуске. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AppDatabaseResetTest {

    @Test
    fun databaseOfEarlierBuildIsRecreated() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "reset_test.db"
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val driver = AndroidSQLiteDriver()
        val old = driver.open(file.absolutePath)
        try {
            old.execSQL("CREATE TABLE `profiles` (`userId` TEXT NOT NULL, PRIMARY KEY(`userId`))")
            old.execSQL("INSERT INTO `profiles` VALUES ('old-user')")
            old.execSQL("PRAGMA user_version = 15")
        } finally {
            old.close()
        }

        val database = AndroidDatabaseBuilder(context, name, driver).build()
        try {
            assertNull(database.profileDao().observeProfile("old-user").first())
        } finally {
            database.close()
        }
    }
}
