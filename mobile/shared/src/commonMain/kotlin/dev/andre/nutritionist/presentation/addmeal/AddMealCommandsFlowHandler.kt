package dev.andre.nutritionist.presentation.addmeal

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Обработчик команд шторки добавления приёма пищи (@fitapp_4).
 */
class AddMealCommandsFlowHandler : CommandsFlowHandler<AddMealCommand, AddMealEvent> {
    override fun handle(commands: Flow<AddMealCommand>): Flow<AddMealEvent> = emptyFlow()
}
