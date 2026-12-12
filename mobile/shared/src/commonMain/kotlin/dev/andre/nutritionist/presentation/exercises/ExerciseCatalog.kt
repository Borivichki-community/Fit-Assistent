package dev.andre.nutritionist.presentation.exercises

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.model.ExerciseCard
import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.domain.model.ExerciseKind
import dev.andre.nutritionist.domain.model.ExerciseSourceFilter
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.isPendingUpload
import dev.andre.nutritionist.domain.repository.ExerciseCardRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Вкладки каталога упражнений, как у блюд. */
enum class ExerciseTab { ALL, FAVORITES, MINE }

data class ExerciseCatalogState(
    val tab: ExerciseTab = ExerciseTab.ALL,
    val kind: ExerciseKind? = null,
    val query: String = "",
    /** Карточки на устройстве: избранное и свои видны и без связи. */
    val deviceCards: List<ExerciseCard> = emptyList(),
    /** Упражнения, которые уже записывались в дневник: они во вкладке «Мои», как блюда из дневника у рецептов. */
    val usedCardIds: Set<ExerciseCardId> = emptySet(),
    /** Каталог открыт из дня плана: выбранное упражнение встаёт в этот план. */
    val placement: dev.andre.nutritionist.domain.usecase.MealPlanPlacement? = null,
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Success(val found: List<ExerciseCard>, val isOffline: Boolean = false) : Content
        data class Error(val message: String) : Content
    }
}

sealed interface ExerciseCatalogEvent {
    sealed interface Ui : ExerciseCatalogEvent {
        data object Opened : Ui
        /** Открыт из дня плана: выбор упражнения добавляет его туда. */
        data class OpenedForPlan(val placement: dev.andre.nutritionist.domain.usecase.MealPlanPlacement) : Ui
        data class TabSelected(val tab: ExerciseTab) : Ui
        data class KindSelected(val kind: ExerciseKind?) : Ui
        data class QueryChanged(val query: String) : Ui
        data class FavoriteClicked(val id: ExerciseCardId) : Ui
        data class CardClicked(val id: ExerciseCardId) : Ui
        data object CreateClicked : Ui
        data object Retry : Ui
    }

    sealed interface Internal : ExerciseCatalogEvent {
        data class Found(val query: String, val cards: List<ExerciseCard>) : Internal
        data class SearchFailed(val query: String) : Internal
        data class DeviceCardsChanged(val cards: List<ExerciseCard>) : Internal
        data class UsedCardsChanged(val ids: Set<ExerciseCardId>) : Internal
        data object FavoriteFailed : Internal
        data object PlacedInPlan : Internal
        data object PlaceFailed : Internal
    }
}

sealed interface ExerciseCatalogCommand {
    data object ObserveDevice : ExerciseCatalogCommand
    data class Search(val query: String, val kind: ExerciseKind?, val immediately: Boolean) : ExerciseCatalogCommand
    data class SetFavorite(val card: ExerciseCard, val favorite: Boolean) : ExerciseCatalogCommand
    data class PlaceInPlan(val card: ExerciseCard, val placement: dev.andre.nutritionist.domain.usecase.MealPlanPlacement) :
        ExerciseCatalogCommand
}

sealed interface ExerciseCatalogNews {
    data class OpenCard(val id: ExerciseCardId) : ExerciseCatalogNews
    data object OpenNewCard : ExerciseCatalogNews
    data class ShowMessage(val message: String) : ExerciseCatalogNews
    /** Упражнение добавлено в план: экран выбора закрывается. */
    data object BackToPlan : ExerciseCatalogNews
}

class ExerciseCatalogUpdate : DslUpdate<ExerciseCatalogState, ExerciseCatalogEvent, ExerciseCatalogCommand, ExerciseCatalogNews>() {
    override fun NextBuilder<ExerciseCatalogState, ExerciseCatalogCommand, ExerciseCatalogNews>.update(event: ExerciseCatalogEvent) {
        when (event) {
            is ExerciseCatalogEvent.Ui.OpenedForPlan -> {
                state { copy(placement = event.placement) }
                commands(
                    ExerciseCatalogCommand.ObserveDevice,
                    ExerciseCatalogCommand.Search(state.query, state.kind, immediately = true),
                )
            }
            ExerciseCatalogEvent.Ui.Opened -> commands(
                ExerciseCatalogCommand.ObserveDevice,
                ExerciseCatalogCommand.Search(state.query, state.kind, immediately = true),
            )
            is ExerciseCatalogEvent.Ui.TabSelected -> state { copy(tab = event.tab) }
            is ExerciseCatalogEvent.Ui.KindSelected -> {
                if (event.kind == state.kind) return
                state { copy(kind = event.kind, content = ExerciseCatalogState.Content.Loading) }
                commands(ExerciseCatalogCommand.Search(state.query, event.kind, immediately = true))
            }
            is ExerciseCatalogEvent.Ui.QueryChanged -> {
                val query = event.query.take(MAX_QUERY)
                if (query == state.query) return
                state { copy(query = query) }
                commands(ExerciseCatalogCommand.Search(query, state.kind, immediately = false))
            }
            is ExerciseCatalogEvent.Ui.FavoriteClicked -> {
                val card = state.find(event.id) ?: return
                val favorite = !card.isFavorite
                // Отметка видна сразу; ответ сервера потом уточнит счётчик.
                state { withCard(card.copy(isFavorite = favorite, likesCount = (card.likesCount + if (favorite) 1 else -1).coerceAtLeast(0))) }
                commands(ExerciseCatalogCommand.SetFavorite(card, favorite))
            }
            is ExerciseCatalogEvent.Ui.CardClicked -> {
                val placement = state.placement
                val card = state.find(event.id)
                if (placement != null && card != null) {
                    commands(ExerciseCatalogCommand.PlaceInPlan(card, placement))
                } else {
                    news(ExerciseCatalogNews.OpenCard(event.id))
                }
            }
            ExerciseCatalogEvent.Internal.PlacedInPlan ->
                news(ExerciseCatalogNews.ShowMessage("Добавлено в раздел «Тренировка»"), ExerciseCatalogNews.BackToPlan)
            ExerciseCatalogEvent.Internal.PlaceFailed -> news(ExerciseCatalogNews.ShowMessage("Не удалось добавить в план"))
            ExerciseCatalogEvent.Ui.CreateClicked -> news(ExerciseCatalogNews.OpenNewCard)
            ExerciseCatalogEvent.Ui.Retry -> {
                state { copy(content = ExerciseCatalogState.Content.Loading) }
                commands(ExerciseCatalogCommand.Search(state.query, state.kind, immediately = true))
            }
            is ExerciseCatalogEvent.Internal.Found -> {
                if (event.query != state.query) return
                state { copy(content = ExerciseCatalogState.Content.Success(event.cards)) }
            }
            is ExerciseCatalogEvent.Internal.SearchFailed -> {
                if (event.query != state.query) return
                // Без связи остаются карточки на устройстве; ошибка — только если показать нечего.
                state {
                    copy(
                        content = if (deviceCards.isEmpty()) {
                            ExerciseCatalogState.Content.Error("Не удалось загрузить упражнения")
                        } else {
                            ExerciseCatalogState.Content.Success(emptyList(), isOffline = true)
                        },
                    )
                }
            }
            is ExerciseCatalogEvent.Internal.DeviceCardsChanged -> state { copy(deviceCards = event.cards) }
            is ExerciseCatalogEvent.Internal.UsedCardsChanged -> state { copy(usedCardIds = event.ids) }
            ExerciseCatalogEvent.Internal.FavoriteFailed -> news(ExerciseCatalogNews.ShowMessage("Не удалось сохранить отметку"))
        }
    }

    private fun ExerciseCatalogState.find(id: ExerciseCardId): ExerciseCard? =
        (deviceCards + ((content as? ExerciseCatalogState.Content.Success)?.found.orEmpty())).firstOrNull { it.id == id }

    private fun ExerciseCatalogState.withCard(card: ExerciseCard): ExerciseCatalogState {
        val found = (content as? ExerciseCatalogState.Content.Success)
        return copy(
            deviceCards = deviceCards.map { if (it.id == card.id) card else it },
            content = found?.copy(found = found.found.map { if (it.id == card.id) card else it }) ?: content,
        )
    }

    private companion object {
        const val MAX_QUERY = 80
    }
}

class ExerciseCatalogCommandsFlowHandler(
    private val cards: ExerciseCardRepository,
    private val debounceMillis: Long = SEARCH_DEBOUNCE_MILLIS,
    private val placeInPlans: dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase? = null,
    private val userIdProvider: UserIdProvider? = null,
    private val exercises: dev.andre.nutritionist.domain.repository.ExerciseRepository? = null,
) : CommandsFlowHandler<ExerciseCatalogCommand, ExerciseCatalogEvent> {

    override fun handle(commands: Flow<ExerciseCatalogCommand>): Flow<ExerciseCatalogEvent> = channelFlow {
        var searching: Job? = null // mutable by design: новый запрос отменяет прежний
        var observing: Job? = null // mutable by design: наблюдение запускается один раз
        commands.collect { command ->
            when (command) {
                ExerciseCatalogCommand.ObserveDevice -> if (observing == null) {
                    observing = launch {
                        launch { cards.observeCards().collect { send(ExerciseCatalogEvent.Internal.DeviceCardsChanged(it)) } }
                        exercises?.let { records ->
                            records.observeRange(USED_FROM, USED_UNTIL)
                                .map { list -> list.mapNotNullTo(mutableSetOf()) { it.cardId } }
                                .distinctUntilChanged()
                                .collect { send(ExerciseCatalogEvent.Internal.UsedCardsChanged(it)) }
                        }
                    }
                }
                is ExerciseCatalogCommand.Search -> {
                    searching?.cancel()
                    searching = launch {
                        if (!command.immediately) delay(debounceMillis)
                        send(
                            cards.search(command.query, ExerciseSourceFilter.ALL, command.kind).fold(
                                onSuccess = { ExerciseCatalogEvent.Internal.Found(command.query, it) },
                                onFailure = {
                                    if (it is CancellationException) throw it
                                    ExerciseCatalogEvent.Internal.SearchFailed(command.query)
                                },
                            ),
                        )
                    }
                }
                is ExerciseCatalogCommand.PlaceInPlan -> launch {
                    val me = userIdProvider?.getUserId()
                    val place = placeInPlans
                    val result = if (me != null && place != null) {
                        place(me, ExerciseLabels.plannedFood(command.card), command.placement)
                    } else {
                        Result.failure(IllegalStateException("Plans are unavailable"))
                    }
                    send(
                        result.fold(
                            onSuccess = { ExerciseCatalogEvent.Internal.PlacedInPlan },
                            onFailure = {
                                if (it is CancellationException) throw it
                                ExerciseCatalogEvent.Internal.PlaceFailed
                            },
                        ),
                    )
                }
                is ExerciseCatalogCommand.SetFavorite -> launch {
                    cards.setFavorite(command.card, command.favorite).onFailure {
                        if (it is CancellationException) throw it
                        send(ExerciseCatalogEvent.Internal.FavoriteFailed)
                    }
                }
            }
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MILLIS = 350L
        /** Весь дневник: записи раньше и позже этих дат не бывают. */
        val USED_FROM = kotlinx.datetime.LocalDate(2000, 1, 1)
        val USED_UNTIL = kotlinx.datetime.LocalDate(2100, 1, 1)
    }
}

data class ExerciseItemUi(
    val id: ExerciseCardId,
    val title: String,
    /** «Ноги · 4 × 8» или «Кардио · 30 мин». */
    val subtitle: String,
    val kindLabel: String,
    val badge: String?,
    val likesLabel: String?,
    val isFavorite: Boolean,
    val hasPhoto: Boolean,
    val photo: dev.andre.nutritionist.domain.model.PhotoRef? = null,
)

data class ExerciseCatalogUiState(
    val tabs: List<Pair<ExerciseTab, String>> = emptyList(),
    val selectedTab: ExerciseTab = ExerciseTab.ALL,
    val kinds: List<Pair<ExerciseKind?, String>> = emptyList(),
    val selectedKind: ExerciseKind? = null,
    val query: String = "",
    val content: Content = Content.Loading,
) {
    sealed interface Content {
        data object Loading : Content
        data class Items(val items: List<ExerciseItemUi>, val note: String?) : Content
        data class Empty(val message: String) : Content
        data class Error(val message: String) : Content
    }
}

class ExerciseCatalogUiStateMapper(
    private val userIdProvider: UserIdProvider,
) : UiStateMapper<ExerciseCatalogState, ExerciseCatalogUiState> {
    override fun map(state: ExerciseCatalogState): ExerciseCatalogUiState {
        val me = userIdProvider.getUserId()
        val content = when (val content = state.content) {
            ExerciseCatalogState.Content.Loading -> ExerciseCatalogUiState.Content.Loading
            is ExerciseCatalogState.Content.Error -> ExerciseCatalogUiState.Content.Error(content.message)
            is ExerciseCatalogState.Content.Success -> {
                val device = state.deviceCards.associateBy { it.id }
                // Найденное на сервере дополняется отметками и неотправленным фото с устройства; свои несохранённые — тоже видны.
                val found = content.found.map { card ->
                    device[card.id]?.let { local ->
                        val localPhoto = local.imageId?.takeIf { it.isPendingUpload || card.imageId == null }
                        card.copy(isFavorite = local.isFavorite, imageId = localPhoto ?: card.imageId)
                    } ?: card
                }
                val all = (found + state.deviceCards.filter { d -> found.none { it.id == d.id } })
                    .filter { state.kind == null || it.kind == state.kind }
                    .filter { state.query.isBlank() || it.title.contains(state.query.trim(), ignoreCase = true) || it.muscleGroup.contains(state.query.trim(), ignoreCase = true) }
                val shown = when (state.tab) {
                    ExerciseTab.ALL -> all.filter { it.authorId == null || it.authorType == RecipeAuthorType.SYSTEM || it.visibility == dev.andre.nutritionist.domain.model.ContentVisibility.PUBLIC || it.authorId == me }
                    ExerciseTab.FAVORITES -> all.filter { it.isFavorite }
                    // «Мои» — как у блюд: свои и скопированные, избранное и то, что записывалось в дневник.
                    ExerciseTab.MINE -> all.filter { (me != null && it.authorId == me) || it.isFavorite || it.id in state.usedCardIds }
                }
                if (shown.isEmpty()) {
                    ExerciseCatalogUiState.Content.Empty(
                        when (state.tab) {
                            ExerciseTab.ALL -> "Ничего не нашлось"
                            ExerciseTab.FAVORITES -> "Отметьте упражнения сердечком — они появятся здесь"
                            ExerciseTab.MINE -> "Здесь появятся ваши и избранные упражнения и всё, что вы записывали в дневник. Нажмите «+», чтобы создать своё"
                        },
                    )
                } else {
                    ExerciseCatalogUiState.Content.Items(
                        items = shown.map { it.toItem(me) },
                        note = "Нет связи: показаны упражнения на телефоне".takeIf { content.isOffline },
                    )
                }
            }
        }
        return ExerciseCatalogUiState(
            tabs = listOf(ExerciseTab.ALL to "Все", ExerciseTab.FAVORITES to "Избранное", ExerciseTab.MINE to "Мои"),
            selectedTab = state.tab,
            kinds = listOf(null to "Все") + ExerciseKind.entries.map { it to kindLabel(it) },
            selectedKind = state.kind,
            query = state.query,
            content = content,
        )
    }

    private fun ExerciseCard.toItem(me: dev.andre.nutritionist.domain.model.UserId?) = ExerciseItemUi(
        id = id,
        title = title,
        subtitle = ExerciseLabels.plan(this),
        kindLabel = kindLabel(kind),
        badge = when {
            authorType == RecipeAuthorType.SYSTEM -> "Системное"
            me != null && authorId == me -> if (isPendingSync) "Моё · ждёт связи" else "Моё"
            authorType == RecipeAuthorType.COACH -> "От тренера"
            else -> null
        },
        likesLabel = likesCount.takeIf { it > 0 }?.toString(),
        isFavorite = isFavorite,
        hasPhoto = imageId != null,
        photo = imageId?.let { dev.andre.nutritionist.domain.model.PhotoRef(dev.andre.nutritionist.domain.model.PhotoKind.EXERCISE, it) },
    )
}

/** Подписи упражнений, общие для каталога, карточки и тренировки. */
object ExerciseLabels {
    fun plan(card: ExerciseCard): String {
        val load = when {
            card.defaultSets > 0 && card.defaultReps > 0 -> "${card.defaultSets} × ${card.defaultReps}"
            card.defaultSets > 0 -> "${card.defaultSets} подх."
            card.defaultMinutes > 0 -> "${card.defaultMinutes} мин"
            else -> ""
        }
        return listOf(card.muscleGroup.ifBlank { kindLabel(card.kind) }, load).filter { it.isNotBlank() }.joinToString(" · ")
    }

    /** Упражнение в плане: название с нагрузкой и минуты вместо граммов. */
    fun plannedFood(card: ExerciseCard): dev.andre.nutritionist.domain.usecase.PlannedFood {
        val minutes = card.defaultMinutes.takeIf { it > 0 } ?: (card.defaultSets * 2).takeIf { it > 0 } ?: DEFAULT_PLAN_MINUTES
        val load = plan(card).substringAfter(" · ", "")
        return dev.andre.nutritionist.domain.usecase.PlannedFood(
            source = dev.andre.nutritionist.domain.usecase.PlannedFoodSource.Exercise(card.id),
            name = listOf(card.title, load).filter { it.isNotBlank() }.joinToString(" · "),
            grams = minutes.toDouble(),
            nutrition = dev.andre.nutritionist.domain.model.NutritionFacts.ZERO,
            cost = null,
        )
    }

    private const val DEFAULT_PLAN_MINUTES = 10

    /** Таймер отдыха: 90 -> «1:30». */
    fun timer(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
    }

    /** Варианты отдыха между подходами, секунды. */
    val restOptions: List<Int> = listOf(60, 90, 120, 180)

    const val DEFAULT_REST_SECONDS = 90

    /** Своё время отдыха: «90» — секунды, «1:30» или «1.30» — минуты и секунды; иначе null. */
    fun parseRest(text: String): Int? {
        val clean = text.trim().replace('.', ':').replace(',', ':')
        val parts = clean.split(':')
        if (parts.isEmpty() || parts.size > 2 || parts.any { part -> part.isEmpty() || !part.all(Char::isDigit) || part.length > 4 }) return null
        return if (parts.size == 1) {
            parts[0].toInt()
        } else {
            val seconds = parts[1].toInt()
            if (seconds >= SECONDS_PER_MINUTE) null else parts[0].toInt() * SECONDS_PER_MINUTE + seconds
        }
    }

    private const val SECONDS_PER_MINUTE = 60

    /** MET одним знаком после запятой: 5.0 -> «5,0». */
    fun met(value: Double): String {
        val tenths = kotlin.math.round(value * 10).toLong()
        return "${tenths / 10},${tenths % 10}"
    }

    /** Насколько тяжело упражнение по MET. */
    fun intensity(met: Double): String = when {
        met < LIGHT_MET -> "лёгкая"
        met < HARD_MET -> "средняя"
        else -> "высокая"
    }

    private const val LIGHT_MET = 3.0
    private const val HARD_MET = 6.0

    /** Готовые группы мышц для формы упражнения. */
    val muscles: List<String> = listOf("Грудь", "Спина", "Ноги", "Плечи", "Руки", "Пресс", "Ягодицы", "Всё тело")

    /** «Грудь, Руки» -> [Грудь, Руки]. */
    fun muscleList(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun weight(kg: Double): String {
        val tenths = kotlin.math.round(kg * 10).toLong()
        val text = if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10},${tenths % 10}"
        return "$text кг"
    }
}

fun kindLabel(kind: ExerciseKind): String = when (kind) {
    ExerciseKind.STRENGTH -> "Силовые"
    ExerciseKind.CARDIO -> "Кардио"
    ExerciseKind.MOBILITY -> "Растяжка"
}
