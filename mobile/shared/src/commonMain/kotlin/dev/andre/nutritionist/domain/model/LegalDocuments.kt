package dev.andre.nutritionist.domain.model

/**
 * Документы, которые принимает пользователь. [VERSION] — дата действующей редакции: после её смены приложение
 * снова спрашивает согласие. Тексты лежат на сайте проекта.
 */
object LegalDocuments {
    const val VERSION: String = "2026-12-07"
    const val SITE: String = "https://fit-assistent.ru/"
    const val TERMS_URL: String = "${SITE}#terms"
    const val PRIVACY_URL: String = "${SITE}#privacy"
    const val CONSENT_URL: String = "${SITE}#consent"
}
