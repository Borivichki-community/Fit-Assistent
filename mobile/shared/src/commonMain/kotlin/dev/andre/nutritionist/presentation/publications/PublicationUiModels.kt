package dev.andre.nutritionist.presentation.publications

import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter

/** Ссылка на публикацию: рецепт или продукт. */
sealed interface PublicationRef {
    val key: String

    data class Recipe(val id: RecipeId) : PublicationRef {
        override val key: String = "recipe:${id.raw}"
    }

    data class Product(val id: ProductId) : PublicationRef {
        override val key: String = "product:${id.raw}"
    }
}

data class PublicationItemUiModel(
    val ref: PublicationRef,
    val title: String,
    val metaLabel: String,
    val isBusy: Boolean,
    val photo: PhotoRef? = null,
)

object PublicationItemMapper {
    fun map(recipe: Recipe, busyKey: String?): PublicationItemUiModel {
        val ref = PublicationRef.Recipe(recipe.id)
        return PublicationItemUiModel(
            ref = ref,
            title = recipe.title,
            metaLabel = "Рецепт · ${NutritionFormatter.formatCalories(recipe.nutrition.calories)} на 100 г",
            isBusy = ref.key == busyKey,
            photo = recipe.imageId?.let { PhotoRef(PhotoKind.RECIPE, it) },
        )
    }

    fun map(product: Product, busyKey: String?): PublicationItemUiModel {
        val ref = PublicationRef.Product(product.id)
        return PublicationItemUiModel(
            ref = ref,
            title = product.name,
            metaLabel = "Продукт · ${NutritionFormatter.formatCalories(product.nutritionPer100g.calories)} на 100 г",
            isBusy = ref.key == busyKey,
            photo = product.imageId?.let { PhotoRef(PhotoKind.PRODUCT, it) },
        )
    }
}
