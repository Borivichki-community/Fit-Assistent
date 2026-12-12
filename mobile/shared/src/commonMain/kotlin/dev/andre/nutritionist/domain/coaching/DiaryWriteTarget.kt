package dev.andre.nutritionist.domain.coaching

import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.EatenFood
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Чей дневник пополняют экраны дневника прямо сейчас. Тренер открывает у клиента то же меню «+», что в своём
 * дневнике (каталог, ИИ, свой рецепт или продукт, сохранённое), и записи уходят в дневник клиента.
 */
class DiaryWriteTarget {
    /** Клиент, его нормы и съеденное за выбранный день: по ним ИИ подбирает блюдо на остаток. */
    data class Client(
        val clientId: UserId,
        val goal: NutritionFacts? = null,
        val dailyBudget: Money? = null,
        val eaten: List<EatenFood> = emptyList(),
        /** Запись клиента, которую тренер правит экраном блюда или продукта; null — тренер добавляет новую. */
        val editing: MealRecord? = null,
        /** Тренировка клиента, которую тренер правит экраном упражнения. */
        val editingWorkout: dev.andre.nutritionist.domain.model.ExerciseRecord? = null,
        /** День клиента, в который тренер добавляет тренировку. */
        val day: kotlinx.datetime.LocalDate? = null,
    )

    private val state = MutableStateFlow<Client?>(null)

    val current: StateFlow<Client?> = state.asStateFlow()

    fun writeForClient(client: Client) {
        state.value = client
    }

    /** Снова свой дневник. */
    fun writeOwn() {
        state.value = null
    }
}
