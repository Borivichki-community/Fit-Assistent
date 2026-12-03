package dev.andre.nutritionist.android.diagnostics

/** Куда уходят статистика и отчёты о сбоях. Настоящая реализация — Firebase; в тестах — запись в список. */
interface TelemetryClient {
    fun logEvent(name: String, params: Map<String, String>)

    /** Короткая строка «что делал пользователь» перед сбоем; Crashlytics хранит последние. */
    fun breadcrumb(text: String)

    fun setKey(key: String, value: String)

    /** Ошибка, после которой приложение продолжило работать. */
    fun recordNonFatal(kind: String, message: String)

    fun setCollectionEnabled(enabled: Boolean)
}

/**
 * Превращает записи журнала приложения в статистику и отчёты о сбоях.
 *
 * Уходят только имена: какой экран, какое действие, какой вызов сервера и чем кончился. Содержимого событий
 * (названия блюд, вес, профиль) нет ни в статистике, ни в хлебных крошках; полный журнал остаётся на телефоне
 * и отправляется вручную. Частые мелочи (ввод текста, успешные быстрые вызовы, перезагрузка списков) не уходят.
 */
class JournalTelemetry(private val client: TelemetryClient) {
    @Volatile
    private var enabled = true

    fun setEnabled(value: Boolean) {
        enabled = value
        client.setCollectionEnabled(value)
    }

    fun accept(tag: String, message: String) {
        if (!enabled) return
        when (tag) {
            "ui" -> onAction(message)
            "event" -> onEvent(message)
            "command" -> onCommand(message)
            "grpc" -> onCall(message)
            "error" -> onError(message)
            "work" -> onWork(message)
            else -> Unit
        }
    }

    private fun onAction(message: String) {
        val (store, action) = nameAndAction(message) ?: return
        client.setKey(KEY_SCREEN, store)
        client.setKey(KEY_ACTION, "$store.$action")
        client.breadcrumb("ui $store $action")
        // Каждая набранная буква не событие: считаются нажатия и выборы, а не ввод.
        if (TYPING_SUFFIXES.none { action.endsWith(it) }) {
            client.logEvent(EVENT_ACTION, mapOf(PARAM_STORE to store, PARAM_ACTION to action))
        }
    }

    private fun onEvent(message: String) {
        val (store, name) = nameAndAction(message) ?: return
        if (FAILURE_WORDS.none { name.contains(it) }) return
        val cause = CAUSE.find(message)?.groupValues?.get(1).orEmpty()
        client.breadcrumb("event $store $name $cause".trim())
        client.logEvent(
            EVENT_FAILURE,
            mapOf(PARAM_STORE to store, PARAM_ACTION to name, PARAM_CAUSE to cause.ifBlank { "none" }),
        )
    }

    private fun onCommand(message: String) {
        val (store, name) = nameAndAction(message) ?: return
        client.breadcrumb("command $store $name")
    }

    private fun onCall(message: String) {
        val call = CALL.find(message) ?: return
        val method = call.groupValues[1].substringAfterLast('/')
        val status = call.groupValues[2]
        val millis = call.groupValues[3].toLongOrNull() ?: return
        val isFailure = status != STATUS_OK && status != STATUS_CANCELLED
        val isSlow = millis >= SLOW_MILLIS
        if (!isFailure && !isSlow) return
        client.setKey(KEY_CALL, "$method $status")
        client.breadcrumb("grpc $method $status ${millis}ms")
        client.logEvent(
            if (isFailure) EVENT_CALL_FAILED else EVENT_CALL_SLOW,
            mapOf(PARAM_METHOD to method, PARAM_STATUS to status, PARAM_DURATION to duration(millis)),
        )
    }

    private fun onError(message: String) {
        val store = message.substringBefore(' ').clean()
        val type = ERROR_TYPE.find(message)?.groupValues?.get(1)?.substringAfterLast('.').orEmpty()
        client.breadcrumb("error $store $type".trim())
        client.logEvent(EVENT_ERROR, mapOf(PARAM_STORE to store, PARAM_CAUSE to type.ifBlank { "unknown" }))
        client.recordNonFatal(kind = type.ifBlank { "Error" }, message = message.take(MAX_MESSAGE))
    }

    private fun onWork(message: String) {
        val parts = message.split(' ')
        val name = parts.getOrNull(0)?.clean().orEmpty()
        val result = parts.getOrNull(1)?.clean().orEmpty()
        if (name.isEmpty() || result.isEmpty()) return
        client.breadcrumb("work $name $result")
        client.logEvent(EVENT_WORK, mapOf(PARAM_NAME to name, PARAM_RESULT to result))
    }

    /** «Store Action(payload)» → пара имён без содержимого. */
    private fun nameAndAction(message: String): Pair<String, String>? {
        val parts = message.trim().split(' ', limit = 3)
        val store = parts.getOrNull(0)?.clean().orEmpty()
        val action = parts.getOrNull(1)?.substringBefore('(')?.clean().orEmpty()
        return if (store.isEmpty() || action.isEmpty()) null else store to action
    }

    private fun duration(millis: Long): String = when {
        millis < 1_000L -> "lt_1s"
        millis < 5_000L -> "1_5s"
        millis < 15_000L -> "5_15s"
        else -> "gt_15s"
    }

    private fun String.clean(): String = filter { it.isLetterOrDigit() || it == '_' || it == '.' }.take(MAX_PARAM)

    companion object {
        const val EVENT_ACTION = "ui_action"
        const val EVENT_FAILURE = "flow_failure"
        const val EVENT_CALL_FAILED = "grpc_failure"
        const val EVENT_CALL_SLOW = "grpc_slow"
        const val EVENT_ERROR = "app_error"
        const val EVENT_WORK = "background_work"

        const val PARAM_STORE = "store"
        const val PARAM_ACTION = "action"
        const val PARAM_CAUSE = "cause"
        const val PARAM_METHOD = "method"
        const val PARAM_STATUS = "status"
        const val PARAM_DURATION = "duration"
        const val PARAM_NAME = "name"
        const val PARAM_RESULT = "result"

        const val KEY_SCREEN = "screen"
        const val KEY_ACTION = "last_action"
        const val KEY_CALL = "last_call"

        private const val STATUS_OK = "OK"
        private const val STATUS_CANCELLED = "CANCELLED"
        private const val SLOW_MILLIS = 3_000L
        private const val MAX_PARAM = 60
        private const val MAX_MESSAGE = 200
        private val TYPING_SUFFIXES = listOf("Changed", "Input", "Typed")
        private val FAILURE_WORDS = listOf("Fail", "Error", "Denied", "Unavailable", "Rejected", "Timeout")
        private val CALL = Regex("(\\S+/\\S+) (\\w+) (\\d+) ms")
        private val CAUSE = Regex("error=(\\w+)")
        private val ERROR_TYPE = Regex(":\\s([\\w.$]+(?:Exception|Error))")
    }
}
