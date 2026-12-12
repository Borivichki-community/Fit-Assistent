package dev.andre.nutritionist.presentation.exercises

import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.UserId
import kotlin.test.Test
import kotlin.test.assertEquals

/** «Мои» у упражнений значит то же, что у блюд: свои и скопированные, избранное и записанное в дневник. */
class ExerciseCatalogMineTabTest {

    private val me = UserId("me")
    private val update = ExerciseCatalogUpdate()
    private val mapper = ExerciseCatalogUiStateMapper(UserIdProvider { me })

    private fun card(id: String, author: UserId? = null, favorite: Boolean = false) = ExerciseCard(
        id = ExerciseCardId(id),
        title = "Упражнение $id",
        authorId = author,
        authorType = if (author == null) RecipeAuthorType.SYSTEM else RecipeAuthorType.USER,
        visibility = ContentVisibility.PUBLIC,
        isFavorite = favorite,
    )

    @Test
    fun mineTabShowsOwnFavoriteAndLoggedExercises() {
        val cards = listOf(
            card("own", author = me),
            card("liked", author = UserId("coach"), favorite = true),
            card("logged"),
            card("untouched"),
        )
        val loaded = ExerciseCatalogState(tab = ExerciseTab.MINE, deviceCards = cards, content = ExerciseCatalogState.Content.Success(emptyList()))

        val withDiary = requireNotNull(
            update.update(loaded, ExerciseCatalogEvent.Internal.UsedCardsChanged(setOf(ExerciseCardId("logged")))).state,
        )

        val items = (mapper.map(withDiary).content as ExerciseCatalogUiState.Content.Items).items
        assertEquals(setOf("own", "liked", "logged"), items.map { it.id.raw }.toSet())
    }
}
