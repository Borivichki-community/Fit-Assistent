package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.error.DomainError
import kotlinx.coroutines.withTimeoutOrNull

/** Сколько сохранение ждёт сервер, прежде чем подтвердиться и дослать изменение позже. */
internal const val QUICK_SEND_MILLIS = 2_000L

/** Отправка, не уложившаяся в [QUICK_SEND_MILLIS], считается не дошедшей из-за связи. */
internal suspend fun <T> sendWithoutWaiting(send: suspend () -> Result<T>): Result<T> =
    withTimeoutOrNull(QUICK_SEND_MILLIS) { send() }
        ?: Result.failure(DomainError.NetworkUnavailable("The server has not answered yet"))
