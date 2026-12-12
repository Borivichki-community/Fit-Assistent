package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.model.EntrySourceType

/** В план из дня попадают только записи из карточек блюд и продуктов: у остальных нечего положить в план. */
internal object CopyDayToPlanRules {
    fun isCopyable(sourceType: EntrySourceType, sourceId: String?): Boolean =
        !sourceId.isNullOrBlank() && when (sourceType) {
            EntrySourceType.PRODUCT, EntrySourceType.RECIPE -> true
            EntrySourceType.CUSTOM, EntrySourceType.UNSPECIFIED -> false
        }
}
