package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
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
import dev.andre.nutritionist.presentation.coaching.ClientDiaryEvent
import dev.andre.nutritionist.presentation.coaching.ClientDiaryUiState
import dev.andre.nutritionist.presentation.coaching.CoachClientDayUi
import dev.andre.nutritionist.presentation.coaching.CoachClientState
import dev.andre.nutritionist.presentation.coaching.CoachStudentLinkUiModel
import dev.andre.nutritionist.presentation.coaching.MacroMetricUi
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
import dev.andre.nutritionist.android.ui.screens.mealplans.PlanSheets
import dev.andre.nutritionist.presentation.mealplans.ApplyDateUiModel
import dev.andre.nutritionist.presentation.mealplans.PlanSheetUiModel
import kotlinx.datetime.LocalDate
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-rRU-w411dp-h915dp")
class CoachingScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun coachStudentsScreenShowsPlanVersusFactAndDispatchesActions() {
        val events = mutableListOf<CoachStudentsEvent.Ui>()
        val state = CoachStudentsUiState(
            studentIdInput = "student-10",
            showInviteForm = true,
            content = CoachStudentsUiState.Content.Success(
                links = listOf(
                    CoachStudentLinkUiModel(
                        linkId = CoachLinkId("l1"),
                        studentId = UserId("student-1"),
                        studentLabel = "Алексей Иванов",
                        state = CoachClientState.ONLINE,
                        statusLabel = "На связи",
                        goalLabel = "Цель: похудение",
                        canOpenDiary = true,
                        day = CoachClientDayUi(
                            headline = "84% нормы",
                            isWarning = false,
                            metrics = listOf(MacroMetricUi("Калории", "1 850", "/ 2 200", isHighlighted = true)),
                            progress = 0.84f,
                            diaryLabel = "Дневник заполнен · записей: 3",
                            hasEntries = true,
                            spendLabel = "Расход: 180 ₽ из 714 ₽",
                        ),
                    ),
                    CoachStudentLinkUiModel(
                        linkId = CoachLinkId("l2"),
                        studentId = UserId("student-2"),
                        studentLabel = "Мария Петрова",
                        state = CoachClientState.REQUEST,
                        statusLabel = "Хочет к вам, дневник открыт",
                    ),
                ),
            ),
        )

        composeRule.setContent {
            CoachStudentsScreen(state = state, onEvent = { events.add(it) }, onBackClick = {})
        }

        composeRule.onNodeWithText("Пригласить ученика").performClick()
        composeRule.onNodeWithText("84% нормы").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Открыть дневник").performClick()
        composeRule.onNodeWithTag("coach_clients").performScrollToNode(hasText("Принять"))
        composeRule.onNodeWithText("Принять").performClick()
        assertEquals(
            listOf(
                CoachStudentsEvent.Ui.InviteClicked,
                CoachStudentsEvent.Ui.OpenDiaryClicked(UserId("student-1")),
                CoachStudentsEvent.Ui.AnswerRequestClicked(CoachLinkId("l2"), accept = true),
            ),
            events,
        )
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
    fun clientDiaryScreenOffersAssigningAndApproving() {
        val events = mutableListOf<ClientDiaryEvent.Ui>()
        val state = ClientDiaryUiState(
            title = "Алексей Иванов",
            content = ClientDiaryUiState.Content.Success(
                goalLabel = "Цель: похудение",
                planLabel = "Сушка · день 3 из 7",
                feedback = null,
                monthLabel = "Ноябрь 2026",
                weekLabel = "НЕДЕЛЯ 5",
                weekDays = emptyList(),
                loggedDates = emptySet(),
                selectedDateEpochMs = 1_795_867_200_000L,
                day = null,
                diaryNotice = "Клиент закрыл доступ к дневнику",
                remainingLabel = null,
                slots = emptyList(),
                assignments = emptyList(),
                canApprove = true,
            ),
        )

        composeRule.setContent {
            ClientDiaryScreen(state = state, onEvent = { events.add(it) }, onBackClick = {})
        }

        composeRule.onNodeWithText("Сушка · день 3 из 7").assertIsDisplayed()
        composeRule.onNodeWithText("Назначить план").performClick()
        composeRule.onNodeWithText("Одобрить план за день").performClick()
        assertEquals(listOf(ClientDiaryEvent.Ui.OpenAssign, ClientDiaryEvent.Ui.ApproveDay), events)
    }

    @Test
    fun applyDatesSheetTogglesDayAndConfirms() {
        val sheetEvents = mutableListOf<MealPlansEvent.Ui>()
        val date = LocalDate(2026, 12, 7)
        composeRule.setContent {
            PlanSheets(
                sheet = PlanSheetUiModel.ApplyDates(
                    title = "Сушка",
                    hint = "Можно отметить несколько дней",
                    days = listOf(ApplyDateUiModel(date, "Пн, 7 декабря", isSelected = true)),
                    canConfirm = true,
                ),
                isSubmitting = false,
                onEvent = { sheetEvents.add(it) },
            )
        }
        // Нажатие через семантику: в тестовом окне шторка ещё не на экране, и касание не доходит.
        composeRule.onNodeWithText("Пн, 7 декабря").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("Добавить в дневник").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(
            listOf(MealPlansEvent.Ui.ApplyDateToggled(date), MealPlansEvent.Ui.ApplyDatesConfirmed),
            sheetEvents,
        )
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
                        canActivate = true,
                    ),
                    days = emptyList(),
                    sections = listOf(
                        PlanSectionUiModel(
                            section = DiaryMealSectionUiModel(MealType.BREAKFAST, "Утренний слот"),
                            countLabel = null,
                            addLabel = "Добавить блюдо утром",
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
        composeRule.onNodeWithContentDescription("Показать план в дневнике").performClick()
        composeRule.onNodeWithContentDescription("Действия с планом").performClick()
        composeRule.onNodeWithContentDescription("Изменить план").performClick()
        composeRule.onNodeWithContentDescription("Удалить план СУШКА 2400").performClick()
        composeRule.onNodeWithTag("new_plan_tab").performClick()
        composeRule.onNodeWithTag("plan_add_BREAKFAST").performClick()
        assertEquals(
            listOf(
                MealPlansEvent.Ui.AddDishClicked(MealType.BREAKFAST),
                MealPlansEvent.Ui.SetActiveClicked(planId),
                MealPlansEvent.Ui.MenuClicked,
                MealPlansEvent.Ui.EditClicked,
                MealPlansEvent.Ui.DeleteClicked(planId),
                MealPlansEvent.Ui.NewPlanClicked,
                MealPlansEvent.Ui.SlotAddClicked(MealType.BREAKFAST),
            ),
            planEvents,
        )
    }
}
