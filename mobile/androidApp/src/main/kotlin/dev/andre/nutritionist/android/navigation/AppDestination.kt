package dev.andre.nutritionist.android.navigation

import android.net.Uri
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.catalog.CatalogTab

sealed class AppDestination(val route: String) {
    data object Auth : AppDestination("auth")
    data object SignUp : AppDestination("sign_up")
    data object PostAuth : AppDestination("post_auth")
    data object RoleSelection : AppDestination("role_selection")
    data object Registration : AppDestination("registration")
    data class AiRecipe(
        val mealType: MealType,
        val dateEpochMs: Long,
        val targetCalories: Int,
        val isPlan: Boolean = false,
        val planId: MealPlanTemplateId? = null,
        val dayNumber: Int = 1,
        /** Больше нуля — меню составляется на дни этого плана. */
        val planDurationDays: Int = 0,
    ) : AppDestination(
        "ai-recipe/${if (isPlan) PLAN_SLOT else mealType.name}/$dateEpochMs/$targetCalories" +
            planQuery(planId, dayNumber, first = true) +
            (if (planId != null && planDurationDays > 0) "&days=$planDurationDays" else ""),
    ) {
        companion object {
            const val pattern = "ai-recipe/{slot}/{date}/{calories}?plan={plan}&day={day}&days={days}"
            const val PLAN_SLOT = "plan"
        }
    }
    data object Dashboard : AppDestination("dashboard")
    data object Diary : AppDestination("diary")
    data object Recipes : AppDestination("recipes")
    data object Statistics : AppDestination("statistics")
    data object Profile : AppDestination("profile")
    data object Settings : AppDestination("settings")
    data object Account : AppDestination("account")
    data object Subscriptions : AppDestination("subscriptions")
    data object Blocked : AppDestination("blocked")
    data object Notifications : AppDestination("notifications")
    data object MyPublications : AppDestination("my_publications")
    data class Author(val authorId: UserId) : AppDestination("author/${Uri.encode(authorId.raw)}") {
        companion object {
            const val pattern = "author/{authorId}"
        }
    }
    /** Карточка упражнения; без id — новая. [quickAdd] — открыта из каталога дня: галочка записывает её в этот день. */
    data class ExerciseDetail(val exerciseId: String? = null, val recordId: String? = null, val quickAdd: Boolean = false) :
        AppDestination(
            "exercise?id=${exerciseId?.let(Uri::encode).orEmpty()}&record=${recordId?.let(Uri::encode).orEmpty()}&add=$quickAdd",
        ) {
        companion object {
            const val pattern = "exercise?id={id}&record={record}&add={add}"
        }
    }

    /** Выбор упражнения в день плана: выбранное встаёт в раздел «Тренировка». */
    data class ExercisePickForPlan(val planId: String, val dayNumber: Int) :
        AppDestination("exercise_pick/${Uri.encode(planId)}/$dayNumber") {
        companion object {
            const val pattern = "exercise_pick/{plan}/{day}"
        }
    }

    /** Каталог упражнений отдельно: из дневника и экрана «Сегодня». */
    data object ExerciseCatalog : AppDestination("exercise_catalog")

    /** Аналитика клиента за всё время работы с тренером. */
    data class ClientAnalytics(val studentId: String) : AppDestination("client_analytics/${Uri.encode(studentId)}") {
        companion object {
            const val pattern = "client_analytics/{studentId}"
        }
    }

    /** Анкета тренера для каталога тренеров: отдельная страница из профиля. */
    data object CoachSurvey : AppDestination("coach_survey")

    /** Активность сегодня: кольцо нагрузки, шаги и тренировка дня. */
    data class TodayActivity(val dayEpochMs: Long? = null) : AppDestination("today_activity?day=${dayEpochMs ?: -1L}") {
        companion object {
            const val pattern = "today_activity?day={day}"
        }
    }

    data object CoachStudents : AppDestination("coach_students")
    data object StudentCoaching : AppDestination("student_coaching")

    /** Список всех тренеров. */
    data object CoachDirectory : AppDestination("coach_directory")

    /** Пространство клиента сразу на вкладке рационов тренера. */
    data object StudentPlans : AppDestination("student_coaching/plans")

    /** Входящие уведомления тренера и клиента (колокольчик). */
    data object Inbox : AppDestination("inbox")

    data class Catalog(
        val mode: String = MODE_BROWSE,
        val tab: CatalogTab = CatalogTab.ALL_DISHES,
        val mealType: MealType? = null,
        val dateEpochMs: Long = 0L,
        val planId: MealPlanTemplateId? = null,
        val dayNumber: Int = 1,
    ) : AppDestination(
        "catalog?mode=${Uri.encode(mode)}&tab=${tab.name}&mealType=${mealType?.name.orEmpty()}&date=$dateEpochMs" +
            planQuery(planId, dayNumber),
    ) {
        companion object {
            const val MODE_BROWSE = "browse"
            const val MODE_PICK_DIARY = "pick_diary"
            const val MODE_PICK_PLAN = "pick_plan"
            const val MODE_PICK_INGREDIENT = "pick_ingredient"
            const val pattern = "catalog?mode={mode}&tab={tab}&mealType={mealType}&date={date}&plan={plan}&day={day}"
        }
    }

    data class ProductDetail(
        val productId: String? = null,
        val isEditable: Boolean = false,
        val mealRecordId: String? = null,
        val weightGrams: Double = 100.0,
        val mealType: MealType? = null,
        val dateEpochMs: Long = 0L,
        val planId: MealPlanTemplateId? = null,
        val dayNumber: Int = 1,
    ) : AppDestination(
        "product_detail?id=${Uri.encode(productId.orEmpty())}&editable=$isEditable&mealId=${Uri.encode(mealRecordId.orEmpty())}&weight=$weightGrams&mealType=${mealType?.name.orEmpty()}&date=$dateEpochMs" +
            planQuery(planId, dayNumber),
    ) {
        companion object {
            const val pattern =
                "product_detail?id={id}&editable={editable}&mealId={mealId}&weight={weight}&mealType={mealType}&date={date}" +
                    "&plan={plan}&day={day}"
        }
    }

    data class RecipeDetail(
        val recipeId: String? = null,
        val isEditable: Boolean = false,
        val mealRecordId: String? = null,
        val weightGrams: Double? = null,
        val mealType: MealType? = null,
        val dateEpochMs: Long = 0L,
        val planId: MealPlanTemplateId? = null,
        val dayNumber: Int = 1,
    ) : AppDestination(
        "recipe_detail?id=${Uri.encode(recipeId.orEmpty())}&editable=$isEditable&mealId=${Uri.encode(mealRecordId.orEmpty())}&weight=${weightGrams?.toString().orEmpty()}&mealType=${mealType?.name.orEmpty()}&date=$dateEpochMs" +
            planQuery(planId, dayNumber),
    ) {
        companion object {
            const val pattern =
                "recipe_detail?id={id}&editable={editable}&mealId={mealId}&weight={weight}&mealType={mealType}&date={date}" +
                    "&plan={plan}&day={day}"
        }
    }

    data class CoachStudentMenu(val studentId: UserId) :
        AppDestination("coach_student_menu/${Uri.encode(studentId.raw)}") {
        companion object {
            const val pattern = "coach_student_menu/{studentId}"
        }
    }

    data class MealPlans(val planId: MealPlanTemplateId? = null) :
        AppDestination(
            if (planId != null) {
                "meal_plans?planId=${Uri.encode(planId.raw)}"
            } else {
                "meal_plans"
            },
        ) {
        companion object {
            const val pattern = "meal_plans?planId={planId}"
        }
    }
}

/** Хвост маршрута с планом, в который выбирают блюдо; пустые значения означают «в дневник». */
private fun planQuery(planId: MealPlanTemplateId?, dayNumber: Int, first: Boolean = false): String =
    "${if (first) "?" else "&"}plan=${Uri.encode(planId?.raw.orEmpty())}&day=$dayNumber"
