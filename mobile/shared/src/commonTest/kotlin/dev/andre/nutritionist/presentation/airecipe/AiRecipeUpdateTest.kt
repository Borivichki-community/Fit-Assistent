package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.*
import kotlin.test.*

class AiRecipeUpdateTest {
    private val update = AiRecipeUpdate()
    private val initial = AiRecipeState(AiRecipePrompt(MealType.DINNER, 400), 1000L)
    @Test
    fun manualNutritionOverridesOnlyEnteredTargets() {
        val input = AiRecipeEvent.Ui.NutritionChanged(AiNutritionField.PROTEINS, "32,5")
        val edited = requireNotNull(update.update(initial, input).state)
        val command = assertIs<AiRecipeCommand.Generate>(update.update(edited, AiRecipeEvent.Ui.GenerateClicked).commands.single())
        assertEquals(400.0, command.prompt.nutritionTarget.calories)
        assertEquals(32.5, command.prompt.nutritionTarget.proteins)
    }

    @Test
    fun fittingTheRemainderTakesAQuarterUntilCaloriesAreChosenByHand() {
        val prompt = AiRecipePrompt(MealType.DINNER, 700, remainingNutrition = NutritionFacts(1_600.0, 80.0, 40.0, 200.0))
        assertEquals(NutritionFacts(400.0, 20.0, 10.0, 50.0), prompt.nutritionTarget)

        val chosen = requireNotNull(update.update(initial.copy(prompt = prompt), AiRecipeEvent.Ui.CaloriesChanged(550)).state)

        assertEquals(550.0, chosen.prompt.nutritionTarget.calories)
    }

    @Test
    fun regenerationKeepsTheWholeHistoryOfShownDishes() {
        fun dish(title: String) = Recipe(RecipeId(title), title, nutrition = NutritionFacts.ZERO)
        val first = requireNotNull(update.update(initial, AiRecipeEvent.Ui.GenerateClicked).state)
        val shownFirst = requireNotNull(update.update(first, AiRecipeEvent.Internal.RecipeGenerated(dish("Каша"))).state)
        val second = requireNotNull(update.update(shownFirst, AiRecipeEvent.Ui.RegenerateClicked).state)
        val shownSecond = requireNotNull(update.update(second, AiRecipeEvent.Internal.RecipeGenerated(dish("Омлет"))).state)

        val command = assertIs<AiRecipeCommand.Generate>(
            update.update(shownSecond, AiRecipeEvent.Ui.RegenerateClicked).commands.single(),
        )

        assertEquals(listOf("Каша", "Омлет"), command.excludedTitles)
    }

    @Test
    fun exhaustedLimitIsNotReportedAsSmallBudget() {
        val generating = requireNotNull(update.update(initial, AiRecipeEvent.Ui.GenerateClicked).state)

        val failed = update.update(
            generating,
            AiRecipeEvent.Internal.GenerationFailed(dev.andre.nutritionist.domain.error.DomainError.LimitReached("quota")),
        )

        assertEquals(
            AiRecipeState.Content.Error("Лимит генераций на сегодня исчерпан. Попробуйте завтра."),
            failed.state?.content,
        )
    }

    @Test
    fun generationSaveAndRetry() {
        val generating = requireNotNull(update.update(initial, AiRecipeEvent.Ui.GenerateClicked).state)
        assertIs<AiRecipeState.Content.Generating>(generating.content)
        val recipe = Recipe(RecipeId("recipe"), "Каша", totalWeightGrams = 200.0, nutrition = NutritionFacts(200.0, 10.0, 4.0, 31.0), estimatedCost = Money.fromMinor(15000))
        val success = requireNotNull(update.update(generating, AiRecipeEvent.Internal.RecipeGenerated(recipe)).state)
        val retry = update.update(success, AiRecipeEvent.Ui.RegenerateClicked)
        val days = initial.generationDays(kotlinx.datetime.TimeZone.currentSystemDefault())
        assertEquals(listOf(AiRecipeCommand.Generate(initial.prompt, listOf(recipe.title), days)),retry.commands)
        val save = update.update(success,AiRecipeEvent.Ui.AddRecipeToDiaryClicked)
        assertEquals(listOf(AiRecipeCommand.AddRecipeToDiary(recipe,MealType.DINNER,1000L)),save.commands)
        assertTrue(update.update(requireNotNull(save.state),AiRecipeEvent.Ui.AddRecipeToDiaryClicked).commands.isEmpty())
        val failure = update.update(generating,AiRecipeEvent.Internal.GenerationFailed(IllegalStateException("Нет сети")))
        assertEquals(AiRecipeState.Content.Error("Не удалось сгенерировать блюдо. Попробуйте ещё раз."),failure.state?.content)
        assertEquals(initial,update.update(generating,AiRecipeEvent.Ui.CancelClicked).state)
    }
}
