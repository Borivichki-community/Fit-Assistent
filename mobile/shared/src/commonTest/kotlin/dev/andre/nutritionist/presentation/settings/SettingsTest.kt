package dev.andre.nutritionist.presentation.settings

import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.settings.AppLanguage
import dev.andre.nutritionist.domain.settings.AppSettings
import dev.andre.nutritionist.domain.usecase.UserDataSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class SettingsTest {

    private val update = SettingsUpdate()
    private val me = UserId("me")
    private val open = VisibilityState.Loaded(PublicProfile(me, "Андрей", isOpen = true, followersCount = 1))
    private val ready = SettingsState(userId = me, visibility = open, content = SettingsState.Content.Ready)

    @Test
    fun visibilityChangeIsSentOnceAndReportsTheResult() {
        val changing = update.update(ready, SettingsEvent.Ui.ProfileOpenChanged(false))
        assertEquals(SettingsCommand.SetProfileOpen(false), changing.commands.single())

        val busy = requireNotNull(changing.state)
        assertTrue(update.update(busy, SettingsEvent.Ui.ProfileOpenChanged(false)).commands.isEmpty())

        val saved = update.update(
            busy,
            SettingsEvent.Internal.VisibilityLoaded(PublicProfile(me, "Андрей", isOpen = false)),
        )
        assertEquals(
            listOf<SettingsNews>(SettingsNews.ShowMessage("Профиль закрыт для подписок и копирования")),
            saved.news,
        )
    }

    @Test
    fun failedChangeKeepsThePreviousVisibility() {
        val failed = update.update(ready.copy(isBusy = true), SettingsEvent.Internal.VisibilityFailed(wasChange = true))

        assertEquals(open, failed.state?.visibility)
        assertEquals(false, failed.state?.isBusy)
    }

    @Test
    fun languageIsAppliedOnlyWhenItChanges() {
        val changed = update.update(
            ready,
            SettingsEvent.Internal.SettingsChanged(AppSettings(language = AppLanguage.ENGLISH)),
        )

        assertEquals(listOf<SettingsNews>(SettingsNews.ApplyLanguage(AppLanguage.ENGLISH)), changed.news)
        assertTrue(
            update.update(ready, SettingsEvent.Ui.LanguageSelected(AppLanguage.SYSTEM)).commands.isEmpty(),
        )
    }

    @Test
    fun exportEscapesTextAndKeepsTheDiary() {
        val record = MealRecord(
            id = MealRecordId("r1"),
            mealType = MealType.LUNCH,
            recordedAt = Instant.fromEpochMilliseconds(0),
            sourceType = EntrySourceType.CUSTOM,
            nameSnapshot = "Суп \"дня\"\nс гренками",
            weightGrams = 300.0,
            nutrition = NutritionFacts(120.0, 4.0, 3.0, 18.0),
        )

        val json = UserDataJsonFormatter().format(
            UserDataSnapshot(
                userId = me,
                exportedAt = Instant.fromEpochMilliseconds(0),
                profile = null,
                diary = listOf(record),
                myRecipes = emptyList(),
                favoriteRecipes = emptyList(),
                favoriteProducts = emptyList(),
                mealPlans = emptyList(),
                mealPlansIncluded = false,
            ),
        )

        assertTrue("\"name\": \"Суп \\\"дня\\\"\\nс гренками\"" in json)
        assertTrue("\"profile\": null" in json)
        assertTrue("\"myRecipes\": []" in json)
        assertTrue("\"mealPlansIncluded\": false" in json)
    }
}
