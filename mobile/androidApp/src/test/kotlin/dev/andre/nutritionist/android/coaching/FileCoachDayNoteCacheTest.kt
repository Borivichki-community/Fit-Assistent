package dev.andre.nutritionist.android.coaching

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class FileCoachDayNoteCacheTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dispatchers = object : CoroutineDispatchers {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
    }

    private val link = CoachLinkId("link/1")

    @Test
    fun `a new answer replaces only its own days and survives a restart`() = runTest {
        val directory = File(folder.root, "notes")
        val cache = FileCoachDayNoteCache(directory, dispatchers)
        assertNull(cache.read(link))

        val first = CoachDayNote(LocalDate(2026, 11, 17), "Прошлая неделя", approved = true)
        val old = CoachDayNote(LocalDate(2026, 11, 24), "Мало белка")
        cache.write(link, LocalDate(2026, 11, 16), LocalDate(2026, 11, 22), listOf(first))
        cache.write(link, LocalDate(2026, 11, 23), LocalDate(2026, 11, 29), listOf(old))
        val new = CoachDayNote(LocalDate(2026, 11, 25), "Хорошо")
        cache.write(link, LocalDate(2026, 11, 23), LocalDate(2026, 11, 29), listOf(new))

        assertEquals(listOf(first, new), FileCoachDayNoteCache(directory, dispatchers).read(link))
    }
}
