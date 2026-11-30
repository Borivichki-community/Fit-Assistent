package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.CoachDayNote
import dev.andre.nutritionist.domain.model.CoachLinkId
import kotlinx.datetime.LocalDate

/** Полученные замечания тренера по дням: показываются без сети. */
interface CoachDayNoteCache {
    /** null — замечания этой связи ещё не получали. */
    suspend fun read(linkId: CoachLinkId): List<CoachDayNote>?

    /** Заменяет сохранённые замечания за период [from]..[to]. */
    suspend fun write(linkId: CoachLinkId, from: LocalDate, to: LocalDate, notes: List<CoachDayNote>)
}
