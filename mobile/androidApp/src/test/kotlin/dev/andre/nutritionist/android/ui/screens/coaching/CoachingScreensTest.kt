package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachLinkStatus
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.coaching.CoachStudentLinkUiModel
import dev.andre.nutritionist.presentation.coaching.CoachStudentMenuEvent
import dev.andre.nutritionist.presentation.coaching.CoachStudentMenuUiState
import dev.andre.nutritionist.presentation.coaching.CoachStudentsEvent
import dev.andre.nutritionist.presentation.coaching.CoachStudentsUiState
import dev.andre.nutritionist.presentation.coaching.StudentCoachInviteUiModel
import dev.andre.nutritionist.presentation.coaching.StudentCoachingEvent
import dev.andre.nutritionist.presentation.coaching.StudentCoachingUiState
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import dev.andre.nutritionist.presentation.mealplans.MealPlansUiState
import dev.andre.nutritionist.presentation.mealplans.PlanHeaderUiModel
import dev.andre.nutritionist.presentation.mealplans.PlanSectionUiModel
import dev.andre.nutritionist.presentation.mealplans.PlanSummaryUiModel
import dev.andre.nutritionist.presentation.mealplans.PlanTabUiModel
import dev.andre.nutritionist.presentation.mealplans.SelectedPlanUiModel
import dev.andre.nutritionist.presentation.model.DiaryMealSectionUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-rRU-w411dp-h915dp")
class CoachingScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun coachStudentsScreenRendersLinksAndDispatchesInvite() {
        val events = mutableListOf<CoachStudentsEvent.Ui>()
        val state = CoachStudentsUiState(
            studentIdInput = "student-10",
            canViewDiary = true,
            content = CoachStudentsUiState.Content.Success(
                links = listOf(
                    CoachStudentLinkUiModel(
                        linkId = CoachLinkId("l1"),
                        studentId = UserId("student-1"),
                        studentLabel = "student-1",
                        status = CoachLinkStatus.ACTIVE,
                        statusLabel = "ACTIVE",
                        canViewDiary = true,
                        diaryAccessLabel = "Доступ к дневнику: Да",
                        canOpenDiary = true,
                    ),
                ),
            ),
        )

        composeRule.setContent {
            CoachStudentsScreen(
                state = state,
                onEvent = { events.add(it) },
                onBackClick = {},
            )
        }

        composeRule.onNodeWithText("student-1").assertIsDisplayed()
        composeRule.onNodeWithText("Открыть дневник").performClick()
        composeRule.onNodeWithText("Пригласить ученика").performClick()
        assertTrue(events.contains(CoachStudentsEvent.Ui.OpenDiaryClicked(UserId("student-1"))))
        assertTrue(events.contains(CoachStudentsEvent.Ui.InviteClicked))
    }

    @Test
    fun studentCoachingScreenAcceptsAndRevokesCoach() {
        val events = mutableListOf<StudentCoachingEvent.Ui>()
        val state = StudentCoachingUiState(
            content = StudentCoachingUiState.Content.Success(
                pendingInvites = listOf(
                    StudentCoachInviteUiModel(
                        linkId = CoachLinkId("link-pending"),
                        coachLabel = "Тренер: coach-1",
                        status = CoachLinkStatus.PENDING,
                        canViewDiary = true,
                        diaryAccessLabel = "Доступ к дневнику разрешён",
                        isBusy = false,
                    ),
                ),
                activeCoaches = listOf(
                    StudentCoachInviteUiModel(
                        linkId = CoachLinkId("link-active"),
                        coachLabel = "Тренер: coach-2",
                        status = CoachLinkStatus.ACTIVE,
                        canViewDiary = true,
                        diaryAccessLabel = "Доступ к дневнику разрешён",
                        isBusy = false,
                        feedback = "Проверьте размер порции",
                    ),
                ),
                availablePlans = emptyList(),
            ),
        )

        composeRule.setContent {
            StudentCoachingScreen(
                state = state,
                onEvent = { events.add(it) },
                onBackClick = {},
            )
        }

        composeRule.onNodeWithText("Принять").performClick()
        composeRule.onNodeWithText("Проверьте размер порции").assertIsDisplayed()
        composeRule.onNodeWithText("Отвязать тренера").performClick()
        assertTrue(events.contains(StudentCoachingEvent.Ui.AcceptInviteClicked(CoachLinkId("link-pending"))))
        assertTrue(events.contains(StudentCoachingEvent.Ui.RevokeCoachClicked(CoachLinkId("link-active"))))
    }

    @Test
    fun coachStudentMenuScreenDispatchesGrantAccess() {
        val menuEvents = mutableListOf<CoachStudentMenuEvent.Ui>()
        val menuState = CoachStudentMenuUiState(
            studentIdLabel = "student-1",
            dateLabel = "Сегодня",
            planIdInput = "plan-1",
            content = CoachStudentMenuUiState.Content.Success(
                selectedPlanTitle = "План 7 дней",
                selectedPlanSummary = "7 дн. • FREE",
                availablePlans = emptyList(),
                factSummaryLabel = "Факт: 400 ккал",
                diaryError = null,
                diaryEntries = emptyList(),
                issuedGrants = emptyList(),
            ),
        )
        composeRule.setContent {
            CoachStudentMenuScreen(
                state = menuState,
                onEvent = { menuEvents.add(it) },
                onBackClick = {},
            )
        }
        composeRule.onNodeWithText("Выдать доступ к меню").performClick()
        assertTrue(menuEvents.contains(CoachStudentMenuEvent.Ui.GrantAccessClicked))
    }

    @Test
    fun mealPlansScreenDispatchesPlanActions() {
        val planEvents = mutableListOf<MealPlansEvent.Ui>()
        val planId = MealPlanTemplateId("plan-1")
        val planState = MealPlansUiState(
            content = MealPlansUiState.Content.Success(
                header = PlanHeaderUiModel(
                    title = "Сушка 2400 ккал",
                    subtitle = "Цель: снижение жировой массы",
                    planId = planId,
                    isActive = true,
                    canEdit = true,
                ),
                tabs = listOf(PlanTabUiModel(planId, "СУШКА 2400", isSelected = true, canDelete = true)),
                plan = SelectedPlanUiModel(
                    id = planId,
                    summary = PlanSummaryUiModel(
                        caloriesValue = "2 000",
                        caloriesTargetLabel = "из 2 050 ккал",
                        macrosLabel = "137г / 80г / 156г",
                        proteinsShare = 0.3f,
                        fatsShare = 0.3f,
                        carbsShare = 0.4f,
                        totalCostLabel = "1 575 ₽",
                        budgetLabel = "Бюджет: ~1 800 ₽",
                        canAddDish = true,
                        canApplyDay = true,
                    ),
                    days = emptyList(),
                    sections = listOf(
                        PlanSectionUiModel(
                            section = DiaryMealSectionUiModel(MealType.BREAKFAST, "Завтрак"),
                            countLabel = null,
                            addLabel = "Добавить блюдо в завтрак",
                        ),
                    ),
                    selectedDay = 1,
                    canEdit = true,
                ),
            ),
        )
        composeRule.setContent {
            MealPlansAndPublishScreen(
                state = planState,
                onEvent = { planEvents.add(it) },
                onBackClick = {},
            )
        }
        composeRule.onNodeWithText("Активен").assertIsDisplayed()
        composeRule.onNodeWithText("Общая стоимость блюд: 1 575 ₽").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Добавить блюдо").performClick()
        composeRule.onNodeWithContentDescription("Добавить день в дневник").performClick()
        composeRule.onNodeWithContentDescription("Настройки плана").performClick()
        composeRule.onNodeWithContentDescription("Изменить план").performClick()
        composeRule.onNodeWithContentDescription("Действия с планом").performClick()
        composeRule.onNodeWithContentDescription("Удалить план СУШКА 2400").performClick()
        composeRule.onNodeWithTag("new_plan_tab").performClick()
        composeRule.onNodeWithTag("plan_add_BREAKFAST").performClick()
        assertEquals(
            listOf(
                MealPlansEvent.Ui.AddDishClicked(MealType.BREAKFAST),
                MealPlansEvent.Ui.ApplyPlanDayClicked(planId, 1),
                MealPlansEvent.Ui.SettingsClicked,
                MealPlansEvent.Ui.EditClicked,
                MealPlansEvent.Ui.MenuClicked,
                MealPlansEvent.Ui.DeleteClicked(planId),
                MealPlansEvent.Ui.NewPlanClicked,
                MealPlansEvent.Ui.AddDishClicked(MealType.BREAKFAST),
            ),
            planEvents,
        )
    }
}
