package dev.andre.nutritionist.recipe.infrastructure.grpc.mapper

import com.budgetntr.proto.recipe.v1.CoachSubscriptionProto
import com.budgetntr.proto.recipe.v1.CoachSubscriptionStatus
import com.budgetntr.proto.recipe.v1.PaymentOrderProto
import com.budgetntr.proto.recipe.v1.PaymentSettingsProto
import dev.andre.nutritionist.recipe.domain.service.CoachSubscriptionView
import dev.andre.nutritionist.recipe.domain.service.PaymentSettings
import dev.andre.nutritionist.recipe.persistence.entity.CoachSubscriptionEntity
import dev.andre.nutritionist.recipe.persistence.entity.PaymentOrderEntity
import com.budgetntr.proto.recipe.v1.PaymentProvider as ProtoPaymentProvider

fun PaymentSettings.toProto(): PaymentSettingsProto =
    PaymentSettingsProto
        .newBuilder()
        .setEnabled(enabled)
        .setTestMode(testMode)
        .setCommissionPercent(commissionPercent)
        .setCoachSubscriptionPriceMinor(coachSubscriptionPriceMinor)
        .setCurrency(currency)
        .build()

fun PaymentOrderEntity.toProto(): PaymentOrderProto =
    PaymentOrderProto
        .newBuilder()
        .setId(id.toString())
        .setKind(kind)
        .setTargetId(targetId)
        .setSellerId(sellerId)
        .setAmountMinor(amountMinor)
        .setCommissionMinor(commissionMinor)
        .setSellerAmountMinor(sellerAmountMinor)
        .setCurrency(currency)
        .setProvider(
            runCatching { ProtoPaymentProvider.valueOf("PAYMENT_PROVIDER_$provider") }
                .getOrDefault(ProtoPaymentProvider.PAYMENT_PROVIDER_UNSPECIFIED),
        ).setCreatedAt(createdAt.toProtoTimestamp())
        .build()

fun CoachSubscriptionView.toProto(coachId: String): CoachSubscriptionProto {
    val builder =
        CoachSubscriptionProto
            .newBuilder()
            .setCoachId(coachId)
            .setIsActive(isActive)
            .setPriceMinor(priceMinor)
            .setCurrency(currency)
    val stored = subscription ?: return builder.setStatus(CoachSubscriptionStatus.COACH_SUBSCRIPTION_STATUS_NONE).build()
    // Срок вышел, а фоновая задача ещё не закрыла подписку: телефону показываем, что доступа нет.
    val status =
        if (stored.status == CoachSubscriptionEntity.ACTIVE && isActive) {
            CoachSubscriptionStatus.COACH_SUBSCRIPTION_STATUS_ACTIVE
        } else {
            CoachSubscriptionStatus.COACH_SUBSCRIPTION_STATUS_EXPIRED
        }
    return builder
        .setStatus(status)
        .setAutoRenew(stored.autoRenew && isActive)
        .setCurrentPeriodEnd(stored.currentPeriodEnd.toProtoTimestamp())
        .build()
}
