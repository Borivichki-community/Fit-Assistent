package dev.andre.nutritionist.android.links

import dev.andre.nutritionist.android.BuildConfig
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.CardLinkFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ссылки этой сборки: с доменом выпуска или со схемой приложения. */
val appCardLinks = CardLinkFormat(BuildConfig.CARD_LINK_DOMAIN)

/** Открытая ссылка ждёт здесь, пока приложение запустится и пользователь войдёт. */
class PendingCardLinks {
    private val pending = MutableStateFlow<CardLink?>(null)
    val link: StateFlow<CardLink?> = pending.asStateFlow()

    fun offer(link: CardLink) {
        pending.value = link
    }

    fun consume(link: CardLink) {
        pending.compareAndSet(link, null)
    }
}
