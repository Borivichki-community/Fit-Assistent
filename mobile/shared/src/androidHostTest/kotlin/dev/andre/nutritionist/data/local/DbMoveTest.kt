package dev.andre.nutritionist.data.local

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import dev.andre.nutritionist.data.local.dao.OwnedFavoriteProductDao
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.model.UserId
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

/** Обновление приложения переносит базу версии 4, а «Избранное» у каждого аккаунта своё. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DbMoveTest {

    @Test
    fun favorites() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "m.db"
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val driver = AndroidSQLiteDriver()
        val old = driver.open(file.absolutePath)
        try {
            createVersion4(old)
            old.execSQL(
                "INSERT INTO favorite_products (id, product_id, name, category, calories, proteins, fats, carbs, saved_at) " +
                    "VALUES ('p-1', 'p-1', 'Творог', 'OTHER', 120.0, 18.0, 4.0, 3.0, 1)",
            )
        } finally {
            old.close()
        }

        val database = AndroidDatabaseBuilder(context, name, driver).build()
        try {
            var user = UserId("first") // mutable by design: аккаунт меняется по ходу теста
            val favorites = OwnedFavoriteProductDao(database.favoriteProductRoomDao(), UserIdProvider { user })

            assertEquals(listOf("Творог"), favorites.observeAll().first().map { it.name })

            user = UserId("second")
            assertEquals(emptyList(), favorites.observeAll().first().map { it.name })

            user = UserId("first")
            assertEquals(listOf("Творог"), favorites.observeAll().first().map { it.name })
        } finally {
            database.close()
        }
    }

    /** Таблицы версии 4 берутся из выгруженной схемы, а не переписываются здесь вручную. */
    private fun createVersion4(connection: SQLiteConnection) {
        val schema = JSONObject(File("schemas/dev.andre.nutritionist.data.local.AppDatabase/4.json").readText())
            .getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        for (index in 0 until entities.length()) {
            val entity = entities.getJSONObject(index)
            val table = entity.getString("tableName")
            connection.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (at in 0 until indices.length()) {
                connection.execSQL(indices.getJSONObject(at).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = schema.getJSONArray("setupQueries")
        for (index in 0 until setup.length()) connection.execSQL(setup.getString(index))
        connection.execSQL("PRAGMA user_version = 4")
    }
}
