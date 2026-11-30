package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.presentation.model.DishShare

/** Что уходит получателю: содержимое карточки и ссылка на неё, без данных пользователя. */
object DishShareFormatter {

    data class Component(val name: String, val weightGrams: Double)

    fun product(
        name: String,
        category: String,
        manufacturer: String,
        nutritionPer100g: NutritionFacts,
        pricePer100gLabel: String?,
        link: CardLink? = null,
        isLinkPrivate: Boolean = false,
    ): DishShare = DishShare(
        link = link,
        isLinkPrivate = isLinkPrivate,
        subject = name,
        text = listOfNotNull(
            name,
            manufacturer.takeIf { it.isNotBlank() },
            "На 100 г: ${summary(nutritionPer100g)}",
            pricePer100gLabel?.let { "Цена за 100 г: $it" },
        ).joinToString("\n"),
        json = JsonText.write(
            mapOf(
                "formatVersion" to FORMAT_VERSION,
                "type" to "product",
                "name" to name,
                "category" to category,
                "manufacturer" to manufacturer,
                "nutritionPer100g" to nutritionPer100g.toJson(),
            ),
        ),
    )

    fun recipe(
        title: String,
        description: String,
        steps: List<String>,
        servings: Int,
        components: List<Component>,
        nutritionPer100g: NutritionFacts,
        totalWeightGrams: Double,
        costLabel: String?,
        link: CardLink? = null,
        isLinkPrivate: Boolean = false,
    ): DishShare = DishShare(
        link = link,
        isLinkPrivate = isLinkPrivate,
        subject = title,
        text = buildList {
            add(title)
            if (description.isNotBlank()) add(description.trim())
            add("На 100 г: ${summary(nutritionPer100g)}")
            add("Выход: ${NutritionFormatter.formatGram(totalWeightGrams)}, порций: $servings")
            if (costLabel != null) add("Стоимость блюда: $costLabel")
            if (components.isNotEmpty()) {
                add("")
                add("Состав:")
                components.forEach { add("• ${it.name} — ${NutritionFormatter.formatGram(it.weightGrams)}") }
            }
            if (steps.isNotEmpty()) {
                add("")
                add("Приготовление:")
                steps.forEachIndexed { index, step -> add("${index + 1}. $step") }
            }
        }.joinToString("\n"),
        json = JsonText.write(
            mapOf(
                "formatVersion" to FORMAT_VERSION,
                "type" to "recipe",
                "title" to title,
                "description" to description,
                "servings" to servings,
                "totalWeightGrams" to totalWeightGrams,
                "nutritionPer100g" to nutritionPer100g.toJson(),
                "ingredients" to components.map { mapOf("name" to it.name, "weightGrams" to it.weightGrams) },
                "steps" to steps,
            ),
        ),
    )

    private fun summary(nutrition: NutritionFacts): String =
        "${NutritionFormatter.formatCalories(nutrition.calories)}, " +
            "Б ${NutritionFormatter.formatGram(nutrition.proteins)}, " +
            "Ж ${NutritionFormatter.formatGram(nutrition.fats)}, " +
            "У ${NutritionFormatter.formatGram(nutrition.carbs)}"

    private fun NutritionFacts.toJson() = mapOf(
        "calories" to calories,
        "proteins" to proteins,
        "fats" to fats,
        "carbs" to carbs,
    )

    private const val FORMAT_VERSION = 1
}
