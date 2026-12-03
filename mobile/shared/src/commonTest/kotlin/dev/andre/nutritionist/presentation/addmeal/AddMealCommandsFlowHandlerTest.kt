package dev.andre.nutritionist.presentation.addmeal

import app.cash.turbine.test
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class AddMealCommandsFlowHandlerTest {

    @Test
    fun `handler produces no events for simplified navigation sheet`() = runTest {
        val handler = AddMealCommandsFlowHandler()
        val commands = MutableSharedFlow<AddMealCommand>()

        handler.handle(commands).test {
            awaitComplete()
        }
    }
}
