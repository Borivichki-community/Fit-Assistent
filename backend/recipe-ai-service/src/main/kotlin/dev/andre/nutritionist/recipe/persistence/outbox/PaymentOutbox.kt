package dev.andre.nutritionist.recipe.persistence.outbox

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Записывает событие оплаты в outbox_messages в той же транзакции, что и саму оплату.
 *
 * В Kafka отсюда ничего не уходит: публикацию подключим модулем :backend:outbox (OutboxProcessor),
 * когда у recipe-ai-service появится Kafka. Повтор того же события (агрегат + топик) игнорируется.
 */
@Component
class PaymentOutbox(
    private val jdbc: JdbcTemplate,
) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun append(
        aggregateType: String,
        aggregateId: String,
        partitionKey: String,
        topic: String,
        fields: Map<String, Any?>,
    ) {
        jdbc.update(
            """
            INSERT INTO outbox_messages (id, aggregate_type, aggregate_id, partition_key, topic, payload)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (aggregate_type, aggregate_id, topic) DO NOTHING
            """.trimIndent(),
            UUID.randomUUID(),
            aggregateType,
            aggregateId,
            partitionKey,
            topic,
            toJson(fields).toByteArray(Charsets.UTF_8),
        )
    }

    companion object {
        const val TOPIC_ORDER_SUCCEEDED = "payments.order-succeeded"
        const val TOPIC_SUBSCRIPTION_EXPIRED = "payments.subscription-expired"
        const val TOPIC_AUTO_RENEW_CHANGED = "payments.subscription-auto-renew-changed"

        internal fun toJson(fields: Map<String, Any?>): String =
            fields.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (key, value) ->
                "\"${escape(key)}\":" +
                    when (value) {
                        null -> "null"
                        is Number, is Boolean -> value.toString()
                        else -> "\"${escape(value.toString())}\""
                    }
            }

        private fun escape(text: String): String =
            buildString {
                text.forEach { char ->
                    when {
                        char == '"' -> append("\\\"")
                        char == '\\' -> append("\\\\")
                        char < ' ' -> append("\\u").append(char.code.toString(16).padStart(4, '0'))
                        else -> append(char)
                    }
                }
            }
    }
}
