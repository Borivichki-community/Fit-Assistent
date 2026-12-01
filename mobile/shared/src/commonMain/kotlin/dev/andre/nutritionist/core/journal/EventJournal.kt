package dev.andre.nutritionist.core.journal

import kotlin.concurrent.Volatile

/** Журнал действий: события экранов, вызовы сервера и ошибки. Куда писать, решает платформа. */
object EventJournal {
    @Volatile
    private var receiver: ((String) -> Unit)? = null

    fun connect(receiver: ((String) -> Unit)?) {
        this.receiver = receiver
    }

    val isConnected: Boolean get() = receiver != null

    fun write(tag: String, message: String) {
        val target = receiver ?: return
        target("$tag ${JournalRedactor.hide(message)}")
    }
}

/** Прячет из строк журнала пароли, токены и адреса почты: файл уходит разработчику. */
object JournalRedactor {
    private val jwt = Regex("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]*")
    private val bearer = Regex("(?i)bearer\\s+\\S+")
    private val secret =
        Regex("(?i)\\b(access_token|refresh_token|id_token|password|secret|code)\\b\\s*[=:]\\s*[^\\s,;&)}\\]]+")
    private val email = Regex("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+")

    fun hide(text: String): String = text
        .replace(jwt, "<token>")
        .replace(bearer, "Bearer <hidden>")
        .replace(secret) { "${it.groupValues[1]}=<hidden>" }
        .replace(email, "<email>")
}
