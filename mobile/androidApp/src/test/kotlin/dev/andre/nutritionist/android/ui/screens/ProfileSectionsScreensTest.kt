package dev.andre.nutritionist.android.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.andre.nutritionist.android.ui.screens.notifications.NotificationsScreen
import dev.andre.nutritionist.android.ui.screens.publications.MyPublicationsScreen
import dev.andre.nutritionist.android.ui.screens.settings.SettingsScreen
import dev.andre.nutritionist.android.work.WorkManagerReminderScheduler
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.notification.MealReminderTime
import dev.andre.nutritionist.presentation.notifications.InviteUiModel
import dev.andre.nutritionist.presentation.notifications.NotificationsEvent
import dev.andre.nutritionist.presentation.notifications.NotificationsUiState
import dev.andre.nutritionist.presentation.notifications.ReminderUiModel
import dev.andre.nutritionist.presentation.publications.MyPublicationsEvent
import dev.andre.nutritionist.presentation.publications.MyPublicationsUiState
import dev.andre.nutritionist.presentation.publications.PublicationItemUiModel
import dev.andre.nutritionist.presentation.publications.PublicationRef
import dev.andre.nutritionist.presentation.settings.SettingsDialog
import dev.andre.nutritionist.presentation.settings.SettingsEvent
import dev.andre.nutritionist.presentation.settings.SettingsUiState
import dev.andre.nutritionist.presentation.settings.VisibilityUiModel
import java.time.Duration
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-rRU-w411dp-h915dp")
class ProfileSectionsScreensTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun settingsShowThreeSectionsAndDispatchChoices() {
        val events = mutableListOf<SettingsEvent.Ui>()
        val state = SettingsUiState(
            content = SettingsUiState.Content.Ready(
                displayName = "Анна",
                email = "anna@example.com",
                visibility = VisibilityUiModel.Loaded(isOpen = true, followersLabel = "2 подписчика"),
                regionLabel = "Москва",
                unitsLabel = "Метрические: г, кг, ккал, ₽",
                languageLabel = "Как в системе",
                themeLabel = "Тёмная",
            ),
        )
        compose.setContent {
            SettingsScreen(
                state = state,
                onEvent = { events.add(it) },
                onBackClick = {},
                onManageSessionsClick = {},
                onLogoutClick = {},
            )
        }

        compose.onNodeWithText("Аккаунт и приватность").assertIsDisplayed()
        compose.onNodeWithText("Открытый профиль").performClick()
        compose.onNodeWithText("Москва").performScrollTo().performClick()
        compose.onNodeWithText("Тема оформления").performScrollTo().performClick()
        compose.onNodeWithText("Экспорт данных").performScrollTo().performClick()

        assertEquals(
            listOf(
                SettingsEvent.Ui.ProfileOpenChanged(false),
                SettingsEvent.Ui.DialogRequested(SettingsDialog.REGION),
                SettingsEvent.Ui.DialogRequested(SettingsDialog.THEME),
                SettingsEvent.Ui.DialogRequested(SettingsDialog.EXPORT),
            ),
            events,
        )
    }

    @Test
    fun notificationsAnswerInviteAndToggleReminder() {
        val events = mutableListOf<NotificationsEvent.Ui>()
        val linkId = CoachLinkId("link")
        val state = NotificationsUiState(
            reminders = listOf(ReminderUiModel(MealType.LUNCH, "Обед", "13:00", enabled = false)),
            content = NotificationsUiState.Content.Success(
                invites = listOf(InviteUiModel(linkId, "Приглашение от тренера", "Анна приглашает", false)),
                syncProblem = null,
                warning = null,
            ),
        )
        compose.setContent { NotificationsScreen(state = state, onEvent = { events.add(it) }, onBackClick = {}) }

        compose.onNodeWithText("Принять").performClick()
        compose.onNodeWithText("Обед").performScrollTo().performClick()

        assertEquals(
            listOf(
                NotificationsEvent.Ui.InviteAnswered(linkId, accept = true),
                NotificationsEvent.Ui.ReminderToggled(MealType.LUNCH, enabled = true),
            ),
            events,
        )
    }

    @Test
    fun publicationsAskToUnpublish() {
        val events = mutableListOf<MyPublicationsEvent.Ui>()
        val ref = PublicationRef.Recipe(RecipeId("r1"))
        val state = MyPublicationsUiState(
            content = MyPublicationsUiState.Content.Success(
                recipes = listOf(PublicationItemUiModel(ref, "Борщ", "Рецепт · 80 ккал на 100 г", false)),
                products = emptyList(),
            ),
        )
        compose.setContent {
            MyPublicationsScreen(state = state, onEvent = { events.add(it) }, onBackClick = {}, onOpen = {})
        }

        compose.onNodeWithTag("publication_action_recipe:r1", useUnmergedTree = true).performClick()

        assertEquals(listOf<MyPublicationsEvent.Ui>(MyPublicationsEvent.Ui.UnpublishClicked(ref)), events)
    }

    @Test
    fun passedReminderTimeMovesToTomorrow() {
        val noon = ZonedDateTime.of(2026, 11, 29, 12, 0, 0, 0, ZoneOffset.UTC)

        assertEquals(Duration.ofHours(1), WorkManagerReminderScheduler.delayUntil(MealReminderTime.LUNCH, noon))
        assertEquals(Duration.ofHours(21), WorkManagerReminderScheduler.delayUntil(MealReminderTime.BREAKFAST, noon))
    }
}
