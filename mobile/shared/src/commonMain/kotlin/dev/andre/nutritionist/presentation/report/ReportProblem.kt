package dev.andre.nutritionist.presentation.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import dev.andre.nutritionist.domain.repository.ErrorReportRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow

private const val MAX_COMMENT = 2_000

/** Диалог «Сообщить об ошибке»; [subject] равен null, когда он закрыт. */
data class ReportProblemState(
    val subject: String? = null,
    val comment: String = "",
) {
    val canSend: Boolean get() = subject != null && comment.isNotBlank()
}

sealed interface ReportProblemEvent {
    sealed interface Ui : ReportProblemEvent {
        data class Opened(val subject: String) : Ui
        data class CommentChanged(val comment: String) : Ui
        data object SendClicked : Ui
        data object Dismissed : Ui
    }

    sealed interface Internal : ReportProblemEvent {
        data class Saved(val isSaved: Boolean) : Internal
    }
}

data class SaveProblemCommand(val subject: String, val comment: String)

data class ReportProblemNews(val message: String)

class ReportProblemUpdate :
    DslUpdate<ReportProblemState, ReportProblemEvent, SaveProblemCommand, ReportProblemNews>() {

    override fun NextBuilder<ReportProblemState, SaveProblemCommand, ReportProblemNews>.update(
        event: ReportProblemEvent,
    ) {
        when (event) {
            is ReportProblemEvent.Ui.Opened -> state { ReportProblemState(subject = event.subject) }

            is ReportProblemEvent.Ui.CommentChanged -> if (state.subject != null) {
                state { copy(comment = event.comment.take(MAX_COMMENT)) }
            }

            ReportProblemEvent.Ui.SendClicked -> {
                val subject = state.subject ?: return
                if (!state.canSend) return
                commands(SaveProblemCommand(subject, state.comment))
                state { ReportProblemState() }
            }

            ReportProblemEvent.Ui.Dismissed -> state { ReportProblemState() }

            is ReportProblemEvent.Internal.Saved -> news(
                ReportProblemNews(
                    if (event.isSaved) {
                        "Спасибо! Сообщение отправится на сервер, как только будет связь"
                    } else {
                        "Не удалось сохранить сообщение"
                    },
                ),
            )
        }
    }
}

class ReportProblemCommandsFlowHandler(
    private val reports: ErrorReportRepository,
) : CommandsFlowHandler<SaveProblemCommand, ReportProblemEvent> {

    override fun handle(commands: Flow<SaveProblemCommand>): Flow<ReportProblemEvent> = flow {
        commands.collect {
            emit(ReportProblemEvent.Internal.Saved(reports.reportProblem(it.subject, it.comment).isSuccess))
        }
    }
}

class ReportProblemViewModel(
    update: ReportProblemUpdate,
    commandsFlowHandler: ReportProblemCommandsFlowHandler,
) : ViewModel() {

    private val store: Store<ReportProblemState, ReportProblemEvent.Ui, ReportProblemNews> =
        KoteaStoreFactory.create(
            initialState = ReportProblemState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<ReportProblemState> = store.state

    val news: Flow<ReportProblemNews> = store.news

    fun dispatch(event: ReportProblemEvent.Ui) {
        store.dispatch(event)
    }
}
