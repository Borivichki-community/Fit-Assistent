package dev.andre.nutritionist.presentation.settings

import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.usecase.UserDataSnapshot

/** Текстовое JSON-представление выгрузки. Токены и пароли в выгрузку не входят. */
class UserDataJsonFormatter {

    fun format(snapshot: UserDataSnapshot): String = buildString {
        appendJson(
            mapOf(
                "formatVersion" to 1,
                "exportedAt" to snapshot.exportedAt.toString(),
                "userId" to snapshot.userId.raw,
                "profile" to snapshot.profile?.let { profile ->
                    mapOf(
                        "heightCm" to profile.heightCm,
                        "weightKg" to profile.weightKg,
                        "gender" to profile.gender.name,
                        "activityLevel" to profile.activityLevel.name,
                        "goal" to profile.goalType.name,
                        "targetCalories" to profile.nutritionGoal.targetCalories,
                        "weeklyBudgetRub" to profile.weeklyBudget,
                        "regionId" to profile.regionId?.raw,
                    )
                },
                "diary" to snapshot.diary.map { record ->
                    mapOf(
                        "id" to record.id.raw,
                        "recordedAt" to record.recordedAt.toString(),
                        "meal" to record.mealType.name,
                        "name" to record.nameSnapshot,
                        "weightGrams" to record.weightGrams,
                        "nutrition" to record.nutrition.toMap(),
                        "costKopecks" to record.cost?.amountMinor,
                        "syncStatus" to record.syncStatus.name,
                    )
                },
                "myRecipes" to snapshot.myRecipes.map { it.toMap() },
                "favoriteRecipes" to snapshot.favoriteRecipes.map { it.toMap() },
                "favoriteProducts" to snapshot.favoriteProducts.map { it.toMap() },
                "mealPlansIncluded" to snapshot.mealPlansIncluded,
                "mealPlans" to snapshot.mealPlans.map { it.toMap() },
            ),
            indent = 0,
        )
        append('\n')
    }

    private fun NutritionFacts.toMap() = mapOf(
        "calories" to calories,
        "proteins" to proteins,
        "fats" to fats,
        "carbs" to carbs,
    )

    private fun Recipe.toMap() = mapOf(
        "id" to id.raw,
        "title" to title,
        "description" to description,
        "instructions" to instructions,
        "visibility" to visibility.name,
        "servings" to servingsCount,
        "totalWeightGrams" to totalWeightGrams,
        "nutritionPer100g" to nutrition.toMap(),
        "ingredients" to ingredients.map { mapOf("name" to it.name, "weightGrams" to it.weightGrams) },
    )

    private fun Product.toMap() = mapOf(
        "id" to id.raw,
        "name" to name,
        "category" to category,
        "nutritionPer100g" to nutritionPer100g.toMap(),
    )

    private fun MealPlanTemplate.toMap() = mapOf(
        "id" to id.raw,
        "title" to title,
        "description" to description,
        "durationDays" to durationDays,
        "visibility" to visibility.name,
        "items" to days.flatMap { day ->
            day.items.map {
                mapOf(
                    "day" to it.dayNumber,
                    "meal" to it.mealSlot.name,
                    "name" to it.nameSnapshot,
                    "weightGrams" to it.weightGrams,
                    "nutrition" to it.nutrition.toMap(),
                )
            }
        },
    )

    private fun StringBuilder.appendJson(value: Any?, indent: Int) {
        when (value) {
            null -> append("null")
            is String -> appendQuoted(value)
            is Boolean -> append(value)
            is Double -> if (value.isFinite()) append(value) else append("null")
            is Number -> append(value)
            is Map<*, *> -> appendBlock('{', '}', value.entries.toList(), indent) { entry, inner ->
                appendQuoted(entry.key.toString())
                append(": ")
                appendJson(entry.value, inner)
            }
            is List<*> -> appendBlock('[', ']', value, indent) { item, inner -> appendJson(item, inner) }
            else -> appendQuoted(value.toString())
        }
    }

    private fun <T> StringBuilder.appendBlock(
        open: Char,
        close: Char,
        items: List<T>,
        indent: Int,
        appendItem: StringBuilder.(T, Int) -> Unit,
    ) {
        append(open)
        if (items.isNotEmpty()) {
            val inner = indent + 1
            items.forEachIndexed { index, item ->
                if (index > 0) append(',')
                append('\n').append("  ".repeat(inner))
                appendItem(item, inner)
            }
            append('\n').append("  ".repeat(indent))
        }
        append(close)
    }

    private fun StringBuilder.appendQuoted(value: String) {
        append('"')
        value.forEach { char ->
            when {
                char == '"' -> append("\\\"")
                char == '\\' -> append("\\\\")
                char == '\n' -> append("\\n")
                char == '\r' -> append("\\r")
                char == '\t' -> append("\\t")
                char < ' ' -> append("\\u").append(char.code.toString(16).padStart(4, '0'))
                else -> append(char)
            }
        }
        append('"')
    }
}
