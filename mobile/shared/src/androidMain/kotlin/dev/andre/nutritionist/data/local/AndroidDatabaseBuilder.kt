package dev.andre.nutritionist.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

class AndroidDatabaseBuilder(
    private val context: Context,
    private val databaseName: String = "fit_assistant.db",
    /** Тесты на компьютере подставляют свой драйвер: встроенная библиотека там не загружается. */
    private val driver: SQLiteDriver = BundledSQLiteDriver(),
) : DatabaseBuilder<AppDatabase> {

    override fun build(): AppDatabase {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath(databaseName)
        return Room.databaseBuilder<AppDatabase>(
            context = appContext,
            name = dbFile.absolutePath,
        )
            .setDriver(driver)
            .setQueryCoroutineContext(Dispatchers.IO)
            // Пересоздаются только базы отладочных сборок до версии 4; дальше данные переносятся.
            .fallbackToDestructiveMigrationFrom(true, 1, 2, 3)
            .fallbackToDestructiveMigrationOnDowngrade(true)
            .build()
    }
}
