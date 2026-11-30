package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.fake.FakeCatalogRepository
import dev.andre.nutritionist.fake.FakeDiaryRepository
import dev.andre.nutritionist.fake.TestCoroutineDispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class DiaryOfflineLikeTest {

    @Test
    fun `like in the diary is saved without waiting for a silent server`() = runTest {
        val diary = FakeDiaryRepository()
        val record = MealRecord(
            id = MealRecordId("record"),
            mealType = MealType.BREAKFAST,
            recordedAt = Instant.parse("2026-11-30T08:00:00Z"),
            sourceType = EntrySourceType.PRODUCT,
            sourceId = "yogurt",
            nameSnapshot = "Йогурт",
            weightGrams = 100.0,
            nutrition = NutritionFacts(65.0, 3.8, 1.0, 10.6),
        )
        diary.addEntry(record)
        val catalog = FakeCatalogRepository().apply { getProductDelayMs = 60_000 }
        val handler = DiaryCommandsFlowHandler(
            diaryRepository = diary,
            dispatchers = TestCoroutineDispatchers(StandardTestDispatcher(testScheduler)),
            catalogRepository = catalog,
            timeZone = TimeZone.UTC,
        )

        val event = handler
            .handle(flowOf<DiaryCommand>(DiaryCommand.ToggleFavorite(record.id)))
            .first { it is DiaryEvent.Internal.FavoriteToggled }

        assertTrue(assertIs<DiaryEvent.Internal.FavoriteToggled>(event).isFavorite)
        assertTrue(testScheduler.currentTime < 2_000, "waited ${testScheduler.currentTime} ms")
        assertNotNull(catalog.getFavoriteProductById(ProductId("yogurt")))
    }
}
