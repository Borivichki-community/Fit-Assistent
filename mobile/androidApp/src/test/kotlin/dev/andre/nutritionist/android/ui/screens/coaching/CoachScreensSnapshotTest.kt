package dev.andre.nutritionist.android.ui.screens.coaching

import android.graphics.Bitmap
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.domain.model.CoachCover
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkInitiator
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.CoachWork
import dev.andre.nutritionist.domain.model.CoverGradient
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.coachcard.CoachCardState
import dev.andre.nutritionist.presentation.coachcard.CoachCardUiStateMapper
import dev.andre.nutritionist.presentation.coachdirectory.CoachDirectoryState
import dev.andre.nutritionist.presentation.coachdirectory.CoachDirectoryUiStateMapper
import dev.andre.nutritionist.presentation.coaching.StudentCoachingState
import dev.andre.nutritionist.presentation.coaching.StudentCoachingUiStateMapper
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Снимки экранов тренера для сравнения с макетом (docs/screenshots/v1.4) и проверка, что заявка открывает профиль.
 * Экраны рисуются с теми же маперами, что в приложении.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class CoachScreensSnapshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun snapshot(name: String, dark: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent {
            FitAssistantTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = listOf(File("../../docs/screenshots/v1.4"), File("docs/screenshots/v1.4"))
            .firstOrNull { it.parentFile?.exists() == true } ?: File("build/coach-snapshots")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun coach(id: String, name: String, followers: Long, work: CoachWork, cover: CoachCover, about: String = "") =
        PublicProfile(UserId(id), name, isOpen = true, followersCount = followers, offersCoaching = true, coachingAbout = about, work = work, coachCover = cover)

    @Test
    fun allCoaches() {
        val state = CoachDirectoryState(
            coaches = listOf(
                coach("c1", "Анна Ковалёва", 128, CoachWork("Воронеж", "World Class", homeVisits = true), CoachCover.Default, "Силовые и рацион без голода"),
                coach("c2", "Игорь Петров", 54, CoachWork(plansOnly = true), CoachCover.Gradient(CoverGradient.SUNSET), "Планы питания для набора массы"),
                coach("c3", "Мария Лис", 12, CoachWork("Воронеж", privateTrainer = true), CoachCover.Gradient(CoverGradient.OCEAN)),
            ),
            isLoaded = true,
            isSearchOpen = false,
        )
        val ui = CoachDirectoryUiStateMapper().map(state)
        snapshot("coach_1_all_coaches") { CoachDirectoryScreen(ui, onEvent = {}, onBackClick = {}, onOpenCoach = {}) }
        compose.onNodeWithTag("coach_search_open").assertDoesNotExist()
        compose.onNodeWithTag("coach_filters_toggle").assertIsDisplayed()
    }

    @Test
    fun myRequestsOpenTheCoach() {
        val state = StudentCoachingState(
            currentUserId = UserId("me"),
            content = StudentCoachingState.Content.Loaded,
            coachNames = mapOf(UserId("c1") to "Анна Ковалёва", UserId("c2") to "Игорь Петров"),
            links = listOf(
                link("l1", "c1", "2026-12-09T10:00:00Z"),
                link("l2", "c2", "2026-12-11T18:30:00Z"),
            ),
        )
        val ui = StudentCoachingUiStateMapper(timeZone = { TimeZone.UTC }).map(state)
        var opened: UserId? = null
        snapshot("coach_2_my_requests") {
            StudentCoachingScreen(ui, onEvent = {}, onBackClick = {}, onOpenCoach = { opened = it })
        }
        compose.onNodeWithTag("coach_link_l1").performClick()
        assertEquals(UserId("c1"), opened)
    }

    @Test
    fun coachSurveyCoverPicker() {
        val stored = PublicProfile(UserId("me"), "Я", isOpen = true, offersCoaching = true, coachingAbout = "Тренер по силовым")
        val state = CoachCardState(
            userId = UserId("me"),
            stored = stored,
            offersCoaching = true,
            about = stored.coachingAbout,
            cover = CoachCover.Gradient(CoverGradient.BERRY),
            isCoverPending = true,
        )
        val ui = CoachCardUiStateMapper().map(state)
        snapshot("coach_3_survey_cover") {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { CoachCardSection(ui, onEvent = {}) }
        }
        compose.onNodeWithTag("coach_cover_option_berry").assertIsDisplayed()
        compose.onNodeWithTag("coach_cover_option_picture").assertIsDisplayed()
    }

    @Test
    fun coachSurveyLight() {
        val stored = PublicProfile(UserId("me"), "Я", isOpen = true, offersCoaching = true)
        val ui = CoachCardUiStateMapper().map(
            CoachCardState(userId = UserId("me"), stored = stored, offersCoaching = true, cover = CoachCover.Gradient(CoverGradient.FOREST)),
        )
        snapshot("coach_4_survey_cover_light", dark = false) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { CoachCardSection(ui, onEvent = {}) }
        }
    }

    private fun link(id: String, coach: String, at: String) = CoachStudentLink(
        id = CoachLinkId(id),
        coachId = UserId(coach),
        studentId = UserId("me"),
        status = CoachLinkStatus.PENDING,
        canViewDiary = true,
        createdAt = Instant.parse(at),
        initiator = CoachLinkInitiator.STUDENT,
    )
}
