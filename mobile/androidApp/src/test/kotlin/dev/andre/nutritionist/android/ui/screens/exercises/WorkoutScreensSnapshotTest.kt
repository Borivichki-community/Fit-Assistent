package dev.andre.nutritionist.android.ui.screens.exercises

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.screens.activity.ActivityRingCard
import dev.andre.nutritionist.android.ui.screens.activity.TodayActivityScreen
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseKind
import dev.andre.nutritionist.domain.model.ExerciseSet
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.activity.ActivityRingUi
import dev.andre.nutritionist.presentation.activity.ActivityUiState
import dev.andre.nutritionist.presentation.activity.ExerciseUi
import dev.andre.nutritionist.domain.model.ExerciseRecordId
import dev.andre.nutritionist.presentation.exercises.ExerciseCatalogState
import dev.andre.nutritionist.presentation.exercises.ExerciseCatalogUiStateMapper
import dev.andre.nutritionist.presentation.exercises.ExerciseDetailEvent
import dev.andre.nutritionist.presentation.exercises.ExerciseDetailState
import dev.andre.nutritionist.presentation.exercises.ExerciseDetailUiStateMapper
import dev.andre.nutritionist.presentation.exercises.ExerciseDetailUpdate
import dev.andre.nutritionist.data.local.ExerciseSeed
import dev.andre.nutritionist.domain.auth.UserIdProvider
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Снимки новых экранов тренировок для просмотра дизайна (build/workout-snapshots). Экраны рисуются с теми же
 * маперами, что в приложении, поэтому подписи на снимках — настоящие.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class WorkoutScreensSnapshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val me = UserId("me")
    private val day = LocalDate(2026, 12, 8)

    private fun snapshot(name: String, dark: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent {
            FitAssistantTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/workout-snapshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun catalogOfExercises() {
        val mine = ExerciseCard(ExerciseCardId("mine"), "Гоблет-присед", ExerciseKind.STRENGTH, "Ноги", defaultSets = 4, defaultReps = 10, authorId = me, isFavorite = true)
        val state = ExerciseCatalogState(
            deviceCards = ExerciseSeed.cards.take(6).mapIndexed { i, c -> c.copy(likesCount = i * 3, isFavorite = i == 1) } + mine,
            content = ExerciseCatalogState.Content.Success(emptyList()),
        )
        val ui = ExerciseCatalogUiStateMapper(UserIdProvider { me }).map(state)
        snapshot("1_exercise_catalog") {
            ExerciseCatalogScreen(ui, onEvent = {}, onDishesClick = {}, onDestinationSelected = {})
        }
    }

    @Test
    fun exerciseCardWithRememberedWeights() {
        val bench = ExerciseSeed.cards[1].copy(likesCount = 12, instructions = "1. Лягте на скамью, лопатки сведены.\n2. Опустите штангу к низу груди.\n3. Выжмите вверх до прямых рук.")
        val last = listOf(ExerciseSet(8, 60.0), ExerciseSet(8, 60.0), ExerciseSet(8, 60.0), ExerciseSet(8, 60.0))
        val history = listOf(
            dev.andre.nutritionist.domain.model.ExerciseRecord(ExerciseRecordId("h1"), LocalDate(2026, 12, 5), bench.title, 8, 53, cardId = bench.id, sets = last),
            dev.andre.nutritionist.domain.model.ExerciseRecord(ExerciseRecordId("h2"), LocalDate(2026, 12, 2), bench.title, 8, 50, cardId = bench.id, sets = List(4) { ExerciseSet(8, 57.5) }),
        )
        val state = ExerciseDetailUpdate().update(ExerciseDetailState(day = day), ExerciseDetailEvent.Internal.Loaded(bench, me, last, 80.0, history)).state
        val ui = ExerciseDetailUiStateMapper().map(requireNotNull(state))
        snapshot("2_exercise_card") { ExerciseDetailScreen(ui, onEvent = {}, onBackClick = {}) }
    }

    @Test
    fun newExerciseForm() {
        val state = ExerciseDetailUpdate().update(ExerciseDetailState(day = day), ExerciseDetailEvent.Internal.Loaded(null, me, emptyList(), 80.0)).state
        val ui = ExerciseDetailUiStateMapper().map(requireNotNull(state))
        snapshot("3_new_exercise_form") { ExerciseDetailScreen(ui, onEvent = {}, onBackClick = {}) }
    }

    private val ring = ActivityRingUi(progress = 0.63f, value = "13,3", label = "из 21", burnedLabel = "Сожжено 600 ккал", steps = "8 431", activeCalories = "212", workouts = "2")

    @Test
    fun diaryRing() {
        snapshot("4_diary_ring") {
            Box(Modifier.padding(16.dp)) { ActivityRingCard(ring, onClick = {}) }
        }
    }

    @Test
    fun todayScreen() {
        val state = ActivityUiState(
            exercises = listOf(
                ExerciseUi(ExerciseRecordId("a"), "Жим штанги лёжа", "4 подх. · до 62,5 кг · 8 мин · 53 ккал", ExerciseCardId("b")),
                ExerciseUi(ExerciseRecordId("b"), "Бег", "30 мин · 412 ккал", ExerciseCardId("r")),
            ),
            ring = ring,
            week = listOf("Пн" to 0.3f, "Вт" to 0.0f, "Ср" to 0.55f, "Чт" to 0.2f, "Пт" to 0.7f, "Сб" to 0.0f, "Вс" to 0.63f).mapIndexed { i, (d, f) ->
                dev.andre.nutritionist.presentation.activity.StrainDayUi(d, f, "%.1f".format(f * 21).replace('.', ','), i == 6)
            },
            muscles = listOf(
                dev.andre.nutritionist.presentation.activity.MuscleLoadUi("Грудь", "12 подходов", 1f),
                dev.andre.nutritionist.presentation.activity.MuscleLoadUi("Ноги", "8 подходов", 0.66f),
                dev.andre.nutritionist.presentation.activity.MuscleLoadUi("Спина", "4 подхода", 0.33f),
            ),
        )
        snapshot("5_today") { TodayActivityScreen(state, onEvent = {}, onBackClick = {}, onAddExercise = {}, onOpenCard = { _, _ -> }) }
    }

    @Test
    fun exerciseCardLightTheme() {
        val own = ExerciseCard(ExerciseCardId("own"), "Тяга гантели в наклоне", ExerciseKind.STRENGTH, "Спина", defaultSets = 3, defaultReps = 12, authorId = me, visibility = ContentVisibility.PUBLIC, authorType = RecipeAuthorType.USER, likesCount = 4)
        val state = ExerciseDetailUpdate().update(ExerciseDetailState(day = day), ExerciseDetailEvent.Internal.Loaded(own, me, emptyList(), 80.0)).state
        val ui = ExerciseDetailUiStateMapper().map(requireNotNull(state))
        snapshot("6_own_exercise_light", dark = false) { ExerciseDetailScreen(ui, onEvent = {}, onBackClick = {}) }
    }

    @Test
    fun workoutSessionWithRest() {
        val update = ExerciseDetailUpdate()
        val bench = ExerciseSeed.cards[1]
        val last = List(4) { ExerciseSet(8, 60.0) }
        var state = requireNotNull(update.update(ExerciseDetailState(day = day), ExerciseDetailEvent.Internal.Loaded(bench, me, last, 80.0)).state)
        listOf(
            ExerciseDetailEvent.Ui.StartWorkoutClicked,
            ExerciseDetailEvent.Ui.SetDoneClicked(0),
            ExerciseDetailEvent.Internal.RestStarted(System.currentTimeMillis() + 75_000L),
        ).forEach { event -> state = update.update(state, event).state ?: state }
        val ui = ExerciseDetailUiStateMapper().map(state)
        snapshot("7_workout_session") { ExerciseDetailScreen(ui, onEvent = {}, onBackClick = {}) }
    }

    @Test
    fun cardOpenedFromTheDay() {
        val foreign = ExerciseCard(
            ExerciseCardId("foreign"), "Болгарские выпады", ExerciseKind.STRENGTH, "Ноги, ягодицы",
            defaultSets = 3, defaultReps = 10, authorId = UserId("coach"), visibility = ContentVisibility.PUBLIC, likesCount = 23,
        )
        val update = ExerciseDetailUpdate()
        val opened = requireNotNull(update.update(ExerciseDetailState(), ExerciseDetailEvent.Ui.Load(foreign.id, day, quickAdd = true)).state)
        val state = update.update(opened, ExerciseDetailEvent.Internal.Loaded(foreign, me, emptyList(), 80.0)).state
        val ui = ExerciseDetailUiStateMapper().map(requireNotNull(state))
        val author = dev.andre.nutritionist.presentation.publications.AuthorBadgeUiState.Badge("Анна Тренер", "А", null)
        snapshot("8_card_from_day") { ExerciseDetailScreen(ui, onEvent = {}, onBackClick = {}, author = author) }
    }

    @Suppress("unused")
    private val unusedDestination = AppDestination.Recipes
}
