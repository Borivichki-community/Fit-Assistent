package dev.andre.nutritionist.android.diagnostics

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dev.andre.nutritionist.android.BuildConfig
import dev.andre.nutritionist.core.journal.EventJournal
import ru.ok.tracer.Tracer
import ru.ok.tracer.crash.report.TracerCrashReport

/** Firebase Analytics и Crashlytics. Без google-services.json Firebase не стартует, и все вызовы тихо пропускаются. */
private class FirebaseTelemetryClient(private val context: Context) : TelemetryClient {
    val isAvailable: Boolean = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    private val analytics: FirebaseAnalytics? by lazy {
        if (isAvailable) runCatching { FirebaseAnalytics.getInstance(context) }.getOrNull() else null
    }

    private val crashlytics: FirebaseCrashlytics? by lazy {
        if (isAvailable) runCatching { FirebaseCrashlytics.getInstance() }.getOrNull() else null
    }

    override fun logEvent(name: String, params: Map<String, String>) {
        val target = analytics ?: return
        val bundle = android.os.Bundle()
        params.forEach { (key, value) -> bundle.putString(key, value) }
        runCatching { target.logEvent(name, bundle) }
    }

    override fun breadcrumb(text: String) {
        runCatching { crashlytics?.log(text) }
    }

    override fun setKey(key: String, value: String) {
        runCatching { crashlytics?.setCustomKey(key, value) }
    }

    override fun recordNonFatal(kind: String, message: String) {
        runCatching { crashlytics?.recordException(NonFatalError(kind, message)) }
    }

    override fun setCollectionEnabled(enabled: Boolean) {
        runCatching { analytics?.setAnalyticsCollectionEnabled(enabled) }
        runCatching { crashlytics?.setCrashlyticsCollectionEnabled(enabled) }
    }

    /** Отдельный класс на каждый вид ошибки не нужен: Crashlytics различает отчёты по тексту. */
    private class NonFatalError(kind: String, message: String) : RuntimeException("$kind: $message")
}

/**
 * Tracer (VK, RuStore): крэши, ANR и «хлебные крошки» без сервисов Google. Статистику событий он не ведёт,
 * поэтому [logEvent] ничего не делает. Класс создаётся только в сборке с токенами Tracer.
 */
private class TracerClient : TelemetryClient {
    override fun logEvent(name: String, params: Map<String, String>) = Unit

    override fun breadcrumb(text: String) {
        runCatching { TracerCrashReport.log(text) }
    }

    override fun setKey(key: String, value: String) {
        runCatching { Tracer.setKey(key, value) }
    }

    override fun recordNonFatal(kind: String, message: String) {
        // Ключ задачи собирает все ошибки одного вида в одну группу независимо от стека.
        runCatching { TracerCrashReport.report(RuntimeException("$kind: $message"), kind) }
    }

    override fun setCollectionEnabled(enabled: Boolean) {
        runCatching { if (enabled) Tracer.enable() else Tracer.disable() }
    }
}

/** Отправляет каждую запись всем получателям; сбой одного не мешает остальным. */
private class CompositeTelemetryClient(private val clients: List<TelemetryClient>) : TelemetryClient {
    override fun logEvent(name: String, params: Map<String, String>) = clients.forEach { it.logEvent(name, params) }

    override fun breadcrumb(text: String) = clients.forEach { it.breadcrumb(text) }

    override fun setKey(key: String, value: String) = clients.forEach { it.setKey(key, value) }

    override fun recordNonFatal(kind: String, message: String) = clients.forEach { it.recordNonFatal(kind, message) }

    override fun setCollectionEnabled(enabled: Boolean) = clients.forEach { it.setCollectionEnabled(enabled) }
}

/** Подключает журнал приложения к Firebase и Tracer и позволяет пользователю отказаться от отправки. */
object AppTelemetry {
    private var telemetry: JournalTelemetry? = null // mutable by design: создаётся один раз при запуске

    /** В сборке подключён хотя бы один получатель: без этого спрашивать и отправлять нечего. */
    var isConfigured: Boolean = false // mutable by design: выясняется один раз при запуске
        private set

    fun start(context: Context) {
        val firebase = FirebaseTelemetryClient(context.applicationContext)
        isConfigured = firebase.isAvailable || BuildConfig.TRACER_ENABLED
        val clients = buildList {
            add(firebase)
            // Без токенов SDK Tracer остаётся подключённым, но выключенным: на сервер ничего не уходит.
            if (BuildConfig.TRACER_ENABLED) add(TracerClient()) else runCatching { Tracer.disable() }
        }
        val client = CompositeTelemetryClient(clients)
        val created = JournalTelemetry(client)
        telemetry = created
        client.setKey("server", BuildConfig.DEV_BACKEND_HOST)
        EventJournal.observe { tag, message -> created.accept(tag, message) }
    }

    fun setEnabled(enabled: Boolean) {
        telemetry?.setEnabled(enabled)
    }
}
