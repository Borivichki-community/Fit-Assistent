package dev.andre.nutritionist.domain.model

/** Личная копия чужого рецепта: свой идентификатор и ссылка на оригинал, не опубликована. */
fun Recipe.asOwnCopy(id: RecipeId, owner: UserId?, source: RecipeId = this.id): Recipe = copy(
    id = id,
    originRecipeId = source,
    authorId = owner,
    authorType = RecipeAuthorType.USER,
    visibility = ContentVisibility.PRIVATE,
    version = 0L,
    likesCount = 0,
    copiesCount = 0,
)

/**
 * Совпадает ли то, что заполняет автор. Приём пищи, стоимость по ценам региона, фото, статус и отметки
 * читателей сюда не входят.
 */
fun Recipe.hasSameContentAs(other: Recipe): Boolean =
    title == other.title &&
        description.orEmpty() == other.description.orEmpty() &&
        instructions.orEmpty() == other.instructions.orEmpty() &&
        servingsCount == other.servingsCount &&
        cookingTimeMinutes == other.cookingTimeMinutes &&
        tags == other.tags &&
        extraTags == other.extraTags &&
        ingredientContent() == other.ingredientContent() &&
        // При составе из ингредиентов пищевая ценность следует из него.
        (ingredients.isNotEmpty() || nutrition == other.nutrition)

private fun Recipe.ingredientContent() =
    ingredients.map { listOf(it.productId, it.name, it.weightGrams, it.nutritionPer100g) }
