package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.UserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class ClientEntryEditorTest {

    private val update = ClientEntryUpdate { TimeZone.UTC }
    private val target = ClientEntryTarget(UserId("client"), LocalDate(2026, 12, 4), MealType.LUNCH, record = null)

    private fun ClientEntryState.on(event: ClientEntryEvent) = update.update(this, event).state ?: this

    private fun ClientEntryState.type(field: EntryField, text: String) = on(ClientEntryEvent.Ui.FieldChanged(field, text))

    private fun form(state: ClientEntryState) = requireNotNull(state.form)

    @Test
    fun `a picked dish follows the weight and a manual correction becomes the new base`() {
        val option = FoodOption(EntrySourceType.RECIPE, "r", "Суп", NutritionFacts(50.0, 2.0, 1.0, 8.0), 300.0, 0.5)
        var state = ClientEntryState()
            .on(ClientEntryEvent.Ui.Open(target))
            .on(ClientEntryEvent.Ui.QueryChanged("суп"))
            .on(ClientEntryEvent.Ui.SearchClicked)
            .on(ClientEntryEvent.Internal.Found("суп", listOf(option)))
            .on(ClientEntryEvent.Ui.OptionPicked(0))
        assertEquals("150", form(state).text(EntryField.CALORIES))

        state = state.type(EntryField.WEIGHT, "200")
        assertEquals("100", form(state).text(EntryField.CALORIES))
        assertEquals(100L, form(state).cost?.amountMinor)

        state = state.type(EntryField.CALORIES, "120").type(EntryField.WEIGHT, "100")
        assertEquals("60", form(state).text(EntryField.CALORIES))
    }

    @Test
    fun `favorites are listed without a query and can be picked like found dishes`() {
        val option = FoodOption(EntrySourceType.PRODUCT, "p", "Творог", NutritionFacts(120.0, 18.0, 5.0, 3.0), 100.0, null)
        val opened = ClientEntryState().on(ClientEntryEvent.Ui.Open(target))

        val asked = update.update(opened, ClientEntryEvent.Ui.FavoritesClicked)

        assertEquals(listOf<ClientEntryCommand>(ClientEntryCommand.LoadFavorites), asked.commands)
        val shown = requireNotNull(asked.state).on(ClientEntryEvent.Internal.Found("", listOf(option)))
        val picked = shown.on(ClientEntryEvent.Ui.OptionPicked(0))
        assertEquals("Творог", form(picked).text(EntryField.NAME))
        assertEquals("120", form(picked).text(EntryField.CALORIES))
    }

    @Test
    fun `AI suggestion needs the client day context and shows the dish like a found one`() {
        val withoutContext = ClientEntryState().on(ClientEntryEvent.Ui.Open(target))
        val refused = update.update(withoutContext, ClientEntryEvent.Ui.GenerateClicked)
        assertEquals(emptyList<ClientEntryCommand>(), refused.commands)
        assertEquals(true, form(requireNotNull(refused.state)).error?.contains("Нормы клиента"))

        val context = ClientDayContext(
            goal = NutritionFacts(2000.0, 120.0, 70.0, 220.0),
            goalType = dev.andre.nutritionist.domain.model.GoalType.MAINTAIN,
            dailyBudget = null,
            eaten = emptyList(),
        )
        val ready = ClientEntryState().on(ClientEntryEvent.Ui.Open(target.copy(context = context)))
        val asked = update.update(ready, ClientEntryEvent.Ui.GenerateClicked)
        assertEquals(
            listOf<ClientEntryCommand>(ClientEntryCommand.Generate(context, MealType.LUNCH, emptyList())),
            asked.commands,
        )

        val dish = FoodOption(EntrySourceType.CUSTOM, null, "Гречка с курицей", NutritionFacts(150.0, 12.0, 4.0, 18.0), 350.0, null)
        val shown = requireNotNull(asked.state).on(ClientEntryEvent.Internal.Found("", listOf(dish)))
        assertEquals("Гречка с курицей", form(shown.on(ClientEntryEvent.Ui.OptionPicked(0))).text(EntryField.NAME))

        val failed = requireNotNull(asked.state).on(ClientEntryEvent.Internal.GenerationFailed("Нужна связь"))
        assertEquals("Нужна связь", form(failed).error)
    }

    @Test
    fun `saving keeps the record number and changes the retry key only after an edit`() {
        val filled = ClientEntryState()
            .on(ClientEntryEvent.Ui.Open(target))
            .type(EntryField.NAME, "Каша")
            .type(EntryField.WEIGHT, "250")
        assertEquals("Укажите калории", form(filled.on(ClientEntryEvent.Ui.SaveClicked)).error)

        val ready = filled.type(EntryField.CALORIES, "220").type(EntryField.PROTEINS, "7,5")
        val first = update.update(ready, ClientEntryEvent.Ui.SaveClicked)
        val sent = first.commands.single() as ClientEntryCommand.Save
        assertEquals(7.5, sent.record.nutrition.proteins)
        assertEquals(true, sent.isNew)

        val failed = requireNotNull(first.state).on(ClientEntryEvent.Internal.Failed(sent.record.id, "нет связи"))
        val repeated = update.update(failed, ClientEntryEvent.Ui.SaveClicked).commands.single() as ClientEntryCommand.Save
        assertEquals(sent.record.idempotencyKey, repeated.record.idempotencyKey)

        val edited = update.update(failed.type(EntryField.WEIGHT, "200"), ClientEntryEvent.Ui.SaveClicked)
            .commands.single() as ClientEntryCommand.Save
        assertEquals(sent.record.id, edited.record.id)
        assertNotEquals(sent.record.idempotencyKey, edited.record.idempotencyKey)

        assertNull(failed.on(ClientEntryEvent.Internal.Done(sent.record.id, "ok")).form)
    }
}
