package dev.andre.nutritionist.android.menu

import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.ExtraTags
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.MenuDraft
import dev.andre.nutritionist.domain.model.MenuDraftDay
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeIngredient
import dev.andre.nutritionist.domain.model.RecipeIngredientId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.MenuDraftStore
import kotlinx.coroutines.withContext
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Черновик меню каждого пользователя лежит отдельным файлом приложения. */
class FileMenuDraftStore(
    private val directory: File,
    private val dispatchers: CoroutineDispatchers,
) : MenuDraftStore {

    override suspend fun load(userId: UserId): MenuDraft? = withContext(dispatchers.io) {
        val file = fileOf(userId)
        if (!file.isFile) return@withContext null
        try {
            read(JSONObject(file.readText()))
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            file.delete()
            null
        } catch (_: IllegalArgumentException) {
            // Незнакомое значение или дата: такой черновик лучше убрать, чем показать наполовину.
            file.delete()
            null
        }
    }

    override suspend fun save(userId: UserId, draft: MenuDraft) {
        withContext(dispatchers.io) {
            try {
                directory.mkdirs()
                val temporary = File(directory, fileOf(userId).name + ".tmp")
                temporary.writeText(write(draft).toString())
                if (!temporary.renameTo(fileOf(userId))) {
                    fileOf(userId).writeText(temporary.readText())
                    temporary.delete()
                }
            } catch (_: IOException) {
                // Без черновика меню останется на экране, пока окно открыто.
            }
        }
    }

    override suspend fun clear(userId: UserId) {
        withContext(dispatchers.io) { fileOf(userId).delete() }
    }

    private fun fileOf(userId: UserId): File =
        File(directory, userId.raw.encodeToByteArray().joinToString("") { "%02x".format(it) } + ".json")

    private fun write(draft: MenuDraft): JSONObject = JSONObject()
        .put("days", array(draft.days) { day ->
            JSONObject().put("date", day.date.toString()).put("meals", array(day.meals, ::write))
        })
        .put("ownDishIds", JSONArray(draft.ownDishIds.map { it.raw }))
        .put("templateDays", JSONArray(draft.templateDays))
        .put("targetCalories", draft.targetCalories)
        .put("budgetRub", draft.budgetRub)
        .put("query", draft.query)
        .put("dietaryPreference", draft.dietaryPreference)

    private fun read(json: JSONObject): MenuDraft = MenuDraft(
        days = json.getJSONArray("days").objects().map { day ->
            MenuDraftDay(
                date = LocalDate.parse(day.getString("date")),
                meals = day.getJSONArray("meals").objects().map(::readRecipe),
            )
        },
        ownDishIds = json.getJSONArray("ownDishIds").strings().map(::RecipeId).toSet(),
        templateDays = json.getJSONArray("templateDays").let { list -> List(list.length()) { list.getInt(it) } },
        targetCalories = json.getInt("targetCalories"),
        budgetRub = json.getInt("budgetRub"),
        query = json.getString("query"),
        dietaryPreference = json.getString("dietaryPreference"),
    )

    // JSONObject.put с null убирает ключ, поэтому необязательные поля читаются через text().
    private fun write(recipe: Recipe): JSONObject = JSONObject()
        .put("id", recipe.id.raw)
        .put("title", recipe.title)
        .put("authorType", recipe.authorType.name)
        .put("authorId", recipe.authorId?.raw)
        .put("originRecipeId", recipe.originRecipeId?.raw)
        .put("description", recipe.description)
        .put("instructions", recipe.instructions)
        .put("visibility", recipe.visibility.name)
        .put("servings", recipe.servingsCount)
        .put("weight", recipe.totalWeightGrams)
        .put("nutrition", write(recipe.nutrition))
        .put("mealType", recipe.mealType.name)
        .put("ingredients", array(recipe.ingredients, ::write))
        .put("cost", recipe.estimatedCost.amountMinor)
        .put("cookingTime", recipe.cookingTimeMinutes)
        .put("version", recipe.version)
        .put("createdAt", recipe.createdAt?.toString())
        .put("updatedAt", recipe.updatedAt?.toString())
        .put("overrideNutrition", recipe.overrideNutrition)
        .put("tags", JSONArray(DietTag.codes(recipe.tags, recipe.extraTags)))
        .put("imageId", recipe.imageId?.raw)

    private fun readRecipe(json: JSONObject): Recipe = Recipe(
        id = RecipeId(json.getString("id")),
        title = json.getString("title"),
        authorType = RecipeAuthorType.valueOf(json.getString("authorType")),
        authorId = json.text("authorId")?.let(::UserId),
        originRecipeId = json.text("originRecipeId")?.let(::RecipeId),
        description = json.text("description"),
        instructions = json.text("instructions"),
        visibility = ContentVisibility.valueOf(json.getString("visibility")),
        servingsCount = json.getInt("servings"),
        totalWeightGrams = json.getDouble("weight"),
        nutrition = readNutrition(json.getJSONObject("nutrition")),
        mealType = MealType.valueOf(json.getString("mealType")),
        ingredients = json.getJSONArray("ingredients").objects().map(::readIngredient),
        estimatedCost = Money.fromMinor(json.getLong("cost")),
        cookingTimeMinutes = json.getInt("cookingTime"),
        version = json.getLong("version"),
        createdAt = json.text("createdAt")?.let(Instant::parse),
        updatedAt = json.text("updatedAt")?.let(Instant::parse),
        overrideNutrition = json.getBoolean("overrideNutrition"),
        tags = DietTag.fromCodes(json.getJSONArray("tags").strings()),
        extraTags = ExtraTags.fromCodes(json.getJSONArray("tags").strings()),
        imageId = json.text("imageId")?.let(::ImageId),
    )

    private fun write(ingredient: RecipeIngredient): JSONObject = JSONObject()
        .put("id", ingredient.id.raw)
        .put("productId", ingredient.productId?.raw)
        .put("name", ingredient.name)
        .put("weight", ingredient.weightGrams)
        .put("nutrition", write(ingredient.nutritionPer100g))
        .put("cost", ingredient.cost?.amountMinor)

    private fun readIngredient(json: JSONObject): RecipeIngredient = RecipeIngredient(
        id = RecipeIngredientId(json.getString("id")),
        productId = json.text("productId")?.let(::ProductId),
        name = json.getString("name"),
        weightGrams = json.getDouble("weight"),
        nutritionPer100g = readNutrition(json.getJSONObject("nutrition")),
        cost = if (json.has("cost")) Money.fromMinor(json.getLong("cost")) else null,
    )

    private fun write(nutrition: NutritionFacts): JSONObject = JSONObject()
        .put("calories", nutrition.calories)
        .put("proteins", nutrition.proteins)
        .put("fats", nutrition.fats)
        .put("carbs", nutrition.carbs)

    private fun readNutrition(json: JSONObject): NutritionFacts = NutritionFacts(
        calories = json.getDouble("calories"),
        proteins = json.getDouble("proteins"),
        fats = json.getDouble("fats"),
        carbs = json.getDouble("carbs"),
    )

    private fun <T> array(items: List<T>, write: (T) -> JSONObject): JSONArray = JSONArray(items.map(write))

    private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

    private fun JSONArray.strings(): List<String> = List(length()) { getString(it) }

    private fun JSONObject.text(key: String): String? = if (has(key) && !isNull(key)) getString(key) else null
}
